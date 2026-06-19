package com.autocharge.app.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.autocharge.app.data.ActionLogRepository
import com.autocharge.app.data.ConfigRepository
import com.autocharge.app.data.SecretRepository
import com.autocharge.app.domain.ChargingActionEvent
import com.autocharge.app.domain.MonitoringConfig
import com.autocharge.app.domain.ValidationError
import com.autocharge.app.domain.validateThresholds
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class MainViewModel @Inject constructor(
    private val configRepository: ConfigRepository,
    private val actionLogRepository: ActionLogRepository,
    private val secretRepository: SecretRepository,
) : ViewModel() {

    // The persisted config drives both the on/off switch and the threshold fields.
    private val configState: StateFlow<MonitoringConfig> = configRepository.config
        .stateIn(viewModelScope, SharingStarted.Eagerly, MonitoringConfig())

    private val latestActionState: StateFlow<ChargingActionEvent?> = actionLogRepository.latest
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _hasApiKey = MutableStateFlow(false)
    private val _draftLow = MutableStateFlow<Int?>(null)
    private val _draftHigh = MutableStateFlow<Int?>(null)
    private val _isSavingThresholds = MutableStateFlow(false)
    private val _transient = MutableStateFlow<MainUiState.Transient?>(null)

    init {
        viewModelScope.launch { _hasApiKey.value = secretRepository.hasApiKey() }
        // Whenever the persisted config changes (e.g., Settings saved a URL),
        // refresh the API-key marker.
        configRepository.config
            .onEach { _hasApiKey.value = secretRepository.hasApiKey() }
            .launchIn(viewModelScope)
    }

    val uiState: StateFlow<MainUiState> = combine(
        configState,
        latestActionState,
        _hasApiKey,
        combine(_draftLow, _draftHigh, _isSavingThresholds, _transient) { l, h, s, t ->
            DraftBucket(l, h, s, t)
        },
    ) { config, latest, _, draft ->
        // Both URLs are required; the API key is optional.
        val isConfigured = config.isFullyConfigured
        val effectiveLow = draft.draftLow ?: config.lowThreshold
        val effectiveHigh = draft.draftHigh ?: config.highThreshold
        val error = validateThresholds(effectiveLow, effectiveHigh)
        MainUiState(
            isConfigured = isConfigured,
            switchOn = config.enabled,
            lowThreshold = effectiveLow,
            highThreshold = effectiveHigh,
            lastObservedPercent = config.lastObservedPercent,
            latestAction = latest,
            thresholdError = error,
            isDirty = draft.draftLow != null || draft.draftHigh != null,
            isSavingThresholds = draft.isSaving,
            transient = draft.transient,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MainUiState(),
    )

    fun onToggle(enabled: Boolean) {
        viewModelScope.launch {
            val cfg = configRepository.config.first()
            if (enabled && !cfg.isFullyConfigured) {
                _transient.value = MainUiState.Transient.NeedsConfiguration
                return@launch
            }
            configRepository.setEnabled(enabled)
        }
    }

    fun onLowChange(value: Int) {
        _draftLow.value = value
    }

    fun onHighChange(value: Int) {
        _draftHigh.value = value
    }

    fun onSaveThresholds() {
        viewModelScope.launch {
            val current = uiState.value
            if (current.thresholdError != null) {
                _transient.value = MainUiState.Transient.FixErrors
                return@launch
            }
            _isSavingThresholds.value = true
            configRepository.setThresholds(current.lowThreshold, current.highThreshold)
            _draftLow.value = null
            _draftHigh.value = null
            _isSavingThresholds.value = false
            _transient.value = MainUiState.Transient.ThresholdsSaved
        }
    }

    fun consumeTransient() {
        _transient.value = null
    }
}

private data class DraftBucket(
    val draftLow: Int?,
    val draftHigh: Int?,
    val isSaving: Boolean,
    val transient: MainUiState.Transient?,
)

data class MainUiState(
    val isConfigured: Boolean = false,
    val switchOn: Boolean = false,
    val lowThreshold: Int = MonitoringConfig.DEFAULT_LOW,
    val highThreshold: Int = MonitoringConfig.DEFAULT_HIGH,
    val lastObservedPercent: Int? = null,
    val latestAction: ChargingActionEvent? = null,
    val thresholdError: ValidationError? = null,
    val isDirty: Boolean = false,
    val isSavingThresholds: Boolean = false,
    val transient: Transient? = null,
) {
    val canToggleSwitch: Boolean get() = isConfigured
    val canSaveThresholds: Boolean
        get() = isDirty && thresholdError == null && !isSavingThresholds

    sealed interface Transient {
        data object NeedsConfiguration : Transient
        data object FixErrors : Transient
        data object ThresholdsSaved : Transient
    }
}
