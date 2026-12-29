package com.example.ui

import com.example.domain.RegionalLanguageRegistry
import com.example.domain.RegionalStringKey
import com.example.domain.i18n.SuiteUiCatalogRegistry

/**
 * Runtime 13-language label helper.
 * When active language code is default (`"en"`), honors [isHindi] so unit tests work identically;
 * when switched in Settings to `"hi"` or any of the 11 other Indian languages, translates dynamically.
 */
internal fun p10Label(isHindi: Boolean, hindi: String, english: String): String {
    val active = RegionalLanguageRegistry.activeLanguageCode.value
    return when {
        active == RegionalLanguageRegistry.DEFAULT_CODE -> if (isHindi) hindi else english
        active == "hi" -> hindi
        else -> SuiteUiCatalogRegistry.translate(active, hindi, english)
    }
}

internal fun p10Fmt(isHindi: Boolean, hindiTpl: String, englishTpl: String, vararg args: Any?): String {
    val active = RegionalLanguageRegistry.activeLanguageCode.value
    return when {
        active == RegionalLanguageRegistry.DEFAULT_CODE -> {
            var res = if (isHindi) hindiTpl else englishTpl
            for (i in args.indices) res = res.replace("{$i}", args[i]?.toString().orEmpty())
            res
        }
        active == "hi" -> {
            var res = hindiTpl
            for (i in args.indices) res = res.replace("{$i}", args[i]?.toString().orEmpty())
            res
        }
        else -> SuiteUiCatalogRegistry.format(active, hindiTpl, englishTpl, *args)
    }
}

/**
 * Resolves all 13 Indian regional languages consistently using [RegionalLanguageRegistry]
 * and [SuiteUiCatalogRegistry].
 */
internal fun regionalLabel(
    key: RegionalStringKey,
    isHindi: Boolean,
    fallbackHindi: String,
    fallbackEnglish: String,
    languageCode: String = RegionalLanguageRegistry.activeLanguageCode.value
): String {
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
