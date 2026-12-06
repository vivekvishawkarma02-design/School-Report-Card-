package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.billing.PlayBillingManager
import com.example.domain.BillingConstants
import com.example.domain.BillingCycleOption
import com.example.domain.OrgPlanStatusSnapshot
import com.example.domain.OrgSubscription
import com.example.domain.OrgSubscriptionStatus
import com.example.domain.PlayBillingUiSnapshot
import com.example.domain.PlaySubscriptionPlanOffer
import com.example.domain.SchoolPlanCatalog
import com.example.domain.SchoolPlanState
import com.example.domain.SchoolPlanTier
import com.example.domain.SubscriptionPricingEngine
import com.example.domain.YearlySavingsSummary
import com.example.ui.designsystem.AdaptiveActionItem
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.designsystem.LocalFloatingBottomBarClearance
import com.example.ui.theme.AppTheme

/**
 * Owner-only School Plans (Set C) & Play subscription screen ("Settings → School Plans").
 * - Strictly NO ads appear on this screen (`AdScreenSurface.SUBSCRIPTION` is forbidden).
 * - Preserves N6/pre-N8 Play Billing cards cleanly; Set C checkout wiring arrives in N8.
 * - Mobile-first stacked layout: zero clipping at 320dp with 1.3x and 1.5x font scales, all targets >= 48.dp.
 * - Non-owners see ONLY an Owner-only notice and current ad-free status line.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SchoolSubscriptionScreen(
    orgName: String,
    isOwner: Boolean,
    isHindi: Boolean,
    isOnline: Boolean,
    subscription: OrgSubscription,
    billingState: PlayBillingUiSnapshot,
    onRefreshOffers: () -> Unit,
    onSubscribePlan: (PlaySubscriptionPlanOffer) -> Unit,
    onRestorePurchase: () -> Unit,
    onOpenPrivacyAndTerms: () -> Unit,
    onToggleLanguage: () -> Unit,
    onBack: () -> Unit,
    planStatus: OrgPlanStatusSnapshot = OrgPlanStatusSnapshot(),
    isRefreshingChildCount: Boolean = false,
    onRefreshChildCount: () -> Unit = {},
    onSelectSetCPlan: (SchoolPlanTier, BillingCycleOption) -> Unit = { _, _ -> }
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val density = LocalDensity.current
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    var selectedBillingCycle by remember { mutableStateOf(BillingCycleOption.MONTHLY) }

    val navBottomInset = with(density) {
        WindowInsets.navigationBars.only(WindowInsetsSides.Bottom).getBottom(this).toDp()
    }
    val bottomClearance = maxOf(navBottomInset, LocalFloatingBottomBarClearance.current)

    LaunchedEffect(isOwner) {
        if (isOwner) {
            onRefreshOffers()
        }
    }

    GlassBackdropCanvas(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(
                title = stringResource(if (isHindi) R.string.school_plan_title_hi else R.string.school_plan_title_en),
                subtitle = stringResource(if (isHindi) R.string.school_plan_subtitle_hi else R.string.school_plan_subtitle_en),
                onNavigationClick = onBack,
                backTestTag = "subscription_back_button",
                adaptiveActions = listOf(
                    AdaptiveActionItem(
                        id = "subscription_lang",
                        label = if (isHindi) "EN" else "हिन्दी",
                        icon = Icons.Default.Translate,
                        testTag = "subscription_language_toggle",
                        onClick = onToggleLanguage
                    )
                )
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(
                        start = spacing.lg,
                        end = spacing.lg,
                        top = spacing.md,
                        bottom = spacing.md + bottomClearance
                    ),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (!isOwner) {
                        NonOwnerSubscriptionStatusCard(
                            orgName = orgName,
                            subscription = subscription,
                            isHindi = isHindi
                        )
                        return@Column
                    }

                    // 1. Current Organisation Plan + Active Child Count Status Card
                    OwnerSubscriptionStatusCard(
                        orgName = orgName,
                        subscription = subscription,
                        planStatus = planStatus,
                        isHindi = isHindi,
                        isRefreshingChildCount = isRefreshingChildCount,
                        onRefreshChildCount = onRefreshChildCount
                    )

                    // 2. Approaching / Over-limit Alert Banner
                    if (planStatus.isApproachingLimit || planStatus.isOverLimit) {
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("plan_limit_alert_card"),
                            tintOverride = if (planStatus.isOverLimit) colors.negativeAmountContainer else colors.warningMoneyDueContainer
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.WarningAmber,
                                    contentDescription = null,
                                    tint = if (planStatus.isOverLimit) colors.negativeAmount else colors.warningMoneyDue,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = stringResource(
                                        if (planStatus.isOverLimit) {
                                            if (isHindi) R.string.school_plan_over_limit_title_hi else R.string.school_plan_over_limit_title_en
                                        } else {
                                            if (isHindi) R.string.school_plan_approaching_title_hi else R.string.school_plan_approaching_title_en
                                        }
                                    ),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Text(
                                text = stringResource(
                                    if (isHindi) R.string.school_plan_over_limit_note_hi else R.string.school_plan_over_limit_note_en
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                    }

                    // 3. Pending Payment / Offline Queued / Live Feedback Banners
                    if (billingState.isPendingPayment) {
                        SubscriptionInfoBanner(
                            icon = Icons.Default.Schedule,
                            title = p10Label(isHindi, "भुगतान लंबित है", "Payment pending"),
                            body = p10Label(
                                isHindi,
                                "Google Play से भुगतान की पुष्टि होते ही पूरे स्कूल के लिए विज्ञापन अपने आप बंद हो जाएंगे।",
                                "As soon as Google Play confirms your payment, ads will turn off automatically for your school."
                            ),
                            testTag = "subscription_pending_banner"
                        )
                    }

                    if (billingState.hasQueuedOfflineVerification) {
                        SubscriptionInfoBanner(
                            icon = Icons.Default.CloudOff,
                            title = p10Label(isHindi, "ऑनलाइन होने पर पुष्टि होगी", "Waiting to verify online"),
                            body = p10Label(
                                isHindi,
                                "आपकी खरीद सुरक्षित है। इंटरनेट जुड़ते ही सर्वर इसकी पुष्टि कर देगा। आप नीचे 'खरीद वापस लाएँ' भी दबा सकते हैं।",
                                "Your purchase is saved. As soon as you are back online it will verify automatically, or tap Restore purchase below."
                            ),
                            testTag = "subscription_offline_queue_banner"
                        )
                    }

                    billingState.statusMessage?.takeIf { it.isNotBlank() }?.let { msg ->
                        SubscriptionInfoBanner(
                            icon = Icons.Default.CheckCircle,
                            title = p10Label(isHindi, "अपडेट", "Update"),
                            body = msg,
                            testTag = "subscription_status_message"
                        )
                    }

                    billingState.errorMessage?.takeIf { it.isNotBlank() }?.let { err ->
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("subscription_error_banner"),
                            tintOverride = colors.negativeAmountContainer
                        ) {
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.negativeAmount
                            )
                        }
                    }

                    // 4. Set C Plans Catalog (5 tiers + Monthly/Yearly toggle)
                    AdaptiveTitleText(
                        text = p10Label(
                            isHindi,
                            "स्कूल प्लान चुनें (सक्रिय बच्चों के अनुसार)",
                            "School Plans (by active children)"
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                        modifier = Modifier.testTag("set_c_plans_header")
                    )

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        GlassChip(
                            label = p10Label(isHindi, "मासिक (Monthly)", "Monthly"),
                            selected = selectedBillingCycle == BillingCycleOption.MONTHLY,
                            onClick = { selectedBillingCycle = BillingCycleOption.MONTHLY },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("plan_billing_monthly_chip")
                        )
                        GlassChip(
                            label = p10Label(isHindi, "वार्षिक (Yearly)", "Yearly"),
                            selected = selectedBillingCycle == BillingCycleOption.YEARLY,
                            onClick = { selectedBillingCycle = BillingCycleOption.YEARLY },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("plan_billing_yearly_chip")
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = colors.secondaryContainer
                    ) {
                        Text(
                            text = stringResource(
                                if (isHindi) R.string.school_plan_yearly_badge_hi else R.string.school_plan_yearly_badge_en
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSecondaryContainer,
                            modifier = Modifier
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                .testTag("set_c_yearly_free_badge")
                        )
                    }

                    Text(
                        text = stringResource(
                            if (isHindi) R.string.school_plan_default_prices_note_hi else R.string.school_plan_default_prices_note_en
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        modifier = Modifier.testTag("set_c_default_price_note")
                    )

                    SchoolPlanTier.entries.forEach { tier ->
                        SetCPlanTierCard(
                            tier = tier,
                            selectedCycle = selectedBillingCycle,
                            isCurrentTier = tier == planStatus.currentPlan,
                            isRecommendedTier = tier == planStatus.recommendedPlan && tier != planStatus.currentPlan,
                            isHindi = isHindi,
                            onSelect = { onSelectSetCPlan(tier, selectedBillingCycle) }
                        )
                    }

                    HorizontalDivider(color = colors.glassSubtleBorder)

                    // 5. What You Get Card (Clear Hindi & English explanation)
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("subscription_benefits_card")
                    ) {
                        AdaptiveTitleText(
                            text = p10Label(
                                isHindi,
                                "पेड प्लान में क्या मिलता है?",
                                "What paid plans include"
                            ),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.textPrimary
                        )
                        BenefitBullet(
                            text = p10Label(
                                isHindi,
                                "स्कूल के हर सदस्य (ओनर, शिक्षक, क्लर्क, स्टाफ) के लिए कोई बैनर विज्ञापन नहीं।",
                                "No banner ads for any member of your school (owner, teachers, clerks, office staff)."
                            )
                        )
                        BenefitBullet(
                            text = p10Label(
                                isHindi,
                                "कोई फुल-स्क्रीन (इंटरस्टीशियल) विज्ञापन नहीं।",
                                "No full-screen (interstitial) ads."
                            )
                        )
                        BenefitBullet(
                            text = p10Label(
                                isHindi,
                                "कोई रिवॉर्ड ऑफर या 'विज्ञापन देखें' बटन नहीं दिखेगा।",
                                "No rewarded offers and no 'Watch an ad' buttons anywhere."
                            )
                        )
                        BenefitBullet(
                            text = p10Label(
                                isHindi,
                                "सभी काम के फ़ीचर (छात्र, फीस, अंक, रिपोर्ट कार्ड, उपस्थिति, टाइमटेबल, वेतन, PDF) हमेशा उपलब्ध रहेंगे।",
                                "All school work features stay 100% usable — existing student, fee, marks & attendance records are never locked."
                            )
                        )
                    }

                    // 6. Existing Play Billing Offer Cards (preserved cleanly for pre-N8 purchases)
                    AdaptiveTitleText(
                        text = p10Label(isHindi, "वर्तमान Google Play सदस्यता", "Current Google Play subscription"),
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                        modifier = Modifier.testTag("subscription_plans_header")
                    )

                    if (billingState.isLoadingProducts) {
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("subscription_loading_card")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                                Text(
                                    text = p10Label(
                                        isHindi,
                                        "Google Play से वर्तमान कीमतें लोड हो रही हैं...",
                                        "Loading live prices from Google Play..."
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textPrimary
                                )
                            }
                        }
                    } else if (billingState.monthlyOffer == null && billingState.yearlyOffer == null) {
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("subscription_plans_unavailable_card")
                        ) {
                            Text(
                                text = if (!isOnline) {
                                    p10Label(
                                        isHindi,
                                        "प्लान और कीमतें देखने के लिए इंटरनेट चालू करें।",
                                        "Connect to the internet to load live prices from Google Play."
                                    )
                                } else if (!billingState.isPlayBillingAvailable) {
                                    p10Label(
                                        isHindi,
                                        "इस डिवाइस पर Google Play Billing उपलब्ध नहीं है।",
                                        "Google Play Billing is not available on this device."
                                    )
                                } else {
                                    p10Label(
                                        isHindi,
                                        "अभी Google Play से प्लान लोड नहीं हो सके। कृपया पुनः प्रयास करें।",
                                        "Plans could not be loaded from Google Play right now. Please try again."
                                    )
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary
                            )
                            GlassButton(
                                text = p10Label(isHindi, "कीमतें फिर से लोड करें", "Reload plans"),
                                onClick = onRefreshOffers,
                                variant = GlassButtonVariant.Secondary,
                                leadingIcon = Icons.Default.Refresh,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("subscription_retry_plans_button")
                            )
                        }
                    } else {
                        billingState.yearlyOffer?.let { yearly ->
                            SubscriptionPlanCard(
                                offer = yearly,
                                isCurrentActivePlan = subscription.suppressesAllAds &&
                                    subscription.plan.equals(BillingConstants.BASE_PLAN_YEARLY, ignoreCase = true),
                                yearlySavings = billingState.yearlySavings,
                                isHindi = isHindi,
                                isBusy = billingState.isVerifyingPurchase,
                                isOnline = isOnline,
                                onSubscribe = { onSubscribePlan(yearly) },
                                testTagPrefix = "plan_yearly"
                            )
                        }
                        billingState.monthlyOffer?.let { monthly ->
                            SubscriptionPlanCard(
                                offer = monthly,
                                isCurrentActivePlan = subscription.suppressesAllAds &&
                                    subscription.plan.equals(BillingConstants.BASE_PLAN_MONTHLY, ignoreCase = true),
                                yearlySavings = null,
                                isHindi = isHindi,
                                isBusy = billingState.isVerifyingPurchase,
                                isOnline = isOnline,
                                onSubscribe = { onSubscribePlan(monthly) },
                                testTagPrefix = "plan_monthly"
                            )
                        }
                    }

                    // 7. Manage Subscription & Restore Purchase Actions (stacked, >= 48.dp)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        GlassButton(
                            text = p10Label(isHindi, "सब्सक्रिप्शन प्रबंधित करें (Google Play)", "Manage subscription"),
                            onClick = { PlayBillingManager.openPlayManageSubscriptions(context) },
                            variant = GlassButtonVariant.Secondary,
                            leadingIcon = Icons.Default.OpenInNew,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("manage_subscription_button")
                        )

                        GlassButton(
                            text = if (billingState.isVerifyingPurchase) {
                                p10Label(isHindi, "पुष्टि हो रही है...", "Verifying purchase...")
                            } else {
                                p10Label(isHindi, "खरीद वापस लाएँ", "Restore purchase")
                            },
                            onClick = onRestorePurchase,
                            enabled = !billingState.isVerifyingPurchase,
                            variant = GlassButtonVariant.Secondary,
                            leadingIcon = if (billingState.isVerifyingPurchase) null else Icons.Default.Refresh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("restore_purchase_button")
                        )
                    }

                    HorizontalDivider(color = colors.glassSubtleBorder)

                    // 8. Required Google Play Subscription Terms + Privacy Policy & Terms links
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("subscription_terms_section"),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = p10Label(isHindi, "सब्सक्रिप्शन की शर्तें", "Subscription terms"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = p10Label(
                                isHindi,
                                "• भुगतान आपके Google Play खाते से लिया जाता है।\n" +
                                    "• अवधि समाप्त होने से पहले रद्द न करने पर सब्सक्रिप्शन अपने आप रिन्यू हो जाता है।\n" +
                                    "• आप कभी भी Google Play → Payments & subscriptions में जाकर इसे रद्द या बदल सकते हैं।\n" +
                                    "• एक खरीद केवल एक ही स्कूल/संस्था के लिए मान्य होती है। ओनर बदलने पर भी अवधि तक लाभ स्कूल के साथ जुड़ा रहता है।\n" +
                                    "• रिफंड Google Play की मानक नीति के अनुसार होते हैं।",
                                "• Payment is charged to your Google Play account.\n" +
                                    "• Subscription renews automatically unless cancelled before the end of the current billing period.\n" +
                                    "• You can cancel or manage anytime in Google Play → Payments & subscriptions.\n" +
                                    "• Each purchase applies to one school organisation only and stays attached to that organisation.\n" +
                                    "• Refunds follow standard Google Play policy."
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )

                        GlassButton(
                            text = p10Label(isHindi, "गोपनीयता नीति और शर्तें", "Privacy Policy & Terms"),
                            onClick = onOpenPrivacyAndTerms,
                            variant = GlassButtonVariant.Text,
                            modifier = Modifier.testTag("subscription_privacy_policy_link")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NonOwnerSubscriptionStatusCard(
    orgName: String,
    subscription: OrgSubscription,
    isHindi: Boolean
) {
    val colors = AppTheme.colors
    val entitled = subscription.suppressesAllAds
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("non_owner_subscription_card"),
        tintOverride = if (entitled) colors.secondaryContainer.copy(alpha = 0.65f) else null
    ) {
        Text(
            text = orgName.ifBlank { p10Label(isHindi, "आपका स्कूल", "Your school") },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary
        )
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
private fun OwnerSubscriptionStatusCard(
    orgName: String,
    subscription: OrgSubscription,
    planStatus: OrgPlanStatusSnapshot,
    isHindi: Boolean,
    isRefreshingChildCount: Boolean,
    onRefreshChildCount: () -> Unit
) {
    val colors = AppTheme.colors
    val entitled = subscription.suppressesAllAds || planStatus.suppressesAllAds
    val dateLabel = remember(subscription.expiresAtMs, planStatus.expiresAtMs) {
        SubscriptionPricingEngine.formatSubscriptionDate(
            subscription.expiresAtMs ?: planStatus.expiresAtMs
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
    val capLabel = planStatus.chipLimitLabel(isHindi)
    val planName = planStatus.currentPlan.displayName(isHindi)

    val detailText = when {
        planStatus.state == SchoolPlanState.TRIAL_7D -> p10Label(
            isHindi,
            "7-दिन का ट्रायल चालू है — सभी पेड क्षमता और विज्ञापन-रहित लाभ सक्रिय हैं। इसके बाद आरंभ (200 तक बच्चे) नियम लागू होंगे।",
            "Your 7-day trial is active — full capacity and ad-free experience are unlocked. After trial, Starter (up to 200 children) applies unless upgraded."
        )
        subscription.status == OrgSubscriptionStatus.ACTIVE && dateLabel.isNotBlank() -> p10Label(
            isHindi,
            "आपके स्कूल के सभी सदस्यों के लिए विज्ञापन बंद हैं। अगला नवीनीकरण: $dateLabel",
            "Ads are off for all members of your school. Next renewal: $dateLabel"
        )
        planStatus.state == SchoolPlanState.ACTIVE_PAID -> p10Label(
            isHindi,
            "आपका स्कूल पेड प्लान पर सक्रिय है और विज्ञापन-रहित है।",
            "Your school is on an active paid plan and ad-free."
        )
        planStatus.state == SchoolPlanState.EXPIRED_GRACE -> p10Label(
            isHindi,
            "ग्रेस अवधि चालू — कृपया भुगतान ठीक करें; विज्ञापन अभी बंद हैं।",
            "Grace period active — update payment in Google Play; ads stay off."
        )
        planStatus.state == SchoolPlanState.EXPIRED -> p10Label(
            isHindi,
            "पेड प्लान अवधि समाप्त हो गई है। पुराने छात्र, शुल्क और अंक पहले की तरह सुरक्षित व संपादन योग्य हैं।",
            "Paid plan period has ended. Existing students, fees & marks remain 100% usable."
        )
        else -> p10Label(
            isHindi,
            "आरंभ (निःशुल्क) प्लान पर 200 तक सक्रिय बच्चे मुफ्त हैं।",
            "Up to 200 active children are included free on Starter."
        )
    }

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("owner_subscription_status_card"),
        tintOverride = if (entitled) colors.secondaryContainer.copy(alpha = 0.65f) else null
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (entitled) Icons.Default.Verified else Icons.Default.WorkspacePremium,
                contentDescription = null,
                tint = if (entitled) colors.secondaryAccent else colors.primaryAccent
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = orgName.ifBlank { p10Label(isHindi, "मेरा स्कूल", "My school") },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Text(
                    text = "$planName • $stateBadge",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (entitled) colors.secondaryAccent else colors.primaryAccent,
                    modifier = Modifier.testTag("owner_subscription_status_badge")
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = p10Label(
                    isHindi,
                    "सक्रिय बच्चे: ${planStatus.activeChildCount} / $capLabel",
                    "Active children: ${planStatus.activeChildCount} / $capLabel"
                ),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
                modifier = Modifier.testTag("owner_active_child_count_text")
            )
            LinearProgressIndicator(
                progress = { planStatus.usageFraction.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .testTag("owner_plan_usage_progress")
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
        }

        Text(
            text = detailText,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )

        GlassButton(
            text = if (isRefreshingChildCount) {
                p10Label(isHindi, "गिनती अपडेट हो रही है...", "Refreshing count...")
            } else {
                p10Label(isHindi, "बच्चों की गिनती रीफ़्रेश करें", "Refresh child count")
            },
            onClick = onRefreshChildCount,
            enabled = !isRefreshingChildCount,
            variant = GlassButtonVariant.Secondary,
            leadingIcon = if (isRefreshingChildCount) null else Icons.Default.Refresh,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("plan_refresh_count_button")
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SetCPlanTierCard(
    tier: SchoolPlanTier,
    selectedCycle: BillingCycleOption,
    isCurrentTier: Boolean,
    isRecommendedTier: Boolean,
    isHindi: Boolean,
    onSelect: () -> Unit
) {
    val colors = AppTheme.colors
    val priceRs = if (selectedCycle == BillingCycleOption.YEARLY) {
        tier.defaultYearlyPriceRs
    } else {
        tier.defaultMonthlyPriceRs
    }
    val formattedPrice = SchoolPlanCatalog.formatPriceRs(priceRs, isHindi)
    val periodSuffix = if (tier.isFreeTier) {
        ""
    } else if (selectedCycle == BillingCycleOption.YEARLY) {
        if (isHindi) " / वर्ष" else " / year"
    } else {
        if (isHindi) " / माह" else " / month"
    }

    val ctaLabel = when {
        isCurrentTier -> p10Label(isHindi, "वर्तमान प्लान", "Current plan")
        tier.isFreeTier -> p10Label(isHindi, "निःशुल्क प्लान", "Starter free plan")
        else -> stringResource(if (isHindi) R.string.school_plan_upgrade_action_hi else R.string.school_plan_upgrade_action_en)
    }

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("set_c_plan_card_${tier.id}"),
        tintOverride = when {
            isCurrentTier -> colors.secondaryContainer.copy(alpha = 0.55f)
            isRecommendedTier -> colors.primaryAccent.copy(alpha = 0.08f)
            else -> null
        },
        borderOverride = when {
            isCurrentTier -> BorderStroke(1.5.dp, colors.secondaryAccent)
            isRecommendedTier -> BorderStroke(1.5.dp, colors.primaryAccent)
            else -> null
        }
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "${tier.nameHi} (${tier.nameEn})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
            if (isCurrentTier) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = colors.secondaryContainer
                ) {
                    Text(
                        text = p10Label(isHindi, "वर्तमान", "Current"),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            if (isRecommendedTier) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = colors.primaryAccent.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = p10Label(isHindi, "सुझावित", "Recommended"),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.primaryAccent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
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
            color = colors.primaryAccent,
            modifier = Modifier.testTag("set_c_plan_price_${tier.id}")
        )

        Text(
            text = if (tier.hasAds) {
                p10Label(isHindi, "विज्ञापन सहित • सभी मुख्य फ़ीचर शामिल", "Includes ads • All core features")
            } else {
                p10Label(isHindi, "पूरा स्कूल विज्ञापन-रहित • प्राथमिकता सपोर्ट", "Ad-free for entire school")
            },
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )

        GlassButton(
            text = ctaLabel,
            onClick = onSelect,
            variant = if (isCurrentTier || tier.isFreeTier) GlassButtonVariant.Secondary else GlassButtonVariant.Primary,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("set_c_plan_cta_${tier.id}")
        )
    }
}

@Composable
private fun SubscriptionPlanCard(
    offer: PlaySubscriptionPlanOffer,
    isCurrentActivePlan: Boolean,
    yearlySavings: YearlySavingsSummary?,
    isHindi: Boolean,
    isBusy: Boolean,
    isOnline: Boolean,
    onSubscribe: () -> Unit,
    testTagPrefix: String
) {
    val colors = AppTheme.colors
    val title = if (offer.isYearly) {
        p10Label(isHindi, "वार्षिक प्लान (Yearly)", "Yearly plan")
    } else {
        p10Label(isHindi, "मासिक प्लान (Monthly)", "Monthly plan")
    }
    val periodLabel = remember(offer.billingPeriodIso, isHindi) {
        SubscriptionPricingEngine.formatBillingPeriodLabel(offer.billingPeriodIso, isHindi)
    }

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("${testTagPrefix}_card"),
        borderOverride = if (offer.isYearly) {
            BorderStroke(1.5.dp, colors.primaryAccent)
        } else null
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary
        )

        Text(
            text = "${offer.formattedPrice} $periodLabel",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = colors.primaryAccent,
            modifier = Modifier.testTag("${testTagPrefix}_price")
        )

        if (offer.isYearly && yearlySavings != null) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = colors.secondaryContainer
            ) {
                Text(
                    text = p10Label(
                        isHindi,
                        "सालाना ${yearlySavings.formattedSavings} बचाएँ (${yearlySavings.savingsPercent}% बचत)",
                        "Save ${yearlySavings.formattedSavings} per year (${yearlySavings.savingsPercent}% off)"
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSecondaryContainer,
                    modifier = Modifier
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                        .testTag("yearly_savings_badge")
                )
            }
        }

        GlassButton(
            text = when {
                isCurrentActivePlan -> p10Label(isHindi, "वर्तमान सक्रिय प्लान", "Current active plan")
                !isOnline -> p10Label(isHindi, "खरीदने के लिए ऑनलाइन हों", "Go online to subscribe")
                else -> p10Label(isHindi, "सब्सक्राइब करें", "Subscribe")
            },
            onClick = onSubscribe,
            enabled = !isBusy && isOnline && !isCurrentActivePlan,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("${testTagPrefix}_subscribe_button")
        )
    }
}

@Composable
private fun SubscriptionInfoBanner(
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
private fun BenefitBullet(text: String) {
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
