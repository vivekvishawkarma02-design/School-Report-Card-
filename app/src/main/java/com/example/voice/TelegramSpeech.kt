package com.example.voice

// TelegramMessenger/TinyASR models.json, fetched at a fixed revision. English uses v11.
internal data class SpeechGroup(val codes: List<String>, val speech: ModelPack) {
    val directory get() = codes.first()
}

internal object TelegramSpeech {
    private const val BASE = "https://huggingface.co/TelegramMessenger/TinyASR/resolve/cff162d1ec1a8cd3bd18ad1ac893c5718f9a4f98/models/"

    private fun packed(name: String, size: Long, compressedHash: String, rawHash: String) =
        ModelPack(BASE + name, rawHash, size, compressedHash)

    val vad = packed("silero_vad.onnx.gz", 1936861L,
            "4f4fd094f7d05a852d037c5c190c91fd2c0b87047f4f788da63ad7322e7fbc13",
            "f6f4407b41e05e277e7f5cfd9b9ae957b1dfe763c6076a934734c0b448e09b31")
    val groups = listOf(
        SpeechGroup("hi mr ur".split(" "), packed("hi-mr-ur.tzf.gz", 31845582L,
            "e3e961db0dfb0fc7508b70015280a1e7aae97d5a458840ca08b7d475e59a94ed",
            "8b936c34c4aa1857425c016e5e304db87419129d3509835fd539ade5ddd4a133")),
        SpeechGroup("en".split(" "), packed("en.tzf.gz", 35370459L,
            "90099a89382206519d84202a902d818cac6779187932e2b1f4571c48ba314574",
            "23bdcaa1fa8d67162e9445edf5940ab615dd761c69729337292efb5453e732bb")),
        SpeechGroup("bn".split(" "), packed("bn.tzf.gz", 35834382L,
            "acf676cdf33b97072f83224a5af7af105f1a4d86d7e448b6a4afc5d387cba791",
            "4ffebaba81f6b29ea4a17e36c7027469b582ef53bd813c640176db3418bb8d04")),
        SpeechGroup("gu pa or as".split(" "), packed("gu-bn-pa-si-or-as.tzf.gz", 38290793L,
            "5199fb8981ed019731d7baa1b078043607814b9c10ee76f0ef741a4583d9c83d",
            "51e11a0bd0b8f4d5ca1f5fd30211fb9f5f06e9de6a19a7a14af079e7c96bbab1")),
        SpeechGroup("ta te kn ml".split(" "), packed("ta-te-kn-ml.tzf.gz", 38749394L,
            "650a602c38c3472f0edc7aed79419fa059dc1b8887dc2e49e2333503add04853",
            "f00f25e36f8c93b2fa5dc013551082da6084efc23154eab9f60aaf35500659e4"))
    )

    fun group(code: String): SpeechGroup = groups.first { code in it.codes }
    fun language(code: String) = if (code == "en") "en-US" else code

    // Recognition hints are local. No contact, student, school or payment records are sent.
    fun hints(code: String): String = when (code) {
        "hi", "mr" -> "विद्यालय उपस्थिति गृहकार्य अभिभावक शुल्क परीक्षा प्रगति पत्र छात्रवृत्ति"
        "ur" -> "اسکول حاضری ہوم ورک فیس امتحان رپورٹ کارڈ"
        "bn" -> "বিদ্যালয় উপস্থিতি বাড়ির কাজ পরীক্ষা অভিভাবক"
        "gu" -> "શાળા હાજરી ગૃહકાર્ય વાલી પરીક્ષા"
        "ta" -> "பள்ளி வருகை வீட்டுப்பாடம் தேர்வு மதிப்பெண்"
        "te" -> "పాఠశాల హాజరు ఇంటిపని పరీక్ష ఫీజు"
        "kn" -> "ಶಾಲೆ ಹಾಜರಾತಿ ಮನೆಕೆಲಸ ಪರೀಕ್ಷೆ ಪೋಷಕರು"
        "ml" -> "സ്കൂൾ ഹാജർ ഗൃഹപാഠം പരീക്ഷ രക്ഷിതാവ്"
        "pa" -> "ਸਕੂਲ ਹਾਜ਼ਰੀ ਘਰ ਦਾ ਕੰਮ ਪ੍ਰੀਖਿਆ ਮਾਪੇ"
        "or" -> "ବିଦ୍ୟାଳୟ ଉପସ୍ଥାନ ଗୃହକାର୍ଯ୍ୟ ପରୀକ୍ଷା"
        "as" -> "বিদ্যালয় উপস্থিতি ঘৰৰ কাম পৰীক্ষা অভিভাৱক"
        else -> "attendance homework guardian assessment tuition report card"
    } + " UDISE PTM NCERT CBSE"
}
