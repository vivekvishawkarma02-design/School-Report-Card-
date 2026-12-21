package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.cloud.PromotionContinuityFlags
import com.example.domain.AuxCarryCollection
import com.example.domain.AuxCarryPreviewSummary
import com.example.domain.StudentPromotionDraft
import com.example.ui.design.formatIndianRupees
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.theme.AppTheme

/**
 * TASK D6-2 (Part 1) — Step 4 Promotion preview section for auxiliary student data carry-forward.
 * Rendered ONLY when [PromotionContinuityFlags.isCarryAuxActive] is `true`.
 */
@Composable
fun PromotionAuxPreviewSection(
    viewModel: SchoolViewModel,
    fromSession: String,
    toSession: String,
    drafts: List<StudentPromotionDraft>,
    copyConcessionsAndInstallments: Boolean,
    onToggleCopyConcessions: (Boolean) -> Unit,
    hi: Boolean,
    modifier: Modifier = Modifier
) {
    if (!PromotionContinuityFlags.isCarryAuxActive()) return

    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    var preview by remember { mutableStateOf<AuxCarryPreviewSummary?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(fromSession, toSession, drafts.size, copyConcessionsAndInstallments) {
        isLoading = true
        errorMsg = null
        viewModel.fetchAuxCarryPreviewForDrafts(
            fromSession = fromSession,
            toSession = toSession,
            drafts = drafts,
            copyConcessionsAndInstallments = copyConcessionsAndInstallments
        ) { res ->
            isLoading = false
            res.onSuccess { preview = it }
                .onFailure { errorMsg = it.message }
        }
    }

    GlassCard(
        intensity = GlassIntensity.Subtle,
        modifier = modifier
            .fillMaxWidth()
            .testTag("d62_aux_preview_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            Text(
                text = p10Label(
                    hi,
                    "सहायक छात्र डेटा आगे बढ़ाना (पूर्वावलोकन)",
                    "Auxiliary Student Data Carry-Forward (Preview)"
                ),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = copyConcessionsAndInstallments,
                    onCheckedChange = onToggleCopyConcessions,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("d62_copy_concessions_checkbox")
                )
                Text(
                    text = p10Label(
                        hi,
                        "फीस रियायत (concession) और किश्त योजना आगे बढ़ाएँ",
                        "Carry forward fee concession and installment plan"
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
            }

            if (isLoading) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                ) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        modifier = Modifier.height(18.dp)
                    )
                    Text(
                        text = p10Label(hi, "पूर्वावलोकन गिना जा रहा है…", "Counting records to carry…"),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            } else if (!errorMsg.isNullOrBlank()) {
                Text(
                    text = p10Label(
                        hi,
                        "पूर्वावलोकन उपलब्ध नहीं: $errorMsg",
                        "Preview unavailable: $errorMsg"
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.negativeAmount
                )
            } else {
                val p = preview
                if (p != null) {
                    p.collections.forEach { item ->
                        val title = if (hi) item.collection.labelHi else item.collection.labelEn
                        val countLabel = if (item.collection == AuxCarryCollection.LIBRARY_LOANS) {
                            p10Label(
                                hi,
                                "${p.libraryOpenBooksCount} खुली पुस्तकें, जुर्माना ${formatIndianRupees((p.libraryPendingFinePaise / 100L).toInt())}",
                                "${p.libraryOpenBooksCount} open books, fine ${formatIndianRupees((p.libraryPendingFinePaise / 100L).toInt())}"
                            )
                        } else {
                            p10Label(
                                hi,
                                "${item.plannedWriteCount} कॉपी / ${item.totalSkippedCount} छोड़े",
                                "${item.plannedWriteCount} to carry / ${item.totalSkippedCount} skipped"
                            )
                        }

                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = countLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                            val reason = if (hi) item.blockedReasonHi else item.blockedReasonEn
                            if (reason.isNotBlank()) {
                                Text(
                                    text = reason,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = p10Label(
                            hi,
                            "नोट: DPDP सहमति में 'वापस ली गई (WITHDRAWN)' स्थिति हमेशा सुरक्षित रहती है। केवल सक्रिय पिकअप व्यक्ति कॉपी होते हैं।",
                            "Note: WITHDRAWN consent entries are always preserved across sessions. Only active authorized pickups are carried forward."
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }
            }
        }
    }
}
