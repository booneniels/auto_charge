package com.autocharge.app.observability

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RedactingReleaseTreeTest {

    @Test
    fun `Authorization header value is redacted`() {
        val input = "request headers: Authorization: Bearer secret-token-12345 X-Other: ok"
        val out = RedactingReleaseTree.redact(input)
        assertFalse(out.contains("secret-token-12345"), "raw token must not appear: $out")
        assertTrue(out.contains("[REDACTED]"), "redacted marker missing: $out")
    }

    @Test
    fun `bare bearer-prefixed token is redacted`() {
        val input = "got Bearer abc.def.ghi back"
        val out = RedactingReleaseTree.redact(input)
        assertFalse(out.contains("abc.def.ghi"))
    }

    @Test
    fun `api_key query parameter is redacted`() {
        val input = "https://charger.local/charge/start?api_key=topsecret&foo=bar"
        val out = RedactingReleaseTree.redact(input)
        assertFalse(out.contains("topsecret"))
        assertTrue(out.contains("foo=bar"))
    }

    @Test
    fun `apikey JSON-ish blob is redacted`() {
        val input = """{"apikey":"plaintext","other":"keep"}"""
        val out = RedactingReleaseTree.redact(input)
        assertFalse(out.contains("plaintext"))
        assertTrue(out.contains("keep"))
    }

    @Test
    fun `non-sensitive message passes through unchanged`() {
        val msg = "Threshold crossing evaluated: 19% -> Start (was Between)"
        assertTrue(RedactingReleaseTree.redact(msg) == msg)
    }
}
