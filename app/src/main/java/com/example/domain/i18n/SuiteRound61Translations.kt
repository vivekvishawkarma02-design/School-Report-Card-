package com.example.domain.i18n

/**
 * 11-regional-language translations (mr, gu, bn, ta, te, kn, ml, pa, or, as, ur)
 * for the final 3 raw UI labels in TransportVehiclesTab.kt.
 */
internal object SuiteRound61Translations {

    private val byEn: Map<String, Map<String, String>> = mapOf(
        "Owner Approved: {0}" to mapOf("mr" to "मालकाने मंजूर केले: {0}", "gu" to "માલિકે મંજૂર કર્યું: {0}", "bn" to "মালিক অনুমোদিত: {0}", "ta" to "உரிமையாளர் ஒப்புதல்: {0}", "te" to "యజమాని ఆమోదం: {0}", "kn" to "ಮಾಲೀಕರ ಅನುಮೋದನೆ: {0}", "ml" to "ഉടമ അംഗീകരിച്ചത്: {0}", "pa" to "ਮਾਲਕ ਵੱਲੋਂ ਮਨਜ਼ੂਰ: {0}", "or" to "ମାଲିକଙ୍କ ଅନୁମୋଦନ: {0}", "as" to "মালিকৰ অনুমোদন: {0}", "ur" to "مالک سے منظور شدہ: {0}"),
        "Bill Photo ({0})" to mapOf("mr" to "बिल फोटो ({0})", "gu" to "બિલ ફોટો ({0})", "bn" to "বিলের ছবি ({0})", "ta" to "பில் புகைப்படம் ({0})", "te" to "బిల్ ఫోటో ({0})", "kn" to "ಬಿಲ್ ಫೋಟೋ ({0})", "ml" to "ബിൽ ഫോട്ടോ ({0})", "pa" to "ਬਿੱਲ ਫ਼ੋਟੋ ({0})", "or" to "ବିଲ୍ ଫଟୋ ({0})", "as" to "বিলৰ ফটো ({0})", "ur" to "بل کی تصویر ({0})"),
        "{0}d ago" to mapOf("mr" to "{0} दिवसांपूर्वी", "gu" to "{0} દિવસ પહેલાં", "bn" to "{0} দিন আগে", "ta" to "{0} நா. முன்", "te" to "{0} రోజుల క్రితం", "kn" to "{0} ದಿನ ಹಿಂದೆ", "ml" to "{0} ദിവസം മുമ്പ്", "pa" to "{0} ਦਿਨ ਪਹਿਲਾਂ", "or" to "{0} ଦିନ ପୂର୍ବେ", "as" to "{0} দিন আগতে", "ur" to "{0} دن پہلے")
    )

    fun lookup(code: String, english: String): String? = byEn[english]?.get(code)
}
