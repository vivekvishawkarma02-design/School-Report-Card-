package com.example.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.StudentEntity
import com.example.domain.DuplicateConfidence
import com.example.domain.DuplicateStudentMatch
import com.example.domain.StudentLifecycle
import com.example.ui.designsystem.AppDateFormatter
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.theme.AppTheme
import com.example.domain.i18n.suiteUiFmt
import com.example.domain.i18n.suiteUiStr

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DuplicateStudentWarningDialog(
    matches: List<DuplicateStudentMatch>,
    isHindi: Boolean,
    onOpenExistingStudent: (StudentEntity) -> Unit,
    onConfirmCreateAnyway: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii

    val hasStrongMatch = remember(matches) {
        matches.any { it.confidence == DuplicateConfidence.STRONG }
    }
    var strongOverrideConfirmed by remember(matches) { mutableStateOf(false) }

    val confirmLabel = when {
        hasStrongMatch && !strongOverrideConfirmed ->
            p10Label(isHindi, "पहले नीचे पुष्टि टिक करें", "Confirm Checkbox Above")
        hasStrongMatch ->
            p10Label(isHindi, "पुष्टि के बाद सहेजें (2/2)", "Save Anyway (Confirmed)")
        else ->
            p10Label(isHindi, "फिर भी सहेजें", "Create Anyway")
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(
            isHindi,
            if (hasStrongMatch) "समान छात्र पहले से मौजूद हो सकता है" else "संभावित डुप्लिकेट छात्र मिला",
            if (hasStrongMatch) "Strong Duplicate Student Match" else "Possible Duplicate Student Found"
        ),
        subtitle = p10Label(
            isHindi,
            "नया रिकॉर्ड जोड़ने से पहले नीचे दिए गए मौजूदा छात्र जांचें:",
            "Review matching record(s) in this school before saving:"
        ),
        confirmLabel = confirmLabel,
        confirmEnabled = !hasStrongMatch || strongOverrideConfirmed,
        confirmTestTag = "duplicate_warning_confirm_btn",
        onConfirm = onConfirmCreateAnyway,
        dismissLabel = p10Label(isHindi, "वापस सुधारें", "Go Back & Edit"),
        onDismiss = onDismiss
    ) {
        StatusMessageBox(
            tone = if (hasStrongMatch) StatusMessageTone.DANGER else StatusMessageTone.WARNING,
            title = p10Label(
                isHindi,
                if (hasStrongMatch) "मजबूत मिलान — दोबारा जांच जरूरी है" else "समान जानकारी मिली",
                if (hasStrongMatch) "Strong Match — Double Check Required" else "Potential Match Detected"
            ),
            message = p10Label(
                isHindi,
                if (hasStrongMatch) {
                    "यदि यह पहले से दर्ज छात्र है तो 'मौजूदा छात्र देखें' चुनें। नया बनाने के लिए नीचे पुष्टि टिक करें।"
                } else {
                    "यदि यह कोई अलग छात्र है (जैसे जुड़वां भाई-बहन या एक जैसा नाम), तो 'फिर भी सहेजें' दबाएं।"
                },
                if (hasStrongMatch) {
                    "If this is the same student, open the existing record instead of creating a duplicate. Tick confirmation below to save as a new record."
                } else {
                    "If this is a distinct student (e.g., same name in another class), you can still create the entry."
                }
            ),
            icon = Icons.Default.WarningAmber
        )

        matches.forEachIndexed { idx, match ->
            val st = match.existingStudent
            val isLeft = StudentLifecycle.isArchived(st)
            val cardToneBg = when (match.confidence) {
                DuplicateConfidence.STRONG -> colors.negativeAmountContainer
                DuplicateConfidence.MEDIUM -> colors.warningMoneyDueContainer
                DuplicateConfidence.WEAK -> colors.infoContainer
            }
            val cardAccent = when (match.confidence) {
                DuplicateConfidence.STRONG -> colors.negativeAmount
                DuplicateConfidence.MEDIUM -> colors.warningMoneyDue
                DuplicateConfidence.WEAK -> colors.primaryAccent
            }

            GlassSurface(
                shape = RoundedCornerShape(radii.md),
                intensity = GlassIntensity.Subtle,
                tintOverride = cardToneBg,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("duplicate_match_card_$idx")
            ) {
                Column(
                    modifier = Modifier.padding(spacing.md),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = st.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = suiteUiFmt(isHindi, "{0}-{1} • रोल {2}", "{0}-{1} • Roll {2}", st.className, st.section, st.rollNo) +
                                    if (st.admNo.isNotBlank()) suiteUiFmt(isHindi, " • प्रवेश {0}", " • Adm {0}", st.admNo) else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                        Text(
                            text = suiteUiStr(isHindi, match.confidence.labelHi, match.confidence.labelEn),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = cardAccent
                        )
                    }

                    if (st.fatherName.isNotBlank() || st.dob.isNotBlank() || st.mobile.isNotBlank()) {
                        val dobPretty = if (st.dob.isNotBlank()) AppDateFormatter.formatDisplayDate(st.dob) else "—"
                        Text(
                            text = suiteUiFmt(isHindi, "पिता: {0} • जन्मतिथि: {1} • मो.: {2}", "Father: {0} • DOB: {1} • Mob: {2}", st.fatherName.ifBlank { "—" }, dobPretty, st.mobile.ifBlank { "—" }),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                    }

                    if (isLeft) {
                        Text(
                            text = p10Label(
                                isHindi,
                                "स्थिति: विद्यालय छोड़ चुके",
                                "Status: Left School"
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.negativeAmount
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        val reasons = if (match.reasonsHi.size == match.reasonsEn.size) {
                            match.reasonsEn.mapIndexed { i, en -> suiteUiStr(isHindi, match.reasonsHi[i], en) }
                        } else if (isHindi) {
                            match.reasonsHi
                        } else {
                            match.reasonsEn
                        }
                        reasons.forEach { reason ->
                            com.example.ui.designsystem.StatusChip(
                                text = reason,
                                tone = StatusMessageTone.WARNING
                            )
                        }
                    }

                    GlassButton(
                        text = p10Label(isHindi, "मौजूदा छात्र देखें", "View Existing Student"),
                        leadingIcon = Icons.Default.OpenInNew,
                        variant = GlassButtonVariant.Secondary,
                        onClick = { onOpenExistingStudent(st) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("duplicate_open_existing_btn_$idx")
                    )
                }
            }
        }

        if (hasStrongMatch) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { strongOverrideConfirmed = !strongOverrideConfirmed }
                    .padding(vertical = spacing.xs)
                    .testTag("duplicate_strong_override_row"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = strongOverrideConfirmed,
                    onCheckedChange = { strongOverrideConfirmed = it },
                    modifier = Modifier.testTag("duplicate_strong_override_checkbox")
                )
                Text(
                    text = p10Label(
                        isHindi,
                        "मैंने जांच लिया है — यह एक अलग छात्र है (चरण 1/2)",
                        "I verified this is a different student (Step 1 of 2)"
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
            }
        }
    }
}
