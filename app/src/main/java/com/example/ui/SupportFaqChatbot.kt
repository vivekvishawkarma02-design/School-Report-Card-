package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.RegionalLanguageRegistry
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassTextField
import com.example.ui.theme.AppTheme
import com.example.ui.theme.shapeForArchitecture

data class SupportChatFaqItem(
    val id: String,
    val keywords: List<String>,
    val questionByLang: Map<String, String>,
    val answerByLang: Map<String, String>
)

data class SupportChatMessage(
    val id: Int,
    val isUser: Boolean,
    val text: String
)

object SupportFaqChatbotEngine {

    private fun localized(map: Map<String, String>, langCode: String, isHindi: Boolean): String {
        val code = RegionalLanguageRegistry.normalizeCode(langCode)
        if (code == "en" && isHindi) return map["hi"] ?: map["en"].orEmpty()
        return map[code] ?: map["en"].orEmpty()
    }

    val faqs: List<SupportChatFaqItem> = listOf(
        SupportChatFaqItem(
            id = "mode",
            keywords = listOf("school", "coaching", "mode", "batch", "स्कूल", "कोचिंग", "बैच", "मोड", "শ্রেণী", "பள்ளி", "పాఠశాల", "ಶಾಲೆ", "സ്കൂൾ", "ਸਕੂਲ", "ସ୍କୁଲ", "বিদ্যালয়", "اسکول"),
            questionByLang = mapOf(
                "en" to "School or Coaching mode?",
                "hi" to "स्कूल या कोचिंग मोड?",
                "mr" to "शाळा किंवा कोचिंग मोड?",
                "gu" to "શાળા કે કોચिंग મોડ?",
                "bn" to "স্কুল না কোচিং মোড?",
                "ta" to "பள்ளி அல்லது கோச்சிங் முறை?",
                "te" to "పాఠశాల లేదా కోచింగ్ మోడ్?",
                "kn" to "ಶಾಲೆ ಅಥವಾ ಕೋಚಿಂಗ್ ಮೋಡ್?",
                "ml" to "സ്കൂൾ അല്ലെങ്കിൽ കോച്ചിംഗ് മോഡ്?",
                "pa" to "ਸਕੂਲ ਜਾਂ ਕੋਚਿੰਗ ਮੋਡ?",
                "or" to "ସ୍କୁଲ କିମ୍ବା କୋଚିଂ ମୋଡ୍?",
                "as" to "বিদ্যালয় নে কোচিং ম'ড?",
                "ur" to "اسکول یا کوچنگ موڈ؟"
            ),
            answerByLang = mapOf(
                "en" to "Your organisation mode (School K-12, Academic Institute, or Coaching Centre) syncs automatically from Organisation Setup and updates classes/batches across all 3 apps.",
                "hi" to "आपका संस्थान मोड (स्कूल, एकेडमिक या कोचिंग सेंटर) संगठन सेटअप से अपने आप सिंक होता है और तीनों ऐप्स की कक्षाएँ/बैच बदलता है।",
                "mr" to "तुमचा संस्थेचा मोड (शाळा, शैक्षणिक संस्था किंवा कोचिंग) सेटअपमधून आपोआप सिंक होतो आणि तिन्ही अ‍ॅप्समध्ये वर्ग/बॅच अपडेट करतो.",
                "gu" to "તમારી સંસ્થાનો મોડ (શાળા, એકેડેમિક કે કોચિંગ) સેટઅપમાંથી આપમેળે સિંક થાય છે અને ત્રણેય એપમાં ધોરણ/બેચ બદલે છે.",
                "bn" to "আপনার প্রতিষ্ঠানের মোড (স্কুল, একাডেমিক বা কোচিং) সেটআপ থেকে স্বয়ংক্রিয়ভাবে সিঙ্ক হয় এবং তিনটি অ্যাপেই ক্লাস/ব্যাচ আপডেট করে।",
                "ta" to "உங்கள் நிறுவன முறை (பள்ளி, அகாடமிக் அல்லது கோச்சிங்) அமைப்பிலிருந்து தானாக ஒத்திசைந்து 3 செயலிகளிலும் வகுப்புகள்/பேட்ச்களை மாற்றும்.",
                "te" to "మీ సంస్థ మోడ్ (పాఠశాల, అకాడమిక్ లేదా కోచింగ్) సెటప్ నుండి ఆటోమేటిక్‌గా సింక్ అయి 3 యాప్‌లలో తరగతులు/బ్యాచ్‌లను అప్‌డేట్ చేస్తుంది.",
                "kn" to "ನಿಮ್ಮ ಸಂಸ್ಥೆಯ ಮೋಡ್ (ಶಾಲೆ, ಅಕಾಡೆಮಿಕ್ ಅಥವಾ ಕೋಚಿಂಗ್) ಸೆಟಪ್‌ನಿಂದ ಸ್ವಯಂಚಾಲಿತವಾಗಿ ಸಿಂಕ್ ಆಗಿ 3 ಆ್ಯಪ್‌ಗಳಲ್ಲಿ ತರಗತಿ/ಬ್ಯಾಚ್‌ಗಳನ್ನು ಬದಲಾಯಿಸುತ್ತದೆ.",
                "ml" to "നിങ്ങളുടെ സ്ഥാപന മോഡ് (സ്കൂൾ, അക്കാദമിക് അല്ലെങ്കിൽ കോച്ചിംഗ്) സെറ്റപ്പിൽ നിന്ന് സ്വയം സിങ്ക് ആയി 3 ആപ്പുകളിലും ക്ലാസുകൾ/ബാച്ചുകൾ മാറ്റുന്നു.",
                "pa" to "ਤੁਹਾਡੀ ਸੰਸਥਾ ਦਾ ਮੋਡ (ਸਕੂਲ, ਅਕਾਦਮਿਕ ਜਾਂ ਕੋਚਿੰਗ) ਸੈੱਟਅੱਪ ਤੋਂ ਆਪਣੇ ਆਪ ਸਿੰਕ ਹੁੰਦਾ ਹੈ ਅਤੇ ਤਿੰਨਾਂ ਐਪਾਂ ਵਿੱਚ ਜਮਾਤਾਂ/ਬੈਚ ਬਦਲਦਾ ਹੈ।",
                "or" to "ଆପଣଙ୍କ ଅନୁଷ୍ଠାନ ମୋଡ୍ (ସ୍କୁଲ, ଏକାଡେମିକ୍ କିମ୍ବା କୋଚିଂ) ସେଟଅପ୍‌ରୁ ସ୍ୱୟଂଚାଳିତ ଭାବେ ସିଙ୍କ୍ ହୋଇ 3ଟି ଆପ୍‌ରେ ଶ୍ରେଣୀ/ବ୍ୟାଚ୍ ଅପଡେଟ୍ କରେ।",
                "as" to "আপোনাৰ প্ৰতিষ্ঠানৰ ম'ড (বিদ্যালয়, একাডেমিক বা কোচিং) ছেটআপৰ পৰা নিজে নিজে ছিংক হৈ ৩টা এপতে শ্ৰেণী/বেচ আপডেট কৰে।",
                "ur" to "آپ کے ادارے کا موڈ (اسکول، اکیڈمک یا کوچنگ) سیٹ اپ سے خودبخود سنک ہوتا ہے اور تینوں ایپس میں کلاسز اور بیچز اپ ڈیٹ کرتا ہے۔"
            )
        ),
        SupportChatFaqItem(
            id = "fees",
            keywords = listOf("fee", "upi", "qr", "receipt", "due", "payment", "फ़ीस", "शुल्क", "रसीद", "भुगतान", "बकाया", "ফি", "கட்டணம்", "ఫీజు", "ಶುಲ್ಕ", "ഫീസ്", "ਫੀਸ", "ଫି", "ফীচ", "فیس"),
            questionByLang = mapOf(
                "en" to "How to collect fees & send UPI slips?",
                "hi" to "फ़ीस और UPI स्लिप कैसे भेजें?",
                "mr" to "फी आणि UPI स्लिप कशी पाठवावी?",
                "gu" to "ફી અને UPI સ્લિપ કેવી રીતે મોકલવી?",
                "bn" to "ফি ও UPI স্লিপ কীভাবে পাঠাবেন?",
                "ta" to "கட்டணம் மற்றும் UPI ரசீது அனுப்புவது எப்படி?",
                "te" to "ఫీజు మరియు UPI స్లిప్ ఎలా పంపాలి?",
                "kn" to "ಶುಲ್ಕ ಮತ್ತು UPI ಸ್ಲಿಪ್ ಕಳುಹಿಸುವುದು ಹೇಗೆ?",
                "ml" to "ഫീസും UPI സ്ലിപ്പും എങ്ങനെ അയക്കാം?",
                "pa" to "ਫੀਸ ਅਤੇ UPI ਸਲਿੱਪ ਕਿਵੇਂ ਭੇਜੀਏ?",
                "or" to "ଫି ଏବଂ UPI ସ୍ଲିପ୍ କିପରି ପଠାଇବେ?",
                "as" to "ফীচ আৰু UPI শ্লিপ কেনেকৈ পঠিয়াব?",
                "ur" to "فیس اور UPI سلپ کیسے بھیجیں؟"
            ),
            answerByLang = mapOf(
                "en" to "Open Finance → Fees to record payments, pick any of the 4 Fee Card templates, add your UPI ID in Fee Settings, and share PDF/WhatsApp receipts directly.",
                "hi" to "वित्त → शुल्क खोलें, भुगतान दर्ज करें, 4 फ़ीस कार्ड टेम्पलेट में से चुनें, शुल्क सेटिंग में UPI ID जोड़ें और PDF/WhatsApp रसीद तुरंत भेजें।",
                "mr" to "वित्त → शुल्क उघडा, पेमेंट नोंदवा, 4 फी कार्ड टेम्प्लेटपैकी निवडा, UPI ID जोडा आणि PDF किंवा WhatsApp पावती पाठवा.",
                "gu" to "નાણાં → ફી ખોલો, ચુકવણી નોંધો, 4 ફી કાર્ડ ટેમ્પલેટમાંથી પસંદ કરો, UPI ID ઉમેરો અને PDF/WhatsApp રસીદ મોકલો.",
                "bn" to "অর্থ → ফি খুলুন, পেমেন্ট নথিভুক্ত করুন, ৪টি ফি কার্ড টেমপ্লেট থেকে বেছে নিন, UPI ID যোগ করুন ও PDF/WhatsApp রসিদ পাঠান।",
                "ta" to "நிதி → கட்டணம் திறந்து கட்டணத்தைப் பதிவு செய்யுங்கள்; 4 கட்டண அட்டை மாதிரிகளில் ஒன்றைத் தேர்ந்தெடுத்து UPI ID சேர்த்து PDF/WhatsApp ரசீது அனுப்புங்கள்.",
                "te" to "ఆర్థికం → ఫీజు తెరిచి చెల్లింపు నమోదు చేయండి; 4 ఫీజు కార్డ్ టెంప్లేట్లలో ఎంచుకుని UPI ID జోడించి PDF/WhatsApp రసీదు పంపండి.",
                "kn" to "ಹಣಕಾಸು → ಶುಲ್ಕ ತೆರೆದು ಪಾವತಿ ದಾಖಲಿಸಿ; 4 ಶುಲ್ಕ ಕಾರ್ಡ್ ಟೆಂಪ್ಲೇಟ್ ಆಯ್ಕೆ ಮಾಡಿ, UPI ID ಸೇರಿಸಿ PDF/WhatsApp ರಸೀದಿ ಕಳುಹಿಸಿ.",
                "ml" to "ധനകാര്യം → ഫീസ് തുറന്ന് പേയ്മെന്റ് രേഖപ്പെടുത്തുക; 4 ഫീസ് കാർഡ് ടെംപ്ലേറ്റിൽ നിന്ന് തിരഞ്ഞെടുത്ത് UPI ID ചേർത്ത് PDF/WhatsApp രസീത് അയക്കാം.",
                "pa" to "ਵਿੱਤ → ਫੀਸ ਖੋਲ੍ਹੋ, ਭੁਗਤਾਨ ਦਰਜ ਕਰੋ, 4 ਫੀਸ ਕਾਰਡ ਟੈਂਪਲੇਟ ਚੁਣੋ, UPI ID ਜੋੜੋ ਅਤੇ PDF/WhatsApp ਰਸੀਦ ਭੇਜੋ।",
                "or" to "ଅର୍ଥ → ଫି ଖୋଲନ୍ତୁ, ପେମେଣ୍ଟ ନথিଭୁକ୍ତ କରନ୍ତୁ, 4ଟି ଫି କାର୍ଡ ଟେମ୍ପଲେଟ୍ ବାଛନ୍ତୁ, UPI ID ଯୋଡ଼ି PDF/WhatsApp ରସିଦ ପଠାନ୍ତୁ।",
                "as" to "বিত্ত → ফীচ খোলক, পৰিশোধ নথিভুক্ত কৰক, ৪টা ফীচ কাৰ্ড টেমপ্লেটৰ পৰা বাছনি কৰি UPI ID যোগ দি PDF/WhatsApp ৰচিদ পঠিয়াওক।",
                "ur" to "مالیات → فیس کھولیں، ادائیگی درج کریں، 4 فیس کارڈ ٹیمپلیٹ میں سے چنیں، UPI ID شامل کریں اور PDF/WhatsApp رسید بھیجیں۔"
            )
        ),
        SupportChatFaqItem(
            id = "parent_link",
            keywords = listOf("parent", "link", "code", "child", "guardian", "अभिभावक", "पैरेंट", "लिंक", "कोड", "বাবার", "பெற்றோர்", "తల్లిదండ్రులు", "ಪೋಷಕರು", "രക്ഷിതാവ്", "ਮਾਪੇ", "ଅଭିଭାବକ", "অভিভাৱক", "والدین"),
            questionByLang = mapOf(
                "en" to "How do parents link their child?",
                "hi" to "अभिभावक बच्चे को कैसे जोड़ें?",
                "mr" to "पालक मुलाला कसे लिंक करतील?",
                "gu" to "વાલી બાળકને કેવી રીતે લિંક કરે?",
                "bn" to "অভিভাবকরা সন্তানকে কীভাবে লিঙ্ক করবেন?",
                "ta" to "பெற்றோர் குழந்தையை எவ்வாறு இணைப்பது?",
                "te" to "తల్లిదండ్రులు పిల్లలను ఎలా లింక్ చేయాలి?",
                "kn" to "ಪೋಷಕರು ಮಗುವನ್ನು ಹೇಗೆ ಲಿಂಕ್ ಮಾಡಬೇಕು?",
                "ml" to "രക്ഷിതാക്കൾ കുട്ടിയെ എങ്ങനെ ലിങ്ക് ചെയ്യും?",
                "pa" to "ਮਾਪੇ ਬੱਚੇ ਨੂੰ ਕਿਵੇਂ ਲਿੰਕ ਕਰਨ?",
                "or" to "ଅଭିଭାବକ ପିଲାଙ୍କୁ କିପରି ଲିଙ୍କ୍ କରିବେ?",
                "as" to "অভিভাৱকে সন্তানক কেনেকৈ লিংক কৰিব?",
                "ur" to "والدین بچے کو کیسے لنک کریں؟"
            ),
            answerByLang = mapOf(
                "en" to "Open Student Register → Parent Link Code and share the orgId~CODE token or slip. Parents enter the school code and one-time child code in the Parent app to link instantly.",
                "hi" to "छात्र रजिस्टर → अभिभावक लिंक कोड से orgId~CODE टोकन या पर्ची साझा करें। अभिभावक पैरेंट ऐप में स्कूल कोड व वन-टाइम कोड डालते ही तुरंत जुड़ जाएँगे।",
                "mr" to "विद्यार्थी रजिस्टर → पालक लिंक कोडमधून orgId~CODE टोकन किंवा स्लिप शेअर करा. पालक अ‍ॅपमध्ये स्कूल कोड आणि चाइल्ड कोड टाकताच लगेच लिंक होईल.",
                "gu" to "વિદ્યાર્થી રજિસ્ટર → વાલી લિંક કોડમાંથી orgId~CODE ટોકન શેર કરો. વાલી એપમાં સ્કૂલ કોડ અને ચાઇલ્ડ કોડ નાખતાં જ તરત લિંક થઈ જશે.",
                "bn" to "ছাত্র রেজিস্টার → অভিভাবক লিঙ্ক কোড থেকে orgId~CODE টোকেন শেয়ার করুন। প্যারেন্ট অ্যাপে স্কুল ও চাইল্ড কোড দিলেই সাথে সাথে যুক্ত হবে।",
                "ta" to "மாணவர் பதிவேடு → பெற்றோர் இணைப்பு குறியீட்டிலிருந்து orgId~CODE பகிரவும். பெற்றோர் செயலியில் பள்ளி மற்றும் குழந்தை குறியீட்டை உள்ளிட்டால் உடனே இணையும்.",
                "te" to "విద్యార్థి రిజిస్టర్ → పేరెంట్ లింక్ కోడ్ నుండి orgId~CODE టోకెన్ పంచండి. పేరెంట్ యాప్‌లో కోడ్ నమోదు చేసిన వెంటనే లింక్ అవుతుంది.",
                "kn" to "ವಿದ್ಯಾರ್ಥಿ ನೋಂದಣಿ → ಪೋಷಕರ ಲಿಂಕ್ ಕೋಡ್‌ನಿಂದ orgId~CODE ಹಂಚಿಕೊಳ್ಳಿ. ಪೋಷಕರ ಆ್ಯಪ್‌ನಲ್ಲಿ ಕೋಡ್ ಹಾಕಿದ ತಕ್ಷಣ ಲಿಂಕ್ ಆಗುತ್ತದೆ.",
                "ml" to "വിദ്യാർത്ഥി രജിസ്റ്റർ → രക്ഷിതാവ് ലിങ്ക് കോഡിൽ നിന്ന് orgId~CODE പങ്കിടുക. പേരന്റ് ആപ്പിൽ കോഡ് നൽകിയാൽ ഉടൻ ലിങ്കാകും.",
                "pa" to "ਵਿਦਿਆਰਥੀ ਰਜਿਸਟਰ → ਮਾਪੇ ਲਿੰਕ ਕੋਡ ਤੋਂ orgId~CODE ਸਾਂਝਾ ਕਰੋ। ਪੇਰੈਂਟ ਐਪ ਵਿੱਚ ਕੋਡ ਪਾਉਂਦੇ ਹੀ ਤੁਰੰਤ ਲਿੰਕ ਹੋ ਜਾਵੇਗਾ।",
                "or" to "ଛାତ୍ର ରେଜିଷ୍ଟର → ଅଭିଭାବକ ଲିଙ୍କ୍ କୋଡ୍‌ରୁ orgId~CODE ସେୟାର କରନ୍ତୁ। ପ୍ୟାରେଣ୍ଟ ଆପ୍‌ରେ କୋଡ୍ ଦେଲେ ତୁରନ୍ତ ଲିଙ୍କ୍ ହେବ।",
                "as" to "ছাত্ৰ ৰেজিষ্টাৰ → অভিভাৱক লিংক ক'ডৰ পৰা orgId~CODE শ্বেয়াৰ কৰক। পেৰেণ্ট এপত ক'ড দিলে লগে লগে লিংক হ'ব।",
                "ur" to "طلبہ رجسٹر → پیرنٹ لنک کوڈ سے orgId~CODE ٹوکن شیئر کریں۔ پیرنٹ ایپ میں کوڈ درج کرتے ہی بچہ فوراً لنک ہو جائے گا۔"
            )
        ),
        SupportChatFaqItem(
            id = "backup",
            keywords = listOf("backup", "archive", "zip", "csv", "restore", "local", "3", "year", "बैकअप", "आर्काइव", "फ़ाइल", "ব্যাকআপ", "காப்புப்பிரதி", "బ్యాకప్", "ಬ್ಯಾಕಪ್", "ബാക്കപ്പ്", "ਬੈਕਅੱਪ", "ବ୍ୟାକଅପ୍", "বেকআপ", "بیک اپ"),
            questionByLang = mapOf(
                "en" to "How does 3-year local backup work?",
                "hi" to "3-वर्षीय लोकल बैकअप कैसे काम करता है?",
                "mr" to "3-वर्षांचा लोकल बॅकअप कसा काम करतो?",
                "gu" to "3-વર્ષનો લોકલ બેકઅપ કેવી રીતે કામ કરે છે?",
                "bn" to "৩ বছরের লোকাল ব্যাকআপ কীভাবে কাজ করে?",
                "ta" to "3 ஆண்டு உள்ளூர் காப்புப்பிரதி எவ்வாறு செயல்படுகிறது?",
                "te" to "3 సంవత్సరాల లోకల్ బ్యాకప్ ఎలా పనిచేస్తుంది?",
                "kn" to "3 ವರ್ಷದ ಲೋಕಲ್ ಬ್ಯಾಕಪ್ ಹೇಗೆ ಕೆಲಸ ಮಾಡುತ್ತದೆ?",
                "ml" to "3 വർഷത്തെ ലോക്കൽ ബാക്കപ്പ് എങ്ങനെ പ്രവർത്തിക്കും?",
                "pa" to "3 ਸਾਲ ਦਾ ਲੋਕਲ ਬੈਕਅੱਪ ਕਿਵੇਂ ਕੰਮ ਕਰਦਾ ਹੈ?",
                "or" to "3 ବର୍ଷର ଲୋକାଲ ବ୍ୟାକଅପ୍ କିପରି କାମ କରେ?",
                "as" to "৩ বছৰৰ লোকেল বেকআপ কেনেকৈ কাম কৰে?",
                "ur" to "3 سالہ لوکل بیک اپ کیسے کام کرتا ہے؟"
            ),
            answerByLang = mapOf(
                "en" to "Open Settings → Data, Backup & Account to export JSON/ZIP + 10 CSV files or launch the 3-Year Archive. Older files stay on your phone/drive and open directly inside this app without a browser.",
                "hi" to "सेटिंग्स → डेटा, बैकअप व खाता से JSON/ZIP + 10 CSV निर्यात करें या 3-वर्षीय आर्काइव खोलें। पुरानी फ़ाइल मोबाइल/पेनड्राइव में सेव रहती है और बिना ब्राउज़र सीधे इसी ऐप में खुलती है।",
                "mr" to "सेटिंग्स → डेटा, बॅकअप आणि खात्यातून JSON/ZIP किंवा 3-वर्षांचा आर्काइव्ह सेव्ह करा. जुन्या फाइल्स ब्राउझरशिवाय थेट या अ‍ॅपमध्ये उघडतात आणि संपादित होतात.",
                "gu" to "સેટિંગ્સ → ડેટા, બેકઅપ અને એકાઉન્ટમાંથી JSON/ZIP અથવા 3-વર્ષનો આર્કાઇવ સાચવો. જૂની ફાઇલો બ્રાઉઝર વગર સીધી આ એપમાં જ ખૂલે છે.",
                "bn" to "সেটিংস → ডেটা, ব্যাকআপ ও অ্যাকাউন্ট থেকে JSON/ZIP বা ৩ বছরের আর্কাইভ সেভ করুন। পুরোনো ফাইল ব্রাউজার ছাড়াই সরাসরি এই অ্যাপে খোলে।",
                "ta" to "அமைப்புகள் → தரவு, காப்புப்பிரதி & கணக்கில் JSON/ZIP அல்லது 3 ஆண்டு ஆவணத்தைச் சேமிக்கவும். பழைய கோப்புகளை உலாவி இன்றி நேரடியாக இந்தச் செயலியில் திறக்கலாம்.",
                "te" to "సెట్టింగ్స్ → డేటా, బ్యాకప్ & ఖాతా నుండి JSON/ZIP లేదా 3 ఏళ్ల ఆర్కైవ్ సేవ్ చేయండి. పాత ఫైళ్లు బ్రౌజర్ లేకుండానే నేరుగా ఈ యాప్‌లో తెరుచుకుంటాయి.",
                "kn" to "ಸೆಟ್ಟಿಂಗ್ಸ್ → ಡೇಟಾ, ಬ್ಯಾಕಪ್ & ಖಾತೆಯಿಂದ JSON/ZIP ಅಥವಾ 3 ವರ್ಷದ ಆರ್ಕೈವ್ ಉಳಿಸಿ. ಹಳೆಯ ಫೈಲ್‌ಗಳು ಬ್ರೌಸರ್ ಇಲ್ಲದೆ ನೇರವಾಗಿ ಈ ಆ್ಯಪ್‌ನಲ್ಲಿ ತೆರೆಯುತ್ತವೆ.",
                "ml" to "ക്രമീകരണങ്ങൾ → ഡാറ്റ, ബാക്കപ്പ് & അക്കൗണ്ടിൽ നിന്ന് JSON/ZIP അല്ലെങ്കിൽ 3 വർഷത്തെ ആർക്കൈവ് സംരക്ഷിക്കുക. പഴയ ഫയലുകൾ ബ്രൗസർ ഇല്ലാതെ നേരിട്ട് ആപ്പിൽ തുറക്കാം.",
                "pa" to "ਸੈਟਿੰਗਾਂ → ਡਾਟਾ, ਬੈਕਅੱਪ ਅਤੇ ਖਾਤੇ ਤੋਂ JSON/ZIP ਜਾਂ 3-ਸਾਲਾ ਆਰਕਾਈਵ ਸੇਵ ਕਰੋ। ਪੁਰਾਣੀਆਂ ਫਾਈਲਾਂ ਬ੍ਰਾਊਜ਼ਰ ਤੋਂ ਬਿਨਾਂ ਸਿੱਧੇ ਐਪ ਵਿੱਚ ਖੁੱਲ੍ਹਦੀਆਂ ਹਨ।",
                "or" to "ସେଟିଙ୍ଗସ୍ → ଡାଟା, ବ୍ୟାକଅପ୍ ଓ ଖାତାରୁ JSON/ZIP କିମ୍ବା 3 ବର୍ଷର ଆର୍କାଇଭ୍ ସେଭ୍ କରନ୍ତୁ। ପୁରୁଣା ଫାଇଲ୍ ବ୍ରାଉଜର୍ ବିନା ସିଧା ଆପ୍‌ରେ ଖୋଲେ।",
                "as" to "ছেটিংছ → ডাটা, বেকআপ আৰু একাউণ্টৰ পৰা JSON/ZIP বা ৩ বছৰৰ আৰ্কাইভ চেভ কৰক। পুৰণি ফাইল ব্ৰাউজাৰ অবিহনে পোনপটীয়াকৈ এই এপতে খোলে।",
                "ur" to "سیٹنگز → ڈیٹا، بیک اپ اور اکاؤنٹ سے JSON/ZIP یا 3 سالہ آرکائیو محفوظ کریں۔ پرانی فائلیں براؤزر کے بغیر براہِ راست اسی ایپ میں کھلتی ہیں۔"
            )
        ),
        SupportChatFaqItem(
            id = "theme_lang",
            keywords = listOf("theme", "dark", "light", "language", "font", "hindi", "urdu", "थीम", "डार्क", "लाइट", "भाषा", "थिम", "ભાષા", "ভাষা", "மொழி", "భాష", "ಭಾಷೆ", "ഭാഷ", "ਭਾਸ਼ਾ", "ଭାଷା", "زبان"),
            questionByLang = mapOf(
                "en" to "How to change themes & 13 languages?",
                "hi" to "थीम और 13 भाषाएँ कैसे बदलें?",
                "mr" to "थीम आणि 13 भाषा कशा बदलायच्या?",
                "gu" to "થીમ અને 13 ભાષાઓ કેવી રીતે બદલવી?",
                "bn" to "থিম ও ১৩টি ভাষা কীভাবে বদলাবেন?",
                "ta" to "தீம் மற்றும் 13 மொழிகளை மாற்றுவது எப்படி?",
                "te" to "థీమ్‌లు & 13 భాషలు ఎలా మార్చాలి?",
                "kn" to "ಥೀಮ್ ಮತ್ತು 13 ಭಾಷೆಗಳನ್ನು ಬದಲಿಸುವುದು ಹೇಗೆ?",
                "ml" to "തീമും 13 ഭാഷകളും എങ്ങനെ മാറ്റാം?",
                "pa" to "ਥੀਮ ਅਤੇ 13 ਭਾਸ਼ਾਵਾਂ ਕਿਵੇਂ ਬਦਲੀਏ?",
                "or" to "ଥିମ୍ ଓ 13ଟି ଭାଷା କିପରି ବଦଳାଇବେ?",
                "as" to "থীম আৰু ১৩টা ভাষা কেনেকৈ সলাব?",
                "ur" to "تھیمز اور 13 زبانیں کیسے بدلیں؟"
            ),
            answerByLang = mapOf(
                "en" to "Go to Settings → Appearance & Language. Switch Light/Dark independently, pick any of the 5 distinct UI themes, and tap any of the 13 Indian languages (Urdu enables RTL automatically).",
                "hi" to "सेटिंग्स → दिखावट व भाषा खोलें। लाइट/डार्क अलग से बदलें, 5 अलग UI थीम चुनें और 13 भारतीय भाषाओं में से कोई भी चुनें (उर्दू में RTL अपने आप चालू होता है)।",
                "mr" to "सेटिंग्स → देखावा आणि भाषा उघडा. लाइट/डार्क स्वतंत्रपणे बदला, 5 वेगवेगळ्या थीम निवडा आणि 13 भारतीय भाषा वापरा (उर्दूसाठी RTL आपोआप सुरू होते).",
                "gu" to "સેટિંગ્સ → દેખાવ અને ભાષા ખોલો. લાઇટ/ડાર્ક અલગથી બદલો, 5 અલગ થીમ પસંદ કરો અને 13 ભાષાઓમાંથી પસંદ કરો (ઉર્દૂમાં RTL આપમેળે).",
                "bn" to "সেটিংস → চেহারা ও ভাষা খুলুন। লাইট/ডার্ক আলাদাভাবে বদলান, ৫টি আলাদা থিম বাছুন এবং ১৩টি ভারতীয় ভাষা ব্যবহার করুন (উর্দুতে RTL সক্রিয় হয়)।",
                "ta" to "அமைப்புகள் → தோற்றம் & மொழி திறக்கவும். ஒளி/இருள் பயன்முறையைத் தனியாக மாற்றி, 5 தீம்கள் மற்றும் 13 மொழிகளைத் தேர்ந்தெடுக்கலாம் (உருதுவில் RTL தானாக இயங்கும்).",
                "te" to "సెట్టింగ్స్ → రూపాన్ని & భాష తెరవండి. లైట్/డార్క్ విడిగా మార్చి 5 ప్రత్యేక థీమ్‌లు & 13 భాషలను ఎంచుకోండి (ఉర్దూలో RTL ఆటోమేటిక్).",
                "kn" to "ಸೆಟ್ಟಿಂಗ್ಸ್ → ನೋಟ & ಭಾಷೆ ತೆರೆಯಿರಿ. ಲೈಟ್/ಡಾರ್ಕ್ ಪ್ರತ್ಯೇಕವಾಗಿ ಬದಲಾಯಿಸಿ 5 ವಿಶಿಷ್ಟ థೀಮ್‌ಗಳು ಮತ್ತು 13 ಭಾಷೆಗಳನ್ನು ಆರಿಸಿ (ಉರ್ದುವಿನಲ್ಲಿ RTL ಸ್ವಯಂಚಾಲಿತ).",
                "ml" to "ക്രമീകരണങ്ങൾ → രൂപവും ഭാഷയും തുറക്കുക. ലൈറ്റ്/ഡാർക്ക് വേറെ മാറ്റി 5 വ്യത്യസ്ത തീമുകളും 13 ഭാഷകളും തിരഞ്ഞെടുക്കാം (ഉർദുവിൽ RTL സ്വയം).",
                "pa" to "ਸੈਟਿੰਗਾਂ → ਦਿੱਖ ਅਤੇ ਭਾਸ਼ਾ ਖੋਲ੍ਹੋ। ਲਾਈਟ/ਡਾਰਕ ਵੱਖਰੇ ਬਦਲੋ, 5 ਵੱਖਰੇ ਥੀਮ ਅਤੇ 13 ਭਾਸ਼ਾਵਾਂ ਚੁਣੋ (ਉਰਦੂ ਵਿੱਚ RTL ਆਪਣੇ ਆਪ)।",
                "or" to "ସେଟିଙ୍ଗସ୍ → ରୂପ ଓ ଭାଷା ଖୋଲନ୍ତୁ। ଲାଇଟ୍/ଡାର୍କ୍ ଅଲଗା ବଦଳାଇ 5ଟି ଅଲଗା ଥିମ୍ ଓ 13ଟି ଭାଷା ବାଛନ୍ତୁ (ଉର୍ଦ୍ଦୁରେ RTL ସ୍ୱୟଂଚାଳିତ)।",
                "as" to "ছেটিংছ → ৰূপ আৰু ভাষা খোলক। লাইট/ডাৰ্ক বেলেগকৈ সলাই ৫টা পৃথক থীম আৰু ১৩টা ভাষা বাছক (উৰ্দুত RTL নিজে নিজে)।",
                "ur" to "سیٹنگز → ظاہری شکل اور زبان کھولیں۔ لائٹ/ڈارک الگ سے بدلیں، 5 منفرد تھیمز چنیں اور 13 زبانوں میں سے کوئی بھی منتخب کریں (اردو میں RTL خودکار ہے)۔"
            )
        ),
        SupportChatFaqItem(
            id = "offline",
            keywords = listOf("offline", "internet", "sync", "net", "bus", "gps", "ऑफ़लाइन", "इंटरनेट", "सिंक", "बस", "অফলাইন", "ஆஃப்லைன்", "ఆఫ్‌లైన్", "ಆಫ್‌ಲೈನ್", "ഓഫ്‌ലൈൻ", "ਆਫ਼ਲਾਈਨ", "ଅଫଲାଇନ୍", "আফলাইন", "آف لائن"),
            questionByLang = mapOf(
                "en" to "Does the app work offline?",
                "hi" to "क्या ऐप ऑफ़लाइन काम करता है?",
                "mr" to "अ‍ॅप ऑफलाइन चालते का?",
                "gu" to "શું એપ ઓફલાઇન ચાલે છે?",
                "bn" to "অ্যাপটি কি অফলাইনে কাজ করে?",
                "ta" to "செயலி ஆஃப்லைனில் வேலை செய்யுமா?",
                "te" to "యాప్ ఆఫ్‌లైన్‌లో పనిచేస్తుందా?",
                "kn" to "ಆ್ಯಪ್ ಆಫ್‌ಲೈನ್‌ನಲ್ಲಿ ಕೆಲಸ ಮಾಡುತ್ತದೆಯೇ?",
                "ml" to "ആപ്പ് ഓഫ്‌ലൈനിൽ പ്രവർത്തിക്കുമോ?",
                "pa" to "ਕੀ ਐਪ ਆਫ਼ਲਾਈਨ ਕੰਮ ਕਰਦੀ ਹੈ?",
                "or" to "ଆପ୍ ଅଫଲାଇନ୍‌ରେ କାମ କରେ କି?",
                "as" to "এপটো অফলাইনত কাম কৰেনে?",
                "ur" to "کیا ایپ آف لائن کام کرتی ہے؟"
            ),
            answerByLang = mapOf(
                "en" to "Yes! Attendance, marks, receipts, reports, and this help bot work offline. Changes sync safely once internet returns, and the Transport app supports manual trips too.",
                "hi" to "हाँ! उपस्थिति, अंक, रसीद, रिपोर्ट कार्ड और यह सहायता बॉट ऑफ़लाइन चलते हैं। इंटरनेट आते ही डेटा सुरक्षित सिंक हो जाता है और बस में मैनुअल ट्रिप भी चलती है।",
                "mr" to "होय! हजेरी, गुण, पावत्या, रिपोर्ट आणि हा बॉट ऑफलाइन चालतो. इंटरनेट आल्यावर डेटा आपोआप सिंक होतो.",
                "gu" to "હા! હાજરી, ગુણ, રસીદ, રિપોર્ટ અને આ બોટ ઓફલાઇન કામ કરે છે. ઇન્ટરનેટ આવતાં જ ડેટા સિંક થાય છે.",
                "bn" to "হ্যাঁ! হাজিরা, নম্বর, রসিদ, রিপোর্ট ও এই সহায়তা বট অফলাইনে চলে। ইন্টারনেট ফিরলেই ডেটা নিরাপদে সিঙ্ক হয়।",
                "ta" to "ஆம்! வருகை, மதிப்பெண், ரசீது, அறிக்கை மற்றும் இந்த உதவி பாட் ஆஃப்லைனில் இயங்கும். இணையம் வந்ததும் தானாக ஒத்திசையும்.",
                "te" to "అవును! హాజరు, మార్కులు, రసీదులు, రిపోర్టులు మరియు ఈ హెల్ప్ బాట్ ఆఫ్‌లైన్‌లో పనిచేస్తాయి. ఇంటర్నెట్ రాగానే సింక్ అవుతాయి.",
                "kn" to "ಹೌದು! ಹಾಜರಾತಿ, ಅಂಕಗಳು, ರಸೀದಿ, ವರದಿ ಮತ್ತು ಈ ಸಹಾಯ ಬಾಟ್ ಆಫ್‌ಲೈನ್‌ನಲ್ಲಿ ಕೆಲಸ ಮಾಡುತ್ತವೆ. ಇಂಟರ್ನೆಟ್ ಬಂದಾಗ ಸಿಂಕ್ ಆಗುತ್ತವೆ.",
                "ml" to "അതെ! ഹാജർ, മാർക്ക്, രസീത്, റിപ്പോർട്ട്, ഈ ഹെൽപ്പ് ബോട്ട് എന്നിവ ഓഫ്‌ലൈനിൽ പ്രവർത്തിക്കും. ഇന്റർനെറ്റ് വരുമ്പോൾ സിങ്ക് ആകും.",
                "pa" to "ਹਾਂ! ਹਾਜ਼ਰੀ, ਅੰਕ, ਰਸੀਦਾਂ, ਰਿਪੋਰਟ ਅਤੇ ਇਹ ਬੌਟ ਆਫ਼ਲਾਈਨ ਚੱਲਦੇ ਹਨ। ਇੰਟਰਨੈੱਟ ਆਉਂਦੇ ਹੀ ਡਾਟਾ ਸਿੰਕ ਹੋ ਜਾਂਦਾ ਹੈ।",
                "or" to "ହଁ! ଉପସ୍ଥାନ, ମାର୍କ, ରସିଦ, ରିପୋର୍ଟ ଓ ଏହି ବଟ୍ ଅଫଲାଇନ୍‌ରେ କାମ କରେ। ଇଣ୍ଟରନେଟ୍ ଆସିଲେ ଡାଟା ସିଙ୍କ୍ ହୁଏ।",
                "as" to "হয়! উপস্থিতি, নম্বৰ, ৰচিদ, ৰিপৰ্ট আৰু এই বট অফলাইনত চলে। ইণ্টাৰনেট আহিলেই ডাটা ছিংক হয়।",
                "ur" to "جی ہاں! حاضری، نمبر، رسیدیں، رپورٹس اور یہ مددگار بوٹ آف لائن کام کرتے ہیں۔ انٹرنیٹ آتے ہی ڈیٹا محفوظ طریقے سے سنک ہو جاتا ہے۔"
            )
        ),
        SupportChatFaqItem(
            id = "privacy_delete",
            keywords = listOf("delete", "privacy", "data", "account", "dpdp", "lock", "हटाएँ", "डिलीट", "खाता", "गोपनीयता", "लॉक", "অ্যাকাউন্ট", "நீக்கு", "తొలగించు", "ಅಳಿಸಿ", "നീക്കം", "ਮਿਟਾਓ", "ଡିଲିଟ୍", "মচি", "حذف"),
            questionByLang = mapOf(
                "en" to "How to delete account or protect data?",
                "hi" to "खाता हटाने या डेटा सुरक्षा का तरीका?",
                "mr" to "खाते हटवायचे किंवा डेटा सुरक्षित कसा ठेवावा?",
                "gu" to "એકાઉન્ટ ડિલીટ કે ડેટા સુરક્ષા કેવી રીતે?",
                "bn" to "অ্যাকাউন্ট মুছবেন বা ডেটা সুরক্ষিত রাখবেন কীভাবে?",
                "ta" to "கணக்கை நீக்குவது அல்லது தரவைப் பாதுகாப்பது எப்படி?",
                "te" to "ఖాతా తొలగించడం లేదా డేటా భద్రత ఎలా?",
                "kn" to "ಖಾತೆ ಅಳಿಸುವುದು ಅಥವಾ ಡೇಟಾ ರಕ್ಷಣೆ ಹೇಗೆ?",
                "ml" to "അക്കൗണ്ട് ഇല്ലാതാക്കാനോ ഡാറ്റ സംരക്ഷിക്കാനോ എങ്ങനെ?",
                "pa" to "ਖਾਤਾ ਮਿਟਾਉਣ ਜਾਂ ਡਾਟਾ ਸੁਰੱਖਿਆ ਕਿਵੇਂ ਕਰੀਏ?",
                "or" to "ଖାତା ଡିଲିଟ୍ କିମ୍ବା ଡାଟା ସୁରକ୍ଷା କିପରି?",
                "as" to "একাউণ্ট ডিলিট বা ডাটা সুৰক্ষা কেনেকৈ?",
                "ur" to "اکاؤنٹ حذف یا ڈیٹا محفوظ کیسے کریں؟"
            ),
            answerByLang = mapOf(
                "en" to "Enable App Lock (fingerprint/PIN) under Settings → Security. Read our Privacy Policy or submit an Account Deletion request from Settings → Data, Backup & Account.",
                "hi" to "सेटिंग्स → सुरक्षा में ऐप लॉक (फ़िंगरप्रिंट/PIN) चालू करें। गोपनीयता नीति या खाता हटाने का अनुरोध नीचे दिए कानूनी विकल्पों या डेटा व खाता अनुभाग से भेजें।",
                "mr" to "सेटिंग्स → सुरक्षेत अ‍ॅप लॉक सुरू करा. गोपनीयता धोरण आणि खाते हटवण्याचा पर्याय डेटा आणि खाते विभागात उपलब्ध आहे.",
                "gu" to "સેટિંગ્સ → સુરક્ષામાં એપ લોક ચાલુ કરો. ગોપનીયતા નીતિ અને એકાઉન્ટ ડિલીટ કરવાનો વિકલ્પ ડેટા અને એકાઉન્ટમાં છે.",
                "bn" to "সেটিংস → নিরাপত্তায় অ্যাপ লক চালু করুন। গোপনীয়তা নীতি ও অ্যাকাউন্ট মোছার অনুরোধ ডেটা ও অ্যাকাউন্ট বিভাগে পাবেন।",
                "ta" to "அமைப்புகள் → பாதுகாப்பில் ஆப் லாக்கை இயக்கவும். தனியுரிமைக் கொள்கை மற்றும் கணக்கு நீக்க கோரிக்கை தரவு & கணக்கு பகுதியில் உள்ளது.",
                "te" to "సెట్టింగ్స్ → భద్రతలో యాప్ లాక్ ఆన్ చేయండి. గోప్యతా విధానం మరియు ఖాతా తొలగింపు డేటా & ఖాతా విభాగంలో ఉన్నాయి.",
                "kn" to "ಸೆಟ್ಟಿಂಗ್ಸ್ → ಭದ್ರತೆಯಲ್ಲಿ ಆ್ಯಪ್ ಲಾಕ್ ಆನ್ ಮಾಡಿ. ಗೌಪ್ಯತಾ ನೀತಿ ಮತ್ತು ಖಾತೆ ಅಳಿಸುವ ಆಯ್ಕೆ ಡೇಟಾ & ಖಾತೆಯಲ್ಲಿದೆ.",
                "ml" to "ക്രമീകരണങ്ങൾ → സുരക്ഷയിൽ ആപ്പ് ലോക്ക് ഓണാക്കുക. സ്വകാര്യതാ നയവും അക്കൗണ്ട് നീക്കംചെയ്യലും ഡാറ്റ & അക്കൗണ്ട് വിഭാഗത്തിലുണ്ട്.",
                "pa" to "ਸੈਟਿੰਗਾਂ → ਸੁਰੱਖਿਆ ਵਿੱਚ ਐਪ ਲਾਕ ਚਾਲੂ ਕਰੋ। ਗੁਪਤਤਾ ਨੀਤੀ ਅਤੇ ਖਾਤਾ ਮਿਟਾਉਣ ਦਾ ਵਿਕਲਪ ਡਾਟਾ ਅਤੇ ਖਾਤੇ ਵਿੱਚ ਹੈ।",
                "or" to "ସେଟିଙ୍ଗସ୍ → ସୁରକ୍ଷାରେ ଆପ୍ ଲକ୍ ଚାଲୁ କରନ୍ତୁ। ଗୋପନୀୟତା ନୀତି ଓ ଖାତା ଡିଲିଟ୍ ବିକଳ୍ପ ଡାଟା ଓ ଖାତାରେ ଅଛି।",
                "as" to "ছেটিংছ → সুৰক্ষাত এপ লক অন কৰক। গোপনীয়তা নীতি আৰু একাউণ্ট ডিলিট অনুৰোধ ডাটা আৰু একাউণ্টত আছে।",
                "ur" to "سیٹنگز → سیکیورٹی میں ایپ لاک آن کریں۔ رازداری کی پالیسی اور اکاؤنٹ حذف کرنے کی درخواست ڈیٹا اور اکاؤنٹ سیکشن میں دستیاب ہے۔"
            )
        )
    )

    private val greetingByLang = mapOf(
        "en" to "Hi! Tap any quick question below or type a word like fees, backup, theme, link, or offline.",
        "hi" to "नमस्ते! नीचे दिए गए किसी भी सवाल पर टैप करें या फ़ीस, बैकअप, थीम, लिंक, या ऑफ़लाइन लिखें।",
        "mr" to "नमस्कार! खालील कोणत्याही प्रश्नावर टॅप करा किंवा फी, बॅकअप, थीम, लिंक किंवा ऑफलाइन लिहा.",
        "gu" to "નમસ્તે! નીચેના કોઈપણ પ્રશ્ન પર ટૅપ કરો અથવા ફી, બેકઅપ, થીમ, લિંક કે ઓફલાઇન લખો.",
        "bn" to "নমস্কার! নিচের যেকোনো প্রশ্নে ট্যাপ করুন অথবা ফি, ব্যাকআপ, থিম, লিঙ্ক বা অফলাইন লিখুন।",
        "ta" to "வணக்கம்! கீழே உள்ள கேள்வியைத் தட்டவும் அல்லது கட்டணம், காப்புப்பிரதி, தீம், இணைப்பு என்று தட்டச்சு செய்யவும்.",
        "te" to "నమస్కారం! కింది ఏ ప్రశ్నపైనైనా ట్యాప్ చేయండి లేదా ఫీజు, బ్యాకప్, థీమ్, లింక్ అని టైప్ చేయండి.",
        "kn" to "ನಮಸ್ಕಾರ! ಕೆಳಗಿನ ಯಾವುದೇ ಪ್ರಶ್ನೆಯನ್ನು ಟ್ಯಾಪ್ ಮಾಡಿ ಅಥವಾ ಶುಲ್ಕ, ಬ್ಯಾಕಪ್, ಥೀಮ್, ಲಿಂಕ್ ಎಂದು ಟೈಪ್ ಮಾಡಿ.",
        "ml" to "നമസ്കാരം! താഴെയുള്ള ചോദ്യത്തിൽ ടാപ്പ് ചെയ്യുക അല്ലെങ്കിൽ ഫീസ്, ബാക്കപ്പ്, തീം, ലിങ്ക് എന്ന് ടൈപ്പ് ചെയ്യുക.",
        "pa" to "ਸਤ ਸ੍ਰੀ ਅਕਾਲ! ਹੇਠਾਂ ਕਿਸੇ ਵੀ ਸਵਾਲ 'ਤੇ ਟੈਪ ਕਰੋ ਜਾਂ ਫੀਸ, ਬੈਕਅੱਪ, ਥੀਮ, ਲਿੰਕ ਲਿਖੋ।",
        "or" to "ନମସ୍କାର! ତଳେ ଥିବା ପ୍ରଶ୍ନରେ ଟ୍ୟାପ୍ କରନ୍ତୁ କିମ୍ବା ଫି, ବ୍ୟାକଅପ୍, ଥିମ୍, ଲିଙ୍କ୍ ଲେଖନ୍ତୁ।",
        "as" to "নমস্কাৰ! তলৰ যিকোনো প্ৰশ্নত টেপ কৰক বা ফীচ, বেকআপ, থীম, লিংক লিখক।",
        "ur" to "آداب! نیچے کسی بھی سوال پر ٹیپ کریں یا فیس، بیک اپ، تھیم، لنک یا آف لائن لکھیں۔"
    )

    private val fallbackByLang = mapOf(
        "en" to "I can answer offline questions on School/Coaching mode, Fees & UPI, Parent linking, 3-Year Backup, Themes/13 languages, Offline sync, or Privacy/Account deletion. Please tap a chip above or email support below.",
        "hi" to "मैं ऑफ़लाइन स्कूल/कोचिंग मोड, फ़ीस/UPI, अभिभावक लिंक, 3-वर्षीय बैकअप, थीम/13 भाषा, ऑफ़लाइन सिंक और डेटा सुरक्षा के बारे में बता सकता हूँ। ऊपर का चिप दबाएँ या नीचे ईमेल करें।",
        "mr" to "मी शाळा/कोचिंग मोड, फी/UPI, पालक लिंक, बॅकअप, थीम/13 भाषा, ऑफलाइन सिंक आणि गोपनीयतेबद्दल उत्तर देऊ शकतो. वरील चिप निवडा किंवा ईमेल करा.",
        "gu" to "હું શાળા/કોચિંગ મોડ, ફી/UPI, વાલી લિંક, બેકઅપ, થીમ/13 ભાષા, ઓફલાઇન સિंक અને ગોપનીયતા વિશે જવાબ આપી શકું છું.",
        "bn" to "আমি স্কুল/কোচিং মোড, ফি/UPI, অভিভাবক লিঙ্ক, ব্যাকআপ, থিম/১৩ ভাষা, অফলাইন সিঙ্ক ও নিরাপত্তা নিয়ে সাহায্য করতে পারি।",
        "ta" to "பள்ளி/கோச்சிங் முறை, கட்டணம்/UPI, பெற்றோர் இணைப்பு, காப்புப்பிரதி, தீம்/13 மொழி, ஆஃப்லைன் மற்றும் பாதுகாப்பு குறித்து என்னால் உதவ முடியும்.",
        "te" to "పాఠశాల/కోచింగ్, ఫీజు/UPI, పేరెంట్ లింక్, బ్యాకప్, థీమ్/13 భాషలు, ఆఫ్‌లైన్ మరియు భద్రత గురించి నేను సహాయం చేయగలను.",
        "kn" to "ಶಾಲೆ/ಕೋಚಿಂಗ್, ಶುಲ್ಕ/UPI, ಪೋಷಕರ ಲಿಂಕ್, ಬ್ಯಾಕಪ್, ಥೀಮ್/13 ಭಾಷೆಗಳು, ಆಫ್‌ಲೈನ್ ಮತ್ತು ಭದ್ರತೆ ಕುರಿತು ನಾನು ಉತ್ತರಿಸಬಲ್ಲೆ.",
        "ml" to "സ്കൂൾ/കോച്ചിംഗ്, ഫീസ്/UPI, രക്ഷിതാവ് ലിങ്ക്, ബാക്കപ്പ്, തീം/13 ഭാഷകൾ, ഓഫ്‌ലൈൻ, സുരക്ഷ എന്നിവയെക്കുറിച്ച് ഞാൻ സഹായിക്കാം.",
        "pa" to "ਮੈਂ ਸਕੂਲ/ਕੋਚਿੰਗ, ਫੀਸ/UPI, ਮਾਪੇ ਲਿੰਕ, ਬੈਕਅੱਪ, ਥੀਮ/13 ਭਾਸ਼ਾਵਾਂ, ਆਫ਼ਲਾਈਨ ਅਤੇ ਸੁਰੱਖਿਆ ਬਾਰੇ ਜਵਾਬ ਦੇ ਸਕਦਾ ਹਾਂ।",
        "or" to "ମୁଁ ସ୍କୁଲ/କୋଚିଂ, ଫି/UPI, ଅଭିଭାବକ ଲିଙ୍କ୍, ବ୍ୟାକଅପ୍, ଥିମ୍/13 ଭାଷା, ଅଫଲାଇନ୍ ଓ ସୁରକ୍ଷା ବିଷୟରେ ସାହାଯ୍ୟ କରିପାରିବି।",
        "as" to "মই বিদ্যালয়/কোচিং, ফীচ/UPI, অভিভাৱক লিংক, বেকআপ, থীম/১৩ ভাষা, অফলাইন আৰু সুৰক্ষা সম্পৰ্কে উত্তৰ দিব পাৰোঁ।",
        "ur" to "میں اسکول/کوچنگ موڈ، فیس/UPI، والدین لنک، بیک اپ، تھیمز/13 زبانیں، آف لائن سنک اور رازداری سے متعلق جواب دے سکتا ہوں۔"
    )

    private val titleByLang = mapOf(
        "en" to "Instant Help Assistant (Offline)",
        "hi" to "त्वरित सहायता चैटबॉट (ऑफ़लाइन)",
        "mr" to "त्वरित मदत चॅटबॉट (ऑफलाइन)",
        "gu" to "ઝડપી સહાય ચેટબોટ (ઓફલાઇન)",
        "bn" to "তাৎক্ষণিক সহায়তা চ্যাটবট (অফলাইন)",
        "ta" to "உடனடி உதவி சாட்பாட் (ஆஃப்லைன்)",
        "te" to "తక్షణ సహాయ చాట్‌బాట్ (ఆఫ్‌లైన్)",
        "kn" to "ತ್ವರಿತ ಸಹಾಯ ಚಾಟ್‌ಬಾಟ್ (ಆಫ್‌ಲೈನ್)",
        "ml" to "തൽക്ഷണ സഹായ ചാറ്റ്‌ബോട്ട് (ഓഫ്‌ലൈൻ)",
        "pa" to "ਤੁਰੰਤ ਸਹਾਇਤਾ ਚੈਟਬੌਟ (ਆਫ਼ਲਾਈਨ)",
        "or" to "ତୁରନ୍ତ ସହାୟତା ଚାଟବଟ୍ (ଅଫଲାଇନ୍)",
        "as" to "তাৎক্ষণিক সহায় চেটবট (অফলাইন)",
        "ur" to "فوری مدد چیٹ بوٹ (آف لائن)"
    )

    private val placeholderByLang = mapOf(
        "en" to "Ask a question (fees, backup, theme...)",
        "hi" to "सवाल लिखें (फ़ीस, बैकअप, थीम...)",
        "mr" to "प्रश्न लिहा (फी, बॅकअप, थीम...)",
        "gu" to "પ્રશ્ન લખો (ફી, બેકઅપ, થીમ...)",
        "bn" to "প্রশ্ন লিখুন (ফি, ব্যাকআপ, থিম...)",
        "ta" to "கேள்வி கேளுங்கள் (கட்டணம், தீம்...)",
        "te" to "ప్రశ్న అడగండి (ఫీజు, బ్యాకప్, థీమ్...)",
        "kn" to "ಪ್ರಶ್ನೆ ಕೇಳಿ (ಶುಲ್ಕ, ಬ್ಯಾಕಪ್, ಥೀಮ್...)",
        "ml" to "ചോദ്യം ചോദിക്കുക (ഫീസ്, തീം...)",
        "pa" to "ਸਵਾਲ ਲਿਖੋ (ਫੀਸ, ਬੈਕਅੱਪ, ਥੀਮ...)",
        "or" to "ପ୍ରଶ୍ନ ଲେଖନ୍ତୁ (ଫି, ବ୍ୟାକଅପ୍, ଥିମ୍...)",
        "as" to "প্ৰশ্ন লিখক (ফীচ, বেকআপ, থীম...)",
        "ur" to "سوال لکھیں (فیس، بیک اپ، تھیم...)"
    )

    fun title(langCode: String, isHindi: Boolean): String = localized(titleByLang, langCode, isHindi)
    fun greeting(langCode: String, isHindi: Boolean): String = localized(greetingByLang, langCode, isHindi)
    fun placeholder(langCode: String, isHindi: Boolean): String = localized(placeholderByLang, langCode, isHindi)
    fun questionText(item: SupportChatFaqItem, langCode: String, isHindi: Boolean): String =
        localized(item.questionByLang, langCode, isHindi)
    fun answerText(item: SupportChatFaqItem, langCode: String, isHindi: Boolean): String =
        localized(item.answerByLang, langCode, isHindi)

    fun answerQuery(query: String, langCode: String, isHindi: Boolean): String {
        val q = query.trim().lowercase()
        if (q.isBlank()) return greeting(langCode, isHindi)
        val matched = faqs.firstOrNull { faq ->
            faq.keywords.any { kw -> q.contains(kw.lowercase()) } ||
                faq.questionByLang.values.any { txt -> txt.lowercase().contains(q) }
        }
        return if (matched != null) {
            answerText(matched, langCode, isHindi)
        } else {
            localized(fallbackByLang, langCode, isHindi)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SupportFaqChatbotCard(
    isHindi: Boolean,
    modifier: Modifier = Modifier,
    langCode: String = RegionalLanguageRegistry.activeLanguageCode.value
) {
    val arch = AppTheme.architecture
    val palette = AppTheme.palette
    var inputText by remember { mutableStateOf("") }
    var messages by remember(langCode, isHindi) {
        mutableStateOf(
            listOf(
                SupportChatMessage(
                    id = 0,
                    isUser = false,
                    text = SupportFaqChatbotEngine.greeting(langCode, isHindi)
                )
            )
        )
    }

    fun sendQuestion(question: String, answer: String) {
        val nextId = (messages.lastOrNull()?.id ?: 0) + 1
        messages = (messages + SupportChatMessage(nextId, true, question) + SupportChatMessage(nextId + 1, false, answer)).takeLast(8)
    }

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("support_faq_chatbot_card"),
        intensity = GlassIntensity.Regular
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.SupportAgent,
                    contentDescription = null, // decorative
                    tint = palette.primary,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = SupportFaqChatbotEngine.title(langCode, isHindi),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SupportFaqChatbotEngine.faqs.forEach { faq ->
                    val qText = SupportFaqChatbotEngine.questionText(faq, langCode, isHindi)
                    GlassChip(
                        label = qText,
                        selected = false,
                        onClick = {
                            sendQuestion(
                                question = qText,
                                answer = SupportFaqChatbotEngine.answerText(faq, langCode, isHindi)
                            )
                        },
                        modifier = Modifier.testTag("support_faq_chip_${faq.id}")
                    )
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                messages.forEach { msg ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start
                    ) {
                        Surface(
                            shape = shapeForArchitecture(arch, arch.cornerSmallDp),
                            color = if (msg.isUser) palette.primaryContainer else palette.subtleSurface,
                            border = BorderStroke(1.dp, palette.border.copy(alpha = 0.5f)),
                            modifier = Modifier.widthIn(max = 300.dp)
                        ) {
                            Text(
                                text = msg.text,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (msg.isUser) palette.onPrimaryContainer else palette.textPrimary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                GlassTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    label = SupportFaqChatbotEngine.placeholder(langCode, isHindi),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("support_faq_input")
                )
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(48.dp)
                        .background(palette.primary, shapeForArchitecture(arch, arch.cornerButtonDp)),
                    contentAlignment = Alignment.Center
                ) {
                    IconButton(
                        onClick = {
                            val trimmed = inputText.trim()
                            if (trimmed.isNotEmpty()) {
                                val reply = SupportFaqChatbotEngine.answerQuery(trimmed, langCode, isHindi)
                                sendQuestion(trimmed, reply)
                                inputText = ""
                            }
                        },
                        modifier = Modifier.testTag("support_faq_send_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = SupportFaqChatbotEngine.title(langCode, isHindi),
                            tint = palette.onPrimary
                        )
                    }
                }
            }
        }
    }
}
