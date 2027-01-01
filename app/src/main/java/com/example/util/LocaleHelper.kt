package com.example.util

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

object LocaleHelper {
    fun resolveLocale(tag: String): Locale {
        val normalized = if (tag.isBlank() || tag == "system") "en" else tag
        val parts = normalized.split("-", "_")
        return if (parts.size >= 2) Locale(parts[0], parts[1]) else Locale(parts[0])
    }

    fun wrapContext(base: Context, languageTag: String): Context {
        val normalized = if (languageTag.isBlank() || languageTag == "system") "en" else languageTag
        val locale = resolveLocale(normalized)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }

    fun applySystemLocaleIfSupported(context: Context, languageTag: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val normalized = if (languageTag.isBlank() || languageTag == "system") "en" else languageTag
            runCatching {
                val lm = context.getSystemService(LocaleManager::class.java)
                lm.applicationLocales = LocaleList.forLanguageTags(normalized)
            }
        }
    }

    fun isRtl(languageTag: String): Boolean {
        val locale = resolveLocale(languageTag)
        return locale.language == "ar" || locale.language == "he" || locale.language == "fa"
    }
}
