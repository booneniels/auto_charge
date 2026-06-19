package com.autocharge.app.observability

import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import okhttp3.Call
import okhttp3.EventListener
import okhttp3.Response
import timber.log.Timber

/**
 * Records request duration into Timber for every charging-point call.
 *
 * Hooks `callStart` and `callEnd` / `callFailed` to compute monotonic elapsed
 * milliseconds. The full URL is logged at INFO; sensitive headers are stripped
 * by [RedactingReleaseTree] in release builds.
 */
@Singleton
class HttpEventListener @Inject constructor() : EventListener() {

    private val startNanos = ThreadLocal<Long?>()

    override fun callStart(call: Call) {
        startNanos.set(System.nanoTime())
        Timber.tag(TAG).i("call.start %s", call.request().url)
    }

    override fun callEnd(call: Call) {
        val elapsed = elapsedMs()
        Timber.tag(TAG).i("call.end %s elapsed_ms=%d", call.request().url, elapsed)
        startNanos.remove()
    }

    override fun callFailed(call: Call, ioe: IOException) {
        val elapsed = elapsedMs()
        // RedactingReleaseTree strips the bearer token from any IOException
        // that quotes the request headers.
        Timber.tag(TAG).w(
            ioe,
            "call.failed %s elapsed_ms=%d kind=%s",
            call.request().url,
            elapsed,
            ioe.javaClass.simpleName,
        )
        startNanos.remove()
    }

    override fun responseHeadersEnd(call: Call, response: Response) {
        Timber.tag(TAG).i("response.headers %s code=%d", call.request().url, response.code)
    }

    private fun elapsedMs(): Long {
        val start = startNanos.get() ?: return -1L
        return (System.nanoTime() - start) / 1_000_000L
    }

    companion object {
        private const val TAG = "AutoCharge/HTTP"
    }
}
