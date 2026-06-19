package com.autocharge.app.notification

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.autocharge.app.R
import com.autocharge.app.domain.ActionType
import com.autocharge.app.domain.FailureCode
import com.autocharge.app.ui.MainActivity
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppNotifications @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    /**
     * Builds the persistent low-importance notification displayed while the
     * foreground monitoring service is running.
     */
    fun buildMonitoringNotification(lastPercent: Int?): Notification {
        val title = context.getString(R.string.notif_monitoring_title)
        val text = if (lastPercent != null) {
            context.getString(R.string.notif_monitoring_text_with_pct, lastPercent)
        } else {
            context.getString(R.string.notif_monitoring_text)
        }
        return NotificationCompat.Builder(context, NotificationChannels.CHANNEL_MONITORING)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(mainActivityPendingIntent())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    /**
     * Builds the HIGH-importance failure notification posted after the retry
     * budget is exhausted. The body comes from [FailureCode]; the API key
     * value is never included by construction.
     */
    fun buildFailureNotification(action: ActionType, code: FailureCode, httpStatus: Int?): Notification {
        val actionLabel = when (action) {
            ActionType.START -> context.getString(R.string.action_start)
            ActionType.STOP -> context.getString(R.string.action_stop)
        }
        val title = context.getString(R.string.notif_failure_title, actionLabel)
        val text = when (code) {
            FailureCode.NETWORK_UNREACHABLE ->
                context.getString(R.string.notif_failure_network)
            FailureCode.TIMEOUT ->
                context.getString(R.string.notif_failure_timeout)
            FailureCode.UNAUTHORIZED ->
                context.getString(R.string.notif_failure_unauthorized)
            FailureCode.CLIENT_ERROR ->
                context.getString(R.string.notif_failure_client, httpStatus ?: 0)
            FailureCode.SERVER_ERROR ->
                context.getString(R.string.notif_failure_server, httpStatus ?: 0)
            FailureCode.UNKNOWN ->
                context.getString(R.string.notif_failure_unknown)
        }
        return NotificationCompat.Builder(context, NotificationChannels.CHANNEL_FAILURES)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(mainActivityPendingIntent())
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
    }

    private fun mainActivityPendingIntent(): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    companion object {
        const val NOTIF_ID_MONITORING = 1001
        const val NOTIF_ID_FAILURE = 1002
    }
}
