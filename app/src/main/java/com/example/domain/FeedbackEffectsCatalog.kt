package com.example.domain

/**
 * Universal contextual micro-feedback & animation effects catalog.
 * Generates 520 distinct, deterministic effects (20 ERP domains x 26 actions)
 * covering celebrations, milestones, farewells/deletions, warnings, and sync states.
 */
enum class FeedbackEmotion {
    CELEBRATION,
    FAREWELL_SAD,
    SUCCESS,
    MILESTONE,
    WARNING,
    ERROR,
    INFO
}

enum class FeedbackParticleStyle {
    CONFETTI,
    SPARKLES,
    STARS,
    PETALS,
    HEARTS,
    RAINDROPS,
    FALLING_LEAVES,
    RIPPLE,
    PULSE,
    SHIELD_GLOW
}

data class FeedbackEffectSpec(
    val id: String,
    val domain: String,
    val action: String,
    val emotion: FeedbackEmotion,
    val particleStyle: FeedbackParticleStyle,
    val durationMs: Int,
    val particleCount: Int,
    val primaryColorHex: Long,
    val accentColorHex: Long,
    val labelEn: String,
    val labelHi: String
)

object FeedbackEffectsCatalog {

    val domains: List<String> = listOf(
        "STUDENT", "ATTENDANCE", "EXAM_PAPER", "REPORT_CARD", "FEES",
        "RECEIPT", "AI_CONNECTOR", "AI_CALLING", "SUBSCRIPTION", "ARCHIVE_3YR",
        "TRANSPORT", "PARENT_LINK", "STAFF", "TIMETABLE", "HOMEWORK",
        "NOTICE", "LIBRARY", "THEME", "LANGUAGE", "SECURITY"
    )

    private data class ActionTemplate(
        val code: String,
        val emotion: FeedbackEmotion,
        val style: FeedbackParticleStyle,
        val durationMs: Int,
        val particles: Int,
        val colorHex: Long,
        val accentHex: Long,
        val en: String,
        val hi: String
    )

    private val actions: List<ActionTemplate> = listOf(
        ActionTemplate("CREATED", FeedbackEmotion.CELEBRATION, FeedbackParticleStyle.CONFETTI, 1400, 36, 0xFF10B981, 0xFFF59E0B, "Created", "बनाया गया"),
        ActionTemplate("GENERATED", FeedbackEmotion.CELEBRATION, FeedbackParticleStyle.SPARKLES, 1600, 42, 0xFF6366F1, 0xFFFACC15, "Generated", "तैयार हुआ"),
        ActionTemplate("PUBLISHED", FeedbackEmotion.CELEBRATION, FeedbackParticleStyle.STARS, 1500, 34, 0xFF0EA5E9, 0xFF34D399, "Published", "प्रकाशित हुआ"),
        ActionTemplate("APPROVED", FeedbackEmotion.MILESTONE, FeedbackParticleStyle.PETALS, 1450, 30, 0xFF22C55E, 0xFFA7F3D0, "Approved", "स्वीकृत हुआ"),
        ActionTemplate("COMPLETED", FeedbackEmotion.CELEBRATION, FeedbackParticleStyle.CONFETTI, 1650, 48, 0xFF8B5CF6, 0xFFF472B6, "Completed", "पूर्ण हुआ"),
        ActionTemplate("MILESTONE", FeedbackEmotion.MILESTONE, FeedbackParticleStyle.STARS, 1800, 50, 0xFFEAB308, 0xFFF97316, "Milestone Reached", "बड़ा लक्ष्य पूरा"),
        ActionTemplate("PAYMENT_RECEIVED", FeedbackEmotion.CELEBRATION, FeedbackParticleStyle.SPARKLES, 1500, 38, 0xFF059669, 0xFFFBBF24, "Payment Recorded", "भुगतान दर्ज"),
        ActionTemplate("THANKED", FeedbackEmotion.SUCCESS, FeedbackParticleStyle.HEARTS, 1300, 22, 0xFFEC4899, 0xFFFDA4AF, "Acknowledged", "धन्यवाद दर्ज"),
        ActionTemplate("SAVED", FeedbackEmotion.SUCCESS, FeedbackParticleStyle.RIPPLE, 900, 14, 0xFF2563EB, 0xFF93C5FD, "Saved", "सहेजा गया"),
        ActionTemplate("UPDATED", FeedbackEmotion.SUCCESS, FeedbackParticleStyle.PULSE, 950, 16, 0xFF0284C7, 0xFF7DD3FC, "Updated", "अपडेट हुआ"),
        ActionTemplate("SYNCED", FeedbackEmotion.SUCCESS, FeedbackParticleStyle.SHIELD_GLOW, 1000, 18, 0xFF0D9488, 0xFF5EEAD4, "Synced", "सिंक हुआ"),
        ActionTemplate("EXPORTED", FeedbackEmotion.MILESTONE, FeedbackParticleStyle.SPARKLES, 1200, 26, 0xFF4F46E5, 0xFFA5B4FC, "Exported", "एक्सपोर्ट हुआ"),
        ActionTemplate("IMPORTED", FeedbackEmotion.MILESTONE, FeedbackParticleStyle.CONFETTI, 1350, 32, 0xFF7C3AED, 0xFFDDD6FE, "Loaded", "लोड हुआ"),
        ActionTemplate("PRINTED", FeedbackEmotion.SUCCESS, FeedbackParticleStyle.PETALS, 1250, 24, 0xFF0369A1, 0xFFBAE6FD, "Ready to Print", "प्रिंट के लिए तैयार"),
        ActionTemplate("SENT", FeedbackEmotion.SUCCESS, FeedbackParticleStyle.SPARKLES, 1100, 20, 0xFF14B8A6, 0xFF99F6E4, "Sent", "भेजा गया"),
        ActionTemplate("VERIFIED", FeedbackEmotion.SUCCESS, FeedbackParticleStyle.SHIELD_GLOW, 1150, 22, 0xFF16A34A, 0xFF86EFAC, "Verified", "जांचा गया"),
        ActionTemplate("LINKED", FeedbackEmotion.MILESTONE, FeedbackParticleStyle.HEARTS, 1300, 26, 0xFF9333EA, 0xFFE9D5FF, "Connected", "जुड़ गया"),
        ActionTemplate("BACKUP_DONE", FeedbackEmotion.MILESTONE, FeedbackParticleStyle.SHIELD_GLOW, 1450, 30, 0xFF047857, 0xFF6EE7B7, "Backup Safe", "बैकअप सुरक्षित"),
        ActionTemplate("STUDENT_LEFT", FeedbackEmotion.FAREWELL_SAD, FeedbackParticleStyle.FALLING_LEAVES, 1800, 24, 0xFF64748B, 0xFF94A3B8, "Farewell Recorded", "विदाई दर्ज"),
        ActionTemplate("DELETED", FeedbackEmotion.FAREWELL_SAD, FeedbackParticleStyle.RAINDROPS, 1500, 20, 0xFF475569, 0xFF94A3B8, "Removed", "हटाया गया"),
        ActionTemplate("CANCELLED", FeedbackEmotion.FAREWELL_SAD, FeedbackParticleStyle.FALLING_LEAVES, 1400, 18, 0xFF78716C, 0xFFA8A29E, "Cancelled", "रद्द किया गया"),
        ActionTemplate("ARCHIVED", FeedbackEmotion.INFO, FeedbackParticleStyle.FALLING_LEAVES, 1300, 18, 0xFF0F766E, 0xFF99F6E4, "Archived", "संग्रहीत हुआ"),
        ActionTemplate("REMINDER_DUE", FeedbackEmotion.WARNING, FeedbackParticleStyle.PULSE, 1100, 12, 0xFFD97706, 0xFFFDE68A, "Action Needed", "ध्यान दें"),
        ActionTemplate("QUOTA_ALERT", FeedbackEmotion.WARNING, FeedbackParticleStyle.RIPPLE, 1150, 14, 0xFFEA580C, 0xFFFED7AA, "Limit Warning", "सीमा चेतावनी"),
        ActionTemplate("FAILED", FeedbackEmotion.ERROR, FeedbackParticleStyle.RAINDROPS, 1200, 16, 0xFFDC2626, 0xFFFCA5A5, "Needs Retry", "पुनः प्रयास करें"),
        ActionTemplate("THEME_SWITCH", FeedbackEmotion.CELEBRATION, FeedbackParticleStyle.SPARKLES, 1100, 28, 0xFF8B5CF6, 0xFF38BDF8, "Look Applied", "नया लुक लागू")
    )

    val allEffects: List<FeedbackEffectSpec> by lazy {
        buildList(domains.size * actions.size) {
            domains.forEach { domain ->
                val prettyDomain = domain.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
                actions.forEach { act ->
                    add(
                        FeedbackEffectSpec(
                            id = "${domain}_${act.code}",
                            domain = domain,
                            action = act.code,
                            emotion = act.emotion,
                            particleStyle = act.style,
                            durationMs = act.durationMs,
                            particleCount = act.particles,
                            primaryColorHex = act.colorHex,
                            accentColorHex = act.accentHex,
                            labelEn = "$prettyDomain · ${act.en}",
                            labelHi = "$prettyDomain · ${act.hi}"
                        )
                    )
                }
            }
        }
    }

    private val byId: Map<String, FeedbackEffectSpec> by lazy { allEffects.associateBy { it.id } }

    fun find(domain: String, action: String): FeedbackEffectSpec =
        byId["${domain.uppercase()}_${action.uppercase()}"] ?: allEffects.first()

    fun findById(id: String): FeedbackEffectSpec =
        byId[id.uppercase()] ?: allEffects.first()
}
