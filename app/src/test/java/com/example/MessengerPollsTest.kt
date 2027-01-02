package com.example

import com.example.ui.DAY_MS
import com.example.ui.filterMessagesByWindow
import com.example.ui.formatChatPollMessage
import com.example.ui.parseChatPollMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class MessengerPollsTest {

    @Test
    fun pollFormatAndParseRoundTripCleanly() {
        val raw = formatChatPollMessage(
            question = "PTM timing preference?",
            rawOptions = listOf("9:00 AM", "11:00 AM", "9:00 AM", "   ", "2:00 PM")
        )
        assertNotNull(raw)
        val parsed = parseChatPollMessage(raw.orEmpty())
        assertNotNull(parsed)
        assertEquals("PTM timing preference?", parsed?.question)
        assertEquals(listOf("9:00 AM", "11:00 AM", "2:00 PM"), parsed?.options)
    }

    @Test
    fun pollRejectsTooFewOptionsOrOrdinaryMessages() {
        assertNull(formatChatPollMessage("Hi", listOf("Yes", "No")))
        assertNull(formatChatPollMessage("School picnic?", listOf("Yes", "  ")))
        assertNull(parseChatPollMessage("Regular announcement without poll header"))
    }

    @Test
    fun timeWindowFilters24hAnd7dAccurately() {
        val now = 10L * DAY_MS
        val stamps = listOf(now - 3_600_000L, now - 3L * DAY_MS, now - 10L * DAY_MS)
        assertEquals(listOf(0, 1, 2), filterMessagesByWindow(stamps, 0, now))
        assertEquals(listOf(0), filterMessagesByWindow(stamps, 24, now))
        assertEquals(listOf(0, 1), filterMessagesByWindow(stamps, 168, now))
    }
}
