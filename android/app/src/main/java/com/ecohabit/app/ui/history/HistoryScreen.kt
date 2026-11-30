package com.ecohabit.app.ui.history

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
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
fun HistoryScreen(viewModel: HistoryViewModel, onOpenRecord: (Long) -> Unit, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    HistoryContent(state, onOpenRecord, modifier)
}

/** Stateless UI of the History tab. */
@Composable
fun HistoryContent(state: HistoryUiState, onOpenRecord: (Long) -> Unit, modifier: Modifier = Modifier) {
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
                Text(
                    stringResource(R.string.history_title, state.records.size),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            items(state.records, key = { it.id }) { record ->
                HistoryItem(record, onClick = { onOpenRecord(record.id) })
            }
        }
    }
}

@Composable
private fun HistoryItem(record: HistoryRecord, onClick: () -> Unit) {
    val analysis = record.analysis
    Card(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "${categoryEmoji(analysis.category)} ${stringResource(categoryName(analysis.category))}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    if (analysis.isEcoAction) {
                        stringResource(R.string.history_co2, String.format(Locale.US, "%.2f", analysis.co2SavedKg))
                    } else {
                        stringResource(R.string.history_not_eco)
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
                "${formatDateTime(record.receivedAt)} · ${stringResource(R.string.history_status_complete)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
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
)

@Preview(showBackground = true, name = "History: list")
@Composable
private fun PreviewHistoryList() = EcoHabitTheme { HistoryContent(HistoryUiState.Content(previewRecords), {}) }

@Preview(showBackground = true, name = "History: empty")
@Composable
private fun PreviewHistoryEmpty() = EcoHabitTheme { HistoryContent(HistoryUiState.Empty, {}) }
