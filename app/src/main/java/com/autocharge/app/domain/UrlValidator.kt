package com.autocharge.app.domain

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Validates a user-supplied charging-point base URL.
 *
 * Rules:
 *  - non-blank
 *  - parses as a well-formed [HttpUrl]
 *  - scheme MUST be `http` or `https`
 */
object UrlValidator {

    sealed interface Result {
        data class Valid(val normalized: String) : Result
        data object Empty : Result
        data object Malformed : Result
        data object UnsupportedScheme : Result
    }

    fun validate(raw: String?): Result {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return Result.Empty
        val url = trimmed.toHttpUrlOrNull() ?: return Result.Malformed
        if (url.scheme != "https" && url.scheme != "http") return Result.UnsupportedScheme
        return Result.Valid(url.toString().trimEnd('/'))
    }
}
