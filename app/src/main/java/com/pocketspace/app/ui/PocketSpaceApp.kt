package com.pocketspace.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.pocketspace.app.ui.screens.IsolationScreen
import com.pocketspace.app.ui.screens.PlayStoreScreen
import com.pocketspace.app.ui.screens.SandboxBrowserScreen
import com.pocketspace.app.ui.screens.SpaceFilesScreen
import com.pocketspace.app.ui.screens.SpaceHomeScreen
import com.pocketspace.app.ui.screens.SpacesScreen
import com.pocketspace.app.ui.viewmodel.SpaceRoute
import com.pocketspace.app.ui.viewmodel.SpaceViewModel

@Composable
fun PocketSpaceApp(viewModel: SpaceViewModel) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    val apkPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importApk(uri)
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

    val showBottomBar = state.route in listOf(
        SpaceRoute.HOME,
        SpaceRoute.INSTALL,
        SpaceRoute.SPACES,
        SpaceRoute.ISOLATION
    )

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    NavigationBarItem(
                        selected = state.route == SpaceRoute.HOME,
                        onClick = { viewModel.navigate(SpaceRoute.HOME) },
                        icon = { Icon(Icons.Rounded.Apps, contentDescription = null) },
                        label = { Text("Space") }
                    )
                    NavigationBarItem(
                        selected = state.route == SpaceRoute.INSTALL,
                        onClick = { viewModel.navigate(SpaceRoute.INSTALL) },
                        icon = { Icon(Icons.Rounded.AddBox, contentDescription = null) },
                        label = { Text("Install") }
                    )
                    NavigationBarItem(
                        selected = state.route == SpaceRoute.SPACES,
                        onClick = { viewModel.navigate(SpaceRoute.SPACES) },
                        icon = { Icon(Icons.Rounded.Layers, contentDescription = null) },
                        label = { Text("Spaces") }
                    )
                    NavigationBarItem(
                        selected = state.route == SpaceRoute.ISOLATION,
                        onClick = { viewModel.navigate(SpaceRoute.ISOLATION) },
                        icon = { Icon(Icons.Rounded.Shield, contentDescription = null) },
                        label = { Text("Isolation") }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            when (state.route) {
                SpaceRoute.HOME -> SpaceHomeScreen(
                    space = state.activeSpace,
                    engineLinked = state.engineLinked,
                    isLocked = state.isActiveSpaceLocked,
                    onUnlock = viewModel::unlockActiveSpace,
                    onRefreshApps = viewModel::syncActiveSpaceApps,
                    onOpenInstaller = { viewModel.navigate(SpaceRoute.INSTALL) },
                    onOpenFiles = { viewModel.navigate(SpaceRoute.FILES) },
                    onOpenBrowser = { viewModel.navigate(SpaceRoute.BROWSER) },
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
                    hostApps = state.hostApps,
                    cloningPackages = state.cloningPackages,
                    busyTaskLabel = state.busyTaskLabel,
                    downloadProgress = state.downloadProgress,
                    spaceFiles = state.spaceFiles,
                    onCloneHostApp = viewModel::cloneHostApp,
                    onRefreshHostApps = viewModel::refreshHostApps,
                    onInstallMicroG = viewModel::installMicroGForActiveSpace,
                    onInstallAuroraStore = viewModel::installAuroraStoreForActiveSpace,
                    onInstallHostGms = viewModel::installHostGmsForActiveSpace,
                    onUninstallGms = viewModel::uninstallGmsForActiveSpace,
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
                    onUpdateIsolation = viewModel::updateIsolation,
                    onClearCache = viewModel::clearActiveSpaceCache,
                    onExportBackup = viewModel::exportActiveSpaceBackup
                )

                SpaceRoute.FILES -> SpaceFilesScreen(
                    space = state.activeSpace,
                    files = state.spaceFiles,
                    onBack = { viewModel.navigate(SpaceRoute.HOME) },
                    onImportApkClick = openApkPicker,
                    onDeleteFile = viewModel::deleteFile
                )

                SpaceRoute.BROWSER -> SandboxBrowserScreen(
                    space = state.activeSpace,
                    onBack = { viewModel.navigate(SpaceRoute.HOME) }
                )
            }
        }
    }
}
