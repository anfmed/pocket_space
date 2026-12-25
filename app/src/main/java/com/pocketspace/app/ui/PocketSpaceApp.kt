package com.pocketspace.app.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddBox
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.pocketspace.app.model.SpaceFileEntry
import com.pocketspace.app.ui.screens.IsolationScreen
import com.pocketspace.app.ui.screens.PlayStoreScreen
import com.pocketspace.app.ui.screens.SpaceFilesScreen
import com.pocketspace.app.ui.screens.SpaceHomeScreen
import com.pocketspace.app.ui.screens.SpacesScreen
import com.pocketspace.app.ui.viewmodel.SpaceRoute
import com.pocketspace.app.ui.viewmodel.SpaceViewModel
import kotlinx.coroutines.launch

private val MAIN_TABS = listOf(
    SpaceRoute.HOME,
    SpaceRoute.INSTALL,
    SpaceRoute.SPACES,
    SpaceRoute.ISOLATION
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PocketSpaceApp(viewModel: SpaceViewModel) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var pendingSaveEntry by remember { mutableStateOf<SpaceFileEntry?>(null) }

    val apkPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importApk(uri)
        }
    }

    val anyFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importAnyFile(uri)
        }
    }

    val saveAsPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        val entry = pendingSaveEntry
        pendingSaveEntry = null
        if (uri != null && entry != null) {
            viewModel.exportFileToUri(entry, uri)
        }
    }

    val pagerState = rememberPagerState(
        initialPage = MAIN_TABS.indexOf(state.route).coerceAtLeast(0),
        pageCount = { MAIN_TABS.size }
    )

    // Keep permission state fresh whenever user returns from Android Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshStoragePermission()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Intercept Android back gesture/button so it returns to previous screen/tab instead of exiting app
    BackHandler(enabled = state.route != SpaceRoute.HOME || state.routeBackStack.isNotEmpty()) {
        viewModel.navigateBack()
    }

    // Sync programmatic route changes (bottom bar taps, SpaceHome buttons, BackHandler) into pager
    LaunchedEffect(state.route) {
        val targetIndex = MAIN_TABS.indexOf(state.route)
        if (targetIndex >= 0 && pagerState.currentPage != targetIndex) {
            pagerState.animateScrollToPage(targetIndex)
        }
    }

    // Sync user left/right swipes in HorizontalPager back into ViewModel route state
    LaunchedEffect(pagerState.settledPage) {
        val swipedRoute = MAIN_TABS.getOrNull(pagerState.settledPage)
        if (swipedRoute != null && state.route in MAIN_TABS && state.route != swipedRoute) {
            viewModel.navigate(swipedRoute)
        }
    }

    LaunchedEffect(state.message) {
        val msg = state.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeMessage()
    }

    val openApkPicker = {
        apkPicker.launch(arrayOf("application/vnd.android.package-archive", "*/*"))
    }

    val openAnyFilePicker = {
        anyFilePicker.launch(arrayOf("*/*"))
    }

    val requestStorageAccess = {
        runCatching {
            context.startActivity(viewModel.buildAllFilesAccessIntent())
        }.onFailure {
            scope.launch { snackbarHostState.showSnackbar("Open Android Settings → Apps → PocketSpace → Permissions") }
        }
        Unit
    }

    val showBottomBar = state.route in MAIN_TABS

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    NavigationBarItem(
                        selected = state.route == SpaceRoute.HOME,
                        onClick = {
                            viewModel.navigate(SpaceRoute.HOME)
                            scope.launch { pagerState.animateScrollToPage(0) }
                        },
                        icon = { Icon(Icons.Rounded.Apps, contentDescription = null) },
                        label = { Text("Space") }
                    )
                    NavigationBarItem(
                        selected = state.route == SpaceRoute.INSTALL,
                        onClick = {
                            viewModel.navigate(SpaceRoute.INSTALL)
                            scope.launch { pagerState.animateScrollToPage(1) }
                        },
                        icon = { Icon(Icons.Rounded.AddBox, contentDescription = null) },
                        label = { Text("Install") }
                    )
                    NavigationBarItem(
                        selected = state.route == SpaceRoute.SPACES,
                        onClick = {
                            viewModel.navigate(SpaceRoute.SPACES)
                            scope.launch { pagerState.animateScrollToPage(2) }
                        },
                        icon = { Icon(Icons.Rounded.Layers, contentDescription = null) },
                        label = { Text("Spaces") }
                    )
                    NavigationBarItem(
                        selected = state.route == SpaceRoute.ISOLATION,
                        onClick = {
                            viewModel.navigate(SpaceRoute.ISOLATION)
                            scope.launch { pagerState.animateScrollToPage(3) }
                        },
                        icon = { Icon(Icons.Rounded.Shield, contentDescription = null) },
                        label = { Text("Isolation") }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (state.route == SpaceRoute.FILES) {
                SpaceFilesScreen(
                    space = state.activeSpace,
                    files = state.spaceFiles,
                    hasAllFilesAccess = state.hasAllFilesAccess,
                    engineLinked = state.engineLinked,
                    onBack = { viewModel.navigateBack() },
                    onRefresh = { viewModel.syncActiveSpaceApps() },
                    onRequestStorageAccess = requestStorageAccess,
                    onImportFileClick = openAnyFilePicker,
                    onImportApkClick = openApkPicker,
                    onInstallApk = viewModel::installSavedApkFile,
                    onSaveToDownloads = viewModel::exportFileToDownloads,
                    onSaveAs = { entry ->
                        pendingSaveEntry = entry
                        saveAsPicker.launch(entry.name)
                    },
                    onShareFile = { entry ->
                        viewModel.buildShareIntent(entry).fold(
                            onSuccess = { intent ->
                                runCatching { context.startActivity(intent) }.onFailure { err ->
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Share failed: ${err.message}")
                                    }
                                }
                            },
                            onFailure = { err ->
                                scope.launch {
                                    snackbarHostState.showSnackbar("Share failed: ${err.message}")
                                }
                            }
                        )
                    },
                    onDeleteFile = viewModel::deleteFile
                )
            } else {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    when (MAIN_TABS[page]) {
                        SpaceRoute.HOME -> SpaceHomeScreen(
                            space = state.activeSpace,
                            engineLinked = state.engineLinked,
                            isLocked = state.isActiveSpaceLocked,
                            onUnlock = viewModel::unlockActiveSpace,
                            onRefreshApps = { viewModel.syncActiveSpaceApps() },
                            onOpenInstaller = { viewModel.navigate(SpaceRoute.INSTALL) },
                            onOpenFiles = { viewModel.navigate(SpaceRoute.FILES) },
                            onOpenIsolation = { viewModel.navigate(SpaceRoute.ISOLATION) },
                            onOpenSpaces = { viewModel.navigate(SpaceRoute.SPACES) },
                            onLaunchApp = { viewModel.launchApp(it.packageId) },
                            onUninstallApp = { viewModel.uninstallApp(it.packageId) }
                        )

                        SpaceRoute.INSTALL -> PlayStoreScreen(
                            space = state.activeSpace,
                            engineLinked = state.engineLinked,
                            gmsInstalled = state.gmsInstalled,
                            microGInstalled = state.microGInstalled,
                            playStoreInstalled = state.playStoreInstalled,
                            auroraInstalled = state.auroraInstalled,
                            fdroidInstalled = state.fdroidInstalled,
                            hostApps = state.hostApps,
                            cloningPackages = state.cloningPackages,
                            busyTaskLabel = state.busyTaskLabel,
                            downloadProgress = state.downloadProgress,
                            spaceFiles = state.spaceFiles,
                            onCloneHostApp = viewModel::cloneHostApp,
                            onRefreshHostApps = viewModel::refreshHostApps,
                            onInstallMicroG = viewModel::installMicroGForActiveSpace,
                            onInstallAuroraStore = viewModel::installAuroraStoreForActiveSpace,
                            onInstallFDroid = viewModel::installFDroidForActiveSpace,
                            onInstallHostGms = viewModel::installHostGmsForActiveSpace,
                            onUninstallGms = viewModel::uninstallGmsForActiveSpace,
                            onCancelTask = viewModel::cancelBusyTask,
                            onUninstallApp = viewModel::uninstallApp,
                            onOpenApp = viewModel::launchApp,
                            onImportApkClick = openApkPicker,
                            onInstallSavedApk = viewModel::installSavedApkFile
                        )

                        SpaceRoute.SPACES -> SpacesScreen(
                            spaces = state.spaces,
                            activeSpaceId = state.activeSpaceId,
                            onSelectSpace = viewModel::selectSpace,
                            onCreateSpace = viewModel::createSpace,
                            onDeleteSpace = viewModel::deleteSpace
                        )

                        SpaceRoute.ISOLATION -> IsolationScreen(
                            space = state.activeSpace,
                            hasAllFilesAccess = state.hasAllFilesAccess,
                            onRequestStorageAccess = requestStorageAccess,
                            onUpdateIsolation = viewModel::updateIsolation,
                            onClearCache = viewModel::clearActiveSpaceCache,
                            onExportBackup = viewModel::exportActiveSpaceBackup,
                            onRestartEngine = {
                                viewModel.restartEngine {
                                    val launchIntent = context.packageManager
                                        .getLaunchIntentForPackage(context.packageName)
                                        ?.apply {
                                            addFlags(
                                                android.content.Intent.FLAG_ACTIVITY_NEW_TASK or
                                                    android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK
                                            )
                                        }
                                    if (launchIntent != null) {
                                        runCatching { context.startActivity(launchIntent) }
                                    }
                                    android.os.Process.killProcess(android.os.Process.myPid())
                                }
                            }
                        )

                        else -> Unit
                    }
                }
            }
        }
    }
}
