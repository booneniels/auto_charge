package com.autocharge.app.data

import com.autocharge.app.di.Sleeper
import com.autocharge.app.domain.ActionType
import com.autocharge.app.domain.FailureCode
import com.autocharge.app.domain.MonitoringConfig
import io.mockk.coEvery
import io.mockk.mockk
import java.util.concurrent.TimeUnit
import kotlin.random.Random
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class ChargingPointClientTest {

    private lateinit var server: MockWebServer
    private lateinit var config: ConfigRepository
    private lateinit var secret: SecretRepository

    @BeforeEach
    fun setUp() {
        server = MockWebServer()
        server.start()
        config = mockk(relaxed = true)
        secret = mockk(relaxed = true)
        coEvery { config.config } returns MutableStateFlow(
            MonitoringConfig(
                startUrl = server.url("/charge/start").toString(),
                stopUrl = server.url("/charge/stop").toString(),
            ),
        )
        coEvery { secret.apiKey() } returns "test-token"
    }

    @AfterEach
    fun tearDown() {
        server.shutdown()
    }

    private fun newClient(maxBackoffMs: Long = 0L): ChargingPointClient =
        ChargingPointClient(
            client = OkHttpClient.Builder()
                .connectTimeout(1, TimeUnit.SECONDS)
                .readTimeout(1, TimeUnit.SECONDS)
                .writeTimeout(1, TimeUnit.SECONDS)
                .retryOnConnectionFailure(false)
                .build(),
            configRepository = config,
            secretRepository = secret,
            sleeper = Sleeper { /* zero-out backoff in tests */ },
            random = Random(42),
        )

    @Test
    fun `start success sends bearer header and hits the start URL verbatim`() = runTest {
        server.enqueue(MockResponse().setResponseCode(200))
        val outcome = newClient().dispatch(ActionType.START, triggerPercent = 18)
        assertTrue(outcome.success)
        assertEquals(1, outcome.attempts)
        assertEquals(200, outcome.httpStatus)
        val req = server.takeRequest()
        assertEquals("GET", req.method)
        assertEquals("/charge/start", req.path)
        assertEquals("Bearer test-token", req.getHeader("Authorization"))
        assertEquals(0L, req.bodySize)
    }

    @Test
    fun `stop success hits the stop URL verbatim`() = runTest {
        server.enqueue(MockResponse().setResponseCode(204))
        val outcome = newClient().dispatch(ActionType.STOP, triggerPercent = 82)
        assertTrue(outcome.success)
        val req = server.takeRequest()
        assertEquals("GET", req.method)
        assertEquals("/charge/stop", req.path)
    }

    @Test
    fun `401 returns UNAUTHORIZED after a single attempt`() = runTest {
        server.enqueue(MockResponse().setResponseCode(401))
        val outcome = newClient().dispatch(ActionType.START, 50)
        assertFalse(outcome.success)
        assertEquals(1, outcome.attempts)
        assertEquals(FailureCode.UNAUTHORIZED, outcome.failureCode)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `400 returns CLIENT_ERROR after a single attempt`() = runTest {
        server.enqueue(MockResponse().setResponseCode(400))
        val outcome = newClient().dispatch(ActionType.START, 50)
        assertFalse(outcome.success)
        assertEquals(1, outcome.attempts)
        assertEquals(FailureCode.CLIENT_ERROR, outcome.failureCode)
    }

    @Test
    fun `503 returns SERVER_ERROR after THREE attempts`() = runTest {
        repeat(3) { server.enqueue(MockResponse().setResponseCode(503)) }
        val outcome = newClient().dispatch(ActionType.START, 50)
        assertFalse(outcome.success)
        assertEquals(3, outcome.attempts)
        assertEquals(FailureCode.SERVER_ERROR, outcome.failureCode)
        assertEquals(3, server.requestCount)
    }

    @Test
    fun `503 then 200 succeeds on second attempt`() = runTest {
        server.enqueue(MockResponse().setResponseCode(503))
        server.enqueue(MockResponse().setResponseCode(200))
        val outcome = newClient().dispatch(ActionType.START, 50)
        assertTrue(outcome.success)
        assertEquals(2, outcome.attempts)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun `missing API key sends the request without an Authorization header`() = runTest {
        coEvery { secret.apiKey() } returns null
        server.enqueue(MockResponse().setResponseCode(200))
        val outcome = newClient().dispatch(ActionType.START, 50)
        assertTrue(outcome.success)
        assertEquals(1, outcome.attempts)
        assertEquals(1, server.requestCount)
        val req = server.takeRequest()
        assertNull(req.getHeader("Authorization"))
    }

    @Test
    fun `missing URL short-circuits to UNKNOWN with zero attempts`() = runTest {
        coEvery { config.config } returns MutableStateFlow(MonitoringConfig())
        val outcome = newClient().dispatch(ActionType.START, 50)
        assertFalse(outcome.success)
        assertEquals(0, outcome.attempts)
        assertEquals(FailureCode.UNKNOWN, outcome.failureCode)
        assertNotNull(outcome)
    }

    @Test
    fun `429 is treated as SERVER_ERROR and retried`() = runTest {
        repeat(3) { server.enqueue(MockResponse().setResponseCode(429)) }
        val outcome = newClient().dispatch(ActionType.START, 50)
        assertEquals(3, outcome.attempts)
        assertEquals(FailureCode.SERVER_ERROR, outcome.failureCode)
    }
}
