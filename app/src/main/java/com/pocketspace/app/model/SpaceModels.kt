package com.pocketspace.app.model

enum class AppCategory(val label: String) {
    MESSAGING("Messaging"),
    SOCIAL("Social"),
    GAMES("Games"),
    PRODUCTIVITY("Productivity"),
    MEDIA("Media"),
    FINANCE("Finance"),
    UTILITIES("Utilities")
}

enum class AppSource {
    PLAY_STORE,
    HOST_CLONE,
    SIDELOAD_APK
}

data class HostAppInfo(
    val packageId: String,
    val name: String,
    val version: String,
    val sizeMb: Int = 0
)

data class CatalogApp(
    val id: String,
    val name: String,
    val packageId: String,
    val developer: String,
    val category: AppCategory,
    val version: String,
    val sizeMb: Int,
    val rating: Double,
    val downloads: String,
    val description: String,
    val accentHex: Long
)

data class InstalledApp(
    val appId: String,
    val packageId: String,
    val name: String,
    val developer: String,
    val category: AppCategory,
    val version: String,
    val sizeMb: Int,
    val dataMb: Int,
    val cacheMb: Int,
    val source: AppSource,
    val accentHex: Long,
    val apkPath: String? = null,
    val cameraAllowed: Boolean = false,
    val micAllowed: Boolean = false,
    val locationAllowed: Boolean = false,
    val storageAllowed: Boolean = true,
    val contactsAllowed: Boolean = false,
    val notificationsAllowed: Boolean = true
) {
    val totalMb: Int get() = sizeMb + dataMb + cacheMb
}

data class IsolationConfig(
    val isolateStorage: Boolean = true,
    val isolateClipboard: Boolean = true,
    val hideHostApps: Boolean = true,
    val separatePlayServices: Boolean = true,
    val blockHostContacts: Boolean = true,
    val requirePin: Boolean = false,
    val pinCode: String = "2480",
    val deviceModel: String = "Pixel 9 Pro",
    val androidVersion: String = "Android 15",
    val virtualRegion: String = "Bangladesh (BD)"
)

data class VirtualSpace(
    val id: String,
    val userId: Int = 0,
    val name: String,
    val purpose: String,
    val googleAccount: String?,
    val storageQuotaGb: Int,
    val accentHex: Long,
    val isolation: IsolationConfig,
    val installedApps: List<InstalledApp>
) {
    fun usedStorageMb(): Int {
        val systemBaseMb = 285
        return systemBaseMb + installedApps.sumOf { it.totalMb }
    }
}

data class SpaceFileEntry(
    val name: String,
    val folder: String,
    val absolutePath: String,
    val sizeBytes: Long,
    val isApk: Boolean
)
