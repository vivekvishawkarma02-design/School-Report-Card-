package com.example

import com.example.ui.CampusStatusStory
import com.example.ui.ConferenceLaunchOptions
import com.example.ui.MessageReceiptState
import com.example.ui.STORY_TTL_MS
import com.example.ui.buildConferenceLaunchUrl
import com.example.ui.buildFormattedMeetingInvite
import com.example.ui.buildRoomUrlFromCode
import com.example.ui.filterActiveCampusStories
import com.example.ui.normalizeMeetingCode
import com.example.ui.resolveMessageReceipt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MeetingRoomControlsTest {

    @Test
    fun normalizeMeetingCodeStripsUrlAndInvalidChars() {
        assertEquals("CAMPUS_Maths_1234", normalizeMeetingCode("https://meet.jit.si/StudySuite_CAMPUS_Maths_1234#config.startAudioOnly=true"))
        assertEquals("Class10-Room", normalizeMeetingCode("  Class 10-Room!! "))
        assertNull(buildRoomUrlFromCode("ab"))
        assertEquals(
            "CAMPUS_PTM_99" to "https://meet.jit.si/StudySuite_CAMPUS_PTM_99",
            buildRoomUrlFromCode("CAMPUS_PTM_99")
        )
    }

    @Test
    fun launchUrlIncludesRequestedConferenceFlagsAndDisplayName() {
        val url = buildConferenceLaunchUrl(
            baseUrl = "https://meet.jit.si/StudySuite_CAMPUS_01",
            options = ConferenceLaunchOptions(
                displayName = "Anita Sharma",
                startMicMuted = true,
                startVideoMuted = false,
                waitingLobbyOn = false,
                audioOnlyLowData = true,
                disableAppPrompt = true
            )
        )
        assertTrue(url.contains("config.startWithAudioMuted=true"))
        assertTrue(url.contains("config.startWithVideoMuted=true"))
        assertTrue(url.contains("config.startAudioOnly=true"))
        assertTrue(url.contains("config.prejoinPageEnabled=false"))
        assertTrue(url.contains("config.disableDeepLinking=true"))
        assertTrue(url.contains("userInfo.displayName=%22Anita%20Sharma%22"))
        // Existing fragment stays untouched
        assertEquals(url, buildConferenceLaunchUrl(url, ConferenceLaunchOptions(startMicMuted = false)))
    }

    @Test
    fun formattedInviteContainsCodePasscodeHostAndSchedule() {
        val invite = buildFormattedMeetingInvite(
            topic = "[Live Class] Maths Ch 3",
            roomCode = "CAMPUS_Maths_42",
            joinUrl = "https://meet.jit.si/StudySuite_CAMPUS_Maths_42",
            hostName = "R. Verma",
            passcode = "2027",
            scheduleNote = "Mon 10:00 AM",
            durationMinutes = 45,
            isHindi = false
        )
        assertTrue(invite.contains("[Live Class] Maths Ch 3"))
        assertTrue(invite.contains("Meeting Code: CAMPUS_Maths_42"))
        assertTrue(invite.contains("Passcode: 2027"))
        assertTrue(invite.contains("Host: R. Verma"))
        assertTrue(invite.contains("Schedule: Mon 10:00 AM (45 min)"))
        assertTrue(invite.endsWith("https://meet.jit.si/StudySuite_CAMPUS_Maths_42"))
        assertFalse(invite.contains("Zoom", ignoreCase = true))
    }

    @Test
    fun deliveryReceiptsReflectSyncAndEngagementHonestly() {
        val pending = resolveMessageReceipt(isSyncedToCloud = false, likesCount = 0, reactionCount = 0)
        assertEquals(MessageReceiptState.PENDING_LOCAL, pending.state)
        assertEquals(0, pending.seenCount)

        val delivered = resolveMessageReceipt(isSyncedToCloud = true, likesCount = 0, reactionCount = 0)
        assertEquals(MessageReceiptState.DELIVERED_CLOUD, delivered.state)
        assertEquals(0, delivered.seenCount)

        val acknowledged = resolveMessageReceipt(isSyncedToCloud = true, likesCount = 2, reactionCount = 3)
        assertEquals(MessageReceiptState.ACKNOWLEDGED, acknowledged.state)
        assertEquals(5, acknowledged.seenCount)
    }

    @Test
    fun activeCampusStoriesExpireAfter24Hours() {
        val now = 2_000_000_000L
        val stories = listOf(
            CampusStatusStory("fresh", "u1", "Principal", "", "Assembly at 8:30 AM", now - 60_000L, 4),
            CampusStatusStory("old", "u2", "Teacher", "", "Yesterday update", now - STORY_TTL_MS - 1_000L, 9),
            CampusStatusStory("blank", "u3", "Staff", "", "   ", now - 10_000L, 0)
        )
        val active = filterActiveCampusStories(stories, now)
        assertEquals(listOf("fresh"), active.map { it.id })
    }
}
