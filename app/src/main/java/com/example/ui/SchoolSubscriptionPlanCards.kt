package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.BillingCycleOption
import com.example.domain.OrgPlanStatusSnapshot
import com.example.domain.OrgSubscription
import com.example.domain.OrgSubscriptionStatus
import com.example.domain.PlanSwitchEvaluation
import com.example.domain.PlanSwitchKind
import com.example.domain.PlaySubscriptionPlanOffer
import com.example.domain.SchoolPlanCatalog
import com.example.domain.SchoolPlanState
import com.example.domain.SchoolPlanTier
import com.example.domain.SubscriptionPricingEngine
import com.example.domain.YearlySavingsSummary
import com.example.ui.design.DesignTokens
import com.example.ui.design.InfoCard
import com.example.ui.design.PrimaryButton
import com.example.ui.design.ProgressRing
import com.example.ui.design.SecondaryButton
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.design.formatIndianRupees
import com.example.ui.designsystem.GlassCard
import com.example.ui.theme.AppTheme

@Composable
internal fun NonOwnerSubscriptionStatusCard(
    orgName: String,
    activeSchoolName: String,
    orgSchools: List<SchoolPlanSchoolItem>,
    subscription: OrgSubscription,
    isHindi: Boolean,
    labelledOrgName: String = com.example.ui.designsystem.SchoolIdentityLabels.labelledOrganisationName(orgName, isHindi)
) {
    val colors = AppTheme.colors
    val entitled = subscription.suppressesAllAds
    val singleSchoolLabel = (orgSchools.firstOrNull()?.schoolName ?: activeSchoolName).trim()
    InfoCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("non_owner_subscription_card")
    ) {
        Text(
            text = labelledOrgName,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary,
            modifier = Modifier.testTag("plan_summary_org_label")
        )
        if (orgSchools.size <= 1 && singleSchoolLabel.isNotEmpty()) {
            Text(
                text = com.example.ui.designsystem.SchoolIdentityLabels.labelledSchoolName(singleSchoolLabel, isHindi),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.textSecondary,
                modifier = Modifier.testTag("plan_summary_single_school")
            )
        }
        Text(
            text = stringResource(
                if (isHindi) R.string.school_plan_owner_only_msg_hi else R.string.school_plan_owner_only_msg_en
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            modifier = Modifier.testTag("non_owner_status_line")
        )
        Text(
            text = if (entitled) {
                p10Label(isHindi, "आपका स्कूल विज्ञापन-रहित है।", "Your school is ad-free.")
            } else {
                p10Label(
                    isHindi,
                    "विज्ञापन हटाने के लिए अपने स्कूल ओनर से कहें।",
                    "Ask your school owner to remove ads."
                )
            },
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
    }
}

@Composable
internal fun OwnerSubscriptionStatusCard(
    orgName: String,
    activeSchoolName: String,
    orgSchools: List<SchoolPlanSchoolItem>,
    subscription: OrgSubscription,
    planStatus: OrgPlanStatusSnapshot,
    isHindi: Boolean,
    isRefreshingChildCount: Boolean,
    onRefreshChildCount: () -> Unit,
    labelledOrgName: String = com.example.ui.designsystem.SchoolIdentityLabels.labelledOrganisationName(orgName, isHindi)
) {
    val colors = AppTheme.colors
    val entitled = subscription.suppressesAllAds || planStatus.suppressesAllAds
    val dateLabel = remember(subscription.expiresAtMs, planStatus.expiresAtMs, planStatus.trialEndsAtMs) {
        SubscriptionPricingEngine.formatSubscriptionDate(
            subscription.expiresAtMs ?: planStatus.expiresAtMs ?: planStatus.trialEndsAtMs
        )
    }

    val stateBadge = buildString {
        append(planStatus.state.badgeLabel(isHindi))
        if (planStatus.state == SchoolPlanState.TRIAL_7D && planStatus.trialDaysRemaining > 0) {
            append(
                if (isHindi) " (${planStatus.trialDaysRemaining} दिन शेष)"
                else " (${planStatus.trialDaysRemaining}d left)"
            )
        }
    }
    val statusTone = when (planStatus.state) {
        SchoolPlanState.ACTIVE_PAID, SchoolPlanState.TRIAL_7D -> StatusTone.SUCCESS
        SchoolPlanState.EXPIRED_GRACE -> StatusTone.WARNING
        SchoolPlanState.EXPIRED -> StatusTone.ERROR
        SchoolPlanState.FREE -> StatusTone.INFO
    }
    val ringTone = when {
        planStatus.isOverLimit -> StatusTone.ERROR
        planStatus.isApproachingLimit -> StatusTone.WARNING
        entitled -> StatusTone.SUCCESS
        else -> StatusTone.INFO
    }
    val capLabel = planStatus.chipLimitLabel(isHindi)
    val planName = planStatus.currentPlan.displayName(isHindi)
    val ringLabel = "${planStatus.activeChildCount} / $capLabel"

    val detailText = when {
        planStatus.state == SchoolPlanState.TRIAL_7D -> p10Label(
            isHindi,
            if (dateLabel.isNotBlank()) {
                "7-दिन का ट्रायल चालू है (वैधता: $dateLabel)। इसके बाद आरंभ (200 तक बच्चे) लागू होगा।"
            } else {
                "7-दिन का ट्रायल चालू है। इसके बाद आरंभ (200 तक बच्चे) लागू होगा।"
            },
            if (dateLabel.isNotBlank()) {
                "Your 7-day trial is active (valid until $dateLabel). Starter (up to 200 children) applies afterwards."
            } else {
                "Your 7-day trial is active. Starter (up to 200 children) applies afterwards."
            }
        )
        (subscription.status == OrgSubscriptionStatus.ACTIVE || planStatus.state == SchoolPlanState.ACTIVE_PAID) && dateLabel.isNotBlank() -> p10Label(
            isHindi,
            if (planStatus.autoRenewing || subscription.autoRenewing) {
                "पूरा स्कूल विज्ञापन-रहित है • अगला नवीनीकरण: $dateLabel"
            } else {
                "पूरा स्कूल विज्ञापन-रहित है • समाप्ति तिथि: $dateLabel"
            },
            if (planStatus.autoRenewing || subscription.autoRenewing) {
                "Ad-free for all members • Next renewal: $dateLabel"
            } else {
                "Ad-free for all members • Valid until: $dateLabel"
            }
        )
        planStatus.state == SchoolPlanState.ACTIVE_PAID -> p10Label(
            isHindi,
            "आपका स्कूल पेड प्लान पर सक्रिय है और विज्ञापन-रहित है।",
            "Your school is on an active paid plan and ad-free."
        )
        planStatus.state == SchoolPlanState.EXPIRED_GRACE -> p10Label(
            isHindi,
            "ग्रेस अवधि चालू — कृपया Google Play में भुगतान ठीक करें; विज्ञापन अभी बंद हैं।",
            "Grace period active — update payment in Google Play; ads stay off."
        )
        planStatus.state == SchoolPlanState.EXPIRED -> p10Label(
            isHindi,
            "पेड प्लान अवधि समाप्त हो गई है। पुराने छात्र, शुल्क और अंक पहले की तरह सुरक्षित व संपादन योग्य हैं।",
            "Paid plan period has ended. Existing students, fees & marks remain usable."
        )
        else -> p10Label(
            isHindi,
            "आरंभ (निःशुल्क) प्लान पर 200 तक सक्रिय बच्चे मुफ्त हैं।",
            "Up to 200 active children are included free on Starter."
        )
    }

    InfoCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("owner_subscription_status_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ProgressRing(
                progress = planStatus.usageFraction.coerceIn(0f, 1f),
                label = ringLabel,
                subLabel = p10Label(isHindi, "बच्चे", "children"),
                size = 84.dp,
                strokeWidth = 7.dp,
                tone = ringTone,
                isHindi = isHindi,
                modifier = Modifier.testTag("owner_plan_usage_progress")
            )

            val singleSchoolLabel = (orgSchools.firstOrNull()?.schoolName ?: activeSchoolName).trim()
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = labelledOrgName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    modifier = Modifier.testTag("plan_summary_org_label")
                )
                if (orgSchools.size <= 1 && singleSchoolLabel.isNotEmpty()) {
                    Text(
                        text = com.example.ui.designsystem.SchoolIdentityLabels.labelledSchoolName(singleSchoolLabel, isHindi),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textSecondary,
                        modifier = Modifier.testTag("plan_summary_single_school")
                    )
                }
                StatusChip(
                    label = "$planName • $stateBadge",
                    tone = statusTone,
                    isHindi = isHindi,
                    modifier = Modifier.testTag("owner_subscription_status_badge")
                )
                Text(
                    text = p10Label(
                        isHindi,
                        "सक्रिय बच्चे: ${planStatus.activeChildCount} / $capLabel",
                        "Active children: ${planStatus.activeChildCount} / $capLabel"
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = colors.textSecondary,
                    modifier = Modifier.testTag("owner_active_child_count_text")
                )
            }
        }

        if (orgSchools.size > 1) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("plan_summary_schools_list"),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = p10Label(
                        isHindi,
                        "इस संगठन के स्कूल (${orgSchools.size}):",
                        "Schools in this organisation (${orgSchools.size}):"
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textSecondary
                )
                orgSchools.forEachIndexed { idx, schoolItem ->
                    val displaySchool = com.example.ui.designsystem.SchoolIdentityLabels.schoolDisplayName(
                        schoolItem.schoolName,
                        isHindi
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("plan_summary_school_row_$idx"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "• $displaySchool",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = p10Label(
                                isHindi,
                                "${schoolItem.activeChildCount} सक्रिय",
                                "${schoolItem.activeChildCount} active"
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textSecondary
                        )
                    }
                }
            }
        }

        Text(
            text = detailText,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )

        if (planStatus.isCachedFallback) {
            Text(
                text = p10Label(
                    isHindi,
                    "ऑफ़लाइन/कैश गिनती दिखाई जा रही है।",
                    "Showing cached offline child count."
                ),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary
            )
        }

        // Compact icon-text refresh action instead of a full-width heavy button.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(
                onClick = onRefreshChildCount,
                enabled = !isRefreshingChildCount,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("plan_refresh_count_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isRefreshingChildCount) {
                        p10Label(isHindi, "गिनती अपडेट हो रही है...", "Refreshing count...")
                    } else {
                        p10Label(isHindi, "गिनती रीफ़्रेश करें", "Refresh count")
                    },
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SetCPlanTierCard(
    tier: SchoolPlanTier,
    selectedCycle: BillingCycleOption,
    liveOffer: PlaySubscriptionPlanOffer?,
    yearlySavings: YearlySavingsSummary?,
    switchEvaluation: PlanSwitchEvaluation,
    activeChildCount: Int,
    isCurrentTier: Boolean,
    isRecommendedTier: Boolean,
    isBusy: Boolean,
    isHindi: Boolean,
    onSelect: () -> Unit
) {
    val colors = AppTheme.colors
    val fallbackPriceRs = if (selectedCycle == BillingCycleOption.YEARLY) {
        tier.defaultYearlyPriceRs
    } else {
        tier.defaultMonthlyPriceRs
    }
    val formattedPrice = liveOffer?.formattedPrice ?: SchoolPlanCatalog.formatPriceRs(fallbackPriceRs, isHindi)
    val periodSuffix = when {
        tier.isFreeTier -> ""
        liveOffer != null -> " " + SubscriptionPricingEngine.formatBillingPeriodLabel(liveOffer.billingPeriodIso, isHindi)
        selectedCycle == BillingCycleOption.YEARLY -> if (isHindi) " / वर्ष" else " / year"
        else -> if (isHindi) " / माह" else " / month"
    }

    val isSameExactPlan = switchEvaluation.kind == PlanSwitchKind.SAME_PLAN
    val isBlockedDowngrade = switchEvaluation.kind == PlanSwitchKind.BLOCKED_OVER_LIMIT

    val ctaLabel = when (switchEvaluation.kind) {
        PlanSwitchKind.SAME_PLAN -> p10Label(isHindi, "वर्तमान सक्रिय प्लान", "Current active plan")
        PlanSwitchKind.FREE_TIER -> if (isCurrentTier) {
            p10Label(isHindi, "वर्तमान प्लान", "Current plan")
        } else {
            p10Label(isHindi, "निःशुल्क प्लान", "Starter free plan")
        }
        PlanSwitchKind.BLOCKED_OVER_LIMIT -> p10Label(isHindi, "डाउनग्रेड बंद (सीमा कम है)", "Blocked (below active count)")
        PlanSwitchKind.UPGRADE_IMMEDIATE -> stringResource(
            if (isHindi) R.string.school_plan_upgrade_action_hi else R.string.school_plan_upgrade_action_en
        )
        PlanSwitchKind.DOWNGRADE_DEFERRED -> stringResource(
            if (isHindi) R.string.school_plan_switch_action_hi else R.string.school_plan_switch_action_en
        )
        PlanSwitchKind.NEW_PURCHASE -> stringResource(
            if (isHindi) R.string.school_plan_subscribe_action_hi else R.string.school_plan_subscribe_action_en
        )
    }

    val buttonEnabled = when (switchEvaluation.kind) {
        PlanSwitchKind.SAME_PLAN,
        PlanSwitchKind.BLOCKED_OVER_LIMIT -> false
        PlanSwitchKind.FREE_TIER -> !isCurrentTier
        else -> !isBusy
    }

    val cardBorder = when {
        isCurrentTier -> BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        isRecommendedTier -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.secondary)
        else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    }
    val cardColor = if (isCurrentTier) {
        MaterialTheme.colorScheme.surfaceContainerLow
    } else {
        MaterialTheme.colorScheme.surface
    }

    Surface(
        shape = RoundedCornerShape(DesignTokens.Radius.card),
        color = cardColor,
        border = cardBorder,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("set_c_plan_card_${tier.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(DesignTokens.Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = tier.displayName(isHindi),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                if (isCurrentTier) {
                    StatusChip(
                        label = p10Label(isHindi, "वर्तमान प्लान", "Current plan"),
                        tone = StatusTone.SUCCESS,
                        isHindi = isHindi,
                        modifier = Modifier.testTag("set_c_plan_current_badge_${tier.id}")
                    )
                }
                if (isRecommendedTier && !isCurrentTier) {
                    StatusChip(
                        label = p10Label(isHindi, "सुझावित", "Recommended"),
                        tone = StatusTone.INFO,
                        isHindi = isHindi
                    )
                }
            }

            Text(
                text = tier.rangeLabel(isHindi),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary,
                modifier = Modifier.testTag("set_c_plan_range_${tier.id}")
            )

            Text(
                text = "$formattedPrice$periodSuffix",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("set_c_plan_price_${tier.id}")
            )

            // Show "2 months free" + savings STRICTLY when Yearly is selected on paid tiers (never on Monthly).
            if (selectedCycle == BillingCycleOption.YEARLY && !tier.isFreeTier) {
                val savingsDisplay = yearlySavings?.formattedSavings ?: run {
                    val computedSavingsRs = (tier.defaultMonthlyPriceRs * 12 - tier.defaultYearlyPriceRs)
                        .coerceAtLeast(0)
                    formatIndianRupees(computedSavingsRs)
                }
                Surface(
                    shape = RoundedCornerShape(DesignTokens.Radius.chip),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = p10Label(
                            isHindi,
                            "2 महीने मुफ़्त • सालाना $savingsDisplay बचत",
                            "2 months free • Save $savingsDisplay/yr"
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                            .testTag("yearly_savings_badge_${tier.id}")
                    )
                }
            }

            if (isBlockedDowngrade) {
                Text(
                    text = p10Label(
                        isHindi,
                        "$activeChildCount सक्रिय बच्चों के लिए क्षमता पर्याप्त नहीं है (सीमा ${tier.maxActiveChildren})।",
                        "Not enough capacity for $activeChildCount active children (limit ${tier.maxActiveChildren})."
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.negativeAmount,
                    modifier = Modifier.testTag("set_c_plan_blocked_note_${tier.id}")
                )
            } else {
                Text(
                    text = if (tier.hasAds) {
                        p10Label(isHindi, "विज्ञापन सहित • सभी मुख्य फ़ीचर शामिल", "Includes ads • All core features")
                    } else {
                        p10Label(isHindi, "पूरा स्कूल विज्ञापन-रहित • सभी फ़ीचर", "Ad-free for entire school • All features")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }

            if (isSameExactPlan || isCurrentTier || tier.isFreeTier || isBlockedDowngrade) {
                SecondaryButton(
                    text = ctaLabel,
                    onClick = onSelect,
                    enabled = buttonEnabled,
                    isHindi = isHindi,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("set_c_plan_cta_${tier.id}")
                )
            } else {
                PrimaryButton(
                    text = ctaLabel,
                    onClick = onSelect,
                    enabled = buttonEnabled,
                    isHindi = isHindi,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("set_c_plan_cta_${tier.id}")
                )
            }
        }
    }
}

@Composable
internal fun SubscriptionInfoBanner(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    body: String,
    testTag: String
) {
    val colors = AppTheme.colors
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
        tintOverride = colors.secondaryContainer.copy(alpha = 0.6f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.onSecondaryContainer,
                modifier = Modifier.size(20.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSecondaryContainer
                )
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSecondaryContainer
                )
            }
        }
    }
}

@Composable
internal fun BenefitBullet(text: String) {
    val colors = AppTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = Icons.Default.CheckCircle,
            contentDescription = null,
            tint = colors.primaryAccent,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(16.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            modifier = Modifier.weight(1f)
        )
    }
}

/**
 * Pure filter retained for helper compatibility.
 */
internal fun visibleOtherPlansForStatus(planStatus: OrgPlanStatusSnapshot): List<SchoolPlanTier> {
    val freeChildLimit = SchoolPlanTier.AARAMBH.maxActiveChildren
    return SchoolPlanTier.entries.filter { tier ->
        when {
            tier == planStatus.currentPlan -> false
            tier.isFreeTier -> planStatus.activeChildCount <= freeChildLimit
            else -> true
        }
    }
}

@Composable
internal fun AdFreeActiveUntilCard(
    untilMs: Long?,
    isHindi: Boolean
) {
    val colors = AppTheme.colors
    val dateText = remember(untilMs) {
        SubscriptionPricingEngine.formatSubscriptionDate(untilMs)
    }
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("subscription_ad_free_active_card"),
        tintOverride = colors.secondaryContainer.copy(alpha = 0.55f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Verified,
                contentDescription = null,
                tint = colors.secondaryAccent,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = if (dateText.isNotBlank()) {
                    p10Label(
                        isHindi,
                        "$dateText तक विज्ञापन-रहित सक्रिय",
                        "Ad-free active until $dateText"
                    )
                } else {
                    p10Label(
                        isHindi,
                        "आपके स्कूल के लिए विज्ञापन-रहित सक्रिय है",
                        "Ad-free active for your school"
                    )
                },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
        }
    }
}
