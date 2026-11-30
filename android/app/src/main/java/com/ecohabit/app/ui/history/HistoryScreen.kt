package com.ecohabit.app.ui.history

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ecohabit.app.R
import com.ecohabit.app.domain.EcoAnalysis
import com.ecohabit.app.domain.EcoCategory
import com.ecohabit.app.domain.HistoryRecord
import com.ecohabit.app.domain.RecordStatus
import com.ecohabit.app.ui.common.categoryEmoji
import com.ecohabit.app.ui.common.categoryName
import com.ecohabit.app.ui.theme.EcoHabitTheme
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(viewModel: HistoryViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val openRecord by viewModel.openRecord.collectAsStateWithLifecycle()
    val pending by viewModel.pendingConfirmation.collectAsStateWithLifecycle()
    val sending by viewModel.sending.collectAsStateWithLifecycle()
    val feedback by viewModel.sendFeedback.collectAsStateWithLifecycle()

    val record = openRecord
    if (record != null) {
        HistoryDetailScreen(
            record = record,
            onBack = viewModel::closeDetails,
            onDelete = { viewModel.requestDelete(record.id) },
            sending = record.id in sending,
            feedback = feedback?.takeIf { it.recordId == record.id },
            onSend = { viewModel.send(record.id) },
            onDismissFeedback = viewModel::dismissSendFeedback,
            modifier = modifier,
        )
    } else {
        HistoryContent(
            state,
            onOpenRecord = viewModel::open,
            onClearAll = viewModel::requestClearAll,
            sending = sending,
            feedback = feedback,
            onSend = viewModel::send,
            onDismissFeedback = viewModel::dismissSendFeedback,
            modifier = modifier,
        )
    }

    pending?.let { action ->
        ConfirmDialog(action, onConfirm = viewModel::confirm, onDismiss = viewModel::cancelConfirmation)
    }
}

/** Mandatory confirmation before deleting anything. */
@Composable
private fun ConfirmDialog(action: PendingConfirmation, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val (title, text) = when (action) {
        is PendingConfirmation.DeleteOne -> R.string.confirm_delete_title to R.string.confirm_delete_text
        PendingConfirmation.ClearAll -> R.string.confirm_clear_title to R.string.confirm_clear_text
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = { Text(stringResource(text)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.confirm_delete_button), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.confirm_cancel)) } },
    )
}

/** Stateless UI of the History tab. */
@Composable
fun HistoryContent(
    state: HistoryUiState,
    onOpenRecord: (Long) -> Unit,
    onClearAll: () -> Unit,
    sending: Set<Long> = emptySet(),
    feedback: SendFeedback? = null,
    onSend: (Long) -> Unit = {},
    onDismissFeedback: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    when (state) {
        HistoryUiState.Loading -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        HistoryUiState.Empty -> Box(modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
            Text(
                stringResource(R.string.history_empty),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        is HistoryUiState.Content -> LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.history_title, state.records.size), style = MaterialTheme.typography.headlineSmall)
                    TextButton(onClick = onClearAll) {
                        Text(stringResource(R.string.history_clear_all), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            feedback?.let { item { SendFeedbackBanner(it, onDismiss = onDismissFeedback) } }
            items(state.records, key = { it.id }) { record ->
                HistoryItem(
                    record,
                    onClick = { onOpenRecord(record.id) },
                    sending = record.id in sending,
                    onSend = { onSend(record.id) },
                )
            }
        }
    }
}

@Composable
private fun HistoryItem(record: HistoryRecord, onClick: () -> Unit, sending: Boolean, onSend: () -> Unit) {
    val analysis = record.analysis
    val waiting = analysis == null
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = if (waiting) {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
        } else {
            CardDefaults.cardColors()
        },
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (analysis == null) {
                        stringResource(R.string.history_waiting_title)
                    } else {
                        "${categoryEmoji(analysis.category)} ${stringResource(categoryName(analysis.category))}"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    when {
                        analysis == null -> stringResource(R.string.history_not_sent)
                        analysis.isEcoAction ->
                            stringResource(R.string.history_co2, String.format(Locale.US, "%.2f", analysis.co2SavedKg))
                        else -> stringResource(R.string.history_not_eco)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Text(
                shortenForList(record.inputText),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${formatDateTime(record.time)} · ${stringResource(statusName(record.status))}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (waiting) {
                SendButton(sending = sending, onSend = onSend, modifier = Modifier.align(Alignment.End))
            }
        }
    }
}

@StringRes
internal fun statusName(status: RecordStatus): Int = when (status) {
    RecordStatus.COMPLETE -> R.string.history_status_complete
    RecordStatus.WAITING -> R.string.history_status_waiting
}

/** Date and time in the phone's language and format, e.g. "11/30/26, 2:05 PM". */
internal fun formatDateTime(epochMillis: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(epochMillis))

// --- Previews ---

private val previewRecords = listOf(
    HistoryRecord(
        2, 1_764_500_000_000, "Walked to university instead of taking a taxi", 2.0,
        EcoAnalysis(EcoCategory.TRANSPORT, true, 0.3, "Keep walking!", 900), RecordStatus.COMPLETE,
    ),
    HistoryRecord(
        1, 1_764_400_000_000,
        "Took a 5-minute shower instead of a bath and also turned off the water while soaping, which saves a lot",
        null, EcoAnalysis(EcoCategory.WATER, true, 0.4, "Try a low-flow showerhead.", 1000), RecordStatus.COMPLETE,
    ),
    HistoryRecord(3, 1_764_300_000_000, "Cycled to work instead of driving", 8.0, null, RecordStatus.WAITING),
)

@Preview(showBackground = true, name = "History: list")
@Composable
private fun PreviewHistoryList() = EcoHabitTheme { HistoryContent(HistoryUiState.Content(previewRecords), {}, {}) }

@Preview(showBackground = true, name = "History: empty")
@Composable
private fun PreviewHistoryEmpty() = EcoHabitTheme { HistoryContent(HistoryUiState.Empty, {}, {}) }
