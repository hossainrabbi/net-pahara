package com.shieldnet.firewall.util

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** In-app light/dark choice, stored next to the language setting. */
object AppThemeMode {

    private const val PREFS_NAME = "shieldnet_ui_prefs"
    private const val KEY_THEME = "ui_theme"

    private val _modeFlow = MutableStateFlow(ThemeMode.SYSTEM)
    val modeFlow: StateFlow<ThemeMode> = _modeFlow.asStateFlow()

    fun init(context: Context) {
        val stored = prefs(context).getString(KEY_THEME, null)
        _modeFlow.value = ThemeMode.entries.firstOrNull { it.name == stored } ?: ThemeMode.SYSTEM
    }

    fun set(context: Context, mode: ThemeMode) {
        prefs(context).edit().putString(KEY_THEME, mode.name).apply()
        _modeFlow.value = mode
    }

    private fun prefs(context: Context) = context.applicationContext
        .createDeviceProtectedStorageContext()
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
