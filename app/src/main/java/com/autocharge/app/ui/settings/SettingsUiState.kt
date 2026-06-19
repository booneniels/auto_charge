package com.autocharge.app.ui.settings

import com.autocharge.app.domain.UrlValidator

/**
 * Snapshot of the Settings screen rendered by [SettingsScreen].
 *
 * The state matrix in [contracts/ui-contracts.md → Screen 2] collapses to four
 * top-level cases:
 *
 *  - [Loading]              — DataStore + secret first read in progress
 *  - [Empty]                — no previously saved values; Save disabled
 *  - [Content]              — values previously saved
 *  - [Content] + errors     — Content state with at least one inline error
 */
data class SettingsUiState(
    val phase: Phase = Phase.Loading,
    val startUrl: String = "",
    val stopUrl: String = "",
    val apiKey: String = "",
    val apiKeyRevealed: Boolean = false,
    val hasPersistedKey: Boolean = false,
    val startUrlError: UrlError? = null,
    val stopUrlError: UrlError? = null,
    val apiKeyError: ApiKeyError? = null,
    val isDirty: Boolean = false,
    val isSaving: Boolean = false,
    val isTesting: Boolean = false,
    val transient: TransientMessage? = null,
) {

    enum class Phase { Loading, Empty, Content }

    enum class UrlError { Empty, UnsupportedScheme, Malformed }
    enum class ApiKeyError { Empty }

    sealed interface TransientMessage {
        data object Saved : TransientMessage
        data object Cleared : TransientMessage
        data object TestSuccess : TransientMessage
        data class TestFailure(val reason: String) : TransientMessage
        data object FixErrorsAbove : TransientMessage
    }

    /** Save is enabled iff both URLs are valid and at least one field changed. */
    val canSave: Boolean
        get() = !isSaving &&
            isDirty &&
            startUrlError == null &&
            stopUrlError == null &&
            startUrl.isNotBlank() &&
            stopUrl.isNotBlank()

    /** Test connection (fires the START URL) is enabled iff it parses. */
    val canTest: Boolean
        get() = !isTesting &&
            !isSaving &&
            startUrlError == null &&
            startUrl.isNotBlank()

    /** Clear button only meaningful once something is persisted. */
    val canClear: Boolean
        get() = phase == Phase.Content && !isSaving
}

internal fun urlErrorOf(result: UrlValidator.Result): SettingsUiState.UrlError? = when (result) {
    is UrlValidator.Result.Valid -> null
    UrlValidator.Result.Empty -> SettingsUiState.UrlError.Empty
    UrlValidator.Result.UnsupportedScheme -> SettingsUiState.UrlError.UnsupportedScheme
    UrlValidator.Result.Malformed -> SettingsUiState.UrlError.Malformed
}

/** API key is optional; we keep this hook so the field can still surface a
 * future per-key validation rule without changing call sites. */
internal fun apiKeyErrorOf(@Suppress("UNUSED_PARAMETER") value: String): SettingsUiState.ApiKeyError? = null
