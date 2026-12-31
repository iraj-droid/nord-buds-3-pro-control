package com.jariones.nordbuds3pro.data

import android.content.Context
import com.jariones.nordbuds3pro.protocol.AncMode
import com.jariones.nordbuds3pro.ui.ThemePreference

/**
 * Lightweight SharedPreferences store for Material You appearance,
 * last paired Nord Buds 3 Pro device, and last known ANC mode (shared with Quick Settings Tile).
 */
class NordBudsPreferences(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var themePreference: ThemePreference
        get() {
            val raw = prefs.getString(KEY_THEME, ThemePreference.SYSTEM.name)
            return ThemePreference.entries.firstOrNull { it.name == raw } ?: ThemePreference.SYSTEM
        }
        set(value) {
            prefs.edit().putString(KEY_THEME, value.name).apply()
        }

    var dynamicColorEnabled: Boolean
        get() = prefs.getBoolean(KEY_DYNAMIC_COLOR, true)
        set(value) {
            prefs.edit().putBoolean(KEY_DYNAMIC_COLOR, value).apply()
        }

    var lastDeviceAddress: String
        get() = prefs.getString(KEY_LAST_ADDRESS, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_LAST_ADDRESS, value).apply()
        }

    var lastDeviceName: String
        get() = prefs.getString(KEY_LAST_NAME, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_LAST_NAME, value).apply()
        }

    var lastAncMode: AncMode
        get() {
            val raw = prefs.getString(KEY_LAST_ANC, AncMode.ANC_SMART.name)
            return AncMode.entries.firstOrNull { it.name == raw } ?: AncMode.ANC_SMART
        }
        set(value) {
            prefs.edit().putString(KEY_LAST_ANC, value.name).apply()
        }

    companion object {
        private const val PREFS_NAME = "nord_buds_3_pro_prefs"
        private const val KEY_THEME = "theme_preference"
        private const val KEY_DYNAMIC_COLOR = "dynamic_color"
        private const val KEY_LAST_ADDRESS = "last_device_address"
        private const val KEY_LAST_NAME = "last_device_name"
        private const val KEY_LAST_ANC = "last_anc_mode"
    }
}
