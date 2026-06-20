package com.autocharge.app.monitor

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import timber.log.Timber

/**
 * One-stop helper for callers (UI + boot receiver) to start or stop the
 * monitoring foreground service. Centralised so the `startForegroundService`
 * vs. `startService` decision stays in a single place.
 */
object BatteryMonitorServiceController {

    private const val TAG = "AutoCharge/ServiceCtl"

    fun start(context: Context) {
        Timber.tag(TAG).i("requesting startForegroundService(BatteryMonitorService)")
        val intent = Intent(context, BatteryMonitorService::class.java)
        ContextCompat.startForegroundService(context, intent)
    }

    fun stop(context: Context) {
        Timber.tag(TAG).i("requesting stopService(BatteryMonitorService)")
        context.stopService(Intent(context, BatteryMonitorService::class.java))
    }
}
