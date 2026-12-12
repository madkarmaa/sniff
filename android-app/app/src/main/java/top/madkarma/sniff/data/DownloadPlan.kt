package top.madkarma.sniff.data

/** The base and split APKs of a download, which together are the installable app. */
internal const val APK_FOLDER = "apks"

internal const val BASE_APK_NAME = "base.apk"

/** Expansion (OBB) and other files that are not part of a package install. */
internal const val ADDITIONAL_FOLDER = "additional"

/** The asset packs that cannot be installed as splits. */
internal const val ASSET_PACK_FOLDER = "asset_packs"

/** Split files are numbered so they keep the API's order; see [parseDownloadPlan]. */
internal val SPLIT_NUMBER_PREFIX = Regex("^split-\\d+-")

internal data class DownloadPlan(
    val packageId: String,
    val versionCode: Long,
    val title: String,
    val files: List<RemoteFile>,
    val splitCount: Int,
    /** ABIs the server could not fetch; the merged APK may lack native code for them. */
    val failedAbis: List<String> = emptyList(),
    /** Fast-follow and on-demand packs; their files are in [files] too. */
    val assetPacks: List<AssetPack> = emptyList(),
) {
    val hasSplits: Boolean
        get() = splitCount > 0
}

/** A file to download. [size] and the hashes are only known from API v3 on and are optional. */
internal data class RemoteFile(
    val label: String,
    val url: String,
    val relativePath: String,
    val size: Long? = null,
    val sha1: String? = null,
    val sha256: String? = null,
)
