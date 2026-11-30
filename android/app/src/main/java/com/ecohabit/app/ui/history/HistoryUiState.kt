package com.ecohabit.app.ui.history

import com.ecohabit.app.domain.HistoryRecord

/** States of the History list. */
sealed interface HistoryUiState {
    /** The database hasn't answered yet (first start of the tab). */
    data object Loading : HistoryUiState

    /** No saved results yet. */
    data object Empty : HistoryUiState

    /** Records, newest first. */
    data class Content(val records: List<HistoryRecord>) : HistoryUiState
}

/** Max characters of the description shown in the list; details show the full text. */
const val LIST_TEXT_MAX_LENGTH = 60

/** One line for the list: newlines and repeated spaces collapsed, cut with "…" if too long. */
fun shortenForList(text: String, maxLength: Int = LIST_TEXT_MAX_LENGTH): String {
    val oneLine = text.replace(Regex("\\s+"), " ").trim()
    return if (oneLine.length <= maxLength) oneLine else oneLine.take(maxLength - 1).trimEnd() + "…"
}

/** Distance for display: 2.0 -> "2", 2.5 -> "2.5" (no locale-dependent trailing zeros). */
internal fun formatKm(km: Double): String =
    if (km % 1.0 == 0.0) km.toLong().toString() else km.toBigDecimal().stripTrailingZeros().toPlainString()
