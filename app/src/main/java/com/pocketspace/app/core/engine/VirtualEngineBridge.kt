package com.pocketspace.app.core.engine

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.Log
import com.pocketspace.app.model.AppCategory
import com.pocketspace.app.model.AppSource
import com.pocketspace.app.model.HostAppInfo
import com.pocketspace.app.model.InstalledApp
import java.io.File

sealed class EngineResult {
    data class Success(val message: String, val packageName: String? = null) : EngineResult()
    data class Unavailable(val message: String) : EngineResult()
    data class Failure(val message: String) : EngineResult()
}

/**
 * Real BlackBoxCore (ALEX5402/NewBlackbox) virtual engine adapter.
 * Every query, clone, APK install, uninstall, and launch executes directly against
 * the live native BlackBoxCore instance — zero fake entries or fallback stubs.
 */
object BlackBoxVirtualEngine {
    private const val TAG = "PocketSpaceEngine"
    private const val CORE_CLASS = "top.niunaijun.blackbox.BlackBoxCore"

    @Volatile
    private var attached = false

    private val ensuredUsers = mutableSetOf<Int>()

    private val hiddenSystemStubPackages = setOf(
        "com.google.android.gsf",
        "com.google.android.configupdater",
        "com.google.android.onetimeinitializer",
        "com.google.android.partnersetup",
        "com.google.android.feedback",
        "com.google.android.syncadapters.calendar",
        "com.google.android.setupwizard"
    )

    val isEngineAvailable: Boolean by lazy {
        runCatching {
            Class.forName(CORE_CLASS)
            true
        }.getOrDefault(false)
    }

    val isEngineActive: Boolean
        get() = BlackBoxBootstrap.attached

    val isHiddenApiBypassed: Boolean
        get() = BlackBoxBootstrap.hiddenApiBypassed

    val hiddenApiError: String?
        get() = BlackBoxBootstrap.hiddenApiError

    val initError: String?
        get() = BlackBoxBootstrap.lastError

    private fun unavailableMessage(prefix: String): String {
        return if (isEngineAvailable && !BlackBoxBootstrap.attached) {
            "$prefix BlackBox Bcore IS bundled in this APK, but Safe Mode paused it after a startup crash."
        } else {
            "$prefix BlackBox Bcore AAR is not bundled in this APK."
        }
    }

    private fun coreInstance(): Any? {
        if (!BlackBoxBootstrap.attached) return null
        return runCatching {
            Class.forName(CORE_CLASS).getMethod("get").invoke(null)
        }.getOrNull()
    }

    fun doAttachBaseContext(base: Context) {
        BlackBoxBootstrap.doAttachBaseContext(base)
        attached = BlackBoxBootstrap.attached
    }

    fun doCreate() {
        BlackBoxBootstrap.doCreate()
    }

    fun ensureSpaceUser(userId: Int) {
        val core = coreInstance() ?: return
        synchronized(ensuredUsers) {
            if (userId in ensuredUsers) return
            val existingUsers = runCatching {
                @Suppress("UNCHECKED_CAST")
                core.javaClass.getMethod("getUsers").invoke(core) as? List<Any>
            }.getOrNull()
            val alreadyExists = existingUsers?.any { userObj ->
                runCatching {
                    userObj.javaClass.getField("id").getInt(userObj) == userId
                }.getOrDefault(false)
            } ?: false
            if (!alreadyExists) {
                runCatching {
                    core.javaClass.getMethod("createUser", Int::class.javaPrimitiveType)
                        .invoke(core, userId)
                }
            }
            ensuredUsers.add(userId)
        }
    }

    fun deleteSpaceUser(userId: Int) {
        if (userId <= 0) return
        val core = coreInstance() ?: return
        synchronized(ensuredUsers) {
            ensuredUsers.remove(userId)
        }
        runCatching {
            core.javaClass.getMethod("deleteUser", Int::class.javaPrimitiveType)
                .invoke(core, userId)
        }
    }

    fun isGmsInstalled(userId: Int): Boolean {
        val core = coreInstance() ?: return false
        return runCatching {
            core.javaClass.getMethod("isInstallGms", Int::class.javaPrimitiveType)
                .invoke(core, userId) as? Boolean ?: false
        }.getOrDefault(false)
    }

    /**
     * Distinguishes open-source microG GmsCore / Companion from Host Google Play / GMS
     * WITHOUT triggering a giant getInstalledPackages(GET_ACTIVITIES) Binder reply.
     */
    fun isMicroGFromApkPaths(
        context: Context,
        gmsApkPath: String?,
        vendingApkPath: String?
    ): Boolean {
        val pm = context.packageManager
        val paths = listOfNotNull(gmsApkPath, vendingApkPath).distinct()
        for (apkPath in paths) {
            val file = File(apkPath)
            if (!file.exists()) continue
            val isMicroG = runCatching {
                val archive = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageArchiveInfo(
                        apkPath,
                        PackageManager.PackageInfoFlags.of(PackageManager.GET_ACTIVITIES.toLong())
                    )
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageArchiveInfo(apkPath, PackageManager.GET_ACTIVITIES)
                } ?: return@runCatching false

                val label = archive.applicationInfo?.let { info ->
                    info.sourceDir = apkPath
                    info.publicSourceDir = apkPath
                    runCatching { pm.getApplicationLabel(info).toString() }.getOrNull()
                }
                label?.contains("microg", ignoreCase = true) == true ||
                    archive.versionName?.contains("microg", ignoreCase = true) == true ||
                    archive.activities?.any { act ->
                        act.name?.contains("microg", ignoreCase = true) == true
                    } == true
            }.getOrDefault(false)
            if (isMicroG) return true
        }
        return false
    }

    fun isMicroGPackageInstalled(context: Context, userId: Int): Boolean {
        val core = coreInstance() ?: return false
        return runCatching {
            val gmsInfo = core.javaClass.getMethod(
                "getPackageInfo",
                String::class.java,
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType
            ).invoke(core, "com.google.android.gms", 0, userId) as? android.content.pm.PackageInfo
            val vendingInfo = core.javaClass.getMethod(
                "getPackageInfo",
                String::class.java,
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType
            ).invoke(core, "com.android.vending", 0, userId) as? android.content.pm.PackageInfo
            isMicroGFromApkPaths(
                context = context,
                gmsApkPath = gmsInfo?.applicationInfo?.sourceDir,
                vendingApkPath = vendingInfo?.applicationInfo?.sourceDir
            )
        }.getOrDefault(false)
    }

    fun installGms(userId: Int): EngineResult {
        val core = coreInstance()
            ?: return EngineResult.Unavailable(unavailableMessage("Cannot install GMS."))
        return runCatching {
            val result = core.javaClass.getMethod("installGms", Int::class.javaPrimitiveType)
                .invoke(core, userId)
            val rawSuccess = extractSuccess(result)
            val rawMsg = extractErrorMessage(result)
            val actuallyInstalled = isGmsInstalled(userId) ||
                isInstalled("com.google.android.gms", userId) ||
                isInstalled("com.android.vending", userId) ||
                listInstalledPackageNames(userId).let { pkgs ->
                    "com.google.android.gms" in pkgs || "com.android.vending" in pkgs
                }
            if (rawSuccess && actuallyInstalled) {
                Log.i(TAG, "installGms verified for user=$userId")
                EngineResult.Success("Host Google Play / GMS installed inside Space #$userId")
            } else if (!rawSuccess) {
                Log.e(TAG, "installGms failed for user=$userId: $rawMsg")
                EngineResult.Failure("Host GMS install failed: $rawMsg")
            } else {
                Log.e(TAG, "installGms returned success=true but GMS is NOT registered in user=$userId (msg=$rawMsg)")
                EngineResult.Failure("Host GMS did NOT register in BlackBox Space #$userId ($rawMsg)")
            }
        }.getOrElse {
            Log.e(TAG, "installGms error for user=$userId", it)
            EngineResult.Failure("Host GMS install error: ${unwrapCauseMessage(it)}")
        }
    }

    fun uninstallGms(userId: Int): EngineResult {
        val core = coreInstance()
            ?: return EngineResult.Unavailable(unavailableMessage("Cannot remove GMS."))
        return runCatching {
            core.javaClass.getMethod("uninstallGms", Int::class.javaPrimitiveType)
                .invoke(core, userId)
            EngineResult.Success("Removed GMS from Space #$userId")
        }.getOrElse {
            EngineResult.Failure("Failed to remove GMS: ${unwrapCauseMessage(it)}")
        }
    }

    /**
     * Queries the ACTUAL apps installed inside BlackBox for [userId].
     * This is the single source of truth for what appears on the space launcher.
     */
    fun listInstalledApps(context: Context, userId: Int): List<InstalledApp> {
        val core = coreInstance() ?: return emptyList()
        val pm = context.packageManager

        val rawAppInfos: List<ApplicationInfo> = runCatching {
            @Suppress("UNCHECKED_CAST")
            val fromApps = core.javaClass.getMethod(
                "getInstalledApplications",
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType
            ).invoke(core, 0, userId) as? List<ApplicationInfo>
            if (!fromApps.isNullOrEmpty()) return@runCatching fromApps

            @Suppress("UNCHECKED_CAST")
            val fromPkgs = core.javaClass.getMethod(
                "getInstalledPackages",
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType
            ).invoke(core, 0, userId) as? List<android.content.pm.PackageInfo>
            fromPkgs?.mapNotNull { it.applicationInfo } ?: emptyList()
        }.getOrDefault(emptyList())

        val seen = mutableSetOf<String>()
        val result = mutableListOf<InstalledApp>()

        for (info in rawAppInfos) {
            val pkg = info.packageName ?: continue
            if (!seen.add(pkg)) continue
            // Hide non-launchable internal GMS helper stubs so every icon on the Space launcher works
            if (pkg in hiddenSystemStubPackages) continue

            val label = resolveLabel(pm, info, pkg)
            val version = resolveVersion(pm, info, pkg)
            val apkFile = info.sourceDir?.let { File(it) }?.takeIf { it.exists() }
            val sizeMb = apkFile?.let { (it.length() / (1024L * 1024L)).toInt().coerceAtLeast(1) } ?: 0
            val hostHasPkg = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(pkg, 0)
                }
                true
            }.getOrDefault(false)

            val source = when {
                pkg == "com.android.vending" || pkg == "com.google.android.gms" -> AppSource.PLAY_STORE
                hostHasPkg -> AppSource.HOST_CLONE
                else -> AppSource.SIDELOAD_APK
            }

            result.add(
                InstalledApp(
                    appId = "bb-$userId-$pkg",
                    packageId = pkg,
                    name = label,
                    developer = when (pkg) {
                        "com.google.android.gms" -> "microG / Google Services"
                        "com.android.vending" -> "Store / Companion"
                        "com.aurora.store" -> "Aurora OSS"
                        "org.fdroid.fdroid" -> "F-Droid"
                        else -> if (hostHasPkg) "Cloned from phone" else "Installed APK"
                    },
                    category = AppCategory.UTILITIES,
                    version = version,
                    sizeMb = sizeMb,
                    dataMb = 0,
                    cacheMb = 0,
                    source = source,
                    accentHex = 0xFF057A55,
                    apkPath = apkFile?.absolutePath
                )
            )
        }

        return result.sortedBy { it.name.lowercase() }
    }

    /**
     * Resolves a real Android launcher icon drawable for a virtual or host package.
     */
    fun loadAppIcon(
        context: Context,
        packageName: String,
        apkPath: String? = null
    ): Drawable? {
        val pm = context.packageManager
        // 1. Try host PackageManager (instant for cloned apps)
        runCatching {
            return pm.getApplicationIcon(packageName)
        }
        // 2. Try APK archive path (works for sideloaded / microG / Aurora APKs)
        if (!apkPath.isNullOrBlank()) {
            runCatching {
                val file = File(apkPath)
                if (file.exists()) {
                    val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        pm.getPackageArchiveInfo(apkPath, PackageManager.PackageInfoFlags.of(0))
                    } else {
                        @Suppress("DEPRECATION")
                        pm.getPackageArchiveInfo(apkPath, 0)
                    }
                    val appInfo = info?.applicationInfo
                    if (appInfo != null) {
                        appInfo.sourceDir = apkPath
                        appInfo.publicSourceDir = apkPath
                        return pm.getApplicationIcon(appInfo)
                    }
                }
            }
        }
        return null
    }

    fun isInstalled(packageName: String, userId: Int): Boolean {
        val core = coreInstance() ?: return false
        return runCatching {
            core.javaClass.getMethod(
                "isInstalled",
                String::class.java,
                Int::class.javaPrimitiveType
            ).invoke(core, packageName, userId) as? Boolean ?: false
        }.getOrDefault(false)
    }

    fun listInstalledPackageNames(userId: Int): Set<String> {
        val core = coreInstance() ?: return emptySet()
        val names = mutableSetOf<String>()
        runCatching {
            @Suppress("UNCHECKED_CAST")
            val fromApps = core.javaClass.getMethod(
                "getInstalledApplications",
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType
            ).invoke(core, 0, userId) as? List<ApplicationInfo>
            fromApps?.forEach { info ->
                info.packageName?.takeIf { it.isNotBlank() }?.let { names.add(it) }
            }
        }
        if (names.isNotEmpty()) return names
        runCatching {
            @Suppress("UNCHECKED_CAST")
            val fromPkgs = core.javaClass.getMethod(
                "getInstalledPackages",
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType
            ).invoke(core, 0, userId) as? List<android.content.pm.PackageInfo>
            fromPkgs?.forEach { pInfo ->
                pInfo.packageName?.takeIf { it.isNotBlank() }?.let { names.add(it) }
            }
        }
        return names
    }

    private fun verifyPackageRegistered(packageName: String, userId: Int): Boolean {
        if (isInstalled(packageName, userId)) return true
        return packageName in listInstalledPackageNames(userId)
    }

    private fun resolveArchivePackageName(context: Context?, apkFile: File): String? {
        if (context == null) return null
        return runCatching {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(apkFile.absolutePath, 0)
            }
            info?.packageName?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    fun cloneHostPackage(packageName: String, userId: Int): EngineResult {
        val core = coreInstance()
            ?: return EngineResult.Unavailable(unavailableMessage("Cannot clone app."))
        return runCatching {
            val method = core.javaClass.getMethod(
                "installPackageAsUser",
                String::class.java,
                Int::class.javaPrimitiveType
            )
            val result = method.invoke(core, packageName, userId)
            val rawSuccess = extractSuccess(result)
            val rawMsg = extractErrorMessage(result)
            val resolvedPkg = extractPackageName(result)?.takeIf { it.isNotBlank() } ?: packageName

            if (!rawSuccess) {
                Log.e(TAG, "cloneHostPackage($packageName, user=$userId) failed: $rawMsg")
                return@runCatching EngineResult.Failure("Clone failed: $rawMsg")
            }

            if (verifyPackageRegistered(resolvedPkg, userId)) {
                Log.i(TAG, "cloneHostPackage verified: $resolvedPkg in user=$userId")
                EngineResult.Success(
                    message = "Cloned into Space #$userId",
                    packageName = resolvedPkg
                )
            } else {
                Log.e(TAG, "cloneHostPackage FALSE SUCCESS: $resolvedPkg NOT found in BlackBox user=$userId (msg=$rawMsg)")
                EngineResult.Failure(
                    "Clone did NOT register in BlackBox Space #$userId ($resolvedPkg · $rawMsg)"
                )
            }
        }.getOrElse {
            Log.e(TAG, "cloneHostPackage($packageName, user=$userId) error", it)
            EngineResult.Failure("Clone error: ${unwrapCauseMessage(it)}")
        }
    }

    fun installApkFile(apkFile: File, userId: Int, context: Context? = null): EngineResult {
        val core = coreInstance()
            ?: return EngineResult.Unavailable(unavailableMessage("Cannot install APK."))
        if (!apkFile.exists() || apkFile.length() <= 0L) {
            return EngineResult.Failure("APK file is missing or empty: ${apkFile.name}")
        }
        return runCatching {
            val startedMs = System.currentTimeMillis()
            // Ensure BlackBox :black process can read the APK regardless of internal directory umask
            runCatching { apkFile.setReadable(true, false) }

            val expectedPkg = resolveArchivePackageName(context, apkFile)
            val beforePkgs = listInstalledPackageNames(userId)

            Log.i(TAG, "installApkFile start: ${apkFile.name} (${apkFile.length()} bytes, pkg=$expectedPkg, user=$userId)")

            val method = core.javaClass.getMethod(
                "installPackageAsUser",
                File::class.java,
                Int::class.javaPrimitiveType
            )
            val result = method.invoke(core, apkFile, userId)
            val elapsedMs = System.currentTimeMillis() - startedMs
            val rawSuccess = extractSuccess(result)
            val rawMsg = extractErrorMessage(result)
            val resolvedPkg = extractPackageName(result)?.takeIf { it.isNotBlank() } ?: expectedPkg

            Log.i(TAG, "installApkFile end: ${apkFile.name} in ${elapsedMs}ms success=$rawSuccess pkg=$resolvedPkg msg=$rawMsg")

            if (!rawSuccess) {
                Log.e(TAG, "installApkFile(${apkFile.name}, user=$userId) failed: $rawMsg")
                return@runCatching EngineResult.Failure("Install failed: $rawMsg")
            }

            val afterPkgs = listInstalledPackageNames(userId)
            val verified = if (resolvedPkg != null) {
                isInstalled(resolvedPkg, userId) || resolvedPkg in afterPkgs
            } else {
                afterPkgs.size > beforePkgs.size
            }

            if (verified) {
                Log.i(TAG, "installApkFile verified: ${resolvedPkg ?: apkFile.name} in user=$userId")
                EngineResult.Success(
                    message = "Installed ${apkFile.name} into Space #$userId",
                    packageName = resolvedPkg ?: (afterPkgs - beforePkgs).firstOrNull()
                )
            } else {
                Log.e(
                    TAG,
                    "installApkFile FALSE SUCCESS: ${apkFile.name} (pkg=$resolvedPkg) NOT found in BlackBox user=$userId (msg=$rawMsg)"
                )
                EngineResult.Failure(
                    "${apkFile.name} was NOT registered by BlackBox (${resolvedPkg ?: "unknown pkg"} · $rawMsg)"
                )
            }
        }.getOrElse {
            Log.e(TAG, "installApkFile(${apkFile.name}, user=$userId) error", it)
            EngineResult.Failure("APK install error: ${unwrapCauseMessage(it)}")
        }
    }

    fun uninstallPackage(packageName: String, userId: Int): EngineResult {
        val core = coreInstance()
            ?: return EngineResult.Unavailable(unavailableMessage("Cannot uninstall app."))
        return runCatching {
            core.javaClass.getMethod(
                "uninstallPackageAsUser",
                String::class.java,
                Int::class.javaPrimitiveType
            ).invoke(core, packageName, userId)
            if (verifyPackageRegistered(packageName, userId)) {
                EngineResult.Failure("Uninstall did not remove $packageName from Space #$userId")
            } else {
                EngineResult.Success("Uninstalled from Space #$userId")
            }
        }.getOrElse {
            EngineResult.Failure("Uninstall failed: ${unwrapCauseMessage(it)}")
        }
    }

    fun launchApp(packageName: String, userId: Int, context: Context? = null): EngineResult {
        val core = coreInstance()
            ?: return EngineResult.Unavailable(unavailableMessage("Cannot launch isolated app."))
        return runCatching {
            val launched = core.javaClass.getMethod(
                "launchApk",
                String::class.java,
                Int::class.javaPrimitiveType
            ).invoke(core, packageName, userId) as? Boolean ?: false
            if (launched) {
                return@runCatching EngineResult.Success("Opening inside Space #$userId")
            }

            val installed = isInstalled(packageName, userId)
            Log.w(TAG, "launchApk($packageName, user=$userId) returned false (installed=$installed); trying explicit launcher fallback")

            // Fallback 1: BPackageManager.getLaunchIntentForPackage -> core.startActivity
            val bLaunchIntent = resolveVirtualLaunchIntent(core, packageName, userId)
            if (bLaunchIntent != null) {
                bLaunchIntent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                if (startVirtualActivity(core, bLaunchIntent, userId)) {
                    Log.i(TAG, "launchApp fallback #1 (BPackageManager launch intent) succeeded for $packageName")
                    return@runCatching EngineResult.Success("Opening inside Space #$userId")
                }
            }

            // Fallback 2: Host PackageManager launch component (fixes cloned split-APK / activity-alias apps like Brave)
            val hostComp = context?.let { ctx ->
                runCatching {
                    ctx.packageManager.getLaunchIntentForPackage(packageName)?.component
                }.getOrNull()
                    ?: runCatching {
                        val probe = android.content.Intent(android.content.Intent.ACTION_MAIN)
                            .addCategory(android.content.Intent.CATEGORY_LAUNCHER)
                            .setPackage(packageName)
                        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            ctx.packageManager.queryIntentActivities(
                                probe,
                                PackageManager.ResolveInfoFlags.of(0)
                            )
                        } else {
                            @Suppress("DEPRECATION")
                            ctx.packageManager.queryIntentActivities(probe, 0)
                        }.firstOrNull()?.activityInfo
                        resolved?.let { android.content.ComponentName(it.packageName, it.name) }
                    }.getOrNull()
            }
            if (hostComp != null) {
                val explicit = android.content.Intent(android.content.Intent.ACTION_MAIN)
                    .addCategory(android.content.Intent.CATEGORY_LAUNCHER)
                    .setComponent(hostComp)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                if (startVirtualActivity(core, explicit, userId)) {
                    Log.i(TAG, "launchApp fallback #2 (host component ${hostComp.flattenToShortString()}) succeeded for $packageName")
                    return@runCatching EngineResult.Success("Opening inside Space #$userId")
                }
            }

            // Fallback 3: Pick matching main/launcher/exported activity directly from virtual PackageInfo
            val vComp = resolveVirtualActivityFallback(core, packageName, userId)
            if (vComp != null) {
                val explicit = android.content.Intent(android.content.Intent.ACTION_MAIN)
                    .addCategory(android.content.Intent.CATEGORY_LAUNCHER)
                    .setComponent(vComp)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                if (startVirtualActivity(core, explicit, userId)) {
                    Log.i(TAG, "launchApp fallback #3 (virtual activity ${vComp.flattenToShortString()}) succeeded for $packageName")
                    return@runCatching EngineResult.Success("Opening inside Space #$userId")
                }
            }

            EngineResult.Failure(
                if (installed) {
                    "Could not launch $packageName inside Space #$userId (no launchable activity found)"
                } else {
                    "Could not launch $packageName inside Space #$userId (not installed in Space #$userId)"
                }
            )
        }.getOrElse {
            Log.e(TAG, "launchApp($packageName, user=$userId) error", it)
            EngineResult.Failure("Launch error: ${unwrapCauseMessage(it)}")
        }
    }

    private fun resolveVirtualLaunchIntent(core: Any, packageName: String, userId: Int): android.content.Intent? {
        runCatching {
            val bpm = core.javaClass.getMethod("getBPackageManager").invoke(core)
                ?: Class.forName("top.niunaijun.blackbox.fake.frameworks.BPackageManager")
                    .getMethod("get").invoke(null)
            return bpm?.javaClass?.getMethod(
                "getLaunchIntentForPackage",
                String::class.java,
                Int::class.javaPrimitiveType
            )?.invoke(bpm, packageName, userId) as? android.content.Intent
        }
        return null
    }

    private fun resolveVirtualActivityFallback(
        core: Any,
        packageName: String,
        userId: Int
    ): android.content.ComponentName? {
        return runCatching {
            val pInfo = core.javaClass.getMethod(
                "getPackageInfo",
                String::class.java,
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType
            ).invoke(core, packageName, PackageManager.GET_ACTIVITIES, userId) as? android.content.pm.PackageInfo
            val acts = pInfo?.activities ?: return@runCatching null
            val picked = acts.firstOrNull { act ->
                val lower = act.name.lowercase()
                act.exported && (
                    lower.endsWith(".mainactivity") ||
                        lower.endsWith(".main") ||
                        lower.contains("launcher") ||
                        lower.contains("splash")
                    )
            } ?: acts.firstOrNull { it.exported }
                ?: return@runCatching null
            android.content.ComponentName(packageName, picked.name)
        }.getOrNull()
    }

    private fun startVirtualActivity(core: Any, intent: android.content.Intent, userId: Int): Boolean {
        val started = runCatching {
            core.javaClass.getMethod(
                "startActivity",
                android.content.Intent::class.java,
                Int::class.javaPrimitiveType
            ).invoke(core, intent, userId)
            true
        }.getOrElse { err ->
            Log.w(TAG, "core.startActivity failed for ${intent.component}: ${unwrapCauseMessage(err)}")
            false
        }
        if (started) return true

        // Secondary fallback: invoke BActivityManager.get().startActivity(intent, userId)
        return runCatching {
            val bamCls = Class.forName("top.niunaijun.blackbox.fake.frameworks.BActivityManager")
            val bam = bamCls.getMethod("get").invoke(null) ?: return@runCatching false
            bamCls.getMethod(
                "startActivity",
                android.content.Intent::class.java,
                Int::class.javaPrimitiveType
            ).invoke(bam, intent, userId)
            true
        }.getOrElse { err ->
            Log.w(TAG, "BActivityManager.startActivity failed for ${intent.component}: ${unwrapCauseMessage(err)}")
            false
        }
    }

    fun stopPackage(packageName: String, userId: Int) {
        val core = coreInstance() ?: return
        runCatching {
            core.javaClass.getMethod(
                "stopPackage",
                String::class.java,
                Int::class.javaPrimitiveType
            ).invoke(core, packageName, userId)
        }
    }

    /**
     * Kills stuck secondary engine processes (:black, :p0..:p99) owned by this app UID.
     * Safe without root — Android lets an app terminate its own child processes.
     */
    fun killSecondaryProcesses(context: Context): Int {
        var killed = 0
        val prefix = "${context.packageName}:"
        val myPid = android.os.Process.myPid()
        runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
                ?: return@runCatching
            am.runningAppProcesses?.forEach { proc ->
                if (proc.pid != myPid && proc.processName?.startsWith(prefix) == true) {
                    android.os.Process.killProcess(proc.pid)
                    killed++
                }
            }
        }
        synchronized(ensuredUsers) {
            ensuredUsers.clear()
        }
        return killed
    }

    /**
     * Lists REAL user-installed apps on main Android with their real versions and APK sizes.
     */
    fun listHostUserApps(context: Context): List<HostAppInfo> {
        val pm = context.packageManager
        val selfPkg = context.packageName
        val apps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getInstalledApplications(0)
        }

        return apps
            .asSequence()
            .filter { info ->
                info.packageName != selfPkg &&
                    ((info.flags and ApplicationInfo.FLAG_SYSTEM) == 0 ||
                        info.packageName == "com.android.vending")
            }
            .map { info ->
                val label = runCatching { pm.getApplicationLabel(info).toString() }
                    .getOrDefault(info.packageName)
                val version = runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        pm.getPackageInfo(
                            info.packageName,
                            PackageManager.PackageInfoFlags.of(0)
                        ).versionName
                    } else {
                        @Suppress("DEPRECATION")
                        pm.getPackageInfo(info.packageName, 0).versionName
                    }
                }.getOrNull() ?: "1.0"
                val sizeMb = runCatching {
                    val f = File(info.sourceDir)
                    if (f.exists()) (f.length() / (1024L * 1024L)).toInt().coerceAtLeast(1) else 0
                }.getOrDefault(0)
                HostAppInfo(
                    packageId = info.packageName,
                    name = label,
                    version = version,
                    sizeMb = sizeMb
                )
            }
            .sortedBy { it.name.lowercase() }
            .toList()
    }

    private fun resolveLabel(pm: PackageManager, info: ApplicationInfo, pkg: String): String {
        runCatching {
            val l = info.loadLabel(pm).toString()
            if (l.isNotBlank() && l != pkg) return l
        }
        runCatching {
            val hostInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(pkg, 0)
            }
            val l = pm.getApplicationLabel(hostInfo).toString()
            if (l.isNotBlank()) return l
        }
        return info.sourceDir?.let { path ->
            runCatching {
                val archive = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageArchiveInfo(path, PackageManager.PackageInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageArchiveInfo(path, 0)
                }
                archive?.applicationInfo?.let { appInfo ->
                    appInfo.sourceDir = path
                    appInfo.publicSourceDir = path
                    pm.getApplicationLabel(appInfo).toString()
                }
            }.getOrNull()
        }?.takeIf { it.isNotBlank() } ?: pkg
    }

    private fun resolveVersion(pm: PackageManager, info: ApplicationInfo, pkg: String): String {
        runCatching {
            val pInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(pkg, 0)
            }
            pInfo.versionName?.let { if (it.isNotBlank()) return it }
        }
        info.sourceDir?.let { path ->
            runCatching {
                val archive = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageArchiveInfo(path, PackageManager.PackageInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageArchiveInfo(path, 0)
                }
                archive?.versionName?.let { if (it.isNotBlank()) return it }
            }
        }
        return ""
    }

    private fun extractSuccess(result: Any?): Boolean {
        if (result == null) return false
        if (result is Boolean) return result
        return runCatching {
            result.javaClass.getField("success").getBoolean(result)
        }.getOrElse {
            runCatching {
                result.javaClass.getMethod("isSuccess").invoke(result) as? Boolean ?: false
            }.getOrDefault(false)
        }
    }

    private fun extractPackageName(result: Any?): String? {
        if (result == null) return null
        return runCatching {
            result.javaClass.getField("packageName").get(result) as? String
        }.getOrElse {
            runCatching {
                result.javaClass.getMethod("getPackageName").invoke(result) as? String
            }.getOrNull()
        }
    }

    private fun extractErrorMessage(result: Any?): String {
        if (result == null) return "engine returned null"
        runCatching {
            val msg = result.javaClass.getField("msg").get(result) as? String
            if (!msg.isNullOrBlank()) return msg
        }
        runCatching {
            val msg = result.javaClass.getField("errorMessage").get(result) as? String
            if (!msg.isNullOrBlank()) return msg
        }
        runCatching {
            val msg = result.javaClass.getMethod("getErrorMessage").invoke(result) as? String
            if (!msg.isNullOrBlank()) return msg
        }
        runCatching {
            val msg = result.javaClass.getMethod("getMsg").invoke(result) as? String
            if (!msg.isNullOrBlank()) return msg
        }
        return result.toString()
    }

    private fun unwrapCauseMessage(t: Throwable): String {
        val cause = t.cause ?: t
        return "${cause.javaClass.simpleName}: ${cause.message ?: "unknown error"}"
    }
}
