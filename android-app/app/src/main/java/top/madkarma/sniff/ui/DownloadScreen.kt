package top.madkarma.sniff.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import top.madkarma.sniff.R
import top.madkarma.sniff.data.ReleaseChannel
import top.madkarma.sniff.data.ServerSettings
import top.madkarma.sniff.service.ActiveWork
import top.madkarma.sniff.service.startDownloadService

/** Text from outside the app for the package field; each instance is a separate event. */
internal class IncomingInput(val text: String)

/** Wider forms only stretch the fields on tablets and in landscape. */
private val MAX_CONTENT_WIDTH = 600.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DownloadScreen(
    model: DownloadViewModel,
    serverSettings: ServerSettings,
    incoming: IncomingInput? = null,
) {
    val state by model.state.collectAsStateWithLifecycle()
    var packageId by rememberSaveable { mutableStateOf("") }
    // Only prefills; the user starts the download.
    LaunchedEffect(incoming) { if (incoming != null) packageId = incoming.text }
    var channel by rememberSaveable { mutableStateOf(ReleaseChannel.STABLE) }
    var assetPacks by rememberSaveable { mutableStateOf("") }
    var versionCode by rememberSaveable { mutableStateOf("") }
    var resign by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val shareTitle = stringResource(R.string.share_title)

    // The foreground service keeps the process alive in the background; it stops itself when the
    // work ends, so only the start is requested here. Starting is only allowed in the foreground.
    val working by ActiveWork.active.collectAsStateWithLifecycle()
    LaunchedEffect(working) { if (working) startDownloadService(context) }

    LaunchedEffect(state.share) {
        val request = state.share ?: return@LaunchedEffect
        shareFile(context, request, shareTitle)
        model.onShareShown()
    }

    // A new result appears below the form, often below the fold.
    val resultArea = remember { BringIntoViewRequester() }
    LaunchedEffect(state.result) {
        if (state.result == null) return@LaunchedEffect
        // The result is laid out in the next frame.
        withFrameNanos {}
        resultArea.bringIntoView()
    }

    val askNotifications = rememberNotificationRequest()
    val currentResult = { state.result }
    val install = rememberInstallAction(model, currentResult)
    val export = rememberExportAction(model, currentResult) { resign }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = { ServerSettingsButton(serverSettings) },
            )
        },
        // Progress and messages stay in view and in thumb reach, wherever the page is scrolled.
        bottomBar = {
            StatusPanel(
                state = state,
                onCancel = model::cancel,
                onDismiss = model::dismissMessage,
            )
        },
    ) { padding ->
        Box(
            modifier =
                Modifier.fillMaxSize()
                    .padding(padding)
                    .consumeWindowInsets(padding)
                    .imePadding()
                    .verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier =
                    Modifier.widthIn(max = MAX_CONTENT_WIDTH)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                DownloadForm(
                    packageId = packageId,
                    channel = channel,
                    assetPacks = assetPacks,
                    versionCode = versionCode,
                    enabled = !state.busy,
                    hasResult = state.result != null,
                    onPackageIdChange = { packageId = it },
                    onChannelChange = { channel = it },
                    onAssetPacksChange = { assetPacks = it },
                    onVersionCodeChange = { versionCode = it },
                    onDownload = {
                        focus.clearFocus()
                        askNotifications()
                        model.download(packageId, channel, assetPacks, versionCode)
                    },
                )
                state.result?.let { result ->
                    HorizontalDivider()
                    ResultSection(
                        result = result,
                        enabled = !state.busy,
                        resign = resign,
                        onResignChange = { resign = it },
                        onInstall = { install(result) },
                        onExport = { format -> export(result, format) },
                        onShare = { format ->
                            if (model.isCached(result)) model.share(result, format, resign)
                        },
                        modifier = Modifier.bringIntoViewRequester(resultArea),
                    )
                }
            }
        }
    }
}
