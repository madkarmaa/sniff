package top.madkarma.sniff.data

import com.reandroid.apk.ApkModule
import java.io.File
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import top.madkarma.sniff.R
import top.madkarma.sniff.apk.ApkMerger
import top.madkarma.sniff.apk.unsignedVersionCode
import top.madkarma.sniff.util.formatBytes

internal suspend fun downloadFiles(
    downloader: FileDownloader,
    plan: DownloadPlan,
    folder: File,
    onProgress: ProgressListener,
) {
    // Bytes of the files that are done. Together with the size of the current file and the API
    // sizes of the later ones this gives the overall total; any later file of unknown size
    // makes the total, and so the progress bar, indeterminate.
    var finished = 0L

    plan.files.forEachIndexed { index, file ->
        currentCoroutineContext().ensureActive()

        val output = File(folder, file.relativePath)
        output.parentFile!!.mkdirs()

        val laterSizes = plan.files.drop(index + 1).map { it.size }
        val laterTotal = if (null in laterSizes) null else laterSizes.sumOf { it ?: 0L }

        val downloaded =
            downloader.download(file, output) { received, contentLength ->
                // The API size is exact; otherwise the response header is the best guess.
                val expected = file.size ?: contentLength.takeIf { it > 0 }
                val total =
                    if (expected != null && laterTotal != null) finished + expected + laterTotal
                    else null

                val sizeText =
                    if (expected != null) {
                        "${formatBytes(received)} / ${formatBytes(expected)}"
                    } else {
                        formatBytes(received)
                    }
                onProgress(
                    uiText(
                        R.string.progress_downloading,
                        index + 1,
                        plan.files.size,
                        file.label,
                        sizeText,
                    ),
                    total?.let { ((finished + received).toFloat() / it).coerceIn(0f, 1f) },
                )
            }
        finished += downloaded
    }
}

/**
 * Returns the splits of [result] merged into one APK, signed with the device key if [resign]. It is
 * merged on first use and kept with the download.
 */
internal suspend fun mergeApk(
    result: DownloadResult,
    resign: Boolean,
    onProgress: ProgressListener,
): File {
    check(result.hasSplits) { "Only an app with splits is merged" }

    val output = result.mergedApkFile(resign)
    if (output.isFile) return output

    currentCoroutineContext().ensureActive()

    val message = if (resign) R.string.progress_merging_signing else R.string.progress_merging
    val count = result.apkFolder.list { _, name -> name.endsWith(".apk") }?.size ?: 0
    onProgress(uiText(message, count), null)

    // Merged under another name, so an interrupted merge is never taken for a finished one.
    val partial = File(result.folder, "${output.name}.tmp")
    try {
        ApkMerger.merge(result.apkFolder, partial, result.packageId, result.versionCode, resign)
        check(partial.renameTo(output)) { "Could not store the merged APK" }
    } finally {
        partial.delete()
    }

    return output
}

/**
 * Checks that the base APK is the app and version that was asked for, and returns its version name,
 * which Google Play's details only give mixed with other text.
 */
internal fun verifiedVersionName(folder: File, plan: DownloadPlan): String? =
    ApkModule.loadApkFile(File(folder, "$APK_FOLDER/$BASE_APK_NAME")).use { apk ->
        val manifest = apk.androidManifest
        check(
            apk.packageName == plan.packageId && manifest.unsignedVersionCode == plan.versionCode,
        ) {
            "Downloaded APK does not match the package/version"
        }
        manifest.versionName?.takeIf { it.isNotBlank() }
    }
