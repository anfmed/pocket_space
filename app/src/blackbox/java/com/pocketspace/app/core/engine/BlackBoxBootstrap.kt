package com.pocketspace.app.core.engine

import android.content.Context
import android.os.Build
import android.util.Log
import org.lsposed.hiddenapibypass.HiddenApiBypass
import top.niunaijun.blackbox.BlackBoxCore
import top.niunaijun.blackbox.app.configuration.ClientConfiguration

/**
 * Strongly-typed BlackBoxCore bootstrap compiled ONLY when Bcore AAR is present in app/libs/.
 * Subclasses the abstract ClientConfiguration directly instead of using reflection, and lifts
 * Android 9+ (SDK 28+) ART hidden API restrictions via LSPosed HiddenApiBypass before any
 * BlackBoxCore, NativeCore, or PackageParser classes are loaded.
 */
object BlackBoxBootstrap {
    private const val TAG = "PocketSpaceBootstrap"

    @Volatile
    var attached: Boolean = false
        private set

    @Volatile
    var hiddenApiBypassed: Boolean = false
        private set

    @Volatile
    var hiddenApiError: String? = null
        private set

    @Volatile
    var lastError: String? = null
        private set

    private fun ensureHiddenApiExemptions() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            hiddenApiBypassed = true
            hiddenApiError = null
            return
        }
        if (hiddenApiBypassed) return
        try {
            val ok = HiddenApiBypass.addHiddenApiExemptions("L")
            hiddenApiBypassed = ok
            hiddenApiError = if (ok) null else "HiddenApiBypass returned false"
            Log.i(TAG, "HiddenApiBypass.addHiddenApiExemptions(\"L\") => $ok (SDK ${Build.VERSION.SDK_INT})")
        } catch (t: Throwable) {
            hiddenApiBypassed = false
            hiddenApiError = "${t.javaClass.simpleName}: ${t.message}"
            Log.e(TAG, "HiddenApiBypass failed", t)
        }
    }

    fun doAttachBaseContext(base: Context) {
        ensureHiddenApiExemptions()
        if (attached) return
        try {
            BlackBoxCore.get().doAttachBaseContext(
                base,
                object : ClientConfiguration() {
                    override fun getHostPackageName(): String = base.packageName
                }
            )
            attached = true
            lastError = null
        } catch (t: Throwable) {
            lastError = "BlackBox attach failed: ${t.javaClass.simpleName}: ${t.message}"
            Log.e(TAG, lastError ?: "BlackBox attach failed", t)
        }
    }

    fun doCreate() {
        ensureHiddenApiExemptions()
        if (!attached) return
        try {
            BlackBoxCore.get().doCreate()
        } catch (t: Throwable) {
            lastError = "BlackBox create failed: ${t.javaClass.simpleName}: ${t.message}"
            Log.e(TAG, lastError ?: "BlackBox create failed", t)
        }
    }
}
