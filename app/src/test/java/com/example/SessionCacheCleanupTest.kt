package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.SchoolEntity
import com.example.data.cloud.OfflinePrefsStore
import com.example.domain.LocalPendingMarkEdit
import com.example.domain.OrgPlanDocument
import com.example.domain.OrgSubscription
import com.example.domain.OrgSubscriptionStatus
import com.example.domain.SchoolPlanState
import com.example.domain.SchoolPlanTier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SessionCacheCleanupTest {

    private lateinit var context: Context

    @Before
    fun setUp() = runBlocking(Dispatchers.IO) {
        AppDatabase.resetInstanceForTests()
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("school_report_offline_sync_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        Unit
    }

    @After
    fun tearDown() = runBlocking(Dispatchers.IO) {
        context.getSharedPreferences("school_report_offline_sync_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        AppDatabase.clearAllTablesIfDatabaseExists(context)
        AppDatabase.resetInstanceForTests()
        Unit
    }

    @Test
    fun `clearAllTablesIfDatabaseExists wipes seeded Room rows cleanly when DB exists`() = runBlocking(Dispatchers.IO) {
        val db = AppDatabase.getInstance(context)
        db.reportCardDao().insertSchool(SchoolEntity(name = "Demo Academy"))
        assertTrue(context.getDatabasePath(AppDatabase.DB_NAME).exists())
        assertEquals(1, db.reportCardDao().getAllSchools().size)

        val cleared = AppDatabase.clearAllTablesIfDatabaseExists(context)
        assertTrue(cleared)
        assertTrue(db.reportCardDao().getAllSchools().isEmpty())
    }

    @Test
    fun `clearOrgTransientCaches removes org subscription and plan cache while preserving unrelated orgs`() {
        val prefs = OfflinePrefsStore(context)
        prefs.setLastSelectedOrgId("uid_1", "org_a")
        prefs.setLastActiveOrgIdAnyUser("org_a")
        prefs.setCachedOrgSubscription(
            "org_a",
            OrgSubscription(
                status = OrgSubscriptionStatus.ACTIVE,
                plan = "vikas",
                expiresAtMs = 9_999_999_999_999L
            )
        )
        prefs.setCachedOrgPlanDocument(
            "org_a",
            OrgPlanDocument(
                planId = SchoolPlanTier.VIKAS.id,
                state = SchoolPlanState.ACTIVE_PAID,
                activeChildCount = 120
            )
        )
        prefs.setCachedOrgSubscription(
            "org_b",
            OrgSubscription(status = OrgSubscriptionStatus.ACTIVE, plan = "unnati")
        )
        prefs.upsertPendingMarkEdit(
            "uid_1",
            LocalPendingMarkEdit(
                orgId = "org_a",
                schoolDocId = "sch_1",
                markDocId = "m_1",
                studentDocId = "st_1",
                studentName = "Aarav",
                className = "1st",
                subjectName = "Math",
                componentKey = "T1_UT",
                localValue = "25",
                clientEditedAtMs = 1_000L
            )
        )

        prefs.clearOrgTransientCaches(uid = "uid_1", orgId = "org_a", clearPendingEdits = false)

        assertNull(prefs.getLastSelectedOrgId("uid_1"))
        assertNull(prefs.getLastActiveOrgIdAnyUser())
        assertFalse(prefs.hasCachedOrgSubscription("org_a"))
        assertNull(prefs.getCachedOrgPlanDocument("org_a"))
        assertTrue(prefs.hasCachedOrgSubscription("org_b"))
        // Pending edits are preserved across voluntary org switch
        assertEquals(1, prefs.loadPendingMarkEdits("uid_1", "org_a", "sch_1").size)

        // Revoked / forced exit wipes pending edits too
        prefs.clearOrgTransientCaches(uid = "uid_1", orgId = "org_a", clearPendingEdits = true)
        assertTrue(prefs.loadPendingMarkEdits("uid_1", "org_a", "sch_1").isEmpty())
    }
}
