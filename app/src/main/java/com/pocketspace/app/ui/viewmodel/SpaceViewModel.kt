package com.pocketspace.app.ui.viewmodel

import android.app.Application
import android.content.Context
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class SpaceRoute {
    HOME,
    INSTALL,
    SPACES,
    ISOLATION,
    FILES,
    BROWSER
}

data class SpaceUiState(
    val spaces: List<VirtualSpace> = emptyList(),
    val activeSpaceId: String = "",
    val route: SpaceRoute = SpaceRoute.HOME,
    val hostApps: List<HostAppInfo> = emptyList(),
    val cloningPackages: Set<String> = emptySet(),
    val gmsInstalled: Boolean = false,
    val microGInstalled: Boolean = false,
    val playStoreInstalled: Boolean = false,
    val auroraInstalled: Boolean = false,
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

    init {
        migrateLegacyFakeSeedIfNeeded()
        val initialSpaces = repository.loadSpaces().map { it.copy(installedApps = emptyList()) }
        initialSpaces.forEach { storageManager.ensureSpaceDirectories(it.id) }
        val firstSpace = initialSpaces.first()
        _uiState.value = SpaceUiState(
            spaces = initialSpaces,
            activeSpaceId = firstSpace.id,
            engineLinked = BlackBoxVirtualEngine.isEngineActive,
            spaceFiles = storageManager.listSpaceFiles(firstSpace.id)
        )
        syncActiveSpaceApps()
        refreshHostApps()
    }

    /**
     * Clears pre-v4 mock seed data (fake WhatsApp/Notion/Clash Royale and fake emails)
     * so every space reflects only real BlackBoxCore containers.
     */
    private fun migrateLegacyFakeSeedIfNeeded() {
        val version = prefs.getInt(KEY_SCHEMA_VERSION, 0)
        if (version < CURRENT_SCHEMA_VERSION) {
            prefs.edit()
                .remove(KEY_SPACES)
                .putInt(KEY_SCHEMA_VERSION, CURRENT_SCHEMA_VERSION)
                .commit()
        }
    }

    fun navigate(route: SpaceRoute) {
        _uiState.update { state ->
            state.copy(
                route = route,
                spaceFiles = if (route == SpaceRoute.FILES || route == SpaceRoute.INSTALL) {
                    storageManager.listSpaceFiles(state.activeSpaceId)
                } else {
                    state.spaceFiles
                }
            )
        }
        if (route == SpaceRoute.HOME || route == SpaceRoute.INSTALL) {
            syncActiveSpaceApps()
        }
        if (route == SpaceRoute.INSTALL) {
            refreshHostApps()
        }
    }

    fun selectSpace(spaceId: String) {
        storageManager.ensureSpaceDirectories(spaceId)
        _uiState.update { state ->
            state.copy(
                activeSpaceId = spaceId,
                route = SpaceRoute.HOME,
                spaceFiles = storageManager.listSpaceFiles(spaceId)
            )
        }
        syncActiveSpaceApps()
    }

    /**
     * Queries BlackBoxCore directly for apps actually installed inside the active virtual space.
     * Nothing fake is ever kept or displayed.
     */
    fun syncActiveSpaceApps() {
        val context = getApplication<Application>()
        val targetSpace = _uiState.value.activeSpace
        viewModelScope.launch {
            val (liveApps, gmsFlag, microGFlag, storeFlag, auroraFlag) = withContext(Dispatchers.IO) {
                BlackBoxVirtualEngine.ensureSpaceUser(targetSpace.userId)
                val apps = BlackBoxVirtualEngine.listInstalledApps(context, targetSpace.userId)
                val pkgSet = apps.map { it.packageId }.toSet()
                val gms = BlackBoxVirtualEngine.isGmsInstalled(targetSpace.userId)
                val microG = "com.google.android.gms" in pkgSet
                val store = "com.android.vending" in pkgSet
                val aurora = "com.aurora.store" in pkgSet
                SyncResult(apps, gms, microG, store, aurora)
            }
            _uiState.update { state ->
                val updatedSpaces = state.spaces.map { sp ->
                    if (sp.id == targetSpace.id) sp.copy(installedApps = liveApps) else sp
                }
                if (state.activeSpaceId == targetSpace.id) {
                    state.copy(
                        spaces = updatedSpaces,
                        engineLinked = BlackBoxVirtualEngine.isEngineActive,
                        gmsInstalled = gmsFlag,
                        microGInstalled = microGFlag,
                        playStoreInstalled = storeFlag,
                        auroraInstalled = auroraFlag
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

    fun createSpace(name: String, purpose: String, googleAccount: String?, quotaGb: Int) {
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
            purpose = purpose.trim().ifEmpty { "Isolated virtual container" },
            googleAccount = googleAccount?.trim()?.takeIf { it.isNotEmpty() },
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
                spaceFiles = storageManager.listSpaceFiles(id),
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
                spaceFiles = storageManager.listSpaceFiles(next.id),
                message = "${target.name} deleted"
            )
        }
        syncActiveSpaceApps()
    }

    fun installHostGmsForActiveSpace() {
        val space = _uiState.value.activeSpace
        if (_uiState.value.busyTaskLabel != null) return
        viewModelScope.launch {
            _uiState.update { it.copy(busyTaskLabel = "Installing host Google Play / GMS...", downloadProgress = null) }
            val result = withContext(Dispatchers.IO) {
                BlackBoxVirtualEngine.ensureSpaceUser(space.userId)
                BlackBoxVirtualEngine.installGms(space.userId)
            }
            _uiState.update {
                it.copy(
                    busyTaskLabel = null,
                    downloadProgress = null,
                    message = resultMessage(result)
                )
            }
            syncActiveSpaceApps()
        }
    }

    fun uninstallGmsForActiveSpace() {
        val space = _uiState.value.activeSpace
        if (_uiState.value.busyTaskLabel != null) return
        viewModelScope.launch {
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
            syncActiveSpaceApps()
        }
    }

    /**
     * Downloads real open-source microG Services + Companion APKs from github.com/microg/GmsCore
     * and installs them directly inside the active virtual space via BlackBoxCore.
     */
    fun installMicroGForActiveSpace() {
        val space = _uiState.value.activeSpace
        if (_uiState.value.busyTaskLabel != null) return
        if (!BlackBoxVirtualEngine.isEngineActive) {
            showMessage("Cannot install microG: BlackBox engine is not active.")
            return
        }

        viewModelScope.launch {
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
                return@launch
            }

            val apkDir = File(storageManager.ensureSpaceDirectories(space.id), "apks")
            val outcomes = mutableListOf<String>()

            for (asset in assets) {
                _uiState.update {
                    it.copy(busyTaskLabel = "Downloading ${asset.label}...", downloadProgress = 0)
                }
                val downloadResult = withContext(Dispatchers.IO) {
                    OpenSourceInstaller.downloadApk(asset, apkDir) { p ->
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
                val file = downloadResult.getOrNull()
                if (file == null) {
                    val errMsg = downloadResult.exceptionOrNull()?.message ?: "unknown error"
                    outcomes.add("${asset.label}: download failed ($errMsg)")
                    continue
                }

                _uiState.update {
                    it.copy(busyTaskLabel = "Installing ${asset.label} into ${space.name}...", downloadProgress = null)
                }
                val installResult = withContext(Dispatchers.IO) {
                    BlackBoxVirtualEngine.ensureSpaceUser(space.userId)
                    BlackBoxVirtualEngine.installApkFile(file, space.userId, getApplication())
                }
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
                    spaceFiles = storageManager.listSpaceFiles(space.id),
                    message = outcomes.joinToString(" · ")
                )
            }
            syncActiveSpaceApps()
        }
    }

    /**
     * Downloads real open-source Aurora Store APK from F-Droid and installs it directly
     * inside the active virtual space as a real launchable app icon.
     */
    fun installAuroraStoreForActiveSpace() {
        val space = _uiState.value.activeSpace
        if (_uiState.value.busyTaskLabel != null) return
        if (!BlackBoxVirtualEngine.isEngineActive) {
            showMessage("Cannot install Aurora Store: BlackBox engine is not active.")
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(busyTaskLabel = "Checking Aurora Store on F-Droid...", downloadProgress = null)
            }
            val asset = withContext(Dispatchers.IO) {
                OpenSourceInstaller.fetchAuroraStoreAsset()
            }.getOrElse { err ->
                _uiState.update {
                    it.copy(
                        busyTaskLabel = null,
                        downloadProgress = null,
                        message = "Failed to reach F-Droid: ${err.message}"
                    )
                }
                return@launch
            }

            val apkDir = File(storageManager.ensureSpaceDirectories(space.id), "apks")
            val apkFile = withContext(Dispatchers.IO) {
                OpenSourceInstaller.downloadApk(asset, apkDir) { p ->
                    val mb = formatMb(p.downloadedBytes)
                    val label = if (p.percent != null) {
                        "Downloading Aurora Store (${p.percent}% · $mb)"
                    } else {
                        "Downloading Aurora Store ($mb)"
                    }
                    _uiState.update { st ->
                        st.copy(busyTaskLabel = label, downloadProgress = p.percent)
                    }
                }
            }.getOrElse { err ->
                _uiState.update {
                    it.copy(
                        busyTaskLabel = null,
                        downloadProgress = null,
                        message = "Aurora Store download failed: ${err.message}"
                    )
                }
                return@launch
            }

            _uiState.update {
                it.copy(busyTaskLabel = "Installing Aurora Store into ${space.name}...", downloadProgress = null)
            }
            val installResult = withContext(Dispatchers.IO) {
                BlackBoxVirtualEngine.ensureSpaceUser(space.userId)
                BlackBoxVirtualEngine.installApkFile(apkFile, space.userId, getApplication())
            }

            _uiState.update {
                it.copy(
                    busyTaskLabel = null,
                    downloadProgress = null,
                    spaceFiles = storageManager.listSpaceFiles(space.id),
                    message = when (installResult) {
                        is EngineResult.Success -> "Aurora Store installed! Open it from ${space.name}."
                        is EngineResult.Failure -> installResult.message
                        is EngineResult.Unavailable -> installResult.message
                    }
                )
            }
            syncActiveSpaceApps()
        }
    }

    /**
     * Clones a real app installed on main Android into the active space.
     * ONLY shows up on the space launcher if BlackBoxCore actually reports success.
     */
    fun cloneHostApp(hostApp: HostAppInfo) {
        val space = _uiState.value.activeSpace
        if (hostApp.packageId in _uiState.value.cloningPackages) return
        viewModelScope.launch {
            _uiState.update { it.copy(cloningPackages = it.cloningPackages + hostApp.packageId) }
            val result = withContext(Dispatchers.IO) {
                BlackBoxVirtualEngine.ensureSpaceUser(space.userId)
                BlackBoxVirtualEngine.cloneHostPackage(hostApp.packageId, space.userId)
            }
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

    /**
     * Copies a user-selected APK file into the space and installs it directly into BlackBoxCore.
     * Never adds a fake app card if BlackBoxCore fails to install it.
     */
    fun importApk(uri: Uri) {
        val space = _uiState.value.activeSpace
        if (_uiState.value.busyTaskLabel != null) return
        viewModelScope.launch {
            _uiState.update { it.copy(busyTaskLabel = "Copying & installing APK...", downloadProgress = null) }
            val copyResult = withContext(Dispatchers.IO) {
                storageManager.importApkIntoSpace(space.id, uri)
            }
            val copied = copyResult.getOrElse { err ->
                _uiState.update {
                    it.copy(busyTaskLabel = null, message = "Could not read APK: ${err.message ?: "unknown error"}")
                }
                return@launch
            }
            val apkPath = copied.apkPath
            val installResult = if (apkPath != null) {
                withContext(Dispatchers.IO) {
                    BlackBoxVirtualEngine.ensureSpaceUser(space.userId)
                    BlackBoxVirtualEngine.installApkFile(File(apkPath), space.userId, getApplication())
                }
            } else {
                EngineResult.Failure("APK copy path missing")
            }

            _uiState.update {
                it.copy(
                    busyTaskLabel = null,
                    spaceFiles = storageManager.listSpaceFiles(space.id),
                    message = when (installResult) {
                        is EngineResult.Success -> "${copied.name} installed into ${space.name}!"
                        is EngineResult.Failure -> installResult.message
                        is EngineResult.Unavailable -> installResult.message
                    }
                )
            }
            syncActiveSpaceApps()
        }
    }

    fun installSavedApkFile(entry: SpaceFileEntry) {
        val space = _uiState.value.activeSpace
        if (_uiState.value.busyTaskLabel != null) return
        viewModelScope.launch {
            _uiState.update { it.copy(busyTaskLabel = "Installing ${entry.name}...", downloadProgress = null) }
            val installResult = withContext(Dispatchers.IO) {
                BlackBoxVirtualEngine.ensureSpaceUser(space.userId)
                BlackBoxVirtualEngine.installApkFile(File(entry.absolutePath), space.userId, getApplication())
            }
            _uiState.update {
                it.copy(
                    busyTaskLabel = null,
                    message = resultMessage(installResult)
                )
            }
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
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                BlackBoxVirtualEngine.launchApp(packageId, space.userId)
            }
            if (result is EngineResult.Failure || result is EngineResult.Unavailable) {
                showMessage(resultMessage(result))
            }
        }
    }

    fun updateGoogleAccount(email: String?) {
        val cleaned = email?.trim()?.takeIf { it.isNotEmpty() }
        updateActiveSpace { it.copy(googleAccount = cleaned) }
        showMessage(if (cleaned != null) "Space note set to $cleaned" else "Cleared space account note")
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
                spaceFiles = storageManager.listSpaceFiles(space.id),
                message = "Backup saved to ${file.name}"
            )
        }
    }

    fun deleteFile(entry: SpaceFileEntry) {
        if (storageManager.deleteFile(entry.absolutePath)) {
            _uiState.update {
                it.copy(
                    spaceFiles = storageManager.listSpaceFiles(it.activeSpaceId),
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
            // Persist container config without caching stale fake installed app lists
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
        val auroraInstalled: Boolean
    )

    companion object {
        private const val KEY_SPACES = "virtual_spaces_json"
        private const val KEY_SCHEMA_VERSION = "schema_version"
        private const val CURRENT_SCHEMA_VERSION = 4
    }
}
