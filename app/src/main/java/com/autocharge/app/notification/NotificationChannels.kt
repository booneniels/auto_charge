package com.autocharge.app.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.content.ContextCompat
import com.autocharge.app.R
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Creates (idempotently) the two notification channels the app uses:
 *
 *  - [CHANNEL_MONITORING] (LOW importance) — the ongoing foreground-service
 *    notification while the monitor is running
 *  - [CHANNEL_FAILURES] (HIGH importance) — alerts the user when a start/stop
 *    call to the charging point has permanently failed (FR-014, SC-007)
 */
@Singleton
class NotificationChannels @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    fun ensureCreated() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = ContextCompat.getSystemService(context, NotificationManager::class.java)
            ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_MONITORING,
                context.getString(R.string.notif_channel_monitoring_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = context.getString(R.string.notif_channel_monitoring_desc)
                setShowBadge(false)
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_FAILURES,
                context.getString(R.string.notif_channel_failures_name),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(R.string.notif_channel_failures_desc)
            },
        )
    }

    companion object {
        const val CHANNEL_MONITORING = "monitoring"
        const val CHANNEL_FAILURES = "charging_failures"
    }
}
