package com.autocharge.app.monitor

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

/**
 * One-stop helper for callers (UI + boot receiver) to start or stop the
 * monitoring foreground service. Centralised so the `startForegroundService`
 * vs. `startService` decision stays in a single place.
 */
object BatteryMonitorServiceController {

    fun start(context: Context) {
        val intent = Intent(context, BatteryMonitorService::class.java)
        ContextCompat.startForegroundService(context, intent)
    }

    fun stop(context: Context) {
        context.stopService(Intent(context, BatteryMonitorService::class.java))
    }
}
