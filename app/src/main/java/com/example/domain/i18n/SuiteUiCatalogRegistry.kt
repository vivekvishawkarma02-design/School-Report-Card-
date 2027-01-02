package com.example.domain.i18n

/**
 * Runtime 13-language translation lookup registry for Main App UI labels and templates.
 * Generated language shards populate [registerLanguagePack] via lazy first-access initialization
 * so cold startup pays zero cost when English or Hindi is selected.
 */
object SuiteUiCatalogRegistry {

    private val enHiToOther = HashMap<String, MutableMap<String, String>>(16)
    private val enOnlyToOther = HashMap<String, MutableMap<String, String>>(16)
    private val loadedLangs = HashSet<String>(16)

    @Synchronized
    private fun ensureLoaded(langCode: String) {
        if (langCode in loadedLangs) return
        loadedLangs.add(langCode)
        val packs = loadGeneratedSuiteLangPacks(langCode)
        val pairMap = enHiToOther.getOrPut(langCode) { HashMap(4096) }
        val enMap = enOnlyToOther.getOrPut(langCode) { HashMap(4096) }
        for (pack in packs) {
            for ((keyPair, translated) in pack) {
                if (translated.isBlank()) continue
                pairMap[keyPair] = translated
                val sep = keyPair.indexOf("|||")
                if (sep > 0) {
                    val en = keyPair.substring(0, sep)
                    enMap.putIfAbsent(en, translated)
                }
            }
        }
    }

    fun translate(langCode: String, hindi: String, english: String): String {
        val code = com.example.domain.RegionalLanguageRegistry.normalizeCode(langCode)
        if (code == "en") return english
        if (code == "hi") return hindi
        SuiteCoreChromeTranslations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteModulesTranslations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteModulesTranslationsPart2.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteRobo10Translations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteNavigationHubTranslations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteErpTranslations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteSchoolsAndFeesTranslations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuitePrivacyTranslations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteMembersAndSettingsTranslations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteConsentAndFeesDialogTranslations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteCloudTimetableRenameTranslations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteRobo11Translations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteLeavesErasureSettingsTranslations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteMembersSettingsOrgFeeTranslations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteRobo12Translations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteTimetableAndAdsTranslations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteTeachersLeavingIdPrivacyTranslations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteSalaryCoScholDeskSettingsTranslations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteStockPromoLibSignTranslations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteRound39Translations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteRobo13AndTabsTranslations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteTemplatesRound41Translations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteTemplatesRound42Translations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteTemplatesRound43Translations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteTemplatesRound44Translations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteTemplatesRound45Translations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteTemplatesRound46Translations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteTemplatesRound47Translations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteTemplatesRound48Translations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteVmRound49Translations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteVmRound50Translations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteVmRound51Translations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteVmRound52Translations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteVmRound53Translations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteVmRound54Translations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteVmRound55Translations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteVmRound56Translations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteVmRound57Translations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteVmRound58Translations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteVmRound59Translations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteRound60Translations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteRound61Translations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteDomainEnumsRound62Translations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteDomainTemplatesRound63Translations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteRobo16Translations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteMessengerRound68Translations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteMeetingRound71Translations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteRound72Translations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        SuiteRound74Translations.lookup(code, english)?.let { if (it.isNotBlank()) return it }
        ensureLoaded(code)
        val pairKey = "$english|||$hindi"
        enHiToOther[code]?.get(pairKey)?.let { if (it.isNotBlank()) return it }
        enOnlyToOther[code]?.get(english)?.let { if (it.isNotBlank()) return it }
        return english
    }

    fun format(langCode: String, hindiTemplate: String, englishTemplate: String, vararg args: Any?): String {
        var resolved = translate(langCode, hindiTemplate, englishTemplate)
        for (i in args.indices) {
            resolved = resolved.replace("{$i}", args[i]?.toString().orEmpty())
        }
        return resolved
    }
}

fun suiteUiStr(isHindi: Boolean, hindi: String, english: String): String {
    val active = com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value
    return when {
        active == com.example.domain.RegionalLanguageRegistry.DEFAULT_CODE -> if (isHindi) hindi else english
        active == "hi" -> hindi
        else -> SuiteUiCatalogRegistry.translate(active, hindi, english)
    }
}

fun suiteUiFmt(isHindi: Boolean, hindiTpl: String, englishTpl: String, vararg args: Any?): String {
    val active = com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value
    return when {
        active == com.example.domain.RegionalLanguageRegistry.DEFAULT_CODE -> {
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
