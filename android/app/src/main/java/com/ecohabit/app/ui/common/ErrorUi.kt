package com.ecohabit.app.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.ecohabit.app.R
import com.ecohabit.app.domain.AnalysisError
import com.ecohabit.app.domain.InputRules

/** User-friendly text for every app error (docs/api-spec.md, section 3.3). Shared by Analyze and History. */
@Composable
internal fun errorMessage(error: AnalysisError): String = when (error) {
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
