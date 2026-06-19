package com.autocharge.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.autocharge.app.data.ChargingPointTester
import com.autocharge.app.data.ConfigRepository
import com.autocharge.app.data.SecretRepository
import com.autocharge.app.domain.FailureCode
import com.autocharge.app.domain.UrlValidator
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Drives Screen 2 (Charger Settings). Pulls the persisted URL from
 * [ConfigRepository], the API-key marker (not the value) from [SecretRepository]
 * — never holds the persisted key value in state — and exposes intents for the
 * Save / Clear / Test buttons.
 *
 * Per [contracts/ui-contracts.md → Screen 2], the in-memory copy of any newly
 * typed API key is cleared on [onCleared] so it doesn't outlive the screen.
 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val configRepository: ConfigRepository,
    private val secretRepository: SecretRepository,
    private val tester: ChargingPointTester,
) : ViewModel() {

    private val _state = MutableStateFlow(SettingsUiState())
    val state: StateFlow<SettingsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val cfg = configRepository.config.first()
            val savedStart = cfg.startUrl.orEmpty()
            val savedStop = cfg.stopUrl.orEmpty()
            val hasKey = secretRepository.hasApiKey()
            _state.update {
                it.copy(
                    phase = if (savedStart.isBlank() && savedStop.isBlank() && !hasKey) {
                        SettingsUiState.Phase.Empty
                    } else {
                        SettingsUiState.Phase.Content
                    },
                    startUrl = savedStart,
                    stopUrl = savedStop,
                    apiKey = "",
                    hasPersistedKey = hasKey,
                    isDirty = false,
                )
            }
        }
    }

    fun onStartUrlChange(value: String) {
        _state.update { current ->
            val err = urlErrorOf(UrlValidator.validate(value))
            current.copy(
                startUrl = value,
                startUrlError = err.takeIf { value.isNotBlank() || current.isDirty },
                isDirty = true,
                transient = null,
            )
        }
    }

    fun onStopUrlChange(value: String) {
        _state.update { current ->
            val err = urlErrorOf(UrlValidator.validate(value))
            current.copy(
                stopUrl = value,
                stopUrlError = err.takeIf { value.isNotBlank() || current.isDirty },
                isDirty = true,
                transient = null,
            )
        }
    }

    fun onApiKeyChange(value: String) {
        _state.update { current ->
            current.copy(
                apiKey = value,
                apiKeyError = apiKeyErrorOf(value)
                    ?.takeIf { value.isNotBlank() || current.isDirty },
                isDirty = true,
                transient = null,
            )
        }
    }

    fun onApiKeyVisibilityToggle() {
        _state.update { it.copy(apiKeyRevealed = !it.apiKeyRevealed) }
    }

    fun onSave(onDone: () -> Unit = {}) {
        val snapshot = _state.value
        val startResult = UrlValidator.validate(snapshot.startUrl)
        val stopResult = UrlValidator.validate(snapshot.stopUrl)
        val startErr = urlErrorOf(startResult)
        val stopErr = urlErrorOf(stopResult)
        if (startErr != null || stopErr != null) {
            _state.update {
                it.copy(
                    startUrlError = startErr,
                    stopUrlError = stopErr,
                    transient = SettingsUiState.TransientMessage.FixErrorsAbove,
                )
            }
            return
        }
        val normalizedStart = (startResult as UrlValidator.Result.Valid).normalized
        val normalizedStop = (stopResult as UrlValidator.Result.Valid).normalized
        viewModelScope.launch {
            _state.update { it.copy(isSaving = true) }
            configRepository.setUrls(normalizedStart, normalizedStop)
            if (snapshot.apiKey.isNotBlank()) {
                secretRepository.setApiKey(snapshot.apiKey)
            }
            _state.update {
                it.copy(
                    startUrl = normalizedStart,
                    stopUrl = normalizedStop,
                    apiKey = "",
                    isDirty = false,
                    isSaving = false,
                    phase = SettingsUiState.Phase.Content,
                    hasPersistedKey = snapshot.hasPersistedKey || snapshot.apiKey.isNotBlank(),
                    transient = SettingsUiState.TransientMessage.Saved,
                )
            }
            onDone()
        }
    }

    fun onClear(onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _state.update { it.copy(isSaving = true) }
            configRepository.setUrls(null, null)
            configRepository.setEnabled(false)
            secretRepository.setApiKey(null)
            _state.update {
                SettingsUiState(
                    phase = SettingsUiState.Phase.Empty,
                    transient = SettingsUiState.TransientMessage.Cleared,
                )
            }
            onDone()
        }
    }

    fun onTestConnection() {
        val snapshot = _state.value
        if (!snapshot.canTest) return
        viewModelScope.launch {
            _state.update { it.copy(isTesting = true, transient = null) }
            // Prefer the freshly typed key; otherwise fall back to whatever
            // is persisted so the test runs against the user's real config.
            val effectiveKey = if (snapshot.apiKey.isNotBlank()) {
                snapshot.apiKey
            } else {
                secretRepository.apiKey().orEmpty()
            }
            val result = tester.testConnection(snapshot.startUrl.trim(), effectiveKey)
            val message = if (result.success) {
                SettingsUiState.TransientMessage.TestSuccess
            } else {
                SettingsUiState.TransientMessage.TestFailure(
                    reason = describeFailure(result.failureCode, result.httpStatus),
                )
            }
            _state.update { it.copy(isTesting = false, transient = message) }
        }
    }

    fun consumeTransient() {
        _state.update { it.copy(transient = null) }
    }

    override fun onCleared() {
        super.onCleared()
        _state.value = _state.value.copy(apiKey = "")
    }

    private fun describeFailure(code: FailureCode?, httpStatus: Int?): String = when (code) {
        FailureCode.NETWORK_UNREACHABLE -> "network unreachable"
        FailureCode.TIMEOUT -> "timed out"
        FailureCode.UNAUTHORIZED -> "unauthorized (${httpStatus ?: 401})"
        FailureCode.CLIENT_ERROR -> "HTTP ${httpStatus ?: 0}"
        FailureCode.SERVER_ERROR -> "HTTP ${httpStatus ?: 0}"
        FailureCode.UNKNOWN, null -> "unknown error"
    }
}
