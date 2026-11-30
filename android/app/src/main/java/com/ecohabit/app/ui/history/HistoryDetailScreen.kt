package com.ecohabit.app.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ecohabit.app.R
import com.ecohabit.app.domain.EcoAnalysis
import com.ecohabit.app.domain.EcoCategory
import com.ecohabit.app.domain.HistoryRecord
import com.ecohabit.app.domain.RecordStatus
import com.ecohabit.app.ui.common.categoryEmoji
import com.ecohabit.app.ui.common.categoryName
import com.ecohabit.app.ui.theme.EcoHabitTheme
import java.util.Locale

/** Full details of one saved result. Shows the data exactly as it was received (historic, read-only). */
@Composable
fun HistoryDetailScreen(
    record: HistoryRecord,
    onBack: () -> Unit,
    onDelete: () -> Unit,
    sending: Boolean = false,
    feedback: SendFeedback? = null,
    onSend: () -> Unit = {},
    onDismissFeedback: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val analysis = record.analysis
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onClick = onBack) { Text(stringResource(R.string.detail_back)) }
        feedback?.let { SendFeedbackBanner(it, onDismiss = onDismissFeedback) }

        Text(
            if (analysis == null) {
                stringResource(R.string.history_waiting_title)
            } else {
                "${categoryEmoji(analysis.category)} ${stringResource(categoryName(analysis.category))}"
            },
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Text(
            stringResource(
                if (analysis == null) R.string.detail_waiting_since else R.string.detail_saved_at,
                formatDateTime(record.time),
                stringResource(statusName(record.status)),
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.detail_input), style = MaterialTheme.typography.titleSmall)
                Text(record.inputText, style = MaterialTheme.typography.bodyLarge) // full text, not shortened
                Text(
                    record.distanceKm?.let { stringResource(R.string.detail_distance, formatKm(it)) }
                        ?: stringResource(R.string.detail_no_distance),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        if (analysis == null) {
            // WAITING: no result yet, nothing that could look like a completed analysis.
            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.detail_waiting_note), style = MaterialTheme.typography.bodyLarge)
                    SendButton(sending = sending, onSend = onSend, modifier = Modifier.fillMaxWidth())
                }
            }
        } else Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.detail_result), style = MaterialTheme.typography.titleSmall)
                Text(
                    if (analysis.isEcoAction) {
                        stringResource(R.string.result_co2, String.format(Locale.US, "%.2f", analysis.co2SavedKg))
                    } else {
                        stringResource(R.string.result_not_eco)
                    },
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(stringResource(R.string.result_tip, analysis.tip), style = MaterialTheme.typography.bodyLarge)
                Text(
                    stringResource(R.string.result_time, String.format(Locale.US, "%.1f", analysis.processingTimeMs / 1000.0)),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        if (analysis != null) {
            Text(
                stringResource(R.string.detail_historic_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        HorizontalDivider()
        OutlinedButton(
            onClick = onDelete,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.detail_delete))
        }
    }
}

@Preview(showBackground = true, name = "History: details")
@Composable
private fun PreviewDetail() = EcoHabitTheme {
    HistoryDetailScreen(
        HistoryRecord(
            1, 1_764_500_000_000, "Walked to university instead of taking a taxi", 2.0,
            EcoAnalysis(EcoCategory.TRANSPORT, true, 0.3, "Keep walking!", 900), RecordStatus.COMPLETE,
        ),
        onBack = {}, onDelete = {},
    )
}
