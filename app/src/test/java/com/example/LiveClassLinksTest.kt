package com.example

import com.example.data.cloud.LaunchSuiteFeatureFlags
import com.example.data.cloud.LaunchSuiteFlagValues
import com.example.domain.OnlineClassLinkHelper
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveClassLinksTest {

    @After
    fun tearDown() {
        LaunchSuiteFeatureFlags.resetForTest()
    }

    @Test
    fun `OnlineClassLinkHelper accepts only valid https URLs and rejects insecure or blank links`() {
        assertNull(OnlineClassLinkHelper.sanitizeMeetingUrl(""))
        assertNull(OnlineClassLinkHelper.sanitizeMeetingUrl("   "))
        assertNull(OnlineClassLinkHelper.sanitizeMeetingUrl("http://meet.google.com/abc-defg-hij"))
        assertNull(OnlineClassLinkHelper.sanitizeMeetingUrl("javascript:alert(1)"))
        assertNull(OnlineClassLinkHelper.sanitizeMeetingUrl("ftp://example.com/room"))
        assertNull(OnlineClassLinkHelper.sanitizeMeetingUrl("https://meet.google.com/with space"))
        assertNull(OnlineClassLinkHelper.sanitizeMeetingUrl("https://" + "a".repeat(240) + ".com"))

        assertEquals(
            "https://meet.google.com/abc-defg-hij",
            OnlineClassLinkHelper.sanitizeMeetingUrl("  https://meet.google.com/abc-defg-hij  ")
        )
        assertEquals(
            "https://zoom.us/j/123456789?pwd=xyz",
            OnlineClassLinkHelper.sanitizeMeetingUrl("HTTPS://zoom.us/j/123456789?pwd=xyz")
        )
    }

    @Test
    fun `OnlineClassLinkHelper merges extracts and strips meeting lines without corrupting note`() {
        val merged = OnlineClassLinkHelper.mergeNoteAndMeetingUrl(
            baseNote = "Bring geometry box tomorrow",
            rawMeetingUrl = "https://meet.google.com/xyz-abcd-pqr"
        )
        assertEquals("https://meet.google.com/xyz-abcd-pqr", OnlineClassLinkHelper.extractMeetingUrl(merged))
        assertEquals("Bring geometry box tomorrow", OnlineClassLinkHelper.stripMeetingLine(merged))

        val strippedInvalid = OnlineClassLinkHelper.mergeNoteAndMeetingUrl(
            baseNote = "Bring textbook",
            rawMeetingUrl = "http://insecure.example.com"
        )
        assertEquals("Bring textbook", strippedInvalid)
        assertNull(OnlineClassLinkHelper.extractMeetingUrl(strippedInvalid))
    }

    @Test
    fun `live_class_links_enabled Remote Config flag defaults false and supports OFF and ON switching`() {
        LaunchSuiteFeatureFlags.resetForTest()
        assertFalse(LaunchSuiteFeatureFlags.isLiveClassLinksEnabled())
        LaunchSuiteFeatureFlags.setForTest(LaunchSuiteFlagValues(liveClassLinksEnabled = true))
        assertTrue(LaunchSuiteFeatureFlags.isLiveClassLinksEnabled())
        LaunchSuiteFeatureFlags.resetForTest()
        assertFalse(LaunchSuiteFeatureFlags.isLiveClassLinksEnabled())
    }
}
