package com.autocharge.app.data

import com.autocharge.app.domain.FailureCode
import java.io.IOException
import java.net.SocketTimeoutException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.concurrent.TimeUnit

/**
 * Single-attempt GET against the charging-point base URL.
 *
 * Used **only** by the Settings "Test connection" button (T044). It deliberately
 * bypasses [ChargingPointClient] because the retry policy + action-log writes
 * don't apply here — per [contracts/ui-contracts.md → Screen 2], a test
 * connection must NOT add to the action log.
 *
 * Implementation note: the OkHttpClient is created on demand inside
 * [testConnection] because it accepts the *unsaved* URL/key the user has typed,
 * so we can't reuse a long-lived client with a baked-in interceptor.
 */
@Singleton
class ChargingPointTester @Inject constructor() {

    data class Result(
        val success: Boolean,
        val httpStatus: Int? = null,
        val failureCode: FailureCode? = null,
    )

    suspend fun testConnection(
        url: String,
        apiKey: String,
    ): Result = withContext(Dispatchers.IO) {
        val parsed = url.trim().toHttpUrlOrNull()
            ?: return@withContext Result(false, failureCode = FailureCode.UNKNOWN)

        val client = OkHttpClient.Builder()
            .connectTimeout(CONNECT_TIMEOUT_S, TimeUnit.SECONDS)
            .readTimeout(READ_TIMEOUT_S, TimeUnit.SECONDS)
            .writeTimeout(WRITE_TIMEOUT_S, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()

        val request = Request.Builder()
            .url(parsed)
            .get()
            .apply { if (apiKey.isNotBlank()) header("Authorization", "Bearer $apiKey") }
            .header("Accept", "application/json")
            .build()

        try {
            client.newCall(request).execute().use { response ->
                val code = response.code
                when {
                    code in 200..299 -> Result(true, httpStatus = code)
                    code == 401 || code == 403 -> Result(false, code, FailureCode.UNAUTHORIZED)
                    code in 400..499 -> Result(false, code, FailureCode.CLIENT_ERROR)
                    code in 500..599 -> Result(false, code, FailureCode.SERVER_ERROR)
                    else -> Result(false, code, FailureCode.UNKNOWN)
                }
            }
        } catch (e: SocketTimeoutException) {
            Result(false, failureCode = FailureCode.TIMEOUT)
        } catch (e: IOException) {
            Result(false, failureCode = FailureCode.NETWORK_UNREACHABLE)
        }
    }

    companion object {
        private const val CONNECT_TIMEOUT_S = 5L
        private const val READ_TIMEOUT_S = 10L
        private const val WRITE_TIMEOUT_S = 10L
    }
}
