package com.example.util

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.domain.ClassPendingConsentRow
import com.example.domain.ConsentPurposeDefinition
import com.example.domain.IncidentLogRecord
import com.example.domain.PrivacyDpdpNotices
import com.example.domain.PrivacyNoticeTemplateRenderer
import com.example.domain.SchoolPrivacyProfile
import com.example.domain.SchoolRetentionSettings
import com.example.domain.StudentDataCopyDocument
import java.io.File
import java.io.FileOutputStream
import com.example.domain.i18n.suiteUiStr

/**
 * A4 PDF & HTML export generator for TASK M6 — Privacy & DPDP Readiness:
 * - School Privacy Notice (A4 PDF + ready-to-publish HTML)
 * - Printable A4 Consent Form (per student or whole class)
 * - Class-wise Pending Consent Report (A4 PDF)
 * - Per-student Data Copy / डेटा-प्रति (A4 PDF + UTF-8 JSON)
 * - Incident / Breach Log (A4 PDF)
 */
object PrivacyDpdpExportGenerator {
    private const val PAGE_W = 595
    private const val PAGE_H = 842
    private const val MARGIN = 36f
    private const val CONTENT_W = PAGE_W - (MARGIN * 2f)

    private class A4TextPager(
        private val document: PdfDocument,
        private val headerTitle: String,
        private val headerSub: String,
        private val context: Context? = null
    ) {
        private var pageNo = 0
        private var currentPage: PdfDocument.Page? = null
        var y: Float = 0f

        val titlePaint = PdfTypographyAndMoneyHelper.paint(
            context = context,
            sizePx = 15f,
            bold = true,
            color = Color.rgb(15, 76, 129)
        )
        val subPaint = PdfTypographyAndMoneyHelper.paint(
            context = context,
            sizePx = 9.5f,
            bold = false,
            color = Color.rgb(75, 85, 99)
        )
        val sectionPaint = PdfTypographyAndMoneyHelper.paint(
            context = context,
            sizePx = 11.5f,
            bold = true,
            color = Color.rgb(15, 76, 129)
        )
        val bodyPaint = PdfTypographyAndMoneyHelper.paint(
            context = context,
            sizePx = 9.5f,
            bold = false,
            color = Color.rgb(31, 41, 55)
        )
        val boldBodyPaint = PdfTypographyAndMoneyHelper.paint(
            context = context,
            sizePx = 9.5f,
            bold = true,
            color = Color.rgb(17, 24, 39)
        )
        val warnBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(255, 251, 235)
            style = Paint.Style.FILL
        }
        val warnBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(217, 119, 6)
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(209, 213, 219)
            strokeWidth = 0.8f
        }

        val canvas get() = requireNotNull(currentPage).canvas

        fun startPage() {
            currentPage?.let { document.finishPage(it) }
            pageNo++
            val info = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNo).create()
            currentPage = document.startPage(info)
            y = MARGIN + 12f
            canvas.drawText(PdfTypographyAndMoneyHelper.fitText(headerTitle, titlePaint, CONTENT_W), MARGIN, y, titlePaint)
            y += 14f
            if (headerSub.isNotBlank()) {
                canvas.drawText(PdfTypographyAndMoneyHelper.fitText(headerSub, subPaint, CONTENT_W), MARGIN, y, subPaint)
                y += 10f
            }
            canvas.drawLine(MARGIN, y, PAGE_W - MARGIN, y, linePaint)
            y += 14f
        }

        fun ensureSpace(needed: Float) {
            if (currentPage == null || y + needed > PAGE_H - MARGIN - 16f) {
                startPage()
            }
        }

        fun drawBanner(text: String) {
            val lines = wrapText(text, bodyPaint, CONTENT_W - 16f)
            val boxH = lines.size * 13f + 12f
            ensureSpace(boxH + 8f)
            canvas.drawRect(MARGIN, y, PAGE_W - MARGIN, y + boxH, warnBgPaint)
            canvas.drawRect(MARGIN, y, PAGE_W - MARGIN, y + boxH, warnBorderPaint)
            var ty = y + 14f
            lines.forEach { ln ->
                canvas.drawText(ln, MARGIN + 8f, ty, bodyPaint)
                ty += 13f
            }
            y += boxH + 10f
        }

        fun drawSectionHeading(title: String) {
            ensureSpace(26f)
            y += 4f
            canvas.drawText(PdfTypographyAndMoneyHelper.fitText(title, sectionPaint, CONTENT_W), MARGIN, y, sectionPaint)
            y += 5f
            canvas.drawLine(MARGIN, y, PAGE_W - MARGIN, y, linePaint)
            y += 13f
        }

        fun drawParagraph(text: String, paint: Paint = bodyPaint, indent: Float = 0f) {
            text.split("\n").forEach { rawLine ->
                val wrapped = wrapText(rawLine, paint, CONTENT_W - indent)
                if (wrapped.isEmpty()) {
                    y += 8f
                } else {
                    wrapped.forEach { ln ->
                        ensureSpace(14f)
                        canvas.drawText(ln, MARGIN + indent, y, paint)
                        y += 13f
                    }
                }
            }
            y += 3f
        }

        fun drawKeyValueRow(label: String, value: String) {
            val labelW = 165f
            val valLines = wrapText(value.ifBlank { "—" }, bodyPaint, CONTENT_W - labelW - 8f).ifEmpty { listOf("—") }
            val lblLines = wrapText(label, boldBodyPaint, labelW).ifEmpty { listOf(label) }
            val rowLines = maxOf(valLines.size, lblLines.size)
            ensureSpace(rowLines * 13f + 5f)
            for (i in 0 until rowLines) {
                lblLines.getOrNull(i)?.let { canvas.drawText(it, MARGIN, y, boldBodyPaint) }
                valLines.getOrNull(i)?.let { canvas.drawText(it, MARGIN + labelW + 8f, y, bodyPaint) }
                y += 13f
            }
            y += 2f
        }

        fun finish() {
            currentPage?.let {
                canvas.drawText("Page $pageNo", PAGE_W - MARGIN - 40f, PAGE_H - 18f, subPaint)
                document.finishPage(it)
            }
            currentPage = null
        }
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> =
        PdfTypographyAndMoneyHelper.wrap(text, paint, maxWidth)

    private fun exportDir(context: Context): File =
        File(context.cacheDir, "exports").apply { mkdirs() }

    private fun writePdf(file: File, document: PdfDocument): File {
        FileOutputStream(file).use { document.writeTo(it) }
        document.close()
        return file
    }

    fun generatePrivacyNoticeHtmlFile(
        context: Context,
        school: SchoolEntity?,
        profile: SchoolPrivacyProfile,
        retentionSettings: SchoolRetentionSettings,
        isHindi: Boolean
    ): File {
        val html = PrivacyNoticeTemplateRenderer.renderHtml(
            profile = profile,
            schoolDisplayName = school?.name.orEmpty(),
            retentionSettings = retentionSettings,
            isHindi = isHindi
        )
        val safeVer = profile.noticeVersion.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "1_0" }
        val file = File(exportDir(context), "privacy_notice_v${safeVer}.html")
        file.writeText(html, Charsets.UTF_8)
        return file
    }

    fun generatePrivacyNoticePdf(
        context: Context,
        school: SchoolEntity?,
        profile: SchoolPrivacyProfile,
        retentionSettings: SchoolRetentionSettings,
        isHindi: Boolean
    ): File {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val schoolName = profile.dataControllerName.ifBlank { school?.name.orEmpty().ifBlank { "School" } }
        val sections = PrivacyNoticeTemplateRenderer.buildSections(
            profile = profile,
            schoolDisplayName = schoolName,
            retentionSettings = retentionSettings,
            isHindi = isHindi
        )
        val effectiveDateText = PdfTypographyAndMoneyHelper.istDateFromIso(profile.noticeEffectiveDateIso)
            .ifBlank { profile.noticeEffectiveDateIso.ifBlank { "Not set" } }
        val doc = PdfDocument()
        val pager = A4TextPager(
            document = doc,
            headerTitle = "$schoolName — Privacy Notice",
            headerSub = "Version ${profile.noticeVersion} • Effective: $effectiveDateText",
            context = context
        )
        pager.startPage()
        pager.drawBanner(PrivacyDpdpNotices.LAWYER_CA_DISCLAIMER_EN)
        sections.drop(1).forEach { sec ->
            pager.drawSectionHeading(suiteUiStr(isHindi, sec.titleHi, sec.titleEn))
            pager.drawParagraph(sec.body)
        }
        pager.finish()
        val safeVer = profile.noticeVersion.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "1_0" }
        return writePdf(File(exportDir(context), "privacy_notice_v${safeVer}.pdf"), doc)
    }

    fun generateConsentFormsPdf(
        context: Context,
        school: SchoolEntity?,
        profile: SchoolPrivacyProfile,
        students: List<StudentEntity>,
        purposes: List<ConsentPurposeDefinition>,
        generatedDateIso: String,
        isHindi: Boolean
    ): File {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val schoolName = profile.dataControllerName.ifBlank { school?.name.orEmpty().ifBlank { "School" } }
        val activePurposes = purposes.filter { it.active }
        val displayDate = PdfTypographyAndMoneyHelper.istDateFromIso(generatedDateIso).ifBlank { generatedDateIso }
        val doc = PdfDocument()
        val pager = A4TextPager(
            document = doc,
            headerTitle = "$schoolName — Parent / Guardian Consent Form",
            headerSub = "Notice v${profile.noticeVersion} • Date: $displayDate",
            context = context
        )
        students.forEach { st ->
            pager.startPage()
            pager.drawBanner(PrivacyDpdpNotices.LAWYER_CA_DISCLAIMER_EN)
            pager.drawSectionHeading("Student Details")
            pager.drawKeyValueRow("Student Name", st.name)
            pager.drawKeyValueRow("Admission No / Class", "${st.admNo}  |  Class ${st.className}-${st.section} (Roll ${st.rollNo})")
            pager.drawKeyValueRow("Father / Mother", "${st.fatherName.ifBlank { "—" }} / ${st.motherName.ifBlank { "—" }}")
            pager.drawKeyValueRow("Grievance Officer", "${profile.grievanceOfficerName.ifBlank { "School Office" }} ${profile.grievanceOfficerPhone}".trim())

            pager.drawSectionHeading("Purposes for Parental / Guardian Consent")
            if (activePurposes.isEmpty()) {
                pager.drawParagraph("No consent purposes configured yet. Configure purposes under Settings -> Privacy & Data.")
            } else {
                activePurposes.forEachIndexed { idx, p ->
                    val label = p.displayName(isHindi)
                    val desc = p.displayDescription(isHindi)
                    pager.drawParagraph("[   ] YES   [   ] NO   ${idx + 1}. $label", pager.boldBodyPaint)
                    if (desc.isNotBlank()) {
                        pager.drawParagraph(desc, pager.bodyPaint, indent = 18f)
                    }
                }
            }

            pager.drawSectionHeading("Guardian Declaration & Signature")
            pager.drawParagraph(
                "I confirm that I am the parent / lawful guardian of the student named above, I have read the school's Privacy Notice (Version ${profile.noticeVersion}), and I record my voluntary consent choices marked above. I understand I may withdraw consent or request access/correction at any time by contacting the school's Grievance Officer."
            )
            pager.y += 14f
            pager.drawKeyValueRow("Guardian Full Name", "___________________________________________")
            pager.drawKeyValueRow("Relation (Father/Mother/Guardian)", "___________________________________________")
            pager.drawKeyValueRow("Signature & Date", "____________________________   Date: ____/____/______")
        }
        pager.finish()
        val suffix = if (students.size == 1) students.first().admNo.replace(Regex("[^A-Za-z0-9_-]"), "_") else "class_${students.size}"
        return writePdf(File(exportDir(context), "consent_form_${suffix}_${generatedDateIso.replace("-", "")}.pdf"), doc)
    }

    fun generatePendingConsentReportPdf(
        context: Context,
        school: SchoolEntity?,
        classFilterLabel: String,
        rows: List<ClassPendingConsentRow>,
        generatedDateIso: String
    ): File {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val schoolName = school?.name.orEmpty().ifBlank { "School" }
        val displayDate = PdfTypographyAndMoneyHelper.istDateFromIso(generatedDateIso).ifBlank { generatedDateIso }
        val doc = PdfDocument()
        val pager = A4TextPager(
            document = doc,
            headerTitle = "$schoolName — Pending Consent Report",
            headerSub = "Scope: $classFilterLabel • Pending Students: ${rows.size} • Date: $displayDate",
            context = context
        )
        pager.startPage()
        if (rows.isEmpty()) {
            pager.drawParagraph("All students in this scope have complete consent records.")
        } else {
            rows.forEachIndexed { idx, r ->
                pager.drawKeyValueRow(
                    "${idx + 1}. ${r.studentName} (${r.className}-${r.section}, Adm ${r.admNo})",
                    "Given ${r.givenCount}/${r.totalPurposes} • Pending: ${r.pendingPurposesEn.joinToString(", ")}"
                )
            }
        }
        pager.finish()
        return writePdf(File(exportDir(context), "pending_consent_${generatedDateIso.replace("-", "")}.pdf"), doc)
    }

    fun generateStudentDataCopyFiles(
        context: Context,
        copyDoc: StudentDataCopyDocument
    ): Pair<File, File> {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val safeId = copyDoc.studentDocId.replace(Regex("[^A-Za-z0-9_-]"), "_").take(24)
        val dateStamp = copyDoc.generatedDateIso.replace("-", "")
        val displayDate = PdfTypographyAndMoneyHelper.istDateFromIso(copyDoc.generatedDateIso)
            .ifBlank { copyDoc.generatedDateIso }

        val jsonFile = File(exportDir(context), "student_data_copy_${safeId}_$dateStamp.json")
        jsonFile.writeText(copyDoc.jsonText, Charsets.UTF_8)

        val pdfDoc = PdfDocument()
        val pager = A4TextPager(
            document = pdfDoc,
            headerTitle = "${copyDoc.schoolName} — Student Data Copy",
            headerSub = "Student: ${copyDoc.studentName} • Generated: $displayDate",
            context = context
        )
        pager.startPage()
        pager.drawBanner(PrivacyDpdpNotices.EXPORT_PERSONAL_DATA_REMINDER_EN)
        copyDoc.sections.forEach { sec ->
            pager.drawSectionHeading(sec.titleEn)
            sec.rows.forEach { (k, v) -> pager.drawKeyValueRow(k, v) }
        }
        pager.finish()
        val pdfFile = writePdf(File(exportDir(context), "student_data_copy_${safeId}_$dateStamp.pdf"), pdfDoc)
        return pdfFile to jsonFile
    }

    fun generateIncidentLogPdf(
        context: Context,
        school: SchoolEntity?,
        profile: SchoolPrivacyProfile,
        incidents: List<IncidentLogRecord>,
        generatedDateIso: String
    ): File {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val schoolName = profile.dataControllerName.ifBlank { school?.name.orEmpty().ifBlank { "School" } }
        val displayDate = PdfTypographyAndMoneyHelper.istDateFromIso(generatedDateIso).ifBlank { generatedDateIso }
        val doc = PdfDocument()
        val pager = A4TextPager(
            document = doc,
            headerTitle = "$schoolName — Privacy Incident / Breach Log",
            headerSub = "Records: ${incidents.size} • Exported: $displayDate",
            context = context
        )
        pager.startPage()
        pager.drawBanner(PrivacyDpdpNotices.LAWYER_CA_DISCLAIMER_EN)
        if (incidents.isEmpty()) {
            pager.drawParagraph("No privacy incidents logged.")
        } else {
            incidents.forEachIndexed { idx, inc ->
                val discoveredDisplay = PdfTypographyAndMoneyHelper.istDateFromIso(inc.discoveredDateIso)
                    .ifBlank { inc.discoveredDateIso }
                val authorityDate = PdfTypographyAndMoneyHelper.istDateFromIso(inc.authorityReportedDateIso)
                    .ifBlank { inc.authorityReportedDateIso.ifBlank { "date not set" } }
                val parentsDate = PdfTypographyAndMoneyHelper.istDateFromIso(inc.parentsReportedDateIso)
                    .ifBlank { inc.parentsReportedDateIso.ifBlank { "date not set" } }
                pager.drawSectionHeading("${idx + 1}. $discoveredDisplay [${inc.status.labelEn}]")
                pager.drawKeyValueRow("What happened", inc.whatHappened)
                pager.drawKeyValueRow("Affected categories", inc.affectedCategories.joinToString(", ").ifBlank { "—" })
                pager.drawKeyValueRow("Approx. students affected", inc.approxStudentCount.toString())
                pager.drawKeyValueRow("Containment steps", inc.containmentSteps.ifBlank { "—" })
                pager.drawKeyValueRow(
                    "Reported to authority",
                    if (inc.reportedToAuthority) "Yes ($authorityDate)" else "No"
                )
                pager.drawKeyValueRow(
                    "Reported to parents",
                    if (inc.reportedToParents) "Yes ($parentsDate)" else "No"
                )
            }
        }
        pager.finish()
        return writePdf(File(exportDir(context), "privacy_incident_log_${generatedDateIso.replace("-", "")}.pdf"), doc)
    }
}
