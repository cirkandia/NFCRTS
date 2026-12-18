package com.nfcrts.app.data.local

import android.content.Context
import com.nfcrts.app.config.FeatureConfig

/**
 * Preferencias locales livianas (SharedPreferences privadas de la app) para controlar
 * opciones en caliente sin necesidad de recompilar el APK.
 */
class AppPreferences(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    fun isCsvExportEnabled(): Boolean =
        prefs.getBoolean(KEY_CSV_EXPORT_ENABLED, FeatureConfig.ENABLE_CSV_EXPORT)

    fun setCsvExportEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CSV_EXPORT_ENABLED, enabled).apply()
    }

    fun getCurrentSessionId(): Int =
        prefs.getInt(KEY_CURRENT_SESSION_ID, 1).coerceAtLeast(1)

    fun incrementSessionId(): Int {
        val next = getCurrentSessionId() + 1
        prefs.edit().putInt(KEY_CURRENT_SESSION_ID, next).apply()
        return next
    }

    companion object {
        private const val PREFS_NAME = "nfcrts_prefs"
        private const val KEY_CSV_EXPORT_ENABLED = "csv_export_enabled"
        private const val KEY_CURRENT_SESSION_ID = "current_session_id"
    }
}
