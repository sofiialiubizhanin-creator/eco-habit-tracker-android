package com.ecohabit.app.domain

/** Every way the main scenario can fail (docs/api-spec.md, section 3.3). */
sealed interface AnalysisError {
    /** Text is empty or shorter than [InputRules.MIN_LENGTH]. No request is sent. */
    data object EmptyInput : AnalysisError

    /** Text is longer than [InputRules.MAX_LENGTH]. No request is sent. */
    data object TooLong : AnalysisError

    /** Distance is not a number, ≤ 0 or > [InputRules.MAX_DISTANCE_KM]. No request is sent. */
    data object InvalidDistance : AnalysisError

    /** Backend unreachable: wrong address, server off, other Wi-Fi network. */
    data object NoConnection : AnalysisError

    /** No answer within the client timeout. */
    data object Timeout : AnalysisError

    /**
     * Backend answered with an error status.
     * [code] and [message] come from the common error format; they are null if the body was not in that format.
     */
    data class Server(val httpStatus: Int, val code: String?, val message: String?) : AnalysisError

    /** The answer was not valid JSON, had a wrong structure, or an unknown category. */
    data object InvalidResponse : AnalysisError

    /** Anything else. */
    data object Unknown : AnalysisError
}

/** Outcome of one analysis attempt. */
sealed interface AnalysisOutcome {
    data class Success(val analysis: EcoAnalysis) : AnalysisOutcome
    data class Failure(val error: AnalysisError) : AnalysisOutcome
}
