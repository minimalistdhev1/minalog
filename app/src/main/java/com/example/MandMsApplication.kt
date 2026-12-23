package com.example

import android.app.Application
import com.example.widget.AffirmationScheduleReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class MandMsApplication : Application() {
  lateinit var container: AppContainer
    private set

  private val startupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  override fun onCreate() {
    super.onCreate()
    container = AppContainer(this)
    startupScope.launch {
      runCatching { AffirmationScheduleReceiver.reconcileAndReschedule(this@MandMsApplication) }
    }
  }
}
