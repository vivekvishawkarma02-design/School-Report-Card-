package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.PromotionDecision
import com.example.domain.SessionTransitionRecord
import com.example.domain.StudentPromotionDraft
import com.example.ui.design.DesignTokens
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.design.formatIndianRupees
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassTextField
import com.example.ui.theme.AppTheme
import java.util.Locale

@Composable
internal fun SessionPromotionGraceDialog(
    graceTarget: StudentPromotionDraft,
    approverDisplayName: String,
    hi: Boolean,
    onApprove: (remark: String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    var remarkText by remember(graceTarget.oldStudentDocId) { mutableStateOf(graceTarget.graceRemark) }
    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(hi, "ग्रेस से प्रमोट करें", "Promote by Grace"),
        confirmLabel = p10Label(hi, "स्वीकृत करें", "Approve"),
        confirmEnabled = remarkText.trim().isNotEmpty(),
        onConfirm = { onApprove(remarkText) },
        dismissLabel = p10Label(hi, "रद्द करें", "Cancel"),
        onDismiss = onDismiss
    ) {
        Text(
            text = "${graceTarget.student.name} (${graceTarget.student.className}-${graceTarget.student.section})",
            color = colors.textPrimary,
            style = MaterialTheme.typography.bodyMedium
        )
        GlassTextField(
            value = remarkText,
            onValueChange = { remarkText = it },
            label = p10Label(hi, "अनिवार्य टिप्पणी / कारण", "Mandatory Remark / Reason"),
            placeholder = "e.g. Approved by Principal on medical grounds",
            singleLine = false
        )
        Text(
            text = "${p10Label(hi, "स्वीकृतकर्ता", "Approved by")}: $approverDisplayName",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
    }
}

@Composable
internal fun SessionPromotionRollDialog(
    rollTarget: StudentPromotionDraft,
    hi: Boolean,
    onSave: (section: String, rollOverride: Int?) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    var secInput by remember(rollTarget.oldStudentDocId) { mutableStateOf(rollTarget.toSection.ifBlank { "A" }) }
    var rollInput by remember(rollTarget.oldStudentDocId) { mutableStateOf(rollTarget.toRollNo.takeIf { it > 0 }?.toString() ?: "") }
    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(hi, "नया सेक्शन व रोल नं.", "New Section & Roll No."),
        confirmLabel = p10Label(hi, "सहेजें", "Save"),
        onConfirm = {
            val rollOverride = rollInput.toIntOrNull()?.takeIf { it > 0 }
            onSave(secInput.ifBlank { "A" }, rollOverride)
        },
        dismissLabel = p10Label(hi, "रद्द करें", "Cancel"),
        onDismiss = onDismiss
    ) {
        Text("${rollTarget.student.name} → ${rollTarget.toClassName}", color = colors.textPrimary)
        GlassTextField(
            value = secInput,
            onValueChange = { secInput = it.uppercase(Locale.US).take(5) },
            label = p10Label(hi, "सेक्शन", "Section"),
            singleLine = true
        )
        GlassTextField(
            value = rollInput,
            onValueChange = { rollInput = it.filter { ch -> ch.isDigit() }.take(4) },
            label = p10Label(hi, "रोल नं.", "Roll No."),
            singleLine = true
        )
    }
}

@Composable
internal fun SessionPromotionConfirmDialog(
    fromSession: String,
    newSessionName: String,
    hi: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(hi, "नया सत्र $newSessionName लागू करें?", "Start Session $newSessionName?"),
        confirmLabel = p10Label(hi, "हाँ, शुरू करें", "Yes, Start Session"),
        onConfirm = onConfirm,
        dismissLabel = p10Label(hi, "रद्द करें", "Cancel"),
        onDismiss = onDismiss
    ) {
        Text(
            text = p10Label(
                hi,
                "नए सत्र के छात्र, बकाया शुल्क और चयनित सेटअप सुरक्षित बैच में लागू होंगे। पिछले सत्र ($fromSession) का कोई रिकॉर्ड नहीं बदलेगा।",
                "New-session students, carried-forward dues, and selected setup copies will be applied in safe batches. No record in $fromSession will be altered."
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary
        )
    }
}

@Composable
internal fun SessionPromotionUndoDialog(
    undoTarget: SessionTransitionRecord,
    reasonHi: String,
    reasonEn: String,
    requiresNewDataWarning: Boolean,
    warningItemsLabel: String,
    hi: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(hi, "सत्र ${undoTarget.toSession} प्रारंभ वापस लें?", "Undo Session ${undoTarget.toSession} Start?"),
        icon = Icons.Default.Warning,
        confirmLabel = p10Label(hi, "हाँ, वापस लें", "Yes, Undo"),
        isDestructiveConfirm = true,
        onConfirm = onConfirm,
        dismissLabel = p10Label(hi, "रद्द करें", "Cancel"),
        onDismiss = onDismiss
    ) {
        Text(p10Label(hi, reasonHi, reasonEn), color = colors.textPrimary)
        if (requiresNewDataWarning) {
            Text(
                text = p10Label(
                    hi,
                    "चेतावनी: इस नए सत्र में पहले से दर्ज नया डेटा ($warningItemsLabel) सुरक्षित रहेगा और हटाया नहीं जाएगा। केवल विज़ार्ड द्वारा बनाए गए प्रमोटेड छात्र हटाए जाएंगे।",
                    "Warning: New data already entered in ${undoTarget.toSession} ($warningItemsLabel) will NOT be deleted silently — only wizard-created promotion docs are reverted."
                ),
                color = colors.negativeAmount,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
internal fun CopyCheckboxRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    label: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = DesignTokens.Spacing.minTouchTarget),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Spacer(Modifier.width(DesignTokens.Spacing.sm))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = AppTheme.colors.textPrimary,
            modifier = Modifier.weight(1f)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PromotionStudentDraftCard(
    draft: StudentPromotionDraft,
    hi: Boolean,
    canEdit: Boolean,
    onSelectDecision: (PromotionDecision) -> Unit,
    onEditSectionRoll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val tint = when (draft.decision) {
        PromotionDecision.NEEDS_REVIEW -> colors.negativeAmountContainer
        PromotionDecision.DETAINED -> colors.warningMoneyDueContainer
        else -> null
    }
    GlassCard(
        modifier = modifier,
        intensity = GlassIntensity.Subtle,
        tintOverride = tint,
        contentPadding = PaddingValues(DesignTokens.Spacing.md)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                AdaptiveTitleText(
                    text = "${draft.student.name} (${draft.student.className}-${draft.student.section} #${draft.student.rollNo})",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary
                )
                Text(
                    text = "${p10Label(hi, "प्रवेश सं.", "Adm")}: ${draft.student.admNo} • ${p10Label(hi, "वार्षिक", "Annual")}: ${if (draft.hasAnyAnnualMarks) "${String.format(Locale.US, "%.1f", draft.annualPercent)}% (${draft.annualResultStatus.label})" else p10Label(hi, "अंक दर्ज नहीं", "No annual marks")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            if (draft.carriedForwardDueRs > 0) {
                StatusChip(
                    label = "${p10Label(hi, "बकाया", "Due")} ${formatIndianRupees(draft.carriedForwardDueRs)}",
                    tone = StatusTone.WARNING,
                    isHindi = hi
                )
            }
        }

        if (draft.decision.createsNewSessionStudent && draft.toClassName.isNotBlank()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)
            ) {
                Text(
                    text = "→ ${draft.toClassName}-${draft.toSection} (${p10Label(hi, "रोल", "Roll")} #${draft.toRollNo})",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.primaryAccent,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
                if (canEdit) {
                    GlassButton(
                        text = p10Label(hi, "सेक्शन/रोल बदलें", "Edit Sec/Roll"),
                        onClick = onEditSectionRoll,
                        variant = GlassButtonVariant.Text
                    )
                }
            }
        } else if (draft.decision == PromotionDecision.PASSED_OUT) {
            Text(
                text = "→ ${p10Label(hi, "उत्तीर्ण / पूर्व छात्र", "Passed Out / Alumni")}",
                style = MaterialTheme.typography.bodySmall,
                color = colors.primaryAccent,
                fontWeight = FontWeight.SemiBold
            )
        }

        if (draft.decision == PromotionDecision.PROMOTED_BY_GRACE && draft.graceRemark.isNotBlank()) {
            Text(
                text = "${p10Label(hi, "ग्रेस टिप्पणी", "Grace")}: ${draft.graceRemark} (${draft.graceApprovedByName})",
                style = MaterialTheme.typography.bodySmall,
                color = colors.secondaryAccent
            )
        }

        if (canEdit) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    PromotionDecision.PROMOTED,
                    PromotionDecision.PROMOTED_BY_GRACE,
                    PromotionDecision.DETAINED,
                    PromotionDecision.LEFT,
                    PromotionDecision.PASSED_OUT
                ).forEach { opt ->
                    GlassChip(
                        label = p10Label(hi, opt.labelHi, opt.labelEn),
                        selected = draft.decision == opt,
                        onClick = { onSelectDecision(opt) }
                    )
                }
            }
        }
    }
}

@Composable
internal fun BoxNoAccessSessionPromotion(
    message: String,
    hi: Boolean = false
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(DesignTokens.Spacing.xl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        EmptyState(
            icon = Icons.Default.History,
            title = p10Label(hi, "अनुमति नहीं", "Restricted"),
            message = message
        )
    }
}
