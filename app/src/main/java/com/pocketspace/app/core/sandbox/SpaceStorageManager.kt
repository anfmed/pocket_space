package com.pocketspace.app.core.sandbox

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.pocketspace.app.model.AppCategory
import com.pocketspace.app.model.AppSource
import com.pocketspace.app.model.InstalledApp
import com.pocketspace.app.model.SpaceFileEntry
import java.io.File

/**
 * Manages real per-space isolated directories inside the app's private internal storage:
 *   /data/user/0/com.pocketspace.app/files/spaces/<spaceId>/
 *     ├── apks/
 *     ├── data/
 *     ├── Download/
 *     ├── Documents/
 *     └── Android/obb/
 *
 * Uses NO Android Work Profile or DevicePolicyManager APIs.
 */
class SpaceStorageManager(private val context: Context) {

    private val spacesRoot: File
        get() = File(context.filesDir, "spaces").apply { if (!exists()) mkdirs() }

    fun ensureSpaceDirectories(spaceId: String): File {
        val root = File(spacesRoot, sanitize(spaceId))
        listOf("apks", "data", "Download", "Documents", "Android/obb").forEach { sub ->
            File(root, sub).apply { if (!exists()) mkdirs() }
        }
        return root
    }

    fun deleteSpaceDirectories(spaceId: String) {
        val root = File(spacesRoot, sanitize(spaceId))
        if (root.exists()) {
            root.deleteRecursively()
        }
    }

    fun listSpaceFiles(spaceId: String): List<SpaceFileEntry> {
        val root = ensureSpaceDirectories(spaceId)
        val entries = mutableListOf<SpaceFileEntry>()
        listOf("apks", "Download", "Documents", "Android/obb").forEach { folder ->
            val dir = File(root, folder)
            dir.listFiles()?.filter { it.isFile }?.forEach { file ->
                entries.add(
                    SpaceFileEntry(
                        name = file.name,
                        folder = "/$folder",
                        absolutePath = file.absolutePath,
                        sizeBytes = file.length(),
                        isApk = file.name.endsWith(".apk", ignoreCase = true)
                    )
                )
            }
        }
        return entries.sortedByDescending { it.isApk }
    }

    fun deleteFile(absolutePath: String): Boolean {
        val file = File(absolutePath)
        val rootPath = spacesRoot.canonicalPath
        if (!file.canonicalPath.startsWith(rootPath)) return false
        return file.delete()
    }

    /**
     * Copies a user-selected APK file into the isolated space directory and
     * reads real Android package metadata (packageName, versionName, label) via PackageManager.
     */
    fun importApkIntoSpace(spaceId: String, uri: Uri): Result<InstalledApp> = runCatching {
        val root = ensureSpaceDirectories(spaceId)
        val apkDir = File(root, "apks")
        val targetName = "pkg_${System.currentTimeMillis()}.apk"
        val destFile = File(apkDir, targetName)

        context.contentResolver.openInputStream(uri)?.use { input ->
            destFile.outputStream().use { output ->
                input.copyTo(output)
            }
        } ?: error("Unable to open selected APK file")

        val pm = context.packageManager
        val archiveInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(destFile.absolutePath, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(destFile.absolutePath, 0)
        }

        val packageName = archiveInfo?.packageName ?: "com.sideload.${System.currentTimeMillis()}"
        val versionName = archiveInfo?.versionName ?: "1.0.0"
        val appLabel = archiveInfo?.applicationInfo?.let { info ->
            info.sourceDir = destFile.absolutePath
            info.publicSourceDir = destFile.absolutePath
            pm.getApplicationLabel(info).toString()
        } ?: "Imported APK"

        val sizeMb = (destFile.length() / (1024L * 1024L)).toInt().coerceAtLeast(1)

        InstalledApp(
            appId = "apk-${packageName.hashCode().toUInt()}",
            packageId = packageName,
            name = appLabel,
            developer = "Imported APK",
            category = AppCategory.UTILITIES,
            version = versionName,
            sizeMb = sizeMb,
            dataMb = 2,
            cacheMb = 0,
            source = AppSource.SIDELOAD_APK,
            accentHex = 0xFF0F766E,
            apkPath = destFile.absolutePath
        )
    }

    fun exportBackupJson(spaceId: String, json: String): File {
        val dir = File(ensureSpaceDirectories(spaceId), "Documents")
        val file = File(dir, "backup_${sanitize(spaceId)}.json")
        file.writeText(json)
        return file
    }

    private fun sanitize(input: String): String =
        input.replace(Regex("[^a-zA-Z0-9_-]"), "_")
}
