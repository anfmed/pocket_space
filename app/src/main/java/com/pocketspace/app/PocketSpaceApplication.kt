package com.pocketspace.app

import android.app.ActivityManager
import android.app.Application
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.os.Process
import com.pocketspace.app.core.engine.BlackBoxVirtualEngine
import java.io.File

class PocketSpaceApplication : Application() {

    private var mainProcess: Boolean = true
    private var safeModeActive: Boolean = false

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        mainProcess = isMainProcess(base)
        if (mainProcess) {
            installCrashRecorder(base)
            resetSafeModeIfUpgraded(base)
            // Detect whether the previous launch ACTUALLY crashed natively (not a normal recents swipe-away)
            val prevStage = readPrefsValue(base, KEY_STAGE)
            if (prevStage != null && prevStage != STAGE_OK && prevStage != STAGE_SAFE_MODE) {
                if (wasRealCrashExit(base)) {
                    safeModeActive = true
                    lastStartupDiagnostic = buildDiagnosticReport(base, prevStage)
                    writePrefsValue(base, KEY_STAGE, STAGE_SAFE_MODE)
                    return
                } else {
                    // Normal OS kill / SwipeUpClean while initializing: clear stale stage and boot normally
                    writePrefsValue(base, KEY_STAGE, STAGE_OK)
                }
            }
            writePrefsValue(base, KEY_STAGE, STAGE_ATTACHING)
        } else {
            // Secondary BlackBox process: skip attach if main process entered safe mode
            if (readPrefsValue(base, KEY_STAGE) == STAGE_SAFE_MODE) {
                safeModeActive = true
                return
            }
            writePrefsValue(base, KEY_SERVER_STAGE, "SEC_ATTACHING:${processLabel(base)}")
        }

        runCatching {
            BlackBoxVirtualEngine.doAttachBaseContext(base)
        }

        if (mainProcess) {
            installCrashRecorder(base)
            writePrefsValue(base, KEY_STAGE, STAGE_ATTACHED)
        } else {
            writePrefsValue(base, KEY_SERVER_STAGE, "SEC_ATTACHED:${processLabel(base)}")
        }
    }

    override fun onCreate() {
        super.onCreate()
        if (safeModeActive) return

        if (mainProcess) {
            writePrefsValue(this, KEY_STAGE, STAGE_CREATING)
        } else {
            writePrefsValue(this, KEY_SERVER_STAGE, "SEC_CREATING:${processLabel(this)}")
        }

        runCatching {
            BlackBoxVirtualEngine.doCreate()
        }

        if (mainProcess) {
            installCrashRecorder(this)
            writePrefsValue(this, KEY_STAGE, STAGE_CREATED)
        } else {
            writePrefsValue(this, KEY_SERVER_STAGE, "SEC_CREATED:${processLabel(this)}")
        }
    }

    private fun buildDiagnosticReport(base: Context, prevStage: String): String = buildString {
        appendLine("Previous launch stopped at stage: $prevStage")
        appendLine("Last secondary process stage: ${readPrefsValue(base, KEY_SERVER_STAGE) ?: "none"}")
        appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
        appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
        appendLine("ABIs: ${Build.SUPPORTED_ABIS.joinToString()}")
        appendLine("Bcore AAR bundled: ${BlackBoxVirtualEngine.isEngineAvailable}")
        appendLine("HiddenAPI bypassed: ${BlackBoxVirtualEngine.isHiddenApiBypassed}")
        BlackBoxVirtualEngine.hiddenApiError?.let {
            appendLine("HiddenAPI error: $it")
        }

        val exitInfo = readHistoricalExitReasons(base)
        if (!exitInfo.isNullOrBlank()) {
            appendLine()
            appendLine("--- Android OS Exit Reasons ---")
            appendLine(exitInfo)
        }

        val prevCrash = readCrashFile(base)
        if (!prevCrash.isNullOrBlank()) {
            appendLine()
            appendLine("--- Recorded Java Exception ---")
            appendLine(prevCrash)
        }
    }

    private fun wasRealCrashExit(base: Context): Boolean {
        if (!readCrashFile(base).isNullOrBlank()) return true
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return true
        return runCatching {
            val am = base.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                ?: return@runCatching false
            val latest = am.getHistoricalProcessExitReasons(base.packageName, 0, 5)
            if (latest.isEmpty()) return@runCatching false
            latest.any { info ->
                info.reason == ApplicationExitInfo.REASON_CRASH ||
                    info.reason == ApplicationExitInfo.REASON_CRASH_NATIVE ||
                    info.reason == ApplicationExitInfo.REASON_ANR ||
                    info.reason == ApplicationExitInfo.REASON_INITIALIZATION_FAILURE ||
                    info.reason == ApplicationExitInfo.REASON_SIGNALED
            }
        }.getOrDefault(false)
    }

    private fun readHistoricalExitReasons(context: Context): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                ?: return@runCatching null
            val reasons = am.getHistoricalProcessExitReasons(context.packageName, 0, 5)
            if (reasons.isEmpty()) return@runCatching null
            buildString {
                reasons.forEachIndexed { idx, info ->
                    appendLine(
                        "[#$idx] proc=${info.processName} reason=${exitReasonName(info.reason)} " +
                            "status=${info.status} desc=${info.description ?: "none"}"
                    )
                    if (idx == 0) {
                        val trace = runCatching {
                            info.traceInputStream?.bufferedReader()?.use { it.readText() }
                        }.getOrNull()
                        if (!trace.isNullOrBlank()) {
                            appendLine("--- Trace (top) ---")
                            appendLine(trace.take(2500))
                        }
                    }
                }
            }
        }.getOrNull()
    }

    private fun exitReasonName(reason: Int): String = when (reason) {
        ApplicationExitInfo.REASON_ANR -> "ANR"
        ApplicationExitInfo.REASON_CRASH -> "JAVA_CRASH"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "NATIVE_CRASH"
        ApplicationExitInfo.REASON_DEPENDENCY_DIED -> "DEPENDENCY_DIED"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "EXCESSIVE_RESOURCE"
        ApplicationExitInfo.REASON_EXIT_SELF -> "EXIT_SELF"
        ApplicationExitInfo.REASON_FREEZER -> "FREEZER"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "INIT_FAILURE"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "LOW_MEMORY"
        ApplicationExitInfo.REASON_OTHER -> "OTHER"
        ApplicationExitInfo.REASON_PERMISSION_CHANGE -> "PERMISSION_CHANGE"
        ApplicationExitInfo.REASON_SIGNALED -> "SIGNALED"
        ApplicationExitInfo.REASON_USER_REQUESTED -> "USER_REQUESTED"
        ApplicationExitInfo.REASON_USER_STOPPED -> "USER_STOPPED"
        else -> "CODE_$reason"
    }

    private fun installCrashRecorder(base: Context) {
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val crashFile = File(base.filesDir, CRASH_LOG_FILE)
                crashFile.writeText(
                    buildString {
                        appendLine("Thread: ${thread.name}")
                        appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} | Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
                        appendLine("ABIs: ${Build.SUPPORTED_ABIS.joinToString()}")
                        appendLine(throwable.stackTraceToString().take(4000))
                    }
                )
            }
            previousHandler?.uncaughtException(thread, throwable)
        }
    }

    private fun processLabel(context: Context): String {
        val currentName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            getProcessName()
        } else {
            val pid = Process.myPid()
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            am?.runningAppProcesses?.firstOrNull { it.pid == pid }?.processName
        }
        return currentName ?: "unknown"
    }

    private fun isMainProcess(context: Context): Boolean {
        val name = processLabel(context)
        return name == "unknown" || name == context.packageName
    }

    companion object {
        const val CRASH_LOG_FILE = "last_crash.txt"
        private const val PREFS_NAME = "pocketspace_boot"
        private const val KEY_STAGE = "startup_stage"
        private const val KEY_SERVER_STAGE = "server_stage"
        private const val KEY_VERSION_CODE = "last_version_code"

        const val STAGE_ATTACHING = "ATTACHING_BLACKBOX"
        const val STAGE_ATTACHED = "ATTACHED_BLACKBOX"
        const val STAGE_CREATING = "CREATING_BLACKBOX"
        const val STAGE_CREATED = "CREATED_BLACKBOX"
        const val STAGE_OK = "OK"
        const val STAGE_SAFE_MODE = "SAFE_MODE"

        @Volatile
        var lastStartupDiagnostic: String? = null

        fun markLaunchOk(context: Context) {
            writePrefsValue(context, KEY_STAGE, STAGE_OK)
        }

        fun clearSafeModeForRetry(context: Context) {
            lastStartupDiagnostic = null
            runCatching { File(context.filesDir, CRASH_LOG_FILE).delete() }
            writePrefsValue(context, KEY_STAGE, STAGE_OK)
        }

        private fun resetSafeModeIfUpgraded(context: Context) {
            val currentVersion = BuildConfig.VERSION_CODE
            val prefs = runCatching {
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            }.getOrNull() ?: return
            val savedVersion = prefs.getInt(KEY_VERSION_CODE, -1)
            if (savedVersion != currentVersion) {
                lastStartupDiagnostic = null
                runCatching { File(context.filesDir, CRASH_LOG_FILE).delete() }
                prefs.edit()
                    .putInt(KEY_VERSION_CODE, currentVersion)
                    .putString(KEY_STAGE, STAGE_OK)
                    .remove(KEY_SERVER_STAGE)
                    .commit()
            }
        }

        fun readCrashFile(context: Context): String? {
            return runCatching {
                val f = File(context.filesDir, CRASH_LOG_FILE)
                if (f.exists()) f.readText().takeIf { it.isNotBlank() } else null
            }.getOrNull()
        }

        private fun readPrefsValue(context: Context, key: String): String? {
            return runCatching {
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .getString(key, null)
            }.getOrNull()
        }

        private fun writePrefsValue(context: Context, key: String, value: String) {
            runCatching {
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(key, value)
                    .commit()
            }
        }
    }
}
