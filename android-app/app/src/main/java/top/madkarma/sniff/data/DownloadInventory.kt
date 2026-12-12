package top.madkarma.sniff.data

import java.io.File
import org.json.JSONArray
import org.json.JSONObject

internal const val INVENTORY_FILE = "inventory.json"

/**
 * The inventory of a complete cached download; it is written last, so its presence marks
 * completion.
 */
internal data class CachedDownload(
    val versionCode: Long,
    /** Missing in inventories written before the version name was kept. */
    val versionName: String?,
    val files: List<String>,
    /** The APK that older app versions built on download, named after a format no longer used. */
    val legacyOutput: String?,
    /** The ABIs this download lacks because the server could not fetch them. */
    val failedAbis: List<String>,
    val assetPacks: List<AssetPack>,
)

internal fun readCachedDownload(folder: File, plan: DownloadPlan): CachedDownload? {
    val inventory = File(folder, INVENTORY_FILE)
    if (!inventory.isFile) return null

    val cached =
        runCatching {
            val json = JSONObject(inventory.readText())
            val files = json.getJSONArray("files")
            // Inventories written before API v3 have no list; they were complete downloads.
            val failed = json.optJSONArray("failed_abis")
            CachedDownload(
                versionCode = json.getLong("version_code"),
                versionName = json.optText("version_name"),
                files = List(files.length()) { files.getString(it) },
                legacyOutput = json.optString("output").ifEmpty { null },
                failedAbis =
                    failed?.let { abis -> List(abis.length()) { abis.getString(it) } }.orEmpty(),
                // Inventories written before asset pack support have none.
                assetPacks = readAssetPacks(json.optJSONArray("asset_packs")),
            )
        }
            .getOrNull() ?: return null

    val complete = cached.files.all { File(folder, it).isFile }
    // A download that lacks ABIs is only reused if the server still cannot offer them; otherwise
    // downloading again completes it.
    val sufficient = plan.failedAbis.containsAll(cached.failedAbis)
    // Asking for an on-demand pack the cache lacks downloads the app again with it.
    val hasAssetPacks =
        plan.files
            .filter { it.relativePath.startsWith("$ASSET_PACK_FOLDER/") }
            .all { it.relativePath in cached.files }
    return cached.takeIf {
        it.versionCode == plan.versionCode && complete && sufficient && hasAssetPacks
    }
}

private fun readAssetPacks(packs: JSONArray?): List<AssetPack> {
    if (packs == null) return emptyList()

    return (0 until packs.length()).mapNotNull { index ->
        val pack = packs.optJSONObject(index) ?: return@mapNotNull null
        val delivery =
            AssetPackDelivery.fromApiName(pack.optString("delivery")) ?: return@mapNotNull null
        AssetPack(pack.getString("name"), delivery)
    }
}

internal fun writeInventory(
    plan: DownloadPlan,
    channel: ReleaseChannel,
    folder: File,
    versionName: String?,
    failedAbis: List<String>,
    assetPacks: List<AssetPack>,
) {
    // Signed download URLs expire and must not be included in exported inventories.
    val inventory =
        JSONObject()
            .put("package", plan.packageId)
            .put("version_code", plan.versionCode)
            .put("version_name", versionName ?: JSONObject.NULL)
            .put("channel", channel.apiName)
            .put("has_splits", plan.hasSplits)
            .put("files", JSONArray(plan.files.map { it.relativePath }))
            .put("failed_abis", JSONArray(failedAbis))
            .put(
                "asset_packs",
                JSONArray(
                    assetPacks.map {
                        JSONObject().put("name", it.name).put("delivery", it.delivery.apiName)
                    },
                ),
            )

    File(folder, INVENTORY_FILE).writeText(inventory.toString(2))
}
