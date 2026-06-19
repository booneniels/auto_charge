package com.autocharge.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.autocharge.app.R

object SettingsTestTags {
    const val SCREEN = "settings_screen"
    const val LOADING = "settings_loading"
    const val START_URL_FIELD = "settings_start_url"
    const val START_URL_ERROR = "settings_start_url_error"
    const val STOP_URL_FIELD = "settings_stop_url"
    const val STOP_URL_ERROR = "settings_stop_url_error"
    const val API_KEY_FIELD = "settings_api_key"
    const val API_KEY_ERROR = "settings_api_key_error"
    const val API_KEY_TOGGLE = "settings_api_key_toggle"
    const val SAVE_BUTTON = "settings_save"
    const val CLEAR_BUTTON = "settings_clear"
    const val TEST_BUTTON = "settings_test"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onNavigateBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    var showTestConfirm by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }

    // Transient messages → snackbar / inline rendering
    val savedMsg = stringResource(R.string.settings_saved_snackbar)
    val clearedMsg = stringResource(R.string.settings_cleared_snackbar)
    val fixErrorsMsg = stringResource(R.string.validation_fix_errors_above)
    val testSuccessMsg = stringResource(R.string.settings_test_success)
    val testFailurePrefix = stringResource(R.string.settings_test_failure_prefix, "")
    LaunchedEffect(state.transient) {
        when (val t = state.transient) {
            SettingsUiState.TransientMessage.Saved -> {
                snackbarHostState.showSnackbar(savedMsg)
                viewModel.consumeTransient()
            }
            SettingsUiState.TransientMessage.Cleared -> {
                snackbarHostState.showSnackbar(clearedMsg)
                viewModel.consumeTransient()
            }
            SettingsUiState.TransientMessage.FixErrorsAbove -> {
                snackbarHostState.showSnackbar(fixErrorsMsg)
                viewModel.consumeTransient()
            }
            SettingsUiState.TransientMessage.TestSuccess -> {
                snackbarHostState.showSnackbar(testSuccessMsg)
                viewModel.consumeTransient()
            }
            is SettingsUiState.TransientMessage.TestFailure -> {
                snackbarHostState.showSnackbar("$testFailurePrefix${t.reason}")
                viewModel.consumeTransient()
            }
            null -> Unit
        }
    }

    Scaffold(
        modifier = Modifier.testTag(SettingsTestTags.SCREEN),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = stringResource(R.string.action_cancel))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            when (state.phase) {
                SettingsUiState.Phase.Loading -> CircularProgressIndicator(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .testTag(SettingsTestTags.LOADING),
                )
                else -> SettingsForm(
                    state = state,
                    onStartUrlChange = viewModel::onStartUrlChange,
                    onStopUrlChange = viewModel::onStopUrlChange,
                    onApiKeyChange = viewModel::onApiKeyChange,
                    onApiKeyVisibilityToggle = viewModel::onApiKeyVisibilityToggle,
                    onSaveClick = { viewModel.onSave(onDone = onNavigateBack) },
                    onClearClick = { showClearConfirm = true },
                    onTestClick = { showTestConfirm = true },
                )
            }
        }
    }

    if (showTestConfirm) {
        AlertDialog(
            onDismissRequest = { showTestConfirm = false },
            title = { Text(stringResource(R.string.settings_test_confirm_title)) },
            text = { Text(stringResource(R.string.settings_test_confirm_body)) },
            confirmButton = {
                TextButton(onClick = {
                    showTestConfirm = false
                    viewModel.onTestConnection()
                }) { Text(stringResource(R.string.action_test_connection)) }
            },
            dismissButton = {
                TextButton(onClick = { showTestConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text(stringResource(R.string.settings_clear_confirm_title)) },
            text = { Text(stringResource(R.string.settings_clear_confirm_body)) },
            confirmButton = {
                TextButton(onClick = {
                    showClearConfirm = false
                    viewModel.onClear(onDone = onNavigateBack)
                }) { Text(stringResource(R.string.action_clear)) }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsForm(
    state: SettingsUiState,
    onStartUrlChange: (String) -> Unit,
    onStopUrlChange: (String) -> Unit,
    onApiKeyChange: (String) -> Unit,
    onApiKeyVisibilityToggle: () -> Unit,
    onSaveClick: () -> Unit,
    onClearClick: () -> Unit,
    onTestClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        UrlField(
            value = state.startUrl,
            error = state.startUrlError,
            labelRes = R.string.settings_start_url_label,
            fieldTag = SettingsTestTags.START_URL_FIELD,
            errorTag = SettingsTestTags.START_URL_ERROR,
            onValueChange = onStartUrlChange,
        )
        UrlField(
            value = state.stopUrl,
            error = state.stopUrlError,
            labelRes = R.string.settings_stop_url_label,
            fieldTag = SettingsTestTags.STOP_URL_FIELD,
            errorTag = SettingsTestTags.STOP_URL_ERROR,
            onValueChange = onStopUrlChange,
        )
        ApiKeyField(
            value = state.apiKey,
            revealed = state.apiKeyRevealed,
            error = state.apiKeyError,
            hasPersistedKey = state.hasPersistedKey,
            onValueChange = onApiKeyChange,
            onVisibilityToggle = onApiKeyVisibilityToggle,
        )

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(
                onClick = onTestClick,
                enabled = state.canTest,
                modifier = Modifier
                    .weight(1f)
                    .testTag(SettingsTestTags.TEST_BUTTON),
            ) {
                if (state.isTesting) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Text(stringResource(R.string.action_test_connection))
                }
            }
            if (state.phase == SettingsUiState.Phase.Content) {
                OutlinedButton(
                    onClick = onClearClick,
                    enabled = state.canClear,
                    modifier = Modifier
                        .weight(1f)
                        .testTag(SettingsTestTags.CLEAR_BUTTON),
                ) { Text(stringResource(R.string.action_clear)) }
            }
        }
        Button(
            onClick = onSaveClick,
            enabled = state.canSave,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(SettingsTestTags.SAVE_BUTTON),
        ) {
            if (state.isSaving) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
                Text(stringResource(R.string.action_save))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UrlField(
    value: String,
    error: SettingsUiState.UrlError?,
    labelRes: Int,
    fieldTag: String,
    errorTag: String,
    onValueChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(fieldTag),
        label = { Text(stringResource(labelRes)) },
        supportingText = {
            val errText = when (error) {
                SettingsUiState.UrlError.Empty -> stringResource(R.string.validation_url_empty)
                SettingsUiState.UrlError.UnsupportedScheme -> stringResource(R.string.validation_url_unsupported_scheme)
                SettingsUiState.UrlError.Malformed -> stringResource(R.string.validation_url_malformed)
                null -> stringResource(R.string.settings_url_helper)
            }
            Text(text = errText, modifier = Modifier.testTag(errorTag))
        },
        isError = error != null,
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Uri,
            imeAction = ImeAction.Next,
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ApiKeyField(
    value: String,
    revealed: Boolean,
    error: SettingsUiState.ApiKeyError?,
    hasPersistedKey: Boolean,
    onValueChange: (String) -> Unit,
    onVisibilityToggle: () -> Unit,
) {
    val placeholder = if (hasPersistedKey && value.isEmpty()) {
        // Per ui-contracts: when content is loaded, the key field reads as
        // masked rather than showing the real value.
        "••••••••"
    } else {
        ""
    }
    val toggleDescription = stringResource(
        if (revealed) R.string.settings_api_key_hide else R.string.settings_api_key_show,
    )
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(SettingsTestTags.API_KEY_FIELD),
        label = { Text(stringResource(R.string.settings_api_key_label)) },
        placeholder = { if (placeholder.isNotEmpty()) Text(placeholder) },
        supportingText = if (error != null) {
            {
                Text(
                    text = stringResource(R.string.validation_api_key_empty),
                    modifier = Modifier.testTag(SettingsTestTags.API_KEY_ERROR),
                )
            }
        } else {
            null
        },
        isError = error != null,
        singleLine = true,
        visualTransformation = if (revealed) {
            VisualTransformation.None
        } else {
            PasswordVisualTransformation()
        },
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            imeAction = ImeAction.Done,
        ),
        trailingIcon = {
            IconButton(
                onClick = onVisibilityToggle,
                modifier = Modifier
                    .testTag(SettingsTestTags.API_KEY_TOGGLE)
                    .semantics { contentDescription = toggleDescription },
            ) {
                Icon(
                    imageVector = if (revealed) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    contentDescription = toggleDescription,
                )
            }
        },
    )
}
