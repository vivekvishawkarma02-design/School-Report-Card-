package com.example.ui

import androidx.lifecycle.viewModelScope
import com.example.billing.PlayBillingErrorCode
import com.example.domain.BillingConstants
import com.example.domain.BillingCycleOption
import com.example.domain.OrgRole
import com.example.domain.PlanSwitchKind
import com.example.domain.PlayOwnedSubscriptionSummary
import com.example.domain.PlaySubscriptionPlanOffer
import com.example.domain.SchoolPlanTier
import com.example.domain.SubscriptionPricingEngine
import com.example.domain.TierPlayOffers
import kotlinx.coroutines.launch

// =========================================================================
// PHASE 16A: ADS WITH AD-FREE TIME ACTIONS
// =========================================================================
fun SchoolViewModel.setDebugSubscriptionSimulation(sim: com.example.domain.DebugSubscriptionSimulation) {
    if (!com.example.BuildConfig.DEBUG) return
    offlinePrefs.setDebugSubscriptionSimulation(sim)
    _debugSubSimulation.value = sim
    if (sim == com.example.domain.DebugSubscriptionSimulation.FORCE_ACTIVE) {
        com.example.ads.AdMobController.clearPreloadedAds()
    }
}

fun SchoolViewModel.setDebugBypassInstallGrace(bypass: Boolean) {
    if (!com.example.BuildConfig.DEBUG) return
    offlinePrefs.setDebugBypassInstallGrace(bypass)
    _debugBypassInstallGrace.value = bypass
}

fun SchoolViewModel.preloadPdfCloseInterstitialIfEligible() {
    val snap = adsUiState.value
    val eligible = snap.pdfCloseInterstitialEligibility(pdfWasFinishedSuccessfully = true).allowed &&
        snap.remoteConfig.adsInterstitialEnabled &&
        snap.canRequestAdsFromConsent
    if (eligible) {
        com.example.ads.AdMobController.preloadInterstitialIfEligible(
            context = appContext,
            eligible = true,
            unitIds = snap.unitIds
        )
    }
}

fun SchoolViewModel.preloadAppOpenIfEligible() {
    val snap = adsUiState.value
    val eligible = !snap.effectiveSubscription.suppressesAllAds &&
        !snap.rewardedState.isAdFreeAt(snap.serverNowMs) &&
        snap.remoteConfig.adsAppOpenEnabled &&
        snap.isOnline &&
        snap.canRequestAdsFromConsent &&
        snap.unitIds.hasAppOpenUnit
    if (eligible) {
        com.example.ads.AdMobController.preloadAppOpenIfEligible(
            context = appContext,
            eligible = true,
            unitIds = snap.unitIds
        )
    }
}

fun SchoolViewModel.onNaturalBreakInterstitial(
    activity: android.app.Activity?,
    reason: com.example.domain.AdNaturalBreakReason,
    isParentFlow: Boolean = false,
    isExitingApp: Boolean = false,
    isTypingOrEditing: Boolean = false,
    isPaymentOrReceiptInProgress: Boolean = false,
    isDialogOrAppLockOpen: Boolean = false
): Boolean {
    val snap = adsUiState.value
    return com.example.ads.AdTriggers.onNaturalBreak(
        reason = reason,
        activity = activity,
        context = appContext,
        adsUiState = snap,
        prefs = offlinePrefs,
        isParentFlow = isParentFlow,
        isExitingApp = isExitingApp,
        isTypingOrEditing = isTypingOrEditing,
        isPaymentOrReceiptInProgress = isPaymentOrReceiptInProgress,
        isDialogOrAppLockOpen = isDialogOrAppLockOpen,
        onShownRecordServerFreq = {
            val nowServer = offlinePrefs.resolveTrustedServerNowMs(
                System.currentTimeMillis(),
                _serverClockOffsetMs.value
            )
            val updatedFreq = _interstitialFreqState.value.recordShownAt(nowServer)
            _interstitialFreqState.value = updatedFreq
            offlinePrefs.saveInterstitialFrequencyState(updatedFreq)
        }
    )
}

fun SchoolViewModel.onFinishedPdfPreviewClosed(activity: android.app.Activity?, pdfWasFinishedSuccessfully: Boolean) {
    if (!pdfWasFinishedSuccessfully) return
    onNaturalBreakInterstitial(
        activity = activity,
        reason = com.example.domain.AdNaturalBreakReason.PDF_SHARED_OR_SAVED_RETURN
    )
}

/**
 * Natural-break interstitial ONLY when returning after finishing a long report / browse-only view.
 */
fun SchoolViewModel.onTaskFinishedReturnFromList(activity: android.app.Activity?) {
    onNaturalBreakInterstitial(
        activity = activity,
        reason = com.example.domain.AdNaturalBreakReason.LONG_REPORT_BACK_OUT
    )
}

fun SchoolViewModel.onMarksScreenLeft(activity: android.app.Activity?) {
    if (!didSaveMarksInCurrentVisit) return
    didSaveMarksInCurrentVisit = false
    onNaturalBreakInterstitial(
        activity = activity,
        reason = com.example.domain.AdNaturalBreakReason.MARKS_SAVED_AND_LEFT
    )
}

fun SchoolViewModel.onDailyAttendanceScreenLeft(activity: android.app.Activity?) {
    if (!didSaveDailyAttendanceInCurrentVisit) return
    didSaveDailyAttendanceInCurrentVisit = false
    onNaturalBreakInterstitial(
        activity = activity,
        reason = com.example.domain.AdNaturalBreakReason.DAILY_ATTENDANCE_SAVED_AND_LEFT
    )
}

fun SchoolViewModel.onResultAnalysisBack(activity: android.app.Activity?) {
    onNaturalBreakInterstitial(
        activity = activity,
        reason = com.example.domain.AdNaturalBreakReason.LONG_REPORT_BACK_OUT
    )
}

fun SchoolViewModel.watchRewardedAdForAdFreeTime(activity: android.app.Activity?) {
    val isHindi = _phase10HindiLabels.value
    val snap = adsUiState.value
    if (!snap.rewardedOfferStatus.canWatchNow) {
        feedbackController.showInfo(
            if (isHindi) "अभी रिवॉर्ड विज्ञापन उपलब्ध नहीं है।"
            else "Rewarded ad is not available right now."
        )
        return
    }
    viewModelScope.launch {
        val ssvNonce = if (snap.isOnline) {
            orgRepo.requestRewardedAdSsvNonce(orgId)
        } else null

        com.example.ads.AdMobController.showRewardedAd(
            activity = activity,
            isOnline = snap.isOnline,
            unitIds = snap.unitIds,
            opaqueSsvNonce = ssvNonce,
            onRewardEarned = {
                viewModelScope.launch {
                    val refreshedOffset = orgRepo.syncServerClockOffset(currentUserId)
                    if (refreshedOffset != null) {
                        offlinePrefs.setLastKnownServerOffsetMs(refreshedOffset)
                        _serverClockOffsetMs.value = refreshedOffset
                    }
                    val serverNow = offlinePrefs.resolveTrustedServerNowMs(
                        System.currentTimeMillis(),
                        _serverClockOffsetMs.value
                    )
                    if (adsUiState.value.remoteConfig.requireServerVerifiedRewards && !ssvNonce.isNullOrBlank()) {
                        com.example.ads.AdMobController.clearPreloadedAds()
                        feedbackController.showSuccess(
                            if (isHindi) "धन्यवाद! विज्ञापन-रहित समय सर्वर से सत्यापित होकर कुछ ही सेकंड में चालू हो जाएगा।"
                            else "Thank you! Your ad-free time is being verified by the server and will activate in a moment."
                        )
                        return@launch
                    }
                    val current = adsUiState.value.rewardedState
                    val nextState = com.example.domain.RewardedLadderEngine.recordCompletedReward(
                        current = current,
                        serverNowMs = serverNow
                    )
                    if (nextState != null) {
                        _localRewardedState.value = nextState
                        offlinePrefs.saveCachedRewardedAdFreeState(currentUserId, orgId, nextState)
                        _adsClockTickMs.value = System.currentTimeMillis()
                        com.example.ads.AdMobController.clearPreloadedAds()
                        val writeRes = orgRepo.recordMemberRewardedAdCompletion(
                            orgId = orgId,
                            uid = currentUserId,
                            updatedState = nextState
                        )
                        val remaining = com.example.domain.RewardedLadderEngine.formatRemainingTime(
                            nextState.remainingAdFreeMs(serverNow),
                            isHindi
                        )
                        if (writeRes.isSuccess) {
                            feedbackController.showSuccess(
                                if (isHindi) "धन्यवाद! अब $remaining तक विज्ञापन-रहित समय चालू है (${nextState.window.countInWindow}/4)।"
                                else "Ad-free time active for $remaining (${nextState.window.countInWindow} of 4 ads)."
                            )
                        } else {
                            feedbackController.showInfo(
                                if (isHindi) "विज्ञापन-रहित समय इस फोन पर चालू है ($remaining); ऑनलाइन होने पर सिंक होगा।"
                                else "Ad-free time active on this phone ($remaining); will sync when online."
                            )
                        }
                    }
                }
            },
            onClosedWithoutReward = {
                feedbackController.showInfo(
                    if (isHindi) "विज्ञापन पूरा नहीं देखा गया — कोई विज्ञापन-रहित समय नहीं जोड़ा गया।"
                    else "Ad closed early — no ad-free time was added."
                )
            },
            onUnavailable = {
                feedbackController.showInfo(
                    if (isHindi) "अभी विज्ञापन उपलब्ध नहीं है। ऐप सामान्य रूप से काम करता रहेगा।"
                    else "No ad available right now. You can continue using the app normally."
                )
            }
        )
    }
}

/**
 * M15: Starts an optional quick-reward video after an interstitial closed normally.
 * Completing the full video sets `adFreeUntil = max(existing, now + quickMinutes)` without
 * advancing or resetting the 4-step ladder, while counting toward the 8/UTC day cap.
 * Closing early grants nothing.
 */
fun SchoolViewModel.watchQuickRewardedAd(
    activity: android.app.Activity?,
    quickMinutes: Int = adsUiState.value.quickRewardOfferMinutes
) {
    val isHindi = _phase10HindiLabels.value
    val snap = adsUiState.value
    val dailyCount = com.example.domain.RewardedLadderEngine.effectiveDailyCount(snap.rewardedState, snap.serverNowMs)
    val allowed = !snap.effectiveSubscription.suppressesAllAds &&
        snap.remoteConfig.globalEnabled &&
        snap.remoteConfig.rewardedAdFreeEnabled &&
        snap.remoteConfig.rewardedQuickEnabled &&
        snap.unitIds.hasRewardedUnit &&
        snap.isOnline &&
        dailyCount < com.example.domain.RewardedLadderEngine.MAX_ADS_PER_DAY
    if (!allowed) {
        feedbackController.showInfo(
            if (isHindi) "अभी रिवॉर्ड विज्ञापन उपलब्ध नहीं है।"
            else "Rewarded ad is not available right now."
        )
        return
    }
    val resolvedQuickMinutes = com.example.domain.RewardedLadderEngine.clampQuickRewardMinutes(quickMinutes)
    viewModelScope.launch {
        val ssvNonce = if (snap.isOnline) {
            orgRepo.requestRewardedAdSsvNonce(orgId)
        } else null

        com.example.ads.AdMobController.showRewardedAd(
            activity = activity,
            isOnline = snap.isOnline,
            unitIds = snap.unitIds,
            opaqueSsvNonce = ssvNonce,
            onRewardEarned = {
                viewModelScope.launch {
                    val refreshedOffset = orgRepo.syncServerClockOffset(currentUserId)
                    if (refreshedOffset != null) {
                        offlinePrefs.setLastKnownServerOffsetMs(refreshedOffset)
                        _serverClockOffsetMs.value = refreshedOffset
                    }
                    val serverNow = offlinePrefs.resolveTrustedServerNowMs(
                        System.currentTimeMillis(),
                        _serverClockOffsetMs.value
                    )
                    if (adsUiState.value.remoteConfig.requireServerVerifiedRewards && !ssvNonce.isNullOrBlank()) {
                        com.example.ads.AdMobController.clearPreloadedAds()
                        feedbackController.showSuccess(
                            if (isHindi) "धन्यवाद! विज्ञापन-रहित समय सर्वर से सत्यापित होकर कुछ ही सेकंड में चालू हो जाएगा।"
                            else "Thank you! Your ad-free time is being verified by the server and will activate in a moment."
                        )
                        return@launch
                    }
                    val current = adsUiState.value.rewardedState
                    val nextState = com.example.domain.RewardedLadderEngine.recordCompletedQuickReward(
                        current = current,
                        serverNowMs = serverNow,
                        quickMinutes = resolvedQuickMinutes
                    )
                    if (nextState != null) {
                        _localRewardedState.value = nextState
                        offlinePrefs.saveCachedRewardedAdFreeState(currentUserId, orgId, nextState)
                        _adsClockTickMs.value = System.currentTimeMillis()
                        com.example.ads.AdMobController.clearPreloadedAds()
                        val writeRes = orgRepo.recordMemberRewardedAdCompletion(
                            orgId = orgId,
                            uid = currentUserId,
                            updatedState = nextState
                        )
                        val remaining = com.example.domain.RewardedLadderEngine.formatRemainingTime(
                            nextState.remainingAdFreeMs(serverNow),
                            isHindi
                        )
                        if (writeRes.isSuccess) {
                            feedbackController.showSuccess(
                                if (isHindi) "धन्यवाद! अब $remaining तक विज्ञापन-रहित समय चालू है।"
                                else "Ad-free time active for $remaining."
                            )
                        } else {
                            feedbackController.showInfo(
                                if (isHindi) "विज्ञापन-रहित समय इस फोन पर चालू है ($remaining); ऑनलाइन होने पर सिंक होगा।"
                                else "Ad-free time active on this phone ($remaining); will sync when online."
                            )
                        }
                    }
                }
            },
            onClosedWithoutReward = {
                feedbackController.showInfo(
                    if (isHindi) "विज्ञापन पूरा नहीं देखा गया — कोई विज्ञापन-रहित समय नहीं जोड़ा गया।"
                    else "Ad closed early — no ad-free time was added."
                )
            },
            onUnavailable = {
                feedbackController.showInfo(
                    if (isHindi) "अभी विज्ञापन उपलब्ध नहीं है। ऐप सामान्य रूप से काम करता रहेगा।"
                    else "No ad available right now. You can continue using the app normally."
                )
            }
        )
    }
}

// =========================================================================
// TASK N8: OWNER GOOGLE PLAY SUBSCRIPTION ACTIONS (5-PLAN SET C)
// =========================================================================
fun SchoolViewModel.dismissLapsedSubscriptionNotice() {
    val marker = adsUiState.value.lapsedNoticeMarkerMs()
    offlinePrefs.setDismissedLapsedNoticeMarker(orgId, marker)
    _dismissedLapsedNoticeMarkerMs.value = marker
}

internal fun localizeBillingError(
    errorCode: PlayBillingErrorCode?,
    sanitizedMessage: String?,
    isHindi: Boolean
): String {
    return when (errorCode) {
        PlayBillingErrorCode.BILLING_UNAVAILABLE ->
            if (isHindi) "इस डिवाइस या Google खाते पर Play Billing उपलब्ध नहीं है।"
            else "Google Play Billing is not available on this device or account."
        PlayBillingErrorCode.OFFLINE_OR_SERVICE_UNAVAILABLE ->
            if (isHindi) "इंटरनेट या Google Play अभी उपलब्ध नहीं है। कृपया थोड़ी देर बाद प्रयास करें।"
            else "No internet connection or Google Play is temporarily unavailable."
        PlayBillingErrorCode.DEVELOPER_ERROR ->
            if (isHindi) "Google Play प्लान सेटअप अभी पूरा नहीं है या प्लान बदला नहीं जा सका।"
            else "Google Play setup is incomplete or could not switch plans right now."
        PlayBillingErrorCode.ITEM_UNAVAILABLE ->
            if (isHindi) "यह प्लान अभी Google Play Console में सक्रिय नहीं है।"
            else "This plan is not yet active in Google Play Console."
        PlayBillingErrorCode.SERVICE_DISCONNECTED ->
            if (isHindi) "Google Play कनेक्शन टूट गया था। कृपया फिर से प्रयास करें।"
            else "Google Play connection was interrupted. Please try again."
        else ->
            sanitizedMessage?.takeIf { it.isNotBlank() }
                ?: if (isHindi) "Google Play अनुरोध पूरा नहीं हो सका। कृपया पुनः प्रयास करें।"
                else "Could not complete Google Play request. Please try again."
    }
}

private fun SchoolViewModel.ensurePlayBillingManager(): com.example.billing.PlayBillingManager {
    playBillingManager?.let { return it }
    val mgr = com.example.billing.PlayBillingManager(
        context = appContext,
        callbacks = object : com.example.billing.PlayBillingCallbacks {
            override fun onConnectionStateChanged(connected: Boolean, billingAvailable: Boolean) {
                _billingUiState.value = _billingUiState.value.copy(
                    isConnected = connected,
                    isPlayBillingAvailable = billingAvailable
                )
            }

            override fun onOffersLoaded(
                offersByTier: Map<SchoolPlanTier, TierPlayOffers>,
                errorCode: PlayBillingErrorCode?,
                sanitizedMessage: String?
            ) {
                val isHindi = _phase10HindiLabels.value
                val errText = if (errorCode != null) {
                    localizeBillingError(errorCode, sanitizedMessage, isHindi)
                } else {
                    null
                }
                _billingUiState.value = _billingUiState.value.copy(
                    isLoadingProducts = false,
                    offersByTier = if (offersByTier.isNotEmpty()) offersByTier else _billingUiState.value.offersByTier,
                    errorMessage = errText
                )
                if (errorCode == PlayBillingErrorCode.DEVELOPER_ERROR || errorCode == PlayBillingErrorCode.BILLING_UNAVAILABLE) {
                    errText?.let { feedbackController.showError(it) }
                }
            }

            override fun onActiveOwnedPurchaseDetected(owned: PlayOwnedSubscriptionSummary?) {
                _billingUiState.value = _billingUiState.value.copy(activeOwnedPurchase = owned)
            }

            override fun onPurchaseCompletedReadyForServer(
                purchase: com.example.billing.PlayPurchaseSnapshot
            ) {
                val isHindi = _phase10HindiLabels.value
                val statusMsg = if (isHindi) {
                    "खरीद की सर्वर से पुष्टि हो रही है..."
                } else {
                    "Verifying purchase with server..."
                }
                _billingUiState.value = _billingUiState.value.copy(
                    isPendingPayment = false,
                    errorMessage = null,
                    statusMessage = statusMsg,
                    activeOwnedPurchase = PlayOwnedSubscriptionSummary(
                        purchaseToken = purchase.purchaseToken,
                        productId = purchase.productId,
                        isAutoRenewing = purchase.isAutoRenewing
                    )
                )
                feedbackController.showInfo(statusMsg)
                verifyPurchaseTokenWithServer(
                    purchaseToken = purchase.purchaseToken,
                    productId = purchase.productId,
                    basePlanId = lastSelectedBasePlanId
                )
            }

            override fun onPurchasePending() {
                val isHindi = _phase10HindiLabels.value
                val msg = if (isHindi) {
                    "भुगतान लंबित है। Google Play से पुष्टि होते ही आपका प्लान सक्रिय हो जाएगा।"
                } else {
                    "Payment is pending. Your school plan will activate as soon as Google Play confirms it."
                }
                _billingUiState.value = _billingUiState.value.copy(
                    isPendingPayment = true,
                    isVerifyingPurchase = false,
                    errorMessage = null,
                    statusMessage = msg
                )
                feedbackController.showInfo(msg)
            }

            override fun onPurchaseCancelled() {
                val isHindi = _phase10HindiLabels.value
                val msg = if (isHindi) {
                    "खरीद रद्द की गई। कोई शुल्क नहीं लिया गया।"
                } else {
                    "Purchase cancelled. You were not charged."
                }
                _billingUiState.value = _billingUiState.value.copy(
                    isVerifyingPurchase = false,
                    statusMessage = msg
                )
                feedbackController.showInfo(msg)
            }

            override fun onPurchaseFlowError(errorCode: PlayBillingErrorCode, sanitizedMessage: String) {
                val isHindi = _phase10HindiLabels.value
                val msg = localizeBillingError(errorCode, sanitizedMessage, isHindi)
                _billingUiState.value = _billingUiState.value.copy(
                    isVerifyingPurchase = false,
                    errorMessage = msg
                )
                feedbackController.showError(msg)
            }

            override fun onRestoredPurchasesFound(
                purchases: List<com.example.billing.PlayPurchaseSnapshot>,
                errorCode: PlayBillingErrorCode?,
                sanitizedMessage: String?
            ) {
                val isHindi = _phase10HindiLabels.value
                if (errorCode != null || sanitizedMessage != null) {
                    val msg = localizeBillingError(errorCode, sanitizedMessage, isHindi)
                    _billingUiState.value = _billingUiState.value.copy(
                        isVerifyingPurchase = false,
                        errorMessage = msg
                    )
                    feedbackController.showError(msg)
                    return
                }
                val activePurchases = purchases.filter {
                    it.purchaseState == com.android.billingclient.api.Purchase.PurchaseState.PURCHASED
                }
                val pendingPurchases = purchases.filter {
                    it.purchaseState == com.android.billingclient.api.Purchase.PurchaseState.PENDING
                }
                if (activePurchases.isNotEmpty()) {
                    val preferred = activePurchases.firstOrNull {
                        it.obfuscatedAccountId == orgId
                    } ?: activePurchases.first()
                    _billingUiState.value = _billingUiState.value.copy(
                        activeOwnedPurchase = PlayOwnedSubscriptionSummary(
                            purchaseToken = preferred.purchaseToken,
                            productId = preferred.productId,
                            isAutoRenewing = preferred.isAutoRenewing
                        )
                    )
                    verifyPurchaseTokenWithServer(
                        purchaseToken = preferred.purchaseToken,
                        productId = preferred.productId,
                        basePlanId = ""
                    )
                } else if (pendingPurchases.isNotEmpty()) {
                    onPurchasePending()
                } else {
                    val queued = offlinePrefs.loadPendingPurchaseVerifications(orgId)
                    if (queued.isNotEmpty()) {
                        flushPendingSubscriptionVerifications()
                    } else {
                        val noneMsg = if (isHindi) {
                            "इस Google Play खाते पर कोई सक्रिय स्कूल सब्सक्रिप्शन नहीं मिला।"
                        } else {
                            "No active school subscription found on this Google Play account."
                        }
                        _billingUiState.value = _billingUiState.value.copy(
                            isVerifyingPurchase = false,
                            activeOwnedPurchase = null,
                            statusMessage = noneMsg
                        )
                        feedbackController.showInfo(noneMsg)
                    }
                }
            }
        }
    )
    playBillingManager = mgr
    return mgr
}

fun SchoolViewModel.refreshSubscriptionOffers() {
    if (!uiState.value.isOwner) return
    _billingUiState.value = _billingUiState.value.copy(
        isLoadingProducts = true,
        errorMessage = null,
        hasQueuedOfflineVerification = offlinePrefs.loadPendingPurchaseVerifications(orgId).isNotEmpty()
    )
    ensurePlayBillingManager().connectAndLoadProducts()
    if (_isOnline.value) {
        flushPendingSubscriptionVerifications()
    }
}

/**
 * Starts a Set C purchase, immediate upgrade, or deferred downgrade after evaluating
 * owner authority, active-child capacity limit, and live Play offers.
 */
fun SchoolViewModel.startSetCPlanPurchase(
    activity: android.app.Activity?,
    targetTier: SchoolPlanTier,
    billingCycle: BillingCycleOption
) {
    val isHindi = _phase10HindiLabels.value
    if (!uiState.value.isOwner) {
        val msg = if (isHindi) "केवल स्कूल ओनर ही प्लान खरीद या बदल सकते हैं।"
        else "Only the school owner can purchase or change a school plan."
        _billingUiState.value = _billingUiState.value.copy(errorMessage = msg)
        feedbackController.showError(msg)
        return
    }

    val planStatus = uiState.value.orgPlanStatus
    val activeOwned = _billingUiState.value.activeOwnedPurchase
    val evaluation = SubscriptionPricingEngine.evaluatePlanSwitch(
        currentTier = planStatus.currentPlan,
        currentState = planStatus.state,
        currentBasePlanId = planStatus.currentBasePlanId,
        targetTier = targetTier,
        targetCycle = billingCycle,
        activeChildCount = planStatus.activeChildCount,
        hasActivePlaySubscription = activeOwned != null
    )

    when (evaluation.kind) {
        PlanSwitchKind.FREE_TIER -> {
            val msg = if (isHindi) {
                "आरंभ (मुफ़्त) प्लान पर लौटने के लिए Google Play में 'सब्सक्रिप्शन प्रबंधित करें' से पेड प्लान रद्द करें।"
            } else {
                "To return to the Starter free plan, cancel your paid subscription via Manage subscription in Google Play."
            }
            _billingUiState.value = _billingUiState.value.copy(statusMessage = msg, errorMessage = null)
            feedbackController.showInfo(msg)
            return
        }
        PlanSwitchKind.SAME_PLAN -> {
            val msg = if (isHindi) "यह प्लान और अवधि पहले से सक्रिय हैं।" else "This plan and billing cycle are already active."
            feedbackController.showInfo(msg)
            return
        }
        PlanSwitchKind.BLOCKED_OVER_LIMIT -> {
            val targetName = targetTier.displayName(isHindi)
            val msg = if (isHindi) {
                "${targetName} की सीमा (${targetTier.maxActiveChildren}) वर्तमान सक्रिय बच्चों (${planStatus.activeChildCount}) से कम है। इस प्लान पर डाउनग्रेड नहीं किया जा सकता।"
            } else {
                "$targetName capacity (${targetTier.maxActiveChildren}) is below your active children count (${planStatus.activeChildCount}). Cannot downgrade below active children."
            }
            _billingUiState.value = _billingUiState.value.copy(errorMessage = msg)
            feedbackController.showError(msg)
            return
        }
        PlanSwitchKind.NEW_PURCHASE,
        PlanSwitchKind.UPGRADE_IMMEDIATE,
        PlanSwitchKind.DOWNGRADE_DEFERRED -> Unit
    }

    if (!_isOnline.value) {
        val msg = if (isHindi) "प्लान खरीदने या बदलने के लिए इंटरनेट चालू करें।"
        else "Please connect to the internet to purchase or change a plan."
        _billingUiState.value = _billingUiState.value.copy(errorMessage = msg)
        feedbackController.showError(msg)
        return
    }

    val offer = _billingUiState.value.offerFor(targetTier, billingCycle)
    if (offer == null) {
        ensurePlayBillingManager().connectAndLoadProducts()
        val msg = if (isHindi) {
            "Google Play से '${targetTier.displayName(true)}' प्लान अभी लोड नहीं हुआ है। कृपया कुछ सेकंड बाद पुनः प्रयास करें।"
        } else {
            "Google Play offer for ${targetTier.displayName(false)} is not loaded yet. Reloading offers — please try again."
        }
        _billingUiState.value = _billingUiState.value.copy(errorMessage = msg)
        feedbackController.showError(msg)
        return
    }

    val oldPurchaseToken = if (evaluation.requiresReplacement) {
        activeOwned?.purchaseToken?.takeIf { it.isNotBlank() }
    } else null

    val currentCycle = BillingConstants.cycleForBasePlanId(planStatus.currentBasePlanId)
    val sameBillingPeriod = currentCycle == null || currentCycle == billingCycle

    lastSelectedBasePlanId = offer.basePlanId
    _billingUiState.value = _billingUiState.value.copy(errorMessage = null, statusMessage = null)
    ensurePlayBillingManager().launchSubscriptionPurchase(
        activity = activity,
        orgId = orgId,
        offer = offer,
        oldPurchaseToken = oldPurchaseToken,
        useDeferredReplacement = evaluation.useDeferredReplacement,
        sameBillingPeriod = sameBillingPeriod
    )
}

fun SchoolViewModel.startOwnerSubscriptionPurchase(
    activity: android.app.Activity?,
    offer: PlaySubscriptionPlanOffer
) {
    val resolved = SubscriptionPricingEngine.resolvePlanFromOffer(offer)
    if (resolved != null) {
        startSetCPlanPurchase(activity, resolved.first, resolved.second)
        return
    }
    val isHindi = _phase10HindiLabels.value
    val msg = if (isHindi) "अमान्य प्लान चयनित हुआ।" else "Unsupported plan offer selected."
    feedbackController.showError(msg)
}

fun SchoolViewModel.restoreOwnerPurchases() {
    val isHindi = _phase10HindiLabels.value
    if (!uiState.value.isOwner) return
    if (!_isOnline.value) {
        val msg = if (isHindi) "खरीद वापस लाने के लिए इंटरनेट चालू करें।"
        else "Please connect to the internet to restore purchases."
        _billingUiState.value = _billingUiState.value.copy(errorMessage = msg)
        feedbackController.showError(msg)
        return
    }
    _billingUiState.value = _billingUiState.value.copy(
        isVerifyingPurchase = true,
        errorMessage = null,
        statusMessage = null
    )
    ensurePlayBillingManager().queryActivePurchasesForRestore()
}

private fun sanitizeServerVerificationError(rawMessage: String, isHindi: Boolean): String {
    val lower = rawMessage.lowercase()
    return when {
        lower.contains("already claimed by another organisation") || lower.contains("already_exists") ->
            if (isHindi) "यह Google Play सब्सक्रिप्शन पहले से किसी दूसरे स्कूल से जुड़ा है।"
            else "This Google Play subscription is already linked to another school."
        lower.contains("another organisation") || lower.contains("permission_denied") || lower.contains("owner") ->
            if (isHindi) "केवल सक्रिय स्कूल ओनर ही इस खरीद को इस स्कूल से जोड़ सकते हैं।"
            else "Only the active school owner can verify this purchase for this school."
        lower.contains("pending") ->
            if (isHindi) "भुगतान अभी Google Play पर लंबित है। पुष्टि होते ही यह अपने आप सक्रिय हो जाएगा।"
            else "Payment is still pending confirmation on Google Play."
        lower.contains("invalid_argument") || lower.contains("unsupported") || lower.contains("package") ->
            if (isHindi) "खरीद का विवरण मान्य नहीं पाया गया।"
            else "Purchase details could not be validated."
        else ->
            if (isHindi) "सर्वर से अभी संपर्क नहीं हो सका। आपकी खरीद सुरक्षित है और नेटवर्क मिलते ही फिर से सत्यापित होगी।"
            else "Could not reach the verification server right now. Your purchase is saved and will retry automatically when online."
    }
}

private fun SchoolViewModel.verifyPurchaseTokenWithServer(
    purchaseToken: String,
    productId: String,
    basePlanId: String
) {
    val isHindi = _phase10HindiLabels.value
    val pendingItem = com.example.domain.PendingPurchaseVerification(
        orgId = orgId,
        purchaseToken = purchaseToken,
        productId = productId,
        basePlanId = basePlanId,
        queuedAtMs = System.currentTimeMillis()
    )

    if (!_isOnline.value) {
        offlinePrefs.savePendingPurchaseVerification(pendingItem)
        val offlineMsg = if (isHindi) {
            "खरीद सुरक्षित कर ली गई है। ऑनलाइन होते ही सर्वर से पुष्टि हो जाएगी।"
        } else {
            "Purchase saved. It will verify with the server automatically once you are back online."
        }
        _billingUiState.value = _billingUiState.value.copy(
            isVerifyingPurchase = false,
            hasQueuedOfflineVerification = true,
            errorMessage = null,
            statusMessage = offlineMsg
        )
        feedbackController.showInfo(offlineMsg)
        return
    }

    viewModelScope.launch {
        _billingUiState.value = _billingUiState.value.copy(
            isVerifyingPurchase = true,
            errorMessage = null
        )
        val result = orgRepo.verifyPlaySubscriptionWithServer(
            orgId = orgId,
            purchaseToken = purchaseToken,
            productId = productId,
            basePlanId = basePlanId,
            packageName = appContext.packageName
        )
        result.onSuccess { verifiedSub ->
            offlinePrefs.removePendingPurchaseVerification(orgId, purchaseToken)
            offlinePrefs.setCachedOrgSubscription(orgId, verifiedSub)
            if (verifiedSub.suppressesAllAds) {
                com.example.ads.AdMobController.clearPreloadedAds()
            }
            playBillingManager?.acknowledgePurchaseIfNeeded(purchaseToken)

            // Read authoritative server doc organisations/{orgId}/subscription/current once
            val freshPlanDoc = orgRepo.fetchOrgPlanDocument(orgId).getOrNull()
            if (freshPlanDoc != null) {
                _orgPlanDoc.value = freshPlanDoc
                offlinePrefs.setCachedOrgPlanDocument(orgId, freshPlanDoc)
            }

            val isOver = freshPlanDoc?.overLimit == true
            val successMsg = when {
                isOver -> if (isHindi) {
                    "सब्सक्रिप्शन सक्रिय है और विज्ञापन बंद हैं, लेकिन सक्रिय बच्चे चुने गए प्लान की सीमा से अधिक हैं।"
                } else {
                    "Subscription active and ads are off, but active children exceed this plan's limit."
                }
                verifiedSub.suppressesAllAds -> if (isHindi) {
                    "सत्यापन पूरा हुआ! आपका स्कूल प्लान सक्रिय है और सभी सदस्यों के लिए विज्ञापन बंद हैं।"
                } else {
                    "Verified! Your school plan is active and ads are removed for everyone."
                }
                else -> if (isHindi) {
                    "सब्सक्रिप्शन स्थिति अपडेट की गई (${verifiedSub.status.wireValue})।"
                } else {
                    "Subscription status updated (${verifiedSub.status.wireValue})."
                }
            }
            _billingUiState.value = _billingUiState.value.copy(
                isVerifyingPurchase = false,
                isPendingPayment = false,
                hasQueuedOfflineVerification = offlinePrefs.loadPendingPurchaseVerifications(orgId).isNotEmpty(),
                errorMessage = null,
                statusMessage = successMsg
            )
            if (verifiedSub.suppressesAllAds) {
                feedbackController.showSuccess(successMsg)
            } else {
                feedbackController.showInfo(successMsg)
            }
        }.onFailure { err ->
            val msg = err.message.orEmpty()
            val isPermanentRejection = msg.contains("ALREADY_EXISTS", ignoreCase = true) ||
                msg.contains("another organisation", ignoreCase = true) ||
                msg.contains("PERMISSION_DENIED", ignoreCase = true) ||
                msg.contains("INVALID_ARGUMENT", ignoreCase = true)
            if (isPermanentRejection) {
                offlinePrefs.removePendingPurchaseVerification(orgId, purchaseToken)
            } else {
                offlinePrefs.savePendingPurchaseVerification(pendingItem)
            }
            val cleanMsg = sanitizeServerVerificationError(msg, isHindi)
            _billingUiState.value = _billingUiState.value.copy(
                isVerifyingPurchase = false,
                hasQueuedOfflineVerification = offlinePrefs.loadPendingPurchaseVerifications(orgId).isNotEmpty(),
                errorMessage = cleanMsg
            )
            feedbackController.showError(cleanMsg)
        }
    }
}

fun SchoolViewModel.flushPendingSubscriptionVerifications() {
    if (!_isOnline.value) return
    val member = _ownMember.value
    if (member != null && member.orgRole != OrgRole.OWNER) return
    val queued = offlinePrefs.loadPendingPurchaseVerifications(orgId)
    if (queued.isEmpty()) {
        if (_billingUiState.value.hasQueuedOfflineVerification) {
            _billingUiState.value = _billingUiState.value.copy(hasQueuedOfflineVerification = false)
        }
        return
    }
    val first = queued.first()
    verifyPurchaseTokenWithServer(
        purchaseToken = first.purchaseToken,
        productId = first.productId,
        basePlanId = first.basePlanId
    )
}
