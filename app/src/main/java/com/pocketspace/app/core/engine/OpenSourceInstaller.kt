package com.pocketspace.app.core.engine

import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class RemoteApkAsset(
    val name: String,
    val downloadUrl: String,
    val packageId: String,
    val label: String,
    val expectedSizeBytes: Long
)

data class DownloadProgress(
    val label: String,
    val downloadedBytes: Long,
    val totalBytes: Long
) {
    val percent: Int?
        get() = if (totalBytes > 0L) ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100) else null
}

/**
 * Fetches real, open-source APK releases directly from their official upstream endpoints:
 *  - microG Services (com.google.android.gms) & Companion (com.android.vending) from github.com/microg/GmsCore
 *  - Aurora Store (com.aurora.store, open-source Play Store client) from f-droid.org
 */
object OpenSourceInstaller {
    private const val USER_AGENT = "PocketSpace-Android/3.0"
    private const val MICROG_LATEST_API = "https://api.github.com/repos/microg/GmsCore/releases/latest"
    private const val FDROID_AURORA_API = "https://f-droid.org/api/v1/packages/com.aurora.store"
    private const val FDROID_CLIENT_API = "https://f-droid.org/api/v1/packages/org.fdroid.fdroid"
    private const val FDROID_DIRECT_URL = "https://f-droid.org/F-Droid.apk"
    private const val MAX_REDIRECTS = 6

    fun fetchMicroGAssets(): Result<List<RemoteApkAsset>> = runCatching {
        val raw = httpGetString(MICROG_LATEST_API)
        val json = JSONObject(raw)
        val assets = json.optJSONArray("assets") ?: error("No release assets found in microG latest release")

        var gmsAsset: RemoteApkAsset? = null
        var vendingAsset: RemoteApkAsset? = null

        for (i in 0 until assets.length()) {
            val item = assets.getJSONObject(i)
            val name = item.optString("name", "")
            val url = item.optString("browser_download_url", "")
            val size = item.optLong("size", -1L)
            if (!name.endsWith(".apk", ignoreCase = true) || url.isBlank()) continue
            val lower = name.lowercase()
            // Skip Huawei-specific (-hw) and dev preview (-user) builds for standard Android devices
            if ("-hw" in lower || "-user" in lower || "mapsapi" in lower) continue

            if (gmsAsset == null && lower.startsWith("com.google.android.gms")) {
                gmsAsset = RemoteApkAsset(
                    name = name,
                    downloadUrl = url,
                    packageId = "com.google.android.gms",
                    label = "microG Services",
                    expectedSizeBytes = size
                )
            } else if (vendingAsset == null && lower.startsWith("com.android.vending")) {
                vendingAsset = RemoteApkAsset(
                    name = name,
                    downloadUrl = url,
                    packageId = "com.android.vending",
                    label = "microG Companion (Play)",
                    expectedSizeBytes = size
                )
            }
        }

        val resolved = listOfNotNull(gmsAsset, vendingAsset)
        if (resolved.isEmpty()) {
            error("No compatible microG APKs found in latest GitHub release")
        }
        resolved
    }

    fun fetchAuroraStoreAsset(): Result<RemoteApkAsset> = runCatching {
        val raw = httpGetString(FDROID_AURORA_API)
        val json = JSONObject(raw)
        val versionCode = json.optLong("suggestedVersionCode", -1L)
        if (versionCode <= 0L) {
            error("F-Droid did not return a valid version for Aurora Store")
        }
        RemoteApkAsset(
            name = "com.aurora.store_$versionCode.apk",
            downloadUrl = "https://f-droid.org/repo/com.aurora.store_$versionCode.apk",
            packageId = "com.aurora.store",
            label = "Aurora Store",
            expectedSizeBytes = -1L
        )
    }

    fun fetchFDroidAsset(): Result<RemoteApkAsset> = runCatching {
        val versionCode = runCatching {
            val raw = httpGetString(FDROID_CLIENT_API)
            JSONObject(raw).optLong("suggestedVersionCode", -1L)
        }.getOrDefault(-1L)

        if (versionCode > 0L) {
            RemoteApkAsset(
                name = "org.fdroid.fdroid_$versionCode.apk",
                downloadUrl = "https://f-droid.org/repo/org.fdroid.fdroid_$versionCode.apk",
                packageId = "org.fdroid.fdroid",
                label = "F-Droid",
                expectedSizeBytes = -1L
            )
        } else {
            RemoteApkAsset(
                name = "F-Droid.apk",
                downloadUrl = FDROID_DIRECT_URL,
                packageId = "org.fdroid.fdroid",
                label = "F-Droid",
                expectedSizeBytes = -1L
            )
        }
    }

    fun downloadApk(
        asset: RemoteApkAsset,
        destDir: File,
        onProgress: (DownloadProgress) -> Unit
    ): Result<File> = runCatching {
        if (!destDir.exists()) destDir.mkdirs()
        val safeName = asset.name.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val destFile = File(destDir, safeName)
        val tempFile = File(destDir, "$safeName.part")

        val conn = openWithRedirects(asset.downloadUrl)
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                error("HTTP $code while downloading ${asset.label}")
            }
            val total = conn.contentLengthLong.takeIf { it > 0L } ?: asset.expectedSizeBytes
            var downloaded = 0L
            var lastEmitMs = 0L

            conn.inputStream.use { input ->
                tempFile.outputStream().use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastEmitMs > 120L) {
                            lastEmitMs = now
                            onProgress(DownloadProgress(asset.label, downloaded, total))
                        }
                    }
                }
            }
            onProgress(DownloadProgress(asset.label, downloaded, total))

            val fileLen = tempFile.length()
            if (fileLen < 50L * 1024L) {
                tempFile.delete()
                error("Downloaded file for ${asset.label} is unexpectedly small ($fileLen bytes)")
            }
            if (destFile.exists()) destFile.delete()
            if (!tempFile.renameTo(destFile)) {
                tempFile.copyTo(destFile, overwrite = true)
                tempFile.delete()
            }
            destFile
        } finally {
            conn.disconnect()
        }
    }

    private fun httpGetString(urlString: String): String {
        val conn = openWithRedirects(urlString)
        return try {
            val code = conn.responseCode
            if (code !in 200..299) {
                error("HTTP $code from $urlString")
            }
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun openWithRedirects(startUrl: String): HttpURLConnection {
        var currentUrl = startUrl
        repeat(MAX_REDIRECTS) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/vnd.github+json, application/json, */*")
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    error("Redirect missing Location header for $currentUrl")
                }
                currentUrl = if (location.startsWith("http")) location else URL(URL(currentUrl), location).toString()
            } else {
                return conn
            }
        }
        error("Too many redirects for $startUrl")
    }
}
