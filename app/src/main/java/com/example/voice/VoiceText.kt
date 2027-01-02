package com.example.voice

import com.example.domain.RegionalLanguageRegistry

// Same order as voiceLanguages. The app's existing selector remains the only language control.
internal class VoicePhrase(text: String) {
    private val values = text.split('|')
    operator fun invoke(code: String): String =
        values.getOrNull(voiceLanguages.indexOf(code))?.takeIf { it.isNotBlank() } ?: values.first()
}

internal fun voiceCode(isHindi: Boolean): String {
    val code = com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value
    return if (code == "en" && isHindi) "hi" else code
}

internal object VoiceText {
    val mic = VoicePhrase("Dictate|बोलकर लिखें|बोलून लिहा|બોલીને લખો|বলে লিখুন|பேசி எழுதவும்|మాట్లాడి రాయండి|ಮಾತನಾಡಿ ಬರೆಯಿರಿ|പറഞ്ഞെഴുതുക|ਬੋਲ ਕੇ ਲਿਖੋ|କହି ଲେଖନ୍ତୁ|কৈ লিখক|بول کر لکھیں")
    val stop = VoicePhrase("Listening · Stop|सुन रहा हूँ · रोकें|ऐकत आहे · थांबा|સાંભળું છું · રોકો|শুনছি · থামুন|கேட்கிறது · நிறுத்து|వింటోంది · ఆపండి|ಕೇಳುತ್ತಿದೆ · ನಿಲ್ಲಿಸಿ|കേൾക്കുന്നു · നിർത്തുക|ਸੁਣ ਰਿਹਾ ਹਾਂ · ਰੋਕੋ|ଶୁଣୁଛି · ଅଟକାନ୍ତୁ|শুনি আছোঁ · ৰখাওক|سن رہا ہوں · روکیں")
    val insert = VoicePhrase("Insert|जोड़ें|जोडा|ઉમેરો|যোগ করুন|சேர்|జోడించు|ಸೇರಿಸಿ|ചേർക്കുക|ਜੋੜੋ|ଯୋଡ଼ନ୍ତୁ|যোগ কৰক|شامل کریں")
    val cancel = VoicePhrase("Cancel|रद्द करें|रद्द करा|રદ કરો|বাতিল|ரத்து|రద్దు|ರದ್ದು|റദ്ദാക്കുക|ਰੱਦ ਕਰੋ|ବାତିଲ|বাতিল|منسوخ")
    val unavailable = VoicePhrase("No offline speech result. Type instead.|ऑफ़लाइन आवाज़ नहीं मिली। टाइप करें।|आवाज मिळाला नाही. टाइप करा.|અવાજ મળ્યો નથી. લખો.|কথা বোঝা যায়নি। লিখুন।|குரல் கிடைக்கவில்லை. தட்டச்சு செய்க.|మాట అర్థం కాలేదు. టైప్ చేయండి.|ಧ್ವನಿ ಸಿಗಲಿಲ್ಲ. ಟೈಪ್ ಮಾಡಿ.|ശബ്ദം ലഭിച്ചില്ല. ടൈപ്പ് ചെയ്യുക.|ਆਵਾਜ਼ ਨਹੀਂ ਮਿਲੀ। ਲਿਖੋ।|ସ୍ୱର ମିଳିଲା ନାହିଁ। ଲେଖନ୍ତୁ।|মাত পোৱা নগ’ল। লিখক।|آواز نہیں ملی۔ ٹائپ کریں۔")
    val denied = VoicePhrase("Allow microphone access or type.|माइक की अनुमति दें या टाइप करें।|माइकची परवानगी द्या किंवा लिहा.|માઇકની મંજૂરી આપો અથવા લખો.|মাইকের অনুমতি দিন অথবা লিখুন।|மைக் அனுமதி தரவும் அல்லது எழுதவும்.|మైక్ అనుమతి ఇవ్వండి లేదా రాయండి.|ಮೈಕ್ ಅನುಮತಿಸಿ ಅಥವಾ ಬರೆಯಿರಿ.|മൈക്ക് അനുവദിക്കുക അല്ലെങ്കിൽ എഴുതുക.|ਮਾਈਕ ਦੀ ਇਜਾਜ਼ਤ ਦਿਓ ਜਾਂ ਲਿਖੋ।|ମାଇକ୍ ଅନୁମତି ଦିଅନ୍ତୁ କିମ୍ବା ଲେଖନ୍ତୁ।|মাইকৰ অনুমতি দিয়ক বা লিখক।|مائیک کی اجازت دیں یا لکھیں۔")
    val offline = VoicePhrase("Offline voice|ऑफ़लाइन आवाज़|ऑफलाइन आवाज|ઑફલાઇન અવાજ|অফলাইন ভয়েস|ஆஃப்லைன் குரல்|ఆఫ్‌లైన్ వాయిస్|ಆಫ್‌ಲೈನ್ ಧ್ವನಿ|ഓഫ്‌ലൈൻ ശബ്ദം|ਆਫਲਾਈਨ ਆਵਾਜ਼|ଅଫଲାଇନ ସ୍ୱର|অফলাইন মাত|آف لائن آواز")
    val download = VoicePhrase("Download|डाउनलोड करें|डाउनलोड करा|ડાઉનલોડ|ডাউনলোড|பதிவிறக்கு|డౌన్‌లోడ్|ಡೌನ್‌ಲೋಡ್|ഡൗൺലോഡ്|ਡਾਊਨਲੋਡ|ଡାଉନଲୋଡ୍|ডাউনলোড|ڈاؤن لوڈ")
    val removePack = VoicePhrase("Delete|हटाएँ|हटवा|કાઢો|মুছুন|நீக்கு|తొలగించు|ತೆಗೆದುಹಾಕಿ|നീക്കുക|ਮਿਟਾਓ|ହଟାନ୍ତୁ|মচক|حذف کریں")
    val failed = VoicePhrase("Model unavailable|मॉडल उपलब्ध नहीं|मॉडेल उपलब्ध नाही|મોડેલ ઉપલબ્ધ નથી|মডেল পাওয়া যায়নি|மாதிரி கிடைக்கவில்லை|మోడల్ అందుబాటులో లేదు|ಮಾದರಿ ಲಭ್ಯವಿಲ್ಲ|മോഡൽ ലഭ്യമല്ല|ਮਾਡਲ ਉਪਲਬਧ ਨਹੀਂ|ମଡେଲ ଉପଲବ୍ଧ ନାହିଁ|মডেল উপলব্ধ নহয়|ماڈل دستیاب نہیں")
    val drawer = VoicePhrase("Voice chat|वॉइस चैट|व्हॉइस चॅट|વૉઇસ ચેટ|ভয়েস চ্যাট|குரல் அரட்டை|వాయిస్ చాట్|ಧ್ವನಿ ಚಾಟ್|വോയ്സ് ചാറ്റ്|ਵੌਇਸ ਚੈਟ|ଭଏସ୍ ଚାଟ୍|ভইচ চেট|وائس چیٹ")
}
