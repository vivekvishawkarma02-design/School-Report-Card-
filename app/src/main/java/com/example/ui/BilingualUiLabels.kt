package com.example.ui

import com.example.data.cloud.RegionalLanguageFlags
import com.example.domain.RegionalLanguageRegistry
import com.example.domain.RegionalStringKey

/**
 * Hindi-friendly label helper.
 * When [isHindi] is true, shows crisp Hindi-first label (with familiar English term where helpful);
 * when false, shows clean English label.
 */
internal fun p10Label(isHindi: Boolean, hindi: String, english: String): String =
    if (isHindi) hindi else english

/**
 * Resolves supported Indian regional language label when `regional_languages_enabled` flag is active,
 * falling back seamlessly to [p10Label] otherwise (with English as strict default).
 */
internal fun regionalLabel(
    key: RegionalStringKey,
    isHindi: Boolean,
    fallbackHindi: String,
    fallbackEnglish: String,
    languageCode: String = RegionalLanguageRegistry.activeLanguageCode.value
): String {
    if (!RegionalLanguageFlags.isRegionalLanguagesEnabled()) {
        return p10Label(isHindi, fallbackHindi, fallbackEnglish)
    }
    val code = RegionalLanguageRegistry.normalizeCode(languageCode)
    return if (code == RegionalLanguageRegistry.DEFAULT_CODE && isHindi) {
        fallbackHindi
    } else if (code == RegionalLanguageRegistry.DEFAULT_CODE) {
        fallbackEnglish
    } else {
        RegionalLanguageRegistry.resolve(key, code).ifBlank { p10Label(isHindi, fallbackHindi, fallbackEnglish) }
    }
}

fun standardLanguageToggleLabel(isHindi: Boolean): String =
    if (isHindi) "हिं / EN" else "EN / हिं"
