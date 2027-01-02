package com.example.domain

import com.example.data.MarkEntity
import com.example.data.StudentEntity
import java.security.MessageDigest
import java.util.Locale
import com.example.domain.i18n.suiteUiStr
import com.example.domain.i18n.suiteUiFmt

data class AttendanceRiskRow(
    val studentId: Long,
    val studentName: String,
    val classLabel: String,
    val presentEquivalent: Double,
    val totalMarkedDays: Int,
    val percentage: Double,
    val severity: RiskSeverity
) {
    enum class RiskSeverity { CRITICAL, WATCHLIST }
}

data class QuickSubjectSnapshot(
    val subjectName: String,
    val averageRawScore: Double,
    val entriesCount: Int
)

data class QuickTopperEntry(
    val studentName: String,
    val classLabel: String,
    val totalScore: Double,
    val entriesCount: Int
)

data class QuickTestSeriesSnapshot(
    val totalStudentsScored: Int,
    val subjects: List<QuickSubjectSnapshot>,
    val weakestSubject: QuickSubjectSnapshot?,
    val toppers: List<QuickTopperEntry>
)

data class SuiteHealthSummary(
    val collectionRatePct: Int,
    val healthyAttendancePct: Int,
    val marksCoveragePct: Int
)

data class ScoreBandBucket(
    val labelEn: String,
    val labelHi: String,
    val count: Int,
    val sharePercent: Int
)

data class PendingPaymentProofMatch(
    val refId: String,
    val studentId: String,
    val studentName: String,
    val classLabel: String,
    val amountRupees: Int,
    val dateLabel: String,
    val verifiedInLedger: Boolean
)

data class FleetHealthSummary(
    val activeRoutes: Int,
    val totalRoutes: Int,
    val totalSeatsUsed: Int,
    val totalCapacity: Int,
    val overCapacityCount: Int,
    val unassignedCount: Int,
    val occupancyPercent: Int
)

/**
 * Pure-Kotlin ERP insights engine powering Main App's Round 4 ERP Command Studio:
 * - Attendance Risk Radar (<75% critical, <85% watchlist)
 * - Bilingual Fee Defaulter WhatsApp/SMS reminder drafts
 * - Smart PTM slot schedule generator for Parent App publishing
 * - Deterministic daily Campus Gate Pickup verification code (matches Parent App offline)
 * - Quick Batch/Class marks snapshot across School, Academy & Coaching modes
 */
object SuiteErpInsightsEngine {

    fun computeAttendanceRisks(
        students: List<StudentEntity>,
        studentDocIdByLongId: Map<Long, String>,
        sheets: List<StudentAttendanceSheet>,
        activeSchoolDocId: String,
        activeSession: String
    ): List<AttendanceRiskRow> {
        if (sheets.isEmpty() || students.isEmpty()) return emptyList()
        val scopedSheets = sheets.filter { sheet ->
            (activeSchoolDocId.isBlank() || sheet.schoolId == activeSchoolDocId) &&
                (activeSession.isBlank() || sheet.session.equals(activeSession, ignoreCase = true))
        }
        if (scopedSheets.isEmpty()) return emptyList()

        val acc = mutableMapOf<String, Pair<Double, Int>>()
        for (sheet in scopedSheets) {
            for ((docId, entry) in sheet.entries) {
                val cur = acc[docId] ?: (0.0 to 0)
                acc[docId] = (cur.first + entry.status.weight) to (cur.second + 1)
            }
        }

        val risks = mutableListOf<AttendanceRiskRow>()
        for (student in students) {
            val docId = studentDocIdByLongId[student.id] ?: continue
            val (presentEq, totalDays) = acc[docId] ?: continue
            if (totalDays <= 0) continue
            val pct = (presentEq / totalDays.toDouble()) * 100.0
            val severity = when {
                pct < 75.0 -> AttendanceRiskRow.RiskSeverity.CRITICAL
                pct < 85.0 -> AttendanceRiskRow.RiskSeverity.WATCHLIST
                else -> continue
            }
            risks += AttendanceRiskRow(
                studentId = student.id,
                studentName = student.name,
                classLabel = listOf(student.className, student.section).filter { it.isNotBlank() }.joinToString("-"),
                presentEquivalent = presentEq,
                totalMarkedDays = totalDays,
                percentage = pct,
                severity = severity
            )
        }
        return risks.sortedBy { it.percentage }
    }

    fun buildFeeReminderMessage(
        schoolName: String,
        studentName: String,
        classLabel: String,
        dueRupees: Int,
        dueMonths: List<String>,
        upiId: String,
        isHindi: Boolean
    ): String {
        val cleanSchool = schoolName.ifBlank { "Campus" }
        val monthsNote = if (dueMonths.isNotEmpty()) {
            dueMonths.take(4).joinToString(", ")
        } else {
            suiteUiStr(isHindi, "चालू सत्र", "Current Session")
        }
        val upiPart = upiId.trim().takeIf { it.contains("@") }?.let { vpa ->
            suiteUiFmt(isHindi, "\nUPI से भुगतान करें: {0}", "\nPay via UPI: {0}", vpa)
        }.orEmpty()
        return suiteUiFmt(isHindi, "नमस्ते अभिभावक,\n{0} से सूचना: {2} ({3}) की ₹{1} फ़ीस ({4}) लंबित है। कृपया शीघ्र भुगतान कर रसीद प्राप्त करें।{5}\nधन्यवाद।", "Dear Parent,\nFee reminder from {0}: ₹{1} is pending for {2} ({3}) for {4}. Please clear the dues at the school desk or online.{5}\nThank you.", cleanSchool, dueRupees, studentName, classLabel, monthsNote, upiPart)
    }

    fun buildAttendanceRiskAdvisory(
        schoolName: String,
        row: AttendanceRiskRow,
        isHindi: Boolean
    ): String {
        val pctText = String.format(Locale.US, "%.1f", row.percentage)
        return if (isHindi) {
            "उपस्थिति सूचना — $schoolName\n${row.studentName} (${row.classLabel}) की वर्तमान उपस्थिति $pctText% (${row.totalMarkedDays} में से ${String.format(Locale.US, "%.1f", row.presentEquivalent)} दिन) है। परीक्षा पात्रता के लिए न्यूनतम 75% उपस्थिति आवश्यक है। कृपया नियमित उपस्थिति सुनिश्चित करें।"
        } else {
            "Attendance Advisory — $schoolName\n${row.studentName} (${row.classLabel}) currently has $pctText% attendance (${String.format(Locale.US, "%.1f", row.presentEquivalent)}/${row.totalMarkedDays} days). Minimum 75% attendance is recommended for exam eligibility. Please contact the class teacher if support is needed."
        }
    }

    fun buildPtmScheduleNotice(
        schoolName: String,
        dateIso: String,
        startHour24: Int,
        startMinute: Int,
        slotMinutes: Int,
        slotsCount: Int,
        venueOrBatch: String,
        isHindi: Boolean
    ): String {
        val safeSlot = slotMinutes.coerceIn(5, 60)
        val safeCount = slotsCount.coerceIn(1, 24)
        val cleanVenue = venueOrBatch.trim().ifBlank { suiteUiStr(isHindi, "मुख्य परिसर", "Main Campus") }
        val lines = mutableListOf<String>()
        lines += com.example.domain.i18n.suiteUiFmt(
            isHindi,
            "अभिभावक-शिक्षक बैठक (PTM) समय-सारिणी — {0}",
            "PTM Slot Schedule — {0}",
            schoolName.ifBlank { "Campus" }
        )
        lines += "${suiteUiStr(isHindi, "तिथि", "Date")}: ${dateIso.trim().ifBlank { "TBD" }} | ${suiteUiStr(isHindi, "स्थान/बैच", "Venue/Batch")}: $cleanVenue"
        val baseTotalMinutes = startHour24.coerceIn(6, 20) * 60 + startMinute.coerceIn(0, 59)
        for (i in 0 until safeCount) {
            val fromM = baseTotalMinutes + i * safeSlot
            val toM = fromM + safeSlot
            val fromStr = String.format(Locale.US, "%02d:%02d", (fromM / 60) % 24, fromM % 60)
            val toStr = String.format(Locale.US, "%02d:%02d", (toM / 60) % 24, toM % 60)
            lines += "• Slot ${i + 1}: $fromStr – $toStr"
        }
        lines += suiteUiStr(isHindi, "कृपया Messenger -> Feedback & Leave में अपना पसंदीदा स्लॉट लिखकर भेजें।", "Please reply with your preferred slot via Messenger -> Feedback & Leave.")
        return lines.joinToString("\n")
    }

    /**
     * Generates a deterministic 4-char daily Campus Gate Pickup code (`GP-XXXX`)
     * shared identically by Main App and Parent App without requiring network state.
     */
    fun buildCampusGatePassCode(studentKey: String, dateIso: String): String {
        val seed = "${studentKey.trim().uppercase(Locale.US)}|${dateIso.trim()}"
        val digest = MessageDigest.getInstance("SHA-256").digest(seed.toByteArray(Charsets.UTF_8))
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val code = buildString(4) {
            for (i in 0 until 4) {
                val b = digest[i].toInt() and 0xFF
                append(alphabet[b % alphabet.length])
            }
        }
        return "GP-$code"
    }

    fun computeQuickTestSeriesSnapshot(
        students: List<StudentEntity>,
        marks: List<MarkEntity>
    ): QuickTestSeriesSnapshot {
        if (students.isEmpty() || marks.isEmpty()) {
            return QuickTestSeriesSnapshot(0, emptyList(), null, emptyList())
        }
        val studentById = students.associateBy { it.id }
        val subjectSums = mutableMapOf<String, Pair<Double, Int>>()
        val studentSums = mutableMapOf<Long, Pair<Double, Int>>()

        for (mark in marks) {
            if (mark.studentId !in studentById) continue
            val value = mark.rawValue.trim().toDoubleOrNull() ?: continue
            if (!value.isFinite() || value < 0.0) continue
            val sKey = mark.subjectName.trim().ifBlank { "General" }
            val sCur = subjectSums[sKey] ?: (0.0 to 0)
            subjectSums[sKey] = (sCur.first + value) to (sCur.second + 1)

            val stCur = studentSums[mark.studentId] ?: (0.0 to 0)
            studentSums[mark.studentId] = (stCur.first + value) to (stCur.second + 1)
        }

        val subjects = subjectSums.map { (name, pair) ->
            QuickSubjectSnapshot(
                subjectName = name,
                averageRawScore = pair.first / pair.second.toDouble(),
                entriesCount = pair.second
            )
        }.sortedByDescending { it.averageRawScore }

        val toppers = studentSums.mapNotNull { (stuId, pair) ->
            val stu = studentById[stuId] ?: return@mapNotNull null
            val label = listOf(stu.className, stu.section).filter { it.isNotBlank() }.joinToString("-")
            QuickTopperEntry(
                studentName = stu.name,
                classLabel = label,
                totalScore = pair.first,
                entriesCount = pair.second
            )
        }.sortedByDescending { it.totalScore }.take(3)

        return QuickTestSeriesSnapshot(
            totalStudentsScored = studentSums.size,
            subjects = subjects,
            weakestSubject = subjects.minByOrNull { it.averageRawScore },
            toppers = toppers
        )
    }

    fun buildTestSeriesShareText(
        schoolName: String,
        environmentLabel: String,
        snapshot: QuickTestSeriesSnapshot,
        isHindi: Boolean
    ): String = buildString {
        appendLine(
            com.example.domain.i18n.suiteUiFmt(
                isHindi,
                "{0} — {1} परीक्षा / बैच विश्लेषण",
                "{0} — {1} Test Snapshot",
                schoolName.ifBlank { "Campus" },
                environmentLabel
            )
        )
        appendLine("${suiteUiStr(isHindi, "मूल्यांकित छात्र", "Students Scored")}: ${snapshot.totalStudentsScored}")
        snapshot.weakestSubject?.let { weak ->
            appendLine(
                "${suiteUiStr(isHindi, "फोकस विषय", "Needs Focus Subject")}: ${weak.subjectName} (${String.format(Locale.US, "%.1f", weak.averageRawScore)} avg)"
            )
        }
        if (snapshot.toppers.isNotEmpty()) {
            appendLine(suiteUiStr(isHindi, "शीर्ष 3 प्रदर्शन:", "Top 3 Performers:"))
            snapshot.toppers.forEachIndexed { idx, t ->
                appendLine("  ${idx + 1}. ${t.studentName} (${t.classLabel}) — ${String.format(Locale.US, "%.1f", t.totalScore)}")
            }
        }
    }.trim()

    fun computeSuiteHealthSummary(
        totalStudents: Int,
        studentsWithDuesCount: Int,
        attendanceRiskCount: Int,
        scoredStudentsCount: Int
    ): SuiteHealthSummary {
        val safeTotal = totalStudents.coerceAtLeast(0)
        if (safeTotal == 0) return SuiteHealthSummary(100, 100, 0)
        val duesClearPct = (((safeTotal - studentsWithDuesCount).coerceIn(0, safeTotal)) * 100.0 / safeTotal).toInt().coerceIn(0, 100)
        val attHealthyPct = (((safeTotal - attendanceRiskCount).coerceIn(0, safeTotal)) * 100.0 / safeTotal).toInt().coerceIn(0, 100)
        val marksPct = ((scoredStudentsCount.coerceIn(0, safeTotal)) * 100.0 / safeTotal).toInt().coerceIn(0, 100)
        return SuiteHealthSummary(
            collectionRatePct = duesClearPct,
            healthyAttendancePct = attHealthyPct,
            marksCoveragePct = marksPct
        )
    }

    internal val refPattern = Regex("""\[Ref:([A-Za-z0-9_-]{4,16})\]""", RegexOption.IGNORE_CASE)

    /**
     * Pairs incoming Parent/Driver desk posts with Office replies deterministically:
     * matches explicit `[Ref:<code>]` tags first, then explicit `"Re: <prefix>"` quotes or exact id match,
     * eliminating false positives from unrelated posts sharing the same `groupTag`.
     */
    fun correlateGrievanceThreads(posts: List<SuiteCommunityPost>): Map<String, List<SuiteCommunityPost>> {
        if (posts.isEmpty()) return emptyMap()
        val isReply: (SuiteCommunityPost) -> Boolean = { p ->
            !p.authorRole.equals("Parent", ignoreCase = true) &&
                !p.authorRole.equals("Driver", ignoreCase = true) &&
                (p.authorRole.equals("Office", ignoreCase = true) ||
                    p.authorRole.equals("Admin", ignoreCase = true) ||
                    p.authorRole.equals("Teacher", ignoreCase = true) ||
                    p.message.startsWith("["))
        }
        val incoming = posts.filter { !isReply(it) }
        val replies = posts.filter { isReply(it) }.sortedBy { it.createdAtMs }
        val out = mutableMapOf<String, MutableList<SuiteCommunityPost>>()

        for (post in incoming) {
            val postRef = refPattern.find(post.message)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            val snippet = post.message.replace(refPattern, "").trim().take(24)
            val matched = replies.filter { rep ->
                rep.id != post.id && rep.channel == post.channel && run {
                    val repRef = refPattern.find(rep.message)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                    when {
                        postRef.isNotEmpty() && repRef.isNotEmpty() -> repRef.equals(postRef, ignoreCase = true)
                        repRef.equals(post.id, ignoreCase = true) -> true
                        snippet.length >= 10 && rep.message.contains(snippet, ignoreCase = true) -> true
                        else -> false
                    }
                }
            }
            if (matched.isNotEmpty()) {
                out[post.id] = matched.toMutableList()
            }
        }
        return out
    }

    fun computeScoreBandDistribution(
        students: List<StudentEntity>,
        marks: List<MarkEntity>
    ): List<ScoreBandBucket> {
        val labels = listOf(
            "80%+ Top" to "80%+ उत्कृष्ट",
            "60-79% Strong" to "60-79% अच्छा",
            "40-59% Pass" to "40-59% औसत",
            "<40% Focus" to "<40% सुधार"
        )
        if (students.isEmpty() || marks.isEmpty()) {
            return labels.map { (en, hi) -> ScoreBandBucket(en, hi, 0, 0) }
        }
        val validIds = students.map { it.id }.toSet()
        val totals = mutableMapOf<Long, Pair<Double, Int>>()
        for (m in marks) {
            if (m.studentId !in validIds) continue
            val v = m.rawValue.trim().toDoubleOrNull() ?: continue
            if (!v.isFinite() || v < 0.0) continue
            val cur = totals[m.studentId] ?: (0.0 to 0)
            totals[m.studentId] = (cur.first + v) to (cur.second + 1)
        }
        if (totals.isEmpty()) {
            return labels.map { (en, hi) -> ScoreBandBucket(en, hi, 0, 0) }
        }
        val counts = IntArray(4)
        for ((_, pair) in totals) {
            val avg = pair.first / pair.second.toDouble()
            when {
                avg >= 80.0 -> counts[0]++
                avg >= 60.0 -> counts[1]++
                avg >= 40.0 -> counts[2]++
                else -> counts[3]++
            }
        }
        val totalScored = totals.size.coerceAtLeast(1)
        return labels.mapIndexed { idx, (en, hi) ->
            ScoreBandBucket(
                labelEn = en,
                labelHi = hi,
                count = counts[idx],
                sharePercent = ((counts[idx] * 100.0) / totalScored).toInt().coerceIn(0, 100)
            )
        }
    }

    fun matchPaymentIntentsToStudents(
        students: List<StudentEntity>,
        studentDocIdByLongId: Map<Long, String>,
        auditLogs: List<CashBookAuditLogRecord>,
        posts: List<SuiteCommunityPost>,
        receipts: List<FeeReceiptRecord>
    ): List<PendingPaymentProofMatch> {
        val byDocId = studentDocIdByLongId.entries.associate { (k, v) -> v to k }
        val stuById = students.associateBy { it.id }
        val activeReceipts = receipts.filter { it.status != FeeReceiptStatus.CANCELLED }
        val results = mutableListOf<PendingPaymentProofMatch>()
        val seenRefs = mutableSetOf<String>()

        for (log in auditLogs) {
            val isGatewayIntent = log.id.startsWith("pay_", ignoreCase = true) ||
                log.action.contains("UPI", ignoreCase = true) ||
                log.action.contains("GATEWAY", ignoreCase = true)
            if (!isGatewayIntent) continue
            val refId = log.id.removePrefix("pay_").ifBlank { log.targetId.ifBlank { log.id } }
            if (!seenRefs.add(refId)) continue
            val stu = byDocId[log.targetId]?.let { stuById[it] }
                ?: students.firstOrNull { it.admNo.equals(log.targetId, ignoreCase = true) || log.summary.contains(it.name, ignoreCase = true) }
            val classLabel = stu?.let { listOf(it.className, it.section).filter { s -> s.isNotBlank() }.joinToString("-") }.orEmpty()
            val matchedReceipt = activeReceipts.any { r ->
                r.paymentNote.contains(refId, ignoreCase = true) || r.receiptNumber.equals(refId, ignoreCase = true)
            }
            results += PendingPaymentProofMatch(
                refId = refId,
                studentId = stu?.admNo?.ifBlank { stu.id.toString() } ?: log.targetId,
                studentName = stu?.name ?: log.actorName.ifBlank { "Parent Payment" },
                classLabel = classLabel,
                amountRupees = log.amount.coerceAtLeast(0),
                dateLabel = log.dateIso,
                verifiedInLedger = matchedReceipt
            )
        }

        val amountRegex = Regex("""(?:₹|Rs\.?\s*)(\d[\d,]{1,7})""", RegexOption.IGNORE_CASE)
        for (p in posts) {
            if (p.channel != SuiteCommunityChannel.PARENT_DESK) continue
            val isFeePost = p.groupTag.contains("Fee", ignoreCase = true) ||
                p.message.contains("UTR", ignoreCase = true) ||
                p.message.contains("UPI", ignoreCase = true) ||
                p.message.contains("receipt", ignoreCase = true) ||
                p.message.contains("₹")
            if (!isFeePost || p.message.startsWith("[")) continue
            val ref = refPattern.find(p.message)?.groupValues?.getOrNull(1) ?: p.id
            if (!seenRefs.add(ref)) continue
            val stu = students.firstOrNull {
                p.message.contains(it.name, ignoreCase = true) || p.authorName.contains(it.name, ignoreCase = true)
            }
            val parsedAmt = amountRegex.find(p.message)?.groupValues?.getOrNull(1)?.replace(",", "")?.toIntOrNull() ?: 0
            val matchedReceipt = activeReceipts.any { r ->
                r.paymentNote.contains(ref, ignoreCase = true) || r.receiptNumber.equals(ref, ignoreCase = true)
            }
            results += PendingPaymentProofMatch(
                refId = ref,
                studentId = stu?.admNo?.ifBlank { stu.id.toString() }.orEmpty(),
                studentName = stu?.name ?: p.authorName,
                classLabel = stu?.let { listOf(it.className, it.section).filter { s -> s.isNotBlank() }.joinToString("-") }.orEmpty(),
                amountRupees = parsedAmt,
                dateLabel = p.createdAtLabel,
                verifiedInLedger = matchedReceipt
            )
        }

        return results.sortedBy { it.verifiedInLedger }
    }

    fun computeFleetHealthSummary(summary: TransportSchoolSummary): FleetHealthSummary {
        val activeRoutes = summary.routeSummaries.count { it.route.active }
        val overCap = summary.routeSummaries.count { it.isOverCapacity }
        val cap = summary.totalCapacity.coerceAtLeast(0)
        val occPct = if (cap > 0) ((summary.totalSeatsUsed * 100.0) / cap).toInt().coerceIn(0, 200) else 0
        return FleetHealthSummary(
            activeRoutes = activeRoutes,
            totalRoutes = summary.routeSummaries.size,
            totalSeatsUsed = summary.totalSeatsUsed,
            totalCapacity = cap,
            overCapacityCount = overCap,
            unassignedCount = summary.unassignedTransportStudents.size,
            occupancyPercent = occPct
        )
    }
}
