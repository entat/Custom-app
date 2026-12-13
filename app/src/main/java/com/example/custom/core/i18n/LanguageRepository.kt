package com.example.custom.core.i18n

import android.content.Context
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

enum class AppLanguage(val code: String) {
    HEBREW("he"),
    ENGLISH("en"),
    SYSTEM("system");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code == code } ?: HEBREW
    }
}

object LanguageRepository {
    private const val PREFS_NAME = "custom_hub_language"
    private const val KEY_LANGUAGE = "app_language"

    private val _language = MutableStateFlow(AppLanguage.HEBREW)
    val language: StateFlow<AppLanguage> = _language.asStateFlow()

    @Synchronized
    fun load(context: Context): AppLanguage {
        val code = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LANGUAGE, AppLanguage.HEBREW.code)
        val parsed = AppLanguage.fromCode(code)
        _language.value = parsed
        return parsed
    }

    @Synchronized
    fun setLanguage(context: Context, language: AppLanguage) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANGUAGE, language.code)
            .apply()
        _language.value = language
    }

    fun isHebrew(language: AppLanguage = _language.value): Boolean {
        return when (language) {
            AppLanguage.HEBREW -> true
            AppLanguage.ENGLISH -> false
            AppLanguage.SYSTEM -> {
                val sysLang = Locale.getDefault().language
                sysLang == "he" || sysLang == "iw"
            }
        }
    }

    fun isHebrew(context: Context): Boolean = isHebrew(load(context))

    fun layoutDirection(language: AppLanguage = _language.value): LayoutDirection =
        if (isHebrew(language)) LayoutDirection.Rtl else LayoutDirection.Ltr

    fun effectiveLocale(language: AppLanguage = _language.value): Locale =
        if (isHebrew(language)) Locale.forLanguageTag("he") else Locale.ENGLISH
}
