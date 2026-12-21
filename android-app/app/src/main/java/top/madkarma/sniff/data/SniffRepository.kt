package top.madkarma.sniff.data

import android.content.Context
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import top.madkarma.sniff.R

private val PACKAGE_ID_PATTERN = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")

class SniffRepository(
    context: Context,
    client: OkHttpClient = createHttpClient(),
    private val io: CoroutineDispatcher = Dispatchers.IO,
    /** Read for every lookup, so a changed server applies to the next download. */
    serverUrl: () -> String = { DEFAULT_SERVER_URL },
) : DownloadSource {
    private val root = File(context.cacheDir, "downloads")
    private val api = SniffApi(client, serverUrl)
    private val downloader = FileDownloader(client)

    override suspend fun download(
        packageId: String,
        channel: ReleaseChannel,
        assetPacks: List<String>,
        versionCode: Long?,
        onProgress: ProgressListener,
    ): DownloadResult =
        withContext(io) {
            if (!PACKAGE_ID_PATTERN.matches(packageId)) {
                throw AppException(uiText(R.string.error_invalid_package))
            }

            onProgress(uiText(R.string.progress_fetching), null)

            val plan = api.fetchDownloadPlan(packageId, channel, assetPacks, versionCode)
            val folder = File(root, packageId)
            removeIncompleteFolders()

            val cached = readCachedDownload(folder, plan)
            if (cached != null) {
                useCachedDownload(plan, channel, folder, cached)
            } else {
                downloadIntoCache(plan, channel, folder, onProgress)
            }
        }

    private fun useCachedDownload(
        plan: DownloadPlan,
        channel: ReleaseChannel,
        folder: File,
        cached: CachedDownload,
    ): DownloadResult {
        // Inventories of older app versions lack the version name, so it is read once.
        val versionName = cached.versionName ?: verifiedVersionName(folder, plan)
        val outdated = cached.legacyOutput != null || cached.versionName != versionName
        // Its name does not say whether it was re-signed, so it is merged again when needed.
        cached.legacyOutput?.let { File(folder, it).delete() }
        if (outdated) {
            writeInventory(plan, channel, folder, versionName, cached.failedAbis, cached.assetPacks)
        }

        return downloadResult(plan, folder, cached.copy(versionName = versionName), cached = true)
    }

    private suspend fun downloadIntoCache(
        plan: DownloadPlan,
        channel: ReleaseChannel,
        folder: File,
        onProgress: ProgressListener,
    ): DownloadResult {
        // The new version is staged separately so a failed update keeps the cached one.
        val staging = createStagingFolder(plan.packageId)

        try {
            downloadFiles(downloader, plan, staging, onProgress)
            val versionName = verifiedVersionName(staging, plan)
            val assetPacks = installTimeAssetPacks(File(staging, APK_FOLDER)) + plan.assetPacks

            currentCoroutineContext().ensureActive()

            writeInventory(plan, channel, staging, versionName, plan.failedAbis, assetPacks)

            folder.deleteRecursively()
            check(staging.renameTo(folder)) { "Could not update the cached download" }

            val download =
                CachedDownload(
                    versionCode = plan.versionCode,
                    versionName = versionName,
                    files = plan.files.map { it.relativePath },
                    legacyOutput = null,
                    failedAbis = plan.failedAbis,
                    assetPacks = assetPacks,
                )
            return downloadResult(plan, folder, download)
        } catch (error: Throwable) {
            staging.deleteRecursively()
            throw error
        }
    }

    private fun downloadResult(
        plan: DownloadPlan,
        folder: File,
        download: CachedDownload,
        cached: Boolean = false,
    ) =
        DownloadResult(
            packageId = plan.packageId,
            versionCode = plan.versionCode,
            versionName = download.versionName,
            folder = folder,
            fileCount = download.files.size,
            size = download.files.sumOf { File(folder, it).length() },
            hasSplits = plan.hasSplits,
            title = plan.title,
            cached = cached,
            failedAbis = download.failedAbis,
            assetPacks = download.assetPacks,
        )

    /** Staging folders and folders from older app versions are never valid package IDs. */
    private fun removeIncompleteFolders() {
        root
            .listFiles { file -> !PACKAGE_ID_PATTERN.matches(file.name) }
            ?.forEach { it.deleteRecursively() }
    }

    private fun createStagingFolder(packageId: String): File {
        root.mkdirs()
        return createTempDirectory(root.toPath(), "$packageId-").toFile()
    }
}
