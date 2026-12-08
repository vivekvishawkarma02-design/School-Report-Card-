package com.example.domain

import com.example.data.StudentEntity
import java.util.Locale

enum class StudentInfoGroup(
    val id: String,
    val titleEn: String,
    val titleHi: String
) {
    IDENTITY_IDS("IDENTITY_IDS", "Identity & Govt IDs", "पहचान और सरकारी आईडी"),
    CATEGORY_FACILITIES("CATEGORY_FACILITIES", "Category & Facilities", "श्रेणी और सुविधाएँ"),
    FAMILY_BANK("FAMILY_BANK", "Family & Bank Details", "परिवार और बैंक विवरण"),
    ADDRESS_LOCATION("ADDRESS_LOCATION", "Address & Location", "पता और स्थान"),
    PREVIOUS_ACADEMIC("PREVIOUS_ACADEMIC", "Previous School & Academic", "पिछला स्कूल और शैक्षणिक")
}

enum class StudentGender(val wireValue: String, val labelEn: String, val labelHi: String) {
    UNSPECIFIED("", "Not Set", "सेट नहीं"),
    MALE("MALE", "Male", "पुरुष"),
    FEMALE("FEMALE", "Female", "महिला"),
    TRANSGENDER("TRANSGENDER", "Transgender", "अन्य");

    companion object {
        fun fromRaw(raw: String?): StudentGender {
            val v = raw.orEmpty().trim().uppercase(Locale.US)
            return when (v) {
                "M", "MALE", "BOY", "पुरूष", "पुरुष", "लड़का" -> MALE
                "F", "FEMALE", "GIRL", "महिला", "लड़की" -> FEMALE
                "T", "TG", "TRANSGENDER", "OTHER" -> TRANSGENDER
                else -> entries.firstOrNull { it.wireValue == v } ?: UNSPECIFIED
            }
        }
    }
}

enum class SocialCategory(val wireValue: String, val labelEn: String, val labelHi: String) {
    UNSPECIFIED("", "Not Set", "सेट नहीं"),
    GENERAL("GENERAL", "General", "सामान्य"),
    OBC("OBC", "OBC", "ओबीसी"),
    SC("SC", "SC", "अनुसूचित जाति (SC)"),
    ST("ST", "ST", "अनुसूचित जनजाति (ST)"),
    EWS("EWS", "EWS", "ईडब्ल्यूएस");

    companion object {
        fun fromRaw(raw: String?): SocialCategory {
            val v = raw.orEmpty().trim().uppercase(Locale.US)
            return when {
                v == "GEN" || v == "GENERAL" || v == "UR" || v == "सामान्य" -> GENERAL
                v == "OBC" || v == "ओबीसी" -> OBC
                v == "SC" || v == "अनुसूचित जाति" -> SC
                v == "ST" || v == "अनुसूचित जनजाति" -> ST
                v == "EWS" || v == "ईडब्ल्यूएस" -> EWS
                else -> UNSPECIFIED
            }
        }
    }
}

enum class MinorityGroup(val wireValue: String, val labelEn: String, val labelHi: String) {
    UNSPECIFIED("", "Not Set", "सेट नहीं"),
    NONE("NONE", "None / Not Applicable", "लागू नहीं"),
    MUSLIM("MUSLIM", "Muslim", "मुस्लिम"),
    CHRISTIAN("CHRISTIAN", "Christian", "ईसाई"),
    SIKH("SIKH", "Sikh", "सिख"),
    BUDDHIST("BUDDHIST", "Buddhist", "बौद्ध"),
    JAIN("JAIN", "Jain", "जैन"),
    PARSI("PARSI", "Parsi", "पारसी"),
    OTHER("OTHER", "Other", "अन्य");

    companion object {
        fun fromRaw(raw: String?): MinorityGroup {
            val v = raw.orEmpty().trim().uppercase(Locale.US)
            return entries.firstOrNull { it.wireValue == v } ?: UNSPECIFIED
        }
    }
}

enum class BloodGroupOption(val wireValue: String) {
    UNSPECIFIED(""),
    A_POS("A+"),
    A_NEG("A-"),
    B_POS("B+"),
    B_NEG("B-"),
    O_POS("O+"),
    O_NEG("O-"),
    AB_POS("AB+"),
    AB_NEG("AB-");

    companion object {
        fun fromRaw(raw: String?): BloodGroupOption {
            val v = raw.orEmpty().trim().uppercase(Locale.US).replace(" ", "")
            return entries.firstOrNull { it.wireValue == v } ?: UNSPECIFIED
        }
    }
}

/**
 * Extended student information for UDISE+ and school office records.
 * Stored at `organisations/{orgId}/studentInfo/{studentId}`.
 *
 * Security & privacy guarantees:
 * - Reuses existing fields in `StudentEntity` (`admNo`, `dob`, `fatherName`, `motherName`, `mobile`,
 *   `secondMobile`, `address`, `admissionDate`, `previousSchool`, `siblingGroupId`, `usesTransport`).
 * - Stores ONLY `aadhaarLast4` (4 digits max) and `aadhaarOnFile` boolean — NEVER stores a full 12-digit Aadhaar.
 * - NEVER synced into Parent `childSummaries`.
 */
data class StudentInfoRecord(
    val studentId: String = "",
    val schoolId: String = "",
    // Group 1: Identity & Govt IDs
    val pen: String = "",
    val apaarId: String = "",
    val aadhaarLast4: String = "",
    val aadhaarOnFile: Boolean = false,
    val birthRegNo: String = "",
    val gender: String = "",
    val bloodGroup: String = "",
    val nationality: String = "Indian",
    val motherTongue: String = "",
    // Group 2: Category & Facilities
    val socialCategory: String = "",
    val minorityGroup: String = "",
    val religion: String = "",
    val bplCard: Boolean = false,
    val bplNumber: String = "",
    val ewsEligible: Boolean = false,
    val cwsn: Boolean = false,
    val disabilityType: String = "",
    val freeTextbook: Boolean = false,
    val freeUniform: Boolean = false,
    val freeTransportFacility: Boolean = false,
    val scholarshipType: String = "",
    // Group 3: Family & Bank Details
    val guardianName: String = "",
    val guardianRelation: String = "",
    val parentEmail: String = "",
    val fatherQualification: String = "",
    val fatherOccupation: String = "",
    val motherQualification: String = "",
    val motherOccupation: String = "",
    val annualFamilyIncome: Long = 0L,
    val bankAccountHolder: String = "",
    val bankName: String = "",
    val bankAccountNumber: String = "",
    val bankIfsc: String = "",
    // Group 4: Address & Location
    val villageOrWard: String = "",
    val blockOrTaluka: String = "",
    val district: String = "",
    val stateName: String = "",
    val pincode: String = "",
    val habitation: String = "",
    val permanentAddress: String = "",
    // Group 5: Previous School & Academic
    val previousClass: String = "",
    val previousResult: String = "",
    val previousPercentage: String = "",
    val previousAttendanceDays: Int = 0,
    val tcNumber: String = "",
    val tcDate: String = "",
    val mediumOfInstruction: String = "",
    val streamName: String = "",
    // Audit metadata
    val updatedByUid: String = "",
    val updatedAtMs: Long = 0L
) {
    fun hasAnyData(): Boolean {
        return pen.isNotBlank() ||
            apaarId.isNotBlank() ||
            aadhaarLast4.isNotBlank() ||
            aadhaarOnFile ||
            birthRegNo.isNotBlank() ||
            gender.isNotBlank() ||
            bloodGroup.isNotBlank() ||
            motherTongue.isNotBlank() ||
            socialCategory.isNotBlank() ||
            minorityGroup.isNotBlank() ||
            religion.isNotBlank() ||
            bplCard ||
            bplNumber.isNotBlank() ||
            ewsEligible ||
            cwsn ||
            disabilityType.isNotBlank() ||
            freeTextbook ||
            freeUniform ||
            freeTransportFacility ||
            scholarshipType.isNotBlank() ||
            guardianName.isNotBlank() ||
            guardianRelation.isNotBlank() ||
            parentEmail.isNotBlank() ||
            fatherQualification.isNotBlank() ||
            fatherOccupation.isNotBlank() ||
            motherQualification.isNotBlank() ||
            motherOccupation.isNotBlank() ||
            annualFamilyIncome > 0L ||
            bankAccountHolder.isNotBlank() ||
            bankName.isNotBlank() ||
            bankAccountNumber.isNotBlank() ||
            bankIfsc.isNotBlank() ||
            villageOrWard.isNotBlank() ||
            blockOrTaluka.isNotBlank() ||
            district.isNotBlank() ||
            stateName.isNotBlank() ||
            pincode.isNotBlank() ||
            habitation.isNotBlank() ||
            permanentAddress.isNotBlank() ||
            previousClass.isNotBlank() ||
            previousResult.isNotBlank() ||
            previousPercentage.isNotBlank() ||
            previousAttendanceDays > 0 ||
            tcNumber.isNotBlank() ||
            tcDate.isNotBlank() ||
            mediumOfInstruction.isNotBlank() ||
            streamName.isNotBlank()
    }
}

data class StudentInfoValidationIssue(
    val fieldKey: String,
    val group: StudentInfoGroup,
    val messageEn: String,
    val messageHi: String
)

data class StudentInfoCompleteness(
    val filledCount: Int,
    val totalRequiredCount: Int,
    val missingKeys: List<String>,
    val missingLabelsEn: List<String>,
    val missingLabelsHi: List<String>
) {
    val isCompleteForUdise: Boolean get() = missingKeys.isEmpty()
    val progressFraction: Float
        get() = if (totalRequiredCount <= 0) 1f else (filledCount.toFloat() / totalRequiredCount.toFloat()).coerceIn(0f, 1f)
}

object StudentInfoValidator {
    private val penRegex = Regex("^[0-9]{11}$")
    private val apaarRegex = Regex("^[0-9]{12}$")
    private val last4Regex = Regex("^[0-9]{4}$")
    private val pincodeRegex = Regex("^[1-9][0-9]{5}$")
    private val ifscRegex = Regex("^[A-Z]{4}0[A-Z0-9]{6}$")
    private val emailRegex = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")

    /**
     * Extracts ONLY the trailing 4 digits if a staff member accidentally enters more digits,
     * rejecting or stripping the rest so a 12-digit Aadhaar is NEVER stored anywhere.
     */
    fun sanitizeAadhaarLast4(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        return if (digits.length > 4) digits.takeLast(4) else digits
    }

    fun formatMaskedAadhaar(aadhaarLast4: String, aadhaarOnFile: Boolean): String {
        val clean = aadhaarLast4.filter { it.isDigit() }
        return when {
            clean.length == 4 -> "•••• •••• $clean"
            aadhaarOnFile -> "On file (last 4 not entered)"
            else -> "Not added"
        }
    }

    fun isValidDobText(raw: String): Boolean {
        val t = raw.trim()
        if (t.isBlank()) return false
        return BulkStudentImportEngine.normalizeImportDate(t) != null
    }

    fun validate(record: StudentInfoRecord): List<StudentInfoValidationIssue> {
        val issues = mutableListOf<StudentInfoValidationIssue>()
        val cleanPen = record.pen.trim()
        if (cleanPen.isNotEmpty() && !penRegex.matches(cleanPen)) {
            issues += StudentInfoValidationIssue(
                fieldKey = "pen",
                group = StudentInfoGroup.IDENTITY_IDS,
                messageEn = "PEN must be 11 digits",
                messageHi = "PEN 11 अंकों का होना चाहिए"
            )
        }
        val cleanApaar = record.apaarId.trim()
        if (cleanApaar.isNotEmpty() && !apaarRegex.matches(cleanApaar)) {
            issues += StudentInfoValidationIssue(
                fieldKey = "apaarId",
                group = StudentInfoGroup.IDENTITY_IDS,
                messageEn = "APAAR ID must be 12 digits",
                messageHi = "APAAR आईडी 12 अंकों की होनी चाहिए"
            )
        }
        val cleanLast4 = record.aadhaarLast4.trim()
        if (cleanLast4.isNotEmpty() && !last4Regex.matches(cleanLast4)) {
            issues += StudentInfoValidationIssue(
                fieldKey = "aadhaarLast4",
                group = StudentInfoGroup.IDENTITY_IDS,
                messageEn = "Enter only the last 4 Aadhaar digits",
                messageHi = "केवल आधार के अंतिम 4 अंक दर्ज करें"
            )
        }
        val cleanEmail = record.parentEmail.trim()
        if (cleanEmail.isNotEmpty() && !emailRegex.matches(cleanEmail)) {
            issues += StudentInfoValidationIssue(
                fieldKey = "parentEmail",
                group = StudentInfoGroup.FAMILY_BANK,
                messageEn = "Enter a valid parent email",
                messageHi = "मान्य ईमेल पता दर्ज करें"
            )
        }
        val cleanIfsc = record.bankIfsc.trim().uppercase(Locale.US)
        if (cleanIfsc.isNotEmpty() && !ifscRegex.matches(cleanIfsc)) {
            issues += StudentInfoValidationIssue(
                fieldKey = "bankIfsc",
                group = StudentInfoGroup.FAMILY_BANK,
                messageEn = "IFSC must match format e.g. SBIN0001234",
                messageHi = "IFSC कोड मान्य प्रारूप में होना चाहिए (जैसे SBIN0001234)"
            )
        }
        val cleanPin = record.pincode.trim()
        if (cleanPin.isNotEmpty() && !pincodeRegex.matches(cleanPin)) {
            issues += StudentInfoValidationIssue(
                fieldKey = "pincode",
                group = StudentInfoGroup.ADDRESS_LOCATION,
                messageEn = "Pincode must be 6 digits",
                messageHi = "पिनकोड 6 अंकों का होना चाहिए"
            )
        }
        if (record.annualFamilyIncome < 0L || record.annualFamilyIncome > 1_000_000_000L) {
            issues += StudentInfoValidationIssue(
                fieldKey = "annualFamilyIncome",
                group = StudentInfoGroup.FAMILY_BANK,
                messageEn = "Annual income value is out of range",
                messageHi = "वार्षिक आय मान्य सीमा में होनी चाहिए"
            )
        }
        if (record.previousAttendanceDays < 0 || record.previousAttendanceDays > 366) {
            issues += StudentInfoValidationIssue(
                fieldKey = "previousAttendanceDays",
                group = StudentInfoGroup.PREVIOUS_ACADEMIC,
                messageEn = "Previous attendance days must be 0–366",
                messageHi = "पिछले वर्ष की उपस्थिति 0–366 के बीच होनी चाहिए"
            )
        }
        val cleanTcDate = record.tcDate.trim()
        if (cleanTcDate.isNotEmpty() && BulkStudentImportEngine.normalizeImportDate(cleanTcDate) == null) {
            issues += StudentInfoValidationIssue(
                fieldKey = "tcDate",
                group = StudentInfoGroup.PREVIOUS_ACADEMIC,
                messageEn = "TC date format is invalid",
                messageHi = "TC तिथि का प्रारूप अमान्य है"
            )
        }
        return issues
    }

    /**
     * Mandatory UDISE+ student fields combining [StudentEntity] + [StudentInfoRecord]:
     * 1. Student Name (`StudentEntity.name`)
     * 2. Gender (`StudentInfoRecord.gender`)
     * 3. Date of Birth (`StudentEntity.dob`)
     * 4. Admission No. (`StudentEntity.admNo`)
     * 5. Admission Date (`StudentEntity.admissionDate`)
     * 6. Father / Mother Name (`StudentEntity.fatherName` / `motherName`)
     * 7. Guardian Mobile (`StudentEntity.mobile`)
     * 8. Social Category (`StudentInfoRecord.socialCategory`)
     * 9. Mother Tongue (`StudentInfoRecord.motherTongue`)
     * 10. Address (`StudentEntity.address` or `permanentAddress`)
     * 11. District (`StudentInfoRecord.district`)
     * 12. Pincode (`StudentInfoRecord.pincode`)
     */
    fun computeCompleteness(
        student: StudentEntity,
        info: StudentInfoRecord?
    ): StudentInfoCompleteness {
        val checks = listOf(
            CheckItem("name", "Student Name", "छात्र का नाम", student.name.isNotBlank()),
            CheckItem("gender", "Gender", "लिंग", info?.gender?.isNotBlank() == true),
            CheckItem("dob", "Date of Birth", "जन्म तिथि", student.dob.isNotBlank()),
            CheckItem("admNo", "Admission No.", "प्रवेश संख्या", student.admNo.isNotBlank()),
            CheckItem("admissionDate", "Admission Date", "प्रवेश तिथि", student.admissionDate.isNotBlank()),
            CheckItem("parentName", "Father/Mother Name", "माता/पिता का नाम", student.fatherName.isNotBlank() || student.motherName.isNotBlank()),
            CheckItem("mobile", "Guardian Mobile", "मोबाइल नंबर", student.mobile.isNotBlank()),
            CheckItem("socialCategory", "Social Category", "सामाजिक वर्ग", info?.socialCategory?.isNotBlank() == true),
            CheckItem("motherTongue", "Mother Tongue", "मातृभाषा", info?.motherTongue?.isNotBlank() == true),
            CheckItem("address", "Address", "पता", student.address.isNotBlank() || info?.permanentAddress?.isNotBlank() == true),
            CheckItem("district", "District", "जिला", info?.district?.isNotBlank() == true),
            CheckItem("pincode", "Pincode", "पिनकोड", info?.pincode?.isNotBlank() == true)
        )
        val missing = checks.filterNot { it.satisfied }
        return StudentInfoCompleteness(
            filledCount = checks.size - missing.size,
            totalRequiredCount = checks.size,
            missingKeys = missing.map { it.key },
            missingLabelsEn = missing.map { it.labelEn },
            missingLabelsHi = missing.map { it.labelHi }
        )
    }

    private data class CheckItem(
        val key: String,
        val labelEn: String,
        val labelHi: String,
        val satisfied: Boolean
    )

    fun normalizedCopy(record: StudentInfoRecord): StudentInfoRecord = record.copy(
        studentId = record.studentId.trim(),
        schoolId = record.schoolId.trim(),
        pen = record.pen.trim(),
        apaarId = record.apaarId.trim(),
        aadhaarLast4 = sanitizeAadhaarLast4(record.aadhaarLast4),
        birthRegNo = record.birthRegNo.trim(),
        gender = StudentGender.fromRaw(record.gender).wireValue,
        bloodGroup = BloodGroupOption.fromRaw(record.bloodGroup).wireValue,
        nationality = record.nationality.trim().ifBlank { "Indian" },
        motherTongue = record.motherTongue.trim(),
        socialCategory = SocialCategory.fromRaw(record.socialCategory).wireValue,
        minorityGroup = MinorityGroup.fromRaw(record.minorityGroup).wireValue,
        religion = record.religion.trim(),
        bplNumber = if (record.bplCard) record.bplNumber.trim() else "",
        disabilityType = if (record.cwsn) record.disabilityType.trim() else "",
        scholarshipType = record.scholarshipType.trim(),
        guardianName = record.guardianName.trim(),
        guardianRelation = record.guardianRelation.trim(),
        parentEmail = record.parentEmail.trim(),
        fatherQualification = record.fatherQualification.trim(),
        fatherOccupation = record.fatherOccupation.trim(),
        motherQualification = record.motherQualification.trim(),
        motherOccupation = record.motherOccupation.trim(),
        annualFamilyIncome = record.annualFamilyIncome.coerceIn(0L, 1_000_000_000L),
        bankAccountHolder = record.bankAccountHolder.trim(),
        bankName = record.bankName.trim(),
        bankAccountNumber = record.bankAccountNumber.trim(),
        bankIfsc = record.bankIfsc.trim().uppercase(Locale.US),
        villageOrWard = record.villageOrWard.trim(),
        blockOrTaluka = record.blockOrTaluka.trim(),
        district = record.district.trim(),
        stateName = record.stateName.trim(),
        pincode = record.pincode.trim(),
        habitation = record.habitation.trim(),
        permanentAddress = record.permanentAddress.trim(),
        previousClass = record.previousClass.trim(),
        previousResult = record.previousResult.trim(),
        previousPercentage = record.previousPercentage.trim(),
        previousAttendanceDays = record.previousAttendanceDays.coerceIn(0, 366),
        tcNumber = record.tcNumber.trim(),
        tcDate = record.tcDate.trim(),
        mediumOfInstruction = record.mediumOfInstruction.trim(),
        streamName = record.streamName.trim()
    )

    val ALL_FIELD_NAMES: List<String> = listOf(
        "pen", "apaarId", "aadhaarLast4", "aadhaarOnFile", "birthRegNo", "gender",
        "bloodGroup", "nationality", "motherTongue",
        "socialCategory", "minorityGroup", "religion", "bplCard", "bplNumber", "ewsEligible",
        "cwsn", "disabilityType", "freeTextbook", "freeUniform", "freeTransportFacility", "scholarshipType",
        "guardianName", "guardianRelation", "parentEmail", "fatherQualification", "fatherOccupation",
        "motherQualification", "motherOccupation", "annualFamilyIncome", "bankAccountHolder",
        "bankName", "bankAccountNumber", "bankIfsc",
        "villageOrWard", "blockOrTaluka", "district", "stateName", "pincode", "habitation", "permanentAddress",
        "previousClass", "previousResult", "previousPercentage", "previousAttendanceDays",
        "tcNumber", "tcDate", "mediumOfInstruction", "streamName"
    )
}
