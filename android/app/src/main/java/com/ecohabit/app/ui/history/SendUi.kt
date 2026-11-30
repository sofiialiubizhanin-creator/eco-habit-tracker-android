package com.ecohabit.app.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ecohabit.app.R
import com.ecohabit.app.ui.common.errorMessage

/** "Send" for a WAITING request. Disabled with a spinner while this request is being sent (no double sending). */
@Composable
internal fun SendButton(sending: Boolean, onSend: () -> Unit, modifier: Modifier = Modifier) {
    FilledTonalButton(onClick = onSend, enabled = !sending, modifier = modifier) {
        if (sending) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Text(stringResource(R.string.send_sending))
            }
        } else {
            Text(stringResource(R.string.send_button))
        }
    }
}

/** Result of the last manual send: success, or why it failed (the request stays waiting). */
@Composable
internal fun SendFeedbackBanner(feedback: SendFeedback, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val failed = feedback.error != null
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (failed) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
        ),
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(
                if (feedback.error == null) {
                    stringResource(R.string.send_success)
                } else {
                    stringResource(R.string.send_failed, errorMessage(feedback.error))
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.send_dismiss))
            }
        }
    }
}
