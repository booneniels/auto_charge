package com.autocharge.app.monitor

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import com.autocharge.app.domain.BatterySample
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import timber.log.Timber

/**
 * Bridges the runtime `ACTION_BATTERY_CHANGED` broadcast to a hot
 * [Flow]<[BatterySample]>.
 *
 * The receiver MUST be registered at runtime (not in the manifest) — Android's
 * battery broadcast is filtered to runtime-registered receivers since Oreo.
 * Owner: [BatteryMonitorService].
 *
 * The clock is injected so tests can freeze time (T048).
 */
@Singleton
class BatteryEventSource @Inject constructor(
    @ApplicationContext private val context: Context,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {

    /**
     * Cold flow that registers a [BroadcastReceiver] on collection and
     * unregisters it on cancellation. Emits the *sticky* current battery state
     * immediately upon registration, then every subsequent broadcast.
     */
    fun samples(): Flow<BatterySample> = callbackFlow {
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                val sample = intent?.let(::emit)
                if (sample == null) {
                    Timber.tag(TAG).w("battery broadcast missing level/scale extras: %s", intent?.extras)
                    return
                }
                Timber.tag(TAG).d("battery broadcast → percent=%d ts=%d", sample.percent, sample.timestampMs)
                trySend(sample)
            }
        }
        // registerReceiver returns the sticky intent so we emit the current
        // value at once instead of waiting for the next change.
        val sticky = context.registerReceiver(receiver, filter)
        if (sticky == null) {
            Timber.tag(TAG).w("registerReceiver returned no sticky battery intent")
        } else {
            val initial = emit(sticky)
            if (initial == null) {
                Timber.tag(TAG).w("sticky battery intent missing level/scale extras")
            } else {
                Timber.tag(TAG).i("subscribed; sticky sample percent=%d", initial.percent)
                trySend(initial)
            }
        }
        awaitClose {
            Timber.tag(TAG).i("unsubscribing battery receiver")
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    /**
     * Pure helper exposed for tests: converts the `EXTRA_LEVEL` / `EXTRA_SCALE`
     * pair to an integer percent in `0..100`, or returns null when the
     * broadcast is missing the data.
     */
    fun emit(intent: Intent): BatterySample? {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level < 0 || scale <= 0) return null
        val percent = ((level.toDouble() / scale.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)
        return BatterySample(percent = percent, timestampMs = clock())
    }

    private companion object {
        const val TAG = "AutoCharge/Battery"
    }
}
