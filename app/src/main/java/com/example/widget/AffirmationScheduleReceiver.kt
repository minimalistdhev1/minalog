package com.example.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.MandMsApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Pure Android SDK receiver for scheduled affirmation rotations, reboot recovery,
 * timezone/clock changes, and periodic 30-day Trash retention cleanup.
 * No permanent background service is created.
 */
class AffirmationScheduleReceiver : BroadcastReceiver() {

  override fun onReceive(context: Context, intent: Intent?) {
    val action = intent?.action ?: return
    if (
      action != ACTION_AFFIRMATION_ROTATE &&
        action != Intent.ACTION_BOOT_COMPLETED &&
        action != Intent.ACTION_TIME_CHANGED &&
        action != Intent.ACTION_TIMEZONE_CHANGED &&
        action != Intent.ACTION_MY_PACKAGE_REPLACED
    ) {
      return
    }

    val pendingResult = goAsync()
    val appContext = context.applicationContext
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      try {
        reconcileAndReschedule(appContext)
      } finally {
        pendingResult.finish()
      }
    }
  }

  companion object {
    const val ACTION_AFFIRMATION_ROTATE = "com.example.action.AFFIRMATION_ROTATE"
    private const val REQUEST_CODE_ROTATE = 4021

    suspend fun reconcileAndReschedule(context: Context) {
      val app = context.applicationContext as? MandMsApplication ?: return
      val container = app.container

      // Opportunistically enforce 30-day Trash expiration cleanup without a permanent service.
      container.trashCleanupManager.purgeExpiredItems()

      val config = container.preferencesRepository.affirmationScheduleConfig.first()
      val affirmations = container.noteRepository.getActiveAffirmationsOnce()
      val evaluation = AffirmationScheduleEngine.evaluate(affirmations, config)

      if (evaluation.updatedConfig != config) {
        container.preferencesRepository.setAffirmationScheduleConfig(evaluation.updatedConfig)
      }
      if (evaluation.activeAffirmation?.id != container.preferencesRepository.selectedAffirmationId.first()) {
        container.preferencesRepository.setSelectedAffirmationId(evaluation.activeAffirmation?.id)
      }

      scheduleNextTransition(context, evaluation.nextTransitionEpochMs)
      AffirmationWidgetUpdater.updateAllWidgets(context)
    }

    fun scheduleNextTransition(context: Context, triggerAtEpochMs: Long) {
      val alarmManager =
        context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
      val intent =
        Intent(context, AffirmationScheduleReceiver::class.java).apply {
          action = ACTION_AFFIRMATION_ROTATE
        }
      val flags =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
          PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
          PendingIntent.FLAG_UPDATE_CURRENT
        }
      val pendingIntent =
        PendingIntent.getBroadcast(context, REQUEST_CODE_ROTATE, intent, flags)

      val safeTrigger = triggerAtEpochMs.coerceAtLeast(System.currentTimeMillis() + 30_000L)
      try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
          alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, safeTrigger, pendingIntent)
        } else {
          alarmManager.set(AlarmManager.RTC_WAKEUP, safeTrigger, pendingIntent)
        }
      } catch (_: SecurityException) {
        alarmManager.set(AlarmManager.RTC_WAKEUP, safeTrigger, pendingIntent)
      }
    }

    fun cancelScheduledTransition(context: Context) {
      val alarmManager =
        context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
      val intent =
        Intent(context, AffirmationScheduleReceiver::class.java).apply {
          action = ACTION_AFFIRMATION_ROTATE
        }
      val flags =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
          PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        } else {
          PendingIntent.FLAG_NO_CREATE
        }
      val pendingIntent = PendingIntent.getBroadcast(context, REQUEST_CODE_ROTATE, intent, flags)
      if (pendingIntent != null) {
        alarmManager.cancel(pendingIntent)
      }
    }
  }
}
