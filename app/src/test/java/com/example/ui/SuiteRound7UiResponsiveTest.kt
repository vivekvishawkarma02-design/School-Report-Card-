package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.data.StudentEntity
import com.example.domain.StudentAttendanceEntry
import com.example.domain.StudentAttendanceStatus
import com.example.ui.theme.SchoolAppTheme
import com.example.util.CompactQrEncoder
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w320dp-h720dp-xhdpi")
class SuiteRound7UiResponsiveTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun attendanceQuickButtonsAndQrPassFitCleanlyInside320dpAt200PercentHindi() {
        val student = StudentEntity(
            id = 14L,
            schoolId = 1L,
            session = "2026-27",
            admNo = "ADM14",
            name = "आर्यन प्रताप सिंह राठौड़",
            fatherName = "राजेश सिंह",
            motherName = "सुमन देवी",
            dob = "2013-05-10",
            mobile = "9876543210",
            address = "मुख्य मार्ग",
            className = "10",
            section = "A",
            rollNo = 14,
        )
        val matrix = CompactQrEncoder.encodeText("CAMPUS-GP|2026-12-28|ADM14|GP-4F8C")
        assertNotNull(matrix)

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(baseDensity.density, fontScale = 2.0f)) {
                SchoolAppTheme {
                    Box(modifier = Modifier.width(320.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            StudentAttendanceRowCard(
                                student = student,
                                studentDocId = "stu_14",
                                certificates = emptyList(),
                                tcIndex = null,
                                schoolDocId = "sch_1",
                                isHindi = true,
                                isLeftOrInactive = false,
                                photoConsentWithdrawn = false,
                                entry = StudentAttendanceEntry(StudentAttendanceStatus.HALF_DAY, reason = "चिकित्सा"),
                                canEdit = true,
                                onSetStatus = {},
                                onCycleStatus = {},
                                onOpenChooser = {},
                                onShareAbsentMsg = {},
                            )
                            matrix?.let { qr ->
                                QrCodeCanvasBox(
                                    matrix = qr,
                                    boxSize = 136.dp,
                                    modifier = Modifier.testTag("round7_qr_canvas"),
                                )
                            }
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("att_quick_P_14").assertIsDisplayed()
        composeRule.onNodeWithTag("att_quick_A_14").assertIsDisplayed()
        composeRule.onNodeWithTag("status_pill_roll_14").assertIsDisplayed()
        composeRule.onNodeWithTag("round7_qr_canvas").assertIsDisplayed()

        val pillBounds = composeRule.onNodeWithTag("status_pill_roll_14").getUnclippedBoundsInRoot()
        assertTrue("Status pill must fit 320dp width: $pillBounds", pillBounds.right <= 320.dp)
        val qrBounds = composeRule.onNodeWithTag("round7_qr_canvas").getUnclippedBoundsInRoot()
        assertTrue("QR canvas must fit 320dp width: $qrBounds", qrBounds.right <= 320.dp)
    }
}
