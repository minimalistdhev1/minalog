package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaDataSource
import android.media.MediaPlayer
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

enum class PlaybackState {
  IDLE,
  PREPARING,
  PLAYING,
  PAUSED,
  COMPLETED,
  ERROR,
}

data class PlaybackSnapshot(
  val attachmentId: Long? = null,
  val state: PlaybackState = PlaybackState.IDLE,
  val positionMs: Long = 0L,
  val durationMs: Long = 0L,
  val errorMessage: String? = null,
)

sealed interface AudioPlaybackSource {
  data class PlainFile(val filePath: String) : AudioPlaybackSource

  class DecryptedBytes(val bytes: ByteArray) : AudioPlaybackSource {
    fun wipe() {
      bytes.fill(0)
    }
  }
}

interface AudioPlayerController {
  val snapshot: StateFlow<PlaybackSnapshot>

  fun play(attachmentId: Long, source: AudioPlaybackSource, knownDurationMs: Long = 0L)

  fun pause()

  fun resume()

  fun seekTo(positionMs: Long)

  fun stop()

  fun release()
}

private class InMemoryByteMediaDataSource(
  private val data: ByteArray,
) : MediaDataSource() {

  @Volatile private var closed = false

  override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
    if (closed) return -1
    if (position < 0 || position >= data.size) return -1
    if (size <= 0) return 0
    val available = (data.size.toLong() - position).toInt()
    val count = minOf(size, available, buffer.size - offset)
    if (count <= 0) return -1
    System.arraycopy(data, position.toInt(), buffer, offset, count)
    return count
  }

  override fun getSize(): Long = if (closed) -1L else data.size.toLong()

  override fun close() {
    if (!closed) {
      closed = true
      data.fill(0)
    }
  }
}

class AndroidMediaPlayerController(
  private val context: Context,
  private val sdkInt: Int = Build.VERSION.SDK_INT,
) : AudioPlayerController {

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private val audioManager =
    context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

  private val _snapshot = MutableStateFlow(PlaybackSnapshot())
  override val snapshot: StateFlow<PlaybackSnapshot> = _snapshot.asStateFlow()

  private var mediaPlayer: MediaPlayer? = null
  private var activeDataSource: InMemoryByteMediaDataSource? = null
  private var progressJob: Job? = null
  private var audioFocusRequest: AudioFocusRequest? = null

  private val focusChangeListener =
    AudioManager.OnAudioFocusChangeListener { focusChange ->
      if (focusChange == AudioManager.AUDIOFOCUS_LOSS ||
        focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
      ) {
        if (_snapshot.value.state == PlaybackState.PLAYING) {
          pause()
        }
      }
    }

  override fun play(attachmentId: Long, source: AudioPlaybackSource, knownDurationMs: Long) {
    stop()
    _snapshot.value =
      PlaybackSnapshot(
        attachmentId = attachmentId,
        state = PlaybackState.PREPARING,
        positionMs = 0L,
        durationMs = knownDurationMs.coerceAtLeast(0L),
        errorMessage = null,
      )

    val player = MediaPlayer()
    try {
      player.setAudioAttributes(
        AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_MEDIA)
          .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
          .build()
      )
      when (source) {
        is AudioPlaybackSource.PlainFile -> {
          val file = File(source.filePath)
          if (!file.exists() || !file.isFile || file.length() <= 0L) {
            error("Audio file could not be found on this device.")
          }
          player.setDataSource(file.absolutePath)
        }
        is AudioPlaybackSource.DecryptedBytes -> {
          if (source.bytes.isEmpty()) {
            source.wipe()
            error("Protected audio recording is empty.")
          }
          val memSource = InMemoryByteMediaDataSource(source.bytes)
          activeDataSource = memSource
          player.setDataSource(memSource)
        }
      }

      player.setOnCompletionListener {
        progressJob?.cancel()
        abandonAudioFocus()
        val finalDuration =
          runCatching { player.duration.toLong() }.getOrDefault(0L).coerceAtLeast(knownDurationMs)
        _snapshot.update {
          it.copy(
            state = PlaybackState.COMPLETED,
            positionMs = finalDuration,
            durationMs = finalDuration,
            errorMessage = null,
          )
        }
      }

      player.setOnErrorListener { _, _, _ ->
        progressJob?.cancel()
        releasePlayerInternal()
        _snapshot.update {
          it.copy(
            state = PlaybackState.ERROR,
            errorMessage = "Playback failed for this recording.",
          )
        }
        true
      }

      player.prepare()
      val actualDuration =
        runCatching { player.duration.toLong() }
          .getOrDefault(0L)
          .takeIf { it > 0L } ?: knownDurationMs
      requestPlaybackFocus()
      player.start()
      mediaPlayer = player
      _snapshot.value =
        PlaybackSnapshot(
          attachmentId = attachmentId,
          state = PlaybackState.PLAYING,
          positionMs = 0L,
          durationMs = actualDuration.coerceAtLeast(1L),
          errorMessage = null,
        )
      startProgressLoop()
    } catch (e: Exception) {
      if (source is AudioPlaybackSource.DecryptedBytes) {
        source.wipe()
      }
      runCatching { player.release() }
      activeDataSource?.close()
      activeDataSource = null
      abandonAudioFocus()
      _snapshot.value =
        PlaybackSnapshot(
          attachmentId = attachmentId,
          state = PlaybackState.ERROR,
          durationMs = knownDurationMs.coerceAtLeast(0L),
          errorMessage = e.message ?: "Unable to play recording.",
        )
    }
  }

  override fun pause() {
    val player = mediaPlayer ?: return
    if (_snapshot.value.state != PlaybackState.PLAYING) return
    runCatching {
      player.pause()
      progressJob?.cancel()
      abandonAudioFocus()
      _snapshot.update {
        it.copy(
          state = PlaybackState.PAUSED,
          positionMs = player.currentPosition.toLong().coerceAtLeast(0L),
        )
      }
    }
  }

  override fun resume() {
    val player = mediaPlayer ?: return
    val state = _snapshot.value.state
    if (state != PlaybackState.PAUSED && state != PlaybackState.COMPLETED) return
    runCatching {
      if (state == PlaybackState.COMPLETED) {
        player.seekTo(0)
      }
      requestPlaybackFocus()
      player.start()
      _snapshot.update { it.copy(state = PlaybackState.PLAYING, errorMessage = null) }
      startProgressLoop()
    }.onFailure { e ->
      _snapshot.update {
        it.copy(state = PlaybackState.ERROR, errorMessage = e.message ?: "Unable to resume playback.")
      }
    }
  }

  override fun seekTo(positionMs: Long) {
    val player = mediaPlayer ?: return
    val duration = _snapshot.value.durationMs.coerceAtLeast(0L)
    val target = positionMs.coerceIn(0L, duration)
    runCatching {
      player.seekTo(target.toInt())
      _snapshot.update {
        val nextState =
          if (it.state == PlaybackState.COMPLETED) PlaybackState.PAUSED else it.state
        it.copy(positionMs = target, state = nextState)
      }
    }
  }

  override fun stop() {
    progressJob?.cancel()
    releasePlayerInternal()
    _snapshot.value = PlaybackSnapshot()
  }

  override fun release() {
    stop()
  }

  private fun startProgressLoop() {
    progressJob?.cancel()
    progressJob =
      scope.launch {
        while (isActive && _snapshot.value.state == PlaybackState.PLAYING) {
          val player = mediaPlayer ?: break
          val pos = runCatching { player.currentPosition.toLong() }.getOrDefault(_snapshot.value.positionMs)
          _snapshot.update { it.copy(positionMs = pos.coerceAtLeast(0L)) }
          delay(100L)
        }
      }
  }

  private fun releasePlayerInternal() {
    mediaPlayer?.let { player ->
      runCatching {
        if (player.isPlaying) {
          player.stop()
        }
      }
      runCatching { player.reset() }
      runCatching { player.release() }
    }
    mediaPlayer = null
    activeDataSource?.close()
    activeDataSource = null
    abandonAudioFocus()
  }

  @Suppress("DEPRECATION")
  private fun requestPlaybackFocus() {
    val mgr = audioManager ?: return
    if (sdkInt >= Build.VERSION_CODES.O) {
      val req =
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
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
        AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK,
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
