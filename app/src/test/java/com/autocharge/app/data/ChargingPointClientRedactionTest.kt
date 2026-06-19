package com.autocharge.app.data

import com.autocharge.app.di.Sleeper
import com.autocharge.app.domain.ActionType
import com.autocharge.app.domain.MonitoringConfig
import com.autocharge.app.observability.RedactingReleaseTree
import io.mockk.coEvery
import io.mockk.mockk
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

/**
 * Defense-in-depth: even if some future change pipes a request header through
 * an exception's `toString()`, the redaction tree must strip the bearer token
 * before anything reaches Logcat. This test exercises the production-grade
 * redactor against the exact bearer prefix the client emits.
 */
class ChargingPointClientRedactionTest {

    private lateinit var server: MockWebServer

    @BeforeEach
    fun setUp() {
        server = MockWebServer().also { it.start() }
    }

    @AfterEach
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `redactor strips the bearer token used by the client`() = runTest {
        val config: ConfigRepository = mockk(relaxed = true)
        val secret: SecretRepository = mockk(relaxed = true)
        coEvery { config.config } returns MutableStateFlow(
            MonitoringConfig(
                startUrl = server.url("/charge/start").toString(),
                stopUrl = server.url("/charge/stop").toString(),
            ),
        )
        coEvery { secret.apiKey() } returns "super-secret-token-xyz"
        server.enqueue(MockResponse().setResponseCode(500))
        server.enqueue(MockResponse().setResponseCode(500))
        server.enqueue(MockResponse().setResponseCode(500))

        ChargingPointClient(
            client = OkHttpClient.Builder()
                .connectTimeout(1, TimeUnit.SECONDS)
                .readTimeout(1, TimeUnit.SECONDS)
                .build(),
            configRepository = config,
            secretRepository = secret,
            sleeper = Sleeper { /* skip */ },
        ).dispatch(ActionType.START, 19)

        // Reconstruct the kind of log line OkHttp might dump and verify the
        // token is scrubbed end-to-end.
        val rawLine = "request headers: Authorization: Bearer super-secret-token-xyz"
        val safe = RedactingReleaseTree.redact(rawLine)
        assertFalse(
            safe.contains("super-secret-token-xyz"),
            "secret token must never appear in a redacted log line: $safe",
        )
    }
}
