package top.madkarma.sniff.data

import java.io.File

private val UNSAFE_VERSION_CHARACTERS = Regex("[^A-Za-z0-9.-]+")

data class DownloadResult(
    val packageId: String,
    val versionCode: Long,
    /** The version name from the base APK's manifest, such as 1.2.3; some apps have none. */
    val versionName: String? = null,
    val folder: File,
    val fileCount: Int,
    /** The total size of the downloaded files in bytes. */
    val size: Long,
    /** True when the app is split into several APKs, which a single APK must merge. */
    val hasSplits: Boolean,
    val title: String,
    val cached: Boolean = false,
    /** ABIs the server could not fetch, so the APK may lack native code for them. */
    val failedAbis: List<String> = emptyList(),
    val assetPacks: List<AssetPack> = emptyList(),
) {
    /** False once the system cleared the cached files. */
    val filesPresent: Boolean
        get() = File(folder, INVENTORY_FILE).isFile

    val apkFolder: File
        get() = File(folder, APK_FOLDER)

    /** The APK as Google Play delivers it; for an app without splits, the whole app. */
    val originalApk: File
        get() = File(apkFolder, BASE_APK_NAME)

    /**
     * Where the splits are merged into one APK on first use. A re-signed merge has a name of its
     * own, so either one can be kept next to the other.
     */
    fun mergedApkFile(resign: Boolean): File {
        val suffix = if (resign) "-resigned" else ""
        return File(folder, "$baseName$suffix.apk")
    }

    /** Every export is named after the package, its version name and its version code. */
    val baseName: String
        get() {
            // Underscores separate the parts, so the version name keeps none of its own.
            val version = versionName?.replace(UNSAFE_VERSION_CHARACTERS, "-")?.trim('-')
            return listOfNotNull(packageId, version?.ifEmpty { null }, versionCode)
                .joinToString("_")
        }
}

/**
 * Reports what is happening; [fraction] is the overall progress from 0 to 1, or null when unknown.
 */
typealias ProgressListener = (message: UiText, fraction: Float?) -> Unit

interface DownloadSource {
    suspend fun download(
        packageId: String,
        channel: ReleaseChannel,
        /** On-demand asset packs to include; Google Play does not list them. */
        assetPacks: List<String> = emptyList(),
        /**
         * Downloads this version instead of the channel's latest; the server uses stable for it.
         */
        versionCode: Long? = null,
        onProgress: ProgressListener,
    ): DownloadResult
}

enum class ReleaseChannel(val apiName: String) {
    STABLE("stable"),
    BETA("beta"),
    ALPHA("alpha"),
}

enum class ExportFormat(val mimeType: String) {
    APK("application/vnd.android.package-archive"),
    ZIP("application/zip"),
    XAPK("application/xapk-package-archive");

    fun suggestedFileName(result: DownloadResult): String =
        when (this) {
            APK -> result.baseName + ".apk"
            ZIP -> result.baseName + "-files.zip"
            XAPK -> result.baseName + ".xapk"
        }
}
