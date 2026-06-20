package com.autocharge.app.monitor

import android.app.Notification
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.autocharge.app.data.ActionLogRepository
import com.autocharge.app.data.ChargingPointClient
import com.autocharge.app.data.ConfigRepository
import com.autocharge.app.domain.ActionType
import com.autocharge.app.domain.ChargingAction
import com.autocharge.app.domain.ChargingDecisionEngine
import com.autocharge.app.domain.FailureCode
import com.autocharge.app.domain.LatchState
import com.autocharge.app.domain.OutcomeType
import com.autocharge.app.notification.AppNotifications
import com.autocharge.app.notification.NotificationChannels
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import timber.log.Timber

/**
 * Long-lived foreground service that owns the battery monitoring loop and
 * threshold-crossing decisions.
 *
 * Lifecycle:
 *  - `onCreate`  → ensures channels, calls `startForeground(...)` with the
 *    `specialUse` type (Android 14+).
 *  - `onStartCommand` → returns `START_STICKY` so the OS restarts us if
 *    killed.
 *  - Collects `BatteryEventSource.samples()` and, **per sample**, snapshots
 *    the latest `ConfigRepository.config` via `first()`. Collecting the
 *    config flow inside the same loop (e.g. via `combine` +
 *    `collectLatest`) would create a feedback edge — the in-flight
 *    `dispatch(...)` would be cancelled by the very `setLatch` /
 *    `setLastObservedPercent` writes performed in the same iteration —
 *    so we deliberately decouple the two. Config changes (thresholds,
 *    URLs, enable toggle) are picked up on the next battery broadcast,
 *    which fires on every percent step and on plug/unplug (FR-017).
 *  - For every (sample, config) pair, runs `ChargingDecisionEngine.decide`
 *    and — when an action is produced — **persists the new latch BEFORE
 *    dispatching the HTTP call** so a crash between the two steps does
 *    not duplicate the call (FR-009).
 */
@AndroidEntryPoint
class BatteryMonitorService : LifecycleService() {

    @Inject lateinit var notifications: AppNotifications
    @Inject lateinit var channels: NotificationChannels
    @Inject lateinit var batterySource: BatteryEventSource
    @Inject lateinit var configRepository: ConfigRepository
    @Inject lateinit var client: ChargingPointClient
    @Inject lateinit var actionLog: ActionLogRepository

    override fun onCreate() {
        super.onCreate()
        Timber.tag(TAG).i("onCreate")
        channels.ensureCreated()
        startInForeground(lastPercent = null)
        startMonitoring()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        Timber.tag(TAG).i("onStartCommand flags=%d startId=%d", flags, startId)
        return START_STICKY
    }

    override fun onDestroy() {
        Timber.tag(TAG).i("onDestroy")
        super.onDestroy()
    }

    private fun startMonitoring() {
        Timber.tag(TAG).i("startMonitoring: subscribing to battery flow (config snapshotted per sample)")
        lifecycleScope.launch {
            batterySource.samples().collect { sample ->
                // Snapshot the config per sample. Reading via `first()` (rather
                // than `combine` + `collectLatest`) prevents the loop's own
                // DataStore writes from cancelling the in-flight dispatch — see
                // the class kdoc.
                val config = configRepository.config.first()

                if (!config.enabled) {
                    Timber.tag(TAG).d(
                        "sample percent=%d ignored: monitoring disabled (config.enabled=false)",
                        sample.percent,
                    )
                    return@collect
                }

                Timber.tag(TAG).d(
                    "processing sample percent=%d low=%d high=%d latch=%s configured=%b",
                    sample.percent,
                    config.lowThreshold,
                    config.highThreshold,
                    config.latchState::class.simpleName,
                    config.isFullyConfigured,
                )

                // Mirror the observed percent into the persistent config so the
                // UI status card has it across process restarts. Skip the write
                // when unchanged to avoid a redundant DataStore round-trip
                // (and avoid waking any UI collectors of `config`).
                if (config.lastObservedPercent != sample.percent) {
                    configRepository.setLastObservedPercent(sample.percent)
                }

                val decision = ChargingDecisionEngine.decide(
                    sample = sample,
                    config = config,
                    lastState = config.latchState,
                )
                Timber.tag(TAG).i(
                    "decision: percent=%d action=%s latch %s → %s",
                    sample.percent,
                    decisionLabel(decision.action),
                    config.latchState::class.simpleName,
                    decision.newLatch::class.simpleName,
                )

                // CRITICAL ORDERING: persist the latch BEFORE the HTTP call so
                // a kill between the two steps cannot duplicate the call.
                if (decision.newLatch != config.latchState) {
                    Timber.tag(TAG).i(
                        "latch transition persisted: %s → %s",
                        config.latchState::class.simpleName,
                        decision.newLatch::class.simpleName,
                    )
                    configRepository.setLatch(decision.newLatch)
                }
                when (val action = decision.action) {
                    ChargingAction.None -> Unit
                    is ChargingAction.Start -> dispatch(ActionType.START, action.triggerPercent)
                    is ChargingAction.Stop -> dispatch(ActionType.STOP, action.triggerPercent)
                }

                // Refresh the foreground notification with the latest percent.
                NotificationManagerCompat.from(this@BatteryMonitorService).notify(
                    AppNotifications.NOTIF_ID_MONITORING,
                    notifications.buildMonitoringNotification(sample.percent),
                )
            }
        }
    }

    private suspend fun dispatch(action: ActionType, triggerPercent: Int) {
        Timber.tag(TAG).i("dispatch %s trigger=%d", action.name, triggerPercent)
        val outcome = client.dispatch(action, triggerPercent)
        Timber.tag(TAG).i(
            "dispatch %s result success=%b httpStatus=%s failure=%s attempts=%d",
            action.name,
            outcome.success,
            outcome.httpStatus?.toString() ?: "-",
            outcome.failureCode?.name ?: "-",
            outcome.attempts,
        )
        val now = System.currentTimeMillis()
        if (outcome.success) {
            actionLog.record(
                timestampMs = now,
                action = action,
                triggerPct = triggerPercent,
                outcome = OutcomeType.SUCCESS,
                httpStatus = outcome.httpStatus,
            )
        } else {
            actionLog.record(
                timestampMs = now,
                action = action,
                triggerPct = triggerPercent,
                outcome = OutcomeType.FAILURE,
                failureCode = outcome.failureCode ?: FailureCode.UNKNOWN,
                httpStatus = outcome.httpStatus,
            )
            postFailureNotification(action, outcome.failureCode ?: FailureCode.UNKNOWN, outcome.httpStatus)
            // On permanent failure DO NOT roll back the latch — the user's
            // next crossing in the opposite direction should still fire. This
            // matches research §7.
        }
    }

    private fun decisionLabel(action: ChargingAction): String = when (action) {
        ChargingAction.None -> "None"
        is ChargingAction.Start -> "Start(trigger=${action.triggerPercent})"
        is ChargingAction.Stop -> "Stop(trigger=${action.triggerPercent})"
    }

    private fun postFailureNotification(
        action: ActionType,
        code: FailureCode,
        httpStatus: Int?,
    ) {
        runCatching {
            NotificationManagerCompat.from(this).notify(
                AppNotifications.NOTIF_ID_FAILURE,
                notifications.buildFailureNotification(action, code, httpStatus),
            )
        }
    }

    private fun startInForeground(lastPercent: Int?) {
        val notification: Notification = notifications.buildMonitoringNotification(lastPercent)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                AppNotifications.NOTIF_ID_MONITORING,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(AppNotifications.NOTIF_ID_MONITORING, notification)
        }
    }

    /** Sentinel for tests + a hard reference so the Application class doesn't get tree-shaken. */
    companion object {
        const val TAG = "AutoCharge/Service"
        // [LatchState] referenced indirectly via decision engine; kept here to
        // ensure ProGuard doesn't strip it from release builds where the
        // service is the only entry point.
        @Suppress("unused")
        private val keepLatch = LatchState.Unknown
    }
}
