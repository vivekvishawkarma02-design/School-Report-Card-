package com.example.domain

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class IndianLanguageOption(
    val code: String,
    val nativeLabel: String,
    val englishName: String
)

enum class RegionalStringKey {
    DISPLAY_LANGUAGE_TITLE,
    DISPLAY_LANGUAGE_SUBTITLE,
    DASHBOARD_HOME,
    STUDENTS,
    ACADEMICS,
    FINANCE_OPS,
    MANAGE,
    ATTENDANCE,
    MARKS,
    FEES,
    SETTINGS,
    BEGINNER_GUIDE_TITLE,
    BEGINNER_GUIDE_SUBTITLE,
    BEGINNER_GUIDE_OPEN_BTN,
    STEP_1_SCHOOL_TITLE,
    STEP_1_SCHOOL_DESC,
    STEP_2_CLASSES_TITLE,
    STEP_2_CLASSES_DESC,
    STEP_3_FEES_TITLE,
    STEP_3_FEES_DESC,
    STEP_4_MARKS_TITLE,
    STEP_4_MARKS_DESC,
    STEP_5_DIARY_TITLE,
    STEP_5_DIARY_DESC
}

/**
 * Universal Indian Regional Language catalog with strict English (`en`) default and automatic fallback.
 * Pure Kotlin: keeps `values/strings.xml` and `values-en/strings.xml` exact parity cleanly.
 */
object RegionalLanguageRegistry {

    const val DEFAULT_CODE = "en"

    val supportedLanguages: List<IndianLanguageOption> = listOf(
        IndianLanguageOption("en", "English", "English (Default)"),
        IndianLanguageOption("hi", "हिंदी", "Hindi"),
        IndianLanguageOption("mr", "मराठी", "Marathi"),
        IndianLanguageOption("gu", "ગુજરાતી", "Gujarati"),
        IndianLanguageOption("bn", "বাংলা", "Bengali"),
        IndianLanguageOption("ta", "தமிழ்", "Tamil"),
        IndianLanguageOption("te", "తెలుగు", "Telugu"),
        IndianLanguageOption("kn", "ಕನ್ನಡ", "Kannada"),
        IndianLanguageOption("ml", "മലയാളം", "Malayalam"),
        IndianLanguageOption("pa", "ਪੰਜਾਬੀ", "Punjabi"),
        IndianLanguageOption("or", "ଓଡ଼ିଆ", "Odia"),
        IndianLanguageOption("as", "অসমীয়া", "Assamese"),
        IndianLanguageOption("ur", "اردو", "Urdu")
    )

    /** Top 7 languages shown in UI pickers: English + Hindi + top 5 regional Indian languages. */
    val featuredCodes: Set<String> = setOf("en", "hi", "bn", "mr", "te", "ta", "gu")
    val featuredLanguages: List<IndianLanguageOption> = listOf("en", "hi", "bn", "mr", "te", "ta", "gu")
        .mapNotNull { code -> supportedLanguages.find { it.code == code } }

    private val _activeLanguageCode = MutableStateFlow(DEFAULT_CODE)
    val activeLanguageCode: StateFlow<String> = _activeLanguageCode.asStateFlow()

    fun setActiveLanguageCode(code: String) {
        _activeLanguageCode.value = normalizeCode(code)
    }

    fun resetToDefaultForTest() {
        _activeLanguageCode.value = DEFAULT_CODE
    }

    fun normalizeCode(raw: String?): String {
        val cleaned = raw?.trim()?.lowercase(Locale.US).orEmpty()
        return if (supportedLanguages.any { it.code == cleaned }) cleaned else DEFAULT_CODE
    }

    fun optionFor(code: String?): IndianLanguageOption {
        val norm = normalizeCode(code)
        return supportedLanguages.first { it.code == norm }
    }

    fun resolve(
        key: RegionalStringKey,
        languageCode: String? = _activeLanguageCode.value
    ): String {
        val code = normalizeCode(languageCode)
        val table = translations[key] ?: emptyMap()
        return table[code] ?: table[DEFAULT_CODE] ?: ""
    }

    private val translations: Map<RegionalStringKey, Map<String, String>> = mapOf(
        RegionalStringKey.DISPLAY_LANGUAGE_TITLE to mapOf(
            "en" to "App Display Language",
            "hi" to "ऐप प्रदर्शन भाषा",
            "mr" to "अॅप प्रदर्शन भाषा",
            "gu" to "એપ પ્રદર્શન ભાષા",
            "bn" to "অ্যাপ প্রদর্শন ভাষা",
            "ta" to "பயன்பாட்டு காட்சி மொழி",
            "te" to "యాప్ ప్రదర్శన భాష",
            "kn" to "ಅಪ್ಲಿಕೇಶನ್ ಪ್ರದರ್ಶನ ಭಾಷೆ",
            "ml" to "ആപ്പ് പ്രദർശന ഭാഷ",
            "pa" to "ਐਪ ਡਿਸਪਲੇਅ ਭਾਸ਼ਾ",
            "or" to "ଆପ୍ ପ୍ରଦର୍ଶନ ଭାଷା",
            "as" to "এপ প্ৰদৰ্শন ভাষা",
            "ur" to "ایپ ڈسپلے زبان"
        ),
        RegionalStringKey.DISPLAY_LANGUAGE_SUBTITLE to mapOf(
            "en" to "English is default. Switch anytime in Settings without altering school data.",
            "hi" to "अंग्रेज़ी डिफ़ॉल्ट है। बिना स्कूल डेटा बदले सेटिंग्स से कभी भी भाषा बदलें।",
            "mr" to "इंग्रजी डीफॉल्ट आहे. शाळेचा डेटा न बदलता सेटिंग्जमधून भाषा बदला.",
            "gu" to "અંગ્રેજી ડિફોલ્ટ છે. શાળાનો ડેટા બદલ્યા વગર સેટિંગ્સમાંથી ભાષા બદલો.",
            "bn" to "ইংরেজি ডিফল্ট। স্কুলের ডেটা না বদলে সেটিংস থেকে ভাষা পরিবর্তন করুন।",
            "ta" to "ஆங்கிலம் இயல்புநிலை. பள்ளி தரவை மாற்றாமல் அமைப்புகளில் மொழியை மாற்றலாம்.",
            "te" to "ఇంగ్లీష్ డిఫాల్ట్. పాఠశాల డేటా మారకుండా సెట్టింగ్స్‌లో భాష మార్చండి.",
            "kn" to "ಇಂಗ್ಲಿಷ್ ಡೀಫಾಲ್ಟ್ ಆಗಿದೆ. ಶಾಲೆಯ ಡೇಟಾ ಬದಲಾಯಿಸದೆ ಸೆಟ್ಟಿಂಗ್‌ಗಳಲ್ಲಿ ಭಾಷೆ ಬದಲಿಸಿ.",
            "ml" to "ഇംഗ്ലീഷ് ഡിഫോൾട്ടാണ്. സ്കൂൾ ഡാറ്റ മാറാതെ ക്രമീകരണങ്ങളിൽ ഭാഷ മാറ്റാം.",
            "pa" to "ਅੰਗਰੇਜ਼ੀ ਡਿਫਾਲਟ ਹੈ। ਸਕੂਲ ਡੇਟਾ ਬਦਲੇ ਬਿਨਾਂ ਸੈਟਿੰਗਾਂ ਵਿੱਚ ਭਾਸ਼ਾ ਬਦਲੋ।",
            "or" to "ଇଂରାଜୀ ଡିଫଲ୍ଟ ଅଟେ। ବିଦ୍ୟାଳୟ ଡାଟା ନ ବଦଳାଇ ସେଟିଂସରୁ ଭାଷା ବଦଳାନ୍ତୁ।",
            "as" to "ইংৰাজী ডিফল্ট। বিদ্যালয়ৰ ডাটা সলনি নকৰাকৈ ছেটিংছৰ পৰা ভাষা সলাওক।",
            "ur" to "انگریزی ڈیفالٹ ہے۔ اسکول کا ڈیٹا بدلے بغیر سیٹنگز میں زبان تبدیل کریں۔"
        ),
        RegionalStringKey.DASHBOARD_HOME to mapOf(
            "en" to "Dashboard", "hi" to "डैशबोर्ड", "mr" to "डॅशबोर्ड", "gu" to "ડેશબોર્ડ",
            "bn" to "ড্যাশবোর্ড", "ta" to "முகப்பு", "te" to "డాష్‌బోర్డ్", "kn" to "ಡ್ಯಾಶ್‌ಬೋರ್ಡ್",
            "ml" to "ഡാഷ്ബോർഡ്", "pa" to "ਡੈਸ਼ਬੋਰਡ", "or" to "ଡ୍ୟାସବୋର୍ଡ", "as" to "ডেশ্বব’ৰ্ড", "ur" to "ڈیش بورڈ"
        ),
        RegionalStringKey.STUDENTS to mapOf(
            "en" to "Students", "hi" to "छात्र", "mr" to "विद्यार्थी", "gu" to "વિદ્યાર્થીઓ",
            "bn" to "শিক্ষার্থী", "ta" to "மாணவர்கள்", "te" to "విద్యార్థులు", "kn" to "ವಿದ್ಯಾರ್ಥಿಗಳು",
            "ml" to "വിദ്യാർത്ഥികൾ", "pa" to "ਵਿਦਿਆਰਥੀ", "or" to "ଛାତ୍ରଛାତ୍ରୀ", "as" to "শিক্ষাৰ্থী", "ur" to "طلبہ"
        ),
        RegionalStringKey.ACADEMICS to mapOf(
            "en" to "Academics", "hi" to "शैक्षणिक", "mr" to "शैक्षणिक", "gu" to "શૈક્ષણિક",
            "bn" to "শিক্ষাগত", "ta" to "கல்வி", "te" to "విద్య", "kn" to "ಶೈಕ್ಷಣಿಕ",
            "ml" to "അക്കാദമിക്", "pa" to "ਅਕਾਦਮਿਕ", "or" to "ଶିକ୍ଷାଗତ", "as" to "শৈক্ষিক", "ur" to "تعلیمی"
        ),
        RegionalStringKey.FINANCE_OPS to mapOf(
            "en" to "Finance", "hi" to "वित्त", "mr" to "वित्त", "gu" to "નાણાં",
            "bn" to "অর্থ", "ta" to "நிதி", "te" to "ఆర్థికం", "kn" to "ಹಣಕಾಸು",
            "ml" to "ധനകാര്യം", "pa" to "ਵਿੱਤ", "or" to "ଅର୍ଥ", "as" to "বিত্ত", "ur" to "مالیات"
        ),
        RegionalStringKey.MANAGE to mapOf(
            "en" to "Manage", "hi" to "प्रबंधन", "mr" to "व्यवस्थापन", "gu" to "વ્યવસ્થાપન",
            "bn" to "পরিচালনা", "ta" to "நிர்வாகம்", "te" to "నిర్వహణ", "kn" to "ನಿರ್ವಹಣೆ",
            "ml" to "മാനേജ്", "pa" to "ਪ੍ਰਬੰਧਨ", "or" to "ପରିଚାଳନା", "as" to "পৰিচালনা", "ur" to "انتظام"
        ),
        RegionalStringKey.ATTENDANCE to mapOf(
            "en" to "Attendance", "hi" to "उपस्थिति", "mr" to "उपस्थिती", "gu" to "હાજરી",
            "bn" to "উপস্থিতি", "ta" to "வருகை", "te" to "హాజరు", "kn" to "ಹಾಜರಾತಿ",
            "ml" to "ഹാജർ", "pa" to "ਹਾਜ਼ਰੀ", "or" to "ଉପସ୍ଥାନ", "as" to "উপস্থিতি", "ur" to "حاضری"
        ),
        RegionalStringKey.MARKS to mapOf(
            "en" to "Marks", "hi" to "अंक", "mr" to "गुण", "gu" to "ગુણ",
            "bn" to "নম্বর", "ta" to "மதிப்பெண்கள்", "te" to "మార్కులు", "kn" to "ಅಂಕಗಳು",
            "ml" to "മാർക്കുകൾ", "pa" to "ਅੰਕ", "or" to "ନମ୍ବର", "as" to "নম্বৰ", "ur" to "نمبر"
        ),
        RegionalStringKey.FEES to mapOf(
            "en" to "Fees", "hi" to "शुल्क", "mr" to "शुल्क", "gu" to "ફી",
            "bn" to "ফি", "ta" to "கட்டணம்", "te" to "ఫీజులు", "kn" to "ಶುಲ್ಕ",
            "ml" to "ഫീസ്", "pa" to "ਫੀਸ", "or" to "ଫିସ୍", "as" to "মাচুল", "ur" to "فیس"
        ),
        RegionalStringKey.SETTINGS to mapOf(
            "en" to "Settings", "hi" to "सेटिंग्स", "mr" to "सेटिंग्ज", "gu" to "સેટિંગ્સ",
            "bn" to "সেটিংস", "ta" to "அமைப்புகள்", "te" to "సెట్టింగ్స్", "kn" to "ಸೆಟ್ಟಿಂಗ್‌ಗಳು",
            "ml" to "ക്രമീകരണങ്ങൾ", "pa" to "ਸੈਟਿੰਗਾਂ", "or" to "ସେଟିଂସ୍", "as" to "ছেটিংছ", "ur" to "سیٹنگز"
        ),
        RegionalStringKey.BEGINNER_GUIDE_TITLE to mapOf(
            "en" to "Interactive Beginner Guide",
            "hi" to "शुरुआती उपयोगकर्ता मार्गदर्शिका",
            "mr" to "नवीन वापरकर्ता मार्गदर्शक",
            "gu" to "શરૂઆતની માર્ગદર્શિકા",
            "bn" to "সহজ ব্যবহার নির্দেশিকা",
            "ta" to "தொடக்க பயனர் வழிகாட்டி",
            "te" to "ప్రారంభ వినియోగదారు మార్గదర్శి"
        ),
        RegionalStringKey.BEGINNER_GUIDE_SUBTITLE to mapOf(
            "en" to "Step-by-step quick walkthrough so new staff can operate every module effortlessly.",
            "hi" to "आसान चरण-दर-चरण गाइड ताकि कोई भी नया उपयोगकर्ता ऐप को बिना झिझक चला सके।",
            "mr" to "सोपी पायरी-पायरी माहिती ज्यामुळे नवीन कर्मचारी सहज वापर करू शकतील."
        ),
        RegionalStringKey.BEGINNER_GUIDE_OPEN_BTN to mapOf(
            "en" to "Open Step-by-Step Guide",
            "hi" to "सरल गाइड खोलें",
            "mr" to "मार्गदर्शक उघडा",
            "gu" to "માર્ગદર્શિકા ખોલો",
            "bn" to "নির্দেশিকা খুলুন",
            "ta" to "வழிகாட்டியைத் திறக்கவும்",
            "te" to "మార్గదర్శిని తెరవండి",
            "kn" to "ಮಾರ್ಗದರ್ಶಿ ತೆರೆಯಿರಿ",
            "ml" to "ഗൈഡ് തുറക്കുക",
            "pa" to "ਗਾਈਡ ਖੋਲ੍ਹੋ",
            "or" to "ମାର୍ଗଦର୍ଶିକା ଖୋଲନ୍ତୁ",
            "as" to "নিৰ্দেশিকা খোলক",
            "ur" to "رہنما کھولیں"
        ),
        RegionalStringKey.STEP_1_SCHOOL_TITLE to mapOf(
            "en" to "1. School Profile & Logo",
            "hi" to "1. विद्यालय प्रोफ़ाइल व लोगो"
        ),
        RegionalStringKey.STEP_1_SCHOOL_DESC to mapOf(
            "en" to "Set school name, address, session dates, and logo once — all PDF slips and cards adapt automatically.",
            "hi" to "विद्यालय का नाम, पता, सत्र और लोगो एक बार सेट करें — सभी PDF पर्ची व रिपोर्ट कार्ड स्वतः तैयार होंगे।"
        ),
        RegionalStringKey.STEP_2_CLASSES_TITLE to mapOf(
            "en" to "2. Classes & Student Roster",
            "hi" to "2. कक्षाएँ व छात्र सूची"
        ),
        RegionalStringKey.STEP_2_CLASSES_DESC to mapOf(
            "en" to "Add classes, sections, and students individually or import via CSV in one tap.",
            "hi" to "कक्षा-सेक्शन बनाएँ और छात्र जोड़ें या CSV द्वारा एक साथ आयात करें।"
        ),
        RegionalStringKey.STEP_3_FEES_TITLE to mapOf(
            "en" to "3. Fee Rules & Offline Receipts",
            "hi" to "3. शुल्क संरचना व रसीदें"
        ),
        RegionalStringKey.STEP_3_FEES_DESC to mapOf(
            "en" to "Define monthly/term fee heads, collect dues cleanly, and generate printable receipts or info-only QR slips.",
            "hi" to "मासिक शुल्क मद तय करें, बकाया देखें और तुरंत प्रिंट योग्य रसीद या मांग पर्ची बनाएँ।"
        ),
        RegionalStringKey.STEP_4_MARKS_TITLE to mapOf(
            "en" to "4. Marks Entry & Report Cards",
            "hi" to "4. अंक प्रविष्टि व रिपोर्ट कार्ड"
        ),
        RegionalStringKey.STEP_4_MARKS_DESC to mapOf(
            "en" to "Enter marks by Class Grid or One Student view offline-first, then print UT slips or Annual Report Cards.",
            "hi" to "ऑफ़लाइन-प्रथम कक्षा ग्रिड या एक-छात्र मोड में अंक भरें और A4 रिपोर्ट कार्ड व मार्कशीट रजिस्टर जारी करें।"
        ),
        RegionalStringKey.STEP_5_DIARY_TITLE to mapOf(
            "en" to "5. Parent Links, Diary & Transport",
            "hi" to "5. अभिभावक लिंक, डायरी व ट्रांसपोर्ट"
        ),
        RegionalStringKey.STEP_5_DIARY_DESC to mapOf(
            "en" to "Share daily class diary homework, official circulars, and safe Parent/Driver access codes when online.",
            "hi" to "ऑनलाइन होने पर दैनिक गृहकार्य डायरी, सूचना परिपत्र तथा सुरक्षित अभिभावक/ड्राइवर कोड साझा करें।"
        )
    )
}
