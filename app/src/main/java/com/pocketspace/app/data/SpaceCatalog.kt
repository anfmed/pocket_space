package com.pocketspace.app.data

import com.pocketspace.app.model.IsolationConfig
import com.pocketspace.app.model.VirtualSpace

/**
 * Clean space defaults with zero fake pre-installed apps, zero fake Google accounts,
 * and zero fake store catalog entries. Installed apps always come directly from BlackBoxCore.
 */
object SpaceCatalog {
    val deviceModels = listOf(
        "Pixel 9 Pro" to "Android 15",
        "Galaxy S24 Ultra" to "Android 14",
        "OnePlus 13" to "Android 15",
        "Xiaomi 14" to "Android 14",
        "Pixel 8a" to "Android 15"
    )

    val regions = listOf(
        "Bangladesh (BD)",
        "Singapore (SG)",
        "United States (US)",
        "United Kingdom (GB)",
        "Germany (DE)",
        "Japan (JP)"
    )

    fun defaultSpaces(): List<VirtualSpace> = listOf(
        VirtualSpace(
            id = "space-0",
            userId = 0,
            name = "Space 1",
            purpose = "Isolated virtual container",
            googleAccount = null,
            storageQuotaGb = 16,
            accentHex = 0xFF057A55,
            isolation = IsolationConfig(
                virtualRegion = "Bangladesh (BD)",
                deviceModel = "Pixel 9 Pro",
                androidVersion = "Android 15"
            ),
            installedApps = emptyList()
        )
    )
}
