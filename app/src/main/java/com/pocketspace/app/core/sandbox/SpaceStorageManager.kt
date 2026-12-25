package com.pocketspace.app.core.sandbox

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.provider.Settings
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.pocketspace.app.model.AppCategory
import com.pocketspace.app.model.AppSource
import com.pocketspace.app.model.InstalledApp
import com.pocketspace.app.model.SpaceFileEntry
import java.io.File

/**
 * Manages real per-space isolated directories inside the app's private internal storage,
 * plus real bidirectional transfers between PocketSpace and main Android (MediaStore Downloads,
 * SAF Save-As, FileProvider Share sheet, and All-Files storage access for virtual apps).
 *
 * Uses NO Android Work Profile or DevicePolicyManager APIs.
 */
class SpaceStorageManager(private val context: Context) {

    private val spacesRoot: File
        get() = File(context.filesDir, "spaces").apply { if (!exists()) mkdirs() }

    fun hasAllFilesAccess(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            true
        }
    }

    fun buildAllFilesAccessIntent(): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        }
    }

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

    fun listSpaceFiles(spaceId: String, userId: Int = 0): List<SpaceFileEntry> {
        val root = ensureSpaceDirectories(spaceId)
        val entries = mutableListOf<SpaceFileEntry>()
        val seenPaths = mutableSetOf<String>()

        listOf("apks", "Download", "Documents", "Android/obb").forEach { folder ->
            val dir = File(root, folder)
            dir.listFiles()?.filter { it.isFile }?.forEach { file ->
                if (seenPaths.add(file.absolutePath)) {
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
        }

        // Also surface real files created inside BlackBox's virtual SD card directories (read-only view)
        val bbVirtualRoots = listOfNotNull(
            File(context.filesDir.parentFile, "blackbox/sdcard/$userId"),
            File(context.filesDir.parentFile, "blackbox/data/user/$userId")
        )
        bbVirtualRoots.forEach { bbRoot ->
            if (!bbRoot.exists()) return@forEach
            listOf("Download", "Documents", "Pictures", "DCIM").forEach { sub ->
                val subDir = File(bbRoot, sub)
                if (!subDir.exists() || !subDir.isDirectory) return@forEach
                subDir.listFiles()?.filter { it.isFile }?.forEach { file ->
                    if (seenPaths.add(file.absolutePath)) {
                        entries.add(
                            SpaceFileEntry(
                                name = file.name,
                                folder = "/Virtual/$sub",
                                absolutePath = file.absolutePath,
                                sizeBytes = file.length(),
                                isApk = file.name.endsWith(".apk", ignoreCase = true)
                            )
                        )
                    }
                }
            }
        }

        return entries.sortedWith(compareByDescending<SpaceFileEntry> { it.isApk }.thenBy { it.name.lowercase() })
    }

    fun deleteFile(absolutePath: String): Boolean {
        val file = File(absolutePath)
        val allowedRoots = listOfNotNull(
            spacesRoot.canonicalPath,
            context.filesDir.parentFile?.let { File(it, "blackbox").canonicalPath }
        )
        val targetPath = runCatching { file.canonicalPath }.getOrNull() ?: return false
        if (allowedRoots.none { targetPath.startsWith(it) }) return false
        return file.delete()
    }

    /**
     * Copies any user-selected file (photo, PDF, doc, zip, APK, etc.) from main Android
     * into the active space's /Download/ folder preserving its real display name.
     */
    fun importFileIntoSpace(spaceId: String, uri: Uri): Result<SpaceFileEntry> = runCatching {
        val root = ensureSpaceDirectories(spaceId)
        val displayName = resolveDisplayName(uri) ?: "imported_${System.currentTimeMillis()}"
        val safeName = displayName.replace(Regex("[^a-zA-Z0-9._ -]"), "_").trim().ifEmpty {
            "imported_${System.currentTimeMillis()}"
        }
        val isApk = safeName.endsWith(".apk", ignoreCase = true)
        val targetDir = File(root, if (isApk) "apks" else "Download")
        var destFile = File(targetDir, safeName)
        if (destFile.exists()) {
            val dot = safeName.lastIndexOf('.')
            val base = if (dot > 0) safeName.substring(0, dot) else safeName
            val ext = if (dot > 0) safeName.substring(dot) else ""
            destFile = File(targetDir, "${base}_${System.currentTimeMillis() % 10000}$ext")
        }

        context.contentResolver.openInputStream(uri)?.use { input ->
            destFile.outputStream().use { output ->
                input.copyTo(output)
            }
        } ?: error("Unable to open selected file")

        runCatching { destFile.setReadable(true, false) }

        SpaceFileEntry(
            name = destFile.name,
            folder = if (isApk) "/apks" else "/Download",
            absolutePath = destFile.absolutePath,
            sizeBytes = destFile.length(),
            isApk = isApk
        )
    }

    /**
     * Copies a space file out to main Android's public Downloads/PocketSpace/<spaceName>/ folder.
     */
    fun exportFileToMainDownloads(spaceName: String, entry: SpaceFileEntry): Result<String> = runCatching {
        val source = File(entry.absolutePath)
        if (!source.exists() || !source.isFile) {
            error("Source file not found")
        }
        val mime = guessMimeType(source.name)
        val folderName = sanitize(spaceName).ifEmpty { "Space" }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/PocketSpace/$folderName"
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, source.name)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.RELATIVE_PATH, relativePath)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("Could not create file in Downloads")
            try {
                resolver.openOutputStream(itemUri)?.use { output ->
                    source.inputStream().use { input ->
                        input.copyTo(output)
                    }
                } ?: error("Could not open Downloads output stream")
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(itemUri, values, null, null)
            } catch (t: Throwable) {
                resolver.delete(itemUri, null, null)
                throw t
            }
            "Saved to Downloads/PocketSpace/$folderName/${source.name}"
        } else {
            @Suppress("DEPRECATION")
            val downloads = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "PocketSpace/$folderName"
            )
            if (!downloads.exists()) downloads.mkdirs()
            val dest = File(downloads, source.name)
            source.copyTo(dest, overwrite = true)
            "Saved to Downloads/PocketSpace/$folderName/${source.name}"
        }
    }

    /**
     * Copies a space file to any user-selected destination URI (SAF CreateDocument picker).
     */
    fun exportFileToUri(entry: SpaceFileEntry, destUri: Uri): Result<String> = runCatching {
        val source = File(entry.absolutePath)
        if (!source.exists() || !source.isFile) {
            error("Source file not found")
        }
        context.contentResolver.openOutputStream(destUri)?.use { output ->
            source.inputStream().use { input ->
                input.copyTo(output)
            }
        } ?: error("Could not write to selected location")
        "Transferred ${source.name} to main Android"
    }

    /**
     * Launches Android's native Share sheet using a real FileProvider URI.
     */
    fun buildShareIntent(entry: SpaceFileEntry): Result<Intent> = runCatching {
        val source = File(entry.absolutePath)
        if (!source.exists() || !source.isFile) {
            error("File not found")
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            source
        )
        val mime = guessMimeType(source.name)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        Intent.createChooser(send, "Send ${source.name}").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    /**
     * Copies a user-selected APK file into the isolated space directory and
     * reads real Android package metadata (packageName, versionName, label) via PackageManager.
     */
    fun importApkIntoSpace(spaceId: String, uri: Uri): Result<InstalledApp> = runCatching {
        val root = ensureSpaceDirectories(spaceId)
        val apkDir = File(root, "apks")
        val rawName = resolveDisplayName(uri)
        val safeBase = rawName?.takeIf { it.endsWith(".apk", ignoreCase = true) }
            ?.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            ?: "pkg_${System.currentTimeMillis()}.apk"
        val destFile = File(apkDir, safeBase)

        context.contentResolver.openInputStream(uri)?.use { input ->
            destFile.outputStream().use { output ->
                input.copyTo(output)
            }
        } ?: error("Unable to open selected APK file")

        runCatching { destFile.setReadable(true, false) }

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

    fun guessMimeType(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return if (ext.isNotEmpty()) {
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
        } else {
            "application/octet-stream"
        }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                }
        }.getOrNull()
    }

    private fun sanitize(input: String): String =
        input.replace(Regex("[^a-zA-Z0-9_-]"), "_")
}
