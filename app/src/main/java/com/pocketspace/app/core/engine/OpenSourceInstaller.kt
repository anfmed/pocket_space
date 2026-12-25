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
 *  - microG Services (com.google.android.gms) & Companion (com.android.vending):
 *      1) GitHub releases/latest redirect + expanded_assets HTML (no REST API rate limit)
 *      2) Official microG F-Droid repository (microg.org/fdroid/repo/index-v1.json)
 *      3) GitHub REST API fallback
 *  - Aurora Store (com.aurora.store) & F-Droid (org.fdroid.fdroid) from f-droid.org
 */
object OpenSourceInstaller {
    private const val USER_AGENT = "PocketSpace-Android/3.2"
    private const val MICROG_LATEST_WEB = "https://github.com/microg/GmsCore/releases/latest"
    private const val MICROG_EXPANDED_ASSETS_PREFIX = "https://github.com/microg/GmsCore/releases/expanded_assets/"
    private const val MICROG_FDROID_BASE = "https://microg.org/fdroid/repo/"
    private const val MICROG_FDROID_INDEX = "https://microg.org/fdroid/repo/index-v1.json"
    private const val MICROG_LATEST_API = "https://api.github.com/repos/microg/GmsCore/releases/latest"
    private const val FDROID_AURORA_API = "https://f-droid.org/api/v1/packages/com.aurora.store"
    private const val FDROID_CLIENT_API = "https://f-droid.org/api/v1/packages/org.fdroid.fdroid"
    private const val FDROID_DIRECT_URL = "https://f-droid.org/F-Droid.apk"
    private const val MAX_REDIRECTS = 6
    private const val MAX_RETRIES = 2

    fun fetchMicroGAssets(): Result<List<RemoteApkAsset>> = runCatching {
        val errors = mutableListOf<String>()

        // Source 1: GitHub web release redirect + expanded_assets HTML (never hits api.github.com 403 limit)
        fetchMicroGFromGitHubWeb().onSuccess { return@runCatching it }
            .onFailure { errors.add("GitHub web: ${it.message}") }

        // Source 2: Official microG F-Droid repo index (zero GitHub dependency)
        fetchMicroGFromFDroidRepo().onSuccess { return@runCatching it }
            .onFailure { errors.add("microG repo: ${it.message}") }

        // Source 3: GitHub REST API fallback
        fetchMicroGFromGitHubApi().onSuccess { return@runCatching it }
            .onFailure { errors.add("GitHub API: ${it.message}") }

        error("Could not reach microG mirrors (${errors.joinToString(" | ")}). If using a VPN, try switching server or disabling VPN briefly.")
    }

    private fun fetchMicroGFromGitHubWeb(): Result<List<RemoteApkAsset>> = runCatching {
        val tag = resolveLatestRedirectTag(MICROG_LATEST_WEB)
            ?: error("Could not resolve latest microG tag")
        val html = withRetry {
            httpGetString(
                urlString = "$MICROG_EXPANDED_ASSETS_PREFIX$tag",
                accept = "text/html,application/xhtml+xml,*/*"
            )
        }
        val hrefRegex = Regex("href=\"(/microg/GmsCore/releases/download/[^\"]+\\.apk)\"")
        var gmsAsset: RemoteApkAsset? = null
        var vendingAsset: RemoteApkAsset? = null

        for (match in hrefRegex.findAll(html)) {
            val relPath = match.groupValues[1]
            val name = relPath.substringAfterLast("/")
            val lower = name.lowercase()
            if (shouldSkipMicroGVariant(lower)) continue
            val fullUrl = "https://github.com$relPath"
            if (gmsAsset == null && lower.startsWith("com.google.android.gms")) {
                gmsAsset = RemoteApkAsset(
                    name = name,
                    downloadUrl = fullUrl,
                    packageId = "com.google.android.gms",
                    label = "microG Services",
                    expectedSizeBytes = -1L
                )
            } else if (vendingAsset == null && lower.startsWith("com.android.vending")) {
                vendingAsset = RemoteApkAsset(
                    name = name,
                    downloadUrl = fullUrl,
                    packageId = "com.android.vending",
                    label = "microG Companion (Play)",
                    expectedSizeBytes = -1L
                )
            }
        }

        val resolved = listOfNotNull(gmsAsset, vendingAsset)
        if (resolved.isEmpty()) error("No APK assets found for tag $tag")
        resolved
    }

    private fun fetchMicroGFromFDroidRepo(): Result<List<RemoteApkAsset>> = runCatching {
        val raw = withRetry { httpGetString(MICROG_FDROID_INDEX) }
        val packagesObj = JSONObject(raw).optJSONObject("packages")
            ?: error("Missing packages object in microG index")

        val gmsAsset = pickLatestMicroGFDroidAsset(
            packagesObj = packagesObj,
            packageId = "com.google.android.gms",
            label = "microG Services"
        )
        val vendingAsset = pickLatestMicroGFDroidAsset(
            packagesObj = packagesObj,
            packageId = "com.android.vending",
            label = "microG Companion (Play)"
        )
        val resolved = listOfNotNull(gmsAsset, vendingAsset)
        if (resolved.isEmpty()) error("No compatible APKs in microG F-Droid repo")
        resolved
    }

    private fun pickLatestMicroGFDroidAsset(
        packagesObj: JSONObject,
        packageId: String,
        label: String
    ): RemoteApkAsset? {
        val list = packagesObj.optJSONArray(packageId) ?: return null
        var bestVersion = -1L
        var bestAsset: RemoteApkAsset? = null
        for (i in 0 until list.length()) {
            val item = list.optJSONObject(i) ?: continue
            val apkName = item.optString("apkName", "")
            val lower = apkName.lowercase()
            if (!lower.endsWith(".apk") || shouldSkipMicroGVariant(lower)) continue
            val verCode = item.optLong("versionCode", -1L)
            if (verCode > bestVersion) {
                bestVersion = verCode
                bestAsset = RemoteApkAsset(
                    name = apkName,
                    downloadUrl = "$MICROG_FDROID_BASE$apkName",
                    packageId = packageId,
                    label = label,
                    expectedSizeBytes = item.optLong("size", -1L)
                )
            }
        }
        return bestAsset
    }

    private fun fetchMicroGFromGitHubApi(): Result<List<RemoteApkAsset>> = runCatching {
        val raw = withRetry { httpGetString(MICROG_LATEST_API) }
        val json = JSONObject(raw)
        val assets = json.optJSONArray("assets") ?: error("No release assets found")

        var gmsAsset: RemoteApkAsset? = null
        var vendingAsset: RemoteApkAsset? = null

        for (i in 0 until assets.length()) {
            val item = assets.getJSONObject(i)
            val name = item.optString("name", "")
            val url = item.optString("browser_download_url", "")
            val size = item.optLong("size", -1L)
            if (!name.endsWith(".apk", ignoreCase = true) || url.isBlank()) continue
            val lower = name.lowercase()
            if (shouldSkipMicroGVariant(lower)) continue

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
        if (resolved.isEmpty()) error("No compatible microG APKs in API response")
        resolved
    }

    private fun shouldSkipMicroGVariant(lowerName: String): Boolean {
        return "-hw" in lowerName || "-user" in lowerName || "mapsapi" in lowerName
    }

    fun fetchAuroraStoreAsset(): Result<RemoteApkAsset> = runCatching {
        val raw = withRetry { httpGetString(FDROID_AURORA_API) }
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
            val raw = withRetry { httpGetString(FDROID_CLIENT_API) }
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
        isCancelled: () -> Boolean = { false },
        onProgress: (DownloadProgress) -> Unit
    ): Result<File> = runCatching {
        if (!destDir.exists()) destDir.mkdirs()
        val safeName = asset.name.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val destFile = File(destDir, safeName)
        val tempFile = File(destDir, "$safeName.part")

        // Reuse exact intact APK if already downloaded in a prior attempt
        if (asset.expectedSizeBytes > 0L && destFile.exists() && destFile.length() == asset.expectedSizeBytes) {
            onProgress(DownloadProgress(asset.label, destFile.length(), destFile.length()))
            return@runCatching destFile
        }

        withRetry {
            if (isCancelled()) error("Download cancelled")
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
                            if (isCancelled()) {
                                throw java.util.concurrent.CancellationException("Download cancelled")
                            }
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmitMs > 150L) {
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
            } catch (t: Throwable) {
                runCatching { tempFile.delete() }
                throw t
            } finally {
                conn.disconnect()
            }
        }
    }

    private fun resolveLatestRedirectTag(startUrl: String): String? {
        val conn = (URL(startUrl).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            requestMethod = "HEAD"
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("User-Agent", USER_AGENT)
        }
        return try {
            val code = conn.responseCode
            val location = conn.getHeaderField("Location")
            if (code in listOf(301, 302, 303, 307, 308) && !location.isNullOrBlank()) {
                val tag = location.trimEnd('/').substringAfterLast("/")
                tag.takeIf { it.isNotBlank() && it != "releases" && it != "latest" }
            } else {
                null
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun <T> withRetry(block: () -> T): T {
        var lastError: Throwable? = null
        for (attempt in 0..MAX_RETRIES) {
            try {
                return block()
            } catch (t: Throwable) {
                lastError = t
                if (t is java.util.concurrent.CancellationException) throw t
                val msg = t.message.orEmpty()
                val retryable = t is java.io.IOException ||
                    "HTTP 429" in msg ||
                    "HTTP 500" in msg ||
                    "HTTP 502" in msg ||
                    "HTTP 503" in msg ||
                    "HTTP 504" in msg
                if (!retryable || attempt >= MAX_RETRIES) throw t
                Thread.sleep(800L * (attempt + 1))
            }
        }
        throw lastError ?: IllegalStateException("Request failed")
    }

    private fun httpGetString(
        urlString: String,
        accept: String = "application/vnd.github+json, application/json, */*"
    ): String {
        val conn = openWithRedirects(urlString, accept)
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

    private fun openWithRedirects(
        startUrl: String,
        accept: String = "application/vnd.github+json, application/json, */*"
    ): HttpURLConnection {
        var currentUrl = startUrl
        repeat(MAX_REDIRECTS) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", accept)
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
