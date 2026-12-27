package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.data.cloud.OfflinePrefsStore
import com.example.domain.FeeCardTemplate
import com.example.domain.FeeHeadType
import com.example.domain.FeeSlipAccentPreset
import com.example.domain.FeeSlipDesignSettings
import com.example.domain.InstitutionEnvironment
import com.example.domain.LocalSchoolAiAssistant
import com.example.domain.OwnerSuiteControlPolicy
import com.example.domain.StudentDuesListRow
import com.example.domain.SuiteCommunityChannel
import com.example.domain.SuiteCommunityPost
import com.example.domain.SuiteStudyResource
import com.example.domain.SuiteStudyResourceKind
import com.example.domain.SuiteTargetAudience
import com.example.domain.SuiteUiPattern
import com.example.domain.SuiteVideoRoomRecord
import com.example.domain.TeacherOfflineQuizEngine
import com.example.domain.VideoCallRoomPlanner
import com.example.ui.theme.radiiForPattern
import com.example.ui.theme.semanticColorsForPattern
import com.example.util.FeeDemandSlipPdfGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], shadows = [ShadowWorkingPdfDocument::class])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FeeCardTemplatesAndSuiteCommunityTest {

    @Test
    fun `OfflinePrefsStore persists fee slip template customization and owner control policy`() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = OfflinePrefsStore(ctx)

        val design = FeeSlipDesignSettings(
            template = FeeCardTemplate.DIGITAL_GATEWAY_CARD,
            accentPreset = FeeSlipAccentPreset.EMERALD_TEAL,
            showLateFineBreakdown = false,
            customHeaderTitle = "Coaching Fee Card",
            customFooterNote = "Pay via UPI or desk."
        )
        prefs.saveFeeSlipDesignSettings("org_t", "sch_t", design)
        val loadedDesign = prefs.loadFeeSlipDesignSettings("org_t", "sch_t")
        assertEquals(FeeCardTemplate.DIGITAL_GATEWAY_CARD, loadedDesign.template)
        assertEquals(FeeSlipAccentPreset.EMERALD_TEAL, loadedDesign.accentPreset)
        assertFalse(loadedDesign.showLateFineBreakdown)
        assertEquals("Coaching Fee Card", loadedDesign.customHeaderTitle)

        val policy = OwnerSuiteControlPolicy(
            allowTeachersCommunityPost = false,
            allowParentVideoPtm = true,
            allowParentOfflineChess = true
        )
        prefs.saveOwnerSuiteControlPolicy("org_t", policy)
        val loadedPolicy = prefs.loadOwnerSuiteControlPolicy("org_t")
        assertFalse(loadedPolicy.allowTeachersCommunityPost)
        assertTrue(loadedPolicy.allowParentVideoPtm)
    }

    @Test
    fun `FeeDemandSlipPdfGenerator exports cleanly for all 4 FeeCardTemplate variants`() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val school = SchoolEntity(id = 1L, name = "Apex Test Institute", address = "Lucknow", mobile = "9999999999")
        val stu = StudentEntity(
            id = 10L,
            schoolId = 1L,
            session = "2026-27",
            admNo = "ADM-10",
            name = "Aarav Sharma",
            fatherName = "Rajesh Sharma",
            motherName = "Sunita Sharma",
            dob = "2014-05-12",
            mobile = "9999999990",
            address = "Lucknow",
            className = "Class 10",
            section = "A",
            rollNo = 1
        )
        val row = StudentDuesListRow(
            schoolDocId = "sch_1",
            schoolName = school.name,
            studentDocId = "stu_10",
            student = stu,
            dueBreakdowns = emptyList(),
            dueMonths = listOf("APR", "MAY"),
            dueByHead = mapOf(FeeHeadType.TUITION to 2400),
            totalDueAmount = 2400,
            lateFineAmount = 100,
            totalWithLateFineAmount = 2500
        )

        FeeCardTemplate.entries.forEach { tpl ->
            val file = FeeDemandSlipPdfGenerator.generate(
                context = ctx,
                request = FeeDemandSlipPdfGenerator.Request(
                    school = school,
                    session = "2026-27",
                    asOfDateIso = "2026-12-26",
                    rows = listOf(row),
                    designSettings = FeeSlipDesignSettings(template = tpl)
                ),
                canExport = true
            )
            assertNotNull("Expected slip PDF for $tpl", file)
            assertTrue(file!!.exists() && file.length() > 80L && file.readText().startsWith("%PDF"))
        }
    }

    @Test
    fun `TeacherOfflineQuizEngine AI Assistant and VideoCallRoomPlanner behave deterministically`() {
        val allRight = TeacherOfflineQuizEngine.questionBank.associate { it.id to it.correctIndex }
        val (correct, total) = TeacherOfflineQuizEngine.evaluateScore(allRight)
        assertEquals(total, correct)

        val feeAnswer = LocalSchoolAiAssistant.answerQuery(
            query = "How much fee due and UPI?",
            environment = InstitutionEnvironment.COACHING,
            schoolName = "Apex Coaching",
            studentCount = 45,
            classCount = 4,
            receiptCount = 20,
            pendingDuesRupees = 12000
        )
        assertTrue(feeAnswer.contains("12000") && feeAnswer.contains("UPI"))

        val (code, url) = VideoCallRoomPlanner.buildMeetRoomUrl("ORG-1234", "Doubt Class")
        assertTrue(code.contains("ORG1234"))
        assertTrue(url.startsWith("https://meet.jit.si/StudySuite_"))

        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = OfflinePrefsStore(ctx)
        val post = SuiteCommunityPost(
            id = "p1",
            channel = SuiteCommunityChannel.BATCH_OR_CLASS_GROUP,
            groupTag = "JEE Batch",
            authorName = "Faculty",
            authorRole = "Teacher",
            message = "Mock Test 3 solution uploaded."
        )
        prefs.saveCommunityPosts("org_t", listOf(post))
        assertEquals("p1", prefs.loadCommunityPosts("org_t").first().id)

        val extendedPolicy = OwnerSuiteControlPolicy(
            studyToolsEnabled = false,
            uiPattern = SuiteUiPattern.ROYAL_CAMPUS,
            announcementBanner = "Annual Science Fair Friday"
        )
        prefs.saveOwnerSuiteControlPolicy("org_p2", extendedPolicy)
        val reloaded = prefs.loadOwnerSuiteControlPolicy("org_p2")
        assertFalse(reloaded.studyToolsEnabled)
        assertEquals(SuiteUiPattern.ROYAL_CAMPUS, reloaded.uiPattern)
        assertEquals("Annual Science Fair Friday", reloaded.announcementBanner)

        val studyRes = SuiteStudyResource(
            id = "res_1",
            kind = SuiteStudyResourceKind.QUIZ_PACK,
            title = "Motion Quiz",
            subjectOrRoute = "Physics",
            targetAudience = SuiteTargetAudience.PARENT,
            body = "What is SI unit of Force?",
            quizOptions = listOf("Newton", "Joule", "Watt"),
            correctOptionIdx = 0
        )
        prefs.saveStudyResources("org_p2", listOf(studyRes))
        val loadedRes = prefs.loadStudyResources("org_p2")
        assertEquals("res_1", loadedRes.first().id)
        assertEquals(SuiteTargetAudience.PARENT, loadedRes.first().targetAudience)

        val room = SuiteVideoRoomRecord(
            id = "rm_1",
            topic = "Parent PTM",
            roomCode = "ORG_PTM_12",
            joinUrl = "https://meet.jit.si/StudySuite_ORG_PTM_12",
            targetRole = "PARENT"
        )
        prefs.saveVideoRooms("org_p2", listOf(room))
        assertEquals("rm_1", prefs.loadVideoRooms("org_p2").first().id)

        val aurora = semanticColorsForPattern(dark = false, pattern = SuiteUiPattern.AURORA_GLASS)
        val clean = semanticColorsForPattern(dark = false, pattern = SuiteUiPattern.CLEAN_PAPER)
        val royal = semanticColorsForPattern(dark = false, pattern = SuiteUiPattern.ROYAL_CAMPUS)
        assertNotEquals(aurora.solidSubtleSurface, clean.solidSubtleSurface)
        assertNotEquals(aurora.solidBorder, clean.solidBorder)
        assertNotEquals(clean.solidBorder, royal.solidBorder)
        assertNotEquals(clean.solidSurface, royal.solidSurface)
        assertNotEquals(
            radiiForPattern(SuiteUiPattern.AURORA_GLASS).lg,
            radiiForPattern(SuiteUiPattern.CLEAN_PAPER).lg
        )
    }

    @Test
    fun `SuiteTargetAudience ALL circular and unified inbox desk channels persist cleanly`() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val prefs = OfflinePrefsStore(context)
        val orgId = "org_inbox_round2"

        val circular = SuiteStudyResource(
            id = "notice_all_1",
            kind = SuiteStudyResourceKind.POLL,
            title = "Urgent Campus & Bus Advisory",
            subjectOrRoute = "All Parents & Drivers",
            targetAudience = SuiteTargetAudience.ALL,
            body = "Confirm updated winter morning pickup timing.",
            quizOptions = listOf("Acknowledged", "Need Assistance"),
            correctOptionIdx = -1,
            createdByName = "Principal",
            createdAtMs = 1798360000000L
        )
        prefs.saveStudyResources(orgId, listOf(circular))
        val loadedResources = prefs.loadStudyResources(orgId)
        assertEquals(1, loadedResources.size)
        assertEquals(SuiteTargetAudience.ALL, loadedResources.first().targetAudience)
        assertEquals(SuiteTargetAudience.ALL, SuiteTargetAudience.fromWire("ALL"))

        val parentPost = SuiteCommunityPost(
            id = "pd_1",
            channel = SuiteCommunityChannel.PARENT_DESK,
            groupTag = "Academic Feedback",
            authorName = "Class 6A Parent",
            authorRole = "Parent",
            message = "[Academic Feedback | 5★] Teachers explain concepts very clearly.",
            likesCount = 1,
            isCrossSchool = false,
            createdAtLabel = "Just now"
        )
        val driverAlert = SuiteCommunityPost(
            id = "td_1",
            channel = SuiteCommunityChannel.TRANSPORT_DISPATCH,
            groupTag = "Route 3",
            authorName = "Driver 104",
            authorRole = "Driver",
            message = "Stop #2 traffic holding 10 mins.",
            likesCount = 0,
            isCrossSchool = false,
            createdAtLabel = "Just now"
        )
        prefs.saveCommunityPosts(orgId, listOf(parentPost, driverAlert))
        val deskItems = prefs.loadCommunityPosts(orgId).filter {
            it.channel == SuiteCommunityChannel.PARENT_DESK || it.channel == SuiteCommunityChannel.TRANSPORT_DISPATCH
        }.asReversed()
        assertEquals(2, deskItems.size)
        assertEquals("td_1", deskItems.first().id)
        assertEquals("pd_1", deskItems.last().id)
    }

    @Test
    fun `AppearancePrefsStore preserves UI pattern across cold restart and Audio or LiveClass room URIs stay rule-safe`() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val firstStore = com.example.ui.theme.AppearancePrefsStore(context)
        firstStore.setUiPattern(SuiteUiPattern.ROYAL_CAMPUS)

        val coldRestartStore = com.example.ui.theme.AppearancePrefsStore(context)
        assertEquals(SuiteUiPattern.ROYAL_CAMPUS, coldRestartStore.settings.value.uiPattern)

        val (_, code, firestoreSafeUrl) = VideoCallRoomPlanner.buildTypedRoom(
            orgCode = "APEX01",
            mode = com.example.domain.SuiteCallMode.AUDIO_CALL,
            rawTopic = "Morning Doubt Line"
        )
        assertTrue(code.isNotBlank())
        assertTrue(firestoreSafeUrl.matches(Regex("^https://meet\\.jit\\.si/[A-Za-z0-9_\\-]+$")))
        val launchUri = VideoCallRoomPlanner.resolveLaunchUri(firestoreSafeUrl, "[Audio Call] Morning Doubt Line")
        assertTrue(launchUri.contains("startWithVideoMuted=true"))

        val (_, _, feeBody) = VideoCallRoomPlanner.buildFeeReminderCircularDraft("Apex Public", 12500, 5, "apex@upi")
        assertTrue(feeBody.contains("12500"))
        assertTrue(feeBody.contains("apex@upi"))
    }
}
