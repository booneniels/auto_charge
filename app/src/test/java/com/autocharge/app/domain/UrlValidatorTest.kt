package com.autocharge.app.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class UrlValidatorTest {

    @Test
    fun `empty input returns Empty`() {
        assertEquals(UrlValidator.Result.Empty, UrlValidator.validate(null))
        assertEquals(UrlValidator.Result.Empty, UrlValidator.validate(""))
        assertEquals(UrlValidator.Result.Empty, UrlValidator.validate("   "))
    }

    @Test
    fun `malformed input returns Malformed`() {
        assertEquals(UrlValidator.Result.Malformed, UrlValidator.validate("not a url"))
        assertEquals(UrlValidator.Result.Malformed, UrlValidator.validate("foo"))
    }

    @Test
    fun `http scheme is accepted`() {
        val r = UrlValidator.validate("http://example.com")
        assertTrue(r is UrlValidator.Result.Valid)
        assertEquals("http://example.com", (r as UrlValidator.Result.Valid).normalized)
    }

    @Test
    fun `unsupported scheme is rejected`() {
        // OkHttp's HttpUrl parser only accepts http and https, so non-http(s)
        // schemes are surfaced as Malformed (the UnsupportedScheme branch is
        // a defensive fallback for any future parser that returns non-null).
        assertEquals(
            UrlValidator.Result.Malformed,
            UrlValidator.validate("ftp://example.com"),
        )
    }

    @Test
    fun `well-formed https url is accepted and trimmed`() {
        val r = UrlValidator.validate("  https://charger.example.com/api/  ")
        assertTrue(r is UrlValidator.Result.Valid)
        assertEquals("https://charger.example.com/api", (r as UrlValidator.Result.Valid).normalized)
    }
}
