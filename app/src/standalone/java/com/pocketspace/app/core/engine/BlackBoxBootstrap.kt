package com.pocketspace.app.core.engine

import android.content.Context

/**
 * No-op bootstrap used only when building without a Bcore AAR in app/libs/.
 */
object BlackBoxBootstrap {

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

    fun doAttachBaseContext(base: Context) {
        attached = false
    }

    fun doCreate() {
        // Standalone build: no virtualization engine linked
    }
}
