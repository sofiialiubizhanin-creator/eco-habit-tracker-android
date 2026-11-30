package com.ecohabit.app.ui.analyze

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ecohabit.app.R
import com.ecohabit.app.data.DistanceInput
import com.ecohabit.app.data.parseDistanceKm
import com.ecohabit.app.domain.AnalysisError
import com.ecohabit.app.domain.EcoAnalysis
import com.ecohabit.app.domain.EcoCategory
import com.ecohabit.app.domain.InputRules
import com.ecohabit.app.ui.common.categoryEmoji
import com.ecohabit.app.ui.common.categoryName
import com.ecohabit.app.ui.theme.EcoHabitTheme
import java.util.Locale

/** Main screen connected to the ViewModel. */
@Composable
fun AnalyzeScreen(viewModel: AnalyzeViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    AnalyzeContent(
        state = state,
        onInputChange = viewModel::onInputChange,
        onDistanceChange = viewModel::onDistanceChange,
        onAnalyze = viewModel::analyze,
        onRetry = viewModel::retry,
        onSaveForLater = viewModel::saveForLater,
        modifier = modifier,
    )
}

/** Stateless UI: draws a given state. Used by the app and by the previews. */
@Composable
fun AnalyzeContent(
    state: AnalyzeUiState,
    onInputChange: (String) -> Unit,
    onDistanceChange: (String) -> Unit,
    onAnalyze: () -> Unit,
    onRetry: () -> Unit,
    onSaveForLater: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val isLoading = state.status is AnalyzeStatus.Loading

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(R.string.analyze_title), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.analyze_subtitle), style = MaterialTheme.typography.bodyMedium)

        OutlinedTextField(
            value = state.input,
            onValueChange = onInputChange,
            modifier = Modifier.fillMaxWidth(),
            enabled = !isLoading,
            label = { Text(stringResource(R.string.analyze_input_label)) },
            placeholder = { Text(stringResource(R.string.analyze_input_placeholder)) },
            supportingText = {
                Text(stringResource(R.string.analyze_counter, state.input.trim().length, InputRules.MAX_LENGTH))
            },
            isError = state.input.trim().length > InputRules.MAX_LENGTH,
            minLines = 3,
        )

        // Optional distance: makes the CO₂ estimate more accurate (mainly for transport).
        OutlinedTextField(
            value = state.distanceInput,
            onValueChange = onDistanceChange,
            modifier = Modifier.fillMaxWidth(),
            enabled = !isLoading,
            singleLine = true,
            label = { Text(stringResource(R.string.analyze_distance_label)) },
            supportingText = { Text(stringResource(R.string.analyze_distance_hint)) },
            isError = parseDistanceKm(state.distanceInput) is DistanceInput.Invalid,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        )

        Button(onClick = onAnalyze, enabled = !isLoading, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.analyze_button))
        }

        when (val status = state.status) {
            AnalyzeStatus.Idle -> Text(
                stringResource(R.string.analyze_idle_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            AnalyzeStatus.Loading -> LoadingBlock()
            is AnalyzeStatus.Success -> ResultCard(status.analysis, status.savedToHistory)
            is AnalyzeStatus.Error -> ErrorCard(status, onRetry, onSaveForLater)
        }
    }
}

@Composable
private fun LoadingBlock() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 3.dp)
        Text(stringResource(R.string.analyze_loading))
    }
}

@Composable
private fun ResultCard(analysis: EcoAnalysis, savedToHistory: Boolean) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "${categoryEmoji(analysis.category)} ${stringResource(categoryName(analysis.category))}",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            if (analysis.isEcoAction) {
                Text(
                    stringResource(R.string.result_co2, String.format(Locale.US, "%.2f", analysis.co2SavedKg)),
                    style = MaterialTheme.typography.titleMedium,
                )
            } else {
                Text(stringResource(R.string.result_not_eco), style = MaterialTheme.typography.titleMedium)
            }
            Text(stringResource(R.string.result_tip, analysis.tip), style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(R.string.result_time, String.format(Locale.US, "%.1f", analysis.processingTimeMs / 1000.0)),
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                stringResource(if (savedToHistory) R.string.result_saved else R.string.result_not_saved),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun ErrorCard(status: AnalyzeStatus.Error, onRetry: () -> Unit, onSaveForLater: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                errorMessage(status.error),
                color = MaterialTheme.colorScheme.onErrorContainer,
                style = MaterialTheme.typography.bodyLarge,
            )
            if (status.canRetry) {
                OutlinedButton(onClick = onRetry) { Text(stringResource(R.string.retry_button)) }
            }
            if (status.canSaveForLater) {
                when (status.saveForLater) {
                    SaveForLater.NotSaved, SaveForLater.Saving -> OutlinedButton(
                        onClick = onSaveForLater,
                        enabled = status.saveForLater == SaveForLater.NotSaved,
                    ) { Text(stringResource(R.string.save_for_later_button)) }
                    SaveForLater.Saved -> SaveForLaterText(R.string.save_for_later_saved)
                    SaveForLater.AlreadyWaiting -> SaveForLaterText(R.string.save_for_later_already)
                    SaveForLater.Failed -> SaveForLaterText(R.string.save_for_later_failed)
                }
            }
        }
    }
}

@Composable
private fun SaveForLaterText(@StringRes text: Int) {
    Text(stringResource(text), color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
}

/** User-friendly text for every app error (docs/api-spec.md, section 3.3). */
@Composable
private fun errorMessage(error: AnalysisError): String = when (error) {
    AnalysisError.EmptyInput -> stringResource(R.string.error_empty_input, InputRules.MIN_LENGTH)
    AnalysisError.TooLong -> stringResource(R.string.error_too_long, InputRules.MAX_LENGTH)
    AnalysisError.InvalidDistance -> stringResource(R.string.error_invalid_distance, InputRules.MAX_DISTANCE_KM)
    AnalysisError.NoConnection -> stringResource(R.string.error_no_connection)
    AnalysisError.Timeout -> stringResource(R.string.error_timeout)
    AnalysisError.InvalidResponse -> stringResource(R.string.error_invalid_response)
    AnalysisError.Unknown -> stringResource(R.string.error_unknown)
    is AnalysisError.Server -> error.message?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.error_server_generic, error.httpStatus)
}

// --- Previews: visible in Android Studio's Split/Design view, no phone needed ---

private val previewAnalysis = EcoAnalysis(EcoCategory.TRANSPORT, true, 0.85, "Try cycling three times a week.", 1240)

@Preview(showBackground = true, name = "Idle")
@Composable
private fun PreviewIdle() = PreviewContent(AnalyzeUiState())

@Preview(showBackground = true, name = "Loading")
@Composable
private fun PreviewLoading() = PreviewContent(AnalyzeUiState("Cycled to work", "5", AnalyzeStatus.Loading))

@Preview(showBackground = true, name = "Success")
@Composable
private fun PreviewSuccess() =
    PreviewContent(AnalyzeUiState("Cycled to work", "5", AnalyzeStatus.Success(previewAnalysis)))

@Preview(showBackground = true, name = "Error")
@Composable
private fun PreviewError() =
    PreviewContent(AnalyzeUiState("Cycled to work", "", AnalyzeStatus.Error(AnalysisError.NoConnection)))

@Composable
private fun PreviewContent(state: AnalyzeUiState) = EcoHabitTheme {
    AnalyzeContent(state = state, onInputChange = {}, onDistanceChange = {}, onAnalyze = {}, onRetry = {})
}
