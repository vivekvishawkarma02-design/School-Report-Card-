package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.example.domain.TransportPlanDocument
import com.example.domain.TransportPlanPricingConfig
import com.example.ui.design.AppTopBar
import com.example.ui.design.ConfirmDialog
import com.example.ui.design.DesignTokens
import com.example.ui.design.ErrorState
import com.example.ui.design.LocalAppFeedbackHost
import com.example.ui.design.OfflineBanner
import com.example.ui.design.SecondaryButton
import com.example.ui.design.SkeletonList
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassCard
import com.example.ui.theme.AppTheme

/**
 * Lightweight UI summary item for listing each school under an organisation on the School Plan screen.
 */
data class SchoolPlanSchoolItem(
    val schoolName: String,
    val activeChildCount: Int
)

/**
 * Owner-only School Plans (Set C) & Transport (GPS) Plan screen.
 * - Strictly NO ads and NO rewarded-ad ladder cards appear on this screen.
 * - Uses live Google Play prices for the 4 paid Set C products (with standard ₹ display fallback).
 * - Preserves all pricing math, billing SKUs, tier thresholds, and TransportPlanEngine formulas unchanged.
 */
@OptIn(ExperimentalMaterial3Api::class)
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
    activeSchoolName: String = "",
    orgSchools: List<SchoolPlanSchoolItem> = emptyList(),
    transportPlan: TransportPlanDocument? = null,
    transportPlanPricing: TransportPlanPricingConfig = TransportPlanPricingConfig(),
    onOpenChooseTransportPlan: (() -> Unit)? = null,
    onOpenTermsOfService: (() -> Unit)? = null
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val feedback = LocalAppFeedbackHost.current
    val scrollState = rememberScrollState()
    var selectedBillingCycle by remember {
        mutableStateOf(
            BillingConstants.cycleForBasePlanId(planStatus.currentBasePlanId) ?: BillingCycleOption.MONTHLY
        )
    }
    var pendingConfirmEvaluation by remember { mutableStateOf<PlanSwitchEvaluation?>(null) }
    var showAiCallingAddonSheet by remember { mutableStateOf(false) }

    val scrollBottomPadding = com.example.ui.designsystem.rememberScrollBottomPadding()

    if (showAiCallingAddonSheet) {
        AiCallingStudioSheet(
            schoolName = activeSchoolName.ifBlank { orgName.ifBlank { "My School" } },
            isHindi = isHindi,
            onDismiss = { showAiCallingAddonSheet = false }
        )
    }

    val isPaidOrTrial = planStatus.state == SchoolPlanState.TRIAL_7D ||
        planStatus.currentPlan != SchoolPlanTier.AARAMBH ||
        subscription.suppressesAllAds ||
        planStatus.suppressesAllAds

    LaunchedEffect(isOwner) {
        if (isOwner) {
            onRefreshOffers()
        }
    }

    // Surface purchase/restore status and errors consistently via FeedbackHost.
    LaunchedEffect(billingState.statusMessage) {
        billingState.statusMessage?.takeIf { it.isNotBlank() }?.let { msg ->
            feedback?.showSuccess(msg)
        }
    }
    LaunchedEffect(billingState.errorMessage) {
        billingState.errorMessage?.takeIf { it.isNotBlank() }?.let { err ->
            feedback?.showError(err)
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
            p10Label(isHindi, "सालाना", "Yearly")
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

        ConfirmDialog(
            title = stringResource(
                if (isHindi) R.string.school_plan_confirm_title_hi else R.string.school_plan_confirm_title_en
            ),
            message = "${tier.displayName(isHindi)} • ${tier.rangeLabel(isHindi)}\n$cycleText: $priceText",
            consequenceNote = switchExplanation,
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
            onDismiss = { pendingConfirmEvaluation = null },
            dismissLabel = stringResource(
                if (isHindi) R.string.school_plan_confirm_cancel_hi else R.string.school_plan_confirm_cancel_en
            ),
            isHindi = isHindi,
            confirmTestTag = "plan_confirm_proceed_button",
            dismissTestTag = "plan_confirm_cancel_button",
            modifier = Modifier.testTag("plan_purchase_confirm_dialog")
        )
    }

    GlassBackdropCanvas(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
        ) {
            AppTopBar(
                title = stringResource(if (isHindi) R.string.school_plan_title_hi else R.string.school_plan_title_en),
                subtitle = stringResource(if (isHindi) R.string.school_plan_subtitle_hi else R.string.school_plan_subtitle_en),
                onBack = onBack,
                isHindi = isHindi,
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
                    verticalArrangement = Arrangement.spacedBy(16.dp)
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
                        }
                        return@Column
                    }

                    // 1. Current Organisation Plan + Active Child Count ProgressRing Card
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

                    if (isPaidOrTrial) {
                        AdFreeActiveUntilCard(
                            untilMs = subscription.expiresAtMs ?: planStatus.expiresAtMs ?: planStatus.trialEndsAtMs,
                            isHindi = isHindi
                        )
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

                    // 4. School Plans — Segmented Monthly | Yearly + All 5 Tiers
                    AdaptiveTitleText(
                        text = p10Label(isHindi, "स्कूल प्लान चुनें", "Choose a School Plan"),
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                        modifier = Modifier.testTag("set_c_plans_header")
                    )

                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("plan_billing_segmented_row")
                    ) {
                        SegmentedButton(
                            selected = selectedBillingCycle == BillingCycleOption.MONTHLY,
                            onClick = { selectedBillingCycle = BillingCycleOption.MONTHLY },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("plan_billing_monthly_chip")
                        ) {
                            Text(
                                text = p10Label(isHindi, "मासिक", "Monthly"),
                                maxLines = 1
                            )
                        }
                        SegmentedButton(
                            selected = selectedBillingCycle == BillingCycleOption.YEARLY,
                            onClick = { selectedBillingCycle = BillingCycleOption.YEARLY },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("plan_billing_yearly_chip")
                        ) {
                            Text(
                                text = p10Label(isHindi, "सालाना", "Yearly"),
                                maxLines = 1
                            )
                        }
                    }

                    // Show "2 months free" banner ONLY when Yearly is selected (never on Monthly).
                    if (selectedBillingCycle == BillingCycleOption.YEARLY) {
                        Surface(
                            shape = RoundedCornerShape(DesignTokens.Radius.chip),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = stringResource(
                                    if (isHindi) R.string.school_plan_yearly_badge_hi else R.string.school_plan_yearly_badge_en
                                ),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                                    .testTag("set_c_yearly_free_badge")
                            )
                        }
                    }

                    if (billingState.isLoadingProducts) {
                        SkeletonList(
                            count = 3,
                            modifier = Modifier.testTag("subscription_loading_card")
                        )
                    } else {
                        if (!billingState.hasAnyLoadedPlayOffers && !billingState.errorMessage.isNullOrBlank()) {
                            ErrorState(
                                title = p10Label(
                                    isHindi,
                                    "Google Play कीमतें लोड नहीं हो सकीं",
                                    "Could not load Google Play prices"
                                ),
                                message = billingState.errorMessage,
                                onRetry = onRefreshOffers,
                                isHindi = isHindi,
                                modifier = Modifier.testTag("subscription_error_banner")
                            )
                        } else if (!billingState.errorMessage.isNullOrBlank()) {
                            ErrorState(
                                message = billingState.errorMessage,
                                onRetry = onRefreshOffers,
                                isHindi = isHindi,
                                modifier = Modifier.testTag("subscription_error_banner")
                            )
                        }

                        if (!billingState.hasAnyLoadedPlayOffers) {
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
                                TextButton(
                                    onClick = onRefreshOffers,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("subscription_retry_plans_button")
                                ) {
                                    Text(text = p10Label(isHindi, "पुनः लोड", "Reload"))
                                }
                            }
                        }

                        // All 5 School Plan tiers (Aarambh..Aseem), current tier highlighted with 2 dp primary outline.
                        SchoolPlanTier.entries.forEach { tier ->
                            val isCurrentTier = tier == planStatus.currentPlan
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
                                isCurrentTier = isCurrentTier,
                                isRecommendedTier = tier == planStatus.recommendedPlan && !isCurrentTier,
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
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // 5. Transport (GPS) Plan Calculator & Summary
                    SchoolPlanTransportSection(
                        currentTransportPlan = transportPlan,
                        pricing = transportPlanPricing,
                        isHindi = isHindi,
                        onOpenChooseTransportPlan = onOpenChooseTransportPlan
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // 6. Manage Subscription & Restore Purchase Actions
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("suite_plan_features_card"),
                        intensity = com.example.ui.designsystem.GlassIntensity.Subtle
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = p10Label(
                                    isHindi,
                                    "सूट में शामिल क्रॉस-ऐप सुविधाएँ",
                                    "Included Across Main, Parent & Transport Suite"
                                ),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.primaryAccent
                            )
                            Text(
                                text = p10Label(
                                    isHindi,
                                    "• 10 एकीकृत थीम्स, 13 भारतीय भाषाएँ, 520 फीडबैक इफेक्ट्स, स्लाइड चैट व AI पेपर स्टूडियो (A4 1-up/2-up)\n• 3-वर्षीय लोकल .srcarchive बैकअप एडिटर, APAAR/UDISE+, NEP 360° HPC, स्मार्ट प्रॉक्सी व लाइव वीडियो रूम",
                                    "• 10 unified themes, 13 Indian languages, 520 feedback effects, Slide Chat & AI Paper Studio (A4 1-up/2-up)\n• 3-year local .srcarchive backup editor, APAAR/UDISE+, NEP 360° HPC, Smart Proxy & Live Video rooms"
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            val baseCalling = com.example.domain.AiCallingAndSubscriptionEngine.computeSubscriptionQuote(0)
                            val plusOneSlab = com.example.domain.AiCallingAndSubscriptionEngine.computeSubscriptionQuote(1)
                            Text(
                                text = p10Label(
                                    isHindi,
                                    "AI फ़ीस कॉलिंग ऐड-ऑन: ₹${baseCalling.monthlyPriceInr}/माह (${baseCalling.minDailyCalls}–${baseCalling.maxDailyCalls} कॉल/दिन) · प्रत्येक अतिरिक्त +10 कॉल/दिन स्लैब: +₹${com.example.domain.AiCallingAndSubscriptionEngine.EXTRA_SLAB_PRICE_INR}/माह (उदा. ₹${plusOneSlab.monthlyPriceInr}/माह → ${plusOneSlab.minDailyCalls}–${plusOneSlab.maxDailyCalls} कॉल/दिन)।",
                                    "AI Fee Calling Add-On: ₹${baseCalling.monthlyPriceInr}/mo (${baseCalling.minDailyCalls}–${baseCalling.maxDailyCalls} calls/day) · Each extra +10 calls/day slab: +₹${com.example.domain.AiCallingAndSubscriptionEngine.EXTRA_SLAB_PRICE_INR}/mo (e.g. ₹${plusOneSlab.monthlyPriceInr}/mo → ${plusOneSlab.minDailyCalls}–${plusOneSlab.maxDailyCalls} calls/day)."
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textPrimary
                            )
                            SecondaryButton(
                                text = p10Label(isHindi, "AI कॉलिंग स्लैब व कैलकुलेटर खोलें", "Configure AI Calling Slabs & Cost"),
                                onClick = { showAiCallingAddonSheet = true },
                                isHindi = isHindi,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("subscription_ai_calling_addon_button")
                            )
                        }
                    }

                    // 7. Manage Subscription & Restore Purchase Actions
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SecondaryButton(
                            text = p10Label(isHindi, "सब्सक्रिप्शन प्रबंधित करें", "Manage subscription"),
                            onClick = {
                                PlayBillingManager.openPlayManageSubscriptions(
                                    context = context,
                                    productId = planStatus.activeProductId.ifBlank {
                                        billingState.activeOwnedPurchase?.productId
                                    }
                                )
                            },
                            leadingIcon = Icons.Default.OpenInNew,
                            isHindi = isHindi,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("manage_subscription_button")
                        )

                        SecondaryButton(
                            text = if (billingState.isVerifyingPurchase) {
                                p10Label(isHindi, "पुष्टि हो रही है...", "Verifying purchase...")
                            } else {
                                p10Label(isHindi, "खरीद वापस लाएँ", "Restore purchase")
                            },
                            onClick = onRestorePurchase,
                            enabled = !billingState.isVerifyingPurchase,
                            leadingIcon = if (billingState.isVerifyingPurchase) null else Icons.Default.Refresh,
                            isHindi = isHindi,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("restore_purchase_button")
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // 7. Expandable Simple Rules + Full Terms of Service & Privacy Policy
                    SchoolPlanSimpleRulesSection(
                        isHindi = isHindi,
                        onOpenTermsOfService = onOpenTermsOfService ?: onOpenPrivacyAndTerms,
                        onOpenPrivacyPolicy = onOpenPrivacyAndTerms
                    )
                }
            }
        }
    }
}
