package com.example

import com.example.domain.AiCallingAndSubscriptionEngine
import com.example.domain.AiCallingProvider
import com.example.domain.AiErpConnectorEngine
import com.example.domain.ArchivePurgeGateState
import com.example.domain.ExamModuleType
import com.example.domain.FeedbackEffectsCatalog
import com.example.domain.FeedbackEmotion
import com.example.domain.LocalArchive3YrEngine
import com.example.domain.LocalArchiveRecord
import com.example.domain.PaperPrintLayout
import com.example.domain.PaperStudioRequest
import com.example.domain.SuiteUiPattern
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UniversalSuiteFeaturesTest {

    @Test
    fun `10 unified themes preserve legacy wire values and have unique names`() {
        assertEquals(10, SuiteUiPattern.entries.size)
        assertEquals(10, SuiteUiPattern.entries.map { it.wireValue }.toSet().size)
        assertEquals(SuiteUiPattern.AURORA_GLASS, SuiteUiPattern.fromWire("AURORA_GLASS"))
        assertEquals(SuiteUiPattern.CLEAN_PAPER, SuiteUiPattern.fromWire("CLEAN_PAPER"))
        assertEquals(SuiteUiPattern.ROYAL_CAMPUS, SuiteUiPattern.fromWire("ROYAL_CAMPUS"))
        assertEquals(SuiteUiPattern.CARTOON_POP, SuiteUiPattern.fromWire("CARTOON_POP"))
    }

    @Test
    fun `feedback effects catalog exposes 520 unique effects including celebration and farewell`() {
        val effects = FeedbackEffectsCatalog.allEffects
        assertEquals(520, effects.size)
        assertEquals(520, effects.map { it.id }.toSet().size)
        assertTrue(effects.any { it.emotion == FeedbackEmotion.CELEBRATION })
        assertTrue(effects.any { it.emotion == FeedbackEmotion.FAREWELL_SAD })
        assertEquals("EXAM_PAPER_GENERATED", FeedbackEffectsCatalog.find("EXAM_PAPER", "GENERATED").id)
    }

    @Test
    fun `AI ERP connector generates portrait 1-up and landscape 2-up A4 HTML safely`() {
        val req1 = PaperStudioRequest(
            schoolName = "Apex <Public> School",
            examModule = ExamModuleType.HALF_YEARLY,
            classOrBatch = "Class 9",
            subject = "Science",
            maxMarks = 80,
            durationMinutes = 180,
            layout = PaperPrintLayout.ONE_PER_A4
        )
        val html1 = AiErpConnectorEngine.buildA4PrintHtml(req1, "1. Define force. [2]")
        assertTrue(html1.contains("size: A4 portrait"))
        assertTrue(html1.contains("Apex &lt;Public&gt; School"))
        assertFalse(html1.contains("cut-line\"></div>"))

        val req2 = req1.copy(layout = PaperPrintLayout.TWO_PER_A4)
        val html2 = AiErpConnectorEngine.buildA4PrintHtml(req2, "1. Define force. [2]")
        assertTrue(html2.contains("size: A4 landscape"))
        assertTrue(html2.contains("two-up-grid"))
        assertTrue(html2.contains("cut-line"))
    }

    @Test
    fun `AI calling subscription tiers match 2000 base and 1000 extra slabs with honest cost check`() {
        val base = AiCallingAndSubscriptionEngine.computeSubscriptionQuote(0)
        assertEquals(2000, base.monthlyPriceInr)
        assertEquals(10, base.minDailyCalls)
        assertEquals(20, base.maxDailyCalls)

        val plus1 = AiCallingAndSubscriptionEngine.computeSubscriptionQuote(1)
        assertEquals(3000, plus1.monthlyPriceInr)
        assertEquals(30, plus1.maxDailyCalls)

        val longCall = AiCallingAndSubscriptionEngine.estimateMonthlyCost(
            provider = AiCallingProvider.SARVAM_AI,
            dailyCalls = 10,
            avgMinutesPerCall = 10.0,
            extraSlabs = 0
        )
        assertFalse(longCall.isSustainableUnderPlan)

        val shortCall = AiCallingAndSubscriptionEngine.estimateMonthlyCost(
            provider = AiCallingProvider.SARVAM_AI,
            dailyCalls = 15,
            avgMinutesPerCall = 1.0,
            extraSlabs = 0
        )
        assertTrue(shortCall.isSustainableUnderPlan)
    }

    @Test
    fun `3-year retention detects expired records verifies SHA-256 and enforces 3-step owner gate`() {
        val now = 1_800_000_000_000L
        val fourYearsAgo = now - (4L * 365L * 86_400_000L)
        val records = listOf(
            LocalArchiveRecord("1", "STUDENT", "Asha", "Class 5", 0, now - 10_000L),
            LocalArchiveRecord("2", "FEE", "Old Receipt", "2022 Session", 1200, fourYearsAgo)
        )
        val summary = LocalArchive3YrEngine.evaluateRetention(records, now)
        assertEquals(1095, summary.retentionDays)
        assertEquals(1, summary.activeCloudCount)
        assertEquals(1, summary.expiredArchiveRequiredCount)
        assertTrue(summary.ownerActionRequired)

        val serialized = LocalArchive3YrEngine.serializeBundle("org_1", "Test School", records, now)
        val (bundle, verified) = LocalArchive3YrEngine.parseAndVerifyBundle(serialized).getOrThrow()
        assertTrue(verified)
        assertEquals(2, bundle.records.size)

        val (_, tamperedOk) = LocalArchive3YrEngine.parseAndVerifyBundle(serialized.replace("Asha", "Tampered")).getOrThrow()
        assertFalse(tamperedOk)

        assertFalse(ArchivePurgeGateState(backupExported = true, checksumVerified = true, typedPhrase = "wrong", ownerFinalConfirmed = true).canPruneCloud)
        assertTrue(ArchivePurgeGateState(backupExported = true, checksumVerified = true, typedPhrase = "ARCHIVE DELETE", ownerFinalConfirmed = true).canPruneCloud)
    }

    @Test
    fun `no GlassSheet or GlassDialog nests verticalScroll or LazyColumn inside content lambda`() {
        val appRoot = listOf(File("."), File("app")).firstOrNull {
            File(it, "src/main/java/com/example/ui").exists()
        } ?: error("Could not locate app/src/main/java/com/example/ui from ${File(".").absolutePath}")

        val uiRoot = File(appRoot, "src/main/java/com/example/ui")
        val wrappers = listOf("GlassSheet", "GlassDialog", "AppDialog", "AppBottomSheet")
        val scrollerRegex = Regex("""\.verticalScroll\s*\(|\bLazyColumn\s*\(""")
        val violations = mutableListOf<String>()

        uiRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                if (file.name == "GlassOverlays.kt" || file.name == "AppDialogsAndSheets.kt") return@forEach
                val text = file.readText()
                wrappers.forEach { wrapper ->
                    val callRegex = Regex("""(?<!fun )\b$wrapper\s*\(""")
                    callRegex.findAll(text).forEach { match ->
                        val bodyRange = findTrailingLambdaBody(text, match.range.last) ?: return@forEach
                        val body = text.substring(bodyRange.first, bodyRange.last)
                        scrollerRegex.findAll(body).forEach { hit ->
                            val line = text.substring(0, bodyRange.first + hit.range.first).count { it == '\n' } + 1
                            violations += "${file.name}:$line nests ${hit.value.trim()} inside $wrapper"
                        }
                    }
                }
            }

        assertTrue(
            "Nested vertical scroller inside modal wrapper detected:\n${violations.joinToString("\n")}",
            violations.isEmpty()
        )
    }

    private fun findTrailingLambdaBody(text: String, openParenIdx: Int): IntRange? {
        var i = openParenIdx
        val n = text.length
        var depth = 0
        var inStr: Char? = null
        while (i < n) {
            val c = text[i]
            if (inStr != null) {
                if (c == '\\') {
                    i += 2
                    continue
                }
                if (c == inStr) inStr = null
            } else {
                when {
                    c == '"' || c == '\'' -> inStr = c
                    c == '/' && i + 1 < n && text[i + 1] == '/' -> {
                        val nl = text.indexOf('\n', i)
                        i = if (nl == -1) n else nl + 1
                        continue
                    }
                    c == '/' && i + 1 < n && text[i + 1] == '*' -> {
                        val end = text.indexOf("*/", i + 2)
                        i = if (end == -1) n else end + 2
                        continue
                    }
                    c == '(' -> depth++
                    c == ')' -> {
                        depth--
                        if (depth == 0) {
                            i++
                            break
                        }
                    }
                }
            }
            i++
        }
        while (i < n && text[i].isWhitespace()) i++
        if (i >= n || text[i] != '{') return null
        val start = i
        depth = 0
        inStr = null
        while (i < n) {
            val c = text[i]
            if (inStr != null) {
                if (c == '\\') {
                    i += 2
                    continue
                }
                if (c == inStr) inStr = null
            } else {
                when {
                    c == '"' || c == '\'' -> inStr = c
                    c == '/' && i + 1 < n && text[i + 1] == '/' -> {
                        val nl = text.indexOf('\n', i)
                        i = if (nl == -1) n else nl + 1
                        continue
                    }
                    c == '/' && i + 1 < n && text[i + 1] == '*' -> {
                        val end = text.indexOf("*/", i + 2)
                        i = if (end == -1) n else end + 2
                        continue
                    }
                    c == '{' -> depth++
                    c == '}' -> {
                        depth--
                        if (depth == 0) return start..(i + 1)
                    }
                }
            }
            i++
        }
        return null
    }
}
