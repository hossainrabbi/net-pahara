package com.shieldnet.firewall.util

import android.content.Context
import android.content.res.Configuration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Reactive in-app language manager supporting instant Bangla ("bn") <-> English ("en")
 * switching across all Compose screens and system services without losing screen state.
 */
object AppLanguage {

    const val BANGLA = "bn"
    const val ENGLISH = "en"

    private const val PREFS_NAME = "shieldnet_ui_prefs"
    private const val KEY_LANGUAGE = "ui_language"

    private val _languageFlow = MutableStateFlow(BANGLA)
    val languageFlow: StateFlow<String> = _languageFlow.asStateFlow()

    fun init(context: Context) {
        _languageFlow.value = readSavedLanguage(context)
    }

    fun get(context: Context): String {
        val current = readSavedLanguage(context)
        if (_languageFlow.value != current) {
            _languageFlow.value = current
        }
        return current
    }

    fun set(context: Context, language: String) {
        val normalized = if (language == ENGLISH) ENGLISH else BANGLA
        val storageContext = context.applicationContext.createDeviceProtectedStorageContext()
        storageContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANGUAGE, normalized)
            .apply()
        _languageFlow.value = normalized
    }

    fun toggle(context: Context) {
        val next = if (get(context) == BANGLA) ENGLISH else BANGLA
        set(context, next)
    }

    /** Returns a localized [Context] whose resources resolve strings in [language]. */
    fun wrap(base: Context, language: String = get(base)): Context {
        val locale = Locale.forLanguageTag(language)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        return base.createConfigurationContext(config)
    }

    private fun readSavedLanguage(context: Context): String {
        val storageContext = context.applicationContext.createDeviceProtectedStorageContext()
        val stored = storageContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LANGUAGE, BANGLA)
        return if (stored == ENGLISH) ENGLISH else BANGLA
    }
}
