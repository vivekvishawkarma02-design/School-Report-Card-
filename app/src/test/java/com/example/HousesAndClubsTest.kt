package com.example

import androidx.test.core.app.ApplicationProvider
import com.example.data.cloud.LaunchSuiteFeatureFlags
import com.example.data.cloud.LaunchSuiteFlagValues
import com.example.data.cloud.OfflinePrefsStore
import com.example.domain.SchoolClubOption
import com.example.domain.SchoolHouseOption
import com.example.domain.StudentGroupingRecord
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HousesAndClubsTest {

    @After
    fun tearDown() {
        LaunchSuiteFeatureFlags.resetForTest()
    }

    @Test
    fun `houses_clubs_enabled Remote Config flag defaults false and switches cleanly`() {
        LaunchSuiteFeatureFlags.resetForTest()
        assertFalse(LaunchSuiteFeatureFlags.isHousesClubsEnabled())
        LaunchSuiteFeatureFlags.setForTest(LaunchSuiteFlagValues(housesClubsEnabled = true))
        assertTrue(LaunchSuiteFeatureFlags.isHousesClubsEnabled())
        LaunchSuiteFeatureFlags.resetForTest()
        assertFalse(LaunchSuiteFeatureFlags.isHousesClubsEnabled())
    }

    @Test
    fun `SchoolHouseOption and SchoolClubOption resolve IDs safely`() {
        assertEquals(SchoolHouseOption.RED, SchoolHouseOption.fromId("RED"))
        assertEquals(SchoolHouseOption.NONE, SchoolHouseOption.fromId("unknown"))
        assertEquals(SchoolClubOption.CODING, SchoolClubOption.fromId("coding"))
        assertNull(SchoolClubOption.fromId("missing"))
    }

    @Test
    fun `OfflinePrefsStore isolates student Houses and Clubs by org and school`() {
        val prefs = OfflinePrefsStore(ApplicationProvider.getApplicationContext())
        prefs.saveStudentGrouping(
            orgId = "org_a",
            schoolDocId = "sch_1",
            record = StudentGroupingRecord(
                studentKey = "stu_10",
                houseId = SchoolHouseOption.BLUE.id,
                clubIds = listOf(SchoolClubOption.SCIENCE.id, SchoolClubOption.CODING.id)
            )
        )

        val loaded = prefs.loadStudentGroupings("org_a", "sch_1")["stu_10"]
        assertEquals(SchoolHouseOption.BLUE.id, loaded?.houseId)
        assertEquals(listOf("science", "coding"), loaded?.clubIds)
        assertTrue(prefs.loadStudentGroupings("org_b", "sch_1").isEmpty())
    }
}
