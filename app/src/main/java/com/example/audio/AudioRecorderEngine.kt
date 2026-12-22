package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.media.MediaRecorder
import android.os.Build
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class RecordingState {
  IDLE,
  RECORDING,
  PAUSED,
  SAVING,
  SAVED,
  ERROR,
}

data class RecorderSnapshot(
  val state: RecordingState = RecordingState.IDLE,
  val elapsedMs: Long = 0L,
  val canPauseResume: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N,
  val errorMessage: String? = null,
)

data class RecordedAudioResult(
  val tempFile: File,
  val durationMs: Long,
)

interface AudioRecorderController {
  val snapshot: StateFlow<RecorderSnapshot>

  fun startRecording(): Result<Unit>

  fun pauseRecording(): Result<Unit>

  fun resumeRecording(): Result<Unit>

  fun stopAndSave(): Result<RecordedAudioResult>

  fun cancelRecording()

  fun markSaved()

  fun markSaving()

  fun resetToIdle()

  fun release()
}

class AndroidMediaRecorderController(
  private val context: Context,
  private val sdkInt: Int = Build.VERSION.SDK_INT,
  private val clockMs: () -> Long = { System.currentTimeMillis() },
  private val storageChecker: () -> Boolean = { AudioStorageHelper.hasSufficientStorage(context) },
) : AudioRecorderController {

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private val audioManager =
    context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

  private val _snapshot =
    MutableStateFlow(
      RecorderSnapshot(canPauseResume = sdkInt >= Build.VERSION_CODES.N)
    )
  override val snapshot: StateFlow<RecorderSnapshot> = _snapshot.asStateFlow()

  private var mediaRecorder: MediaRecorder? = null
  private var tempOutputFile: File? = null
  private var timerJob: Job? = null
  private var accumulatedActiveMs: Long = 0L
  private var segmentStartClockMs: Long = 0L
  private var audioFocusRequest: AudioFocusRequest? = null

  private val focusChangeListener =
    AudioManager.OnAudioFocusChangeListener { focusChange ->
      if (focusChange == AudioManager.AUDIOFOCUS_LOSS ||
        focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
      ) {
        if (_snapshot.value.state == RecordingState.RECORDING && sdkInt >= Build.VERSION_CODES.N) {
          pauseRecording()
        }
      }
    }

  override fun startRecording(): Result<Unit> =
    runCatching {
      if (!storageChecker()) {
        val ex =
          InsufficientStorageException(
            "Not enough device storage available to record audio."
          )
        _snapshot.update {
          it.copy(state = RecordingState.ERROR, errorMessage = ex.message)
        }
        throw ex
      }

      releaseRecorderInternal(deleteTemp = true)

      val file = AudioStorageHelper.createTempRecordingFile(context)
      tempOutputFile = file
      accumulatedActiveMs = 0L

      val recorder = createPlatformRecorder()
      try {
        recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
        recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        recorder.setAudioSamplingRate(44_100)
        recorder.setAudioEncodingBitRate(96_000)
        recorder.setOutputFile(file.absolutePath)
        recorder.setOnErrorListener { _, _, _ ->
          handleInternalRecorderError("Microphone recording was interrupted.")
        }
        recorder.prepare()
        requestTransientAudioFocus()
        recorder.start()
      } catch (e: Exception) {
        runCatching { recorder.reset() }
        runCatching { recorder.release() }
        abandonAudioFocus()
        AudioStorageHelper.secureDeleteFile(file)
        tempOutputFile = null
        val friendly =
          if (e is SecurityException) {
            "Microphone permission is required to record audio."
          } else {
            "Microphone unavailable or in use by another app."
          }
        _snapshot.update {
          it.copy(
            state = RecordingState.ERROR,
            elapsedMs = 0L,
            errorMessage = friendly,
          )
        }
        throw IllegalStateException(friendly, e)
      }

      mediaRecorder = recorder
      segmentStartClockMs = clockMs()
      _snapshot.value =
        RecorderSnapshot(
          state = RecordingState.RECORDING,
          elapsedMs = 0L,
          canPauseResume = sdkInt >= Build.VERSION_CODES.N,
          errorMessage = null,
        )
      startTimerLoop()
    }

  override fun pauseRecording(): Result<Unit> =
    runCatching {
      check(_snapshot.value.state == RecordingState.RECORDING) {
        "Cannot pause when not recording."
      }
      if (sdkInt < Build.VERSION_CODES.N) {
        throw UnsupportedOperationException(
          "Pause and resume require Android 7.0 (API 24) or higher."
        )
      }
      val recorder = mediaRecorder ?: error("Recorder not initialized.")
      recorder.pause()
      accumulatedActiveMs += (clockMs() - segmentStartClockMs).coerceAtLeast(0L)
      timerJob?.cancel()
      _snapshot.update {
        it.copy(
          state = RecordingState.PAUSED,
          elapsedMs = accumulatedActiveMs,
          errorMessage = null,
        )
      }
    }

  override fun resumeRecording(): Result<Unit> =
    runCatching {
      check(_snapshot.value.state == RecordingState.PAUSED) {
        "Cannot resume unless paused."
      }
      if (sdkInt < Build.VERSION_CODES.N) {
        throw UnsupportedOperationException(
          "Pause and resume require Android 7.0 (API 24) or higher."
        )
      }
      val recorder = mediaRecorder ?: error("Recorder not initialized.")
      requestTransientAudioFocus()
      recorder.resume()
      segmentStartClockMs = clockMs()
      _snapshot.update {
        it.copy(
          state = RecordingState.RECORDING,
          errorMessage = null,
        )
      }
      startTimerLoop()
    }

  override fun stopAndSave(): Result<RecordedAudioResult> =
    runCatching {
      val currentState = _snapshot.value.state
      check(currentState == RecordingState.RECORDING || currentState == RecordingState.PAUSED) {
        "No active recording to save."
      }

      val finalElapsedMs =
        if (currentState == RecordingState.RECORDING) {
          accumulatedActiveMs + (clockMs() - segmentStartClockMs).coerceAtLeast(0L)
        } else {
          accumulatedActiveMs
        }
      timerJob?.cancel()
      _snapshot.update { it.copy(state = RecordingState.SAVING, elapsedMs = finalElapsedMs) }

      val recorder = mediaRecorder ?: error("Recorder missing.")
      val outputFile = tempOutputFile ?: error("Recorded output file missing.")
      try {
        recorder.stop()
      } catch (e: RuntimeException) {
        AudioStorageHelper.secureDeleteFile(outputFile)
        tempOutputFile = null
        releaseRecorderInternal(deleteTemp = true)
        val msg = "Recording was too short or failed to save."
        _snapshot.update { it.copy(state = RecordingState.ERROR, errorMessage = msg) }
        throw IllegalStateException(msg, e)
      } finally {
        runCatching { recorder.reset() }
        runCatching { recorder.release() }
        mediaRecorder = null
        abandonAudioFocus()
      }

      if (!outputFile.exists() || outputFile.length() <= 0L) {
        AudioStorageHelper.secureDeleteFile(outputFile)
        tempOutputFile = null
        val msg = "No audio data was captured."
        _snapshot.update { it.copy(state = RecordingState.ERROR, errorMessage = msg) }
        error(msg)
      }

      val measuredDurationMs = extractDurationMs(outputFile).takeIf { it > 0L } ?: finalElapsedMs
      tempOutputFile = null
      RecordedAudioResult(tempFile = outputFile, durationMs = measuredDurationMs.coerceAtLeast(500L))
    }

  override fun cancelRecording() {
    timerJob?.cancel()
    releaseRecorderInternal(deleteTemp = true)
    accumulatedActiveMs = 0L
    _snapshot.value = RecorderSnapshot(canPauseResume = sdkInt >= Build.VERSION_CODES.N)
  }

  override fun markSaving() {
    _snapshot.update { it.copy(state = RecordingState.SAVING) }
  }

  override fun markSaved() {
    _snapshot.update { it.copy(state = RecordingState.SAVED, errorMessage = null) }
  }

  override fun resetToIdle() {
    timerJob?.cancel()
    accumulatedActiveMs = 0L
    _snapshot.value = RecorderSnapshot(canPauseResume = sdkInt >= Build.VERSION_CODES.N)
  }

  override fun release() {
    timerJob?.cancel()
    releaseRecorderInternal(deleteTemp = true)
  }

  @Suppress("DEPRECATION")
  private fun createPlatformRecorder(): MediaRecorder {
    return if (sdkInt >= Build.VERSION_CODES.S) {
      MediaRecorder(context)
    } else {
      MediaRecorder()
    }
  }

  private fun startTimerLoop() {
    timerJob?.cancel()
    timerJob =
      scope.launch {
        while (isActive && _snapshot.value.state == RecordingState.RECORDING) {
          val liveMs = accumulatedActiveMs + (clockMs() - segmentStartClockMs).coerceAtLeast(0L)
          _snapshot.update { it.copy(elapsedMs = liveMs) }
          delay(150L)
        }
      }
  }

  private fun handleInternalRecorderError(message: String) {
    timerJob?.cancel()
    releaseRecorderInternal(deleteTemp = true)
    _snapshot.update {
      it.copy(
        state = RecordingState.ERROR,
        errorMessage = message,
      )
    }
  }

  private fun releaseRecorderInternal(deleteTemp: Boolean) {
    mediaRecorder?.let { rec ->
      runCatching { rec.stop() }
      runCatching { rec.reset() }
      runCatching { rec.release() }
    }
    mediaRecorder = null
    abandonAudioFocus()
    if (deleteTemp) {
      AudioStorageHelper.secureDeleteFile(tempOutputFile)
      tempOutputFile = null
    }
  }

  private fun extractDurationMs(file: File): Long {
    val retriever = MediaMetadataRetriever()
    return try {
      retriever.setDataSource(file.absolutePath)
      retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
    } catch (_: Exception) {
      0L
    } finally {
      runCatching { retriever.release() }
    }
  }

  @Suppress("DEPRECATION")
  private fun requestTransientAudioFocus() {
    val mgr = audioManager ?: return
    if (sdkInt >= Build.VERSION_CODES.O) {
      val req =
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
          .setAudioAttributes(
            AudioAttributes.Builder()
              .setUsage(AudioAttributes.USAGE_MEDIA)
              .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
              .build()
          )
          .setOnAudioFocusChangeListener(focusChangeListener)
          .build()
      audioFocusRequest = req
      mgr.requestAudioFocus(req)
    } else {
      mgr.requestAudioFocus(
        focusChangeListener,
        AudioManager.STREAM_MUSIC,
        AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE,
      )
    }
  }

  @Suppress("DEPRECATION")
  private fun abandonAudioFocus() {
    val mgr = audioManager ?: return
    if (sdkInt >= Build.VERSION_CODES.O) {
      audioFocusRequest?.let { mgr.abandonAudioFocusRequest(it) }
      audioFocusRequest = null
    } else {
      mgr.abandonAudioFocus(focusChangeListener)
    }
  }
}
