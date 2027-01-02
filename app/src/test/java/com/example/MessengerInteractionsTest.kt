package com.example

import com.example.ui.FORWARDED_PREFIX
import com.example.ui.MESSENGER_EMOJI_PACKS
import com.example.ui.formatForwardedMessageBody
import com.example.ui.parseQuotedMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MessengerInteractionsTest {

    @Test
    fun parsePlainMessageKeepsBodyUnchanged() {
        val parsed = parseQuotedMessage("Homework due tomorrow")
        assertNull(parsed.quoteHeader)
        assertFalse(parsed.forwarded)
        assertEquals("Homework due tomorrow", parsed.body)
    }

    @Test
    fun parseQuotedReplyExtractsHeaderAndBody() {
        val parsed = parseQuotedMessage("[@Anita: Bring lab coat]\nNoted, thanks!")
        assertEquals("@Anita: Bring lab coat", parsed.quoteHeader)
        assertFalse(parsed.forwarded)
        assertEquals("Noted, thanks!", parsed.body)
    }

    @Test
    fun parseForwardedAndQuotedMessageExtractsBothFlags() {
        val forwardedBody = formatForwardedMessageBody("[@Principal: Holiday Friday]\nConfirmed")
        assertTrue(forwardedBody.startsWith(FORWARDED_PREFIX))
        val parsed = parseQuotedMessage(forwardedBody)
        assertTrue(parsed.forwarded)
        assertEquals("@Principal: Holiday Friday", parsed.quoteHeader)
        assertEquals("Confirmed", parsed.body)
        // Double-formatting is idempotent
        assertEquals(forwardedBody, formatForwardedMessageBody(forwardedBody))
    }

    @Test
    fun emojiPacksHaveFourNonEmptyUniqueCategories() {
        assertEquals(4, MESSENGER_EMOJI_PACKS.size)
        val ids = MESSENGER_EMOJI_PACKS.map { it.id }.toSet()
        assertEquals(4, ids.size)
        MESSENGER_EMOJI_PACKS.forEach { pack ->
            assertTrue("Pack ${pack.id} must have >= 8 icons", pack.emojis.size >= 8)
            assertTrue(pack.emojis.all { it.isNotBlank() })
            assertTrue(pack.labelEn.isNotBlank())
            assertTrue(pack.labelHi.isNotBlank())
        }
    }
}
