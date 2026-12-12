package top.madkarma.sniff.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import top.madkarma.sniff.R
import top.madkarma.sniff.data.UiText

/** Shows running work with its progress, or the last outcome, at the bottom of the screen. */
@Composable
internal fun StatusPanel(state: DownloadUiState, onCancel: () -> Unit, onDismiss: () -> Unit) {
    val message = state.message
    if (!state.busy && message == null) return

    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.navigationBarsPadding()) {
            if (state.busy) {
                val progress = state.progress
                if (progress != null) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = message?.resolve().orEmpty(),
                    color =
                        if (state.error) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier =
                        Modifier.weight(1f).padding(vertical = 12.dp).semantics {
                            liveRegion = LiveRegionMode.Polite
                        },
                )
                if (state.busy) {
                    TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
                } else {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            painter = painterResource(R.drawable.ic_clear),
                            contentDescription = stringResource(R.string.dismiss),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UiText.resolve(): String =
    when (this) {
        is UiText.Resource -> stringResource(id, *args.toTypedArray())
        is UiText.Raw -> value
    }
