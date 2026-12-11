package com.example.domain

import com.example.data.StudentEntity
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.yield
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.coroutineContext

/**
 * Single flat ordered column list for UDISE+ CSV export.
 * [AADHAAR_LAST_4] is intentionally excluded by default (`defaultIncluded = false`)
 * and requires an explicit DPDP confirmation dialog before inclusion.
 */
enum class UdiseExportColumn(
    val id: String,
    val headerLabel: String,
    val labelEn: String,
    val labelHi: String,
    val defaultIncluded: Boolean = true,
    val isAadhaarLast4: Boolean = false
) {
    CLASS_NAME("className", "Class", "Class", "कक्षा"),
    SECTION("section", "Section", "Section", "सेक्शन"),
    ROLL_NO("rollNo", "Roll No.", "Roll No.", "रोल नं."),
    ADM_NO("admNo", "Admission No.", "Admission No.", "प्रवेश संख्या"),
    ADMISSION_DATE("admissionDate", "Admission Date", "Admission Date", "प्रवेश तिथि"),
    STUDENT_NAME("name", "Student Name", "Student Name", "छात्र का नाम"),
    GENDER("gender", "Gender", "Gender", "लिंग"),
    DOB("dob", "Date of Birth", "Date of Birth", "जन्म तिथि"),
    PEN("pen", "PEN (11-digit)", "PEN (UDISE+ 11-digit)", "PEN (11 अंक)"),
    APAAR_ID("apaarId", "APAAR ID (12-digit)", "APAAR ID (12-digit)", "APAAR आईडी"),
    AADHAAR_LAST_4(
        id = "aadhaarLast4",
        headerLabel = "Aadhaar Last 4",
        labelEn = "Aadhaar Last 4 Digits (DPDP opt-in)",
        labelHi = "आधार के अंतिम 4 अंक (वैकल्पिक)",
        defaultIncluded = false,
        isAadhaarLast4 = true
    ),
    AADHAAR_ON_FILE("aadhaarOnFile", "Aadhaar Copy On File", "Aadhaar Copy On File", "आधार प्रति स्कूल में"),
    BIRTH_REG_NO("birthRegNo", "Birth Reg. No.", "Birth Registration No.", "जन्म पंजीकरण सं."),
    BLOOD_GROUP("bloodGroup", "Blood Group", "Blood Group", "रक्त समूह"),
    NATIONALITY("nationality", "Nationality", "Nationality", "राष्ट्रीयता"),
    MOTHER_TONGUE("motherTongue", "Mother Tongue", "Mother Tongue", "मातृभाषा"),
    FATHER_NAME("fatherName", "Father Name", "Father's Name", "पिता का नाम"),
    MOTHER_NAME("motherName", "Mother Name", "Mother's Name", "माता का नाम"),
    GUARDIAN_NAME("guardianName", "Guardian Name", "Guardian Name", "अभिभावक का नाम"),
    GUARDIAN_RELATION("guardianRelation", "Guardian Relation", "Guardian Relation", "अभिभावक संबंध"),
    MOBILE("mobile", "Guardian Mobile", "Guardian Mobile", "अभिभावक मोबाइल"),
    SECOND_MOBILE("secondMobile", "Alternate Mobile", "Alternate Mobile", "वैकल्पिक मोबाइल"),
    PARENT_EMAIL("parentEmail", "Parent Email", "Parent Email", "माता-पिता ईमेल"),
    SOCIAL_CATEGORY("socialCategory", "Social Category", "Social Category", "सामाजिक वर्ग"),
    MINORITY_GROUP("minorityGroup", "Minority Group", "Minority Group", "अल्पसंख्यक वर्ग"),
    RELIGION("religion", "Religion", "Religion", "धर्म"),
    BPL_CARD("bplCard", "BPL Card", "BPL Beneficiary", "BPL कार्ड"),
    BPL_NUMBER("bplNumber", "BPL Number", "BPL Number", "BPL संख्या"),
    EWS_ELIGIBLE("ewsEligible", "EWS Eligible", "EWS Eligible", "EWS पात्र"),
    CWSN("cwsn", "CWSN", "CWSN (Special Needs)", "दिव्यांग (CWSN)"),
    DISABILITY_TYPE("disabilityType", "Disability Type", "Disability Type", "दिव्यांगता प्रकार"),
    FREE_TEXTBOOK("freeTextbook", "Free Textbook", "Free Textbook", "निःशुल्क पाठ्यपुस्तक"),
    FREE_UNIFORM("freeUniform", "Free Uniform", "Free Uniform", "निःशुल्क गणवेश"),
    FREE_TRANSPORT("freeTransportFacility", "Free Transport Facility", "Free Govt Transport", "निःशुल्क परिवहन"),
    SCHOLARSHIP_TYPE("scholarshipType", "Scholarship", "Scholarship Type", "छात्रवृत्ति"),
    FATHER_QUALIFICATION("fatherQualification", "Father Qualification", "Father Qualification", "पिता की शिक्षा"),
    FATHER_OCCUPATION("fatherOccupation", "Father Occupation", "Father Occupation", "पिता का व्यवसाय"),
    MOTHER_QUALIFICATION("motherQualification", "Mother Qualification", "Mother Qualification", "माता की शिक्षा"),
    MOTHER_OCCUPATION("motherOccupation", "Mother Occupation", "Mother Occupation", "माता का व्यवसाय"),
    ANNUAL_FAMILY_INCOME("annualFamilyIncome", "Annual Income", "Annual Family Income", "वार्षिक आय"),
    BANK_ACCOUNT_HOLDER("bankAccountHolder", "Bank Account Holder", "Bank Account Holder", "बैंक खाताधारक"),
    BANK_NAME("bankName", "Bank Name", "Bank Name", "बैंक का नाम"),
    BANK_ACCOUNT_NUMBER("bankAccountNumber", "Bank Account No.", "Bank Account No.", "बैंक खाता सं."),
    BANK_IFSC("bankIfsc", "Bank IFSC", "Bank IFSC", "बैंक IFSC"),
    ADDRESS("address", "Current Address", "Current Address", "वर्तमान पता"),
    VILLAGE_OR_WARD("villageOrWard", "Village / Ward", "Village / Ward", "गाँव / वार्ड"),
    BLOCK_OR_TALUKA("blockOrTaluka", "Block / Taluka", "Block / Taluka", "विकासखंड / तहसील"),
    DISTRICT("district", "District", "District", "जिला"),
    STATE_NAME("stateName", "State", "State", "राज्य"),
    PINCODE("pincode", "Pincode", "Pincode", "पिनकोड"),
    HABITATION("habitation", "Habitation / Locality", "Habitation / Locality", "मोहल्ला / बसाहट"),
    PERMANENT_ADDRESS("permanentAddress", "Permanent Address", "Permanent Address", "स्थायी पता"),
    PREVIOUS_SCHOOL("previousSchool", "Previous School", "Previous School", "पिछला स्कूल"),
    PREVIOUS_CLASS("previousClass", "Previous Class", "Previous Class", "पिछली कक्षा"),
    PREVIOUS_RESULT("previousResult", "Previous Result", "Previous Result", "पिछला परिणाम"),
    PREVIOUS_PERCENTAGE("previousPercentage", "Previous %", "Previous Marks %", "पिछला प्रतिशत"),
    PREVIOUS_ATTENDANCE_DAYS("previousAttendanceDays", "Prev. Attendance Days", "Prev. Attendance Days", "पिछली उपस्थिति दिन"),
    TC_NUMBER("tcNumber", "TC Number", "Previous TC Number", "TC संख्या"),
    TC_DATE("tcDate", "TC Date", "Previous TC Date", "TC तिथि"),
    MEDIUM_OF_INSTRUCTION("mediumOfInstruction", "Medium", "Medium of Instruction", "शिक्षा का माध्यम"),
    STREAM_NAME("streamName", "Stream (11-12)", "Stream (Class 11–12)", "संकाय (11–12)"),
    TRANSPORT_STATUS("transportStatus", "School Bus / Route", "School Transport Route", "स्कूल परिवहन"),
    STUDENT_STATUS("studentStatus", "Register Status", "Register Status", "रजिस्टर स्थिति"),
    UDISE_STATUS("udiseStatus", "UDISE+ Status", "UDISE+ Status / Incomplete Marker", "UDISE+ स्थिति / अधूरा संकेतक")
}

data class UdiseStudentValidationIssue(
    val student: StudentEntity,
    val studentDocId: String,
    val missingRequiredCount: Int,
    val reasonsEn: List<String>,
    val reasonsHi: List<String>
)

data class UdiseExportValidationReport(
    val totalStudents: Int,
    val readyCount: Int,
    val incompleteCount: Int,
    val duplicatePenValues: Set<String>,
    val duplicateApaarValues: Set<String>,
    val issues: List<UdiseStudentValidationIssue>
) {
    val hasIssues: Boolean get() = issues.isNotEmpty()
}

object UdiseExportEngine {
    const val UTF8_BOM = "\uFEFF"
    const val CHUNK_SIZE = 200

    fun defaultSelectedColumns(): Set<UdiseExportColumn> =
        UdiseExportColumn.entries.filter { it.defaultIncluded }.toSet()

    fun orderedSelectedColumns(selected: Set<UdiseExportColumn>): List<UdiseExportColumn> =
        UdiseExportColumn.entries.filter { it in selected }

    fun filterStudentsForExport(
        studentsWithDocIds: List<Pair<String, StudentEntity>>,
        schoolId: Long,
        session: String,
        selectedClass: String? = null,
        includeLeftStudents: Boolean = false
    ): List<Pair<String, StudentEntity>> {
        val cleanClass = selectedClass?.trim().orEmpty()
        return studentsWithDocIds
            .asSequence()
            .filter { (_, st) -> !StudentLifecycle.isArchived(st) }
            .filter { (_, st) -> st.schoolId == schoolId }
            .filter { (_, st) -> session.isBlank() || st.session.equals(session, ignoreCase = true) }
            .filter { (_, st) -> includeLeftStudents || StudentLifecycle.isActive(st) }
            .filter { (_, st) -> cleanClass.isBlank() || st.className.equals(cleanClass, ignoreCase = true) }
            .sortedWith(
                compareBy<Pair<String, StudentEntity>>(
                    { it.second.className.lowercase(Locale.US) },
                    { it.second.section.lowercase(Locale.US) },
                    { it.second.rollNo },
                    { it.second.name.lowercase(Locale.US) }
                )
            )
            .toList()
    }

    fun validateForUdiseExport(
        studentsWithDocIds: List<Pair<String, StudentEntity>>,
        infoByStudentDocId: Map<String, StudentInfoRecord>
    ): UdiseExportValidationReport {
        val eligible = studentsWithDocIds.filterNot { StudentLifecycle.isArchived(it.second) }

        val penCounts = mutableMapOf<String, Int>()
        val apaarCounts = mutableMapOf<String, Int>()
        eligible.forEach { (docId, _) ->
            val info = infoByStudentDocId[docId]
            val pen = info?.pen?.trim().orEmpty()
            if (pen.isNotBlank()) {
                penCounts[pen] = (penCounts[pen] ?: 0) + 1
            }
            val apaar = info?.apaarId?.trim().orEmpty()
            if (apaar.isNotBlank()) {
                apaarCounts[apaar] = (apaarCounts[apaar] ?: 0) + 1
            }
        }
        val duplicatePens = penCounts.filterValues { it > 1 }.keys
        val duplicateApaars = apaarCounts.filterValues { it > 1 }.keys

        val issues = mutableListOf<UdiseStudentValidationIssue>()
        var readyCount = 0

        eligible.forEach { (docId, student) ->
            val info = infoByStudentDocId[docId]
            val completeness = StudentInfoValidator.computeCompleteness(student, info)
            val formatIssues = if (info != null) StudentInfoValidator.validate(info) else emptyList()

            val reasonsEn = mutableListOf<String>()
            val reasonsHi = mutableListOf<String>()

            if (student.className.isBlank() || student.section.isBlank()) {
                reasonsEn += "Missing Class/Section"
                reasonsHi += "कक्षा/सेक्शन अधूरा"
            }
            if (!completeness.isCompleteForUdise) {
                reasonsEn += "Missing: ${completeness.missingLabelsEn.joinToString(", ")}"
                reasonsHi += "अधूरा: ${completeness.missingLabelsHi.joinToString(", ")}"
            }
            formatIssues.forEach { fmt ->
                reasonsEn += fmt.messageEn
                reasonsHi += fmt.messageHi
            }
            val pen = info?.pen?.trim().orEmpty()
            if (pen.isNotBlank() && pen in duplicatePens) {
                reasonsEn += "Duplicate PEN ($pen)"
                reasonsHi += "डुप्लिकेट PEN ($pen)"
            }
            val apaar = info?.apaarId?.trim().orEmpty()
            if (apaar.isNotBlank() && apaar in duplicateApaars) {
                reasonsEn += "Duplicate APAAR ID ($apaar)"
                reasonsHi += "डुप्लिकेट APAAR ($apaar)"
            }

            if (reasonsEn.isEmpty()) {
                readyCount += 1
            } else {
                issues += UdiseStudentValidationIssue(
                    student = student,
                    studentDocId = docId,
                    missingRequiredCount = completeness.missingKeys.size,
                    reasonsEn = reasonsEn,
                    reasonsHi = reasonsHi
                )
            }
        }

        return UdiseExportValidationReport(
            totalStudents = eligible.size,
            readyCount = readyCount,
            incompleteCount = issues.size,
            duplicatePenValues = duplicatePens,
            duplicateApaarValues = duplicateApaars,
            issues = issues
        )
    }

    fun extractCellValue(
        column: UdiseExportColumn,
        student: StudentEntity,
        info: StudentInfoRecord?,
        completeness: StudentInfoCompleteness = StudentInfoValidator.computeCompleteness(student, info)
    ): String {
        val safeInfo = info ?: StudentInfoRecord()
        return when (column) {
            UdiseExportColumn.CLASS_NAME -> student.className
            UdiseExportColumn.SECTION -> student.section
            UdiseExportColumn.ROLL_NO -> student.rollNo.takeIf { it > 0 }?.toString().orEmpty()
            UdiseExportColumn.ADM_NO -> student.admNo
            UdiseExportColumn.ADMISSION_DATE -> student.admissionDate
            UdiseExportColumn.STUDENT_NAME -> student.name
            UdiseExportColumn.GENDER -> StudentGender.fromRaw(safeInfo.gender).takeIf { it != StudentGender.UNSPECIFIED }?.labelEn.orEmpty()
            UdiseExportColumn.DOB -> student.dob
            UdiseExportColumn.PEN -> safeInfo.pen
            UdiseExportColumn.APAAR_ID -> safeInfo.apaarId
            UdiseExportColumn.AADHAAR_LAST_4 -> StudentInfoValidator.sanitizeAadhaarLast4(safeInfo.aadhaarLast4)
            UdiseExportColumn.AADHAAR_ON_FILE -> if (safeInfo.aadhaarOnFile) "Yes" else "No"
            UdiseExportColumn.BIRTH_REG_NO -> safeInfo.birthRegNo
            UdiseExportColumn.BLOOD_GROUP -> safeInfo.bloodGroup
            UdiseExportColumn.NATIONALITY -> safeInfo.nationality
            UdiseExportColumn.MOTHER_TONGUE -> safeInfo.motherTongue
            UdiseExportColumn.FATHER_NAME -> student.fatherName
            UdiseExportColumn.MOTHER_NAME -> student.motherName
            UdiseExportColumn.GUARDIAN_NAME -> safeInfo.guardianName
            UdiseExportColumn.GUARDIAN_RELATION -> safeInfo.guardianRelation
            UdiseExportColumn.MOBILE -> student.mobile
            UdiseExportColumn.SECOND_MOBILE -> student.secondMobile
            UdiseExportColumn.PARENT_EMAIL -> safeInfo.parentEmail
            UdiseExportColumn.SOCIAL_CATEGORY -> SocialCategory.fromRaw(safeInfo.socialCategory).takeIf { it != SocialCategory.UNSPECIFIED }?.labelEn.orEmpty()
            UdiseExportColumn.MINORITY_GROUP -> MinorityGroup.fromRaw(safeInfo.minorityGroup).takeIf { it != MinorityGroup.UNSPECIFIED }?.labelEn.orEmpty()
            UdiseExportColumn.RELIGION -> safeInfo.religion
            UdiseExportColumn.BPL_CARD -> if (safeInfo.bplCard) "Yes" else "No"
            UdiseExportColumn.BPL_NUMBER -> safeInfo.bplNumber
            UdiseExportColumn.EWS_ELIGIBLE -> if (safeInfo.ewsEligible) "Yes" else "No"
            UdiseExportColumn.CWSN -> if (safeInfo.cwsn) "Yes" else "No"
            UdiseExportColumn.DISABILITY_TYPE -> safeInfo.disabilityType
            UdiseExportColumn.FREE_TEXTBOOK -> if (safeInfo.freeTextbook) "Yes" else "No"
            UdiseExportColumn.FREE_UNIFORM -> if (safeInfo.freeUniform) "Yes" else "No"
            UdiseExportColumn.FREE_TRANSPORT -> if (safeInfo.freeTransportFacility) "Yes" else "No"
            UdiseExportColumn.SCHOLARSHIP_TYPE -> safeInfo.scholarshipType
            UdiseExportColumn.FATHER_QUALIFICATION -> safeInfo.fatherQualification
            UdiseExportColumn.FATHER_OCCUPATION -> safeInfo.fatherOccupation
            UdiseExportColumn.MOTHER_QUALIFICATION -> safeInfo.motherQualification
            UdiseExportColumn.MOTHER_OCCUPATION -> safeInfo.motherOccupation
            UdiseExportColumn.ANNUAL_FAMILY_INCOME -> safeInfo.annualFamilyIncome.takeIf { it > 0L }?.toString().orEmpty()
            UdiseExportColumn.BANK_ACCOUNT_HOLDER -> safeInfo.bankAccountHolder
            UdiseExportColumn.BANK_NAME -> safeInfo.bankName
            UdiseExportColumn.BANK_ACCOUNT_NUMBER -> safeInfo.bankAccountNumber
            UdiseExportColumn.BANK_IFSC -> safeInfo.bankIfsc
            UdiseExportColumn.ADDRESS -> student.address
            UdiseExportColumn.VILLAGE_OR_WARD -> safeInfo.villageOrWard
            UdiseExportColumn.BLOCK_OR_TALUKA -> safeInfo.blockOrTaluka
            UdiseExportColumn.DISTRICT -> safeInfo.district
            UdiseExportColumn.STATE_NAME -> safeInfo.stateName
            UdiseExportColumn.PINCODE -> safeInfo.pincode
            UdiseExportColumn.HABITATION -> safeInfo.habitation
            UdiseExportColumn.PERMANENT_ADDRESS -> safeInfo.permanentAddress
            UdiseExportColumn.PREVIOUS_SCHOOL -> student.previousSchool
            UdiseExportColumn.PREVIOUS_CLASS -> safeInfo.previousClass
            UdiseExportColumn.PREVIOUS_RESULT -> safeInfo.previousResult
            UdiseExportColumn.PREVIOUS_PERCENTAGE -> safeInfo.previousPercentage
            UdiseExportColumn.PREVIOUS_ATTENDANCE_DAYS -> safeInfo.previousAttendanceDays.takeIf { it > 0 }?.toString().orEmpty()
            UdiseExportColumn.TC_NUMBER -> safeInfo.tcNumber
            UdiseExportColumn.TC_DATE -> safeInfo.tcDate
            UdiseExportColumn.MEDIUM_OF_INSTRUCTION -> safeInfo.mediumOfInstruction
            UdiseExportColumn.STREAM_NAME -> safeInfo.streamName
            UdiseExportColumn.TRANSPORT_STATUS -> when {
                !student.usesTransport -> "No"
                student.transportRouteName.isNotBlank() -> student.transportRouteName
                else -> "Yes"
            }
            UdiseExportColumn.STUDENT_STATUS -> StudentLifecycle.normalizeStatus(student.status)
            UdiseExportColumn.UDISE_STATUS -> {
                val missing = buildList {
                    if (student.className.isBlank() || student.section.isBlank()) add("Class/Section")
                    addAll(completeness.missingLabelsEn)
                }
                if (missing.isEmpty()) {
                    "Complete"
                } else {
                    "Incomplete (${missing.joinToString("; ")})"
                }
            }
        }
    }

    /**
     * Builds UTF-8 BOM CSV in bounded chunks of [CHUNK_SIZE] (200 students) with cooperative
     * coroutine cancellation and determinate progress updates for large schools.
     */
    suspend fun buildUdiseCsvInChunks(
        studentsWithDocIds: List<Pair<String, StudentEntity>>,
        infoByStudentDocId: Map<String, StudentInfoRecord>,
        selectedColumns: List<UdiseExportColumn>,
        onProgress: suspend (processed: Int, total: Int) -> Unit = { _, _ -> }
    ): String {
        val sb = StringBuilder(UTF8_BOM)
        sb.append(selectedColumns.joinToString(",") { csvEscape(it.headerLabel) }).append('\n')

        val total = studentsWithDocIds.size
        if (total == 0) {
            onProgress(0, 0)
            return sb.toString()
        }

        var processed = 0
        for (chunk in studentsWithDocIds.chunked(CHUNK_SIZE)) {
            coroutineContext.ensureActive()
            for ((docId, student) in chunk) {
                val info = infoByStudentDocId[docId]
                val completeness = StudentInfoValidator.computeCompleteness(student, info)
                val line = selectedColumns.joinToString(",") { col ->
                    csvEscape(extractCellValue(col, student, info, completeness))
                }
                sb.append(line).append('\n')
            }
            processed += chunk.size
            onProgress(processed, total)
            yield()
        }
        return sb.toString()
    }

    fun buildSuggestedFileName(
        schoolName: String,
        session: String,
        selectedClass: String?,
        nowMs: Long = System.currentTimeMillis()
    ): String {
        val slugSchool = schoolName
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(24)
            .ifBlank { "school" }
        val slugSession = session
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9-]+"), "_")
            .trim('_')
            .ifBlank { "session" }
        val slugClass = selectedClass?.trim()?.takeIf { it.isNotBlank() }?.let {
            "_" + it.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_")
        }.orEmpty()
        val fmt = SimpleDateFormat("yyyyMMdd", Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("Asia/Kolkata")
        }
        val stamp = fmt.format(Date(nowMs))
        return "udise_plus_${slugSchool}_${slugSession}${slugClass}_$stamp.csv"
    }

    private fun csvEscape(raw: String): String {
        val needsQuotes = raw.contains(',') || raw.contains('"') || raw.contains('\n') || raw.contains('\r')
        return if (needsQuotes) "\"${raw.replace("\"", "\"\"")}\"" else raw
    }
}
