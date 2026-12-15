package com.example.ui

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
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Discount
import androidx.compose.material.icons.filled.FamilyRestroom
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.ComputedInstallmentPart
import com.example.domain.ComputedOneTimeFeeHeadStatus
import com.example.domain.ConcessionTypeSpec
import com.example.domain.FeePolicyCalculationResult
import com.example.domain.FeePolicyConfig
import com.example.domain.FeePolicyEngine
import com.example.domain.InstallmentStatus
import com.example.domain.OneTimeFeeCollectionState
import com.example.domain.PolicyDiscountValueMode
import com.example.domain.SiblingSuggestionInfo
import com.example.ui.design.formatIndianRupees
import com.example.ui.design.formatIstDateLocalized
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.StatusChip
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.theme.AppTheme

/**
 * TASK 1-G-A: Fee Collection Policy UI Components.
 * Rendered in Collect Fees ONLY when the school's FeePolicyConfig has active rules.
 * All UI copy supports Hindi & English, meets 48.dp touch targets, and uses StatusMessageBox/StatusChip.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InstallmentPlanQuickCard(
    policy: FeePolicyConfig,
    installments: List<ComputedInstallmentPart>,
    assignedPlanId: String,
    hasStudentOverride: Boolean,
    canEditFees: Boolean,
    isHindi: Boolean,
    onApplyInstallmentMonths: (ComputedInstallmentPart) -> Unit,
    onAssignStudentInstallmentPlan: (String) -> Unit
) {
    if (!policy.installmentPolicy.enabled || (installments.isEmpty() && policy.installmentPolicy.plans.isEmpty())) {
        return
    }
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii
    val nextDuePart = installments.firstOrNull { it.remainingDuePaise > 0L }

    GlassCard(
        intensity = GlassIntensity.Regular,
        modifier = Modifier.testTag("fee_collect_installments_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AdaptiveTitleText(
                text = p10Label(isHindi, "किस्त अनुसूची", "Installment Schedule"),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            if (canEditFees && nextDuePart != null) {
                GlassButton(
                    text = p10Label(isHindi, "अगली किस्त चुनें", "Apply Next Due"),
                    leadingIcon = Icons.Default.CalendarMonth,
                    onClick = { onApplyInstallmentMonths(nextDuePart) },
                    variant = GlassButtonVariant.Secondary,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("fee_installment_apply_next_button")
                )
            }
        }

        if (canEditFees && policy.installmentPolicy.plans.size > 1) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                GlassChip(
                    label = p10Label(isHindi, "कक्षा अनुसार", "Class Default"),
                    selected = !hasStudentOverride,
                    onClick = { onAssignStudentInstallmentPlan("") },
                    modifier = Modifier.testTag("fee_installment_plan_default_chip")
                )
                policy.installmentPolicy.plans.forEach { plan ->
                    GlassChip(
                        label = plan.name,
                        selected = hasStudentOverride && assignedPlanId.equals(plan.id, ignoreCase = true),
                        onClick = { onAssignStudentInstallmentPlan(plan.id) },
                        modifier = Modifier.testTag("fee_installment_plan_chip_${plan.id}")
                    )
                }
            }
        }

        installments.forEach { part ->
            val tone = when (part.status) {
                InstallmentStatus.PAID -> StatusMessageTone.SUCCESS
                InstallmentStatus.OVERDUE -> StatusMessageTone.DANGER
                InstallmentStatus.PARTIAL, InstallmentStatus.DUE -> StatusMessageTone.WARNING
                InstallmentStatus.UPCOMING -> StatusMessageTone.NEUTRAL
            }
            val dueRs = FeePolicyConfig.paiseToWholeRupees(part.remainingDuePaise, policy.roundingMode)
            val fineRs = FeePolicyConfig.paiseToWholeRupees(part.lateFinePaise, policy.roundingMode)
            val schedRs = FeePolicyConfig.paiseToWholeRupees(part.scheduledPaise, policy.roundingMode)

            GlassSurface(
                shape = RoundedCornerShape(radii.md),
                intensity = GlassIntensity.Subtle,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${part.label} (${part.planName})",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = buildString {
                                    if (part.dueDateIso.isNotBlank()) {
                                        val dueFormatted = formatIstDateLocalized(part.dueDateIso, isHindi)
                                        append(p10Label(isHindi, "नियत: $dueFormatted", "Due: $dueFormatted"))
                                    }
                                    if (part.coveredMonths.isNotEmpty()) {
                                        if (isNotEmpty()) append(" • ")
                                        append(part.coveredMonths.joinToString(", "))
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary
                            )
                        }
                        StatusChip(
                            text = if (isHindi) part.status.labelHi else part.status.labelEn,
                            tone = tone
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (part.status == InstallmentStatus.PAID) {
                                p10Label(isHindi, "जमा: ${formatIndianRupees(schedRs)}", "Paid: ${formatIndianRupees(schedRs)}")
                            } else {
                                buildString {
                                    append(p10Label(isHindi, "बाकी: ${formatIndianRupees(dueRs)}", "Remaining: ${formatIndianRupees(dueRs)}"))
                                    if (fineRs > 0) append(p10Label(isHindi, " (+विलंब ${formatIndianRupees(fineRs)})", " (+Fine ${formatIndianRupees(fineRs)})"))
                                }
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (part.status == InstallmentStatus.PAID) colors.positiveAmount else colors.textPrimary
                        )
                        if (canEditFees && part.remainingDuePaise > 0L) {
                            GlassButton(
                                text = p10Label(isHindi, "चुनें", "Select"),
                                onClick = { onApplyInstallmentMonths(part) },
                                variant = GlassButtonVariant.Secondary,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("fee_installment_apply_btn_${part.partIndex}")
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OneTimeFeeHeadsSelectorCard(
    policy: FeePolicyConfig,
    statuses: List<ComputedOneTimeFeeHeadStatus>,
    selectedHeadIds: List<String>,
    isHindi: Boolean,
    onToggleHead: (ComputedOneTimeFeeHeadStatus) -> Unit
) {
    if (!policy.oneTimeAdmissionPolicy.enabled || statuses.isEmpty()) return
    val visibleStatuses = statuses.filter {
        it.state != OneTimeFeeCollectionState.NOT_APPLICABLE || it.paidInReceiptNumbers.isNotEmpty()
    }
    if (visibleStatuses.isEmpty()) return

    val spacing = AppTheme.spacing
    GlassCard(
        intensity = GlassIntensity.Regular,
        modifier = Modifier.testTag("fee_collect_one_time_card")
    ) {
        AdaptiveTitleText(
            text = p10Label(isHindi, "प्रवेश और एकमुश्त शुल्क", "Admission & One-Time Fees"),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = p10Label(
                isHindi,
                "पहले से जमा एकमुश्त शुल्क लॉक रहते हैं ताकि दोबारा वसूली न हो।",
                "Already collected one-time heads stay locked to prevent double collection."
            ),
            style = MaterialTheme.typography.bodySmall,
            color = AppTheme.colors.textSecondary
        )

        visibleStatuses.forEach { st ->
            val remRs = FeePolicyConfig.paiseToWholeRupees(st.remainingPaise, policy.roundingMode)
            val schedRs = FeePolicyConfig.paiseToWholeRupees(st.scheduledPaise, policy.roundingMode)
            val isPaid = st.state == OneTimeFeeCollectionState.ALREADY_PAID
            val isSelected = st.head.id in selectedHeadIds

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = st.head.name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (st.head.refundable) {
                            StatusChip(
                                text = p10Label(isHindi, "वापसी योग्य", "Refundable Caution"),
                                tone = StatusMessageTone.INFO
                            )
                        }
                    }
                    if (isPaid) {
                        Text(
                            text = p10Label(
                                isHindi,
                                "जमा हो चुका (${formatIndianRupees(schedRs)}) • ${st.paidInReceiptNumbers.joinToString()}",
                                "Already paid (${formatIndianRupees(schedRs)}) • ${st.paidInReceiptNumbers.joinToString()}"
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = AppTheme.colors.positiveAmount
                        )
                    } else {
                        Text(
                            text = if (st.state == OneTimeFeeCollectionState.PARTIAL) {
                                p10Label(
                                    isHindi,
                                    "शेष: ${formatIndianRupees(remRs)} • कुल: ${formatIndianRupees(schedRs)}",
                                    "Remaining: ${formatIndianRupees(remRs)} • Total: ${formatIndianRupees(schedRs)}"
                                )
                            } else {
                                p10Label(isHindi, "शुल्क: ${formatIndianRupees(remRs)}", "Amount: ${formatIndianRupees(remRs)}")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = AppTheme.colors.textSecondary
                        )
                    }
                }
                if (isPaid) {
                    StatusChip(
                        text = p10Label(isHindi, "जमा", "Paid"),
                        tone = StatusMessageTone.SUCCESS,
                        leadingIcon = Icons.Default.CheckCircle,
                        modifier = Modifier.testTag("fee_onetime_paid_${st.head.id}")
                    )
                } else {
                    GlassChip(
                        label = if (isSelected) {
                            p10Label(isHindi, "चयनित ${formatIndianRupees(remRs)}", "Selected ${formatIndianRupees(remRs)}")
                        } else {
                            p10Label(isHindi, "+ जोड़ें ${formatIndianRupees(remRs)}", "+ Add ${formatIndianRupees(remRs)}")
                        },
                        selected = isSelected,
                        onClick = { onToggleHead(st) },
                        modifier = Modifier.testTag("fee_onetime_head_${st.head.id}")
                    )
                }
            }
        }
    }
}

@Composable
internal fun SiblingDiscountSuggestionCard(
    policy: FeePolicyConfig,
    suggestion: SiblingSuggestionInfo?,
    applyExplicitSibling: Boolean,
    confirmHeuristicSibling: Boolean,
    isHindi: Boolean,
    onApplyExplicitChange: (Boolean) -> Unit,
    onConfirmHeuristicChange: (Boolean) -> Unit
) {
    if (!policy.siblingDiscountPolicy.enabled || suggestion == null) return
    val tier = suggestion.eligibleTier
    val tierText = if (tier == null) {
        p10Label(isHindi, "पहला बच्चा (नियमित शुल्क)", "1st child (standard rate)")
    } else if (tier.mode == PolicyDiscountValueMode.PERCENT) {
        "${FeePolicyEngine.formatBpsPercent(tier.percentBps)}%"
    } else {
        formatIndianRupees(tier.flatAmountPaise / 100L)
    }
    val siblingsSummary = suggestion.matchedSiblings.joinToString(", ")

    val tone = if (suggestion.isSuggestedByHeuristic) StatusMessageTone.INFO else StatusMessageTone.SUCCESS
    val title = if (suggestion.isSuggestedByHeuristic) {
        p10Label(
            isHindi,
            "संभावित भाई-बहन मिला — पुष्टि करके छूट लागू करें?",
            "Possible sibling detected — confirm & apply discount?"
        )
    } else {
        p10Label(
            isHindi,
            "भाई-बहन लिंक सक्रिय (${suggestion.computedSiblingOrder}th • $tierText)",
            "Linked Sibling Discount (#${suggestion.computedSiblingOrder} • $tierText)"
        )
    }
    val message = if (suggestion.isSuggestedByHeuristic) {
        p10Label(
            isHindi,
            "संभावित मिलान: $siblingsSummary • क्रम #${suggestion.computedSiblingOrder} ($tierText)। बिना पुष्टि लागू नहीं होगा।",
            "Suggested match: $siblingsSummary • Order #${suggestion.computedSiblingOrder} ($tierText). Never auto-applied without staff confirmation."
        )
    } else {
        p10Label(
            isHindi,
            "लिंक किए गए भाई-बहन: $siblingsSummary",
            "Linked siblings: $siblingsSummary"
        )
    }

    StatusMessageBox(
        tone = tone,
        icon = Icons.Default.FamilyRestroom,
        title = title,
        message = message,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("fee_collect_sibling_card")
    ) {
        if (tier != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (suggestion.isSuggestedByHeuristic) {
                        p10Label(isHindi, "पुष्टि करें और लागू करें", "Confirm & Apply Sibling Discount")
                    } else {
                        p10Label(isHindi, "इस रसीद पर लागू करें", "Apply on this receipt")
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = it.titleColor,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = if (suggestion.isSuggestedByHeuristic) confirmHeuristicSibling else applyExplicitSibling,
                    onCheckedChange = { checked ->
                        if (suggestion.isSuggestedByHeuristic) onConfirmHeuristicChange(checked)
                        else onApplyExplicitChange(checked)
                    },
                    modifier = Modifier.testTag(
                        if (suggestion.isSuggestedByHeuristic) "fee_sibling_confirm_heuristic_switch"
                        else "fee_sibling_apply_switch"
                    )
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StudentConcessionPolicyCard(
    policy: FeePolicyConfig,
    assignedConcession: ConcessionTypeSpec?,
    canEditFees: Boolean,
    isHindi: Boolean,
    onSelectConcessionType: (String) -> Unit
) {
    if (!policy.concessionPolicy.enabled || policy.concessionPolicy.types.isEmpty()) return
    val spacing = AppTheme.spacing
    GlassCard(
        intensity = GlassIntensity.Regular,
        modifier = Modifier.testTag("fee_collect_concession_policy_card")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            AdaptiveTitleText(
                text = p10Label(isHindi, "छात्रवृत्ति / छूट असाइनमेंट", "Scholarship / Concession Assignment"),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            if (assignedConcession != null) {
                StatusChip(
                    text = assignedConcession.name,
                    tone = StatusMessageTone.SUCCESS,
                    leadingIcon = Icons.Default.School
                )
            }
        }
        Text(
            text = p10Label(
                isHindi,
                "इस छात्र के लिए स्कूल द्वारा तय छूट प्रकार चुनें (अधिकतम सीमा ${policy.concessionPolicy.maxDiscountCapPercent}%)।",
                "Assign a configured concession type to this student (school cap ${policy.concessionPolicy.maxDiscountCapPercent}%)."
            ),
            style = MaterialTheme.typography.bodySmall,
            color = AppTheme.colors.textSecondary
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            GlassChip(
                label = p10Label(isHindi, "कोई नहीं", "None"),
                selected = assignedConcession == null,
                onClick = { if (canEditFees) onSelectConcessionType("") },
                modifier = Modifier.testTag("fee_student_concession_chip_none")
            )
            policy.concessionPolicy.types.forEach { t ->
                val valueStr = if (t.mode == PolicyDiscountValueMode.PERCENT) {
                    "${FeePolicyEngine.formatBpsPercent(t.percentBps)}%"
                } else {
                    formatIndianRupees(t.flatAmountPaise / 100L)
                }
                GlassChip(
                    label = "${t.name} ($valueStr)",
                    selected = assignedConcession?.id.equals(t.id, ignoreCase = true),
                    onClick = { if (canEditFees) onSelectConcessionType(t.id) },
                    modifier = Modifier.testTag("fee_student_concession_chip_${t.id}")
                )
            }
        }
    }
}

@Composable
internal fun LateFineSummaryAndWaiveCard(
    policy: FeePolicyConfig,
    lateFineComputedRupees: Int,
    lateFineWaived: Boolean,
    waiveReason: String,
    canUserWaive: Boolean,
    isHindi: Boolean,
    onRequestWaiveDialog: () -> Unit,
    onClearWaive: () -> Unit
) {
    if (!policy.lateFinePolicy.enabled || (lateFineComputedRupees <= 0 && !lateFineWaived)) return
    val tone = if (lateFineWaived) StatusMessageTone.INFO else StatusMessageTone.WARNING
    StatusMessageBox(
        tone = tone,
        icon = Icons.Default.Schedule,
        title = if (lateFineWaived) {
            p10Label(isHindi, "विलंब शुल्क माफ़: ${formatIndianRupees(lateFineComputedRupees)}", "Late Fine Waived: ${formatIndianRupees(lateFineComputedRupees)}")
        } else {
            p10Label(isHindi, "देय विलंब शुल्क: ${formatIndianRupees(lateFineComputedRupees)}", "Overdue Late Fine: ${formatIndianRupees(lateFineComputedRupees)}")
        },
        message = if (lateFineWaived) {
            p10Label(isHindi, "माफ़ी का कारण: $waiveReason", "Waive reason: $waiveReason")
        } else if (!canUserWaive) {
            p10Label(
                isHindi,
                "विलंब शुल्क माफ़ करने की अनुमति केवल स्कूल स्वामी/एडमिन को है।",
                "Only Owner / authorized Admin can waive late fine."
            )
        } else {
            p10Label(
                isHindi,
                "बकाया अवधि के अनुसार स्वतः गणना किया गया विलंब शुल्क।",
                "Calculated on overdue net balance per school late fine policy."
            )
        },
        modifier = Modifier
            .fillMaxWidth()
            .testTag("fee_collect_late_fine_banner")
    ) {
        if (canUserWaive) {
            GlassButton(
                text = if (lateFineWaived) {
                    p10Label(isHindi, "माफ़ी हटाएं", "Restore Late Fine")
                } else {
                    p10Label(isHindi, "विलंब शुल्क माफ़ करें", "Waive Late Fine")
                },
                onClick = { if (lateFineWaived) onClearWaive() else onRequestWaiveDialog() },
                variant = GlassButtonVariant.Secondary,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("fee_late_fine_waive_toggle")
            )
        }
    }
}

@Composable
internal fun LateFineWaiveReasonDialog(
    fineRupees: Int,
    initialReason: String,
    isHindi: Boolean,
    onConfirmWaive: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var reason by remember(initialReason) { mutableStateOf(initialReason) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val reasonFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    val formattedFine = com.example.ui.design.formatIndianRupees(fineRupees)

    com.example.ui.design.AppDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, "विलंब शुल्क माफ़ करें ($formattedFine)", "Waive Late Fine ($formattedFine)"),
        confirmLabel = p10Label(isHindi, "माफ़ करें", "Confirm Waive"),
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
        isHindi = isHindi,
        confirmTestTag = "fee_late_fine_waive_confirm_button",
        onConfirm = {
            val trimmed = reason.trim()
            if (trimmed.length < 3) {
                errorMsg = p10Label(
                    isHindi,
                    "माफ़ी का कारण कम से कम 3 अक्षरों का होना आवश्यक है।",
                    "Please enter a waiver reason (at least 3 characters)."
                )
                com.example.ui.design.focusFirstInvalidField(listOf(true to reasonFocus))
            } else {
                onConfirmWaive(trimmed)
            }
        }
    ) {
        Text(
            text = p10Label(
                isHindi,
                "रसीद के ऑडिट रिकॉर्ड में माफ़ी का कारण सुरक्षित रहेगा।",
                "Waiver reason is permanently recorded on the receipt audit snapshot."
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        com.example.ui.design.FormField(
            value = reason,
            onValueChange = {
                reason = it
                errorMsg = null
            },
            label = p10Label(isHindi, "माफ़ी का अनिवार्य कारण *", "Mandatory Waiver Reason *"),
            errorText = errorMsg,
            singleLine = false,
            maxLines = 3,
            focusRequester = reasonFocus,
            fieldTestTag = "fee_late_fine_waive_reason_input",
            isHindi = isHindi
        )
    }
}

@Composable
internal fun PolicyCheckoutBreakdownRows(
    calculation: FeePolicyCalculationResult?,
    isHindi: Boolean
) {
    if (calculation == null) return
    val colors = AppTheme.colors
    if (calculation.siblingDiscountTotalRupees > 0) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = p10Label(isHindi, "भाई-बहन छूट:", "Sibling Discount:"),
                style = MaterialTheme.typography.bodySmall,
                color = colors.positiveAmount
            )
            Text(
                text = "-${formatIndianRupees(calculation.siblingDiscountTotalRupees)}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.positiveAmount
            )
        }
    }
    if (calculation.scholarshipConcessionTotalRupees > 0) {
        val label = calculation.appliedConcessionType?.name.orEmpty().ifBlank {
            p10Label(isHindi, "छात्रवृत्ति व छूट", "Scholarship/Concession")
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "$label:",
                style = MaterialTheme.typography.bodySmall,
                color = colors.positiveAmount
            )
            Text(
                text = "-${formatIndianRupees(calculation.scholarshipConcessionTotalRupees)}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.positiveAmount
            )
        }
    }
    if (calculation.lateFineComputedRupees > 0) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (calculation.lateFineWaivedRupees > 0) {
                    p10Label(
                        isHindi,
                        "विलंब शुल्क (माफ़: ${formatIndianRupees(calculation.lateFineWaivedRupees)}):",
                        "Late Fine (Waived: ${formatIndianRupees(calculation.lateFineWaivedRupees)}):"
                    )
                } else {
                    p10Label(isHindi, "विलंब शुल्क:", "Late Fine:")
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (calculation.lateFineChargedRupees > 0) colors.warningMoneyDue else colors.textSecondary
            )
            Text(
                text = "+${formatIndianRupees(calculation.lateFineChargedRupees)}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = if (calculation.lateFineChargedRupees > 0) colors.warningMoneyDue else colors.textSecondary
            )
        }
    }
    if (calculation.refundableCautionTotalRupees > 0) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = p10Label(isHindi, "वापसी योग्य जमानत शामिल:", "Includes Refundable Caution:"),
                style = MaterialTheme.typography.labelSmall,
                color = colors.primaryAccent
            )
            Text(
                text = formatIndianRupees(calculation.refundableCautionTotalRupees),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.primaryAccent
            )
        }
    }
    HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.35f))
}
