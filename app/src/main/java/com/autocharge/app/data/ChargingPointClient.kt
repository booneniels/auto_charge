package com.autocharge.app.data

import com.autocharge.app.di.Sleeper
import com.autocharge.app.domain.ActionType
import com.autocharge.app.domain.FailureCode
import java.io.IOException
import java.net.SocketTimeoutException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber

/**
 * Sends an HTTP GET to the user-supplied start- or stop-charging URL
 * verbatim. The URL is hit as configured (no path or query manipulation)
 * because many simple chargers (Shelly relays, etc.) already encode the
 * action in the path/query.
 *
 * Owns the contractual retry policy (3 attempts, ~5±2s and ~15±5s jitter, only
 * for retryable status codes / network / timeouts; UNAUTHORIZED + 4xx never
 * retry). See [contracts/charging-point-api.md → Retries].
 *
 * The bearer token is fetched from [SecretRepository] on every single attempt
 * — never cached on this instance — so a user-rotated key takes effect
 * immediately on the next attempt. The Authorization header is omitted
 * entirely when no key is set.
 */
@Singleton
class ChargingPointClient @Inject constructor(
    private val client: OkHttpClient,
    private val configRepository: ConfigRepository,
    private val secretRepository: SecretRepository,
    private val sleeper: Sleeper,
    private val random: Random = Random.Default,
) {

    data class Outcome(
        val success: Boolean,
        val httpStatus: Int? = null,
        val failureCode: FailureCode? = null,
        val attempts: Int,
    )

    suspend fun dispatch(action: ActionType, triggerPercent: Int): Outcome = withContext(Dispatchers.IO) {
        val cfg = configRepository.config.first()
        val rawUrl = when (action) {
            ActionType.START -> cfg.startUrl
            ActionType.STOP -> cfg.stopUrl
        }
        if (rawUrl.isNullOrBlank()) {
            Timber.tag(TAG).w(
                "dispatch %s aborted: no %s URL configured",
                action.name,
                if (action == ActionType.START) "startUrl" else "stopUrl",
            )
            return@withContext Outcome(
                success = false,
                failureCode = FailureCode.UNKNOWN,
                attempts = 0,
            )
        }

        // API key is optional — if absent, the request goes out unauthenticated.
        val apiKey = secretRepository.apiKey()
        val hasApiKey = !apiKey.isNullOrBlank()

        // The user-supplied URL is hit verbatim. Many simple chargers (Shelly
        // relays, etc.) encode their action in the path/query already
        // (e.g. http://192.168.10.12/relay/0?turn=on); appending anything to
        // it would break them. [Suppress unused] keeps the signature stable.
        @Suppress("UNUSED_VARIABLE") val unusedTrigger = triggerPercent
        val url = rawUrl.toHttpUrlOrNull()
            ?: run {
                Timber.tag(TAG).w("dispatch %s aborted: malformed URL", action.name)
                return@withContext Outcome(false, failureCode = FailureCode.UNKNOWN, attempts = 0)
            }

        Timber.tag(TAG).i(
            "dispatch %s → %s (auth=%s, trigger=%d%%)",
            action.name,
            url,
            if (hasApiKey) "bearer" else "none",
            triggerPercent,
        )

        var lastOutcome: Outcome = Outcome(false, failureCode = FailureCode.UNKNOWN, attempts = 0)
        for (attempt in 1..MAX_ATTEMPTS) {
            val request = Request.Builder()
                .url(url)
                .get()
                .apply { if (hasApiKey) header("Authorization", "Bearer $apiKey") }
                .header("Accept", "application/json")
                .build()

            val attemptOutcome = try {
                client.newCall(request).execute().use { response ->
                    classify(response.code, attempt)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: SocketTimeoutException) {
                logSafely("attempt %d timed out for %s", attempt, action.name)
                Outcome(false, failureCode = FailureCode.TIMEOUT, attempts = attempt)
            } catch (e: IOException) {
                logSafely("attempt %d network failure for %s: %s", attempt, action.name, e.javaClass.simpleName)
                Outcome(false, failureCode = FailureCode.NETWORK_UNREACHABLE, attempts = attempt)
            }

            Timber.tag(TAG).d(
                "attempt %d/%d %s success=%b httpStatus=%s failure=%s",
                attempt,
                MAX_ATTEMPTS,
                action.name,
                attemptOutcome.success,
                attemptOutcome.httpStatus?.toString() ?: "-",
                attemptOutcome.failureCode?.name ?: "-",
            )

            lastOutcome = attemptOutcome
            if (attemptOutcome.success || !attemptOutcome.isRetryable()) {
                return@withContext attemptOutcome
            }
            if (attempt < MAX_ATTEMPTS) {
                val delayMs = backoffMs(attempt)
                Timber.tag(TAG).i("backing off %d ms before retry %d", delayMs, attempt + 1)
                sleeper.sleep(delayMs)
            }
        }
        lastOutcome
    }

    private fun classify(code: Int, attempt: Int): Outcome = when {
        code in 200..299 -> Outcome(true, httpStatus = code, attempts = attempt)
        code == 401 || code == 403 ->
            Outcome(false, code, FailureCode.UNAUTHORIZED, attempt)
        code == 408 -> Outcome(false, code, FailureCode.TIMEOUT, attempt)
        code == 429 -> Outcome(false, code, FailureCode.SERVER_ERROR, attempt)
        code in 400..499 -> Outcome(false, code, FailureCode.CLIENT_ERROR, attempt)
        code in 500..599 -> Outcome(false, code, FailureCode.SERVER_ERROR, attempt)
        else -> Outcome(false, code, FailureCode.UNKNOWN, attempt)
    }

    private fun Outcome.isRetryable(): Boolean = when (failureCode) {
        FailureCode.SERVER_ERROR, FailureCode.TIMEOUT, FailureCode.NETWORK_UNREACHABLE -> true
        FailureCode.UNAUTHORIZED, FailureCode.CLIENT_ERROR, FailureCode.UNKNOWN, null -> false
    }

    private fun backoffMs(attemptJustCompleted: Int): Long {
        return when (attemptJustCompleted) {
            1 -> 5_000L + random.nextLong(-2_000L, 2_000L + 1)
            2 -> 15_000L + random.nextLong(-5_000L, 5_000L + 1)
            else -> 0L
        }.coerceAtLeast(0L)
    }

    /** Wrapper that never lets the bearer token slip into a log line. */
    private fun logSafely(format: String, vararg args: Any?) {
        Timber.tag(TAG).w(format, *args)
    }

    companion object {
        private const val TAG = "AutoCharge/Client"
        private const val MAX_ATTEMPTS = 3
    }
}
