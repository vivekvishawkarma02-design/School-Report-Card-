package com.example

import com.example.data.ReportCardDao
import com.example.data.ReportCardRepository
import com.example.domain.AccessLevel
import com.example.domain.AppModule
import com.example.domain.LegalConfig
import com.example.domain.MemberAccessProfile
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OrgAccessEvaluator
import com.example.domain.OrgRole
import com.example.domain.PrivacyNoticeTemplateRenderer
import com.example.domain.RemarksGateAccessEvaluator
import com.example.domain.SchoolPrivacyProfile
import com.example.domain.SchoolRetentionSettings
import com.example.domain.TeacherAccessScope
import com.example.domain.TeacherWorkloadAccessEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class TaskD1ReleaseBlockersTest {

    @Test
    fun legalConfig_containsZeroPlaceholderDomainAndValidatesHttpsUrls() {
        assertFalse(LegalConfig.PRIVACY_POLICY_URL.contains("[YOUR_"))
        assertFalse(LegalConfig.DELETE_ACCOUNT_URL.contains("[YOUR_"))
        assertFalse(LegalConfig.SUPPORT_URL.contains("[YOUR_"))

        assertFalse(LegalConfig.isConfiguredUrl(""))
        assertFalse(LegalConfig.isConfiguredUrl("https://[YOUR_HOST_DOMAIN]/privacy.html"))
        assertFalse(LegalConfig.isConfiguredUrl("http://school.example.org/privacy.html"))
        assertTrue(LegalConfig.isConfiguredUrl("https://school.example.org/privacy.html"))
    }

    @Test
    fun privacyNotice_omitsBlankPolicyUrlCleanlyWhenUnconfigured() {
        val sections = PrivacyNoticeTemplateRenderer.buildSections(
            profile = SchoolPrivacyProfile(dataControllerName = "Demo Public School"),
            schoolDisplayName = "Demo Public School",
            retentionSettings = SchoolRetentionSettings(),
            isHindi = false
        )
        val grievance = sections.last().body
        assertFalse(grievance.contains("[YOUR_"))
        assertFalse(grievance.contains("reference:  ("))
        assertTrue(grievance.contains(LegalConfig.CONTACT_EMAIL_PLACEHOLDER))
    }

    @Test
    fun reportCardRepository_isStrictlyLazyWhenConstructedWithProvider() {
        var providerCalls = 0
        val dummyDao = Proxy.newProxyInstance(
            ReportCardDao::class.java.classLoader,
            arrayOf(ReportCardDao::class.java)
        ) { _, _, _ -> null } as ReportCardDao

        val repo = ReportCardRepository(
            daoProvider = {
                providerCalls++
                dummyDao
            },
            hasLocalDatabaseProvider = { false }
        )

        assertFalse(repo.hasLocalDatabaseFile())
        assertEquals(0, providerCalls)
    }

    @Test
    fun pm3_teacherCannotBypassClassTeacherScopeForRemarksOrPtmEvenWithEditModuleFlag() {
        val teacherWithEditFlag = MemberAccessProfile(
            uid = "t_1",
            role = OrgRole.TEACHER,
            status = MemberStatus.ACTIVE,
            allSchools = false,
            allowedSchoolIds = listOf("sch_1"),
            permissions = MemberPermissions.presetFor(OrgRole.TEACHER).withModule(AppModule.STUDENT_REMARKS, AccessLevel.EDIT)
        )
        val scope = TeacherAccessScope(
            uid = "t_1",
            classTeacherSections = listOf("sch_1|6th|A")
        )

        assertTrue(RemarksGateAccessEvaluator.canEditStudentRemarksForClass(teacherWithEditFlag, scope, "sch_1", "6th", "A"))
        assertFalse(RemarksGateAccessEvaluator.canEditStudentRemarksForClass(teacherWithEditFlag, scope, "sch_1", "7th", "B"))
        assertTrue(RemarksGateAccessEvaluator.canEditParentMeeting(teacherWithEditFlag, scope, "sch_1", "6th", "A"))
        assertFalse(RemarksGateAccessEvaluator.canEditParentMeeting(teacherWithEditFlag, scope, "sch_1", "7th", "B"))
        assertFalse(RemarksGateAccessEvaluator.canEditParentMeeting(teacherWithEditFlag, scope, "sch_1", "ALL", "A"))
    }

    @Test
    fun uc7_teacherWorkloadEvaluatorDoesNotRemoveAllSchoolsGuardForMarks() {
        val teacher = MemberAccessProfile(
            uid = "t_2",
            role = OrgRole.TEACHER,
            status = MemberStatus.ACTIVE,
            allSchools = false,
            allowedSchoolIds = listOf("sch_1"),
            permissions = MemberPermissions.presetFor(OrgRole.TEACHER)
        )
        assertFalse(
            TeacherWorkloadAccessEvaluator.canEditMarks(
                member = teacher,
                teacherScope = null,
                schoolDocId = "sch_1",
                className = "6th",
                section = "A",
                subjectName = "Math",
                openExamKeys = emptyList()
            )
        )
        assertTrue(OrgAccessEvaluator.isActive(teacher))
    }
}
