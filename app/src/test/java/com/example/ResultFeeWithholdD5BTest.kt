package com.example

import androidx.test.core.app.ApplicationProvider
import com.example.data.cloud.AcademicDepthFlagValues
import com.example.data.cloud.AcademicDepthFlags
import com.example.data.cloud.AcademicDepthPrefsStore
import com.example.domain.ResultFeeWithholdEngine
import com.example.domain.ResultFeeWithholdPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ResultFeeWithholdD5BTest {

    @After
    fun tearDown() {
        AcademicDepthFlags.resetForTest()
    }

    @Test
    fun `flag off never withholds result regardless of due balance`() {
        AcademicDepthFlags.setForTest(AcademicDepthFlagValues(resultFeeWithholdEnabled = false))
        val policy = ResultFeeWithholdPolicy(enabled = true, minDueThresholdRs = 0)
        val decision = ResultFeeWithholdEngine.evaluate(
            featureFlagEnabled = AcademicDepthFlags.isResultFeeWithholdEnabled(),
            policy = policy,
            totalRemainingDueRs = 2500,
            isOwnerOrAdmin = false
        )
        assertFalse(decision.isWithheld)
    }

    @Test
    fun `policy holds result above threshold and clears cleanly once dues fall at or below threshold`() {
        AcademicDepthFlags.setForTest(AcademicDepthFlagValues(resultFeeWithholdEnabled = true))
        val prefs = AcademicDepthPrefsStore(ApplicationProvider.getApplicationContext())
        val savedPolicy = ResultFeeWithholdPolicy(
            enabled = true,
            minDueThresholdRs = 500,
            holdMessageEn = "Please settle Tuition Fee dues first.",
            holdMessageHi = "कृपया पहले बकाया शिक्षण शुल्क जमा करें।"
        )
        prefs.saveResultFeeWithholdPolicy("org_1", "sch_1", savedPolicy)
        val loaded = prefs.loadResultFeeWithholdPolicy("org_1", "sch_1")
        assertTrue(loaded.enabled)
        assertEquals(500, loaded.minDueThresholdRs)

        // Due 1200 > 500 -> held
        val held = ResultFeeWithholdEngine.evaluate(
            featureFlagEnabled = AcademicDepthFlags.isResultFeeWithholdEnabled(),
            policy = loaded,
            totalRemainingDueRs = 1200,
            isOwnerOrAdmin = false
        )
        assertTrue(held.isWithheld)
        assertEquals("Please settle Tuition Fee dues first.", held.messageEn)

        // Due 500 == 500 -> cleared cleanly
        val clearedAtThreshold = ResultFeeWithholdEngine.evaluate(
            featureFlagEnabled = true,
            policy = loaded,
            totalRemainingDueRs = 500,
            isOwnerOrAdmin = false
        )
        assertFalse(clearedAtThreshold.isWithheld)

        // Owner override temporarily unholds without changing student dues
        val ownerOverride = ResultFeeWithholdEngine.evaluate(
            featureFlagEnabled = true,
            policy = loaded,
            totalRemainingDueRs = 1200,
            isOwnerOrAdmin = true,
            ownerOverrideActive = true
        )
        assertFalse(ownerOverride.isWithheld)
        assertTrue(ownerOverride.canOwnerOverride)
    }
}
