package com.example.domain

import java.util.Locale

enum class MessengerConversationKind(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String,
    val tagPrefix: String
) {
    GROUP("GROUP", "Group", "ग्रुप", "GRP:"),
    CHANNEL("CHANNEL", "Channel", "चैनल", "CHN:"),
    DESK("DESK", "Desk", "डेस्क", "DSK:");

    companion object {
        fun fromWire(raw: String?): MessengerConversationKind =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: GROUP
    }
}

data class MessengerConversation(
    val id: String,
    val kind: MessengerConversationKind,
    val title: String,
    val description: String = "",
    val channel: SuiteCommunityChannel = SuiteCommunityChannel.BATCH_OR_CLASS_GROUP,
    val groupTag: String,
    val adminOnlyPost: Boolean = false,
    val isCustom: Boolean = false,
    val createdByName: String = "",
    val createdAtMs: Long = 0L
)

data class SuiteUserProfile(
    val uid: String = "",
    val displayName: String = "",
    val phone: String = "",
    val address: String = "",
    val bio: String = "",
    val photoBase64: String = "",
    val updatedAtMs: Long = 0L
) {
    val completenessPercent: Int
        get() {
            var filled = 0
            if (displayName.isNotBlank()) filled += 1
            if (phone.isNotBlank()) filled += 1
            if (address.isNotBlank()) filled += 1
            if (bio.isNotBlank()) filled += 1
            if (photoBase64.isNotBlank()) filled += 1
            return (filled * 100) / 5
        }
}

data class AiChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val timestampMs: Long = 0L
)

object MessengerCatalogRules {
    fun buildConversationTag(kind: MessengerConversationKind, title: String, idSuffix: String): String {
        val slug = title
            .trim()
            .replace(Regex("[^A-Za-z0-9]+"), "")
            .take(16)
            .ifBlank { "Room" }
        val suffix = idSuffix.replace(Regex("[^A-Za-z0-9]"), "").take(4).ifBlank { "00" }
        return "${kind.tagPrefix}$slug$suffix"
    }

    fun normalizeTitle(raw: String): String = raw.trim().replace(Regex("\\s+"), " ").take(48)

    fun normalizeDescription(raw: String): String = raw.trim().take(160)

    fun isValidTitle(raw: String): Boolean = normalizeTitle(raw).length >= 2

    fun monogramFor(title: String): String =
        computeMonogramInitials(title, fallback = "CH", singleWordMaxClusters = 2)
            .uppercase(Locale.ROOT)
}
