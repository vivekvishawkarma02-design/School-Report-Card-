package com.example.domain

import com.example.data.StudentEntity
import org.w3c.dom.Element
import java.io.InputStream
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
    PREVIOUS_SCHOOL("previousSchool", "Previous School", "पिछला स्कूल")
}

data class ParsedTabularFile(
    val fileName: String,
    val format: String, // "CSV" or "XLSX"
    val headers: List<String>,
    val rows: List<List<String>>
)

enum class ImportRowProblemKind(val labelEn: String, val labelHi: String) {
    MISSING_NAME("Missing student name", "छात्र का नाम खाली है"),
    INVALID_CLASS("Invalid class name", "अमान्य कक्षा"),
    INVALID_MOBILE("Invalid mobile number", "अमान्य मोबाइल नंबर"),
    DUPLICATE_ADM_IN_FILE("Duplicate admission no. in file", "फ़ाइल में प्रवेश संख्या दोहराई गई"),
    EXISTING_ADM_CONFLICT("Admission no. already exists", "प्रवेश संख्या पहले से मौजूद है"),
    DUPLICATE_STUDENT("Possible duplicate student", "समान छात्र पहले से मौजूद है")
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
    val previousSchool: String = ""
)

data class BulkImportPreviewRow(
    val rowNumber: Int, // 1-based data row number (row 2 in spreadsheet)
    val values: ImportRowEditableValues,
    val normalizedMobile: String,
    val normalizedSecondMobile: String,
    val problems: List<ImportRowProblem>,
    val action: ImportRowAction,
    val matchedExistingDocId: String? = null,
    val updateDiffs: List<ImportFieldDiff> = emptyList(),
    val isSkippedByUser: Boolean = false
) {
    val hasBlockingErrors: Boolean get() = problems.any { it.isBlocking }
}

data class BulkImportPreviewSummary(
    val rows: List<BulkImportPreviewRow>,
    val addCount: Int,
    val updateCount: Int,
    val skipCount: Int,
    val errorCount: Int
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
    val rows: List<BulkImportPreviewRow>
)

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
            "Previous School / पिछला स्कूल"
        ).joinToString(",") { csvEscape(it) }

        val row1 = listOf(
            "Aarav Sharma", "1st", "A", "1", "ADM-101",
            "Rajesh Sharma", "Sunita Sharma", "9839100001", "",
            "2019-05-14", "Civil Lines, Ward 4", "Yes", "400", "Bus Route 1", "2026-04-02", ""
        ).joinToString(",") { csvEscape(it) }

        val row2 = listOf(
            "Ananya Verma", "2nd", "A", "2", "ADM-102",
            "Mahesh Verma", "Kavita Verma", "+91 9839100002", "9839100099",
            "2018-09-20", "Station Road", "No", "0", "", "2026-04-03", "Bal Vidya Mandir"
        ).joinToString(",") { csvEscape(it) }

        return "\uFEFF$header\n$row1\n$row2\n"
    }

    /** Full RFC-4180 CSV parser supporting BOM, quoted commas, escaped quotes, and multiline cells. */
    fun parseCsvText(csvText: String, fileName: String = "students.csv"): Result<ParsedTabularFile> {
        val clean = csvText.removePrefix("\uFEFF")
        if (clean.isBlank()) {
            return Result.failure(IllegalArgumentException("The CSV file is empty."))
        }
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
                    ',' -> {
                        currentRow.add(cell.toString().trim())
                        cell.setLength(0)
                    }
                    '\r' -> {
                        if (i + 1 < clean.length && clean[i + 1] == '\n') i++
                        currentRow.add(cell.toString().trim())
                        cell.setLength(0)
                        if (currentRow.any { it.isNotEmpty() }) records.add(currentRow.toList())
                        currentRow.clear()
                    }
                    '\n' -> {
                        currentRow.add(cell.toString().trim())
                        cell.setLength(0)
                        if (currentRow.any { it.isNotEmpty() }) records.add(currentRow.toList())
                        currentRow.clear()
                    }
                    else -> cell.append(ch)
                }
            }
            i++
        }
        if (cell.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(cell.toString().trim())
            if (currentRow.any { it.isNotEmpty() }) records.add(currentRow.toList())
        }
        if (records.isEmpty()) {
            return Result.failure(IllegalArgumentException("No rows found in CSV file."))
        }
        val headers = records.first()
        val dataRows = records.drop(1)
        return Result.success(ParsedTabularFile(fileName = fileName, format = "CSV", headers = headers, rows = dataRows))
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

            ZipInputStream(inputStream).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val name = entry.name.replace('\\', '/')
                    if (!entry.isDirectory) {
                        when {
                            name.equals("xl/sharedStrings.xml", ignoreCase = true) -> {
                                sharedStringsBytes = zis.readBytes()
                            }
                            name.equals("xl/worksheets/sheet1.xml", ignoreCase = true) -> {
                                sheetBytes = zis.readBytes()
                                firstWorksheetName = name
                            }
                            sheetBytes == null && name.startsWith("xl/worksheets/sheet", ignoreCase = true) && name.endsWith(".xml", ignoreCase = true) -> {
                                sheetBytes = zis.readBytes()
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
                            // Clean trailing ".0" on integer numeric cells like Roll No or Mobile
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
                    parsedRows.add(list)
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
                    rows = normalizedRows.drop(1)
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

    /** Auto-maps CSV/XLSX column indices to [StudentImportField] supporting English & Hindi headers. */
    fun autoMapColumns(headers: List<String>): Map<StudentImportField, Int> {
        val mapped = linkedMapOf<StudentImportField, Int>()
        val usedIndices = mutableSetOf<Int>()

        fun matchFirst(field: StudentImportField, predicate: (String) -> Boolean) {
            val idx = headers.indexOfFirst { h ->
                val norm = h.trim().lowercase(Locale.US)
                norm.isNotEmpty() && predicate(norm)
            }
            if (idx >= 0 && idx !in usedIndices) {
                mapped[field] = idx
                usedIndices.add(idx)
            }
        }

        matchFirst(StudentImportField.NAME) {
            (it.contains("student") && it.contains("name")) || it == "name" || it.contains("छात्र") || it.contains("विद्यार्थी")
        }
        matchFirst(StudentImportField.CLASS_NAME) {
            it == "class" || it.startsWith("class") || it.contains("कक्षा") || it.contains("grade")
        }
        matchFirst(StudentImportField.SECTION) {
            it.contains("section") || it == "sec" || it.contains("सेक्शन") || it.contains("वर्ग")
        }
        matchFirst(StudentImportField.ROLL_NO) {
            it.contains("roll") || it.contains("रोल") || it.contains("अनुक्रमांक")
        }
        matchFirst(StudentImportField.ADM_NO) {
            it.contains("adm") && !it.contains("date") || it.contains("प्रवेश संख्या") || it.contains("sr no") || it.contains("reg")
        }
        matchFirst(StudentImportField.FATHER_NAME) {
            it.contains("father") || it.contains("पिता")
        }
        matchFirst(StudentImportField.MOTHER_NAME) {
            it.contains("mother") || it.contains("माता")
        }
        matchFirst(StudentImportField.SECOND_MOBILE) {
            (it.contains("second") || it.contains("alt") || it.contains("दूसरा")) && (it.contains("mobile") || it.contains("phone") || it.contains("मोबाइल"))
        }
        matchFirst(StudentImportField.MOBILE) {
            it.contains("mobile") || it.contains("phone") || it.contains("guardian") || it.contains("मोबाइल") || it.contains("फोन")
        }
        matchFirst(StudentImportField.DOB) {
            it.contains("dob") || it.contains("birth") || it.contains("जन्म")
        }
        matchFirst(StudentImportField.ADDRESS) {
            it.contains("address") || it.contains("पता")
        }
        matchFirst(StudentImportField.TRANSPORT_AMOUNT) {
            (it.contains("transport") || it.contains("वाहन") || it.contains("bus")) && (it.contains("amount") || it.contains("fee") || it.contains("शुल्क") || it.contains("rs"))
        }
        matchFirst(StudentImportField.TRANSPORT_ROUTE) {
            (it.contains("transport") || it.contains("वाहन") || it.contains("bus") || it.contains("route") || it.contains("रूट")) && (it.contains("route") || it.contains("रूट"))
        }
        matchFirst(StudentImportField.USES_TRANSPORT) {
            it.contains("transport") || it.contains("वाहन") || it.contains("bus")
        }
        matchFirst(StudentImportField.ADMISSION_DATE) {
            (it.contains("admission") || it.contains("प्रवेश")) && (it.contains("date") || it.contains("तिथि"))
        }
        matchFirst(StudentImportField.PREVIOUS_SCHOOL) {
            it.contains("previous") || it.contains("prev") || it.contains("पिछला")
        }
        return mapped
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
            section = get(StudentImportField.SECTION).uppercase(Locale.US).ifBlank { "A" }.take(10),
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
            previousSchool = get(StudentImportField.PREVIOUS_SCHOOL)
        )
    }

    /**
     * Validates every row, normalizes Indian mobile numbers to `+91` form via [PhoneNormalizer],
     * detects missing names, invalid classes, invalid mobiles, duplicate admission numbers (in file
     * and in database), duplicate students, and computes field-by-field update diffs when
     * [updateMatchingAdmNo] is enabled.
     */
    fun validateAndPreviewRows(
        rawRows: List<List<String>>,
        mapping: Map<StudentImportField, Int>,
        validClassNames: List<String>,
        existingStudentsInSession: List<Pair<String, StudentEntity>>, // (docId, entity)
        updateMatchingAdmNo: Boolean = false,
        editedOverrides: Map<Int, ImportRowEditableValues> = emptyMap(),
        skippedRowNumbers: Set<Int> = emptySet()
    ): BulkImportPreviewSummary {
        val validClassLookup = validClassNames.associateBy { it.trim().lowercase(Locale.US) }
        val existingByAdmLower = existingStudentsInSession
            .filter { it.second.admNo.isNotBlank() }
            .associateBy { it.second.admNo.trim().lowercase(Locale.US) }

        val existingByIdentityKey = existingStudentsInSession.associateBy { (_, st) ->
            "${st.name.trim().lowercase(Locale.US)}|${st.fatherName.trim().lowercase(Locale.US)}|${st.className.trim().lowercase(Locale.US)}"
        }

        // Count admission numbers inside file to detect file-internal duplicates
        val extracted = rawRows.mapIndexed { idx, row ->
            val rowNum = idx + 1
            val vals = editedOverrides[rowNum] ?: extractEditableRow(row, mapping)
            rowNum to vals
        }
        val admOccurrencesInFile = mutableMapOf<String, Int>()
        for ((rowNum, vals) in extracted) {
            if (rowNum in skippedRowNumbers) continue
            val admKey = vals.admNo.trim().lowercase(Locale.US)
            if (admKey.isNotEmpty()) {
                admOccurrencesInFile[admKey] = (admOccurrencesInFile[admKey] ?: 0) + 1
            }
        }
        val seenAdmInFile = mutableSetOf<String>()

        val previewRows = extracted.map { (rowNum, rawVals) ->
            val isSkipped = rowNum in skippedRowNumbers
            val problems = mutableListOf<ImportRowProblem>()

            val canonicalClass = validClassLookup[rawVals.className.trim().lowercase(Locale.US)]
            val resolvedVals = if (canonicalClass != null) rawVals.copy(className = canonicalClass) else rawVals

            if (!isSkipped) {
                if (resolvedVals.name.trim().isEmpty()) {
                    problems += ImportRowProblem(ImportRowProblemKind.MISSING_NAME, "Student name is required.")
                }
                if (resolvedVals.className.trim().isEmpty() || (validClassLookup.isNotEmpty() && canonicalClass == null)) {
                    problems += ImportRowProblem(
                        ImportRowProblemKind.INVALID_CLASS,
                        "Class '${resolvedVals.className}' does not match school classes (${validClassNames.joinToString(", ")})."
                    )
                }
            }

            var normMobile = ""
            if (resolvedVals.mobile.trim().isNotEmpty()) {
                when (val res = PhoneNormalizer.normalizeIndianMobile(resolvedVals.mobile)) {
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
                when (val res = PhoneNormalizer.normalizeIndianMobile(resolvedVals.secondMobile)) {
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
                    if (!updateMatchingAdmNo) {
                        problems += ImportRowProblem(
                            ImportRowProblemKind.EXISTING_ADM_CONFLICT,
                            "Admission no. '${resolvedVals.admNo}' already belongs to ${existingMatch.second.name} (${existingMatch.second.className}). Enable 'Update matching admission numbers' or skip row."
                        )
                    } else {
                        val ex = existingMatch.second
                        fun diff(label: String, oldV: String, newV: String) {
                            if (newV.isNotBlank() && !oldV.trim().equals(newV.trim(), ignoreCase = false)) {
                                updateDiffs += ImportFieldDiff(label, oldV.ifBlank { "—" }, newV)
                            }
                        }
                        diff("Name", ex.name, resolvedVals.name)
                        diff("Class", ex.className, resolvedVals.className)
                        diff("Section", ex.section, resolvedVals.section)
                        diff("Father", ex.fatherName, resolvedVals.fatherName)
                        diff("Mother", ex.motherName, resolvedVals.motherName)
                        diff("Mobile", ex.mobile, normMobile)
                        diff("Address", ex.address, resolvedVals.address)
                        if (ex.usesTransport != resolvedVals.usesTransport) {
                            updateDiffs += ImportFieldDiff("Transport", if (ex.usesTransport) "Yes" else "No", if (resolvedVals.usesTransport) "Yes" else "No")
                        }
                        if (ex.transportMonthlyAmount != resolvedVals.transportAmount) {
                            updateDiffs += ImportFieldDiff("Transport Fee", "Rs.${ex.transportMonthlyAmount}", "Rs.${resolvedVals.transportAmount}")
                        }
                    }
                }
            }

            if (!isSkipped && matchedExistingDocId == null && resolvedVals.name.isNotBlank() && resolvedVals.className.isNotBlank()) {
                val idKey = "${resolvedVals.name.trim().lowercase(Locale.US)}|${resolvedVals.fatherName.trim().lowercase(Locale.US)}|${resolvedVals.className.trim().lowercase(Locale.US)}"
                val dup = existingByIdentityKey[idKey]
                if (dup != null) {
                    problems += ImportRowProblem(
                        ImportRowProblemKind.DUPLICATE_STUDENT,
                        "Student '${dup.second.name}' (Father: ${dup.second.fatherName.ifBlank { "—" }}) already exists in ${dup.second.className}."
                    )
                }
            }

            val action = when {
                isSkipped -> ImportRowAction.SKIP
                problems.any { it.isBlocking } -> ImportRowAction.ERROR
                matchedExistingDocId != null && updateMatchingAdmNo -> ImportRowAction.UPDATE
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
                isSkippedByUser = isSkipped
            )
        }

        return BulkImportPreviewSummary(
            rows = previewRows,
            addCount = previewRows.count { it.action == ImportRowAction.ADD },
            updateCount = previewRows.count { it.action == ImportRowAction.UPDATE },
            skipCount = previewRows.count { it.action == ImportRowAction.SKIP },
            errorCount = previewRows.count { it.action == ImportRowAction.ERROR }
        )
    }

    fun buildImportResultCsv(report: BulkImportExecutionReport): String {
        val sb = StringBuilder()
        sb.appendLine("Row,Action,Student Name,Class,Section,Roll No,Admission No,Father Name,Mobile (+91),Problems / Changes")
        for (r in report.rows) {
            val detail = when (r.action) {
                ImportRowAction.ERROR -> r.problems.joinToString("; ") { it.message }
                ImportRowAction.UPDATE -> r.updateDiffs.joinToString("; ") { "${it.fieldLabel}: ${it.oldValue} -> ${it.newValue}" }
                ImportRowAction.SKIP -> "Skipped by user"
                ImportRowAction.ADD -> "Added"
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
