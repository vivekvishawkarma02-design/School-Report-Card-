package com.example

import androidx.test.core.app.ApplicationProvider
import com.example.data.cloud.AcademicDepthFlagValues
import com.example.data.cloud.AcademicDepthFlags
import com.example.data.cloud.OfflinePrefsStore
import com.example.domain.ExamPublishLockEngine
import com.example.domain.ExamType
import com.example.domain.MarkComponent
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AcademicExamLockD5BTest {

    @After
    fun tearDown() {
        AcademicDepthFlags.resetForTest()
    }

    @Test
    fun `exam_publish_lock_enabled defaults true and can be toggled off`() {
        AcademicDepthFlags.resetForTest()
        assertTrue(AcademicDepthFlags.isExamPublishLockEnabled())
        AcademicDepthFlags.setForTest(AcademicDepthFlagValues(examPublishLockEnabled = false))
        assertFalse(AcademicDepthFlags.isExamPublishLockEnabled())
        AcademicDepthFlags.resetForTest()
    }

    @Test
    fun `locking exam blocks component edits and unlock requires Owner plus non-blank reason with audit timestamp`() {
        AcademicDepthFlags.setForTest(AcademicDepthFlagValues(examPublishLockEnabled = true))
        val prefs = OfflinePrefsStore(ApplicationProvider.getApplicationContext())

        // Teacher cannot lock
        val teacherLock = ExamPublishLockEngine.lockScope(
            existingLocks = emptyList(),
            isOwnerOrAdmin = false,
            examType = ExamType.HALF_YEARLY,
            className = "5th",
            section = "A",
            actorUid = "teacher_1",
            actorName = "Teacher"
        )
        assertFalse(teacherLock.allowed)

        // Owner locks 5th-A Half-Yearly
        val ownerLock = ExamPublishLockEngine.lockScope(
            existingLocks = emptyList(),
            isOwnerOrAdmin = true,
            examType = ExamType.HALF_YEARLY,
            className = "5th",
            section = "A",
            actorUid = "owner_1",
            actorName = "Principal",
            note = "Final published",
            nowMs = 1_700_000_000_000L
        )
        assertTrue(ownerLock.allowed)
        prefs.saveExamPublishLocks("org_1", "sch_1", "2026-27", ownerLock.updatedLocks)
        ownerLock.auditEntry?.let { prefs.appendExamUnlockAuditEntry("org_1", "sch_1", "2026-27", it) }

        val loadedLocks = prefs.loadExamPublishLocks("org_1", "sch_1", "2026-27")
        assertTrue(ExamPublishLockEngine.isComponentLocked(loadedLocks, MarkComponent.T1_EXAM.key, "5th", "A"))
        assertTrue(ExamPublishLockEngine.isComponentLocked(loadedLocks, MarkComponent.T1_UT.key, "5th", "A"))
        assertFalse(ExamPublishLockEngine.isComponentLocked(loadedLocks, MarkComponent.T2_EXAM.key, "5th", "A"))
        assertFalse(ExamPublishLockEngine.isComponentLocked(loadedLocks, MarkComponent.T1_EXAM.key, "6th", "A"))

        // Teacher cannot unlock even with reason
        val teacherUnlock = ExamPublishLockEngine.unlockScope(
            existingLocks = loadedLocks,
            isOwnerOrAdmin = false,
            examType = ExamType.HALF_YEARLY,
            className = "5th",
            section = "A",
            reason = "Recount requested",
            actorUid = "teacher_1",
            actorName = "Teacher"
        )
        assertFalse(teacherUnlock.allowed)

        // Owner cannot unlock with blank reason
        val blankUnlock = ExamPublishLockEngine.unlockScope(
            existingLocks = loadedLocks,
            isOwnerOrAdmin = true,
            examType = ExamType.HALF_YEARLY,
            className = "5th",
            section = "A",
            reason = "   ",
            actorUid = "owner_1",
            actorName = "Principal"
        )
        assertFalse(blankUnlock.allowed)

        // Owner unlocks with valid reason -> clears lock + logs timestamped audit entry
        val validUnlock = ExamPublishLockEngine.unlockScope(
            existingLocks = loadedLocks,
            isOwnerOrAdmin = true,
            examType = ExamType.HALF_YEARLY,
            className = "5th",
            section = "A",
            reason = "Moderation correction for Roll 4",
            actorUid = "owner_1",
            actorName = "Principal",
            nowMs = 1_700_000_060_000L
        )
        assertTrue(validUnlock.allowed)
        prefs.saveExamPublishLocks("org_1", "sch_1", "2026-27", validUnlock.updatedLocks)
        assertNotNull(validUnlock.auditEntry)
        validUnlock.auditEntry?.let { prefs.appendExamUnlockAuditEntry("org_1", "sch_1", "2026-27", it) }

        assertFalse(
            ExamPublishLockEngine.isComponentLocked(
                prefs.loadExamPublishLocks("org_1", "sch_1", "2026-27"),
                MarkComponent.T1_EXAM.key,
                "5th",
                "A"
            )
        )
        val audit = prefs.loadExamUnlockAuditLog("org_1", "sch_1", "2026-27")
        assertEquals(2, audit.size)
        assertEquals(ExamPublishLockEngine.ACTION_UNLOCKED, audit.first().action)
        assertEquals("Moderation correction for Roll 4", audit.first().reason)
        assertEquals(1_700_000_060_000L, audit.first().timestampMs)
    }
}
