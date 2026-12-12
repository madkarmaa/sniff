package top.madkarma.sniff.data

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import java.io.File
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import top.madkarma.sniff.R
import top.madkarma.sniff.apk.XapkWriter
import top.madkarma.sniff.util.copyWithCancellation

class DownloadExporter(
    private val resolver: ContentResolver,
    /** Holds the file being shared when the download has none to share as it is. */
    private val shareFolder: File,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    /** Writes [result] to [uri] as [format]; the splits of an APK are merged first. */
    suspend fun save(
        uri: Uri,
        result: DownloadResult,
        format: ExportFormat,
        resign: Boolean,
        onProgress: ProgressListener,
    ): Unit =
        withContext(io) {
            try {
                requireFiles(result)

                val stream =
                    resolver.openOutputStream(uri)
                        ?: throw AppException(uiText(R.string.error_open_destination))
                stream.use { output ->
                    when (format) {
                        ExportFormat.APK -> {
                            val apk = singleApk(result, resign, onProgress)
                            onProgress(uiText(R.string.status_saving), null)
                            apk.inputStream().use { it.copyWithCancellation(output) }
                        }

                        ExportFormat.ZIP -> writeAllFiles(result, output)
                        ExportFormat.XAPK -> XapkWriter.write(result, output)
                    }
                }
            } catch (error: Throwable) {
                // The document picker already created the destination; do not leave it empty or
                // partial. The original error matters more than a failed cleanup.
                val _ = runCatching { DocumentsContract.deleteDocument(resolver, uri) }
                throw error
            }
        }

    /** Returns a file of [result] in [format] that the FileProvider can share. */
    suspend fun fileToShare(
        result: DownloadResult,
        format: ExportFormat,
        resign: Boolean,
        onProgress: ProgressListener,
    ): File =
        withContext(io) {
            requireFiles(result)
            when (format) {
                // The merged APK already has the export's name; the original is copied so it is
                // not shared as base.apk.
                ExportFormat.APK ->
                    if (result.hasSplits) {
                        mergeApk(result, resign, onProgress)
                    } else {
                        writeShared(result, format) { output ->
                            result.originalApk.inputStream().use { it.copyWithCancellation(output) }
                        }
                    }

                ExportFormat.XAPK -> {
                    onProgress(uiText(R.string.progress_writing_xapk), null)
                    writeShared(result, format) { XapkWriter.write(result, it) }
                }

                ExportFormat.ZIP -> error("A ZIP of all files is only saved")
            }
        }

    /** Returns the original APK of an app without splits, or merges the splits into one. */
    private suspend fun singleApk(
        result: DownloadResult,
        resign: Boolean,
        onProgress: ProgressListener,
    ): File = if (result.hasSplits) mergeApk(result, resign, onProgress) else result.originalApk

    private suspend fun writeShared(
        result: DownloadResult,
        format: ExportFormat,
        write: suspend (OutputStream) -> Unit,
    ): File {
        // Only the file shared last is kept; it can be as large as the download.
        shareFolder.deleteRecursively()
        shareFolder.mkdirs()

        val file = File(shareFolder, format.suggestedFileName(result))
        try {
            file.outputStream().use { write(it) }
        } catch (error: Throwable) {
            file.delete()
            throw error
        }
        return file
    }

    private fun requireFiles(result: DownloadResult) {
        if (!result.filesPresent) throw AppException(uiText(R.string.error_cache_removed))
    }

    private suspend fun writeAllFiles(result: DownloadResult, output: OutputStream) {
        ZipOutputStream(output).use { zip ->
            result.folder
                .walkTopDown()
                .filter { it.isFile }
                .forEach { file ->
                    currentCoroutineContext().ensureActive()

                    val relativePath = file.relativeTo(result.folder).invariantSeparatorsPath

                    zip.putNextEntry(ZipEntry(relativePath))
                    file.inputStream().use { it.copyWithCancellation(zip) }
                    zip.closeEntry()
                }
        }
    }
}
