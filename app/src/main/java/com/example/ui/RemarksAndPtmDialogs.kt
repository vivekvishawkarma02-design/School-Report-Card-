package com.example.ui

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.DefaultRemarkCategory
import com.example.domain.EntityLookup
import com.example.domain.ParentMeetingRecord
import com.example.domain.PtmCallStatus
import com.example.domain.PtmStudentCallEntry
import com.example.domain.SchoolRemarkCategoryConfig
import com.example.domain.StudentRemarkRecord
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassTextField
import com.example.ui.theme.AppTheme

@Composable
internal fun CancelRemarkDialog(
    remark: StudentRemarkRecord,
    entityLookup: EntityLookup,
    hi: Boolean,
    viewModel: SchoolViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = AppTheme.colors
    var cancelReasonText by remember(remark.id) { mutableStateOf("") }
    val resolvedRemarkStu = entityLookup.resolveStudent(
        studentIdOrKey = remark.studentId,
        storedName = remark.studentName,
        storedClassName = remark.className,
        storedSection = remark.section,
        storedRollNo = remark.rollNo,
        storedAdmNo = remark.studentAdmNo
    )
    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(
            hi,
            "टिप्पणी रद्द करें (ऑडिट लॉग में सुरक्षित)",
            "Cancel Remark (Kept in Audit Log)"
        ),
        confirmLabel = p10Label(hi, "कारण सहित रद्द करें", "Cancel with Reason"),
        confirmEnabled = cancelReasonText.trim().length >= 3,
        isDestructiveConfirm = true,
        confirmTestTag = "remark_confirm_cancel_btn",
        dismissLabel = p10Label(hi, "वापस", "Close"),
        onConfirm = {
            viewModel.cancelStudentRemark(remark, cancelReasonText) { ok, msg ->
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                if (ok) {
                    onDismiss()
                }
            }
        }
    ) {
        Text(
            text = p10Label(
                hi,
                "टिप्पणियाँ चुपचाप हटाई नहीं जा सकतीं। रद्द करने का कारण लिखें — यह ऑडिट लॉग में दर्ज रहेगा।",
                "Remarks cannot be silently deleted. Enter a cancellation reason — it will remain in the audit log."
            ),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
        Text(
            text = "${resolvedRemarkStu.displayNameWithStatus} (${resolvedRemarkStu.className}-${resolvedRemarkStu.section}) • ${remark.category}: \"${remark.note}\"",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary
        )
        GlassTextField(
            value = cancelReasonText,
            onValueChange = { cancelReasonText = it },
            label = p10Label(hi, "रद्द करने का कारण (अनिवार्य)", "Reason for cancellation (required)"),
            placeholder = p10Label(hi, "उदा. गलत छात्र चुना गया / सुधार किया गया", "e.g. Entered on wrong student / resolved"),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("remark_cancel_reason_input")
        )
    }
}

@Composable
internal fun FollowUpDoneDialog(
    remark: StudentRemarkRecord,
    entityLookup: EntityLookup,
    hi: Boolean,
    viewModel: SchoolViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = AppTheme.colors
    var followUpDoneNoteText by remember(remark.id) { mutableStateOf(remark.followUpCompletedNote) }
    val nextDone = !remark.followUpCompleted
    val resolvedFollowUpStu = entityLookup.resolveStudent(
        studentIdOrKey = remark.studentId,
        storedName = remark.studentName,
        storedClassName = remark.className,
        storedSection = remark.section,
        storedRollNo = remark.rollNo,
        storedAdmNo = remark.studentAdmNo
    )
    GlassDialog(
        onDismissRequest = onDismiss,
        title = if (nextDone) {
            p10Label(hi, "फॉलो-अप पूर्ण चिह्नित करें", "Mark Follow-up Completed")
        } else {
            p10Label(hi, "फॉलो-अप पुनः खोलें", "Reopen Follow-up")
        },
        confirmLabel = p10Label(hi, "सहेजें", "Save"),
        confirmTestTag = "remark_followup_confirm_btn",
        dismissLabel = p10Label(hi, "बंद करें", "Close"),
        onConfirm = {
            viewModel.toggleRemarkFollowUpCompleted(
                remark = remark,
                completed = nextDone,
                completionNote = followUpDoneNoteText
            ) { _, msg ->
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                onDismiss()
            }
        }
    ) {
        Text(
            text = "${resolvedFollowUpStu.displayNameWithStatus} (${resolvedFollowUpStu.className}-${resolvedFollowUpStu.section}) • ${remark.category}",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary
        )
        Text(
            text = remark.note,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
        GlassTextField(
            value = followUpDoneNoteText,
            onValueChange = { followUpDoneNoteText = it },
            label = p10Label(hi, "फॉलो-अप नोट (वैकल्पिक)", "Follow-up outcome note (optional)"),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("remark_followup_note_input")
        )
    }
}

@Composable
internal fun RemarkCategoriesConfigDialog(
    categoryConfig: SchoolRemarkCategoryConfig,
    activeSchoolDocId: String,
    hi: Boolean,
    viewModel: SchoolViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = AppTheme.colors
    var customCatText by remember(categoryConfig) {
        mutableStateOf(
            categoryConfig.categories
                .filterNot { c -> DefaultRemarkCategory.defaultCategoryNames.any { it.equals(c, ignoreCase = true) } }
                .joinToString(", ")
        )
    }
    var hidePdfFromNonAdmins by remember(categoryConfig) {
        mutableStateOf(categoryConfig.hideSummaryPdfFromNonAdmins)
    }
    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(hi, "टिप्पणी श्रेणियाँ व PDF गोपनीयता", "Remark Categories & PDF Privacy"),
        confirmLabel = p10Label(hi, "सहेजें", "Save"),
        confirmTestTag = "remark_save_categories_btn",
        dismissLabel = p10Label(hi, "रद्द करें", "Cancel"),
        onConfirm = {
            val extras = customCatText.split(",")
                .map { it.trim() }
                .filter { it.isNotBlank() }
            val merged = (DefaultRemarkCategory.defaultCategoryNames + extras).distinct()
            viewModel.saveSchoolRemarkCategoryConfig(
                categoryConfig.copy(
                    schoolId = activeSchoolDocId,
                    categories = merged,
                    hideSummaryPdfFromNonAdmins = hidePdfFromNonAdmins
                )
            ) { _, msg ->
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                onDismiss()
            }
        }
    ) {
        Text(
            text = p10Label(
                hi,
                "डिफ़ॉल्ट श्रेणियाँ: ${DefaultRemarkCategory.defaultCategoryNames.joinToString(", ")}",
                "Default categories: ${DefaultRemarkCategory.defaultCategoryNames.joinToString(", ")}"
            ),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
        GlassTextField(
            value = customCatText,
            onValueChange = { customCatText = it },
            label = p10Label(hi, "अतिरिक्त श्रेणियाँ (कॉमा से अलग करें)", "Custom Categories (comma-separated)"),
            placeholder = p10Label(hi, "उदा. खेलकूद, यूनिफॉर्म, पुस्तकालय", "e.g. Sports, Uniform, Library"),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("remark_custom_categories_input")
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable { hidePdfFromNonAdmins = !hidePdfFromNonAdmins },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = p10Label(
                        hi,
                        "केवल स्वामी (Owner) के लिए A4 टिप्पणी सारांश PDF रखें",
                        "Restrict A4 Remark Summary PDF to Owner only"
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                Text(
                    text = p10Label(
                        hi,
                        "केवल स्कूल स्वामी (Owner) ही A4 सारांश PDF प्रिंट कर सकते हैं।",
                        "Only the Owner can print the A4 student remark summary."
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
            }
            Switch(
                checked = hidePdfFromNonAdmins,
                onCheckedChange = { hidePdfFromNonAdmins = it }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PtmOutcomeEditDialog(
    meeting: ParentMeetingRecord,
    entry: PtmStudentCallEntry,
    entityLookup: EntityLookup,
    hi: Boolean,
    viewModel: SchoolViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val spacing = AppTheme.spacing
    val resolvedStu = entityLookup.resolveStudent(
        studentIdOrKey = entry.studentId,
        storedName = entry.studentName,
        storedClassName = entry.className,
        storedSection = entry.section,
        storedRollNo = entry.rollNo,
        storedAdmNo = entry.studentAdmNo
    )
    var status by remember(entry) { mutableStateOf(entry.status) }
    var discussionText by remember(entry) { mutableStateOf(entry.discussionNote) }
    var decisionText by remember(entry) { mutableStateOf(entry.decision) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = "${resolvedStu.displayNameWithStatus} (${resolvedStu.className}-${resolvedStu.section})",
        confirmLabel = p10Label(hi, "सहेजें", "Save"),
        confirmTestTag = "ptm_save_outcome_btn",
        dismissLabel = p10Label(hi, "रद्द करें", "Cancel"),
        onConfirm = {
            viewModel.updatePtmStudentOutcome(
                meeting = meeting,
                studentId = entry.studentId,
                status = status,
                discussionNote = discussionText,
                decision = decisionText
            ) { _, msg ->
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                onDismiss()
            }
        }
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            PtmCallStatus.entries.forEach { st ->
                GlassChip(
                    label = if (hi) st.labelHi else st.labelEn,
                    selected = status == st,
                    onClick = { status = st }
                )
            }
        }
        GlassTextField(
            value = discussionText,
            onValueChange = { discussionText = it },
            label = p10Label(hi, "क्या चर्चा हुई (Discussion Note)", "What was discussed"),
            placeholder = p10Label(hi, "उदा. गणित और उपस्थिति पर चर्चा", "e.g. Discussed Maths practice & regular attendance"),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ptm_discussion_input")
        )
        GlassTextField(
            value = decisionText,
            onValueChange = { decisionText = it },
            label = p10Label(hi, "निर्णय / आगे का कदम (Decision)", "Decision / Next Step"),
            placeholder = p10Label(hi, "उदा. रोज़ 1 घंटा अतिरिक्त अभ्यास व साप्ताहिक जाँच", "e.g. Daily 1 hr revision signed by parent"),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ptm_decision_input")
        )
    }
}
