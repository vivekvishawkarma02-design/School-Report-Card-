package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.StudentEntity
import com.example.domain.BulkStudentImportEngine
import com.example.domain.DuplicateSendDetector
import com.example.domain.FeeMessageSentLog
import com.example.domain.FeeMessageTemplates
import com.example.domain.FeeMessageType
import com.example.domain.ImportRowAction
import com.example.domain.ImportRowActionOverride
import com.example.domain.ImportRowProblemKind
import com.example.domain.PhoneValidationResult
import com.example.domain.WhatsAppBulkQueueEngine
import com.example.domain.WhatsAppBulkQueueItem
import com.example.domain.WhatsAppMessageType
import com.example.domain.WhatsAppPhoneNormalizer
import com.example.domain.WhatsAppPrivacySanitizer
import com.example.domain.WhatsAppTemplateRenderer
import com.example.domain.WhatsAppTemplateValues
import com.example.util.SessionPromotionAndImportPdfGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import java.util.Calendar
import java.util.TimeZone
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WhatsAppAndBulkImportQ1aTest {

    @Test
    fun whatsappPhoneNormalizer_handlesIndianFormatsAndRejectsInvalid() {
        val validInputs = listOf(
            "9876543210",
            "09876543210",
            "+91 98765-43210",
            "919876543210",
            "091-9876543210",
            "0091 (98765) 43210",
            "+91-09876543210"
        )
        for (raw in validInputs) {
            val res = WhatsAppPhoneNormalizer.normalizeIndianMobile(raw)
            assertTrue("Expected valid for '$raw' but got $res", res is PhoneValidationResult.Valid)
            val valid = res as PhoneValidationResult.Valid
            assertEquals("9876543210", valid.tenDigitNational)
            assertEquals("+919876543210", valid.e164WithPlus)
            assertEquals("919876543210", valid.waMeDigits)
            assertEquals("XXXXXX3210", WhatsAppPhoneNormalizer.maskMobileForLog(raw))
        }

        val invalidStartingDigit = WhatsAppPhoneNormalizer.normalizeIndianMobile("5876543210")
        assertTrue(invalidStartingDigit is PhoneValidationResult.Invalid)

        val tooShort = WhatsAppPhoneNormalizer.normalizeIndianMobile("98765")
        assertTrue(tooShort is PhoneValidationResult.Invalid)

        val empty = WhatsAppPhoneNormalizer.normalizeIndianMobile("   ")
        assertTrue(empty is PhoneValidationResult.Invalid)

        val waUrl = WhatsAppPhoneNormalizer.buildWaMeUrl(
            waMeDigits = "919876543210",
            messageText = "नमस्ते आरव जी, फीस ₹1,200 बकाया है।"
        )
        assertTrue(waUrl.startsWith("https://wa.me/919876543210?text="))
        assertTrue(waUrl.contains("%E0%A4%A8%E0%A4%AE%E0%A4%B8%E0%A5%8D%E0%A4%A4%E0%A5%87"))
    }

    @Test
    fun whatsappPrivacySanitizer_stripsAadhaarPanAndMasksLogNumbers() {
        val rawText = "Student Riya (Aadhaar: 1234 5678 9012, PAN ABCDE1234F, ID 9876-5432-1098) contact +91 9876543210."
        assertTrue(WhatsAppPrivacySanitizer.containsSensitiveDocumentNumber(rawText))

        val sanitizedOutgoing = WhatsAppPrivacySanitizer.sanitizeOutgoingText(rawText)
        assertFalse(sanitizedOutgoing.contains("1234 5678 9012"))
        assertFalse(sanitizedOutgoing.contains("ABCDE1234F"))
        assertFalse(sanitizedOutgoing.contains("9876-5432-1098"))
        assertTrue(sanitizedOutgoing.contains("[ID Redacted]"))

        val maskedLog = WhatsAppPrivacySanitizer.maskSensitiveForLog(rawText)
        assertFalse(maskedLog.contains("9876543210"))
        assertTrue(maskedLog.contains("XXXXXX3210"))
        assertEquals("XXXXXX3210", WhatsAppPhoneNormalizer.maskMobileForLog("+91-98765 43210"))
    }

    @Test
    fun whatsappTemplateRenderer_rendersAllTenTypesBilingualAndOwnerOverrides() {
        val templates = FeeMessageTemplates()
        val values = WhatsAppTemplateValues(
            student = "Aarav Sharma",
            guardian = "Rajesh Sharma",
            classSection = "5-A",
            section = "A",
            amount = "1,500",
            date = "2026-08-15",
            months = "APR, MAY",
            school = "Vidya Mandir",
            exam = "Half Yearly",
            homework = "Maths Ex 4.2",
            serial = "2026-27/0042"
        )

        for (type in WhatsAppMessageType.entries) {
            val en = WhatsAppTemplateRenderer.renderForType(
                templates = templates,
                type = type,
                values = values,
                isHindi = false
            )
            val hi = WhatsAppTemplateRenderer.renderForType(
                templates = templates,
                type = type,
                values = values,
                isHindi = true
            )
            assertTrue("English template empty for $type", en.isNotBlank())
            assertTrue("Hindi template empty for $type", hi.isNotBlank())
            if (type == WhatsAppMessageType.DIARY_HOMEWORK) {
                assertTrue("Class or homework missing in EN for $type: $en", en.contains("5-A") && en.contains("Maths Ex 4.2"))
                assertTrue("Class or homework missing in HI for $type: $hi", hi.contains("5-A") && hi.contains("Maths Ex 4.2"))
            } else {
                assertTrue("Student name missing in EN for $type: $en", en.contains("Aarav Sharma"))
                assertTrue("Student name missing in HI for $type: $hi", hi.contains("Aarav Sharma"))
            }
        }

        // Custom owner override + privacy scrubbing
        val customTemplates = templates.copy(
            absentNoteTemplate = "Dear {guardian}, {student} ({class}) was absent on {date} at {school}. Aadhaar 1234 5678 9012"
        )
        val renderedCustom = WhatsAppTemplateRenderer.renderForType(
            templates = customTemplates,
            type = WhatsAppMessageType.ATTENDANCE_ABSENT,
            values = values,
            isHindi = true
        )
        assertTrue(renderedCustom.contains("Dear Rajesh Sharma, Aarav Sharma (5-A) was absent on 2026-08-15"))
        assertFalse(renderedCustom.contains("1234 5678 9012"))
    }

    @Test
    fun duplicateSendDetector_flagsSameStudentSameTypeSameDayOnly() {
        val tz = TimeZone.getTimeZone("Asia/Kolkata")
        val cal = Calendar.getInstance(tz).apply {
            set(2026, Calendar.AUGUST, 15, 11, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val sentAtMs = cal.timeInMillis

        val logs = listOf(
            FeeMessageSentLog(
                id = "log_1",
                schoolId = "sch_1",
                session = "2026-27",
                studentId = "stu_101",
                studentName = "Aarav Sharma",
                className = "5",
                section = "A",
                guardianName = "Rajesh Sharma",
                normalizedMobile = "+919876543210",
                messageType = FeeMessageType.FEE_DUE_REMINDER,
                contextKey = WhatsAppMessageType.FEE_DUE_REMINDER.buildContextKey("APR_MAY"),
                messageText = "Fee reminder",
                channel = "WHATSAPP",
                sentByUid = "uid_1",
                sentByName = "Owner",
                sentAtMs = sentAtMs
            )
        )

        val dupSameDaySameType = DuplicateSendDetector.findDuplicateSentToday(
            sentLogs = logs,
            studentId = "stu_101",
            messageType = WhatsAppMessageType.FEE_DUE_REMINDER,
            todayIso = "2026-08-15",
            timeZone = tz
        )
        assertNotNull(dupSameDaySameType)
        assertEquals(1, dupSameDaySameType?.countSentToday)

        val differentType = DuplicateSendDetector.findDuplicateSentToday(
            sentLogs = logs,
            studentId = "stu_101",
            messageType = WhatsAppMessageType.ATTENDANCE_ABSENT,
            todayIso = "2026-08-15",
            timeZone = tz
        )
        assertNull(differentType)

        val nextDay = DuplicateSendDetector.findDuplicateSentToday(
            sentLogs = logs,
            studentId = "stu_101",
            messageType = WhatsAppMessageType.FEE_DUE_REMINDER,
            todayIso = "2026-08-16",
            timeZone = tz
        )
        assertNull(nextDay)
    }

    @Test
    fun whatsappBulkQueueEngine_supportsSkipAlreadySentConfirmSkipPauseResume() {
        val items = listOf(
            WhatsAppBulkQueueItem(
                id = "1",
                studentDocId = "stu_1",
                studentName = "Already Sent Kid",
                classSection = "4-A",
                guardianName = "Parent 1",
                rawMobile = "9876543210",
                messageType = WhatsAppMessageType.FEE_DUE_REMINDER,
                contextKey = "DUE|APR",
                messageText = "Msg 1",
                alreadySentBeforeStart = true
            ),
            WhatsAppBulkQueueItem(
                id = "2",
                studentDocId = "stu_2",
                studentName = "Pending Kid 2",
                classSection = "4-A",
                guardianName = "Parent 2",
                rawMobile = "9876543211",
                messageType = WhatsAppMessageType.FEE_DUE_REMINDER,
                contextKey = "DUE|APR",
                messageText = "Msg 2",
                alreadySentBeforeStart = false
            ),
            WhatsAppBulkQueueItem(
                id = "3",
                studentDocId = "stu_3",
                studentName = "Pending Kid 3",
                classSection = "4-A",
                guardianName = "Parent 3",
                rawMobile = "9876543212",
                messageType = WhatsAppMessageType.FEE_DUE_REMINDER,
                contextKey = "DUE|APR",
                messageText = "Msg 3",
                alreadySentBeforeStart = false
            )
        )

        var state = WhatsAppBulkQueueEngine.startQueue(
            titleEn = "Fee Reminders",
            titleHi = "फीस रिमाइंडर",
            items = items,
            skipAlreadySent = true
        )
        assertTrue("1" in state.sentIds)
        assertEquals(1, state.currentIndex)
        assertEquals("stu_2", state.currentItem?.studentDocId)

        // Launch item 2 -> awaiting confirmation -> confirm sent
        state = WhatsAppBulkQueueEngine.markLaunched(state)
        assertTrue(state.awaitingSentConfirmation)
        state = WhatsAppBulkQueueEngine.markCurrentSentAndAdvance(state)
        assertFalse(state.awaitingSentConfirmation)
        assertEquals(2, state.sentIds.size)
        assertEquals(2, state.currentIndex)
        assertEquals("stu_3", state.currentItem?.studentDocId)

        // Pause & resume on item 3
        state = WhatsAppBulkQueueEngine.pauseQueue(state)
        assertFalse(state.isActive)
        assertTrue(state.hasResumableProgress)
        state = WhatsAppBulkQueueEngine.resumeQueue(state)
        assertTrue(state.isActive)
        assertEquals(2, state.currentIndex)

        // Skip item 3 -> queue completes
        state = WhatsAppBulkQueueEngine.skipCurrentAndAdvance(state)
        assertTrue(state.isFinished)
        assertEquals(1, state.skippedIds.size)
    }

    @Test
    fun bulkImport_decodesBomUtf16Windows1252AndAutoDetectsDelimiters() {
        // 1. UTF-8 with BOM + semicolon delimiter
        val utf8BomBytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) +
            "Student Name;Class;Section;Mobile\nआरव शर्मा;5;A;9876543210\n".toByteArray(StandardCharsets.UTF_8)
        val parsedUtf8Bom = BulkStudentImportEngine.parseCsvBytes(utf8BomBytes, "utf8_bom.csv").getOrThrow()
        assertEquals("UTF-8 BOM", parsedUtf8Bom.detectedEncoding)
        assertEquals(';', parsedUtf8Bom.detectedDelimiter)
        assertEquals("Student Name", parsedUtf8Bom.headers[0])
        assertEquals("आरव शर्मा", parsedUtf8Bom.rows[0][0])

        // 2. UTF-16 LE with BOM + tab delimiter
        val utf16LeBytes = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) +
            "Name\tClass\tDOB\nप्रिया वर्मा\tकक्षा 6\t15/08/2015\n".toByteArray(StandardCharsets.UTF_16LE)
        val parsedUtf16 = BulkStudentImportEngine.parseCsvBytes(utf16LeBytes, "utf16.tsv").getOrThrow()
        assertEquals("UTF-16 LE", parsedUtf16.detectedEncoding)
        assertEquals('\t', parsedUtf16.detectedDelimiter)
        assertEquals("प्रिया वर्मा", parsedUtf16.rows[0][0])

        // 3. Windows-1252 bytes (e.g. 0x93/0x94 smart quotes and 0xE9 'é' invalid in strict UTF-8)
        val cp1252Charset = Charset.forName("windows-1252")
        val cp1252Bytes = "Name,Class,Address\nRené D'Souza,5,\"Near \u201cGreen Park\u201d,\nBlock B\"\n"
            .toByteArray(cp1252Charset)
        val parsedCp1252 = BulkStudentImportEngine.parseCsvBytes(cp1252Bytes, "excel_cp1252.csv").getOrThrow()
        assertEquals("Windows-1252", parsedCp1252.detectedEncoding)
        assertEquals(',', parsedCp1252.detectedDelimiter)
        assertEquals(1, parsedCp1252.rows.size)
        assertEquals("René D'Souza", parsedCp1252.rows[0][0])
        assertTrue(parsedCp1252.rows[0][2].contains("Block B"))
    }

    @Test
    fun bulkImport_pureKotlinXlsxParser_readsSharedStringsAndCells() {
        val xlsxBytes = buildMinimalXlsxBytes(
            sharedStrings = listOf("Student Name", "Class", "DOB", "Mobile", "Aarav Kumar", "Class V"),
            rows = listOf(
                listOf("s" to "0", "s" to "1", "s" to "2", "s" to "3"),
                listOf("s" to "4", "s" to "5", "n" to "41866", "n" to "9876543210")
            )
        )
        val parsed = BulkStudentImportEngine.parseXlsxStream(ByteArrayInputStream(xlsxBytes), "students.xlsx").getOrThrow()
        assertEquals("XLSX", parsed.format)
        assertEquals(listOf("Student Name", "Class", "DOB", "Mobile"), parsed.headers)
        assertEquals(1, parsed.rows.size)
        assertEquals("Aarav Kumar", parsed.rows[0][0])
        assertEquals("Class V", parsed.rows[0][1])
        assertEquals("41866", parsed.rows[0][2])
        assertEquals("9876543210", parsed.rows[0][3])
    }

    @Test
    fun bulkImport_normalizers_dateClassSectionAndMobile() {
        val knownClasses = listOf("Nursery", "LKG", "UKG", "1", "2", "5", "6", "10")
        assertEquals("5", BulkStudentImportEngine.normalizeImportClassName("Class V", knownClasses))
        assertEquals("6", BulkStudentImportEngine.normalizeImportClassName("कक्षा ६", knownClasses))
        assertEquals("Nursery", BulkStudentImportEngine.normalizeImportClassName("Nur", knownClasses))
        assertEquals("UKG", BulkStudentImportEngine.normalizeImportClassName("यूकेजी", knownClasses))
        assertEquals("B", BulkStudentImportEngine.normalizeImportSection("Section - B"))

        assertEquals("2015-08-15", BulkStudentImportEngine.normalizeImportDate("15/08/2015"))
        assertEquals("2015-08-15", BulkStudentImportEngine.normalizeImportDate("15-Aug-2015"))
        assertEquals("2015-08-15", BulkStudentImportEngine.normalizeImportDate("2015/08/15"))
        assertEquals("2015-08-15", BulkStudentImportEngine.normalizeImportDate("15-08-15"))
        assertEquals("2014-05-15", BulkStudentImportEngine.normalizeImportDate("41774")) // Excel serial
        assertNull(BulkStudentImportEngine.normalizeImportDate("31/02/2015")) // invalid calendar day
    }

    @Test
    fun bulkImport_softDuplicateWarningOnNameFatherDob_neverBlocksSharedSiblingMobile_andSupportsRowOverrides() {
        val existingStudents = listOf(
            "stu_10" to StudentEntity(
                id = 10L,
                schoolId = 1L,
                session = "2026-27",
                name = "Aarav Sharma",
                className = "5",
                section = "A",
                admNo = "ADM-100",
                fatherName = "Rajesh Sharma",
                motherName = "Sunita Sharma",
                mobile = "+919876543210",
                dob = "2015-08-15",
                address = "Indore",
                rollNo = 1
            )
        )

        val csvText = """
            Admission No,Student Name,Father Name,DOB,Class,Section,Mobile
            ADM-201,Aarav Sharma,Rajesh Sharma,15/08/2015,5,A,9876543210
            ADM-202,Ananya Sharma,Rajesh Sharma,20/11/2017,3,A,9876543210
            ADM-100,Aarav Sharma Updated,Rajesh Sharma,15/08/2015,5,B,9876543210
        """.trimIndent()

        val parsed = BulkStudentImportEngine.parseCsvText(csvText, "siblings.csv").getOrThrow()
        val mapping = BulkStudentImportEngine.autoMapColumns(parsed.headers)

        val preview = BulkStudentImportEngine.validateAndPreviewRows(
            rawRows = parsed.rows,
            mapping = mapping,
            validClassNames = listOf("3", "5"),
            existingStudentsInSession = existingStudents,
            updateMatchingAdmNo = false
        )

        // Row 1: exact Name + Father + DOB match against existing student -> yellow WARNING, still ADD
        val row1 = preview.rows[0]
        assertEquals(ImportRowAction.ADD, row1.action)
        assertTrue(row1.hasWarnings)
        assertFalse(row1.hasBlockingErrors)
        assertTrue(row1.problems.any {
            it.kind == ImportRowProblemKind.DUPLICATE_STUDENT && !it.isBlocking
        })

        // Row 2: sibling sharing the same parent mobile number -> clean ADD with ZERO warnings or errors
        val row2 = preview.rows[1]
        assertEquals(ImportRowAction.ADD, row2.action)
        assertTrue(row2.problems.isEmpty())

        // Row 3: existing admission number ADM-100 when updateMatchingAdmNo = false -> blocking ERROR
        val row3 = preview.rows[2]
        assertEquals(ImportRowAction.ERROR, row3.action)
        assertTrue(row3.hasBlockingErrors)
        assertTrue(row3.problems.any { it.kind == ImportRowProblemKind.EXISTING_ADM_CONFLICT && it.isBlocking })

        // Now test per-row action override: user sets Row 1 (rowNumber = 1) -> SKIP and Row 3 (rowNumber = 3) -> UPDATE
        val previewWithOverrides = BulkStudentImportEngine.validateAndPreviewRows(
            rawRows = parsed.rows,
            mapping = mapping,
            validClassNames = listOf("3", "5"),
            existingStudentsInSession = existingStudents,
            updateMatchingAdmNo = false,
            rowActionOverrides = mapOf(
                1 to ImportRowActionOverride.SKIP,
                3 to ImportRowActionOverride.UPDATE
            )
        )
        assertEquals(ImportRowAction.SKIP, previewWithOverrides.rows[0].action)
        assertEquals(ImportRowAction.UPDATE, previewWithOverrides.rows[2].action)

        // Deterministic IDs & Error Report CSV + A4 PDF generation
        val detAdm1 = BulkStudentImportEngine.buildDeterministicFallbackAdmNo("2026-27", row1)
        val detAdm2 = BulkStudentImportEngine.buildDeterministicFallbackAdmNo("2026-27", row1)
        assertEquals(detAdm1, detAdm2)
        assertEquals(
            BulkStudentImportEngine.buildDeterministicStudentDocId("sch_1", "2026-27", detAdm1, row1),
            BulkStudentImportEngine.buildDeterministicStudentDocId("sch_1", "2026-27", detAdm2, row1)
        )

        val errorCsv = BulkStudentImportEngine.buildErrorReportCsv(preview.rows)
        assertTrue(errorCsv.startsWith("Row,Field,Problem"))
        assertTrue(errorCsv.contains("Admission No."))
        assertTrue(errorCsv.contains("[Warning]"))

        val context = ApplicationProvider.getApplicationContext<Context>()
        assertNotNull(context)
        val errorBitmaps = SessionPromotionAndImportPdfGenerator.renderBulkImportErrorReportPreviewBitmaps(
            schoolName = "Vidya Mandir",
            session = "2026-27",
            fileName = "siblings.csv",
            previewRows = preview.rows
        )
        assertEquals(1, errorBitmaps.size)
        assertEquals(SessionPromotionAndImportPdfGenerator.A4_WIDTH, errorBitmaps[0].width)
        assertEquals(SessionPromotionAndImportPdfGenerator.A4_HEIGHT, errorBitmaps[0].height)
        val pixels = IntArray(errorBitmaps[0].width * errorBitmaps[0].height)
        errorBitmaps[0].getPixels(pixels, 0, errorBitmaps[0].width, 0, 0, errorBitmaps[0].width, errorBitmaps[0].height)
        assertTrue(pixels.any { it != android.graphics.Color.WHITE })
    }

    private fun buildMinimalXlsxBytes(
        sharedStrings: List<String>,
        rows: List<List<Pair<String, String>>>
    ): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("xl/sharedStrings.xml"))
            val sstXml = buildString {
                append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
                sharedStrings.forEach { s ->
                    append("<si><t>$s</t></si>")
                }
                append("</sst>")
            }
            zos.write(sstXml.toByteArray(StandardCharsets.UTF_8))
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
            val sheetXml = buildString {
                append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
                rows.forEachIndexed { rIdx, row ->
                    append("""<row r="${rIdx + 1}">""")
                    row.forEachIndexed { cIdx, (type, value) ->
                        val colLetter = ('A' + cIdx)
                        val ref = "$colLetter${rIdx + 1}"
                        if (type == "s") {
                            append("""<c r="$ref" t="s"><v>$value</v></c>""")
                        } else {
                            append("""<c r="$ref"><v>$value</v></c>""")
                        }
                    }
                    append("</row>")
                }
                append("</sheetData></worksheet>")
            }
            zos.write(sheetXml.toByteArray(StandardCharsets.UTF_8))
            zos.closeEntry()
        }
        return baos.toByteArray()
    }
}
