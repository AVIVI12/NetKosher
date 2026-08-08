package com.netkosher.data

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

object LocaleManager {

    const val LANG_HEBREW = "he"
    const val LANG_YIDDISH = "yi"
    const val LANG_ENGLISH = "en"

    val supportedLanguages = listOf(LANG_HEBREW, LANG_YIDDISH, LANG_ENGLISH)

    fun isRtl(language: String): Boolean = language == LANG_HEBREW || language == LANG_YIDDISH

    fun wrap(context: Context, language: String): Context {
        val locale = when (language) {
            LANG_HEBREW -> Locale("he", "IL")
            LANG_YIDDISH -> Locale("yi", "IL")
            else -> Locale("en", "US")
        }
        Locale.setDefault(locale)
        val config = Configuration(context.resources.configuration)
        config.setLocale(locale)
        return context.createConfigurationContext(config)
    }

    fun languageDisplayName(code: String): String = when (code) {
        LANG_HEBREW -> "עברית"
        LANG_YIDDISH -> "אידיש"
        LANG_ENGLISH -> "English"
        else -> "English"
    }

    fun languageNativeName(code: String): String = when (code) {
        LANG_HEBREW -> "עברית"
        LANG_YIDDISH -> "ייִדיש"
        LANG_ENGLISH -> "English"
        else -> "English"
    }
}
