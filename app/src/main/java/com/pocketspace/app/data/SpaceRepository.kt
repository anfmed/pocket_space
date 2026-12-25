package com.pocketspace.app.data

import com.pocketspace.app.model.AppCategory
import com.pocketspace.app.model.AppSource
import com.pocketspace.app.model.InstalledApp
import com.pocketspace.app.model.IsolationConfig
import com.pocketspace.app.model.VirtualSpace
import org.json.JSONArray
import org.json.JSONObject

/**
 * Pure JSON serializer/deserializer using Android built-in org.json
 * so there are zero KSP/kapt annotation-processor risks in CI builds.
 */
object SpaceJsonCodec {

    fun encodeSpaces(spaces: List<VirtualSpace>): String {
        val array = JSONArray()
        spaces.forEach { space ->
            array.put(encodeSpace(space))
        }
        return array.toString(2)
    }

    fun decodeSpaces(raw: String): List<VirtualSpace> {
        if (raw.isBlank()) return emptyList()
        val array = JSONArray(raw)
        val result = mutableListOf<VirtualSpace>()
        for (i in 0 until array.length()) {
            result.add(decodeSpace(array.getJSONObject(i)))
        }
        return result
    }

    fun encodeSpace(space: VirtualSpace): JSONObject {
        val iso = JSONObject().apply {
            put("isolateStorage", space.isolation.isolateStorage)
            put("isolateClipboard", space.isolation.isolateClipboard)
            put("hideHostApps", space.isolation.hideHostApps)
            put("separatePlayServices", space.isolation.separatePlayServices)
            put("blockHostContacts", space.isolation.blockHostContacts)
            put("requirePin", space.isolation.requirePin)
            put("pinCode", space.isolation.pinCode)
            put("deviceModel", space.isolation.deviceModel)
            put("androidVersion", space.isolation.androidVersion)
            put("virtualRegion", space.isolation.virtualRegion)
        }

        val appsArray = JSONArray()
        space.installedApps.forEach { app ->
            appsArray.put(
                JSONObject().apply {
                    put("appId", app.appId)
                    put("packageId", app.packageId)
                    put("name", app.name)
                    put("developer", app.developer)
                    put("category", app.category.name)
                    put("version", app.version)
                    put("sizeMb", app.sizeMb)
                    put("dataMb", app.dataMb)
                    put("cacheMb", app.cacheMb)
                    put("source", app.source.name)
                    put("accentHex", app.accentHex)
                    put("apkPath", app.apkPath ?: JSONObject.NULL)
                    put("cameraAllowed", app.cameraAllowed)
                    put("micAllowed", app.micAllowed)
                    put("locationAllowed", app.locationAllowed)
                    put("storageAllowed", app.storageAllowed)
                    put("contactsAllowed", app.contactsAllowed)
                    put("notificationsAllowed", app.notificationsAllowed)
                }
            )
        }

        return JSONObject().apply {
            put("id", space.id)
            put("userId", space.userId)
            put("name", space.name)
            put("purpose", space.purpose)
            put("googleAccount", space.googleAccount ?: JSONObject.NULL)
            put("storageQuotaGb", space.storageQuotaGb)
            put("accentHex", space.accentHex)
            put("isolation", iso)
            put("installedApps", appsArray)
        }
    }

    private fun decodeSpace(obj: JSONObject): VirtualSpace {
        val isoObj = obj.optJSONObject("isolation") ?: JSONObject()
        val isolation = IsolationConfig(
            isolateStorage = isoObj.optBoolean("isolateStorage", true),
            isolateClipboard = isoObj.optBoolean("isolateClipboard", true),
            hideHostApps = isoObj.optBoolean("hideHostApps", true),
            separatePlayServices = isoObj.optBoolean("separatePlayServices", true),
            blockHostContacts = isoObj.optBoolean("blockHostContacts", true),
            requirePin = isoObj.optBoolean("requirePin", false),
            pinCode = isoObj.optString("pinCode", "2480"),
            deviceModel = isoObj.optString("deviceModel", "Pixel 9 Pro"),
            androidVersion = isoObj.optString("androidVersion", "Android 15"),
            virtualRegion = isoObj.optString("virtualRegion", "Bangladesh (BD)")
        )

        val appsArray = obj.optJSONArray("installedApps") ?: JSONArray()
        val apps = mutableListOf<InstalledApp>()
        for (i in 0 until appsArray.length()) {
            val a = appsArray.getJSONObject(i)
            val categoryName = a.optString("category", AppCategory.UTILITIES.name)
            val sourceName = a.optString("source", AppSource.PLAY_STORE.name)
            val category = AppCategory.values().firstOrNull { it.name == categoryName }
                ?: AppCategory.UTILITIES
            val source = AppSource.values().firstOrNull { it.name == sourceName }
                ?: AppSource.PLAY_STORE
            apps.add(
                InstalledApp(
                    appId = a.getString("appId"),
                    packageId = a.getString("packageId"),
                    name = a.getString("name"),
                    developer = a.optString("developer", "Unknown"),
                    category = category,
                    version = a.optString("version", "1.0.0"),
                    sizeMb = a.optInt("sizeMb", 24),
                    dataMb = a.optInt("dataMb", 0),
                    cacheMb = a.optInt("cacheMb", 0),
                    source = source,
                    accentHex = a.optLong("accentHex", 0xFF057A55),
                    apkPath = if (a.isNull("apkPath")) null else a.optString("apkPath"),
                    cameraAllowed = a.optBoolean("cameraAllowed", false),
                    micAllowed = a.optBoolean("micAllowed", false),
                    locationAllowed = a.optBoolean("locationAllowed", false),
                    storageAllowed = a.optBoolean("storageAllowed", true),
                    contactsAllowed = a.optBoolean("contactsAllowed", false),
                    notificationsAllowed = a.optBoolean("notificationsAllowed", true)
                )
            )
        }

        return VirtualSpace(
            id = obj.getString("id"),
            userId = obj.optInt("userId", 0),
            name = obj.getString("name"),
            purpose = obj.optString("purpose", "Standalone virtual space"),
            googleAccount = if (obj.isNull("googleAccount")) null else obj.optString("googleAccount"),
            storageQuotaGb = obj.optInt("storageQuotaGb", 16),
            accentHex = obj.optLong("accentHex", 0xFF057A55),
            isolation = isolation,
            installedApps = apps
        )
    }
}

class SpaceRepository(
    private val readRaw: () -> String?,
    private val writeRaw: (String) -> Unit
) {
    fun loadSpaces(): List<VirtualSpace> {
        val raw = readRaw() ?: return SpaceCatalog.defaultSpaces()
        return runCatching {
            val decoded = SpaceJsonCodec.decodeSpaces(raw)
            if (decoded.isEmpty()) SpaceCatalog.defaultSpaces() else decoded
        }.getOrElse { SpaceCatalog.defaultSpaces() }
    }

    fun saveSpaces(spaces: List<VirtualSpace>) {
        writeRaw(SpaceJsonCodec.encodeSpaces(spaces))
    }

    companion object {
        fun addAppToSpace(
            spaces: List<VirtualSpace>,
            spaceId: String,
            app: InstalledApp
        ): List<VirtualSpace> {
            return spaces.map { space ->
                if (space.id != spaceId) {
                    space
                } else if (space.installedApps.any { it.packageId == app.packageId }) {
                    space
                } else {
                    space.copy(installedApps = space.installedApps + app)
                }
            }
        }

        fun removeAppFromSpace(
            spaces: List<VirtualSpace>,
            spaceId: String,
            appId: String
        ): List<VirtualSpace> {
            return spaces.map { space ->
                if (space.id != spaceId) space
                else space.copy(installedApps = space.installedApps.filterNot { it.appId == appId })
            }
        }

        fun clearSpaceCache(spaces: List<VirtualSpace>, spaceId: String): List<VirtualSpace> {
            return spaces.map { space ->
                if (space.id != spaceId) space
                else space.copy(
                    installedApps = space.installedApps.map { it.copy(cacheMb = 0) }
                )
            }
        }
    }
}
