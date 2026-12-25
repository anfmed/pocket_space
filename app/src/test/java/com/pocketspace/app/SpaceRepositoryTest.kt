package com.pocketspace.app

import com.pocketspace.app.data.SpaceCatalog
import com.pocketspace.app.data.SpaceRepository
import com.pocketspace.app.model.AppCategory
import com.pocketspace.app.model.AppSource
import com.pocketspace.app.model.InstalledApp
import com.pocketspace.app.model.IsolationConfig
import com.pocketspace.app.model.VirtualSpace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpaceRepositoryTest {

    private fun twoSpaces(): List<VirtualSpace> = listOf(
        SpaceCatalog.defaultSpaces().first(),
        VirtualSpace(
            id = "space-1",
            userId = 1,
            name = "Space 2",
            purpose = "Second container",
            googleAccount = null,
            storageQuotaGb = 16,
            accentHex = 0xFF0F766E,
            isolation = IsolationConfig(),
            installedApps = emptyList()
        )
    )

    @Test
    fun defaultSpacesStartCleanWithNoFakeApps() {
        val spaces = SpaceCatalog.defaultSpaces()
        assertTrue(spaces.isNotEmpty())
        assertTrue(spaces.all { it.installedApps.isEmpty() && it.googleAccount == null })
    }

    @Test
    fun addAppToSpaceIsolatesAppsPerSpaceAndPreventsDuplicates() {
        val initial = twoSpaces()
        val firstId = initial[0].id
        val secondId = initial[1].id

        val newApp = InstalledApp(
            appId = "bb-0-org.thoughtcrime.securesms",
            packageId = "org.thoughtcrime.securesms",
            name = "Signal",
            developer = "Installed APK",
            category = AppCategory.MESSAGING,
            version = "7.28.4",
            sizeMb = 89,
            dataMb = 10,
            cacheMb = 5,
            source = AppSource.SIDELOAD_APK,
            accentHex = 0xFF1D4ED8
        )

        val afterAdd = SpaceRepository.addAppToSpace(initial, firstId, newApp)
        val afterDuplicate = SpaceRepository.addAppToSpace(afterAdd, firstId, newApp)

        val firstSpace = afterDuplicate.first { it.id == firstId }
        val secondSpace = afterDuplicate.first { it.id == secondId }

        assertTrue(firstSpace.installedApps.any { it.packageId == "org.thoughtcrime.securesms" })
        assertFalse(secondSpace.installedApps.any { it.packageId == "org.thoughtcrime.securesms" })
        assertEquals(1, firstSpace.installedApps.size)
    }

    @Test
    fun removeAppAndClearCacheOperateOnlyOnTargetSpace() {
        val initial = twoSpaces()
        val targetId = initial.first().id
        val app = InstalledApp(
            appId = "bb-0-com.aurora.store",
            packageId = "com.aurora.store",
            name = "Aurora Store",
            developer = "Aurora OSS",
            category = AppCategory.UTILITIES,
            version = "4.6.4",
            sizeMb = 12,
            dataMb = 4,
            cacheMb = 3,
            source = AppSource.SIDELOAD_APK,
            accentHex = 0xFF057A55
        )
        val seeded = SpaceRepository.addAppToSpace(initial, targetId, app)

        val cleared = SpaceRepository.clearSpaceCache(seeded, targetId)
        assertTrue(cleared.first { it.id == targetId }.installedApps.all { it.cacheMb == 0 })

        val removed = SpaceRepository.removeAppFromSpace(cleared, targetId, app.appId)
        assertFalse(removed.first { it.id == targetId }.installedApps.any { it.appId == app.appId })
    }

    @Test
    fun usedStorageIncludesBaseRuntimeAndApps() {
        val clean = SpaceCatalog.defaultSpaces().first()
        val app = InstalledApp(
            appId = "bb-0-org.microg",
            packageId = "com.google.android.gms",
            name = "microG Services",
            developer = "microG",
            category = AppCategory.UTILITIES,
            version = "0.3",
            sizeMb = 25,
            dataMb = 5,
            cacheMb = 2,
            source = AppSource.PLAY_STORE,
            accentHex = 0xFF057A55
        )
        val withApps = SpaceRepository.addAppToSpace(listOf(clean), clean.id, app).first()
        assertEquals(285, clean.usedStorageMb())
        assertTrue(withApps.usedStorageMb() > clean.usedStorageMb())
    }
}
