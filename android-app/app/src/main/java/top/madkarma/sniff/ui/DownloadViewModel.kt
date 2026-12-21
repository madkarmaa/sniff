package top.madkarma.sniff.ui

import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import top.madkarma.sniff.R
import top.madkarma.sniff.apk.InstallEvents
import top.madkarma.sniff.apk.SplitInstaller
import top.madkarma.sniff.data.DownloadExporter
import top.madkarma.sniff.data.DownloadResult
import top.madkarma.sniff.data.DownloadSource
import top.madkarma.sniff.data.ExportFormat
import top.madkarma.sniff.data.ReleaseChannel
import top.madkarma.sniff.data.UiText
import top.madkarma.sniff.data.packageIdFromInput
import top.madkarma.sniff.data.parseAssetPackNames
import top.madkarma.sniff.data.toDownloadError
import top.madkarma.sniff.data.toSaveError
import top.madkarma.sniff.data.uiText
import top.madkarma.sniff.service.ActiveWork

class DownloadViewModel(
    private val repository: DownloadSource,
    private val exporter: DownloadExporter,
    private val installer: SplitInstaller,
) : ViewModel() {
    private val mutableState = MutableStateFlow(DownloadUiState())
    val state: StateFlow<DownloadUiState> = mutableState.asStateFlow()
    private var task: Job? = null
    private val installs = InstallTracker(installer, mutableState)

    init {
        // Outcomes are collected for the whole life of the ViewModel, also those of sessions this
        // instance did not start, such as one finished after the process was recreated.
        viewModelScope.launch {
            InstallEvents.outcomes.filterNotNull().collect { installs.onOutcome(it) }
        }
    }

    /**
     * Downloads the app named by [input], either a package ID or a Google Play link, with the
     * on-demand asset packs named in [assetPacks], and the version in [versionCode] when it is not
     * blank.
     */
    fun download(
        input: String,
        channel: ReleaseChannel,
        assetPacks: String = "",
        versionCode: String = "",
    ) {
        if (state.value.busy) return
        mutableState.value = DownloadUiState(busy = true)

        task = launchWork {
            try {
                val packageId = packageIdFromInput(input)
                val packNames = parseAssetPackNames(assetPacks)
                // The form only takes up to 10 digits, so any entry parses.
                val version = versionCode.toLongOrNull()
                // The server looks a version up with the stable account, whatever the channel.
                val source = if (version != null) ReleaseChannel.STABLE else channel
                val result =
                    repository.download(packageId, source, packNames, version, ::showProgress)

                val ready =
                    if (result.cached) R.string.status_ready_cached else R.string.status_ready
                mutableState.value = DownloadUiState(result = result, message = uiText(ready))
            } catch (_: CancellationException) {
                mutableState.value = DownloadUiState(message = uiText(R.string.status_cancelled))
            } catch (error: Exception) {
                mutableState.value =
                    DownloadUiState(error = true, message = error.toDownloadError())
            } finally {
                mutableState.update { it.copy(busy = false) }
            }
        }
    }

    /** Returns false, and drops the result, when the system cleared its cached files. */
    fun isCached(result: DownloadResult): Boolean {
        if (result.filesPresent) return true

        mutableState.value =
            DownloadUiState(error = true, message = uiText(R.string.error_cache_removed))

        return false
    }

    fun cancel() {
        // Once the session is committed the task is done and the system dialog cannot be recalled.
        // Cancelling then only stops waiting; a later outcome is still shown.
        if (installs.isAwaiting && task?.isActive != true) installs.stopAwaiting()
        else task?.cancel()
    }

    /** Asks the user to allow installs from this app; the UI opens the settings screen for it. */
    fun showInstallPermissionNeeded() {
        mutableState.update {
            it.copy(error = false, message = uiText(R.string.error_install_unknown_sources))
        }
    }

    /** Installs the original APK files of [result], see [InstallTracker.install]. */
    fun install(result: DownloadResult) {
        if (state.value.busy) return
        mutableState.update {
            it.copy(busy = true, error = false, message = uiText(R.string.status_install_preparing))
        }

        task = launchWork { installs.install(result) }
    }

    /** Saves [result] to [uri]; an APK is merged first, and re-signed if [resign]. */
    fun export(uri: Uri, result: DownloadResult, format: ExportFormat, resign: Boolean) {
        if (state.value.busy) return
        mutableState.update {
            it.copy(busy = true, error = false, message = uiText(R.string.status_saving))
        }

        launchExport(R.string.status_save_cancelled) {
            exporter.save(uri, result, format, resign, ::showProgress)
            mutableState.update { it.copy(message = uiText(R.string.status_saved)) }
        }
    }

    /** Prepares [result] in [format] for the share sheet, see [DownloadUiState.share]. */
    fun share(result: DownloadResult, format: ExportFormat, resign: Boolean) {
        if (state.value.busy) return
        mutableState.update { it.copy(busy = true, error = false, message = null) }

        launchExport(R.string.status_share_cancelled) {
            val file = exporter.fileToShare(result, format, resign, ::showProgress)
            mutableState.update { it.copy(message = null, share = ShareRequest(file, format)) }
        }
    }

    /** Hides the last message; a message of running work stays. */
    fun dismissMessage() {
        mutableState.update { if (it.busy) it else it.copy(message = null, error = false) }
    }

    fun onShareShown() {
        mutableState.update { it.copy(share = null) }
    }

    private fun showProgress(message: UiText, fraction: Float?) {
        mutableState.update { it.copy(message = message, progress = fraction) }
    }

    /** Runs a save or share as the current task and reports how it ended. */
    private fun launchExport(@StringRes cancelledMessage: Int, block: suspend () -> Unit) {
        task = launchWork {
            try {
                block()
            } catch (_: CancellationException) {
                mutableState.update { it.copy(message = uiText(cancelledMessage)) }
            } catch (error: Exception) {
                mutableState.update { it.copy(error = true, message = error.toSaveError()) }
            } finally {
                mutableState.update { it.copy(busy = false, progress = null) }
            }
        }
    }

    /**
     * Runs [block] as the current task. While it runs the process counts as busy, which keeps the
     * foreground service alive, see [ActiveWork]. The install task ends once the session is
     * committed, so waiting for the system dialog does not hold the service.
     */
    private fun launchWork(block: suspend () -> Unit): Job {
        ActiveWork.set(true)
        return viewModelScope
            .launch { block() }
            .also {
                it.invokeOnCompletion { ActiveWork.set(false) }
            }
    }

    override fun onCleared() {
        // The scope is cancelled, so the task is too; this also covers a task that never started.
        ActiveWork.set(false)
    }
}
