package com.example

import com.example.data.ByopFeeCallAdapter
import com.example.domain.AiCallingProvider
import com.example.domain.FeeCallAdapter
import com.example.domain.FeeCallBridge
import com.example.domain.FeeCallConsent
import com.example.domain.FeeCallResult
import com.example.domain.FeeReminder
import com.example.voice.StaffIntent
import com.example.voice.StaffPromptRouter
import com.example.voice.appendDictation
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Round15AssistantAndCallTest {
    private val draft = FeeReminder("Oak School", "Asha", 1250, "2027-02-28", "98765 43210", false)

    @Test fun staffQueriesUseExistingSummariesAndWorkflowHelp() {
        assertEquals(StaffIntent.ATTENDANCE, StaffPromptRouter.classify("आज की उपस्थिति"))
        assertEquals(StaffIntent.FEES, StaffPromptRouter.classify("বকেয়া"))
        assertEquals(StaffIntent.FEES, StaffPromptRouter.classify("Fee report"))
        assertEquals(StaffIntent.WORKFLOW, StaffPromptRouter.classify("How to open a module?"))
        assertEquals(StaffIntent.EXISTING, StaffPromptRouter.classify("Video call"))
        assertEquals("Good effort today", appendDictation("Good effort ", " today "))
    }

    @Test fun manualPromptConfirmsGuardianBeforeDiscussingFeesInBothLanguages() {
        for (hi in listOf(false, true)) {
            val message = draft.copy(hindi = hi).manualScript()
            listOf("Oak School", "Asha", "₹1250").forEach { assertTrue(it in message) }
            if (!hi) assertTrue("28 February 2027" in message)
            assertTrue(message.indexOf('?') in 1 until message.indexOf("₹1250"))
            assertTrue(message.startsWith(if (hi) "नमस्ते" else "Hello"))
            assertFalse(draft.phone in message)
        }
    }

    @Test fun dialOnlyConfirmedMobileAndValidDetails() {
        assertNull(FeeCallBridge.dialTarget(draft, false))
        assertEquals("+919876543210", FeeCallBridge.dialTarget(draft, true))
        for (bad in listOf("123", "*123#", "9876543210,1", "tel:9876543210", "9876543210;12")) {
            assertNull(FeeCallBridge.dialTarget(draft.copy(phone = bad), true))
        }
        assertNull(FeeCallBridge.dialTarget(draft.copy(dueDate = "2027-02-29"), true))
        assertNull(FeeCallBridge.dialTarget(draft.copy(dueInr = 0), true))
    }

    @Test fun cloudRequiresTwoConsentsAnExplicitRequestAndQuota() = runBlocking {
        var requests = 0
        val gateway = object : FeeCallAdapter {
            override suspend fun request(reminder: FeeReminder, maxSeconds: Int): Boolean {
                requests++
                return maxSeconds == 90
            }
        }
        val yes = FeeCallConsent(true, true, true)
        suspend fun send(consent: FeeCallConsent = yes, left: Int = 1, seconds: Int = 90) =
            FeeCallBridge.submit(draft, consent, left, seconds, gateway)
        assertEquals(FeeCallResult.PREVIEW, send(yes.copy(live = false)))
        assertEquals(FeeCallResult.BLOCKED, send(yes.copy(guardian = false)))
        assertEquals(FeeCallResult.BLOCKED, send(yes.copy(traiDlt = false)))
        assertEquals(FeeCallResult.BLOCKED, send(left = 0))
        assertEquals(FeeCallResult.BLOCKED, send(seconds = 121))
        assertEquals(FeeCallResult.BLOCKED, send(seconds = 59))
        assertEquals(FeeCallResult.BLOCKED, FeeCallBridge.submit(draft, yes, 1, 90, null))
        assertEquals(0, requests)
        assertEquals(FeeCallResult.ACCEPTED, send())
        assertEquals(FeeCallResult.UNCONFIRMED, send(seconds = 60))
        assertEquals(2, requests)
    }

    @Test fun incompleteProvidersCannotStartLiveCalls() {
        val key = java.util.UUID.randomUUID().toString()
        val caller = requireNotNull(draft.recipient)
        assertFalse(ByopFeeCallAdapter(AiCallingProvider.BOLNA, "", "agent", caller).configured)
        assertFalse(ByopFeeCallAdapter(AiCallingProvider.SARVAM_AI, key, "app", caller).configured)
        assertFalse(ByopFeeCallAdapter(AiCallingProvider.EXOTEL_BYO, key, "flow", caller, "account").configured)
        assertFalse(ByopFeeCallAdapter(AiCallingProvider.VAPI, key, "agent", caller).configured)
        assertTrue(ByopFeeCallAdapter(AiCallingProvider.BOLNA, key, "agent", caller).configured)
        assertTrue(ByopFeeCallAdapter(AiCallingProvider.SARVAM_AI, key, "app", caller,
            "org", "workspace", "connection", 1).configured)
        assertTrue(ByopFeeCallAdapter(AiCallingProvider.EXOTEL_BYO, "$key:$key", "flow", caller, "account").configured)
    }

    @Test fun ambiguousResponseIsNotRetried() = runBlocking {
        var attempts = 0
        val timedOut = object : FeeCallAdapter {
            override suspend fun request(reminder: FeeReminder, maxSeconds: Int): Boolean {
                attempts++
                throw java.net.SocketTimeoutException()
            }
        }
        val result = FeeCallBridge.submit(draft, FeeCallConsent(true, true, true), 1, 60, timedOut)
        assertEquals(FeeCallResult.UNCONFIRMED, result)
        assertEquals(1, attempts)
    }
}
