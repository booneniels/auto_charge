package com.autocharge.app.notification

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One-tap helper to surface Android's "Ignore battery optimizations" dialog
 * for this app. Used by the reliability banner on Main.
 *
 * Returns `true` when this app is currently exempt; `false` otherwise.
 */
@Singleton
class BatteryOptimizationExemptionLauncher @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    fun isExempt(): Boolean {
        val pm = ContextCompat.getSystemService(context, PowerManager::class.java) ?: return true
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    /**
     * Issues the `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` intent.
     * Suppressed lint because we DO need the deep link: reliability is the
     * whole point of this app and the alternative (Doze) breaks our SLA.
     */
    @SuppressLint("BatteryLife")
    fun requestExemption() {
        val intent = Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }
}
