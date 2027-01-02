package com.example.domain

import com.example.data.MarkEntity
import com.example.data.StudentEntity
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToLong
import com.example.domain.i18n.suiteUiStr

// =============================================================================
// CLASS BROADSHEET (TABULATION REGISTER) ENGINE & CSV EXPORT (READ-ONLY)
// Pure Kotlin (zero Android/Firebase imports). Never modifies marks, totals,
// percentages, grades, or pass/fail status evaluated by ResultAnalysisEngine.
// =============================================================================

data class BroadsheetColumn(
    val subjectKey: String,
    val subjectName: String,
    val maxMarks: Int
)

sealed interface MarkCell {
    data class Entered(val value: Double) : MarkCell
    data object Absent : MarkCell
    data object Exempt : MarkCell
    data object Pending : MarkCell
}

data class BroadsheetRow(
    val studentId: Long,
    val rollNo: Int,
    val admissionNo: String,
    val studentName: String,
    val fatherName: String,
    val marksBySubject: Map<String, MarkCell>,
    val totalObtained: Double,
    val totalMax: Int,
    val percentage: Double,
    val grade: String,
    val resultStatus: ResultStatus,
    val rank: Int?,
    val remarks: String
)

data class BroadsheetFooterStats(
    val subjectAverages: Map<String, Double>,
    val subjectHighest: Map<String, Double>,
    val subjectPassPercent: Map<String, Double>,
    val classPassPercent: Double,
    val classAveragePercent: Double,
    val totalStudents: Int,
    val appearedCount: Int,
    val passCount: Int,
    val failCount: Int,
    val pendingCount: Int
)

data class ClassBroadsheet(
    val className: String,
    val section: String,
    val examFilter: ResultAnalysisExamFilter,
    val columns: List<BroadsheetColumn>,
    val rows: List<BroadsheetRow>,
    val footer: BroadsheetFooterStats,
    val hasIncompleteMarks: Boolean,
    val totalExpectedEntries: Int,
    val enteredEntries: Int,
    val missingEntries: Int,
    val tieRule: TieBreakRule
)

object ClassBroadsheetEngine {

    private val IST_ZONE: ZoneId = ZoneId.of("Asia/Kolkata")
    private val IST_FILE_DATE_FMT: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyyMMdd", Locale.ENGLISH)

    /**
     * Maps an [EvaluatedSubjectMetric] to a [MarkCell] without altering evaluated numeric state.
     * Absent ("AB") and Exempt ("EX"/"EXEMPT") are identified only when real raw component values
     * are supplied and obtained == 0.0; otherwise entered vs pending comes directly from `metric.hasEntry`.
     */
    fun mapMarkCell(
        metric: EvaluatedSubjectMetric,
        rawComponentValues: Collection<String> = emptyList()
    ): MarkCell {
        if (!metric.hasEntry) return MarkCell.Pending
        if (metric.obtained == 0.0 && rawComponentValues.isNotEmpty()) {
            val nonBlank = rawComponentValues.map { it.trim() }.filter { it.isNotEmpty() }
            if (nonBlank.isNotEmpty()) {
                if (nonBlank.all { it.equals("AB", ignoreCase = true) }) {
                    return MarkCell.Absent
                }
                if (nonBlank.all { it.equals("EX", ignoreCase = true) || it.equals("EXEMPT", ignoreCase = true) }) {
                    return MarkCell.Exempt
                }
            }
        }
        return MarkCell.Entered(metric.obtained)
    }

    /**
     * Numeric-aware roll string comparison ("2" < "10", empty/non-positive last, lexical tie-break).
     */
    internal fun compareNumericRollStrings(a: String, b: String): Int {
        val trimA = a.trim()
        val trimB = b.trim()
        val numA = trimA.toLongOrNull()?.takeIf { it > 0L }
        val numB = trimB.toLongOrNull()?.takeIf { it > 0L }
        return when {
            numA != null && numB != null -> numA.compareTo(numB)
            numA != null -> -1
            numB != null -> 1
            else -> trimA.lowercase(Locale.US).compareTo(trimB.lowercase(Locale.US))
        }
    }

    internal fun sortStudentsByRollAndName(students: List<StudentEntity>): List<StudentEntity> =
        students.sortedWith(
            compareBy<StudentEntity>(
                { if (it.rollNo > 0) it.rollNo else Int.MAX_VALUE },
                { it.name.trim().lowercase(Locale.US) },
                { it.admNo.trim().lowercase(Locale.US) },
                { it.id }
            )
        )

    /**
     * Builds a read-only [ClassBroadsheet] for a single class-section from [bundle].
     * All numeric scores, totals, percentages, grades, and pass/fail statuses are copied verbatim
     * from [bundle.evaluatedStudents] and [bundle.overview]/[bundle.subjectRows].
     */
    fun buildBroadsheet(
        bundle: ResultAnalysisBundle,
        className: String,
        section: String,
        tieRule: TieBreakRule = TieBreakRule.COMPETITION_INCLUDE_ALL_TIED,
        marks: List<MarkEntity> = emptyList(),
        aliasSet: NameAliasSet = NameAliasSet.EMPTY,
        isHindi: Boolean = false
    ): ClassBroadsheet {
        val cleanClass = className.trim()
        val cleanSection = section.trim().ifBlank { "A" }.uppercase(Locale.US)

        val scopedEvaluated = bundle.evaluatedStudents.filter { eval ->
            val st = eval.student
            val stClassOk = if (cleanClass.isEmpty()) true else aliasSet.classesMatch(st.className, cleanClass)
            val stSection = st.section.trim().ifBlank { "A" }
            val stSecOk = aliasSet.sectionsMatch(stSection, cleanSection, st.className)
            stClassOk && stSecOk
        }

        // Preserve stable subject order encountered for the class.
        val columnsByKey = LinkedHashMap<String, BroadsheetColumn>()
        for (eval in scopedEvaluated) {
            for (metric in eval.subjects) {
                val canon = aliasSet.canonicalSubjectName(metric.subjectName).trim().ifEmpty { metric.subjectName.trim() }
                val key = canon.lowercase(Locale.US)
                if (key.isNotEmpty() && !columnsByKey.containsKey(key)) {
                    columnsByKey[key] = BroadsheetColumn(
                        subjectKey = key,
                        subjectName = canon,
                        maxMarks = metric.maxMarks
                    )
                }
            }
        }
        val columns = columnsByKey.values.toList()

        // Optional read-only raw component lookup for AB / EX distinction without touching marks math.
        val requiredComponentKeys = bundle.examFilter.requiredComponents.mapTo(HashSet()) { it.key }
        val scopedIds = scopedEvaluated.mapTo(HashSet()) { it.student.id }
        val rawByStudentAndSubjectKey: Map<Long, Map<String, MutableList<String>>> =
            if (marks.isEmpty()) {
                emptyMap()
            } else {
                val map = HashMap<Long, HashMap<String, MutableList<String>>>()
                for (mark in marks) {
                    if (mark.studentId !in scopedIds) continue
                    if (mark.componentKey !in requiredComponentKeys) continue
                    val resolvedSubject = aliasSet.canonicalSubjectName(mark.subjectName)
                        .trim()
                        .ifEmpty { mark.subjectName.trim() }
                    val subjKey = resolvedSubject.lowercase(Locale.US)
                    val perStu = map.getOrPut(mark.studentId) { HashMap() }
                    perStu.getOrPut(subjKey) { mutableListOf() }.add(mark.rawValue)
                }
                map
            }

        // Compute rank map matching ResultAnalysisEngine.computeToppers rules, strictly for
        // students with PASS or FAIL AND complete marks (pending / partial get null -> "—").
        val rankByStudentId = computeBroadsheetRanks(scopedEvaluated, tieRule)

        val sortedEvaluated = scopedEvaluated.sortedWith(
            compareBy<EvaluatedStudentResult>(
                { if (it.student.rollNo > 0) it.student.rollNo else Int.MAX_VALUE },
                { it.student.name.trim().lowercase(Locale.US) },
                { it.student.admNo.trim().lowercase(Locale.US) },
                { it.student.id }
            )
        )

        val rows = sortedEvaluated.map { eval ->
            val st = eval.student
            val rawForStudent = rawByStudentAndSubjectKey[st.id].orEmpty()
            val cellsByKey = LinkedHashMap<String, MarkCell>(columns.size)
            val absentNames = mutableListOf<String>()
            val pendingNames = mutableListOf<String>()

            // Index evaluated subjects by canonical lowercase key for O(1) lookup (scales cleanly to 120x15).
            val metricByKey = HashMap<String, EvaluatedSubjectMetric>(eval.subjects.size * 2)
            for (metric in eval.subjects) {
                val canon = aliasSet.canonicalSubjectName(metric.subjectName).trim().ifEmpty { metric.subjectName.trim() }
                metricByKey[canon.lowercase(Locale.US)] = metric
            }

            for (col in columns) {
                val metric = metricByKey[col.subjectKey]
                val cell = if (metric == null) {
                    MarkCell.Pending
                } else {
                    mapMarkCell(metric, rawForStudent[col.subjectKey].orEmpty())
                }
                cellsByKey[col.subjectKey] = cell
                when (cell) {
                    is MarkCell.Absent -> absentNames += col.subjectName
                    is MarkCell.Pending -> pendingNames += col.subjectName
                    else -> Unit
                }
            }

            val remarks = buildRowRemarks(
                resultStatus = eval.resultStatus,
                absentSubjects = absentNames,
                pendingSubjects = pendingNames,
                isHindi = isHindi
            )

            BroadsheetRow(
                studentId = st.id,
                rollNo = st.rollNo,
                admissionNo = st.admNo,
                studentName = st.name,
                fatherName = st.fatherName,
                marksBySubject = cellsByKey,
                totalObtained = eval.totalObtained,
                totalMax = eval.totalMax,
                percentage = eval.percentage,
                grade = eval.grade,
                resultStatus = eval.resultStatus,
                rank = rankByStudentId[st.id],
                remarks = remarks
            )
        }

        val matchesWholeBundle = scopedEvaluated.size == bundle.evaluatedStudents.size
        val footer = buildFooterStats(
            bundle = bundle,
            scopedEvaluated = scopedEvaluated,
            columns = columns,
            matchesWholeBundle = matchesWholeBundle,
            aliasSet = aliasSet
        )

        val expectedEntries = if (matchesWholeBundle) {
            bundle.totalExpectedEntries
        } else {
            scopedEvaluated.sumOf { it.expectedEntriesCount }
        }
        val enteredEntries = if (matchesWholeBundle) {
            bundle.enteredEntries
        } else {
            scopedEvaluated.sumOf { it.enteredEntriesCount }
        }
        val missingEntries = (expectedEntries - enteredEntries).coerceAtLeast(0)

        return ClassBroadsheet(
            className = cleanClass,
            section = cleanSection,
            examFilter = bundle.examFilter,
            columns = columns,
            rows = rows,
            footer = footer,
            hasIncompleteMarks = missingEntries > 0,
            totalExpectedEntries = expectedEntries,
            enteredEntries = enteredEntries,
            missingEntries = missingEntries,
            tieRule = tieRule
        )
    }

    private fun computeBroadsheetRanks(
        candidates: List<EvaluatedStudentResult>,
        tieRule: TieBreakRule
    ): Map<Long, Int> {
        val eligible = candidates
            .filter { eval ->
                (eval.resultStatus == ResultStatus.PASS || eval.resultStatus == ResultStatus.FAIL) &&
                    eval.totalMax > 0 &&
                    eval.expectedEntriesCount > 0 &&
                    eval.enteredEntriesCount >= eval.expectedEntriesCount
            }
            .sortedWith(
                compareByDescending<EvaluatedStudentResult> { it.percentage }
                    .thenByDescending { it.totalObtained }
                    .thenBy { if (it.student.rollNo > 0) it.student.rollNo else Int.MAX_VALUE }
                    .thenBy { it.student.name.lowercase(Locale.US) }
            )
        if (eligible.isEmpty()) return emptyMap()

        val ranks = HashMap<Long, Int>(eligible.size * 2)
        var lastScore: Long? = null
        var currentRank = 0
        eligible.forEachIndexed { index, r ->
            val sk = (r.percentage * 100.0).roundToLong()
            if (lastScore == null || sk != lastScore) {
                currentRank = when (tieRule) {
                    TieBreakRule.COMPETITION_INCLUDE_ALL_TIED,
                    TieBreakRule.COMPETITION_STRICT_CUTOFF -> index + 1
                    TieBreakRule.DENSE_INCLUDE_ALL_TIED -> currentRank + 1
                }
                lastScore = sk
            }
            ranks[r.student.id] = currentRank
        }
        return ranks
    }

    private fun buildRowRemarks(
        resultStatus: ResultStatus,
        absentSubjects: List<String>,
        pendingSubjects: List<String>,
        isHindi: Boolean
    ): String {
        val parts = mutableListOf<String>()
        if (absentSubjects.isNotEmpty()) {
            val prefix = suiteUiStr(isHindi, "अनुपस्थित: ", "Absent in: ")
            parts += prefix + absentSubjects.joinToString(", ")
        }
        if (resultStatus == ResultStatus.PENDING || pendingSubjects.isNotEmpty()) {
            parts += suiteUiStr(isHindi, "अंक बाकी", "Marks pending")
        }
        return parts.joinToString("; ")
    }

    private fun buildFooterStats(
        bundle: ResultAnalysisBundle,
        scopedEvaluated: List<EvaluatedStudentResult>,
        columns: List<BroadsheetColumn>,
        matchesWholeBundle: Boolean,
        aliasSet: NameAliasSet
    ): BroadsheetFooterStats {
        if (matchesWholeBundle) {
            val rowByKey = bundle.subjectRows.associateBy { row ->
                aliasSet.canonicalSubjectName(row.subjectName).trim().lowercase(Locale.US)
            }
            val averages = LinkedHashMap<String, Double>(columns.size)
            val highest = LinkedHashMap<String, Double>(columns.size)
            val passPct = LinkedHashMap<String, Double>(columns.size)
            for (col in columns) {
                val r = rowByKey[col.subjectKey]
                averages[col.subjectKey] = r?.averageMarks ?: 0.0
                highest[col.subjectKey] = r?.highestMarks ?: 0.0
                passPct[col.subjectKey] = r?.passPercent ?: 0.0
            }
            val ov = bundle.overview
            return BroadsheetFooterStats(
                subjectAverages = averages,
                subjectHighest = highest,
                subjectPassPercent = passPct,
                classPassPercent = ov.passPercent,
                classAveragePercent = ov.averagePercent,
                totalStudents = ov.totalStudents,
                appearedCount = ov.appearedCount,
                passCount = ov.passCount,
                failCount = ov.failCount,
                pendingCount = ov.pendingCount
            )
        }

        // Narrower slice passed alongside a multi-class bundle: derive trivial counts from scopedEvaluated.
        val appeared = scopedEvaluated.filter { it.hasAnyMarks }
        val passCount = appeared.count { it.resultStatus == ResultStatus.PASS }
        val failCount = appeared.count { it.resultStatus == ResultStatus.FAIL }
        val pendingCount = scopedEvaluated.size - appeared.size
        val classPassPct = if (appeared.isEmpty()) 0.0 else ReportCalculations.calculatePercentage(passCount.toDouble(), appeared.size.toDouble())
        val classAvgPct = if (appeared.isEmpty()) 0.0 else ReportCalculations.roundTo2Decimals(appeared.sumOf { it.percentage } / appeared.size.toDouble())

        val metricIndexByStudent = scopedEvaluated.map { eval ->
            eval.subjects.associateBy { m ->
                aliasSet.canonicalSubjectName(m.subjectName).trim().lowercase(Locale.US)
            }
        }
        val averages = LinkedHashMap<String, Double>(columns.size)
        val highest = LinkedHashMap<String, Double>(columns.size)
        val passPct = LinkedHashMap<String, Double>(columns.size)
        for (col in columns) {
            val subAppeared = metricIndexByStudent.mapNotNull { it[col.subjectKey] }.filter { it.hasEntry }
            if (subAppeared.isEmpty()) {
                averages[col.subjectKey] = 0.0
                highest[col.subjectKey] = 0.0
                passPct[col.subjectKey] = 0.0
            } else {
                val avgMarks = ReportCalculations.roundTo2Decimals(subAppeared.sumOf { it.obtained } / subAppeared.size.toDouble())
                val highMarks = subAppeared.maxOfOrNull { it.obtained } ?: 0.0
                val subPassCount = subAppeared.count { it.resultStatus == ResultStatus.PASS }
                averages[col.subjectKey] = avgMarks
                highest[col.subjectKey] = highMarks
                passPct[col.subjectKey] = ReportCalculations.calculatePercentage(subPassCount.toDouble(), subAppeared.size.toDouble())
            }
        }

        return BroadsheetFooterStats(
            subjectAverages = averages,
            subjectHighest = highest,
            subjectPassPercent = passPct,
            classPassPercent = classPassPct,
            classAveragePercent = classAvgPct,
            totalStudents = scopedEvaluated.size,
            appearedCount = appeared.size,
            passCount = passCount,
            failCount = failCount,
            pendingCount = pendingCount
        )
    }

    /**
     * Generates a UTF-8 with BOM, RFC-4180 compliant Class Broadsheet CSV with 4 metadata header
     * lines, 1 blank line, and columns identical to [ClassBroadsheetPdfGenerator].
     */
    fun buildBroadsheetCsv(
        broadsheet: ClassBroadsheet,
        schoolName: String,
        session: String,
        isHindi: Boolean = false
    ): String {
        val sb = StringBuilder()
        // UTF-8 Byte Order Mark so Excel / Sheets auto-detect Devanagari Hindi names correctly.
        sb.append('\uFEFF')

        fun safeCsvCell(raw: String): String {
            val trimmedLead = raw.trimStart()
            val formulaGuarded = if (trimmedLead.isNotEmpty() && trimmedLead[0] in charArrayOf('=', '+', '-', '@', '\t', '\r')) {
                "'$raw"
            } else {
                CsvFormulaSanitizer.neutralizeFormulaPrefix(raw)
            }
            return "\"${formulaGuarded.replace("\"", "\"\"")}\""
        }

        val examLabel = suiteUiStr(isHindi, broadsheet.examFilter.labelHi, broadsheet.examFilter.labelEn)
        val classSecLabel = "${broadsheet.className}-${broadsheet.section}"

        sb.appendLine(
            "${safeCsvCell(suiteUiStr(isHindi, "विद्यालय", "School"))},${safeCsvCell(schoolName.ifBlank { "School" })}"
        )
        sb.appendLine(
            "${safeCsvCell(suiteUiStr(isHindi, "परीक्षा", "Exam"))},${safeCsvCell(examLabel)}"
        )
        sb.appendLine(
            "${safeCsvCell(suiteUiStr(isHindi, "कक्षा-सेक्शन", "Class-Section"))},${safeCsvCell(classSecLabel)}"
        )
        sb.appendLine(
            "${safeCsvCell(suiteUiStr(isHindi, "सत्र", "Session"))},${safeCsvCell(session)}"
        )
        sb.appendLine()

        val headers = buildList {
            add(suiteUiStr(isHindi, "रोल नं.", "Roll"))
            add(suiteUiStr(isHindi, "छात्र का नाम", "Name"))
            for (col in broadsheet.columns) {
                add("${col.subjectName} (${col.maxMarks})")
            }
            add(suiteUiStr(isHindi, "कुल अंक", "Total"))
            add("%")
            add(suiteUiStr(isHindi, "ग्रेड", "Grade"))
            add(suiteUiStr(isHindi, "रैंक", "Rank"))
            add(suiteUiStr(isHindi, "परिणाम", "Result"))
            add(suiteUiStr(isHindi, "टिप्पणी", "Remarks"))
        }
        sb.appendLine(headers.joinToString(",") { safeCsvCell(it) })

        for (row in broadsheet.rows) {
            val cells = buildList {
                add(if (row.rollNo > 0) row.rollNo.toString() else "-")
                add(row.studentName)
                for (col in broadsheet.columns) {
                    val cellText = when (val cell = row.marksBySubject[col.subjectKey] ?: MarkCell.Pending) {
                        is MarkCell.Entered -> ReportCalculations.formatNumber(cell.value)
                        is MarkCell.Absent -> suiteUiStr(isHindi, "अनु.", "AB")
                        is MarkCell.Exempt -> "EX"
                        is MarkCell.Pending -> "—"
                    }
                    add(cellText)
                }
                val totalText = if (row.resultStatus == ResultStatus.PENDING) {
                    "—"
                } else {
                    "${ReportCalculations.formatNumber(row.totalObtained)}/${row.totalMax}"
                }
                add(totalText)
                add(if (row.resultStatus == ResultStatus.PENDING) "—" else ReportCalculations.formatPercent(row.percentage))
                add(if (row.resultStatus == ResultStatus.PENDING) "—" else row.grade)
                add(row.rank?.toString() ?: "—")
                add(localizedResultLabel(row.resultStatus, isHindi))
                add(row.remarks)
            }
            sb.appendLine(cells.joinToString(",") { safeCsvCell(it) })
        }
        return sb.toString()
    }

    internal fun localizedResultLabel(status: ResultStatus, isHindi: Boolean): String = when (status) {
        ResultStatus.PASS -> suiteUiStr(isHindi, "पास", "PASS")
        ResultStatus.FAIL -> suiteUiStr(isHindi, "फेल", "FAIL")
        ResultStatus.PENDING -> suiteUiStr(isHindi, "बाकी", "Pending")
    }

    fun buildBroadsheetCsvFileName(
        className: String,
        section: String,
        examFilter: ResultAnalysisExamFilter,
        generatedAtMs: Long = System.currentTimeMillis()
    ): String {
        val safeClass = sanitizeFileToken(className, fallback = "Class")
        val safeSection = sanitizeFileToken(section, fallback = "Sec")
        val safeExam = sanitizeFileToken(examFilter.key, fallback = "Exam")
        val safeMs = if (generatedAtMs > 0L) generatedAtMs else System.currentTimeMillis()
        val stamp = Instant.ofEpochMilli(safeMs).atZone(IST_ZONE).format(IST_FILE_DATE_FMT)
        return "Broadsheet_${safeClass}_${safeSection}_${safeExam}_$stamp.csv"
    }

    internal fun sanitizeFileToken(raw: String, fallback: String): String {
        val replaced = raw.trim()
            .replace(Regex("[\\s/\\\\]+"), "_")
            .replace(Regex("[^A-Za-z0-9_-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
        return replaced.ifBlank { fallback }
    }
}
