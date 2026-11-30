package com.ecohabit.app.ui.analyze

import com.ecohabit.app.domain.AnalysisError
import com.ecohabit.app.domain.EcoAnalysis

/** Everything the main screen shows. */
data class AnalyzeUiState(
    val input: String = "",
    /** Raw text of the optional distance field, in km (blank = no distance). */
    val distanceInput: String = "",
    val status: AnalyzeStatus = AnalyzeStatus.Idle,
)

/** The 4 separate interface states: start, loading, success, error. */
sealed interface AnalyzeStatus {
    data object Idle : AnalyzeStatus
    data object Loading : AnalyzeStatus
    /** [savedToHistory] is false only if saving to the local history failed; the result is still shown. */
    data class Success(val analysis: EcoAnalysis, val savedToHistory: Boolean = true) : AnalyzeStatus
    data class Error(val error: AnalysisError, val saveForLater: SaveForLater = SaveForLater.NotSaved) : AnalyzeStatus {
        /** Input errors are fixed by editing the input; all others can be retried as they are. */
        val canRetry: Boolean
            get() = error !is AnalysisError.EmptyInput &&
                error !is AnalysisError.TooLong &&
                error !is AnalysisError.InvalidDistance

        /** Only when the backend can't be reached can the request be kept as WAITING (Phase 4, Advanced). */
        val canSaveForLater: Boolean
            get() = error is AnalysisError.NoConnection
    }
}

/** State of the "Save for later" action on a connection error. */
enum class SaveForLater { NotSaved, Saving, Saved, AlreadyWaiting, Failed }
