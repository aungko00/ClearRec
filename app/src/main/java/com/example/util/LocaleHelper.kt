package com.example.util

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

object LocaleHelper {
    fun resolveLocale(tag: String): Locale {
        return if (tag.isBlank() || tag == "system") {
            LocaleList.getDefault().get(0) ?: Locale.getDefault()
        } else {
            val parts = tag.split("-", "_")
            if (parts.size >= 2) Locale(parts[0], parts[1]) else Locale(parts[0])
        }
    }

    fun wrapContext(base: Context, languageTag: String): Context {
        if (languageTag.isBlank() || languageTag == "system") return base
        val locale = resolveLocale(languageTag)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }

    fun applySystemLocaleIfSupported(context: Context, languageTag: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                val lm = context.getSystemService(LocaleManager::class.java)
                lm.applicationLocales = if (languageTag == "system" || languageTag.isBlank()) {
                    LocaleList.getEmptyLocaleList()
                } else {
                    LocaleList.forLanguageTags(languageTag)
                }
            }
        }
    }

    fun isRtl(languageTag: String): Boolean {
        val locale = resolveLocale(languageTag)
        return locale.language == "ar" || locale.language == "he" || locale.language == "fa"
    }
}
