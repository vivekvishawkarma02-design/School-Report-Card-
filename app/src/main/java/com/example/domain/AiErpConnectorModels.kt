package com.example.domain

/**
 * Universal AI ERP Connector & Question Paper Studio models + A4 1-up / 2-up layout engine.
 * Supports Claude (Anthropic), ChatGPT (OpenAI), and Gemini (Google) via BYOK or offline copy-paste.
 */
enum class AiProvider(
    val wireValue: String,
    val displayName: String,
    val defaultModel: String,
    val endpointUrl: String
) {
    CLAUDE(
        wireValue = "CLAUDE",
        displayName = "Claude (Anthropic)",
        defaultModel = "claude-3-5-sonnet-latest",
        endpointUrl = "https://api.anthropic.com/v1/messages"
    ),
    CHATGPT(
        wireValue = "CHATGPT",
        displayName = "ChatGPT (OpenAI)",
        defaultModel = "gpt-4o-mini",
        endpointUrl = "https://api.openai.com/v1/chat/completions"
    ),
    GEMINI(
        wireValue = "GEMINI",
        displayName = "Gemini (Google)",
        defaultModel = "gemini-2.0-flash",
        endpointUrl = "https://generativelanguage.googleapis.com/v1beta/models"
    );

    companion object {
        fun fromWire(raw: String?): AiProvider =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: GEMINI
    }
}

enum class ExamModuleType(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String,
    val defaultMinutes: Int,
    val defaultMarks: Int
) {
    UNIT_1("UNIT_1", "Unit Test I", "यूनिट प्रथम (Unit I)", 45, 25),
    UNIT_2("UNIT_2", "Unit Test II", "यूनिट द्वितीय (Unit II)", 45, 25),
    UNIT_3("UNIT_3", "Unit Test III", "यूनिट तृतीय (Unit III)", 60, 40),
    HALF_YEARLY("HALF_YEARLY", "Half-Yearly Exam", "अर्धवार्षिक परीक्षा (Half-Yearly)", 180, 80),
    PRE_BOARD("PRE_BOARD", "Pre-Board Exam", "प्री-बोर्ड परीक्षा", 180, 80),
    ANNUAL("ANNUAL", "Annual Exam", "वार्षिक परीक्षा (Annual)", 180, 100),
    PRACTICE_TEST("PRACTICE_TEST", "Practice / Revision Test", "अभ्यास टेस्ट", 60, 30),
    BATCH_TEST("BATCH_TEST", "Coaching Batch Test", "कोचिंग बैच टेस्ट", 90, 50);

    companion object {
        fun fromWire(raw: String?): ExamModuleType =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: UNIT_1
    }
}

enum class PaperPrintLayout(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String
) {
    ONE_PER_A4("ONE_PER_A4", "1 Paper / A4 Page (Portrait)", "1 पेपर प्रति A4 पेज (सीधा)"),
    TWO_PER_A4("TWO_PER_A4", "2 Papers / A4 Page (Landscape 2-up)", "2 पेपर प्रति A4 पेज (आड़ा, कट लाइन)");

    companion object {
        fun fromWire(raw: String?): PaperPrintLayout =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: ONE_PER_A4
    }
}

enum class AiPaperAction(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String
) {
    GENERATE("GENERATE", "Generate Full Paper", "पूरा पेपर बनाएं"),
    FIX_ERRORS("FIX_ERRORS", "Proofread & Fix Mistakes", "गलतियाँ जांचें व सुधारें"),
    REARRANGE("REARRANGE", "Rearrange Sections & Marks", "सेक्शन व अंक व्यवस्थित करें"),
    FORMAT_ROUGH("FORMAT_ROUGH", "Format Rough Photo/Notes", "रफ़ नोट्स/फ़ोटो को पेपर बनाएं");
}

data class PaperStudioRequest(
    val schoolName: String,
    val schoolAddress: String = "",
    val schoolLogoLabel: String = "",
    val sessionLabel: String = "2026-27",
    val examModule: ExamModuleType = ExamModuleType.UNIT_1,
    val classOrBatch: String = "",
    val subject: String = "",
    val maxMarks: Int = examModule.defaultMarks,
    val durationMinutes: Int = examModule.defaultMinutes,
    val languageLabel: String = "English / Hindi",
    val syllabusText: String = "",
    val roughNotesText: String = "",
    val attachedFileNames: List<String> = emptyList(),
    val layout: PaperPrintLayout = PaperPrintLayout.ONE_PER_A4,
    val action: AiPaperAction = AiPaperAction.GENERATE
)

object AiErpConnectorEngine {

    fun buildPrompt(request: PaperStudioRequest): String = buildString {
        val actionLine = when (request.action) {
            AiPaperAction.GENERATE -> "Generate a balanced, print-ready question paper."
            AiPaperAction.FIX_ERRORS -> "Proofread the draft carefully: fix spelling, grammar, ambiguous wording, and verify total marks match ${request.maxMarks}."
            AiPaperAction.REARRANGE -> "Reorganize the questions into clean sections (A: Objective/MCQ, B: Short Answer, C: Long Answer) totaling exactly ${request.maxMarks} marks."
            AiPaperAction.FORMAT_ROUGH -> "Convert the rough handwritten notes/scanned book excerpts below into a clean, print-ready formatted exam paper totaling ${request.maxMarks} marks."
        }
        appendLine("You are an expert School/Coaching Examination Paper Setter.")
        appendLine("TASK: $actionLine")
        appendLine("INSTITUTION: ${request.schoolName.ifBlank { "My Institution" }} (${request.sessionLabel})")
        if (request.schoolAddress.isNotBlank()) appendLine("ADDRESS: ${request.schoolAddress}")
        appendLine("EXAM MODULE: ${request.examModule.labelEn} / ${request.examModule.labelHi}")
        appendLine("CLASS / BATCH: ${request.classOrBatch.ifBlank { "Class 10" }}")
        appendLine("SUBJECT: ${request.subject.ifBlank { "General" }}")
        appendLine("MAX MARKS: ${request.maxMarks} | DURATION: ${request.durationMinutes} Minutes")
        appendLine("OUTPUT LANGUAGE: ${request.languageLabel}")
        if (request.attachedFileNames.isNotEmpty()) {
            appendLine("ATTACHED REFERENCE FILES: ${request.attachedFileNames.joinToString(", ")}")
        }
        if (request.syllabusText.isNotBlank()) {
            appendLine()
            appendLine("SYLLABUS / CHAPTERS:")
            appendLine(request.syllabusText.trim())
        }
        if (request.roughNotesText.isNotBlank()) {
            appendLine()
            appendLine("ROUGH PAPER / BOOK EXCERPTS / DRAFT:")
            appendLine(request.roughNotesText.trim())
        }
        appendLine()
        appendLine("FORMAT RULES:")
        appendLine("1. Start with General Instructions (3-4 concise points).")
        appendLine("2. Group into Section A, Section B, Section C with per-question marks in [ ].")
        appendLine("3. End with a short Verification Line showing Total Marks = ${request.maxMarks}.")
        appendLine("4. Use clean plain text (no markdown code fences) suitable for A4 printing (${request.layout.labelEn}).")
    }

    /**
     * Generates a self-contained A4 print-ready HTML document supporting BOTH:
     * - 1 Paper per A4 page (Portrait)
     * - 2 Papers per A4 page (Landscape side-by-side with dashed cut line)
     */
    fun buildA4PrintHtml(
        request: PaperStudioRequest,
        paperBody: String,
        isHindi: Boolean = false
    ): String {
        val isTwoUp = request.layout == PaperPrintLayout.TWO_PER_A4
        val pageCss = if (isTwoUp) {
            "@page { size: A4 landscape; margin: 6mm; }"
        } else {
            "@page { size: A4 portrait; margin: 10mm; }"
        }
        val rawSchoolName = request.schoolName.ifBlank { "School / Coaching Institute" }
        val escapedSchool = esc(rawSchoolName)
        val escapedAddr = esc(request.schoolAddress)
        val fallbackLogo = computeMonogramInitials(rawSchoolName, fallback = "SC", singleWordMaxClusters = 2)
        val escapedLogo = esc(
            extractGraphemeClusters(request.schoolLogoLabel.trim(), 4)
                .joinToString("")
                .uppercase(java.util.Locale.ROOT)
                .ifBlank { fallbackLogo }
        )
        val escapedExam = esc("${request.examModule.labelEn} (${request.sessionLabel})")
        val escapedClass = esc(request.classOrBatch.ifBlank { "-" })
        val escapedSubj = esc(request.subject.ifBlank { "-" })
        val bodyHtml = esc(paperBody.ifBlank { "Section A (Objective)\n1. Sample question... [1]" })
            .replace("\n", "<br/>")

        val singleSheet = """
            <div class="paper-card">
              <div class="header">
                <div class="logo-badge">$escapedLogo</div>
                <div class="header-text">
                  <div class="school-name">$escapedSchool</div>
                  ${if (escapedAddr.isNotBlank()) "<div class=\"school-addr\">$escapedAddr</div>" else ""}
                  <div class="exam-title">$escapedExam</div>
                </div>
              </div>
              <div class="meta-bar">
                <span><b>${if (isHindi) "कक्षा/बैच:" else "Class/Batch:"}</b> $escapedClass</span>
                <span><b>${if (isHindi) "विषय:" else "Subject:"}</b> $escapedSubj</span>
                <span><b>${if (isHindi) "समय:" else "Time:"}</b> ${request.durationMinutes} ${if (isHindi) "मि." else "min"}</span>
                <span><b>${if (isHindi) "पूर्णांक:" else "Max Marks:"}</b> ${request.maxMarks}</span>
              </div>
              <div class="paper-body">$bodyHtml</div>
              <div class="footer">${if (isHindi) "शुभकामनाएँ · Universal AI ERP Connector" else "Best of luck · Generated via Universal AI ERP Connector"}</div>
            </div>
        """.trimIndent()

        val innerMarkup = if (isTwoUp) {
            """<div class="two-up-grid"><div class="half">$singleSheet</div><div class="cut-line"></div><div class="half">$singleSheet</div></div>"""
        } else {
            singleSheet
        }

        return """
            <!DOCTYPE html>
            <html>
            <head>
              <meta charset="UTF-8"/>
              <style>
                $pageCss
                body { font-family: Arial, sans-serif; color: #111827; margin: 0; padding: 0; font-size: ${if (isTwoUp) "9.5px" else "12px"}; line-height: 1.45; }
                .two-up-grid { display: flex; flex-direction: row; align-items: stretch; gap: 6mm; width: 100%; }
                .half { flex: 1; min-width: 0; }
                .cut-line { border-left: 1px dashed #6b7280; }
                .paper-card { border: 1.5px solid #1f2937; padding: ${if (isTwoUp) "6mm" else "8mm"}; border-radius: 4px; box-sizing: border-box; }
                .header { display: flex; align-items: center; gap: 10px; border-bottom: 1.5px solid #1f2937; padding-bottom: 6px; margin-bottom: 6px; }
                .logo-badge { width: ${if (isTwoUp) "30px" else "44px"}; height: ${if (isTwoUp) "30px" else "44px"}; border: 1.5px solid #15437d; border-radius: 50%; display: flex; align-items: center; justify-content: center; font-weight: bold; color: #15437d; flex-shrink: 0; }
                .header-text { flex: 1; text-align: center; }
                .school-name { font-size: ${if (isTwoUp) "13px" else "18px"}; font-weight: bold; text-transform: uppercase; letter-spacing: 0.4px; }
                .school-addr { font-size: ${if (isTwoUp) "8.5px" else "10.5px"}; color: #4b5563; }
                .exam-title { font-weight: bold; margin-top: 2px; color: #15437d; }
                .meta-bar { display: flex; flex-wrap: wrap; justify-content: space-between; gap: 6px; border-bottom: 1px solid #9ca3af; padding: 4px 0; margin-bottom: 8px; }
                .paper-body { white-space: normal; min-height: ${if (isTwoUp) "120mm" else "195mm"}; }
                .footer { margin-top: 10px; border-top: 1px dashed #9ca3af; padding-top: 4px; text-align: center; font-size: 9px; color: #4b5563; }
              </style>
            </head>
            <body>
              $innerMarkup
            </body>
            </html>
        """.trimIndent()
    }

    private fun esc(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")
}
