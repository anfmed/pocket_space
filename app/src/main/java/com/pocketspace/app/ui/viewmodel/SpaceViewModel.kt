package com.pocketspace.app.ui.viewmodel

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pocketspace.app.core.engine.BlackBoxVirtualEngine
import com.pocketspace.app.core.engine.EngineResult
import com.pocketspace.app.core.engine.OpenSourceInstaller
import com.pocketspace.app.core.sandbox.SpaceStorageManager
import com.pocketspace.app.data.SpaceCatalog
import com.pocketspace.app.data.SpaceJsonCodec
import com.pocketspace.app.data.SpaceRepository
import com.pocketspace.app.model.HostAppInfo
import com.pocketspace.app.model.InstalledApp
import com.pocketspace.app.model.IsolationConfig
import com.pocketspace.app.model.SpaceFileEntry
import com.pocketspace.app.model.VirtualSpace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

enum class SpaceRoute {
    HOME,
    INSTALL,
    SPACES,
    ISOLATION,
    FILES
}

data class SpaceUiState(
    val spaces: List<VirtualSpace> = emptyList(),
    val activeSpaceId: String = "",
    val route: SpaceRoute = SpaceRoute.HOME,
    val routeBackStack: List<SpaceRoute> = emptyList(),
    val hostApps: List<HostAppInfo> = emptyList(),
    val cloningPackages: Set<String> = emptySet(),
    val gmsInstalled: Boolean = false,
    val microGInstalled: Boolean = false,
    val playStoreInstalled: Boolean = false,
    val auroraInstalled: Boolean = false,
    val fdroidInstalled: Boolean = false,
    val hasAllFilesAccess: Boolean = false,
    val engineLinked: Boolean = false,
    val busyTaskLabel: String? = null,
    val downloadProgress: Int? = null,
    val spaceFiles: List<SpaceFileEntry> = emptyList(),
    val message: String? = null,
    val unlockedSpaceIds: Set<String> = emptySet()
) {
    val activeSpace: VirtualSpace
        get() = spaces.firstOrNull { it.id == activeSpaceId }
            ?: spaces.firstOrNull()
            ?: SpaceCatalog.defaultSpaces().first()

    val isActiveSpaceLocked: Boolean
        get() = activeSpace.isolation.requirePin && activeSpace.id !in unlockedSpaceIds
}

class SpaceViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences("pocketspace_prefs", Context.MODE_PRIVATE)
    private val repository = SpaceRepository(
        readRaw = { prefs.getString(KEY_SPACES, null) },
        writeRaw = { json -> prefs.edit().putString(KEY_SPACES, json).apply() }
    )
    private val storageManager = SpaceStorageManager(application)

    private val _uiState = MutableStateFlow(SpaceUiState())
    val uiState: StateFlow<SpaceUiState> = _uiState.asStateFlow()

    private var activeTaskJob: Job? = null
    private var syncJob: Job? = null
    @Volatile
    private var taskCancelRequested: Boolean = false
    private var lastSyncMs: Long = 0L

    init {
        migrateLegacyFakeSeedIfNeeded()
        val initialSpaces = repository.loadSpaces().map { it.copy(installedApps = emptyList()) }
        initialSpaces.forEach { storageManager.ensureSpaceDirectories(it.id) }
        val firstSpace = initialSpaces.first()
        _uiState.value = SpaceUiState(
            spaces = initialSpaces,
            activeSpaceId = firstSpace.id,
            engineLinked = BlackBoxVirtualEngine.isEngineActive,
            hasAllFilesAccess = storageManager.hasAllFilesAccess(),
            spaceFiles = storageManager.listSpaceFiles(firstSpace.id, firstSpace.userId)
        )
        syncActiveSpaceApps(force = true)
        refreshHostApps()
    }

    private fun migrateLegacyFakeSeedIfNeeded() {
        val version = prefs.getInt(KEY_SCHEMA_VERSION, 0)
        if (version < CURRENT_SCHEMA_VERSION) {
            prefs.edit()
                .remove(KEY_SPACES)
                .putInt(KEY_SCHEMA_VERSION, CURRENT_SCHEMA_VERSION)
                .commit()
        }
    }

    fun navigate(route: SpaceRoute, pushHistory: Boolean = true) {
        _uiState.update { state ->
            if (state.route == route) return@update state
            val updatedStack = if (pushHistory) {
                (state.routeBackStack.filterNot { it == route } + state.route).takeLast(10)
            } else {
                state.routeBackStack
            }
            val active = state.activeSpace
            state.copy(
                route = route,
                routeBackStack = updatedStack,
                hasAllFilesAccess = storageManager.hasAllFilesAccess(),
                spaceFiles = if (route == SpaceRoute.FILES) {
                    storageManager.listSpaceFiles(active.id, active.userId)
                } else {
                    state.spaceFiles
                }
            )
        }
        val stale = System.currentTimeMillis() - lastSyncMs > SYNC_STALE_MS
        if (route == SpaceRoute.HOME && (stale || _uiState.value.activeSpace.installedApps.isEmpty())) {
            syncActiveSpaceApps(force = false)
        }
        if (route == SpaceRoute.INSTALL && _uiState.value.hostApps.isEmpty()) {
            refreshHostApps()
        }
    }

    /**
     * Handles Android system back gesture / button.
     * Returns true if consumed internally; false only when already at root HOME with empty history.
     */
    fun navigateBack(): Boolean {
        val state = _uiState.value
        if (state.route == SpaceRoute.HOME && state.routeBackStack.isEmpty()) {
            return false
        }
        if (state.routeBackStack.isNotEmpty()) {
            val previous = state.routeBackStack.last()
            val remaining = state.routeBackStack.dropLast(1)
            _uiState.update { st ->
                st.copy(
                    route = previous,
                    routeBackStack = remaining,
                    hasAllFilesAccess = storageManager.hasAllFilesAccess()
                )
            }
            return true
        }
        if (state.route != SpaceRoute.HOME) {
            _uiState.update { it.copy(route = SpaceRoute.HOME) }
            return true
        }
        return false
    }

    fun selectSpace(spaceId: String) {
        storageManager.ensureSpaceDirectories(spaceId)
        _uiState.update { state ->
            val target = state.spaces.firstOrNull { it.id == spaceId } ?: state.activeSpace
            state.copy(
                activeSpaceId = spaceId,
                route = SpaceRoute.HOME,
                routeBackStack = emptyList(),
                spaceFiles = storageManager.listSpaceFiles(target.id, target.userId)
            )
        }
        syncActiveSpaceApps()
    }

    fun refreshStoragePermission() {
        _uiState.update { it.copy(hasAllFilesAccess = storageManager.hasAllFilesAccess()) }
    }

    fun buildAllFilesAccessIntent(): Intent = storageManager.buildAllFilesAccessIntent()

    fun cancelBusyTask() {
        taskCancelRequested = true
        activeTaskJob?.cancel()
        activeTaskJob = null
        _uiState.update {
            it.copy(
                busyTaskLabel = null,
                downloadProgress = null,
                message = "Task cancelled"
            )
        }
        syncActiveSpaceApps(force = true)
    }

    fun restartEngine(onRestartReady: () -> Unit = {}) {
        val context = getApplication<Application>()
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                BlackBoxVirtualEngine.killSecondaryProcesses(context)
            }
            onRestartReady()
        }
    }

    fun syncActiveSpaceApps(force: Boolean = true) {
        if (!force && syncJob?.isActive == true) return
        val context = getApplication<Application>()
        val targetSpace = _uiState.value.activeSpace
        syncJob?.cancel()
        syncJob = viewModelScope.launch {
            val sync = withContext(Dispatchers.IO) {
                BlackBoxVirtualEngine.ensureSpaceUser(targetSpace.userId)
                val apps = BlackBoxVirtualEngine.listInstalledApps(context, targetSpace.userId)
                val pkgSet = apps.map { it.packageId }.toSet()
                val gms = ("com.google.android.gms" in pkgSet) || BlackBoxVirtualEngine.isGmsInstalled(targetSpace.userId)
                val gmsApkPath = apps.firstOrNull { it.packageId == "com.google.android.gms" }?.apkPath
                val vendingApkPath = apps.firstOrNull { it.packageId == "com.android.vending" }?.apkPath
                val microG = if (gmsApkPath != null || vendingApkPath != null) {
                    BlackBoxVirtualEngine.isMicroGFromApkPaths(context, gmsApkPath, vendingApkPath)
                } else {
                    false
                }
                val store = "com.android.vending" in pkgSet
                val aurora = "com.aurora.store" in pkgSet
                val fdroid = "org.fdroid.fdroid" in pkgSet
                val files = storageManager.listSpaceFiles(targetSpace.id, targetSpace.userId)
                SyncResult(apps, gms, microG, store, aurora, fdroid, files)
            }
            lastSyncMs = System.currentTimeMillis()
            _uiState.update { state ->
                val updatedSpaces = state.spaces.map { sp ->
                    if (sp.id == targetSpace.id) sp.copy(installedApps = sync.apps) else sp
                }
                if (state.activeSpaceId == targetSpace.id) {
                    state.copy(
                        spaces = updatedSpaces,
                        engineLinked = BlackBoxVirtualEngine.isEngineActive,
                        hasAllFilesAccess = storageManager.hasAllFilesAccess(),
                        gmsInstalled = sync.gmsInstalled,
                        microGInstalled = sync.microGInstalled,
                        playStoreInstalled = sync.playStoreInstalled,
                        auroraInstalled = sync.auroraInstalled,
                        fdroidInstalled = sync.fdroidInstalled,
                        spaceFiles = sync.files
                    )
                } else {
                    state.copy(spaces = updatedSpaces)
                }
            }
        }
    }

    fun refreshHostApps() {
        val context = getApplication<Application>()
        viewModelScope.launch {
            val apps = withContext(Dispatchers.IO) {
                runCatching { BlackBoxVirtualEngine.listHostUserApps(context) }
                    .getOrDefault(emptyList())
            }
            _uiState.update { it.copy(hostApps = apps) }
        }
    }

    fun createSpace(name: String, purpose: String, profileLabel: String?, quotaGb: Int) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return
        val id = "space-${System.currentTimeMillis()}"
        val nextUserId = (_uiState.value.spaces.maxOfOrNull { it.userId } ?: -1) + 1
        storageManager.ensureSpaceDirectories(id)
        viewModelScope.launch(Dispatchers.IO) {
            BlackBoxVirtualEngine.ensureSpaceUser(nextUserId)
        }
        val newSpace = VirtualSpace(
            id = id,
            userId = nextUserId,
            name = cleanName,
            purpose = purpose.trim().ifEmpty { "Isolated container for apps & files" },
            googleAccount = profileLabel?.trim()?.takeIf { it.isNotEmpty() },
            storageQuotaGb = quotaGb,
            accentHex = 0xFF057A55,
            isolation = IsolationConfig(),
            installedApps = emptyList()
        )
        persistAndUpdate { state ->
            state.copy(
                spaces = state.spaces + newSpace,
                activeSpaceId = id,
                route = SpaceRoute.HOME,
                routeBackStack = emptyList(),
                spaceFiles = storageManager.listSpaceFiles(id, nextUserId),
                message = "$cleanName (Space #$nextUserId) created"
            )
        }
        syncActiveSpaceApps()
    }

    fun deleteSpace(spaceId: String) {
        val current = _uiState.value.spaces
        if (current.size <= 1) return
        val target = current.firstOrNull { it.id == spaceId } ?: return
        storageManager.deleteSpaceDirectories(spaceId)
        viewModelScope.launch(Dispatchers.IO) {
            BlackBoxVirtualEngine.deleteSpaceUser(target.userId)
        }
        persistAndUpdate { state ->
            val remaining = state.spaces.filterNot { it.id == spaceId }
            val next = if (state.activeSpaceId == spaceId) remaining.first() else state.activeSpace
            state.copy(
                spaces = remaining,
                activeSpaceId = next.id,
                spaceFiles = storageManager.listSpaceFiles(next.id, next.userId),
                message = "${target.name} deleted"
            )
        }
        syncActiveSpaceApps()
    }

    fun installHostGmsForActiveSpace() {
        val space = _uiState.value.activeSpace
        if (_uiState.value.busyTaskLabel != null) return
        activeTaskJob = viewModelScope.launch {
            _uiState.update { it.copy(busyTaskLabel = "Installing host Google Play / GMS...", downloadProgress = null) }
            val result = withTimeoutOrNull(INSTALL_TIMEOUT_MS) {
                withContext(Dispatchers.IO) {
                    BlackBoxVirtualEngine.ensureSpaceUser(space.userId)
                    BlackBoxVirtualEngine.installGms(space.userId)
                }
            } ?: EngineResult.Failure("Host GMS install timed out after ${INSTALL_TIMEOUT_MS / 1000}s")
            _uiState.update {
                it.copy(
                    busyTaskLabel = null,
                    downloadProgress = null,
                    message = resultMessage(result)
                )
            }
            activeTaskJob = null
            syncActiveSpaceApps()
        }
    }

    fun uninstallGmsForActiveSpace() {
        val space = _uiState.value.activeSpace
        if (_uiState.value.busyTaskLabel != null) return
        activeTaskJob = viewModelScope.launch {
            _uiState.update { it.copy(busyTaskLabel = "Removing GMS from ${space.name}...") }
            val result = withContext(Dispatchers.IO) {
                BlackBoxVirtualEngine.uninstallGms(space.userId)
            }
            _uiState.update {
                it.copy(
                    busyTaskLabel = null,
                    message = resultMessage(result)
                )
            }
            activeTaskJob = null
            syncActiveSpaceApps()
        }
    }

    fun installMicroGForActiveSpace() {
        val space = _uiState.value.activeSpace
        if (_uiState.value.busyTaskLabel != null) return
        if (!BlackBoxVirtualEngine.isEngineActive) {
            showMessage("Cannot install microG: PocketSpace Core is not active.")
            return
        }

        taskCancelRequested = false
        activeTaskJob = viewModelScope.launch {
            _uiState.update {
                it.copy(busyTaskLabel = "Checking latest microG release...", downloadProgress = null)
            }
            val assetsResult = withContext(Dispatchers.IO) { OpenSourceInstaller.fetchMicroGAssets() }
            val assets = assetsResult.getOrElse { err ->
                _uiState.update {
                    it.copy(
                        busyTaskLabel = null,
                        downloadProgress = null,
                        message = "Failed to fetch microG release: ${err.message}"
                    )
                }
                activeTaskJob = null
                return@launch
            }

            val apkDir = File(storageManager.ensureSpaceDirectories(space.id), "apks")
            val outcomes = mutableListOf<String>()

            for (asset in assets) {
                if (taskCancelRequested) break
                _uiState.update {
                    it.copy(busyTaskLabel = "Downloading ${asset.label}...", downloadProgress = 0)
                }
                val downloadResult = withContext(Dispatchers.IO) {
                    OpenSourceInstaller.downloadApk(
                        asset = asset,
                        destDir = apkDir,
                        isCancelled = { taskCancelRequested }
                    ) { p ->
                        val mb = formatMb(p.downloadedBytes)
                        val label = if (p.percent != null) {
                            "Downloading ${p.label} (${p.percent}% · $mb)"
                        } else {
                            "Downloading ${p.label} ($mb)"
                        }
                        _uiState.update { st ->
                            st.copy(busyTaskLabel = label, downloadProgress = p.percent)
                        }
                    }
                }
                if (taskCancelRequested) break
                val file = downloadResult.getOrNull()
                if (file == null) {
                    val errMsg = downloadResult.exceptionOrNull()?.message ?: "unknown error"
                    outcomes.add("${asset.label}: download failed ($errMsg)")
                    continue
                }

                _uiState.update {
                    it.copy(busyTaskLabel = "Installing ${asset.label} into ${space.name}...", downloadProgress = null)
                }
                val installResult = withTimeoutOrNull(INSTALL_TIMEOUT_MS) {
                    withContext(Dispatchers.IO) {
                        BlackBoxVirtualEngine.ensureSpaceUser(space.userId)
                        BlackBoxVirtualEngine.installApkFile(file, space.userId, getApplication())
                    }
                } ?: EngineResult.Failure("Install timed out after ${INSTALL_TIMEOUT_MS / 1000}s")

                when (installResult) {
                    is EngineResult.Success -> outcomes.add("${asset.label}: installed")
                    is EngineResult.Failure -> outcomes.add("${asset.label}: ${installResult.message}")
                    is EngineResult.Unavailable -> outcomes.add("${asset.label}: ${installResult.message}")
                }
            }

            _uiState.update {
                it.copy(
                    busyTaskLabel = null,
                    downloadProgress = null,
                    spaceFiles = storageManager.listSpaceFiles(space.id, space.userId),
                    message = outcomes.joinToString(" · ")
                )
            }
            activeTaskJob = null
            syncActiveSpaceApps()
        }
    }

    fun installAuroraStoreForActiveSpace() {
        installRemoteSingleApp(
            label = "Aurora Store",
            fetchAsset = { OpenSourceInstaller.fetchAuroraStoreAsset() }
        )
    }

    fun installFDroidForActiveSpace() {
        installRemoteSingleApp(
            label = "F-Droid",
            fetchAsset = { OpenSourceInstaller.fetchFDroidAsset() }
        )
    }

    private fun installRemoteSingleApp(
        label: String,
        fetchAsset: () -> Result<com.pocketspace.app.core.engine.RemoteApkAsset>
    ) {
        val space = _uiState.value.activeSpace
        if (_uiState.value.busyTaskLabel != null) return
        if (!BlackBoxVirtualEngine.isEngineActive) {
            showMessage("Cannot install $label: PocketSpace Core is not active.")
            return
        }

        taskCancelRequested = false
        activeTaskJob = viewModelScope.launch {
            _uiState.update {
                it.copy(busyTaskLabel = "Checking $label on F-Droid...", downloadProgress = null)
            }
            val asset = withContext(Dispatchers.IO) { fetchAsset() }.getOrElse { err ->
                _uiState.update {
                    it.copy(
                        busyTaskLabel = null,
                        downloadProgress = null,
                        message = "Failed to reach F-Droid for $label: ${err.message}"
                    )
                }
                activeTaskJob = null
                return@launch
            }

            val apkDir = File(storageManager.ensureSpaceDirectories(space.id), "apks")
            val apkFile = withContext(Dispatchers.IO) {
                OpenSourceInstaller.downloadApk(
                    asset = asset,
                    destDir = apkDir,
                    isCancelled = { taskCancelRequested }
                ) { p ->
                    val mb = formatMb(p.downloadedBytes)
                    val progressLabel = if (p.percent != null) {
                        "Downloading $label (${p.percent}% · $mb)"
                    } else {
                        "Downloading $label ($mb)"
                    }
                    _uiState.update { st ->
                        st.copy(busyTaskLabel = progressLabel, downloadProgress = p.percent)
                    }
                }
            }.getOrElse { err ->
                if (taskCancelRequested) {
                    activeTaskJob = null
                    return@launch
                }
                _uiState.update {
                    it.copy(
                        busyTaskLabel = null,
                        downloadProgress = null,
                        message = "$label download failed: ${err.message}"
                    )
                }
                activeTaskJob = null
                return@launch
            }

            if (taskCancelRequested) {
                activeTaskJob = null
                return@launch
            }

            _uiState.update {
                it.copy(busyTaskLabel = "Installing $label into ${space.name}...", downloadProgress = null)
            }
            val installResult = withTimeoutOrNull(INSTALL_TIMEOUT_MS) {
                withContext(Dispatchers.IO) {
                    BlackBoxVirtualEngine.ensureSpaceUser(space.userId)
                    BlackBoxVirtualEngine.installApkFile(apkFile, space.userId, getApplication())
                }
            } ?: EngineResult.Failure(
                "$label install timed out after ${INSTALL_TIMEOUT_MS / 1000}s — the engine may be busy. Try tapping Install on the APK File tab after restarting PocketSpace."
            )

            _uiState.update {
                it.copy(
                    busyTaskLabel = null,
                    downloadProgress = null,
                    spaceFiles = storageManager.listSpaceFiles(space.id, space.userId),
                    message = when (installResult) {
                        is EngineResult.Success -> "$label installed! Open it from ${space.name}."
                        is EngineResult.Failure -> installResult.message
                        is EngineResult.Unavailable -> installResult.message
                    }
                )
            }
            activeTaskJob = null
            syncActiveSpaceApps()
        }
    }

    fun cloneHostApp(hostApp: HostAppInfo) {
        val space = _uiState.value.activeSpace
        if (hostApp.packageId in _uiState.value.cloningPackages) return
        viewModelScope.launch {
            _uiState.update { it.copy(cloningPackages = it.cloningPackages + hostApp.packageId) }
            val result = withTimeoutOrNull(INSTALL_TIMEOUT_MS) {
                withContext(Dispatchers.IO) {
                    BlackBoxVirtualEngine.ensureSpaceUser(space.userId)
                    BlackBoxVirtualEngine.cloneHostPackage(hostApp.packageId, space.userId)
                }
            } ?: EngineResult.Failure("${hostApp.name} clone timed out after ${INSTALL_TIMEOUT_MS / 1000}s")
            _uiState.update {
                it.copy(
                    cloningPackages = it.cloningPackages - hostApp.packageId,
                    message = when (result) {
                        is EngineResult.Success -> "${hostApp.name} cloned into ${space.name}!"
                        is EngineResult.Failure -> result.message
                        is EngineResult.Unavailable -> result.message
                    }
                )
            }
            syncActiveSpaceApps()
        }
    }

    fun importApk(uri: Uri) {
        val space = _uiState.value.activeSpace
        if (_uiState.value.busyTaskLabel != null) return
        activeTaskJob = viewModelScope.launch {
            _uiState.update { it.copy(busyTaskLabel = "Copying & installing APK...", downloadProgress = null) }
            val copyResult = withContext(Dispatchers.IO) {
                storageManager.importApkIntoSpace(space.id, uri)
            }
            val copied = copyResult.getOrElse { err ->
                _uiState.update {
                    it.copy(busyTaskLabel = null, message = "Could not read APK: ${err.message ?: "unknown error"}")
                }
                activeTaskJob = null
                return@launch
            }
            val apkPath = copied.apkPath
            val installResult = if (apkPath != null) {
                withTimeoutOrNull(INSTALL_TIMEOUT_MS) {
                    withContext(Dispatchers.IO) {
                        BlackBoxVirtualEngine.ensureSpaceUser(space.userId)
                        BlackBoxVirtualEngine.installApkFile(File(apkPath), space.userId, getApplication())
                    }
                } ?: EngineResult.Failure("${copied.name} install timed out after ${INSTALL_TIMEOUT_MS / 1000}s")
            } else {
                EngineResult.Failure("APK copy path missing")
            }

            _uiState.update {
                it.copy(
                    busyTaskLabel = null,
                    spaceFiles = storageManager.listSpaceFiles(space.id, space.userId),
                    message = when (installResult) {
                        is EngineResult.Success -> "${copied.name} installed into ${space.name}!"
                        is EngineResult.Failure -> installResult.message
                        is EngineResult.Unavailable -> installResult.message
                    }
                )
            }
            activeTaskJob = null
            syncActiveSpaceApps()
        }
    }

    fun importAnyFile(uri: Uri) {
        val space = _uiState.value.activeSpace
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                storageManager.importFileIntoSpace(space.id, uri)
            }
            val msg = result.fold(
                onSuccess = { entry -> "Imported ${entry.name} to ${entry.folder}" },
                onFailure = { err -> "Import failed: ${err.message ?: "unknown error"}" }
            )
            _uiState.update {
                it.copy(
                    spaceFiles = storageManager.listSpaceFiles(space.id, space.userId),
                    message = msg
                )
            }
        }
    }

    fun exportFileToDownloads(entry: SpaceFileEntry) {
        val space = _uiState.value.activeSpace
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                storageManager.exportFileToMainDownloads(space.name, entry)
            }
            val msg = result.fold(
                onSuccess = { it },
                onFailure = { err -> "Transfer failed: ${err.message ?: "unknown error"}" }
            )
            showMessage(msg)
        }
    }

    fun exportFileToUri(entry: SpaceFileEntry, destUri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                storageManager.exportFileToUri(entry, destUri)
            }
            val msg = result.fold(
                onSuccess = { it },
                onFailure = { err -> "Save failed: ${err.message ?: "unknown error"}" }
            )
            showMessage(msg)
        }
    }

    fun buildShareIntent(entry: SpaceFileEntry): Result<Intent> = storageManager.buildShareIntent(entry)

    fun installSavedApkFile(entry: SpaceFileEntry) {
        val space = _uiState.value.activeSpace
        if (_uiState.value.busyTaskLabel != null) return
        activeTaskJob = viewModelScope.launch {
            _uiState.update { it.copy(busyTaskLabel = "Installing ${entry.name}...", downloadProgress = null) }
            val installResult = withTimeoutOrNull(INSTALL_TIMEOUT_MS) {
                withContext(Dispatchers.IO) {
                    BlackBoxVirtualEngine.ensureSpaceUser(space.userId)
                    BlackBoxVirtualEngine.installApkFile(File(entry.absolutePath), space.userId, getApplication())
                }
            } ?: EngineResult.Failure("${entry.name} install timed out after ${INSTALL_TIMEOUT_MS / 1000}s")
            _uiState.update {
                it.copy(
                    busyTaskLabel = null,
                    message = resultMessage(installResult)
                )
            }
            activeTaskJob = null
            syncActiveSpaceApps()
        }
    }

    fun uninstallApp(packageId: String) {
        val space = _uiState.value.activeSpace
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                BlackBoxVirtualEngine.uninstallPackage(packageId, space.userId)
            }
            _uiState.update { it.copy(message = resultMessage(result)) }
            syncActiveSpaceApps()
        }
    }

    fun launchApp(packageId: String) {
        val space = _uiState.value.activeSpace
        val context = getApplication<Application>()
        viewModelScope.launch {
            val result = withTimeoutOrNull(LAUNCH_TIMEOUT_MS) {
                withContext(Dispatchers.IO) {
                    BlackBoxVirtualEngine.launchApp(packageId, space.userId, context)
                }
            } ?: EngineResult.Failure(
                "Engine did not respond while opening $packageId. Open Isolation → Restart Engine to reset it."
            )
            if (result is EngineResult.Failure || result is EngineResult.Unavailable) {
                showMessage(resultMessage(result))
            }
        }
    }

    fun updateIsolation(transform: (IsolationConfig) -> IsolationConfig) {
        updateActiveSpace { it.copy(isolation = transform(it.isolation)) }
    }

    fun clearActiveSpaceCache() {
        val spaceId = _uiState.value.activeSpaceId
        persistAndUpdate { state ->
            state.copy(
                spaces = SpaceRepository.clearSpaceCache(state.spaces, spaceId),
                message = "Cleared space cache metadata"
            )
        }
    }

    fun exportActiveSpaceBackup() {
        val space = _uiState.value.activeSpace
        val json = SpaceJsonCodec.encodeSpace(space).toString(2)
        val file = storageManager.exportBackupJson(space.id, json)
        _uiState.update {
            it.copy(
                spaceFiles = storageManager.listSpaceFiles(space.id, space.userId),
                message = "Backup saved to ${file.name}"
            )
        }
    }

    fun deleteFile(entry: SpaceFileEntry) {
        if (storageManager.deleteFile(entry.absolutePath)) {
            _uiState.update {
                val active = it.activeSpace
                it.copy(
                    spaceFiles = storageManager.listSpaceFiles(active.id, active.userId),
                    message = "Deleted ${entry.name}"
                )
            }
        }
    }

    fun unlockActiveSpace(pin: String): Boolean {
        val space = _uiState.value.activeSpace
        return if (pin == space.isolation.pinCode) {
            _uiState.update { it.copy(unlockedSpaceIds = it.unlockedSpaceIds + space.id) }
            true
        } else {
            false
        }
    }

    fun consumeMessage() {
        _uiState.update { it.copy(message = null) }
    }

    private fun resultMessage(result: EngineResult): String = when (result) {
        is EngineResult.Success -> result.message
        is EngineResult.Unavailable -> result.message
        is EngineResult.Failure -> result.message
    }

    private fun formatMb(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return String.format("%.1f MB", mb)
    }

    private fun showMessage(text: String) {
        _uiState.update { it.copy(message = text) }
    }

    private fun updateActiveSpace(transform: (VirtualSpace) -> VirtualSpace) {
        val spaceId = _uiState.value.activeSpaceId
        persistAndUpdate { state ->
            state.copy(
                spaces = state.spaces.map { if (it.id == spaceId) transform(it) else it }
            )
        }
    }

    private fun persistAndUpdate(transform: (SpaceUiState) -> SpaceUiState) {
        _uiState.update { current ->
            val next = transform(current)
            val toSave = next.spaces.map { it.copy(installedApps = emptyList()) }
            repository.saveSpaces(toSave)
            next
        }
    }

    private data class SyncResult(
        val apps: List<InstalledApp>,
        val gmsInstalled: Boolean,
        val microGInstalled: Boolean,
        val playStoreInstalled: Boolean,
        val auroraInstalled: Boolean,
        val fdroidInstalled: Boolean,
        val files: List<SpaceFileEntry>
    )

    companion object {
        private const val KEY_SPACES = "virtual_spaces_json"
        private const val KEY_SCHEMA_VERSION = "schema_version"
        private const val CURRENT_SCHEMA_VERSION = 4
        private const val INSTALL_TIMEOUT_MS = 60_000L
        private const val LAUNCH_TIMEOUT_MS = 8_000L
        private const val SYNC_STALE_MS = 15_000L
    }
}
