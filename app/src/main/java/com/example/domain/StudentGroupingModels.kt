package com.example.domain

/**
 * Optional school House & Club grouping tags persisted locally per organisation + school branch
 * via [com.example.data.cloud.OfflinePrefsStore] (Room v7 schema stays unchanged).
 */
enum class SchoolHouseOption(val id: String, val labelEn: String, val labelHi: String) {
    NONE("none", "Unassigned", "अनिर्धारित"),
    RED("red", "Red House (Shivaji)", "रेड हाउस (शिवाजी)"),
    BLUE("blue", "Blue House (Tagore)", "ब्लू हाउस (टैगोर)"),
    GREEN("green", "Green House (Raman)", "ग्रीन हाउस (रमन)"),
    YELLOW("yellow", "Yellow House (Teresa)", "येलो हाउस (टेरेसा)");

    companion object {
        fun fromId(id: String?): SchoolHouseOption =
            entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) } ?: NONE
    }
}

enum class SchoolClubOption(val id: String, val labelEn: String, val labelHi: String) {
    SCIENCE("science", "Science & Robotics", "विज्ञान व रोबोटिक्स"),
    CODING("coding", "Coding & Digital", "कोडिंग व डिजिटल"),
    SPORTS("sports", "Sports & Athletics", "खेलकूद व एथलेटिक्स"),
    ECO("eco", "Eco & Nature", "प्रकृति एवं इको क्लब"),
    DEBATE("debate", "Literary & Debate", "साहित्य व वाद-विवाद");

    companion object {
        fun fromId(id: String?): SchoolClubOption? =
            entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) }
    }
}

data class StudentGroupingRecord(
    val studentKey: String,
    val houseId: String = SchoolHouseOption.NONE.id,
    val clubIds: List<String> = emptyList(),
    val updatedAtMs: Long = 0L
)
