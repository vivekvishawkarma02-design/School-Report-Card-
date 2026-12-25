package com.example.domain

import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import java.util.Locale

/**
 * TASK Q1-c: Student & Staff ID Card Models, CR80 Geometry, Duplex Page Ordering,
 * Per-School Print Settings, and Privacy Guard.
 *
 * Pure Kotlin models with zero Android UI dependencies so geometry, duplex mirroring,
 * privacy scrubbing, and settings serialization can be unit-tested directly.
 */

enum class IdCardTemplate(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String,
    val descEn: String,
    val descHi: String
) {
    CLASSIC(
        wireValue = "CLASSIC",
        labelEn = "Classic",
        labelHi = "क्लासिक (Classic)",
        descEn = "Traditional header band with gold rule, framed photo, and structured table.",
        descHi = "पारंपरिक हेडर पट्टी, सुनहरी रेखा और सुव्यवस्थित विवरण तालिका।"
    ),
    MODERN_BAND(
        wireValue = "MODERN_BAND",
        labelEn = "Modern Band",
        labelHi = "मॉडर्न बैंड (Modern)",
        descEn = "Bold dual-tone header + accent stripe with elevated badge and modern typography.",
        descHi = "आकर्षक डबल-टोन हेडर, साइड पट्टी और आधुनिक बैज डिज़ाइन।"
    ),
    MINIMAL(
        wireValue = "MINIMAL",
        labelEn = "Minimal",
        labelHi = "मिनिमल (Minimal)",
        descEn = "Clean ink-saving white layout with crisp accent divider and high contrast.",
        descHi = "स्याही बचाने वाला साफ़ सफेद डिज़ाइन और स्पष्ट अक्षर।"
    ),
    ROYAL_CREST_SPLIT(
        wireValue = "ROYAL_CREST_SPLIT",
        labelEn = "Crest Split",
        labelHi = "क्रेस्ट स्प्लिट",
        descEn = "Light tinted crest header with side ribbon strip and high-contrast solid footer band.",
        descHi = "हल्का टिंटेड शीर्ष हेडर, साइड रिबन पट्टी और गहरी आधार पट्टी।"
    );

    companion object {
        fun fromWire(raw: String?): IdCardTemplate =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: CLASSIC
    }
}

enum class IdCardOrientation(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String,
    val a4Cols: Int,
    val a4Rows: Int
) {
    PORTRAIT(
        wireValue = "PORTRAIT",
        labelEn = "Portrait (Vertical • 8/A4)",
        labelHi = "पोर्ट्रेट (खड़ा • 8 कार्ड/A4)",
        a4Cols = 2,
        a4Rows = 4
    ),
    LANDSCAPE(
        wireValue = "LANDSCAPE",
        labelEn = "Landscape (Horizontal • 10/A4)",
        labelHi = "लैंडस्केप (आड़ा • 10 कार्ड/A4)",
        a4Cols = 2,
        a4Rows = 5
    );

    val cardsPerA4Page: Int get() = a4Cols * a4Rows

    companion object {
        fun fromWire(raw: String?): IdCardOrientation =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: PORTRAIT
    }
}

enum class IdCardPaperMode(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String
) {
    A4_GRID_WITH_CROP_MARKS(
        wireValue = "A4_GRID_WITH_CROP_MARKS",
        labelEn = "A4 Sheet (Grid + Crop Marks)",
        labelHi = "A4 शीट (ग्रिड व कटिंग निशान)"
    ),
    SINGLE_CARD_CR80(
        wireValue = "SINGLE_CARD_CR80",
        labelEn = "Single Card CR80 (85.6 × 54 mm)",
        labelHi = "सिंगल कार्ड CR80 (कार्ड प्रिंटर)"
    );

    companion object {
        fun fromWire(raw: String?): IdCardPaperMode =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: A4_GRID_WITH_CROP_MARKS
    }
}

enum class IdCardSideMode(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String
) {
    FRONT_AND_BACK_DUPLEX(
        wireValue = "FRONT_AND_BACK_DUPLEX",
        labelEn = "Front + Back (Duplex)",
        labelHi = "आगे और पीछे दोनों (डबल साइड)"
    ),
    FRONT_ONLY(
        wireValue = "FRONT_ONLY",
        labelEn = "Front Only",
        labelHi = "केवल आगे का भाग"
    );

    val includesBackSide: Boolean get() = this == FRONT_AND_BACK_DUPLEX

    companion object {
        fun fromWire(raw: String?): IdCardSideMode =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: FRONT_AND_BACK_DUPLEX
    }
}

enum class IdCardDuplexFlipEdge(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String
) {
    LONG_EDGE(
        wireValue = "LONG_EDGE",
        labelEn = "Flip on Long Edge (Left ↔ Right)",
        labelHi = "लंबे किनारे से पलटें (बाएँ ↔ दाएँ)"
    ),
    SHORT_EDGE(
        wireValue = "SHORT_EDGE",
        labelEn = "Flip on Short Edge (Top ↔ Bottom)",
        labelHi = "छोटे किनारे से पलटें (ऊपर ↔ नीचे)"
    );

    companion object {
        fun fromWire(raw: String?): IdCardDuplexFlipEdge =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: LONG_EDGE
    }
}

enum class IdCardPhotoShape(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String
) {
    ROUNDED(
        wireValue = "ROUNDED",
        labelEn = "Rounded Photo",
        labelHi = "गोल कोने (Rounded)"
    ),
    SQUARE(
        wireValue = "SQUARE",
        labelEn = "Square Photo",
        labelHi = "चौकोर कोने (Square)"
    );

    companion object {
        fun fromWire(raw: String?): IdCardPhotoShape =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: ROUNDED
    }
}

enum class IdCardAccentPreset(
    val hex: String,
    val labelEn: String,
    val labelHi: String
) {
    ROYAL_NAVY("#1E3A5F", "Royal Navy", "नेवी नीला"),
    INDIGO_BLUE("#1D4ED8", "Indigo Blue", "इंडिगो नीला"),
    EMERALD_GREEN("#15803D", "Emerald Green", "गहरा हरा"),
    MAROON_CREST("#881337", "Maroon Crest", "मैरून"),
    TEAL_SLATE("#0F766E", "Teal Slate", "टील");

    companion object {
        fun normalizeHex(raw: String?): String {
            val cleaned = raw?.trim().orEmpty()
            if (cleaned.matches(Regex("^#[0-9A-Fa-f]{6}$"))) {
                return cleaned.uppercase(Locale.US)
            }
            return ROYAL_NAVY.hex
        }
    }
}

/**
 * Per-school ID card print configuration stored in existing settings storage ([OfflinePrefsStore]).
 *
 * Privacy defaults:
 * - [showStudentMobile] and [showStaffMobile] are OFF (`false`) by default.
 * - [showQrZone] is strictly locked OFF (`false`) in Q1-c ("Coming with Transport").
 */
data class IdCardPrintSettings(
    val template: IdCardTemplate = IdCardTemplate.CLASSIC,
    val orientation: IdCardOrientation = IdCardOrientation.PORTRAIT,
    val paperMode: IdCardPaperMode = IdCardPaperMode.A4_GRID_WITH_CROP_MARKS,
    val sideMode: IdCardSideMode = IdCardSideMode.FRONT_AND_BACK_DUPLEX,
    val duplexFlipEdge: IdCardDuplexFlipEdge = IdCardDuplexFlipEdge.LONG_EDGE,
    val photoShape: IdCardPhotoShape = IdCardPhotoShape.ROUNDED,
    val accentColorHex: String = IdCardAccentPreset.ROYAL_NAVY.hex,
    val showFatherGuardianName: Boolean = true,
    val showDob: Boolean = true,
    val showStudentMobile: Boolean = false,
    val showStaffMobile: Boolean = false,
    val showBloodGroupIfPresent: Boolean = true,
    val showBackStudentAddress: Boolean = true,
    val showBackEmergencyPhones: Boolean = true,
    val showBackReturnLine: Boolean = true,
    val showPrincipalSignature: Boolean = true,
    val showCropMarksOnA4: Boolean = true,
    val validityTextOverride: String = "",
    val backInstructionsText: String = "",
    val schoolTagline: String = "",
    val showBackSchoolEmail: Boolean = false,
    val showQrZone: Boolean = false
) {
    /**
     * In Q1-c the QR verification zone is always OFF (reserved for Transport Chapter 5).
     */
    val effectiveQrZoneEnabled: Boolean
        get() = false

    fun enforceQ1cInvariants(): IdCardPrintSettings = copy(
        accentColorHex = IdCardAccentPreset.normalizeHex(accentColorHex),
        validityTextOverride = IdCardPrivacyGuard.scrubSensitiveIdPatterns(validityTextOverride).take(60),
        backInstructionsText = IdCardPrivacyGuard.scrubSensitiveIdPatterns(backInstructionsText).take(160),
        schoolTagline = IdCardPrivacyGuard.scrubSensitiveIdPatterns(schoolTagline).take(80),
        showQrZone = false
    )

    fun resolvedValidityLine(session: String, isHindi: Boolean = false): String {
        val custom = IdCardPrivacyGuard.scrubSensitiveIdPatterns(validityTextOverride).trim()
        if (custom.isNotEmpty()) return custom
        val cleanSession = session.trim().ifBlank { "2026-27" }
        return if (isHindi) {
            "सत्र $cleanSession • Session $cleanSession"
        } else {
            "Session $cleanSession"
        }
    }

    fun resolvedBackReturnLine(): String =
        "मिलने पर कृपया विद्यालय में लौटाएँ • If found, please return to the school"

    fun resolvedBackInstructionsLine(): String {
        val custom = IdCardPrivacyGuard.scrubSensitiveIdPatterns(backInstructionsText).trim()
        if (custom.isNotEmpty()) return custom
        return "यह कार्ड विद्यालय समय में साथ रखना अनिवार्य है। • Carry this card daily during school hours."
    }
}

enum class IdCardSubjectKind {
    STUDENT,
    STAFF
}

/**
 * Unified, privacy-sanitized card payload for both Students and Staff/Teachers.
 * Never carries Aadhaar, PAN, or government document numbers.
 */
data class IdCardSubjectData(
    val kind: IdCardSubjectKind,
    val uniqueId: String,
    val fullName: String,
    val badgeCodeLabel: String, // e.g. "Adm: 1024" or "Staff: T-04"
    val primaryRoleOrClassLine: String, // e.g. "Class: 6th - A (Roll 12)" or "Designation: Senior Teacher"
    val secondaryLineLabel: String, // e.g. "Father / पिता:" or "Subjects / विषय:"
    val secondaryLineValue: String,
    val dob: String = "",
    val bloodGroup: String = "",
    val mobile: String = "",
    val emergencyPhone: String = "",
    val residentialAddress: String = "",
    val transportBadge: String = "",
    val session: String = "",
    val photoBase64: String = ""
) {
    val hasPhoto: Boolean
        get() = photoBase64.trim().isNotEmpty()

    companion object {
        fun fromStudent(
            student: StudentEntity,
            defaultSession: String,
            bloodGroupIfKnown: String = ""
        ): IdCardSubjectData {
            val cleanName = IdCardPrivacyGuard.scrubSensitiveIdPatterns(student.name).ifBlank { "Student" }
            val cleanAdm = IdCardPrivacyGuard.scrubSensitiveIdPatterns(student.admNo).ifBlank { "-" }
            val classSec = listOf(student.className.trim(), student.section.trim())
                .filter { it.isNotEmpty() }
                .joinToString("-")
                .ifBlank { "-" }
            val rollPart = if (student.rollNo > 0) " (Roll ${student.rollNo})" else ""
            val guardian = IdCardPrivacyGuard.scrubSensitiveIdPatterns(
                student.fatherName.ifBlank { student.motherName }
            )
            val cleanAddress = IdCardPrivacyGuard.scrubSensitiveIdPatterns(student.address)
            val primaryMobile = IdCardPrivacyGuard.scrubNonPhoneSecretPatterns(student.mobile)
            val secondaryMobile = IdCardPrivacyGuard.scrubNonPhoneSecretPatterns(student.secondMobile)
            val combinedPhones = listOf(primaryMobile, secondaryMobile)
                .filter { it.isNotBlank() }
                .distinct()
                .joinToString(" / ")

            return IdCardSubjectData(
                kind = IdCardSubjectKind.STUDENT,
                uniqueId = "stu_${student.id}_${cleanAdm}",
                fullName = cleanName,
                badgeCodeLabel = "ADM: $cleanAdm",
                primaryRoleOrClassLine = "$classSec$rollPart",
                secondaryLineLabel = "Father / Guardian",
                secondaryLineValue = guardian.ifBlank { "-" },
                dob = IdCardPrivacyGuard.scrubSensitiveIdPatterns(student.dob),
                bloodGroup = IdCardPrivacyGuard.scrubBloodGroup(bloodGroupIfKnown),
                mobile = primaryMobile,
                emergencyPhone = combinedPhones,
                residentialAddress = cleanAddress,
                transportBadge = if (student.usesTransport) {
                    IdCardPrivacyGuard.scrubSensitiveIdPatterns(
                        student.transportRouteName.ifBlank { "School Bus" }
                    )
                } else {
                    ""
                },
                session = student.session.ifBlank { defaultSession },
                photoBase64 = student.photoBase64
            )
        }

        fun fromTeacherAndSalaryProfile(
            teacher: TeacherProfile?,
            salaryProfile: StaffSalaryProfileRecord?,
            defaultSession: String,
            bloodGroupIfKnown: String = ""
        ): IdCardSubjectData {
            val rawId = teacher?.id?.takeIf { it.isNotBlank() }
                ?: salaryProfile?.staffId?.takeIf { it.isNotBlank() }
                ?: salaryProfile?.id.orEmpty()
            val rawName = teacher?.name?.takeIf { it.isNotBlank() }
                ?: salaryProfile?.staffName.orEmpty()
            val cleanName = IdCardPrivacyGuard.scrubSensitiveIdPatterns(rawName).ifBlank { "Staff Member" }
            val designation = IdCardPrivacyGuard.scrubSensitiveIdPatterns(
                salaryProfile?.designation?.takeIf { it.isNotBlank() }
                    ?: if (teacher != null) "Teacher / शिक्षक" else "Staff / स्टाफ़"
            )
            val staffCode = formatStaffCode(rawId)
            val subjectsOrJoining = when {
                teacher != null && teacher.subjects.isNotEmpty() ->
                    IdCardPrivacyGuard.scrubSensitiveIdPatterns(teacher.subjects.take(3).joinToString(", "))
                !salaryProfile?.joiningDateIso.isNullOrBlank() ->
                    "Joined: ${IdCardPrivacyGuard.scrubSensitiveIdPatterns(salaryProfile.joiningDateIso)}"
                else -> designation
            }
            val secondaryLabel = when {
                teacher != null && teacher.subjects.isNotEmpty() -> "Subjects / विषय"
                !salaryProfile?.joiningDateIso.isNullOrBlank() -> "Joining / नियुक्ति"
                else -> "Department / विभाग"
            }

            return IdCardSubjectData(
                kind = IdCardSubjectKind.STAFF,
                uniqueId = "staff_${rawId.ifBlank { cleanName }}",
                fullName = cleanName,
                badgeCodeLabel = if (staffCode.isNotBlank()) "ID: $staffCode" else "STAFF",
                primaryRoleOrClassLine = designation,
                secondaryLineLabel = secondaryLabel,
                secondaryLineValue = subjectsOrJoining.ifBlank { "-" },
                dob = IdCardPrivacyGuard.scrubSensitiveIdPatterns(teacher?.dob.orEmpty()),
                bloodGroup = IdCardPrivacyGuard.scrubBloodGroup(bloodGroupIfKnown),
                mobile = IdCardPrivacyGuard.scrubNonPhoneSecretPatterns(teacher?.mobile.orEmpty()),
                emergencyPhone = IdCardPrivacyGuard.scrubNonPhoneSecretPatterns(teacher?.mobile.orEmpty()),
                residentialAddress = "",
                transportBadge = "",
                session = defaultSession,
                photoBase64 = teacher?.photoBase64.orEmpty()
            )
        }

        fun formatStaffCode(rawId: String): String {
            val clean = rawId.trim()
            if (clean.isEmpty()) return ""
            val withoutPrefix = clean
                .removePrefix("salprof_")
                .removePrefix("teacher_")
                .removePrefix("staff_")
                .trim()
            if (withoutPrefix.isEmpty()) return ""
            // If it looks like a compact human code (<= 10 chars, no long hex UUID), keep it uppercase
            return if (withoutPrefix.length <= 10) {
                withoutPrefix.uppercase(Locale.US)
            } else {
                "STF-${withoutPrefix.take(6).uppercase(Locale.US)}"
            }
        }
    }
}

/**
 * Privacy guard ensuring Aadhaar, PAN, or government document numbers are NEVER printed on any ID card.
 */
object IdCardPrivacyGuard {
    // 12-digit Aadhaar (grouped by 4 or contiguous 12 digits starting 2-9)
    private val aadhaarSpacedRegex = Regex("\\b[2-9]\\d{3}[\\s\\-]\\d{4}[\\s\\-]\\d{4}\\b")
    private val aadhaarContiguousRegex = Regex("(?<!\\d)[2-9]\\d{11}(?!\\d)")
    // Indian PAN (5 letters, 4 digits, 1 letter)
    private val panRegex = Regex("\\b[A-Z]{5}[0-9]{4}[A-Z]\\b", RegexOption.IGNORE_CASE)
    // Explicit Aadhaar/PAN/Doc labels followed by token
    private val labeledDocRegex = Regex(
        "(?i)\\b(?:aadhaar|aadhar|uidai|pan\\s*no|pan\\s*card|आधार|पैन)\\s*[:\\-#=]?\\s*[A-Z0-9\\-\\s]{4,18}"
    )

    private val validBloodGroups = setOf(
        "A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-",
        "A1+", "A1-", "A2+", "A2-", "A1B+", "A1B-"
    )

    fun scrubSensitiveIdPatterns(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return raw
            .replace(labeledDocRegex, "")
            .replace(aadhaarSpacedRegex, "")
            .replace(aadhaarContiguousRegex, "")
            .replace(panRegex, "")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
    }

    fun scrubNonPhoneSecretPatterns(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return raw
            .replace(aadhaarSpacedRegex, "")
            .replace(aadhaarContiguousRegex, "")
            .replace(panRegex, "")
            .trim()
    }

    fun scrubBloodGroup(raw: String?): String {
        val cleaned = raw?.trim()?.uppercase(Locale.US).orEmpty()
        return if (cleaned in validBloodGroups) cleaned else ""
    }
}

/**
 * Pure 2D bounding box in PDF points (`1 pt = 1/72 inch`).
 */
data class PdfBoxPt(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f

    fun intersects(other: PdfBoxPt, epsilonPt: Float = 0.25f): Boolean {
        return (left + epsilonPt < other.right - epsilonPt) &&
            (right - epsilonPt > other.left + epsilonPt) &&
            (top + epsilonPt < other.bottom - epsilonPt) &&
            (bottom - epsilonPt > other.top + epsilonPt)
    }

    fun contains(inner: PdfBoxPt, epsilonPt: Float = 0.5f): Boolean {
        return inner.left >= left - epsilonPt &&
            inner.top >= top - epsilonPt &&
            inner.right <= right + epsilonPt &&
            inner.bottom <= bottom + epsilonPt
    }
}

data class CropMarkLinePt(
    val x1: Float,
    val y1: Float,
    val x2: Float,
    val y2: Float
)

data class A4CardSlotPlacement(
    val slotIndex: Int,
    val row: Int,
    val col: Int,
    val cardBox: PdfBoxPt,
    val cropMarks: List<CropMarkLinePt>
)

/**
 * Canonical CR80 card layout map (`153.07 × 242.65 pt` Portrait or `242.65 × 153.07 pt` Landscape)
 * used both for actual PDF drawing and for deterministic unit-test verification of non-overlapping boxes.
 */
data class IdCardCanonicalLayout(
    val orientation: IdCardOrientation,
    val cardBounds: PdfBoxPt,
    val headerBox: PdfBoxPt,
    val logoBox: PdfBoxPt,
    val headerTextBox: PdfBoxPt,
    val photoBox: PdfBoxPt,
    val badgePillBox: PdfBoxPt,
    val nameBox: PdfBoxPt,
    val detailRowBoxes: List<PdfBoxPt>,
    val qrReservedBox: PdfBoxPt,
    val footerBox: PdfBoxPt,
    val signatureBox: PdfBoxPt
)

/**
 * Pure geometry & duplex page-ordering engine for CR80 ID cards on A4 and single-card pages.
 */
object IdCardLayoutEngine {
    const val MM_TO_PT = 72f / 25.4f // 2.8346457 pt/mm
    const val CR80_LONG_MM = 85.6f
    const val CR80_SHORT_MM = 54.0f

    const val CR80_LONG_PT = 242.65f  // 85.6 mm * 72 / 25.4
    const val CR80_SHORT_PT = 153.07f // 54.0 mm * 72 / 25.4

    const val A4_W_PT = 595
    const val A4_H_PT = 842

    fun canonicalCardWidthPt(orientation: IdCardOrientation): Float =
        if (orientation == IdCardOrientation.PORTRAIT) CR80_SHORT_PT else CR80_LONG_PT

    fun canonicalCardHeightPt(orientation: IdCardOrientation): Float =
        if (orientation == IdCardOrientation.PORTRAIT) CR80_LONG_PT else CR80_SHORT_PT

    fun singleCardPageWidthPt(orientation: IdCardOrientation): Int =
        if (orientation == IdCardOrientation.PORTRAIT) 153 else 243

    fun singleCardPageHeightPt(orientation: IdCardOrientation): Int =
        if (orientation == IdCardOrientation.PORTRAIT) 243 else 153

    /**
     * Computes the total number of PDF pages generated for [subjectCount] cards.
     */
    fun computeTotalPdfPages(
        subjectCount: Int,
        orientation: IdCardOrientation,
        paperMode: IdCardPaperMode,
        sideMode: IdCardSideMode
    ): Int {
        if (subjectCount <= 0) return 1
        val frontSheetCount = when (paperMode) {
            IdCardPaperMode.SINGLE_CARD_CR80 -> subjectCount
            IdCardPaperMode.A4_GRID_WITH_CROP_MARKS ->
                (subjectCount + orientation.cardsPerA4Page - 1) / orientation.cardsPerA4Page
        }
        return if (sideMode.includesBackSide) frontSheetCount * 2 else frontSheetCount
    }

    /**
     * Maps a front-side grid position `(row, col)` to its corresponding back-side `(row, col)`
     * so that duplex printing lines up each card's back directly behind its front.
     *
     * - [IdCardDuplexFlipEdge.LONG_EDGE]: Paper flips left-to-right across the vertical axis ->
     *   columns mirror (`col_back = (cols - 1) - col_front`), row stays the same.
     * - [IdCardDuplexFlipEdge.SHORT_EDGE]: Paper flips top-to-bottom across the horizontal axis ->
     *   rows mirror (`row_back = (rows - 1) - row_front`), column stays the same.
     */
    fun mapFrontToBackGridSlot(
        frontRow: Int,
        frontCol: Int,
        totalRows: Int,
        totalCols: Int,
        flipEdge: IdCardDuplexFlipEdge
    ): Pair<Int, Int> {
        return when (flipEdge) {
            IdCardDuplexFlipEdge.LONG_EDGE ->
                frontRow to (totalCols - 1 - frontCol).coerceIn(0, totalCols - 1)
            IdCardDuplexFlipEdge.SHORT_EDGE ->
                (totalRows - 1 - frontRow).coerceIn(0, totalRows - 1) to frontCol
        }
    }

    /**
     * Computes A4 card slot placements (2×4 = 8 for Portrait, 2×5 = 10 for Landscape)
     * preserving the exact CR80 aspect ratio (`54.0 : 85.6`) and generating L-shaped crop marks
     * outside each card corner.
     */
    fun computeA4GridPlacements(
        orientation: IdCardOrientation
    ): List<A4CardSlotPlacement> {
        val cols = orientation.a4Cols
        val rows = orientation.a4Rows
        val gapX = 14f
        val gapY = 10f

        // For Landscape (2x5): 2 * 242.65 + 14 = 499.3 pt (< 595 pt); 5 * 153.07 + 40 = 805.35 pt (< 842 pt)
        // -> fits at 100% 1:1 CR80 size!
        // For Portrait (2x4): 4 rows on A4 (842 pt tall with header/footer clearance) -> height 190.4 pt,
        // width 190.4 * (54.0 / 85.6) = 120.1 pt (exact CR80 aspect ratio 1 : 1.585185).
        val slotW: Float
        val slotH: Float
        if (orientation == IdCardOrientation.LANDSCAPE) {
            slotW = CR80_LONG_PT
            slotH = CR80_SHORT_PT
        } else {
            slotH = 190.4f
            slotW = slotH * (CR80_SHORT_PT / CR80_LONG_PT)
        }

        val totalGridW = cols * slotW + (cols - 1) * gapX
        val totalGridH = rows * slotH + (rows - 1) * gapY
        val startX = (A4_W_PT - totalGridW) / 2f
        val startY = ((A4_H_PT - 14f) - totalGridH) / 2f

        val placements = ArrayList<A4CardSlotPlacement>(cols * rows)
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val idx = r * cols + c
                val left = startX + c * (slotW + gapX)
                val top = startY + r * (slotH + gapY)
                val box = PdfBoxPt(left, top, left + slotW, top + slotH)
                placements.add(
                    A4CardSlotPlacement(
                        slotIndex = idx,
                        row = r,
                        col = c,
                        cardBox = box,
                        cropMarks = buildCornerCropMarks(box, offsetPt = 2f, lengthPt = 5f)
                    )
                )
            }
        }
        return placements
    }

    fun buildCornerCropMarks(
        box: PdfBoxPt,
        offsetPt: Float = 2f,
        lengthPt: Float = 5f
    ): List<CropMarkLinePt> {
        val l = box.left
        val r = box.right
        val t = box.top
        val b = box.bottom
        return listOf(
            // Top-Left corner (horizontal + vertical)
            CropMarkLinePt(l - offsetPt - lengthPt, t, l - offsetPt, t),
            CropMarkLinePt(l, t - offsetPt - lengthPt, l, t - offsetPt),
            // Top-Right corner
            CropMarkLinePt(r + offsetPt, t, r + offsetPt + lengthPt, t),
            CropMarkLinePt(r, t - offsetPt - lengthPt, r, t - offsetPt),
            // Bottom-Left corner
            CropMarkLinePt(l - offsetPt - lengthPt, b, l - offsetPt, b),
            CropMarkLinePt(l, b + offsetPt, l, b + offsetPt + lengthPt),
            // Bottom-Right corner
            CropMarkLinePt(r + offsetPt, b, r + offsetPt + lengthPt, b),
            CropMarkLinePt(r, b + offsetPt, r, b + offsetPt + lengthPt)
        )
    }

    /**
     * Builds the canonical front-card layout boxes for [orientation] and [detailRowCount]
     * so every element (header, photo, badge, name, detail rows, optional QR zone, and footer/signature)
     * is strictly inside [cardBounds] and non-overlapping.
     */
    fun buildCanonicalFrontLayout(
        orientation: IdCardOrientation,
        detailRowCount: Int = 5
    ): IdCardCanonicalLayout {
        val rowsCount = detailRowCount.coerceIn(1, 6)
        return if (orientation == IdCardOrientation.PORTRAIT) {
            // Canonical Portrait: 153.07 x 242.65 pt
            val w = CR80_SHORT_PT
            val h = CR80_LONG_PT
            val cardBounds = PdfBoxPt(0f, 0f, w, h)
            val headerBox = PdfBoxPt(0f, 0f, w, 42f)
            val logoBox = PdfBoxPt(6f, 6f, 32f, 32f)
            val headerTextBox = PdfBoxPt(35f, 4f, w - 6f, 40f)
            val photoBox = PdfBoxPt((w - 54f) / 2f, 47f, (w + 54f) / 2f, 111f)
            val badgePillBox = PdfBoxPt(16f, 114f, w - 16f, 127f)
            val nameBox = PdfBoxPt(8f, 130f, w - 8f, 145f)

            val detailsTop = 148f
            val detailsBottom = 213f
            val rowH = (detailsBottom - detailsTop) / rowsCount.toFloat()
            val detailBoxes = (0 until rowsCount).map { idx ->
                val rt = detailsTop + idx * rowH
                PdfBoxPt(8f, rt, w - 8f, rt + rowH - 1f)
            }

            // Reserved QR zone (bottom-left above footer when enabled in future Transport chapter)
            val qrReservedBox = PdfBoxPt(8f, 186f, 36f, 214f)
            val footerBox = PdfBoxPt(0f, 215f, w, h)
            val signatureBox = PdfBoxPt(w - 64f, 216f, w - 6f, h - 2f)

            IdCardCanonicalLayout(
                orientation = orientation,
                cardBounds = cardBounds,
                headerBox = headerBox,
                logoBox = logoBox,
                headerTextBox = headerTextBox,
                photoBox = photoBox,
                badgePillBox = badgePillBox,
                nameBox = nameBox,
                detailRowBoxes = detailBoxes,
                qrReservedBox = qrReservedBox,
                footerBox = footerBox,
                signatureBox = signatureBox
            )
        } else {
            // Canonical Landscape: 242.65 x 153.07 pt
            val w = CR80_LONG_PT
            val h = CR80_SHORT_PT
            val cardBounds = PdfBoxPt(0f, 0f, w, h)
            val headerBox = PdfBoxPt(0f, 0f, w, 34f)
            val logoBox = PdfBoxPt(6f, 4f, 32f, 30f)
            val headerTextBox = PdfBoxPt(36f, 3f, w - 6f, 32f)
            val photoBox = PdfBoxPt(8f, 40f, 62f, 106f)
            val badgePillBox = PdfBoxPt(8f, 109f, 62f, 123f)
            val nameBox = PdfBoxPt(68f, 39f, w - 8f, 54f)

            val detailsTop = 56f
            val detailsBottom = 124f
            val rowH = (detailsBottom - detailsTop) / rowsCount.toFloat()
            val detailBoxes = (0 until rowsCount).map { idx ->
                val rt = detailsTop + idx * rowH
                PdfBoxPt(68f, rt, w - 8f, rt + rowH - 1f)
            }

            // Reserved QR zone (top-right of details or bottom-right above footer in future Transport chapter)
            val qrReservedBox = PdfBoxPt(w - 38f, 96f, w - 10f, 124f)
            val footerBox = PdfBoxPt(0f, 126f, w, h)
            val signatureBox = PdfBoxPt(w - 72f, 127f, w - 6f, h - 2f)

            IdCardCanonicalLayout(
                orientation = orientation,
                cardBounds = cardBounds,
                headerBox = headerBox,
                logoBox = logoBox,
                headerTextBox = headerTextBox,
                photoBox = photoBox,
                badgePillBox = badgePillBox,
                nameBox = nameBox,
                detailRowBoxes = detailBoxes,
                qrReservedBox = qrReservedBox,
                footerBox = footerBox,
                signatureBox = signatureBox
            )
        }
    }
}
