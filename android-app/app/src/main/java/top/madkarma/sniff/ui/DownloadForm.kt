package top.madkarma.sniff.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import top.madkarma.sniff.R
import top.madkarma.sniff.data.ReleaseChannel

@Composable
internal fun DownloadForm(
    packageId: String,
    channel: ReleaseChannel,
    assetPacks: String,
    enabled: Boolean,
    /** Once there is a result, installing it is the main action and downloading steps back. */
    hasResult: Boolean,
    onPackageIdChange: (String) -> Unit,
    onChannelChange: (ReleaseChannel) -> Unit,
    onAssetPacksChange: (String) -> Unit,
    onDownload: () -> Unit,
) {
    val canDownload = enabled && packageId.isNotBlank()
    // Package IDs and links are typed or pasted, never prose, so autocorrect only gets in the way.
    val keyboard =
        KeyboardOptions(
            keyboardType = KeyboardType.Uri,
            autoCorrectEnabled = false,
            imeAction = ImeAction.Go,
        )
    val keyboardActions = KeyboardActions(onGo = { if (canDownload) onDownload() })

    OutlinedTextField(
        value = packageId,
        onValueChange = onPackageIdChange,
        enabled = enabled,
        label = { Text(stringResource(R.string.package_id)) },
        placeholder = { Text(stringResource(R.string.package_example)) },
        supportingText = { Text(stringResource(R.string.package_hint)) },
        singleLine = true,
        textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace),
        keyboardOptions = keyboard,
        keyboardActions = keyboardActions,
        trailingIcon =
            if (packageId.isEmpty()) null
            else {
                {
                    IconButton(onClick = { onPackageIdChange("") }, enabled = enabled) {
                        Icon(
                            painter = painterResource(R.drawable.ic_clear),
                            contentDescription = stringResource(R.string.clear),
                        )
                    }
                }
            },
        modifier = Modifier.fillMaxWidth(),
    )
    ChannelChoice(channel, enabled, onChannelChange)
    AssetPackOption(assetPacks, enabled, onAssetPacksChange, keyboard, keyboardActions)
    if (hasResult) {
        FilledTonalButton(
            onClick = onDownload,
            enabled = canDownload,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.download))
        }
    } else {
        Button(onClick = onDownload, enabled = canDownload, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.download))
        }
    }
}

@Composable
private fun ChannelChoice(
    channel: ReleaseChannel,
    enabled: Boolean,
    onChannelChange: (ReleaseChannel) -> Unit,
) {
    Column {
        Text(
            text = stringResource(R.string.release_channel),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            val choices = ReleaseChannel.entries
            choices.forEachIndexed { index, choice ->
                SegmentedButton(
                    selected = channel == choice,
                    onClick = { onChannelChange(choice) },
                    shape = SegmentedButtonDefaults.itemShape(index, choices.size),
                    enabled = enabled,
                    label = { Text(stringResource(choice.labelResource())) },
                )
            }
        }
    }
}

/** Few apps need on-demand packs, so their field stays folded until asked for or filled in. */
@Composable
private fun AssetPackOption(
    assetPacks: String,
    enabled: Boolean,
    onAssetPacksChange: (String) -> Unit,
    keyboard: KeyboardOptions,
    keyboardActions: KeyboardActions,
) {
    var expanded by rememberSaveable { mutableStateOf(assetPacks.isNotEmpty()) }
    val state = stringResource(if (expanded) R.string.expanded else R.string.collapsed)

    Row(
        modifier =
            Modifier.fillMaxWidth()
                .heightIn(min = 48.dp)
                .toggleable(value = expanded, role = Role.Button, onValueChange = { expanded = it })
                .semantics { stateDescription = state },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.asset_packs),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        Icon(
            painter = painterResource(R.drawable.ic_expand),
            contentDescription = null,
            modifier = Modifier.rotate(if (expanded) 180f else 0f),
        )
    }
    if (!expanded) return

    OutlinedTextField(
        value = assetPacks,
        onValueChange = onAssetPacksChange,
        enabled = enabled,
        label = { Text(stringResource(R.string.asset_packs_names)) },
        placeholder = { Text(stringResource(R.string.asset_packs_example)) },
        supportingText = { Text(stringResource(R.string.asset_packs_description)) },
        singleLine = true,
        textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace),
        keyboardOptions = keyboard.copy(keyboardType = KeyboardType.Ascii),
        keyboardActions = keyboardActions,
        modifier = Modifier.fillMaxWidth(),
    )
}

private fun ReleaseChannel.labelResource(): Int =
    when (this) {
        ReleaseChannel.STABLE -> R.string.stable
        ReleaseChannel.BETA -> R.string.beta
        ReleaseChannel.ALPHA -> R.string.alpha
    }
