package com.pocketspace.app.core.engine

import android.content.Context
import top.niunaijun.blackbox.BlackBoxCore
import top.niunaijun.blackbox.app.configuration.ClientConfiguration

/**
 * Strongly-typed BlackBoxCore bootstrap compiled ONLY when Bcore AAR is present in app/libs/.
 * Subclasses the abstract ClientConfiguration directly instead of using reflection, which
 * previously caused InstantiationException and left BlackBoxCore uninitialized on launch.
 */
object BlackBoxBootstrap {

    @Volatile
    var attached: Boolean = false
        private set

    @Volatile
    var lastError: String? = null
        private set

    fun doAttachBaseContext(base: Context) {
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
        }
    }

    fun doCreate() {
        if (!attached) return
        try {
            BlackBoxCore.get().doCreate()
        } catch (t: Throwable) {
            lastError = "BlackBox create failed: ${t.javaClass.simpleName}: ${t.message}"
        }
    }
}
