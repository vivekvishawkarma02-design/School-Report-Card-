package com.example.domain.i18n

/**
 * 11-regional-language translations (mr, gu, bn, ta, te, kn, ml, pa, or, as, ur)
 * for 15 dynamic enum keys caught live on Android 16 Robo #16 (gu_IN, 103 PNGs):
 * Messenger call modes (40.png), AI Paper Studio exam modules (45.png), and
 * Circular quick-template chips (60.png).
 */
internal object SuiteRobo16Translations {

    private val byEn: Map<String, Map<String, String>> = mapOf(
        // === MessengerSuiteCallMode (40.png) ===
        "Video Call" to mapOf("mr" to "व्हिडिओ कॉल", "gu" to "વીડિયો કૉલ", "bn" to "ভিডিও কল", "ta" to "வீடியோ அழைப்பு", "te" to "వీడియో కాల్", "kn" to "ವೀಡಿಯೊ ಕರೆ", "ml" to "വീഡിയോ കോൾ", "pa" to "ਵੀਡੀਓ ਕਾਲ", "or" to "ଭିଡିଓ କଲ୍", "as" to "ভিডিঅ' কল", "ur" to "ویڈیو کال"),
        "Live Class" to mapOf("mr" to "थेट वर्ग", "gu" to "લાઇવ ક્લાસ", "bn" to "লাইভ ক্লাস", "ta" to "நேரலை வகுப்பு", "te" to "లైవ్ క్లాస్", "kn" to "ಲೈವ್ ತರಗತಿ", "ml" to "ലൈവ് ക്ലാസ്", "pa" to "ਲਾਈਵ ਕਲਾਸ", "or" to "ଲାଇଭ୍ କ୍ଲାସ୍", "as" to "লাইভ শ্ৰেণী", "ur" to "لائیو کلاس"),

        // === CircularTemplate chips (60.png) ===
        "PTM" to mapOf("mr" to "पालक बैठक", "gu" to "વાલી બેઠક", "bn" to "অভিভাবক সভা", "ta" to "பெற்றோர் கூட்டம்", "te" to "పేరెంట్స్ మీటింగ్", "kn" to "ಪೋಷಕರ ಸಭೆ", "ml" to "രക്ഷാകർതൃ യോഗം", "pa" to "ਮਾਪੇ ਮੀਟਿੰਗ", "or" to "ଅଭିଭାବକ ବୈଠକ", "as" to "অভিভাৱক সভা", "ur" to "والدین میٹنگ"),
        "Exam Dates" to mapOf("mr" to "परीक्षा तारखा", "gu" to "પરીક્ષા તારીખ", "bn" to "পরীক্ষার তারিখ", "ta" to "தேர்வுத் தேதி", "te" to "పరీక్ష తేదీలు", "kn" to "ಪರೀಕ್ಷೆ ದಿನಾಂಕ", "ml" to "പരീക്ഷാ തീയതി", "pa" to "ਪ੍ਰੀਖਿਆ ਮਿਤੀਆਂ", "or" to "ପରୀକ୍ଷା ତାରିଖ", "as" to "পৰীক্ষাৰ তাৰিখ", "ur" to "امتحانی تاریخیں"),
        "Fee Reminder" to mapOf("mr" to "शुल्क स्मरण", "gu" to "ફી સ્મરણ", "bn" to "ফি স্মারক", "ta" to "கட்டண நினைவூட்டல்", "te" to "ఫీజు గుర్తింపు", "kn" to "ಶುಲ್ಕ ಜ್ಞಾಪನೆ", "ml" to "ഫീസ് ഓർമ്മപ്പെടുത്തൽ", "pa" to "ਫੀਸ ਯਾਦ-ਦਹਾਨੀ", "or" to "ଫିସ୍ ସ୍ମାରକ", "as" to "মাচুল সোঁৱৰণী", "ur" to "فیس یاد دہانی"),
        "Bus Timing" to mapOf("mr" to "बस वेळ", "gu" to "બસ સમય", "bn" to "বাসের সময়", "ta" to "பேருந்து நேரம்", "te" to "బస్సు సమయం", "kn" to "ಬಸ್ ಸಮಯ", "ml" to "ബസ് സമയം", "pa" to "ਬੱਸ ਸਮਾਂ", "or" to "ବସ୍ ସମୟ", "as" to "বাছৰ সময়", "ur" to "بس کا وقت"),
        "Online Class" to mapOf("mr" to "ऑनलाइन वर्ग", "gu" to "ઓનલાઇન ક્લાસ", "bn" to "অনলাইন ক্লাস", "ta" to "ஆன்லைன் வகுப்பு", "te" to "ఆన్‌లైన్ క్లాస్", "kn" to "ಆನ್‌ಲೈನ್ ತರಗತಿ", "ml" to "ഓൺലൈൻ ക്ലാസ്", "pa" to "ਆਨਲਾਈਨ ਕਲਾਸ", "or" to "ଅନଲାଇନ୍ କ୍ଲାସ୍", "as" to "অনলাইন শ্ৰেণী", "ur" to "آن لائن کلاس"),

        // === AI Paper Studio Exam Modules (45.png) ===
        "Unit Test I" to mapOf("mr" to "घटक चाचणी I", "gu" to "એકમ કસોટી I", "bn" to "ইউনিট টেস্ট I", "ta" to "அலகுத் தேர்வு I", "te" to "యూనిట్ టెస్ట్ I", "kn" to "ಘಟಕ ಪರೀಕ್ಷೆ I", "ml" to "യൂണിറ്റ് ടെസ്റ്റ് I", "pa" to "ਯੂਨਿਟ ਟੈਸਟ I", "or" to "ୟୁନିଟ୍ ଟେଷ୍ଟ I", "as" to "ইউনিট টেষ্ট I", "ur" to "یونٹ ٹیسٹ I"),
        "Unit Test II" to mapOf("mr" to "घटक चाचणी II", "gu" to "એકમ કસોટી II", "bn" to "ইউনিট টেস্ট II", "ta" to "அலகுத் தேர்வு II", "te" to "యూనిట్ టెస్ట్ II", "kn" to "ಘಟಕ ಪರೀಕ್ಷೆ II", "ml" to "യൂണിറ്റ് ടെസ്റ്റ് II", "pa" to "ਯੂਨਿਟ ਟੈਸਟ II", "or" to "ୟୁନିଟ୍ ଟେଷ୍ଟ II", "as" to "ইউনিট টেষ্ট II", "ur" to "یونٹ ٹیسٹ II"),
        "Unit Test III" to mapOf("mr" to "घटक चाचणी III", "gu" to "એકમ કસોટી III", "bn" to "ইউনিট টেস্ট III", "ta" to "அலகுத் தேர்வு III", "te" to "యూనిట్ టెస్ట్ III", "kn" to "ಘಟಕ ಪರೀಕ್ಷೆ III", "ml" to "യൂണിറ്റ് ടെസ്റ്റ് III", "pa" to "ਯੂਨਿਟ ਟੈਸਟ III", "or" to "ୟୁନିଟ୍ ଟେଷ୍ଟ III", "as" to "ইউনিট টেষ্ট III", "ur" to "یونٹ ٹیسٹ III"),
        "Half-Yearly Exam" to mapOf("mr" to "सहामाही परीक्षा", "gu" to "અર્ધવાર્ષિક પરીક્ષા", "bn" to "অর্ধবার্ষিক পরীক্ষা", "ta" to "அரையாண்டு தேர்வு", "te" to "అర్ధవార్షిక పరీక్ష", "kn" to "ಅರ್ಧವಾರ್ಷಿಕ ಪರೀಕ್ಷೆ", "ml" to "അർദ്ധവാർഷിക പരീക്ഷ", "pa" to "ਛਿਮਾਹੀ ਪ੍ਰੀਖਿਆ", "or" to "ଅର୍ଦ୍ଧବାର୍ଷିକ ପରୀକ୍ଷା", "as" to "অৰ্ধবাৰ্ষিক পৰীক্ষা", "ur" to "ششماہی امتحان"),
        "Pre-Board Exam" to mapOf("mr" to "पूर्व-बोर्ड परीक्षा", "gu" to "પ્રી-બોર્ડ પરીક્ષા", "bn" to "প্রাক-বোর্ড পরীক্ষা", "ta" to "முன்-பொதுத் தேர்வு", "te" to "ప్రీ-బోర్డ్ పరీక్ష", "kn" to "ಪೂರ್ವ-ಬೋರ್ಡ್ ಪರೀಕ್ಷೆ", "ml" to "പ്രീ-ബോർഡ് പരീക്ഷ", "pa" to "ਪ੍ਰੀ-ਬੋਰਡ ਪ੍ਰੀਖਿਆ", "or" to "ପ୍ରି-ବୋର୍ଡ ପରୀକ୍ଷା", "as" to "প্ৰাক-ব'ৰ্ড পৰীক্ষা", "ur" to "پری بورڈ امتحان"),
        "Annual Exam" to mapOf("mr" to "वार्षिक परीक्षा", "gu" to "વાર્ષિક પરીક્ષા", "bn" to "বার্ষিক পরীক্ষা", "ta" to "ஆண்டுத் தேர்வு", "te" to "వార్షిక పరీక్ష", "kn" to "ವಾರ್ಷಿಕ ಪರೀಕ್ಷೆ", "ml" to "വാർഷിക പരീക്ഷ", "pa" to "ਸਾਲਾਨਾ ਪ੍ਰੀਖਿਆ", "or" to "ବାର୍ଷିକ ପରୀକ୍ଷା", "as" to "বাৰ্ষিক পৰীক্ষা", "ur" to "سالانہ امتحان"),
        "Practice / Revision Test" to mapOf("mr" to "सराव / उजळणी चाचणी", "gu" to "મહાવરો / પુનરાવર્તન કસોટી", "bn" to "অনুশীলন / রিভিশন টেস্ট", "ta" to "பயிற்சி / திருப்புதல் தேர்வு", "te" to "సాధన / రివిజన్ పరీక్ష", "kn" to "ಅಭ್ಯಾಸ / ಪುನರಾವರ್ತನೆ ಪರೀಕ್ಷೆ", "ml" to "പരിശീലന / റിവിഷൻ പരീക്ഷ", "pa" to "ਅਭਿਆਸ / ਦੁਹਰਾਈ ਟੈਸਟ", "or" to "ଅଭ୍ୟାସ / ପୁନରାବୃତ୍ତି ଟେଷ୍ଟ", "as" to "অনুশীলন / পুনৰীক্ষণ টেষ্ট", "ur" to "مشق / دہرائی ٹیسٹ"),
        "Coaching Batch Test" to mapOf("mr" to "कोचिंग बॅच चाचणी", "gu" to "કોચિંગ બેચ કસોટી", "bn" to "কোচিং ব্যাচ টেস্ট", "ta" to "பயிற்சி தொகுதித் தேர்வு", "te" to "కోచింగ్ బ్యాచ్ పరీక్ష", "kn" to "ಕೋಚಿಂಗ್ ಬ್ಯಾಚ್ ಪರೀಕ್ಷೆ", "ml" to "കോച്ചിംഗ് ബാച്ച് പരീക്ഷ", "pa" to "ਕੋਚਿੰਗ ਬੈਚ ਟੈਸਟ", "or" to "କୋଚିଂ ବ୍ୟାଚ୍ ଟେଷ୍ଟ", "as" to "কোচিং বেচ টেষ্ট", "ur" to "کوچنگ بیچ ٹیسٹ")
    )

    fun lookup(code: String, english: String): String? = byEn[english]?.get(code)
}
