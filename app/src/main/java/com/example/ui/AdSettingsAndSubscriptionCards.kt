package com.example.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.ads.AdMobController
import com.example.ads.findActivityOrNull
import com.example.domain.DebugSubscriptionSimulation
import com.example.domain.OrgPlanStatusSnapshot
import com.example.domain.OrgSubscription
import com.example.domain.OrgSubscriptionStatus
import com.example.domain.RewardedLadderEngine
import com.example.domain.RewardedOfferStatus
import com.example.domain.SubscriptionPricingEngine
import com.example.ui.designsystem.AdaptiveActionItem
import com.example.ui.designsystem.AdaptiveActionRow
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.theme.AppTheme

/**
 * Organisation-level subscription entry card shown in Settings.
 * - For OWNER: opens the dedicated "Remove ads for my school" subscription screen.
 * - For non-OWNER members: displays ONLY a plain status line ("Your school is ad-free" or "Ask your school owner to remove ads").
 */
@Composable
fun RemoveAdsForEveryoneCard(
    effectiveSubscription: OrgSubscription,
    isOwner: Boolean,
    isHindi: Boolean,
    modifier: Modifier = Modifier,
    onOpenSubscriptionScreen: (() -> Unit)? = null,
    planStatus: OrgPlanStatusSnapshot? = null,
    rewardedOfferStatus: RewardedOfferStatus? = null
) {
    val colors = AppTheme.colors
    val isEntitled = effectiveSubscription.suppressesAllAds
    val dateLabel = remember(effectiveSubscription.expiresAtMs) {
        SubscriptionPricingEngine.formatSubscriptionDate(effectiveSubscription.expiresAtMs)
    }
    val remainingAdFreeText = remember(rewardedOfferStatus?.remainingAdFreeMs, isHindi) {
        rewardedOfferStatus?.takeIf { it.isAdFreeActive }?.let {
            RewardedLadderEngine.formatRemainingTime(it.remainingAdFreeMs, isHindi)
        }.orEmpty()
    }

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("remove_ads_for_everyone_card"),
        tintOverride = if (isEntitled) colors.secondaryContainer.copy(alpha = 0.62f) else null
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (isEntitled) Icons.Default.Verified else Icons.Default.WorkspacePremium,
                contentDescription = null,
                tint = if (isEntitled) colors.secondaryAccent else colors.primaryAccent
            )
            Text(
                text = if (isOwner) {
                    p10Label(
                        isHindi,
                        "स्कूल प्लान और विज्ञापन हटाएँ",
                        "School Plans & Ad-Free"
                    )
                } else if (isEntitled) {
                    p10Label(
                        isHindi,
                        "आपका स्कूल विज्ञापन-रहित है",
                        "Your school is ad-free"
                    )
                } else {
                    p10Label(
                        isHindi,
                        "स्कूल विज्ञापन स्थिति",
                        "School ads status"
                    )
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
        }

        if (!isEntitled && remainingAdFreeText.isNotEmpty()) {
            GlassChip(
                label = p10Label(
                    isHindi,
                    "विज्ञापन-रहित: $remainingAdFreeText शेष",
                    "Ad-free: $remainingAdFreeText left"
                ),
                selected = true,
                leadingIcon = Icons.Default.CheckCircle,
                onClick = {},
                modifier = Modifier.testTag("settings_ad_free_chip")
            )
        }

        if (!isOwner) {
            Text(
                text = if (isEntitled) {
                    p10Label(
                        isHindi,
                        "आपका स्कूल विज्ञापन-रहित है — इस संस्था के किसी भी सदस्य को कोई विज्ञापन नहीं दिखेगा।",
                        "Your school is ad-free — no ads are shown to any member of this school."
                    )
                } else {
                    p10Label(
                        isHindi,
                        "विज्ञापन हटाने के लिए अपने स्कूल ओनर से कहें।",
                        "Ask your school owner to remove ads."
                    )
                },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
                modifier = Modifier.testTag(
                    if (isEntitled) "member_school_ad_free_text" else "remove_ads_ask_owner_text"
                )
            )
        } else {
            val statusLine = if (planStatus != null) {
                val capStr = planStatus.chipLimitLabel(isHindi)
                val tierStr = planStatus.currentPlan.displayName(isHindi)
                val stateStr = planStatus.state.badgeLabel(isHindi)
                val childSummary = p10Label(
                    isHindi,
                    "$tierStr ($stateStr) • सक्रिय बच्चे: ${planStatus.activeChildCount}/$capStr",
                    "$tierStr ($stateStr) • Active children: ${planStatus.activeChildCount}/$capStr"
                )
                if (effectiveSubscription.status == OrgSubscriptionStatus.ACTIVE && dateLabel.isNotBlank()) {
                    "$childSummary • ${p10Label(isHindi, "अगला नवीनीकरण: $dateLabel", "Next renewal: $dateLabel")}"
                } else {
                    childSummary
                }
            } else {
                when (effectiveSubscription.status) {
                    OrgSubscriptionStatus.ACTIVE -> if (dateLabel.isNotBlank()) {
                        p10Label(
                            isHindi,
                            "सब्सक्रिप्शन सक्रिय • अगला नवीनीकरण: $dateLabel",
                            "Subscription active • Next renewal: $dateLabel"
                        )
                    } else {
                        p10Label(isHindi, "सब्सक्रिप्शन सक्रिय — पूरा स्कूल विज्ञापन-रहित है।", "Subscription active — your school is ad-free.")
                    }
                    OrgSubscriptionStatus.GRACE -> p10Label(
                        isHindi,
                        "ग्रेस अवधि चालू — भुगतान अपडेट करें; विज्ञापन अभी बंद हैं।",
                        "Grace period active — update payment in Google Play; ads remain off."
                    )
                    OrgSubscriptionStatus.ON_HOLD -> p10Label(
                        isHindi,
                        "खाता होल्ड पर — Google Play में भुगतान ठीक करें; विज्ञापन अभी बंद हैं।",
                        "Account on hold — fix payment in Google Play; ads remain off."
                    )
                    OrgSubscriptionStatus.CANCELLED_ACTIVE -> if (dateLabel.isNotBlank()) {
                        p10Label(
                            isHindi,
                            "रद्द किया गया • $dateLabel तक विज्ञापन-रहित चालू रहेगा।",
                            "Cancelled • Ad-free remains valid until $dateLabel."
                        )
                    } else {
                        p10Label(
                            isHindi,
                            "रद्द किया गया • वर्तमान अवधि समाप्त होने तक विज्ञापन-रहित।",
                            "Cancelled • Ad-free remains valid until end of current period."
                        )
                    }
                    OrgSubscriptionStatus.EXPIRED -> p10Label(
                        isHindi,
                        "सब्सक्रिप्शन समाप्त हो गया है — दोबारा शुरू करने के लिए प्लान देखें।",
                        "Subscription expired — open plans to renew for your school."
                    )
                    OrgSubscriptionStatus.REVOKED -> p10Label(
                        isHindi,
                        "सब्सक्रिप्शन रिफंड या निरस्त हो गया है — विज्ञापन फिर से चालू हैं।",
                        "Subscription was refunded or revoked — ads are active again."
                    )
                    OrgSubscriptionStatus.NONE -> p10Label(
                        isHindi,
                        "एक प्लान से स्कूल के सभी शिक्षकों और स्टाफ के लिए सभी विज्ञापन हटाएँ। सभी काम के फ़ीचर हमेशा मुफ्त रहेंगे।",
                        "Remove all ads for every teacher and staff member with one school plan. All work features stay free forever."
                    )
                }
            }

            Text(
                text = statusLine,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                modifier = Modifier.testTag("owner_subscription_status_summary")
            )

            if (onOpenSubscriptionScreen != null) {
                GlassButton(
                    text = if (isEntitled) {
                        p10Label(
                            isHindi,
                            "स्कूल प्लान और सदस्यता देखें",
                            "View school plans & subscription"
                        )
                    } else {
                        p10Label(
                            isHindi,
                            "स्कूल प्लान देखें / अपग्रेड करें",
                            "View School Plans / Upgrade"
                        )
                    },
                    onClick = onOpenSubscriptionScreen,
                    variant = if (isEntitled) GlassButtonVariant.Secondary else GlassButtonVariant.Primary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("open_school_subscription_button")
                )
            }
        }
    }
}

/**
 * Short dismissible notice shown ONLY to the Organisation Owner when the school's subscription
 * has lapsed (expired or revoked), giving one-tap access to renew without blocking work.
 */
@Composable
fun OwnerLapsedSubscriptionNoticeBanner(
    subscription: OrgSubscription,
    isHindi: Boolean,
    onOpenSubscriptionScreen: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("owner_lapsed_subscription_notice"),
        tintOverride = colors.warningMoneyDueContainer
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Info,
                contentDescription = null,
                tint = colors.warningMoneyDue,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = if (subscription.status == OrgSubscriptionStatus.REVOKED) {
                    p10Label(
                        isHindi,
                        "स्कूल का विज्ञापन-रहित प्लान निरस्त/रिफंड हो गया",
                        "School ad-free subscription was revoked"
                    )
                } else {
                    p10Label(
                        isHindi,
                        "स्कूल का विज्ञापन-रहित प्लान समाप्त हो गया",
                        "School ad-free subscription expired"
                    )
                },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
        }
        Text(
            text = p10Label(
                isHindi,
                "आपके स्कूल का सारा डेटा और सभी काम के फ़ीचर पहले की तरह चालू हैं। विज्ञापन दोबारा बंद करने के लिए प्लान रिन्यू करें।",
                "All your school data and work features remain fully unlocked. Renew anytime to remove ads again."
            ),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
        AdaptiveActionRow(
            actions = listOf(
                AdaptiveActionItem(
                    id = "lapsed_renew",
                    label = p10Label(isHindi, "प्लान देखें", "View plans"),
                    testTag = "lapsed_notice_renew_button",
                    onClick = onOpenSubscriptionScreen
                ),
                AdaptiveActionItem(
                    id = "lapsed_dismiss",
                    label = p10Label(isHindi, "बाद में", "Later"),
                    testTag = "lapsed_notice_dismiss_button",
                    onClick = onDismiss
                )
            ),
            collapseToOverflowWhenTight = false
        )
    }
}

/**
 * Settings entry & dialog for "Privacy and ad choices" (Google UMP consent + Android ad opt-out guidance).
 */
@Composable
fun PrivacyAndAdChoicesDialog(
    isHindi: Boolean,
    isPrivacyOptionsRequired: Boolean,
    onDismiss: () -> Unit,
    onFeedback: (String) -> Unit
) {
    val context = LocalContext.current
    val colors = AppTheme.colors
    val activity = remember(context) { context.findActivityOrNull() }

    DisposableEffect(Unit) {
        com.example.ads.AdTriggers.setLoginOrConsentShowing(true)
        onDispose {
            com.example.ads.AdTriggers.setLoginOrConsentShowing(false)
        }
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Default.PrivacyTip,
        title = p10Label(isHindi, "गोपनीयता और विज्ञापन विकल्प", "Privacy and ad choices"),
        confirmLabel = p10Label(isHindi, "बंद करें", "Close"),
        dismissLabel = null,
        onConfirm = onDismiss
    ) {
        Text(
            text = p10Label(
                isHindi,
                "हम कभी भी छात्र, अभिभावक, स्टाफ या स्कूल का डेटा विज्ञापन SDK को नहीं भेजते। विज्ञापन केवल होम, संस्था/स्कूल चयन और सूची/टाइमटेबल देखने की स्क्रीन पर ही दिखते हैं — डेटा एंट्री, फीस, अंक या PDF के अंदर कभी नहीं।",
                "We never share student, guardian, staff, or school data with the ad SDK. Ads appear only on Today home, chooser, and list/timetable view screens — never on data entry, fees, marks, or inside PDFs."
            ),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textPrimary
        )
        HorizontalDivider(color = colors.glassSubtleBorder)
        Text(
            text = p10Label(
                isHindi,
                "व्यक्तिगत विज्ञापन बंद करने के लिए: फोन की Settings → Google → Ads → Delete advertising ID या Opt out of Ads Personalization चुनें।",
                "To turn off personalised ads: open Phone Settings → Google → Ads → Delete advertising ID or opt out of ad personalisation."
            ),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )

        if (isPrivacyOptionsRequired) {
            GlassButton(
                text = p10Label(isHindi, "सहमति विकल्प बदलें (UMP)", "Manage consent choices"),
                onClick = {
                    AdMobController.showPrivacyOptionsForm(activity) { shown, errMsg ->
                        if (shown) {
                            onFeedback(
                                errMsg ?: p10Label(
                                    isHindi,
                                    "विज्ञापन सहमति विकल्प अपडेट किए गए।",
                                    "Ad consent choices updated."
                                )
                            )
                        } else {
                            onFeedback(
                                p10Label(
                                    isHindi,
                                    "सहमति फॉर्म अभी उपलब्ध नहीं है।",
                                    "Consent form is not required in your region right now."
                                )
                            )
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ump_privacy_options_button")
            )
        }

        GlassButton(
            text = p10Label(isHindi, "फोन गोपनीयता सेटिंग्स खोलें", "Open phone privacy settings"),
            onClick = {
                try {
                    val intent = Intent(Settings.ACTION_PRIVACY_SETTINGS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                } catch (_: Throwable) {
                    try {
                        val fallback = Intent(Settings.ACTION_SETTINGS).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(fallback)
                    } catch (_: Throwable) {
                        onFeedback(
                            p10Label(
                                isHindi,
                                "कृपया फोन की Settings → Google → Ads खोलें।",
                                "Please open Phone Settings → Google → Ads."
                            )
                        )
                    }
                }
            },
            variant = GlassButtonVariant.Secondary,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("open_device_ad_settings_button")
        )
    }
}

/**
 * Debug-only developer switch for testing subscription ON/OFF and 24h install grace locally.
 * Strictly compiled/rendered ONLY when BuildConfig.DEBUG is true; does NOT exist in release builds.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DebugAdsSimulationSection(
    isHindi: Boolean,
    currentSimulation: DebugSubscriptionSimulation,
    bypassInstallGrace: Boolean,
    onSimulationChanged: (DebugSubscriptionSimulation) -> Unit,
    onBypassInstallGraceChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    if (!BuildConfig.DEBUG) return

    val colors = AppTheme.colors
    val spacing = AppTheme.spacing

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("debug_ads_simulation_card"),
        tintOverride = colors.negativeAmountContainer.copy(alpha = 0.45f)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.BugReport,
                contentDescription = null,
                tint = colors.negativeAmount
            )
            Text(
                text = p10Label(
                    isHindi,
                    "डेवलपर विज्ञापन टेस्ट (केवल Debug बिल्ड)",
                    "Developer Ads Testing (Debug build only)"
                ),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
        }
        Text(
            text = p10Label(
                isHindi,
                "केवल स्थानीय परीक्षण के लिए सब्सक्रिप्शन और 24-घंटे इंस्टॉल नियम सिमुलेट करें। रिलीज़ बिल्ड में यह विकल्प नहीं होता।",
                "Locally simulate subscription on/off and first-24h install grace for QA. Stripped from release builds."
            ),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            GlassChip(
                label = p10Label(isHindi, "सर्वर अनुसार", "Follow server"),
                selected = currentSimulation == DebugSubscriptionSimulation.FOLLOW_SERVER,
                onClick = { onSimulationChanged(DebugSubscriptionSimulation.FOLLOW_SERVER) },
                modifier = Modifier.testTag("debug_sub_follow_server")
            )
            GlassChip(
                label = p10Label(isHindi, "सब्सक्रिप्शन ON", "Simulate Sub ON"),
                selected = currentSimulation == DebugSubscriptionSimulation.FORCE_ACTIVE,
                onClick = { onSimulationChanged(DebugSubscriptionSimulation.FORCE_ACTIVE) },
                modifier = Modifier.testTag("debug_sub_force_active")
            )
            GlassChip(
                label = p10Label(isHindi, "सब्सक्रिप्शन OFF", "Simulate Sub OFF"),
                selected = currentSimulation == DebugSubscriptionSimulation.FORCE_FREE,
                onClick = { onSimulationChanged(DebugSubscriptionSimulation.FORCE_FREE) },
                modifier = Modifier.testTag("debug_sub_force_free")
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = p10Label(
                    isHindi,
                    "24 घंटे नया-इंस्टॉल इंतजार छोड़ें",
                    "Bypass 24h first-install grace"
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = bypassInstallGrace,
                onCheckedChange = onBypassInstallGraceChanged,
                modifier = Modifier
                    .semantics { contentDescription = "Bypass 24h first install grace" }
                    .testTag("debug_bypass_install_grace_switch")
            )
        }

        DebugAdsDiagnosticsSection(isHindi = isHindi)
    }
}
