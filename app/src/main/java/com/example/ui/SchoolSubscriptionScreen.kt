package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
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
import com.example.domain.PlanSwitchEvaluation
import com.example.domain.PlanSwitchKind
import com.example.domain.PlayBillingUiSnapshot
import com.example.domain.PlaySubscriptionPlanOffer
import com.example.domain.SchoolPlanCatalog
import com.example.domain.SchoolPlanState
import com.example.domain.SchoolPlanTier
import com.example.domain.SubscriptionPricingEngine
import com.example.ui.design.AppDialog
import com.example.ui.design.OfflineBanner
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.theme.AppTheme
import kotlinx.coroutines.launch

/**
 * Lightweight UI summary item for listing each school under an organisation on the School Plan screen.
 */
data class SchoolPlanSchoolItem(
    val schoolName: String,
    val activeChildCount: Int
)

/**
 * Owner-only School Plans (Set C) & Play Billing screen ("Settings → School Plans").
 * - Strictly NO ads appear on this screen (`AdScreenSurface.SUBSCRIPTION` is forbidden).
 * - Uses live Google Play prices for the 4 paid Set C products (with default ₹ display fallback).
 * - Enforces active-child limit checks (blocks downgrades below active children) and asks
 *   explicit Owner confirmation before launching Play upgrade/downgrade/new-purchase sheets.
 * - Mobile-first stacked layout: zero clipping at 320dp with 1.3x+ font scales, all targets >= 48.dp.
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
    onSubscribePlan: (PlaySubscriptionPlanOffer) -> Unit = {},
    onRestorePurchase: () -> Unit,
    onOpenPrivacyAndTerms: () -> Unit,
    onToggleLanguage: () -> Unit = {},
    onBack: () -> Unit,
    planStatus: OrgPlanStatusSnapshot = OrgPlanStatusSnapshot(),
    isRefreshingChildCount: Boolean = false,
    onRefreshChildCount: () -> Unit = {},
    onSelectSetCPlan: (SchoolPlanTier, BillingCycleOption) -> Unit = { _, _ -> },
    adsUiState: AdsUiState = AdsUiState(),
    onWatchRewardedAd: () -> Unit = {},
    activeSchoolName: String = "",
    orgSchools: List<SchoolPlanSchoolItem> = emptyList()
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val scrollState = rememberScrollState()
    val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()
    var plansSectionTopPx by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var selectedBillingCycle by remember {
        mutableStateOf(
            BillingConstants.cycleForBasePlanId(planStatus.currentBasePlanId) ?: BillingCycleOption.MONTHLY
        )
    }
    var pendingConfirmEvaluation by remember { mutableStateOf<PlanSwitchEvaluation?>(null) }

    val scrollBottomPadding = com.example.ui.designsystem.rememberScrollBottomPadding()

    val isPaidOrTrial = planStatus.state == SchoolPlanState.TRIAL_7D ||
        planStatus.currentPlan != SchoolPlanTier.AARAMBH ||
        subscription.suppressesAllAds ||
        planStatus.suppressesAllAds

    val otherPlans = remember(planStatus.currentPlan, planStatus.activeChildCount) {
        visibleOtherPlansForStatus(planStatus)
    }

    LaunchedEffect(isOwner) {
        if (isOwner) {
            onRefreshOffers()
        }
    }

    pendingConfirmEvaluation?.let { eval ->
        val tier = eval.targetTier
        val liveOffer = billingState.offerFor(tier, eval.targetCycle)
        val fallbackRs = if (eval.targetCycle == BillingCycleOption.YEARLY) {
            tier.defaultYearlyPriceRs
        } else {
            tier.defaultMonthlyPriceRs
        }
        val priceText = liveOffer?.formattedPrice ?: SchoolPlanCatalog.formatPriceRs(fallbackRs, isHindi)
        val cycleText = if (eval.targetCycle == BillingCycleOption.YEARLY) {
            p10Label(isHindi, "वार्षिक", "Yearly")
        } else {
            p10Label(isHindi, "मासिक", "Monthly")
        }
        val switchExplanation = when (eval.kind) {
            PlanSwitchKind.UPGRADE_IMMEDIATE -> p10Label(
                isHindi,
                "तुरंत अपग्रेड: नई क्षमता तुरंत चालू होगी और Google Play शेष अवधि की कीमत समायोजित करेगा।",
                "Immediate upgrade: higher limit activates immediately and Google Play prorates your remaining balance."
            )
            PlanSwitchKind.DOWNGRADE_DEFERRED -> p10Label(
                isHindi,
                "अगले नवीनीकरण से बदलाव: आपकी वर्तमान अवधि पूरी होने तक मौजूदा प्लान चालू रहेगा, उसके बाद नया प्लान लागू होगा।",
                "Takes effect on next renewal: you keep your current plan until the billing period ends, then switch at renewal."
            )
            else -> p10Label(
                isHindi,
                "Google Play से भुगतान होगा और रद्द न करने तक यह अवधि अनुसार अपने आप रिन्यू होगा।",
                "Payment is handled securely by Google Play and renews automatically unless cancelled."
            )
        }

        AppDialog(
            onDismissRequest = { pendingConfirmEvaluation = null },
            title = stringResource(
                if (isHindi) R.string.school_plan_confirm_title_hi else R.string.school_plan_confirm_title_en
            ),
            confirmLabel = stringResource(
                if (isHindi) R.string.school_plan_confirm_proceed_hi else R.string.school_plan_confirm_proceed_en
            ),
            onConfirm = {
                pendingConfirmEvaluation = null
                if (liveOffer != null) {
                    @Suppress("UNUSED_EXPRESSION")
                    onSubscribePlan
                }
                onSelectSetCPlan(eval.targetTier, eval.targetCycle)
            },
            dismissLabel = stringResource(
                if (isHindi) R.string.school_plan_confirm_cancel_hi else R.string.school_plan_confirm_cancel_en
            ),
            onDismiss = { pendingConfirmEvaluation = null },
            isHindi = isHindi,
            confirmTestTag = "plan_confirm_proceed_button",
            dismissTestTag = "plan_confirm_cancel_button",
            modifier = Modifier.testTag("plan_purchase_confirm_dialog")
        ) {
            Text(
                text = "${tier.nameHi} (${tier.nameEn}) • ${tier.rangeLabel(isHindi)}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "$cycleText: $priceText",
                style = MaterialTheme.typography.titleSmall,
                color = colors.primaryAccent,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = switchExplanation,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
    }

    GlassBackdropCanvas(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(
                title = stringResource(if (isHindi) R.string.school_plan_title_hi else R.string.school_plan_title_en),
                subtitle = stringResource(if (isHindi) R.string.school_plan_subtitle_hi else R.string.school_plan_subtitle_en),
                onNavigationClick = onBack,
                backTestTag = "subscription_back_button"
            )

            OfflineBanner(isOffline = !isOnline, isHindi = isHindi)

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .padding(
                        start = spacing.lg,
                        end = spacing.lg,
                        top = spacing.md,
                        bottom = scrollBottomPadding
                    ),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    val labelledOrgName = com.example.ui.designsystem.SchoolIdentityLabels.labelledOrganisationName(
                        orgName,
                        isHindi
                    )
                    if (!isOwner) {
                        NonOwnerSubscriptionStatusCard(
                            orgName = orgName,
                            labelledOrgName = labelledOrgName,
                            activeSchoolName = activeSchoolName,
                            orgSchools = orgSchools,
                            subscription = subscription,
                            isHindi = isHindi
                        )
                        if (isPaidOrTrial) {
                            AdFreeActiveUntilCard(
                                untilMs = subscription.expiresAtMs ?: planStatus.expiresAtMs ?: planStatus.trialEndsAtMs,
                                isHindi = isHindi
                            )
                        } else if (adsUiState.rewardedOfferStatus.visible) {
                            RewardedAdFreeCard(
                                offerStatus = adsUiState.rewardedOfferStatus,
                                isHindi = isHindi,
                                isRewardedLoading = adsUiState.isRewardedLoading,
                                onWatchConfirmed = onWatchRewardedAd,
                                testTagPrefix = "subscription_rewarded"
                            )
                        }
                        return@Column
                    }

                    // 1. Current Organisation Plan + Active Child Count Status Card
                    OwnerSubscriptionStatusCard(
                        orgName = orgName,
                        labelledOrgName = labelledOrgName,
                        activeSchoolName = activeSchoolName,
                        orgSchools = orgSchools,
                        subscription = subscription,
                        planStatus = planStatus,
                        isHindi = isHindi,
                        isRefreshingChildCount = isRefreshingChildCount,
                        onRefreshChildCount = onRefreshChildCount
                    )

                    // 1b. Get ad-free section (FREE plan & not in trial) OR Ad-free active until card (paid/trial)
                    if (isPaidOrTrial) {
                        AdFreeActiveUntilCard(
                            untilMs = subscription.expiresAtMs ?: planStatus.expiresAtMs ?: planStatus.trialEndsAtMs,
                            isHindi = isHindi
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("subscription_get_ad_free_section"),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AdaptiveTitleText(
                                text = p10Label(isHindi, "विज्ञापन हटाएँ", "Get ad-free"),
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary
                            )
                            GlassCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("subscription_upgrade_choice_card"),
                                intensity = GlassIntensity.Subtle
                            ) {
                                Text(
                                    text = p10Label(
                                        isHindi,
                                        "1. पूरे स्कूल के लिए पेड प्लान लें — सभी सदस्यों के लिए विज्ञापन हमेशा के लिए बंद।",
                                        "1. Upgrade to a paid plan — remove ads permanently for every member of your school."
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                                GlassButton(
                                    text = p10Label(isHindi, "पेड प्लान देखें", "Upgrade to a paid plan"),
                                    onClick = {
                                        coroutineScope.launch {
                                            scrollState.animateScrollTo(plansSectionTopPx.coerceAtLeast(0))
                                        }
                                    },
                                    variant = GlassButtonVariant.Primary,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("subscription_upgrade_scroll_button")
                                )
                            }
                            if (adsUiState.rewardedOfferStatus.visible) {
                                RewardedAdFreeCard(
                                    offerStatus = adsUiState.rewardedOfferStatus,
                                    isHindi = isHindi,
                                    isRewardedLoading = adsUiState.isRewardedLoading,
                                    onWatchConfirmed = onWatchRewardedAd,
                                    testTagPrefix = "subscription_rewarded"
                                )
                            }
                        }
                    }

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

                    // 3. Verifying / Pending Payment / Offline Queued / Live Feedback Banners
                    if (billingState.isVerifyingPurchase) {
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("subscription_verifying_card")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                com.example.ui.designsystem.LogoLoadingInline(
                                    size = 24.dp,
                                    isHindi = isHindi
                                )
                                Text(
                                    text = p10Label(
                                        isHindi,
                                        "सर्वर से खरीद की पुष्टि हो रही है...",
                                        "Verifying your purchase with server..."
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textPrimary
                                )
                            }
                        }
                    }

                    if (billingState.isPendingPayment) {
                        SubscriptionInfoBanner(
                            icon = Icons.Default.Schedule,
                            title = p10Label(isHindi, "भुगतान लंबित है", "Payment pending"),
                            body = p10Label(
                                isHindi,
                                "Google Play से भुगतान की पुष्टि होते ही पूरे स्कूल के लिए विज्ञापन अपने आप बंद हो जाएंगे और नया प्लान सक्रिय हो जाएगा।",
                                "As soon as Google Play confirms your payment, your plan activates and ads turn off automatically."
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

                    // 4. Other Available Plans (never repeats the school's current plan)
                    AdaptiveTitleText(
                        text = p10Label(
                            isHindi,
                            if (planStatus.currentPlan.isFreeTier) "पेड प्लान चुनें" else "अन्य स्कूल प्लान",
                            if (planStatus.currentPlan.isFreeTier) "Upgrade Plans" else "Other School Plans"
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                        modifier = Modifier
                            .onGloballyPositioned { coords ->
                                plansSectionTopPx = coords.positionInParent().y.toInt()
                            }
                            .testTag("set_c_plans_header")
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
                        shape = RoundedCornerShape(AppTheme.radii.sm),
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
                                com.example.ui.designsystem.LogoLoadingInline(
                                    size = 24.dp,
                                    isHindi = isHindi
                                )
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
                    } else if (!billingState.hasAnyLoadedPlayOffers) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("set_c_default_price_note"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = p10Label(
                                    isHindi,
                                    "मानक मूल्य दिखाए जा रहे हैं; चेकआउट पर Google Play पुष्टि करेगा।",
                                    "Showing standard prices; Google Play will confirm at checkout."
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                modifier = Modifier.weight(1f)
                            )
                            GlassButton(
                                text = p10Label(isHindi, "पुनः लोड", "Reload"),
                                onClick = onRefreshOffers,
                                variant = GlassButtonVariant.Text,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("subscription_retry_plans_button")
                            )
                        }
                    }

                    otherPlans.forEach { tier ->
                        val tierOffers = billingState.offersByTier[tier]
                        val liveOffer = tierOffers?.offerFor(selectedBillingCycle)
                        val yearlySavings = if (selectedBillingCycle == BillingCycleOption.YEARLY) {
                            tierOffers?.yearlySavings
                        } else {
                            null
                        }
                        val switchEval = SubscriptionPricingEngine.evaluatePlanSwitch(
                            currentTier = planStatus.currentPlan,
                            currentState = planStatus.state,
                            currentBasePlanId = planStatus.currentBasePlanId,
                            targetTier = tier,
                            targetCycle = selectedBillingCycle,
                            activeChildCount = planStatus.activeChildCount,
                            hasActivePlaySubscription = billingState.activeOwnedPurchase != null
                        )
                        SetCPlanTierCard(
                            tier = tier,
                            selectedCycle = selectedBillingCycle,
                            liveOffer = liveOffer,
                            yearlySavings = yearlySavings,
                            switchEvaluation = switchEval,
                            activeChildCount = planStatus.activeChildCount,
                            isCurrentTier = false,
                            isRecommendedTier = tier == planStatus.recommendedPlan && tier != planStatus.currentPlan,
                            isBusy = billingState.isVerifyingPurchase,
                            isHindi = isHindi,
                            onSelect = {
                                if (switchEval.kind == PlanSwitchKind.FREE_TIER) {
                                    onSelectSetCPlan(tier, selectedBillingCycle)
                                } else {
                                    pendingConfirmEvaluation = switchEval
                                }
                            }
                        )
                    }

                    HorizontalDivider(color = colors.glassSubtleBorder)

                    // 5. What Paid Plans Include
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

                    // 6. Manage Subscription & Restore Purchase Actions (stacked, >= 48.dp)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        GlassButton(
                            text = p10Label(isHindi, "सब्सक्रिप्शन प्रबंधित करें (Google Play)", "Manage subscription"),
                            onClick = {
                                PlayBillingManager.openPlayManageSubscriptions(
                                    context = context,
                                    productId = planStatus.activeProductId.ifBlank {
                                        billingState.activeOwnedPurchase?.productId
                                    }
                                )
                            },
                            variant = GlassButtonVariant.Secondary,
                            leadingIcon = Icons.Default.OpenInNew,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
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
                                .heightIn(min = 48.dp)
                                .testTag("restore_purchase_button")
                        )
                    }

                    HorizontalDivider(color = colors.glassSubtleBorder)

                    // 7. Required Google Play Subscription Terms + Privacy Policy & Terms links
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
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("subscription_privacy_policy_link")
                        )
                    }
                }
            }
        }
    }
}
