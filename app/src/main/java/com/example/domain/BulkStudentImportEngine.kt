package com.example.domain

import com.example.data.StudentEntity
import org.w3c.dom.Element
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.ResolverStyle
import java.util.Locale
import java.util.zip.ZipInputStream
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

// ============================================================================
// BULK STUDENT IMPORT ENGINE (CSV + PURE-KOTLIN XLSX)
// ============================================================================

enum class StudentImportField(
    val key: String,
    val labelEn: String,
    val labelHi: String,
    val isRequired: Boolean = false
) {
    NAME("name", "Student Name", "छात्र का नाम", isRequired = true),
    CLASS_NAME("className", "Class", "कक्षा", isRequired = true),
    SECTION("section", "Section", "सेक्शन"),
    ROLL_NO("rollNo", "Roll Number", "रोल नंबर"),
    ADM_NO("admNo", "Admission No.", "प्रवेश संख्या"),
    FATHER_NAME("fatherName", "Father Name", "पिता का नाम"),
    MOTHER_NAME("motherName", "Mother Name", "माता का नाम"),
    MOBILE("mobile", "Guardian Mobile", "अभिभावक मोबाइल"),
    SECOND_MOBILE("secondMobile", "Second Mobile", "दूसरा मोबाइल"),
    DOB("dob", "Date of Birth", "जन्म तिथि"),
    ADDRESS("address", "Address", "पता"),
    USES_TRANSPORT("usesTransport", "Uses Transport (Yes/No)", "वाहन (हाँ/नहीं)"),
    TRANSPORT_AMOUNT("transportAmount", "Transport Monthly Rs.", "वाहन शुल्क"),
    TRANSPORT_ROUTE("transportRoute", "Transport Route", "वाहन रूट"),
    ADMISSION_DATE("admissionDate", "Admission Date", "प्रवेश तिथि"),
    PREVIOUS_SCHOOL("previousSchool", "Previous School", "पिछला स्कूल"),
    GENDER("gender", "Gender", "लिंग"),
    PEN("pen", "PEN (11 digits)", "PEN (11 अंक)"),
    APAAR_ID("apaarId", "APAAR ID (12 digits)", "APAAR आईडी (12 अंक)"),
    AADHAAR_LAST4("aadhaarLast4", "Aadhaar Last 4", "आधार अंतिम 4 अंक"),
    BLOOD_GROUP("bloodGroup", "Blood Group", "ब्लड ग्रुप"),
    MOTHER_TONGUE("motherTongue", "Mother Tongue", "मातृभाषा"),
    SOCIAL_CATEGORY("socialCategory", "Social Category", "सामाजिक वर्ग"),
    MINORITY_GROUP("minorityGroup", "Minority Group", "अल्पसंख्यक वर्ग"),
    RELIGION("religion", "Religion", "धर्म"),
    BPL_CARD("bplCard", "BPL Card (Yes/No)", "BPL कार्ड (हाँ/नहीं)"),
    EWS_ELIGIBLE("ewsEligible", "EWS Eligible (Yes/No)", "EWS पात्र (हाँ/नहीं)"),
    CWSN("cwsn", "CWSN (Yes/No)", "दिव्यांग / CWSN (हाँ/नहीं)"),
    DISABILITY_TYPE("disabilityType", "Disability Type", "दिव्यांगता प्रकार"),
    GUARDIAN_NAME("guardianName", "Guardian Name", "संरक्षक का नाम"),
    PARENT_EMAIL("parentEmail", "Parent Email", "अभिभावक ईमेल"),
    ANNUAL_FAMILY_INCOME("annualFamilyIncome", "Annual Family Income Rs.", "वार्षिक पारिवारिक आय"),
    BANK_ACCOUNT_HOLDER("bankAccountHolder", "Bank Account Holder", "बैंक खाताधारक"),
    BANK_NAME("bankName", "Bank Name", "बैंक का नाम"),
    BANK_ACCOUNT_NUMBER("bankAccountNumber", "Bank Account No.", "बैंक खाता संख्या"),
    BANK_IFSC("bankIfsc", "Bank IFSC", "बैंक IFSC"),
    VILLAGE_OR_WARD("villageOrWard", "Village / Ward", "गाँव / वार्ड"),
    BLOCK_OR_TALUKA("blockOrTaluka", "Block / Taluka", "ब्लॉक / तहसील"),
    DISTRICT("district", "District", "जिला"),
    STATE_NAME("stateName", "State", "राज्य"),
    PINCODE("pincode", "Pincode", "पिनकोड"),
    PREVIOUS_CLASS("previousClass", "Previous Class", "पिछली कक्षा"),
    TC_NUMBER("tcNumber", "TC Number", "TC नंबर"),
    TC_DATE("tcDate", "TC Date", "TC तिथि"),
    MEDIUM_OF_INSTRUCTION("mediumOfInstruction", "Medium of Instruction", "शिक्षा का माध्यम"),
    STREAM_NAME("streamName", "Stream (11th-12th)", "संकाय (Stream)")
}

data class DecodedTabularText(
    val text: String,
    val encodingLabel: String
)

data class ParsedTabularFile(
    val fileName: String,
    val format: String, // "CSV" or "XLSX"
    val headers: List<String>,
    val rows: List<List<String>>,
    val detectedEncoding: String = "UTF-8",
    val detectedDelimiter: Char = ','
)

enum class ImportRowProblemKind(
    val labelEn: String,
    val labelHi: String,
    val reportFieldEn: String
) {
    MISSING_NAME("Missing student name", "छात्र का नाम खाली है", "Student Name"),
    INVALID_CLASS("Invalid class name", "अमान्य कक्षा", "Class"),
    INVALID_MOBILE("Invalid mobile number", "अमान्य मोबाइल नंबर", "Mobile"),
    INVALID_DATE("Invalid date format", "अमान्य जन्म/प्रवेश तिथि", "Date of Birth"),
    DUPLICATE_ADM_IN_FILE("Duplicate admission no. in file", "फ़ाइल में प्रवेश संख्या दोहराई गई", "Admission No."),
    EXISTING_ADM_CONFLICT("Admission no. already exists", "प्रवेश संख्या पहले से मौजूद है", "Admission No."),
    DUPLICATE_STUDENT("Possible duplicate (Name + Father + DOB)", "समान छात्र (नाम + पिता + जन्मतिथि)", "Possible Duplicate"),
    DUPLICATE_ROLL_NO("Duplicate roll no. in class-section", "कक्षा-सेक्शन में रोल नंबर दोहराया गया", "Roll No."),
    INVALID_UDISE_FIELD("UDISE+ / office field warning", "UDISE+ / कार्यालय विवरण सूचना", "UDISE+ Info")
}

data class ImportRowProblem(
    val kind: ImportRowProblemKind,
    val message: String,
    val isBlocking: Boolean = true
)

data class ImportFieldDiff(
    val fieldLabel: String,
    val oldValue: String,
    val newValue: String
)

enum class ImportRowAction { ADD, UPDATE, SKIP, ERROR }

enum class ImportRowActionOverride(val labelEn: String, val labelHi: String) {
    AUTO("Auto", "ऑटो"),
    ADD("Add", "जोड़ें"),
    UPDATE("Update", "अपडेट"),
    SKIP("Skip", "छोड़ें")
}

data class ImportRowEditableValues(
    val name: String = "",
    val className: String = "",
    val section: String = "A",
    val rollNo: String = "",
    val admNo: String = "",
    val fatherName: String = "",
    val motherName: String = "",
    val mobile: String = "",
    val secondMobile: String = "",
    val dob: String = "",
    val address: String = "",
    val usesTransport: Boolean = false,
    val transportAmount: Int = 0,
    val transportRoute: String = "",
    val admissionDate: String = "",
    val previousSchool: String = "",
    val gender: String = "",
    val pen: String = "",
    val apaarId: String = "",
    val aadhaarLast4: String = "",
    val bloodGroup: String = "",
    val motherTongue: String = "",
    val socialCategory: String = "",
    val minorityGroup: String = "",
    val religion: String = "",
    val bplCard: Boolean = false,
    val ewsEligible: Boolean = false,
    val cwsn: Boolean = false,
    val disabilityType: String = "",
    val guardianName: String = "",
    val parentEmail: String = "",
    val annualFamilyIncome: Long = 0L,
    val bankAccountHolder: String = "",
    val bankName: String = "",
    val bankAccountNumber: String = "",
    val bankIfsc: String = "",
    val villageOrWard: String = "",
    val blockOrTaluka: String = "",
    val district: String = "",
    val stateName: String = "",
    val pincode: String = "",
    val previousClass: String = "",
    val tcNumber: String = "",
    val tcDate: String = "",
    val mediumOfInstruction: String = "",
    val streamName: String = ""
) {
    fun hasAnyStudentInfoValues(): Boolean =
        gender.isNotBlank() ||
            pen.isNotBlank() ||
            apaarId.isNotBlank() ||
            aadhaarLast4.isNotBlank() ||
            bloodGroup.isNotBlank() ||
            motherTongue.isNotBlank() ||
            socialCategory.isNotBlank() ||
            minorityGroup.isNotBlank() ||
            religion.isNotBlank() ||
            bplCard ||
            ewsEligible ||
            cwsn ||
            disabilityType.isNotBlank() ||
            guardianName.isNotBlank() ||
            parentEmail.isNotBlank() ||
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
            previousClass.isNotBlank() ||
            tcNumber.isNotBlank() ||
            tcDate.isNotBlank() ||
            mediumOfInstruction.isNotBlank() ||
            streamName.isNotBlank()

    fun toStudentInfoRecord(studentId: String, schoolId: String): StudentInfoRecord =
        StudentInfoValidator.normalizedCopy(
            StudentInfoRecord(
                studentId = studentId,
                schoolId = schoolId,
                pen = pen,
                apaarId = apaarId,
                aadhaarLast4 = StudentInfoValidator.sanitizeAadhaarLast4(aadhaarLast4),
                aadhaarOnFile = aadhaarLast4.isNotBlank(),
                gender = gender,
                bloodGroup = bloodGroup,
                motherTongue = motherTongue,
                socialCategory = socialCategory,
                minorityGroup = minorityGroup,
                religion = religion,
                bplCard = bplCard,
                ewsEligible = ewsEligible,
                cwsn = cwsn,
                disabilityType = disabilityType,
                guardianName = guardianName,
                parentEmail = parentEmail,
                annualFamilyIncome = annualFamilyIncome,
                bankAccountHolder = bankAccountHolder,
                bankName = bankName,
                bankAccountNumber = bankAccountNumber,
                bankIfsc = bankIfsc,
                villageOrWard = villageOrWard,
                blockOrTaluka = blockOrTaluka,
                district = district,
                stateName = stateName,
                pincode = pincode,
                previousClass = previousClass,
                tcNumber = tcNumber,
                tcDate = tcDate,
                mediumOfInstruction = mediumOfInstruction,
                streamName = streamName
            )
        )
}

data class BulkImportPreviewRow(
    val rowNumber: Int, // 1-based data row number (row 2 in spreadsheet)
    val values: ImportRowEditableValues,
    val normalizedMobile: String,
    val normalizedSecondMobile: String,
    val problems: List<ImportRowProblem>,
    val action: ImportRowAction,
    val matchedExistingDocId: String? = null,
    val updateDiffs: List<ImportFieldDiff> = emptyList(),
    val isSkippedByUser: Boolean = false,
    val actionOverride: ImportRowActionOverride = ImportRowActionOverride.AUTO
) {
    val hasBlockingErrors: Boolean get() = problems.any { it.isBlocking }
    val hasWarnings: Boolean get() = problems.any { !it.isBlocking }
}

data class BulkImportPreviewSummary(
    val rows: List<BulkImportPreviewRow>,
    val addCount: Int,
    val updateCount: Int,
    val skipCount: Int,
    val errorCount: Int,
    val warningCount: Int = rows.count { it.hasWarnings && it.action != ImportRowAction.ERROR && it.action != ImportRowAction.SKIP }
)

data class BulkImportProgressState(
    val completedRows: Int,
    val totalRows: Int,
    val currentBatch: Int,
    val totalBatches: Int
)

data class BulkImportExecutionReport(
    val schoolName: String,
    val session: String,
    val fileName: String,
    val totalRows: Int,
    val addedCount: Int,
    val updatedCount: Int,
    val skippedCount: Int,
    val errorCount: Int,
    val updateMatchingEnabled: Boolean,
    val actorName: String,
    val importedAtMs: Long,
    val rows: List<BulkImportPreviewRow>,
    val savedRowNumbers: Set<Int> = emptySet(),
    val failedRowNumbers: Set<Int> = emptySet(),
    val failedChunkCount: Int = 0,
    val chunkErrorMessage: String? = null
) {
    val hasChunkFailures: Boolean get() = failedRowNumbers.isNotEmpty()
}

class BulkImportPartialFailureException(
    message: String,
    val report: BulkImportExecutionReport,
    cause: Throwable? = null
) : RuntimeException(message, cause)

data class BulkImportLogRecord(
    val id: String,
    val schoolId: String,
    val session: String,
    val fileName: String,
    val totalRows: Int,
    val addedCount: Int,
    val updatedCount: Int,
    val skippedCount: Int,
    val errorCount: Int,
    val updateMatchingEnabled: Boolean,
    val actorUid: String,
    val actorName: String,
    val importedAtMs: Long,
    val hasPendingWrites: Boolean = false
) {
    fun toFirestoreMap(createdAtValue: Any): Map<String, Any> = mapOf(
        "schoolId" to schoolId,
        "session" to session.trim().take(30),
        "fileName" to fileName.trim().take(160),
        "totalRows" to totalRows.coerceAtLeast(0).toLong(),
        "addedCount" to addedCount.coerceAtLeast(0).toLong(),
        "updatedCount" to updatedCount.coerceAtLeast(0).toLong(),
        "skippedCount" to skippedCount.coerceAtLeast(0).toLong(),
        "errorCount" to errorCount.coerceAtLeast(0).toLong(),
        "updateMatchingEnabled" to updateMatchingEnabled,
        "actorUid" to actorUid,
        "actorName" to actorName.trim().ifBlank { "Owner" }.take(120),
        "importedAtMs" to importedAtMs.coerceAtLeast(0L),
        "createdAt" to createdAtValue
    )

    companion object {
        fun fromMap(docId: String, data: Map<String, Any>?, hasPendingWrites: Boolean = false): BulkImportLogRecord? {
            if (data == null) return null
            val schoolId = (data["schoolId"] as? String)?.trim().orEmpty()
            val session = (data["session"] as? String)?.trim().orEmpty()
            if (schoolId.isEmpty() || session.isEmpty()) return null
            return BulkImportLogRecord(
                id = docId,
                schoolId = schoolId,
                session = session,
                fileName = (data["fileName"] as? String).orEmpty(),
                totalRows = (data["totalRows"] as? Number)?.toInt() ?: 0,
                addedCount = (data["addedCount"] as? Number)?.toInt() ?: 0,
                updatedCount = (data["updatedCount"] as? Number)?.toInt() ?: 0,
                skippedCount = (data["skippedCount"] as? Number)?.toInt() ?: 0,
                errorCount = (data["errorCount"] as? Number)?.toInt() ?: 0,
                updateMatchingEnabled = (data["updateMatchingEnabled"] as? Boolean) ?: false,
                actorUid = (data["actorUid"] as? String).orEmpty(),
                actorName = (data["actorName"] as? String).orEmpty(),
                importedAtMs = (data["importedAtMs"] as? Number)?.toLong() ?: 0L,
                hasPendingWrites = hasPendingWrites
            )
        }
    }
}

object BulkStudentImportEngine {

    private val isoDateFormatter = DateTimeFormatter.ISO_LOCAL_DATE
    private val supportedDateParsers: List<DateTimeFormatter> = listOf(
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("uuuu-M-d").toFormatter(Locale.US).withResolverStyle(ResolverStyle.STRICT),
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("uuuu/M/d").toFormatter(Locale.US).withResolverStyle(ResolverStyle.STRICT),
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("d/M/uuuu").toFormatter(Locale.US).withResolverStyle(ResolverStyle.STRICT),
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("d-M-uuuu").toFormatter(Locale.US).withResolverStyle(ResolverStyle.STRICT),
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("d.M.uuuu").toFormatter(Locale.US).withResolverStyle(ResolverStyle.STRICT),
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("d-MMM-uuuu").toFormatter(Locale.US).withResolverStyle(ResolverStyle.STRICT),
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("d MMM uuuu").toFormatter(Locale.US).withResolverStyle(ResolverStyle.STRICT),
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("MMM d, uuuu").toFormatter(Locale.US).withResolverStyle(ResolverStyle.STRICT)
    )
    private val excelSerialDateRegex = Regex("^\\d{4,5}(\\.0+)?$")
    private val classWordAliases: Map<String, String> = mapOf(
        "one" to "1st", "first" to "1st", "पहली" to "1st",
        "two" to "2nd", "second" to "2nd", "दूसरी" to "2nd",
        "three" to "3rd", "third" to "3rd", "तीसरी" to "3rd",
        "four" to "4th", "fourth" to "4th", "चौथी" to "4th",
        "five" to "5th", "fifth" to "5th", "पांचवीं" to "5th", "पाँचवीं" to "5th",
        "six" to "6th", "sixth" to "6th", "छठी" to "6th",
        "seven" to "7th", "seventh" to "7th", "सातवीं" to "7th",
        "eight" to "8th", "eighth" to "8th", "आठवीं" to "8th",
        "nine" to "9th", "ninth" to "9th", "नौवीं" to "9th",
        "ten" to "10th", "tenth" to "10th", "दसवीं" to "10th",
        "eleven" to "11th", "eleventh" to "11th", "ग्यारहवीं" to "11th",
        "twelve" to "12th", "twelfth" to "12th", "बारहवीं" to "12th",
        "kg" to "UKG", "k.g." to "UKG", "k.g" to "UKG", "यूकेजी" to "UKG", "केजी" to "UKG",
        "lkg" to "LKG", "l.k.g." to "LKG", "l.k.g" to "LKG", "एलकेजी" to "LKG",
        "pg" to "Nursery", "playgroup" to "Nursery", "pre-nursery" to "Nursery", "नर्सरी" to "Nursery", "प्लेग्रुप" to "Nursery"
    )

    /** Bilingual Hindi + English sample CSV ready to open in Excel or Google Sheets. */
    fun buildSampleCsv(): String {
        val header = listOf(
            "Student Name / छात्र का नाम",
            "Class / कक्षा",
            "Section / सेक्शन",
            "Roll No / रोल नं.",
            "Admission No / प्रवेश संख्या",
            "Father Name / पिता का नाम",
            "Mother Name / माता का नाम",
            "Guardian Mobile / अभिभावक मोबाइल",
            "Second Mobile / दूसरा मोबाइल",
            "DOB / जन्म तिथि",
            "Address / पता",
            "Uses Transport / वाहन (Yes/No)",
            "Transport Amount / वाहन शुल्क",
            "Transport Route / रूट",
            "Admission Date / प्रवेश तिथि",
            "Previous School / पिछला स्कूल",
            "Gender / लिंग",
            "PEN",
            "APAAR ID",
            "Aadhaar Last 4 / आधार अंतिम 4 अंक",
            "Mother Tongue / मातृभाषा",
            "Social Category / सामाजिक वर्ग",
            "District / जिला",
            "Pincode / पिनकोड"
        ).joinToString(",") { csvEscape(it) }

        val row1 = listOf(
            "Aarav Sharma", "1st", "A", "1", "ADM-101",
            "Rajesh Sharma", "Sunita Sharma", "9839100001", "",
            "2019-05-14", "Civil Lines, Ward 4", "Yes", "400", "Bus Route 1", "2026-04-02", "",
            "Male", "", "", "4321", "Hindi", "General", "Indore", "452001"
        ).joinToString(",") { csvEscape(it) }

        val row2 = listOf(
            "Ananya Verma", "2nd", "A", "2", "ADM-102",
            "Mahesh Verma", "Kavita Verma", "+91 9839100002", "9839100099",
            "2018-09-20", "Station Road", "No", "0", "", "2026-04-03", "Bal Vidya Mandir",
            "Female", "", "", "8765", "Hindi", "OBC", "Indore", "452002"
        ).joinToString(",") { csvEscape(it) }

        return "\uFEFF$header\n$row1\n$row2\n"
    }

    /**
     * Byte-level encoding detector supporting UTF-8 BOM, UTF-16 LE/BE BOM, strict UTF-8,
     * and safe fallback to Windows-1252 (`Cp1252`) for legacy Excel/Hindi exports.
     */
    fun decodeTabularBytes(bytes: ByteArray): DecodedTabularText {
        if (bytes.isEmpty()) return DecodedTabularText("", "UTF-8")
        if (bytes.size >= 3 &&
            (bytes[0].toInt() and 0xFF) == 0xEF &&
            (bytes[1].toInt() and 0xFF) == 0xBB &&
            (bytes[2].toInt() and 0xFF) == 0xBF
        ) {
            return DecodedTabularText(
                text = String(bytes, 3, bytes.size - 3, Charsets.UTF_8),
                encodingLabel = "UTF-8 BOM"
            )
        }
        if (bytes.size >= 2) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            if (b0 == 0xFF && b1 == 0xFE) {
                return DecodedTabularText(
                    text = String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE),
                    encodingLabel = "UTF-16 LE"
                )
            }
            if (b0 == 0xFE && b1 == 0xFF) {
                return DecodedTabularText(
                    text = String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE),
                    encodingLabel = "UTF-16 BE"
                )
            }
        }
        return try {
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            val decoded = decoder.decode(ByteBuffer.wrap(bytes)).toString()
            DecodedTabularText(decoded, "UTF-8")
        } catch (_: Exception) {
            val cp1252 = runCatching { Charset.forName("windows-1252") }.getOrElse { Charsets.ISO_8859_1 }
            DecodedTabularText(String(bytes, cp1252), "Windows-1252")
        }
    }

    /** Auto-detects comma `,`, semicolon `;`, or tab `\t` outside quotes on sample lines. */
    fun detectDelimiter(csvText: String): Char {
        val clean = csvText.removePrefix("\uFEFF")
        if (clean.isBlank()) return ','
        val candidates = listOf(',', ';', '\t')
        val lineCounts = candidates.associateWith { mutableListOf<Int>() }
        var inQuotes = false
        var lineIndex = 0
        val currentCounts = mutableMapOf(',' to 0, ';' to 0, '\t' to 0)
        var i = 0
        while (i < clean.length && lineIndex < 5) {
            val ch = clean[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < clean.length && clean[i + 1] == '"') i++ else inQuotes = false
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    ',', ';', '\t' -> currentCounts[ch] = (currentCounts[ch] ?: 0) + 1
                    '\r', '\n' -> {
                        if (ch == '\r' && i + 1 < clean.length && clean[i + 1] == '\n') i++
                        if (currentCounts.values.any { it > 0 } || lineIndex > 0) {
                            candidates.forEach { d -> lineCounts[d]?.add(currentCounts[d] ?: 0) }
                            lineIndex++
                        }
                        candidates.forEach { d -> currentCounts[d] = 0 }
                    }
                }
            }
            i++
        }
        if (lineIndex < 5 && currentCounts.values.any { it > 0 }) {
            candidates.forEach { d -> lineCounts[d]?.add(currentCounts[d] ?: 0) }
        }
        return candidates.maxByOrNull { d ->
            val counts = lineCounts[d].orEmpty().filter { it > 0 }
            if (counts.isEmpty()) 0 else counts.sum() * 10 + counts.size
        } ?: ','
    }

    fun parseCsvBytes(bytes: ByteArray, fileName: String = "students.csv"): Result<ParsedTabularFile> {
        val decoded = decodeTabularBytes(bytes)
        return parseCsvText(decoded.text, fileName = fileName, detectedEncoding = decoded.encodingLabel)
    }

    private const val MAX_CSV_CHARS = 5_000_000
    private const val MAX_CSV_ROWS = 25_000
    private const val MAX_ZIP_ENTRIES = 256
    private const val MAX_XLSX_ENTRY_BYTES = 5 * 1024 * 1024
    private const val MAX_XLSX_TOTAL_BYTES = 10 * 1024 * 1024

    /** Full RFC-4180 CSV/TSV parser supporting BOM, delimiter auto-detect, quoted delimiters/newlines, and blank row skipping. */
    fun parseCsvText(
        csvText: String,
        fileName: String = "students.csv",
        detectedEncoding: String = "UTF-8"
    ): Result<ParsedTabularFile> {
        if (csvText.length > MAX_CSV_CHARS) {
            return Result.failure(IllegalArgumentException("The CSV file exceeds the maximum allowed size (${MAX_CSV_CHARS / 1_000_000} MB characters)."))
        }
        val clean = csvText.removePrefix("\uFEFF")
        if (clean.isBlank()) {
            return Result.failure(IllegalArgumentException("The CSV file is empty."))
        }
        val delimiter = detectDelimiter(clean)
        val records = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val cell = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < clean.length) {
            val ch = clean[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < clean.length && clean[i + 1] == '"') {
                        cell.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    cell.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    delimiter -> {
                        currentRow.add(cell.toString().trim())
                        cell.setLength(0)
                    }
                    '\r' -> {
                        if (i + 1 < clean.length && clean[i + 1] == '\n') i++
                        currentRow.add(cell.toString().trim())
                        cell.setLength(0)
                        if (currentRow.any { it.isNotEmpty() }) {
                            if (records.size >= MAX_CSV_ROWS) {
                                return Result.failure(IllegalArgumentException("The CSV file exceeds the maximum allowed $MAX_CSV_ROWS rows."))
                            }
                            records.add(currentRow.toList())
                        }
                        currentRow.clear()
                    }
                    '\n' -> {
                        currentRow.add(cell.toString().trim())
                        cell.setLength(0)
                        if (currentRow.any { it.isNotEmpty() }) {
                            if (records.size >= MAX_CSV_ROWS) {
                                return Result.failure(IllegalArgumentException("The CSV file exceeds the maximum allowed $MAX_CSV_ROWS rows."))
                            }
                            records.add(currentRow.toList())
                        }
                        currentRow.clear()
                    }
                    else -> cell.append(ch)
                }
            }
            i++
        }
        if (cell.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(cell.toString().trim())
            if (currentRow.any { it.isNotEmpty() }) {
                if (records.size >= MAX_CSV_ROWS) {
                    return Result.failure(IllegalArgumentException("The CSV file exceeds the maximum allowed $MAX_CSV_ROWS rows."))
                }
                records.add(currentRow.toList())
            }
        }
        if (records.isEmpty()) {
            return Result.failure(IllegalArgumentException("No rows found in CSV file."))
        }
        val headers = records.first()
        val dataRows = records.drop(1)
        return Result.success(
            ParsedTabularFile(
                fileName = fileName,
                format = "CSV",
                headers = headers,
                rows = dataRows,
                detectedEncoding = detectedEncoding,
                detectedDelimiter = delimiter
            )
        )
    }

    private fun readBoundedZipEntryBytes(
        zis: ZipInputStream,
        entryName: String,
        maxEntryBytes: Int,
        remainingTotalBytes: Int
    ): ByteArray {
        val cap = minOf(maxEntryBytes, remainingTotalBytes)
        val buffer = ByteArray(8192)
        val out = java.io.ByteArrayOutputStream()
        var total = 0
        while (true) {
            val read = zis.read(buffer)
            if (read <= 0) break
            total += read
            if (total > cap) {
                throw IllegalArgumentException("Excel entry '$entryName' exceeds the safe uncompressed size limit.")
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    /**
     * Lightweight pure-Kotlin Excel `.xlsx` reader using only JDK/Android built-in
     * `ZipInputStream` + XXE-hardened `DocumentBuilderFactory` (zero third-party POI bloat!).
     * Reads `xl/sharedStrings.xml` and the first worksheet `xl/worksheets/sheet1.xml`.
     */
    fun parseXlsxStream(inputStream: InputStream, fileName: String = "students.xlsx"): Result<ParsedTabularFile> {
        return try {
            var sharedStringsBytes: ByteArray? = null
            var sheetBytes: ByteArray? = null
            var firstWorksheetName: String? = null
            var entryCount = 0
            var remainingTotalBytes = MAX_XLSX_TOTAL_BYTES

            ZipInputStream(inputStream).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    entryCount++
                    if (entryCount > MAX_ZIP_ENTRIES) {
                        return Result.failure(IllegalArgumentException("This Excel (.xlsx) archive contains too many entries."))
                    }
                    val name = entry.name.replace('\\', '/')
                    if (name.startsWith("/") || name.split('/').any { it == ".." }) {
                        return Result.failure(IllegalArgumentException("Unsafe archive path detected in Excel (.xlsx) file."))
                    }
                    if (!entry.isDirectory) {
                        when {
                            name.equals("xl/sharedStrings.xml", ignoreCase = true) -> {
                                val bytes = readBoundedZipEntryBytes(zis, name, MAX_XLSX_ENTRY_BYTES, remainingTotalBytes)
                                remainingTotalBytes -= bytes.size
                                sharedStringsBytes = bytes
                            }
                            name.equals("xl/worksheets/sheet1.xml", ignoreCase = true) -> {
                                val bytes = readBoundedZipEntryBytes(zis, name, MAX_XLSX_ENTRY_BYTES, remainingTotalBytes)
                                remainingTotalBytes -= bytes.size
                                sheetBytes = bytes
                                firstWorksheetName = name
                            }
                            sheetBytes == null && name.startsWith("xl/worksheets/sheet", ignoreCase = true) && name.endsWith(".xml", ignoreCase = true) -> {
                                val bytes = readBoundedZipEntryBytes(zis, name, MAX_XLSX_ENTRY_BYTES, remainingTotalBytes)
                                remainingTotalBytes -= bytes.size
                                sheetBytes = bytes
                                firstWorksheetName = name
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            val rawSheet = sheetBytes
                ?: return Result.failure(IllegalArgumentException("Could not find a worksheet inside this Excel (.xlsx) file."))

            val dbf = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = false
                runCatching { setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
                runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
                runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
                runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            }
            val builder = dbf.newDocumentBuilder()

            val sharedStrings = mutableListOf<String>()
            if (sharedStringsBytes != null) {
                val ssDoc = builder.parse(sharedStringsBytes!!.inputStream())
                val siNodes = ssDoc.getElementsByTagName("si")
                for (idx in 0 until siNodes.length) {
                    val si = siNodes.item(idx) as? Element ?: continue
                    val tNodes = si.getElementsByTagName("t")
                    val sb = StringBuilder()
                    for (j in 0 until tNodes.length) {
                        sb.append(tNodes.item(j).textContent.orEmpty())
                    }
                    sharedStrings.add(sb.toString().trim())
                }
            }

            val sheetDoc = builder.parse(rawSheet.inputStream())
            val rowNodes = sheetDoc.getElementsByTagName("row")
            val parsedRows = mutableListOf<List<String>>()
            var maxCols = 0

            for (rIdx in 0 until rowNodes.length) {
                val rowEl = rowNodes.item(rIdx) as? Element ?: continue
                val cellNodes = rowEl.getElementsByTagName("c")
                val rowMap = sortedMapOf<Int, String>()
                for (cIdx in 0 until cellNodes.length) {
                    val cEl = cellNodes.item(cIdx) as? Element ?: continue
                    val ref = cEl.getAttribute("r").orEmpty()
                    val colIdx = columnRefToZeroBasedIndex(ref).takeIf { it >= 0 } ?: cIdx
                    val cellType = cEl.getAttribute("t").orEmpty()
                    val value = when (cellType) {
                        "s" -> {
                            val vText = firstChildTagText(cEl, "v").trim()
                            val ssIdx = vText.toIntOrNull()
                            if (ssIdx != null && ssIdx in sharedStrings.indices) sharedStrings[ssIdx] else ""
                        }
                        "inlineStr" -> {
                            val tNodes = cEl.getElementsByTagName("t")
                            val sb = StringBuilder()
                            for (k in 0 until tNodes.length) sb.append(tNodes.item(k).textContent.orEmpty())
                            sb.toString().trim()
                        }
                        "b" -> if (firstChildTagText(cEl, "v").trim() == "1") "Yes" else "No"
                        else -> {
                            val raw = firstChildTagText(cEl, "v").trim()
                            if (raw.endsWith(".0") && raw.dropLast(2).all { it.isDigit() }) raw.dropLast(2) else raw
                        }
                    }
                    if (value.isNotEmpty()) {
                        rowMap[colIdx] = value
                        if (colIdx + 1 > maxCols) maxCols = colIdx + 1
                    }
                }
                if (rowMap.isNotEmpty()) {
                    val list = MutableList(maxOf(maxCols, (rowMap.lastKey() + 1))) { idx -> rowMap[idx].orEmpty() }
                    if (list.any { it.isNotBlank() }) parsedRows.add(list)
                }
            }

            if (parsedRows.isEmpty()) {
                return Result.failure(IllegalArgumentException("Worksheet (${firstWorksheetName ?: "sheet1"}) has no rows."))
            }
            val normalizedRows = parsedRows.map { row ->
                if (row.size < maxCols) row + List(maxCols - row.size) { "" } else row
            }
            Result.success(
                ParsedTabularFile(
                    fileName = fileName,
                    format = "XLSX",
                    headers = normalizedRows.first(),
                    rows = normalizedRows.drop(1),
                    detectedEncoding = "XLSX XML"
                )
            )
        } catch (e: Exception) {
            Result.failure(
                IllegalArgumentException("Could not read Excel (.xlsx) file: ${e.message ?: "invalid format"}. You can also save as CSV and import.")
            )
        }
    }

    private fun firstChildTagText(parent: Element, tagName: String): String {
        val nodes = parent.getElementsByTagName(tagName)
        return if (nodes.length > 0) nodes.item(0).textContent.orEmpty() else ""
    }

    private fun columnRefToZeroBasedIndex(cellRef: String): Int {
        val letters = cellRef.takeWhile { it.isLetter() }.uppercase(Locale.US)
        if (letters.isEmpty()) return -1
        var col = 0
        for (ch in letters) {
            col = col * 26 + (ch - 'A' + 1)
        }
        return col - 1
    }

    /** Auto-maps CSV/XLSX column indices to [StudentImportField] supporting fuzzy Hindi & English headers. */
    fun autoMapColumns(headers: List<String>): Map<StudentImportField, Int> {
        val mapped = linkedMapOf<StudentImportField, Int>()
        val usedIndices = mutableSetOf<Int>()

        fun matchFirst(field: StudentImportField, predicate: (String) -> Boolean) {
            val idx = headers.indexOfFirst { h ->
                val norm = h.trim().lowercase(Locale.US).replace('_', ' ').replace(Regex("\\s+"), " ")
                norm.isNotEmpty() && predicate(norm)
            }
            if (idx >= 0 && idx !in usedIndices) {
                mapped[field] = idx
                usedIndices.add(idx)
            }
        }

        matchFirst(StudentImportField.NAME) {
            (it.contains("student") && it.contains("name")) ||
                it == "name" ||
                it == "full name" ||
                it.contains("pupil") ||
                it.contains("child name") ||
                it == "naam" ||
                it.contains("छात्र") ||
                it.contains("छात्रा") ||
                it.contains("विद्यार्थी") ||
                it.contains("नाम") && !it.contains("पिता") && !it.contains("माता") && !it.contains("स्कूल")
        }
        matchFirst(StudentImportField.CLASS_NAME) {
            !it.contains("previous") && !it.contains("पिछली") && !it.contains("पूर्व") &&
                (it == "class" || it.startsWith("class") || it == "std" || it == "standard" ||
                    it.contains("grade") || it.contains("kaksha") || it.contains("कक्षा") || it.contains("क्लास"))
        }
        matchFirst(StudentImportField.SECTION) {
            it.contains("section") || it == "sec" || it.startsWith("sec ") || it == "div" ||
                it.contains("division") || it.contains("सेक्शन") || it.contains("अनुभाग") || it.contains("वर्ग")
        }
        matchFirst(StudentImportField.ROLL_NO) {
            it.contains("roll") || it == "r.no" || it == "rno" || it.contains("रोल") || it.contains("अनुक्रमांक")
        }
        matchFirst(StudentImportField.ADM_NO) {
            (it.contains("adm") && !it.contains("date") && !it.contains("तिथि")) ||
                it.contains("प्रवेश संख्या") ||
                it.contains("दाखिला") ||
                it.contains("sr no") ||
                it.contains("sr.no") ||
                it.contains("scholar") ||
                it.contains("reg") ||
                it.contains("enrol")
        }
        matchFirst(StudentImportField.FATHER_NAME) {
            (it.contains("father") && !it.contains("qualification") && !it.contains("occupation")) ||
                it.contains("pita") || it.contains("पिता") ||
                (it.contains("parent") && it.contains("name"))
        }
        matchFirst(StudentImportField.MOTHER_NAME) {
            !it.contains("tongue") && !it.contains("मातृभाषा") &&
                !it.contains("qualification") && !it.contains("occupation") &&
                (it.contains("mother") || it.contains("mata") || it.contains("माता"))
        }
        matchFirst(StudentImportField.GUARDIAN_NAME) {
            (it.contains("guardian") && it.contains("name")) || it.contains("संरक्षक")
        }
        matchFirst(StudentImportField.SECOND_MOBILE) {
            (it.contains("second") || it.contains("alt") || it.contains("emergency") || it.contains("दूसरा") || it.contains("वैकल्पिक")) &&
                (it.contains("mobile") || it.contains("phone") || it.contains("contact") || it.contains("number") || it.contains("no") || it.contains("मोबाइल") || it.contains("फोन"))
        }
        matchFirst(StudentImportField.MOBILE) {
            !it.contains("email") && !it.contains("ईमेल") && !it.contains("name") && !it.contains("नाम") &&
                (it.contains("mobile") || it.contains("phone") || it.contains("guardian") ||
                    it.contains("whatsapp") || it.contains("contact") || it == "cell" ||
                    it.contains("मोबाइल") || it.contains("फोन") || it.contains("दूरभाष") || it.contains("संपर्क"))
        }
        matchFirst(StudentImportField.DOB) {
            it.contains("dob") || it.contains("d.o.b") || it.contains("birth") || it.contains("जन्म")
        }
        matchFirst(StudentImportField.ADDRESS) {
            it.contains("address") || it.contains("addr") || it.contains("residence") ||
                it.contains("पता") || it.contains("निवास")
        }
        matchFirst(StudentImportField.TRANSPORT_AMOUNT) {
            (it.contains("transport") || it.contains("वाहन") || it.contains("bus") || it.contains("van")) &&
                (it.contains("amount") || it.contains("fee") || it.contains("charge") || it.contains("शुल्क") || it.contains("राशि") || it.contains("rs"))
        }
        matchFirst(StudentImportField.TRANSPORT_ROUTE) {
            (it.contains("transport") || it.contains("वाहन") || it.contains("bus") || it.contains("route") || it.contains("रूट")) &&
                (it.contains("route") || it.contains("रूट") || it.contains("stop"))
        }
        matchFirst(StudentImportField.USES_TRANSPORT) {
            it.contains("transport") || it.contains("वाहन") || it.contains("bus") || it.contains("van") || it.contains("conveyance")
        }
        matchFirst(StudentImportField.ADMISSION_DATE) {
            (it.contains("admission") || it.contains("adm") || it.contains("joining") || it.contains("प्रवेश") || it.contains("दाखिला")) &&
                (it.contains("date") || it.contains("dt") || it.contains("तिथि") || it.contains("दिनांक"))
        }
        matchFirst(StudentImportField.PREVIOUS_SCHOOL) {
            it.contains("previous school") || it.contains("prev school") || it.contains("last school") ||
                it.contains("पिछला स्कूल") || it.contains("पूर्व विद्यालय")
        }
        matchFirst(StudentImportField.GENDER) {
            it == "gender" || it == "sex" || it.contains("gender") || it.contains("लिंग")
        }
        matchFirst(StudentImportField.PEN) {
            it == "pen" || it.startsWith("pen ") || it.contains("permanent education") || it.contains("pen no")
        }
        matchFirst(StudentImportField.APAAR_ID) {
            it.contains("apaar") || it.contains("abc id")
        }
        matchFirst(StudentImportField.AADHAAR_LAST4) {
            it.contains("aadhaar") || it.contains("aadhar") || it.contains("आधार")
        }
        matchFirst(StudentImportField.BLOOD_GROUP) {
            it.contains("blood") || it.contains("रक्त")
        }
        matchFirst(StudentImportField.MOTHER_TONGUE) {
            it.contains("tongue") || it.contains("मातृभाषा")
        }
        matchFirst(StudentImportField.SOCIAL_CATEGORY) {
            it.contains("category") || it.contains("caste") || it.contains("सामाजिक") || it.contains("वर्ग")
        }
        matchFirst(StudentImportField.MINORITY_GROUP) {
            it.contains("minority") || it.contains("अल्पसंख्यक")
        }
        matchFirst(StudentImportField.RELIGION) {
            it.contains("religion") || it.contains("धर्म")
        }
        matchFirst(StudentImportField.BPL_CARD) {
            it.contains("bpl")
        }
        matchFirst(StudentImportField.EWS_ELIGIBLE) {
            it.contains("ews")
        }
        matchFirst(StudentImportField.CWSN) {
            it.contains("cwsn") || it.contains("दिव्यांग")
        }
        matchFirst(StudentImportField.DISABILITY_TYPE) {
            it.contains("disability") || it.contains("दिव्यांगता")
        }
        matchFirst(StudentImportField.PARENT_EMAIL) {
            it.contains("email") || it.contains("e-mail") || it.contains("ईमेल")
        }
        matchFirst(StudentImportField.ANNUAL_FAMILY_INCOME) {
            it.contains("income") || it.contains("आय")
        }
        matchFirst(StudentImportField.BANK_ACCOUNT_HOLDER) {
            it.contains("account holder") || it.contains("खाताधारक")
        }
        matchFirst(StudentImportField.BANK_ACCOUNT_NUMBER) {
            (it.contains("account") || it.contains("a/c") || it.contains("ac no") || it.contains("खाता")) &&
                (it.contains("no") || it.contains("num") || it.contains("संख्या"))
        }
        matchFirst(StudentImportField.BANK_IFSC) {
            it.contains("ifsc")
        }
        matchFirst(StudentImportField.BANK_NAME) {
            it.contains("bank") || it.contains("बैंक")
        }
        matchFirst(StudentImportField.VILLAGE_OR_WARD) {
            it.contains("village") || it.contains("ward") || it.contains("गाँव") || it.contains("वार्ड")
        }
        matchFirst(StudentImportField.BLOCK_OR_TALUKA) {
            it.contains("block") || it.contains("taluka") || it.contains("tehsil") || it.contains("ब्लॉक") || it.contains("तहसील")
        }
        matchFirst(StudentImportField.DISTRICT) {
            it.contains("district") || it.contains("dist") || it.contains("जिला")
        }
        matchFirst(StudentImportField.STATE_NAME) {
            it == "state" || it.contains("state name") || it.contains("राज्य")
        }
        matchFirst(StudentImportField.PINCODE) {
            it.contains("pin") || it.contains("postal") || it.contains("zip") || it.contains("पिनकोड")
        }
        matchFirst(StudentImportField.PREVIOUS_CLASS) {
            (it.contains("previous") || it.contains("prev") || it.contains("पिछली")) && (it.contains("class") || it.contains("कक्षा"))
        }
        matchFirst(StudentImportField.TC_NUMBER) {
            it.contains("tc no") || it.contains("tc number") || it.contains("tc नंबर")
        }
        matchFirst(StudentImportField.TC_DATE) {
            it.contains("tc date") || it.contains("tc तिथि")
        }
        matchFirst(StudentImportField.MEDIUM_OF_INSTRUCTION) {
            it.contains("medium") || it.contains("माध्यम")
        }
        matchFirst(StudentImportField.STREAM_NAME) {
            it.contains("stream") || it.contains("संकाय")
        }
        return mapped
    }

    /**
     * Parses CSV/XLSX dates (`dd/MM/yyyy`, `dd-MM-yyyy`, `yyyy-MM-dd`, `d-MMM-yyyy`,
     * Excel numeric serials) into canonical `yyyy-MM-dd`. Blank returns `""`, invalid returns `null`.
     */
    fun normalizeImportDate(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        if (excelSerialDateRegex.matches(trimmed)) {
            val serial = trimmed.substringBefore('.').toLongOrNull()
            if (serial != null && serial in 1000L..80000L) {
                val epoch = LocalDate.of(1899, 12, 30)
                val adjusted = if (serial < 60L) serial + 1L else serial
                return epoch.plusDays(adjusted).format(isoDateFormatter)
            }
            return null
        }
        val clean = trimmed.replace(Regex("\\s+"), " ")
        for (fmt in supportedDateParsers) {
            val parsed = runCatching { LocalDate.parse(clean, fmt) }.getOrNull()
            if (parsed != null && parsed.year in 1950..2099) {
                return parsed.format(isoDateFormatter)
            }
        }
        // Handle 2-digit year dd/MM/yy or dd-MM-yy
        val twoDigitMatch = Regex("^(\\d{1,2})[/\\-.](\\d{1,2})[/\\-.](\\d{2})$").matchEntire(clean)
        if (twoDigitMatch != null) {
            val d = twoDigitMatch.groupValues[1].toIntOrNull()
            val m = twoDigitMatch.groupValues[2].toIntOrNull()
            val y2 = twoDigitMatch.groupValues[3].toIntOrNull()
            if (d != null && m != null && y2 != null) {
                val fullYear = if (y2 <= 49) 2000 + y2 else 1900 + y2
                val parsed = runCatching { LocalDate.of(fullYear, m, d) }.getOrNull()
                if (parsed != null) return parsed.format(isoDateFormatter)
            }
        }
        return null
    }

    /** Normalizes aliases like `"6"`, `"VI"`, `"Six"`, `"Class 6"`, `"कक्षा ६"`, `"छठी"` -> canonical school class name. */
    fun normalizeImportClassName(rawClass: String, validClassNames: List<String> = emptyList()): String {
        val trimmed = rawClass.trim()
        if (trimmed.isEmpty()) return ""
        validClassNames.firstOrNull { it.equals(trimmed, ignoreCase = true) }?.let { return it }
        val devanagariToAscii = trimmed.map { ch ->
            if (ch in '\u0966'..'\u096F') ('0'.code + (ch.code - '\u0966'.code)).toChar() else ch
        }.joinToString("")
        var stripped = devanagariToAscii.lowercase(Locale.US)
            .replace(Regex("^(class|cls|std|standard|grade|kaksha|कक्षा|क्लास)\\s*[:\\-.]?\\s*"), "")
            .trim()
            .trimEnd('.')
        val wordMapped = classWordAliases[stripped]
        if (wordMapped != null) stripped = wordMapped
        val normalized = DefaultSchoolTemplate.normalizeClassName(stripped, validClassNames)
        validClassNames.firstOrNull { it.equals(normalized, ignoreCase = true) }?.let { return it }
        val digitsOnly = normalized.lowercase(Locale.US)
            .removeSuffix("st")
            .removeSuffix("nd")
            .removeSuffix("rd")
            .removeSuffix("th")
        if (digitsOnly.isNotEmpty() && digitsOnly.all { it.isDigit() }) {
            validClassNames.firstOrNull { it.trim() == digitsOnly }?.let { return it }
        }
        return normalized
    }

    /** Cleans prefixes like `"Sec A"`, `"Section B"` -> `"A"`, `"B"`. */
    fun normalizeImportSection(rawSection: String): String {
        val stripped = rawSection.trim()
            .replace(Regex("^(section|sec|division|div|सेक्शन|अनुभाग)\\s*[:\\-.]?\\s*", RegexOption.IGNORE_CASE), "")
            .trim()
            .uppercase(Locale.US)
        return stripped.ifBlank { "A" }.take(10)
    }

    private fun parseYesNo(raw: String): Boolean {
        val v = raw.trim().lowercase(Locale.US)
        return v in setOf("yes", "y", "true", "1", "हाँ", "हा", "haan", "ha")
    }

    fun extractEditableRow(
        rawRow: List<String>,
        mapping: Map<StudentImportField, Int>
    ): ImportRowEditableValues {
        fun get(f: StudentImportField): String {
            val idx = mapping[f] ?: return ""
            return rawRow.getOrNull(idx)?.trim().orEmpty()
        }
        val transportAmt = get(StudentImportField.TRANSPORT_AMOUNT).filter { it.isDigit() }.toIntOrNull() ?: 0
        val usesTransport = parseYesNo(get(StudentImportField.USES_TRANSPORT)) || transportAmt > 0 || get(StudentImportField.TRANSPORT_ROUTE).isNotBlank()
        return ImportRowEditableValues(
            name = get(StudentImportField.NAME),
            className = get(StudentImportField.CLASS_NAME),
            section = normalizeImportSection(get(StudentImportField.SECTION)),
            rollNo = get(StudentImportField.ROLL_NO).filter { it.isDigit() },
            admNo = get(StudentImportField.ADM_NO),
            fatherName = get(StudentImportField.FATHER_NAME),
            motherName = get(StudentImportField.MOTHER_NAME),
            mobile = get(StudentImportField.MOBILE),
            secondMobile = get(StudentImportField.SECOND_MOBILE),
            dob = get(StudentImportField.DOB),
            address = get(StudentImportField.ADDRESS),
            usesTransport = usesTransport,
            transportAmount = if (usesTransport) transportAmt else 0,
            transportRoute = if (usesTransport) get(StudentImportField.TRANSPORT_ROUTE) else "",
            admissionDate = get(StudentImportField.ADMISSION_DATE),
            previousSchool = get(StudentImportField.PREVIOUS_SCHOOL),
            gender = StudentGender.fromRaw(get(StudentImportField.GENDER)).wireValue,
            pen = get(StudentImportField.PEN).filter { it.isDigit() },
            apaarId = get(StudentImportField.APAAR_ID).filter { it.isDigit() },
            aadhaarLast4 = StudentInfoValidator.sanitizeAadhaarLast4(get(StudentImportField.AADHAAR_LAST4)),
            bloodGroup = BloodGroupOption.fromRaw(get(StudentImportField.BLOOD_GROUP)).wireValue,
            motherTongue = get(StudentImportField.MOTHER_TONGUE),
            socialCategory = SocialCategory.fromRaw(get(StudentImportField.SOCIAL_CATEGORY)).wireValue,
            minorityGroup = MinorityGroup.fromRaw(get(StudentImportField.MINORITY_GROUP)).wireValue,
            religion = get(StudentImportField.RELIGION),
            bplCard = parseYesNo(get(StudentImportField.BPL_CARD)),
            ewsEligible = parseYesNo(get(StudentImportField.EWS_ELIGIBLE)),
            cwsn = parseYesNo(get(StudentImportField.CWSN)),
            disabilityType = get(StudentImportField.DISABILITY_TYPE),
            guardianName = get(StudentImportField.GUARDIAN_NAME),
            parentEmail = get(StudentImportField.PARENT_EMAIL),
            annualFamilyIncome = get(StudentImportField.ANNUAL_FAMILY_INCOME).filter { it.isDigit() }.toLongOrNull() ?: 0L,
            bankAccountHolder = get(StudentImportField.BANK_ACCOUNT_HOLDER),
            bankName = get(StudentImportField.BANK_NAME),
            bankAccountNumber = get(StudentImportField.BANK_ACCOUNT_NUMBER),
            bankIfsc = get(StudentImportField.BANK_IFSC).uppercase(Locale.US),
            villageOrWard = get(StudentImportField.VILLAGE_OR_WARD),
            blockOrTaluka = get(StudentImportField.BLOCK_OR_TALUKA),
            district = get(StudentImportField.DISTRICT),
            stateName = get(StudentImportField.STATE_NAME),
            pincode = get(StudentImportField.PINCODE).filter { it.isDigit() }.take(6),
            previousClass = get(StudentImportField.PREVIOUS_CLASS),
            tcNumber = get(StudentImportField.TC_NUMBER),
            tcDate = get(StudentImportField.TC_DATE),
            mediumOfInstruction = get(StudentImportField.MEDIUM_OF_INSTRUCTION),
            streamName = get(StudentImportField.STREAM_NAME)
        )
    }

    /**
     * Validates every row using [WhatsAppPhoneNormalizer], canonical date/class/section cleanups,
     * exact admission number conflicts, non-blocking yellow warnings for `name + fatherName + dob`
     * (never matching/blocking on mobile alone), and per-row [ImportRowActionOverride].
     */
    fun validateAndPreviewRows(
        rawRows: List<List<String>>,
        mapping: Map<StudentImportField, Int>,
        validClassNames: List<String>,
        existingStudentsInSession: List<Pair<String, StudentEntity>>, // (docId, entity)
        updateMatchingAdmNo: Boolean = false,
        editedOverrides: Map<Int, ImportRowEditableValues> = emptyMap(),
        skippedRowNumbers: Set<Int> = emptySet(),
        rowActionOverrides: Map<Int, ImportRowActionOverride> = emptyMap(),
        overwriteExistingNonEmpty: Boolean = true
    ): BulkImportPreviewSummary {
        val validClassLookup = validClassNames.associateBy { it.trim().lowercase(Locale.US) }
        val existingByAdmLower = existingStudentsInSession
            .filter { it.second.admNo.isNotBlank() }
            .associateBy { it.second.admNo.trim().lowercase(Locale.US) }
        val existingDocIdByLongId = existingStudentsInSession.associate { it.second.id to it.first }
        val existingSchoolId = existingStudentsInSession.firstOrNull()?.second?.schoolId ?: 1L
        val duplicateIndex = if (existingStudentsInSession.isNotEmpty()) {
            DuplicateStudentEngine.DuplicateStudentIndex.build(existingStudentsInSession.map { it.second })
        } else {
            null
        }

        val existingByNameFatherDob = existingStudentsInSession.mapNotNull { pair ->
            val st = pair.second
            val normDob = normalizeImportDate(st.dob).orEmpty()
            val key = buildNameFatherDobKey(st.name, st.fatherName, normDob)
            if (key != null) key to pair else null
        }.toMap()

        val extracted = rawRows.mapIndexed { idx, row ->
            val rowNum = idx + 1
            val vals = editedOverrides[rowNum] ?: extractEditableRow(row, mapping)
            Triple(rowNum, row, vals)
        }
        val admOccurrencesInFile = mutableMapOf<String, Int>()
        for ((rowNum, _, vals) in extracted) {
            val ov = rowActionOverrides[rowNum] ?: ImportRowActionOverride.AUTO
            if (rowNum in skippedRowNumbers || ov == ImportRowActionOverride.SKIP) continue
            val admKey = vals.admNo.trim().lowercase(Locale.US)
            if (admKey.isNotEmpty()) {
                admOccurrencesInFile[admKey] = (admOccurrencesInFile[admKey] ?: 0) + 1
            }
        }
        val existingByClassSecRoll = existingStudentsInSession
            .filter { StudentLifecycle.isActive(it.second) && it.second.rollNo > 0 }
            .associateBy { pair ->
                val st = pair.second
                "${st.className.trim().lowercase(Locale.US)}|${normalizeImportSection(st.section)}|${st.rollNo}"
            }

        val seenAdmInFile = mutableSetOf<String>()
        val seenNameFatherDobInFile = mutableMapOf<String, Int>()
        val seenRollInFile = mutableMapOf<String, Int>()

        val previewRows = extracted.map { (rowNum, rawRowCells, rawVals) ->
            val override = rowActionOverrides[rowNum] ?: ImportRowActionOverride.AUTO
            val isSkipped = (rowNum in skippedRowNumbers) || override == ImportRowActionOverride.SKIP
            val problems = mutableListOf<ImportRowProblem>()

            val normalizedClass = normalizeImportClassName(rawVals.className, validClassNames)
            val canonicalClass = validClassLookup[normalizedClass.trim().lowercase(Locale.US)]
            val normalizedSection = normalizeImportSection(rawVals.section)
            val parsedDob = normalizeImportDate(rawVals.dob)
            val parsedAdmDate = normalizeImportDate(rawVals.admissionDate)
            val parsedTcDate = normalizeImportDate(rawVals.tcDate)
            val sanitizedLast4 = StudentInfoValidator.sanitizeAadhaarLast4(rawVals.aadhaarLast4)

            val resolvedVals = rawVals.copy(
                className = canonicalClass ?: normalizedClass.ifBlank { rawVals.className },
                section = normalizedSection,
                dob = parsedDob ?: rawVals.dob.trim(),
                admissionDate = parsedAdmDate ?: rawVals.admissionDate.trim(),
                aadhaarLast4 = sanitizedLast4,
                tcDate = parsedTcDate ?: rawVals.tcDate.trim()
            )

            if (!isSkipped) {
                if (resolvedVals.name.trim().isEmpty()) {
                    problems += ImportRowProblem(ImportRowProblemKind.MISSING_NAME, "Student name is required.")
                }
                if (resolvedVals.className.trim().isEmpty() || (validClassLookup.isNotEmpty() && canonicalClass == null)) {
                    problems += ImportRowProblem(
                        ImportRowProblemKind.INVALID_CLASS,
                        "Class '${rawVals.className}' does not match school classes (${validClassNames.joinToString(", ")})."
                    )
                }
                if (rawVals.dob.trim().isNotEmpty() && parsedDob == null) {
                    problems += ImportRowProblem(
                        ImportRowProblemKind.INVALID_DATE,
                        "DOB '${rawVals.dob}' could not be parsed. Use dd/MM/yyyy or yyyy-MM-dd."
                    )
                }
                if (rawVals.admissionDate.trim().isNotEmpty() && parsedAdmDate == null) {
                    problems += ImportRowProblem(
                        ImportRowProblemKind.INVALID_DATE,
                        "Admission date '${rawVals.admissionDate}' could not be parsed. Use dd/MM/yyyy or yyyy-MM-dd."
                    )
                }
                val aadhaarCol = mapping[StudentImportField.AADHAAR_LAST4]
                if (aadhaarCol != null) {
                    val rawAadhaarDigits = rawRowCells.getOrNull(aadhaarCol).orEmpty().count { it.isDigit() }
                    if (rawAadhaarDigits > 4 && sanitizedLast4.isNotEmpty()) {
                        problems += ImportRowProblem(
                            kind = ImportRowProblemKind.INVALID_UDISE_FIELD,
                            message = "Full Aadhaar digits stripped for privacy; keeping only last 4 ($sanitizedLast4).",
                            isBlocking = false
                        )
                    }
                }
                if (resolvedVals.hasAnyStudentInfoValues()) {
                    StudentInfoValidator.validate(resolvedVals.toStudentInfoRecord("preview", "preview"))
                        .forEach { issue ->
                            problems += ImportRowProblem(
                                kind = ImportRowProblemKind.INVALID_UDISE_FIELD,
                                message = issue.messageEn,
                                isBlocking = false
                            )
                        }
                }
            }

            var normMobile = ""
            if (resolvedVals.mobile.trim().isNotEmpty()) {
                when (val res = WhatsAppPhoneNormalizer.normalizeIndianMobile(resolvedVals.mobile)) {
                    is PhoneValidationResult.Valid -> normMobile = res.e164WithPlus
                    is PhoneValidationResult.Invalid -> if (!isSkipped) {
                        problems += ImportRowProblem(
                            ImportRowProblemKind.INVALID_MOBILE,
                            "Mobile '${resolvedVals.mobile}': ${res.reason}"
                        )
                    }
                }
            }

            var normSecondMobile = ""
            if (resolvedVals.secondMobile.trim().isNotEmpty()) {
                when (val res = WhatsAppPhoneNormalizer.normalizeIndianMobile(resolvedVals.secondMobile)) {
                    is PhoneValidationResult.Valid -> normSecondMobile = res.e164WithPlus
                    is PhoneValidationResult.Invalid -> if (!isSkipped) {
                        problems += ImportRowProblem(
                            ImportRowProblemKind.INVALID_MOBILE,
                            "Second mobile '${resolvedVals.secondMobile}': ${res.reason}"
                        )
                    }
                }
            }

            val admKey = resolvedVals.admNo.trim().lowercase(Locale.US)
            var matchedExistingDocId: String? = null
            var matchedByAdmNo = false
            val updateDiffs = mutableListOf<ImportFieldDiff>()

            if (!isSkipped && admKey.isNotEmpty()) {
                if ((admOccurrencesInFile[admKey] ?: 0) > 1 && !seenAdmInFile.add(admKey)) {
                    problems += ImportRowProblem(
                        ImportRowProblemKind.DUPLICATE_ADM_IN_FILE,
                        "Admission no. '${resolvedVals.admNo}' appears multiple times in this file."
                    )
                } else {
                    seenAdmInFile.add(admKey)
                }

                val existingMatch = existingByAdmLower[admKey]
                if (existingMatch != null) {
                    matchedExistingDocId = existingMatch.first
                    matchedByAdmNo = true
                    val wantsUpdate = override == ImportRowActionOverride.UPDATE ||
                        (override == ImportRowActionOverride.AUTO && updateMatchingAdmNo)
                    if (!wantsUpdate) {
                        problems += ImportRowProblem(
                            ImportRowProblemKind.EXISTING_ADM_CONFLICT,
                            "Admission no. '${resolvedVals.admNo}' already belongs to ${existingMatch.second.name} (${existingMatch.second.className}). Enable 'Update matching admission numbers', switch row to Update, or Skip."
                        )
                    } else {
                        computeUpdateDiffs(existingMatch.second, resolvedVals, normMobile, overwriteExistingNonEmpty, updateDiffs)
                    }
                }
            }

            // Soft yellow non-blocking warning on exact/Hindi-English fuzzy duplicate (both DB & within-file; never mobile alone)
            val identityDob = parsedDob ?: ""
            val identityKey = if (!isSkipped) buildNameFatherDobKey(resolvedVals.name, resolvedVals.fatherName, identityDob) else null
            if (!isSkipped && identityKey != null) {
                val firstFileRow = seenNameFatherDobInFile[identityKey]
                if (firstFileRow != null) {
                    problems += ImportRowProblem(
                        kind = ImportRowProblemKind.DUPLICATE_STUDENT,
                        message = "Possible duplicate in file (matches row #$firstFileRow: '${resolvedVals.name}', Father: '${resolvedVals.fatherName}', DOB: $identityDob).",
                        isBlocking = false
                    )
                } else {
                    seenNameFatherDobInFile[identityKey] = rowNum
                }
            }
            if (!isSkipped && !matchedByAdmNo) {
                val exactDbDup = if (identityKey != null) existingByNameFatherDob[identityKey] else null
                val fuzzyMatches = if (duplicateIndex != null) {
                    duplicateIndex.findDuplicates(
                        DuplicateCandidateInput(
                            schoolId = existingSchoolId,
                            name = resolvedVals.name,
                            fatherName = resolvedVals.fatherName,
                            motherName = resolvedVals.motherName,
                            dob = identityDob,
                            mobile = normMobile.ifBlank { resolvedVals.mobile },
                            secondMobile = normSecondMobile.ifBlank { resolvedVals.secondMobile },
                            admNo = resolvedVals.admNo,
                            className = resolvedVals.className
                        ),
                        maxResults = 1
                    ).filter { it.confidence == DuplicateConfidence.STRONG || it.confidence == DuplicateConfidence.MEDIUM }
                } else {
                    emptyList()
                }
                val topFuzzy = fuzzyMatches.firstOrNull()
                if (exactDbDup != null) {
                    matchedExistingDocId = exactDbDup.first
                    if (override == ImportRowActionOverride.UPDATE) {
                        computeUpdateDiffs(exactDbDup.second, resolvedVals, normMobile, overwriteExistingNonEmpty, updateDiffs)
                    }
                    problems += ImportRowProblem(
                        kind = ImportRowProblemKind.DUPLICATE_STUDENT,
                        message = "Possible duplicate in school: '${exactDbDup.second.name}' (Father: ${exactDbDup.second.fatherName}, DOB: $identityDob) already in ${exactDbDup.second.className}-${exactDbDup.second.section}.",
                        isBlocking = false
                    )
                } else if (topFuzzy != null) {
                    val exStudent = topFuzzy.existingStudent
                    matchedExistingDocId = existingDocIdByLongId[exStudent.id]
                    if (override == ImportRowActionOverride.UPDATE) {
                        computeUpdateDiffs(exStudent, resolvedVals, normMobile, overwriteExistingNonEmpty, updateDiffs)
                    }
                    problems += ImportRowProblem(
                        kind = ImportRowProblemKind.DUPLICATE_STUDENT,
                        message = "Possible duplicate (${topFuzzy.confidence.labelEn}): '${exStudent.name}' (${topFuzzy.reasonsEn.joinToString(", ")}) in ${exStudent.className}-${exStudent.section}.",
                        isBlocking = false
                    )
                }
            }

            // Non-blocking warning for duplicate Roll No within same (className, section)
            val rollInt = resolvedVals.rollNo.trim().toIntOrNull() ?: 0
            if (!isSkipped && rollInt > 0 && resolvedVals.className.trim().isNotEmpty()) {
                val rollKey = "${resolvedVals.className.trim().lowercase(Locale.US)}|${resolvedVals.section}|$rollInt"
                val firstRollRow = seenRollInFile[rollKey]
                if (firstRollRow != null) {
                    problems += ImportRowProblem(
                        kind = ImportRowProblemKind.DUPLICATE_ROLL_NO,
                        message = "Duplicate roll no. $rollInt in ${resolvedVals.className}-${resolvedVals.section} (also on row #$firstRollRow).",
                        isBlocking = false
                    )
                } else {
                    seenRollInFile[rollKey] = rowNum
                }
                val existingRollHolder = existingByClassSecRoll[rollKey]
                if (existingRollHolder != null && existingRollHolder.first != matchedExistingDocId) {
                    problems += ImportRowProblem(
                        kind = ImportRowProblemKind.DUPLICATE_ROLL_NO,
                        message = "Roll no. $rollInt in ${resolvedVals.className}-${resolvedVals.section} is already assigned to ${existingRollHolder.second.name}.",
                        isBlocking = false
                    )
                }
            }

            val action = when {
                isSkipped -> ImportRowAction.SKIP
                problems.any { it.isBlocking } -> ImportRowAction.ERROR
                override == ImportRowActionOverride.ADD -> ImportRowAction.ADD
                override == ImportRowActionOverride.UPDATE && matchedExistingDocId != null -> ImportRowAction.UPDATE
                override == ImportRowActionOverride.AUTO && updateMatchingAdmNo && matchedByAdmNo && matchedExistingDocId != null -> ImportRowAction.UPDATE
                else -> ImportRowAction.ADD
            }

            BulkImportPreviewRow(
                rowNumber = rowNum,
                values = resolvedVals,
                normalizedMobile = normMobile,
                normalizedSecondMobile = normSecondMobile,
                problems = problems,
                action = action,
                matchedExistingDocId = matchedExistingDocId,
                updateDiffs = updateDiffs,
                isSkippedByUser = isSkipped,
                actionOverride = override
            )
        }

        return BulkImportPreviewSummary(
            rows = previewRows,
            addCount = previewRows.count { it.action == ImportRowAction.ADD },
            updateCount = previewRows.count { it.action == ImportRowAction.UPDATE },
            skipCount = previewRows.count { it.action == ImportRowAction.SKIP },
            errorCount = previewRows.count { it.action == ImportRowAction.ERROR },
            warningCount = previewRows.count { it.hasWarnings && it.action != ImportRowAction.ERROR && it.action != ImportRowAction.SKIP }
        )
    }

    private fun computeUpdateDiffs(
        ex: StudentEntity,
        resolvedVals: ImportRowEditableValues,
        normMobile: String,
        overwriteExistingNonEmpty: Boolean,
        out: MutableList<ImportFieldDiff>
    ) {
        fun diff(label: String, oldV: String, newV: String) {
            if (newV.isBlank()) return
            if (!overwriteExistingNonEmpty && oldV.isNotBlank()) return
            if (!oldV.trim().equals(newV.trim(), ignoreCase = false)) {
                out += ImportFieldDiff(label, oldV.ifBlank { "—" }, newV)
            }
        }
        diff("Name", ex.name, resolvedVals.name)
        diff("Class", ex.className, resolvedVals.className)
        diff("Section", ex.section, resolvedVals.section)
        diff("Father", ex.fatherName, resolvedVals.fatherName)
        diff("Mother", ex.motherName, resolvedVals.motherName)
        diff("DOB", ex.dob, resolvedVals.dob)
        diff("Mobile", ex.mobile, normMobile)
        diff("Address", ex.address, resolvedVals.address)
        if ((overwriteExistingNonEmpty || !ex.usesTransport) && ex.usesTransport != resolvedVals.usesTransport) {
            out += ImportFieldDiff("Transport", if (ex.usesTransport) "Yes" else "No", if (resolvedVals.usesTransport) "Yes" else "No")
        }
        if ((overwriteExistingNonEmpty || ex.transportMonthlyAmount <= 0) && ex.transportMonthlyAmount != resolvedVals.transportAmount) {
            out += ImportFieldDiff("Transport Fee", "Rs.${ex.transportMonthlyAmount}", "Rs.${resolvedVals.transportAmount}")
        }
    }

    private fun buildNameFatherDobKey(name: String, fatherName: String, dobIso: String): String? {
        val n = name.trim().lowercase(Locale.US).replace(Regex("\\s+"), " ")
        val f = fatherName.trim().lowercase(Locale.US).replace(Regex("\\s+"), " ")
        val d = dobIso.trim()
        if (n.isEmpty() || f.isEmpty() || d.isEmpty()) return null
        return "$n|$f|$d"
    }

    fun buildDeterministicFallbackAdmNo(session: String, row: BulkImportPreviewRow): String {
        val sessionTag = session.filter { it.isDigit() }.take(4).ifBlank { "26" }
        val seed = "${session.trim().lowercase(Locale.US)}|${row.values.name.trim().lowercase(Locale.US)}|${row.values.fatherName.trim().lowercase(Locale.US)}|${row.values.dob.trim()}|${row.values.className.trim().lowercase(Locale.US)}|${row.rowNumber}"
        return "IMP-$sessionTag-${sha256Hex(seed).take(6).uppercase(Locale.US)}"
    }

    fun buildDeterministicStudentDocId(
        schoolId: String,
        session: String,
        resolvedAdmNo: String,
        row: BulkImportPreviewRow
    ): String {
        val seed = "$schoolId|${session.trim().lowercase(Locale.US)}|${resolvedAdmNo.trim().lowercase(Locale.US)}|${row.values.name.trim().lowercase(Locale.US)}"
        return "imp_stu_${sha256Hex(seed).take(20)}"
    }

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    /** Builds a clean `Row,Field,Problem` CSV of all errors and warnings in the preview. */
    fun buildErrorReportCsv(previewRows: List<BulkImportPreviewRow>): String {
        val sb = StringBuilder()
        sb.appendLine("Row,Field,Problem")
        previewRows.sortedBy { it.rowNumber }.forEach { row ->
            row.problems.forEach { p ->
                val severityPrefix = if (p.isBlocking) "" else "[Warning] "
                sb.appendLine(
                    listOf(
                        row.rowNumber.toString(),
                        p.kind.reportFieldEn,
                        severityPrefix + p.message
                    ).joinToString(",") { csvEscape(it) }
                )
            }
        }
        return sb.toString()
    }

    fun buildImportResultCsv(report: BulkImportExecutionReport): String {
        val sb = StringBuilder()
        sb.appendLine("Row,Action,Student Name,Class,Section,Roll No,Admission No,Father Name,Mobile (+91),Problems / Changes")
        for (r in report.rows) {
            val detail = when (r.action) {
                ImportRowAction.ERROR -> r.problems.joinToString("; ") { it.message }
                ImportRowAction.UPDATE -> r.updateDiffs.joinToString("; ") { "${it.fieldLabel}: ${it.oldValue} -> ${it.newValue}" }
                ImportRowAction.SKIP -> "Skipped by user"
                ImportRowAction.ADD -> if (r.rowNumber in report.failedRowNumbers) "Batch write failed" else "Added"
            }
            sb.appendLine(
                listOf(
                    r.rowNumber.toString(),
                    r.action.name,
                    r.values.name,
                    r.values.className,
                    r.values.section,
                    r.values.rollNo,
                    r.values.admNo,
                    r.values.fatherName,
                    r.normalizedMobile.ifBlank { r.values.mobile },
                    detail
                ).joinToString(",") { csvEscape(it) }
            )
        }
        return sb.toString()
    }
}

private fun csvEscape(raw: String): String {
    val needsQuotes = raw.contains(',') || raw.contains('"') || raw.contains('\n') || raw.contains('\r')
    return if (needsQuotes) "\"${raw.replace("\"", "\"\"")}\"" else raw
}
