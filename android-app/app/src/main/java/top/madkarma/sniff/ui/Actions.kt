package top.madkarma.sniff.ui

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.net.toUri

internal fun shareFile(context: Context, request: ShareRequest, title: String) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", request.file)
    val intent =
        Intent(Intent.ACTION_SEND)
            .setType(request.format.mimeType)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(intent, title))
}

/** The system screen where the user allows this app to install packages. */
internal fun unknownSourcesSettings(context: Context): Intent =
    Intent(
        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
        "package:${context.packageName}".toUri(),
    )
