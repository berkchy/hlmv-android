package dev.hlmv.app

import android.app.Application

object CrashState {
    private const val PREFS_NAME = "hlmv_crash_state"
    private const val KEY_LAST_MDL = "last_loaded_mdl"

    @Volatile
    var app: Application? = null
        private set

    @Volatile
    var crashActivityActive: Boolean = false

    @Volatile
    private var lastLoadedMdlState: String? = null

    fun attach(app: Application) {
        this.app = app
    }

    fun setLastLoadedMdl(name: String?) {
        lastLoadedMdlState = name
        val application = app ?: return
        try {
            application.getSharedPreferences(PREFS_NAME, Application.MODE_PRIVATE)
                .edit()
                .putString(KEY_LAST_MDL, name)
                .apply()
        } catch (_: Throwable) {
        }
    }

    fun lastLoadedMdl(): String? {
        lastLoadedMdlState?.let { return it }
        val application = app ?: return null
        return try {
            application.getSharedPreferences(PREFS_NAME, Application.MODE_PRIVATE)
                .getString(KEY_LAST_MDL, null)
        } catch (_: Throwable) {
            null
        }
    }

    fun clearLastLoadedMdl() {
        lastLoadedMdlState = null
        val application = app ?: return
        try {
            application.getSharedPreferences(PREFS_NAME, Application.MODE_PRIVATE)
                .edit()
                .remove(KEY_LAST_MDL)
                .apply()
        } catch (_: Throwable) {
        }
    }
}
