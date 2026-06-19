package com.autocharge.app.observability

import android.util.Log
import timber.log.Timber

/**
 * Release-mode Timber tree:
 *
 *  - drops VERBOSE / DEBUG entirely
 *  - redacts any `Authorization` header value, any `api_key` or `apikey` token
 *    in a query string or JSON-ish blob, and any explicit "bearer XXX" sequence
 *
 * Defense in depth: the application's own code path never logs the secret, but
 * a third-party library (OkHttp, Hilt-generated code) might serialize headers
 * into an exception toString — this tree is the last-line filter.
 */
class RedactingReleaseTree : Timber.Tree() {

    override fun isLoggable(tag: String?, priority: Int): Boolean = priority >= Log.INFO

    override fun log(priority: Int, tag: String?, message: String, t: Throwable?) {
        if (!isLoggable(tag, priority)) return
        val safeMessage = redact(message)
        val safeThrowable = t?.let { RedactedThrowable(redact(it.toString())) }
        if (safeThrowable != null) {
            Log.println(priority, tag ?: DEFAULT_TAG, "$safeMessage :: ${safeThrowable.message}")
        } else {
            Log.println(priority, tag ?: DEFAULT_TAG, safeMessage)
        }
    }

    private class RedactedThrowable(override val message: String) : RuntimeException(message) {
        override fun fillInStackTrace(): Throwable = this
    }

    companion object {
        private const val DEFAULT_TAG = "AutoCharge"
        private const val REDACTED = "[REDACTED]"

        private val authHeaderRegex = Regex(
            pattern = """(?i)(Authorization\s*[:=]\s*)(\S+\s+)?\S+""",
        )
        private val bearerRegex = Regex(pattern = """(?i)bearer\s+\S+""")
        private val apiKeyQueryRegex = Regex(
            pattern = """(?i)(api[_-]?key\s*[=:]\s*)(["']?)([^"',&\s}]+)""",
        )

        fun redact(input: String): String {
            var result = input
            result = authHeaderRegex.replace(result) { match ->
                val keyAndOptionalScheme = match.groupValues[1] + (match.groupValues[2].ifEmpty { "" })
                "$keyAndOptionalScheme$REDACTED"
            }
            result = bearerRegex.replace(result, "Bearer $REDACTED")
            result = apiKeyQueryRegex.replace(result) { match ->
                "${match.groupValues[1]}${match.groupValues[2]}$REDACTED"
            }
            return result
        }
    }
}
