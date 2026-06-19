package com.autocharge.app.monitor

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.autocharge.app.data.ConfigRepository
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import timber.log.Timber

/**
 * Receives BOOT_COMPLETED, MY_PACKAGE_REPLACED, and LOCKED_BOOT_COMPLETED.
 * Starts the [BatteryMonitorService] iff the user previously had auto-charging
 * enabled.
 *
 * Uses `goAsync()` so we can read DataStore on a background dispatcher within
 * the 10-second receiver budget. We never do long work on the main thread.
 */
@AndroidEntryPoint
class BootReceiver : BroadcastReceiver() {

    @Inject lateinit var configRepository: ConfigRepository

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in HANDLED_ACTIONS) return
        Timber.tag(TAG).i("boot action=%s", action)

        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val cfg = configRepository.config.first()
                if (cfg.enabled && cfg.isFullyConfigured) {
                    BatteryMonitorServiceController.start(context)
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val TAG = "AutoCharge/Boot"
        private val HANDLED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            "android.intent.action.LOCKED_BOOT_COMPLETED",
        )
    }
}
