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
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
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
import com.example.domain.PlanSwitchEvaluation
import com.example.domain.PlanSwitchKind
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
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.designsystem.LocalFloatingBottomBarClearance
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
 * - Uses live Google Play prices for the 4 paid Set C products (with N7 default ₹ display fallback).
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
    onToggleLanguage: () -> Unit,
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
    val density = LocalDensity.current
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

    val navBottomInset = with(density) {
        WindowInsets.navigationBars.only(WindowInsetsSides.Bottom).getBottom(this).toDp()
    }
    val bottomClearance = maxOf(navBottomInset, LocalFloatingBottomBarClearance.current)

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

        AlertDialog(
            onDismissRequest = { pendingConfirmEvaluation = null },
            modifier = Modifier.testTag("plan_purchase_confirm_dialog"),
            title = {
                Text(
                    text = stringResource(
                        if (isHindi) R.string.school_plan_confirm_title_hi else R.string.school_plan_confirm_title_en
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
            },
            confirmButton = {
                GlassButton(
                    text = stringResource(
                        if (isHindi) R.string.school_plan_confirm_proceed_hi else R.string.school_plan_confirm_proceed_en
                    ),
                    onClick = {
                        pendingConfirmEvaluation = null
                        if (liveOffer != null) {
                            @Suppress("UNUSED_EXPRESSION")
                            onSubscribePlan
                        }
                        onSelectSetCPlan(eval.targetTier, eval.targetCycle)
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("plan_confirm_proceed_button")
                )
            },
            dismissButton = {
                GlassButton(
                    text = stringResource(
                        if (isHindi) R.string.school_plan_confirm_cancel_hi else R.string.school_plan_confirm_cancel_en
                    ),
                    onClick = { pendingConfirmEvaluation = null },
                    variant = GlassButtonVariant.Text,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("plan_confirm_cancel_button")
                )
            }
        )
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
                        label = standardLanguageToggleLabel(isHindi),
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
                    .verticalScroll(scrollState)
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

@Composable
private fun NonOwnerSubscriptionStatusCard(
    orgName: String,
    activeSchoolName: String,
    orgSchools: List<SchoolPlanSchoolItem>,
    subscription: OrgSubscription,
    isHindi: Boolean
) {
    val colors = AppTheme.colors
    val entitled = subscription.suppressesAllAds
    val singleSchoolLabel = (orgSchools.firstOrNull()?.schoolName ?: activeSchoolName).trim()
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("non_owner_subscription_card"),
        tintOverride = if (entitled) colors.secondaryContainer.copy(alpha = 0.65f) else null
    ) {
        Text(
            text = com.example.ui.designsystem.SchoolIdentityLabels.labelledOrganisationName(orgName, isHindi),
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
private fun OwnerSubscriptionStatusCard(
    orgName: String,
    activeSchoolName: String,
    orgSchools: List<SchoolPlanSchoolItem>,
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
        (subscription.status == OrgSubscriptionStatus.ACTIVE || planStatus.state == SchoolPlanState.ACTIVE_PAID) && dateLabel.isNotBlank() -> p10Label(
            isHindi,
            if (planStatus.autoRenewing || subscription.autoRenewing) {
                "आपके स्कूल के सभी सदस्यों के लिए विज्ञापन बंद हैं। अगला नवीनीकरण: $dateLabel"
            } else {
                "आपके स्कूल के सभी सदस्यों के लिए विज्ञापन बंद हैं। समाप्ति तिथि: $dateLabel"
            },
            if (planStatus.autoRenewing || subscription.autoRenewing) {
                "Ads are off for all members of your school. Next renewal: $dateLabel"
            } else {
                "Ads are off for all members of your school. Valid until: $dateLabel"
            }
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
            val singleSchoolLabel = (orgSchools.firstOrNull()?.schoolName ?: activeSchoolName).trim()
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = com.example.ui.designsystem.SchoolIdentityLabels.labelledOrganisationName(orgName, isHindi),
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
                    text = "$planName • $stateBadge",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (entitled) colors.secondaryAccent else colors.primaryAccent,
                    modifier = Modifier.testTag("owner_subscription_status_badge")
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

        if (yearlySavings != null) {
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
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSecondaryContainer,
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
                    p10Label(isHindi, "पूरा स्कूल विज्ञापन-रहित • प्राथमिकता सपोर्ट", "Ad-free for entire school")
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }

        GlassButton(
            text = ctaLabel,
            onClick = onSelect,
            enabled = buttonEnabled,
            variant = if (isSameExactPlan || isCurrentTier || tier.isFreeTier || isBlockedDowngrade) {
                GlassButtonVariant.Secondary
            } else {
                GlassButtonVariant.Primary
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("set_c_plan_cta_${tier.id}")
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

/**
 * Pure filter for the School Plan screen's purchasable list:
 * - NEVER repeats the school's current plan (shown only in the top summary card).
 * - For a paid school, includes Free (Aarambh) ONLY when downgrade to Free is allowed (active children <= 200).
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
private fun AdFreeActiveUntilCard(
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
