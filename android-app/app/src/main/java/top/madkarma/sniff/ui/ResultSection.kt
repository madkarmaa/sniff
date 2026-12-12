package top.madkarma.sniff.ui

import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import top.madkarma.sniff.R
import top.madkarma.sniff.apk.canExportXapk
import top.madkarma.sniff.data.AssetPack
import top.madkarma.sniff.data.AssetPackDelivery
import top.madkarma.sniff.data.DownloadResult
import top.madkarma.sniff.data.ExportFormat
import top.madkarma.sniff.util.formatBytes

/** The downloaded app and the forms it can be installed, saved and shared in. */
@Composable
internal fun ResultSection(
    result: DownloadResult,
    enabled: Boolean,
    resign: Boolean,
    onResignChange: (Boolean) -> Unit,
    onInstall: () -> Unit,
    onExport: (ExportFormat) -> Unit,
    onShare: (ExportFormat) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Looks at the cached files, so it is checked once per result.
    val canExportXapk = remember(result) { result.canExportXapk() }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column {
            Text(result.title, style = MaterialTheme.typography.titleLarge)
            Text(
                // Breaks a long package ID at its dots instead of mid-word.
                text = result.packageId.replace(".", ".\u200B"),
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = FontFamily.Monospace,
            )
            SecondaryText(resultSummary(result))
        }
        // Not an error. The download worked, but the files for some ABIs are missing. Only the
        // device's preferred ABI matters, because when it is there the app does not use the others.
        val primaryAbi = Build.SUPPORTED_ABIS.first()
        if (primaryAbi in result.failedAbis) {
            Text(
                text = stringResource(R.string.note_partial_targets, primaryAbi),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (result.assetPacks.isNotEmpty()) AssetPackSummary(result.assetPacks)

        Column {
            Button(onClick = onInstall, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.install_apk))
            }
            // Only a split app has a merged APK that differs from the installed files.
            if (result.hasSplits) {
                SecondaryText(
                    stringResource(R.string.install_hint),
                    Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
        }

        Column {
            // A split app is best kept as its original splits, so the XAPK comes first for it.
            if (canExportXapk && result.hasSplits) XapkRow(enabled, onExport, onShare)
            FormatRow(
                title = if (result.hasSplits) R.string.format_merged_apk else R.string.format_apk,
                description =
                    if (result.hasSplits) R.string.format_merged_apk_description
                    else R.string.format_apk_description,
                enabled = enabled,
                onSave = { onExport(ExportFormat.APK) },
                onShare = { onShare(ExportFormat.APK) },
            )
            // An app without splits is exported as Google Play delivered it, with nothing to sign.
            if (result.hasSplits) ResignOption(resign, enabled, onResignChange)
            if (canExportXapk && !result.hasSplits) XapkRow(enabled, onExport, onShare)
            FormatRow(
                title = R.string.format_zip,
                description = R.string.format_zip_description,
                enabled = enabled,
                onSave = { onExport(ExportFormat.ZIP) },
                onShare = null,
            )
        }
    }
}

@Composable
private fun XapkRow(
    enabled: Boolean,
    onExport: (ExportFormat) -> Unit,
    onShare: (ExportFormat) -> Unit,
) {
    FormatRow(
        title = R.string.format_xapk,
        description = R.string.format_xapk_description,
        enabled = enabled,
        onSave = { onExport(ExportFormat.XAPK) },
        onShare = { onShare(ExportFormat.XAPK) },
    )
}

/** One format with its save and share actions; [onShare] is null for one that is only saved. */
@Composable
private fun FormatRow(
    @StringRes title: Int,
    @StringRes description: Int,
    enabled: Boolean,
    onSave: () -> Unit,
    onShare: (() -> Unit)?,
) {
    val name = stringResource(title)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(name, style = MaterialTheme.typography.bodyLarge)
            SecondaryText(stringResource(description))
        }
        IconButton(onClick = onSave, enabled = enabled) {
            Icon(
                painter = painterResource(R.drawable.ic_save),
                contentDescription = stringResource(R.string.save_format, name),
            )
        }
        if (onShare != null) {
            IconButton(onClick = onShare, enabled = enabled) {
                Icon(
                    painter = painterResource(R.drawable.ic_share),
                    contentDescription = stringResource(R.string.share_format, name),
                )
            }
        } else {
            // Keeps the save buttons of all rows in one column.
            Spacer(Modifier.size(48.dp))
        }
    }
}

/** Applies to the merged APK only; the original files keep the developer's signature. */
@Composable
private fun ResignOption(resign: Boolean, enabled: Boolean, onResignChange: (Boolean) -> Unit) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .toggleable(
                    value = resign,
                    enabled = enabled,
                    role = Role.Switch,
                    onValueChange = onResignChange,
                ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(stringResource(R.string.resign), style = MaterialTheme.typography.bodyLarge)
            SecondaryText(stringResource(R.string.resign_description))
        }
        Switch(
            checked = resign,
            onCheckedChange = null,
            enabled = enabled,
            modifier = Modifier.padding(start = 16.dp, end = 4.dp),
        )
    }
}

/** The version, with its code in brackets when the app has a version name, and the size. */
@Composable
private fun resultSummary(result: DownloadResult): String {
    val size = formatBytes(result.size)
    val versionName = result.versionName
    return if (versionName != null) {
        pluralStringResource(
            R.plurals.result_summary_named,
            result.fileCount,
            versionName,
            result.versionCode,
            result.fileCount,
            size,
        )
    } else {
        pluralStringResource(
            R.plurals.result_summary,
            result.fileCount,
            result.versionCode,
            result.fileCount,
            size,
        )
    }
}

@Composable
private fun SecondaryText(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

/** Lists the asset packs by delivery mode; only install-time packs are installed with the app. */
@Composable
private fun AssetPackSummary(packs: List<AssetPack>) {
    val lines =
        AssetPackDelivery.entries.mapNotNull { delivery ->
            val names = packs.filter { it.delivery == delivery }.map { it.name }.distinct()
            if (names.isEmpty()) null
            else stringResource(delivery.summaryResource(), names.joinToString(", "))
        }
    val notInstalled = packs.any { it.delivery != AssetPackDelivery.INSTALL_TIME }
    val note = if (notInstalled) stringResource(R.string.asset_packs_not_installed) else null
    SecondaryText((lines + listOfNotNull(note)).joinToString("\n"))
}

private fun AssetPackDelivery.summaryResource(): Int =
    when (this) {
        AssetPackDelivery.INSTALL_TIME -> R.string.asset_packs_install_time
        AssetPackDelivery.FAST_FOLLOW -> R.string.asset_packs_fast_follow
        AssetPackDelivery.ON_DEMAND -> R.string.asset_packs_on_demand
    }
