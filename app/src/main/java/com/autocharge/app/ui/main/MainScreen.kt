package com.autocharge.app.ui.main

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.autocharge.app.R
import com.autocharge.app.domain.ActionType
import com.autocharge.app.domain.OutcomeType
import com.autocharge.app.domain.ValidationError
import com.autocharge.app.monitor.BatteryMonitorServiceController
import com.autocharge.app.notification.BatteryOptimizationExemptionLauncher
import java.util.Date

object MainTestTags {
    const val SCREEN = "main_screen"
    const val OVERFLOW = "main_overflow"
    const val SWITCH = "main_switch"
    const val LOW_FIELD = "main_low"
    const val HIGH_FIELD = "main_high"
    const val SAVE_THRESHOLDS = "main_save_thresholds"
    const val THRESHOLD_ERROR = "main_threshold_error"
    const val SETTINGS_CTA = "main_settings_cta"
    const val RELIABILITY_BANNER = "main_reliability_banner"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    onOpenSettings: () -> Unit,
    viewModel: MainViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    // The ViewModel owns the persisted switch state; the side-effect of
    // starting / stopping the foreground service belongs to the screen
    // because it needs the Android Context.
    LaunchedEffect(state.switchOn, state.isConfigured) {
        if (state.switchOn && state.isConfigured) {
            BatteryMonitorServiceController.start(context)
        } else {
            BatteryMonitorServiceController.stop(context)
        }
    }
    DisposableEffect(Unit) {
        onDispose { /* service is independent of the UI lifecycle */ }
    }

    // Transient → snackbar
    val needsConfigMsg = stringResource(R.string.main_card_not_configured_body)
    val savedMsg = stringResource(R.string.main_thresholds_saved)
    val fixErrorsMsg = stringResource(R.string.validation_fix_errors_above)
    LaunchedEffect(state.transient) {
        when (state.transient) {
            MainUiState.Transient.NeedsConfiguration -> snackbarHostState.showSnackbar(needsConfigMsg)
            MainUiState.Transient.ThresholdsSaved -> snackbarHostState.showSnackbar(savedMsg)
            MainUiState.Transient.FixErrors -> snackbarHostState.showSnackbar(fixErrorsMsg)
            null -> Unit
        }
        viewModel.consumeTransient()
    }

    var overflowOpen by remember { mutableStateOf(false) }

    Scaffold(
        modifier = Modifier.testTag(MainTestTags.SCREEN),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.main_title)) },
                actions = {
                    IconButton(
                        onClick = { overflowOpen = true },
                        modifier = Modifier.testTag(MainTestTags.OVERFLOW),
                    ) { Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.main_overflow_desc)) }
                    DropdownMenu(
                        expanded = overflowOpen,
                        onDismissRequest = { overflowOpen = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_open_charger_settings)) },
                            onClick = {
                                overflowOpen = false
                                onOpenSettings()
                            },
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!state.isConfigured) {
                NotConfiguredCard(onOpenSettings = onOpenSettings)
            }
            ReliabilityBanner()
            SwitchRow(
                state = state,
                onToggle = viewModel::onToggle,
            )
            ThresholdsCard(
                state = state,
                onLowChange = viewModel::onLowChange,
                onHighChange = viewModel::onHighChange,
                onSave = viewModel::onSaveThresholds,
            )
            StatusCard(state = state)
        }
    }
}

@Composable
private fun NotConfiguredCard(onOpenSettings: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.elevatedCardColors()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.main_card_not_configured_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(text = stringResource(R.string.main_card_not_configured_body))
            Button(
                onClick = onOpenSettings,
                modifier = Modifier.testTag(MainTestTags.SETTINGS_CTA),
            ) { Text(stringResource(R.string.action_open_settings)) }
        }
    }
}

@Composable
private fun ReliabilityBanner() {
    val context = LocalContext.current
    val launcher = remember(context) { BatteryOptimizationExemptionLauncher(context) }
    var exempt by remember { mutableStateOf(launcher.isExempt()) }
    // Re-check whenever the screen becomes visible / state changes.
    LaunchedEffect(Unit) { exempt = launcher.isExempt() }
    if (exempt) return
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(MainTestTags.RELIABILITY_BANNER),
        colors = CardDefaults.elevatedCardColors(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.main_reliability_battery_optimization_active),
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(onClick = {
                launcher.requestExemption()
                exempt = launcher.isExempt()
            }) { Text(stringResource(R.string.action_open_settings)) }
        }
    }
}

@Composable
private fun SwitchRow(state: MainUiState, onToggle: (Boolean) -> Unit) {
    val desc = when {
        !state.isConfigured -> stringResource(R.string.main_switch_desc_disabled)
        state.switchOn -> stringResource(R.string.main_switch_desc_on)
        else -> stringResource(R.string.main_switch_desc_off)
    }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.main_switch_label),
                    style = MaterialTheme.typography.titleMedium,
                )
                Switch(
                    checked = state.switchOn,
                    onCheckedChange = onToggle,
                    enabled = state.canToggleSwitch,
                    modifier = Modifier.testTag(MainTestTags.SWITCH),
                )
            }
            Text(text = desc, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThresholdsCard(
    state: MainUiState,
    onLowChange: (Int) -> Unit,
    onHighChange: (Int) -> Unit,
    onSave: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = stringResource(R.string.main_thresholds_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = state.lowThreshold.toString(),
                    onValueChange = { onLowChange(it.toIntOrNull() ?: 0) },
                    label = { Text(stringResource(R.string.main_low_label)) },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Next,
                    ),
                    isError = state.thresholdError == ValidationError.LowOutOfRange ||
                        state.thresholdError == ValidationError.LowNotBelowHigh,
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag(MainTestTags.LOW_FIELD),
                )
                OutlinedTextField(
                    value = state.highThreshold.toString(),
                    onValueChange = { onHighChange(it.toIntOrNull() ?: 0) },
                    label = { Text(stringResource(R.string.main_high_label)) },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done,
                    ),
                    isError = state.thresholdError == ValidationError.HighOutOfRange ||
                        state.thresholdError == ValidationError.LowNotBelowHigh,
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag(MainTestTags.HIGH_FIELD),
                )
            }
            state.thresholdError?.let { err ->
                val msg = when (err) {
                    ValidationError.LowOutOfRange -> stringResource(R.string.validation_low_out_of_range)
                    ValidationError.HighOutOfRange -> stringResource(R.string.validation_high_out_of_range)
                    ValidationError.LowNotBelowHigh -> stringResource(R.string.validation_low_not_below_high)
                }
                Text(
                    text = msg,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag(MainTestTags.THRESHOLD_ERROR),
                )
            }
            Button(
                onClick = onSave,
                enabled = state.canSaveThresholds,
                modifier = Modifier
                    .align(Alignment.End)
                    .testTag(MainTestTags.SAVE_THRESHOLDS),
            ) { Text(stringResource(R.string.action_save)) }
        }
    }
}

@Composable
private fun StatusCard(state: MainUiState) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.main_status_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = state.lastObservedPercent?.let {
                    stringResource(R.string.main_status_battery_known, it)
                } ?: stringResource(R.string.main_status_battery_unknown),
                style = MaterialTheme.typography.bodyMedium,
            )
            val latest = state.latestAction
            val context = LocalContext.current
            val line = when {
                latest == null -> stringResource(R.string.main_status_last_action_none)
                latest.outcome == OutcomeType.SUCCESS -> stringResource(
                    R.string.main_status_last_action_success,
                    actionLabel(latest.action),
                    formatTime(context, latest.timestampMs),
                )
                else -> stringResource(
                    R.string.main_status_last_action_failure,
                    actionLabel(latest.action),
                    formatTime(context, latest.timestampMs),
                    latest.failureCode?.name?.lowercase() ?: "error",
                )
            }
            Text(text = line, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun actionLabel(type: ActionType): String = when (type) {
    ActionType.START -> stringResource(R.string.action_start)
    ActionType.STOP -> stringResource(R.string.action_stop)
}

private fun formatTime(context: android.content.Context, ms: Long): String {
    val fmt = DateFormat.getTimeFormat(context)
    return fmt.format(Date(ms))
}