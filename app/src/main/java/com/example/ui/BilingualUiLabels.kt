package com.example.ui

import com.example.domain.PaymentMode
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

internal fun localizePaymentMode(mode: PaymentMode, isHindi: Boolean): String = when (mode) {
    PaymentMode.CASH -> p10Label(isHindi, "नकद", "Cash")
    PaymentMode.UPI -> "UPI"
    PaymentMode.CHEQUE -> p10Label(isHindi, "चेक", "Cheque")
    PaymentMode.OTHER -> p10Label(isHindi, "अन्य", "Other")
}

internal fun localizeCashBookCategory(category: String, isHindi: Boolean): String =
    when (category.trim().lowercase()) {
        "electricity" -> p10Label(isHindi, "बिजली", category)
        "stationery" -> p10Label(isHindi, "स्टेशनरी", category)
        "repairs" -> p10Label(isHindi, "मरम्मत", category)
        "salary" -> p10Label(isHindi, "वेतन", category)
        "transport fuel" -> p10Label(isHindi, "वाहन ईंधन", category)
        "maintenance" -> p10Label(isHindi, "रखरखाव", category)
        "refreshments" -> p10Label(isHindi, "जलपान", category)
        "other" -> p10Label(isHindi, "अन्य", category)
        "donation" -> p10Label(isHindi, "दान", category)
        "admission form sale" -> p10Label(isHindi, "प्रवेश फ़ॉर्म बिक्री", category)
        "book/uniform misc" -> p10Label(isHindi, "पुस्तक/वर्दी अन्य", category)
        "hall/rent" -> p10Label(isHindi, "हॉल/किराया", category)
        "other income" -> p10Label(isHindi, "अन्य आय", category)
        else -> category
    }

internal fun localizeDefaultGroupName(name: String, isHindi: Boolean): String =
    when (name.trim().lowercase()) {
        "foundation track (8-10)" -> p10Label(isHindi, "फ़ाउंडेशन ट्रैक (8-10)", name)
        "engineering / jee batches" -> p10Label(isHindi, "इंजीनियरिंग व जेईई बैच", name)
        "medical / neet batches" -> p10Label(isHindi, "मेडिकल व नीट बैच", name)
        "competitive & test series" -> p10Label(isHindi, "प्रतियोगी व टेस्ट सीरीज़", name)
        "junior academic wing (6-8)" -> p10Label(isHindi, "जूनियर एकेडमिक विंग (6-8)", name)
        "senior academic wing (9-12)" -> p10Label(isHindi, "सीनियर एकेडमिक विंग (9-12)", name)
        "skill & practical labs" -> p10Label(isHindi, "कौशल व प्रैक्टिकल लैब", name)
        else -> name
    }
