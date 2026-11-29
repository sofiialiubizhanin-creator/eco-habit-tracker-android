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
    data class Success(val analysis: EcoAnalysis) : AnalyzeStatus
    data class Error(val error: AnalysisError) : AnalyzeStatus {
        /** Input errors are fixed by editing the input; all others can be retried as they are. */
        val canRetry: Boolean
            get() = error !is AnalysisError.EmptyInput &&
                error !is AnalysisError.TooLong &&
                error !is AnalysisError.InvalidDistance
    }
}
