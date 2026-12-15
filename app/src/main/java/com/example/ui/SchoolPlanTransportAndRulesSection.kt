package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.domain.SubscriptionPricingEngine
import com.example.domain.TransportPlanConstants
import com.example.domain.TransportPlanDocument
import com.example.domain.TransportPlanEngine
import com.example.domain.TransportPlanLifecycleState
import com.example.domain.TransportPlanPricingConfig
import com.example.ui.design.DesignTokens
import com.example.ui.design.InfoCard
import com.example.ui.design.PrimaryButton
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.design.formatIndianRupees
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.GlassChip
import com.example.ui.theme.AppTheme

/**
 * Embedded Transport (GPS) calculator & summary section on the School Plan screen.
 * Reuses [TransportPlanPricingConfig] & [TransportPlanEngine] directly without altering any pricing math.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SchoolPlanTransportSection(
    currentTransportPlan: TransportPlanDocument?,
    pricing: TransportPlanPricingConfig,
    isHindi: Boolean,
    onOpenChooseTransportPlan: (() -> Unit)? = null,
    nowMs: Long = System.currentTimeMillis()
) {
    val colors = AppTheme.colors
    var busSlots by remember(currentTransportPlan) {
        mutableIntStateOf(
            (currentTransportPlan?.safeBusSlots ?: 1)
                .coerceIn(TransportPlanConstants.MIN_PAID_SLOTS, TransportPlanConstants.MAX_PAID_SLOTS)
        )
    }
    var vanSlots by remember(currentTransportPlan) {
        mutableIntStateOf(
            (currentTransportPlan?.safeVanSlots ?: 0)
                .coerceIn(TransportPlanConstants.MIN_PAID_SLOTS, TransportPlanConstants.MAX_PAID_SLOTS)
        )
    }
    var selectedMonths by remember { mutableIntStateOf(1) }

    val monthlyRs = pricing.estimateMonthlyRs(busSlots, vanSlots)
    val totalRs = pricing.estimateTotalRs(busSlots, vanSlots, selectedMonths)
    val lifecycleState = remember(currentTransportPlan, nowMs) {
        TransportPlanEngine.evaluate(
            vehicles = emptyList(),
            plan = currentTransportPlan,
            nowMs = nowMs
        ).state
    }
    val validUntilText = remember(currentTransportPlan?.validUntilMs) {
        currentTransportPlan?.validUntilMs?.takeIf { it > 0L }?.let {
            SubscriptionPricingEngine.formatSubscriptionDate(it)
        }.orEmpty()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("school_plan_transport_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.DirectionsBus,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            AdaptiveTitleText(
                text = p10Label(isHindi, "परिवहन (GPS) प्लान", "Transport (GPS) Plan"),
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
            if (lifecycleState == TransportPlanLifecycleState.ACTIVE ||
                lifecycleState == TransportPlanLifecycleState.IN_GRACE
            ) {
                StatusChip(
                    label = if (lifecycleState == TransportPlanLifecycleState.ACTIVE) {
                        p10Label(isHindi, "सक्रिय", "Active")
                    } else {
                        p10Label(isHindi, "ग्रेस", "Grace")
                    },
                    tone = if (lifecycleState == TransportPlanLifecycleState.ACTIVE) {
                        StatusTone.SUCCESS
                    } else {
                        StatusTone.WARNING
                    },
                    isHindi = isHindi
                )
            }
        }

        InfoCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("school_plan_transport_card")
        ) {
            Text(
                text = p10Label(
                    isHindi,
                    "मुफ़्त सुविधा: हर स्कूल के लिए ${TransportPlanConstants.FREE_BUS_ALLOWANCE} बस + ${TransportPlanConstants.FREE_VAN_ALLOWANCE} वैन बिना लाइव GPS (विज्ञापन सहित)।",
                    "Included free: ${TransportPlanConstants.FREE_BUS_ALLOWANCE} Bus + ${TransportPlanConstants.FREE_VAN_ALLOWANCE} Van per school without live GPS (with ads)."
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )

            Text(
                text = p10Label(
                    isHindi,
                    "पेड लाइव GPS स्लॉट: बस ${formatIndianRupees(pricing.safeBusPriceRs)}/माह • वैन ${formatIndianRupees(pricing.safeVanPriceRs)}/माह (GST शामिल)।",
                    "Paid live GPS slots: Bus ${formatIndianRupees(pricing.safeBusPriceRs)}/mo • Van ${formatIndianRupees(pricing.safeVanPriceRs)}/mo (GST included)."
                ),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )

            if (currentTransportPlan != null &&
                (lifecycleState == TransportPlanLifecycleState.ACTIVE || lifecycleState == TransportPlanLifecycleState.IN_GRACE)
            ) {
                Text(
                    text = buildString {
                        append(
                            p10Label(
                                isHindi,
                                "वर्तमान सक्रिय स्लॉट: ${currentTransportPlan.safeBusSlots} बस, ${currentTransportPlan.safeVanSlots} वैन",
                                "Current active slots: ${currentTransportPlan.safeBusSlots} Bus, ${currentTransportPlan.safeVanSlots} Van"
                            )
                        )
                        if (validUntilText.isNotBlank()) {
                            append(
                                p10Label(
                                    isHindi,
                                    " • वैधता: $validUntilText",
                                    " • Valid until: $validUntilText"
                                )
                            )
                        }
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            TransportSlotStepperRow(
                label = p10Label(
                    isHindi,
                    "पेड बस स्लॉट (${formatIndianRupees(pricing.safeBusPriceRs)}/माह)",
                    "Paid Bus slots (${formatIndianRupees(pricing.safeBusPriceRs)}/mo)"
                ),
                count = busSlots,
                isHindi = isHindi,
                minusTag = "school_plan_transport_bus_minus",
                countTag = "school_plan_transport_bus_count",
                plusTag = "school_plan_transport_bus_plus",
                onDecrement = {
                    if (busSlots > TransportPlanConstants.MIN_PAID_SLOTS) busSlots -= 1
                },
                onIncrement = {
                    if (busSlots < TransportPlanConstants.MAX_PAID_SLOTS) busSlots += 1
                }
            )

            TransportSlotStepperRow(
                label = p10Label(
                    isHindi,
                    "पेड वैन स्लॉट (${formatIndianRupees(pricing.safeVanPriceRs)}/माह)",
                    "Paid Van slots (${formatIndianRupees(pricing.safeVanPriceRs)}/mo)"
                ),
                count = vanSlots,
                isHindi = isHindi,
                minusTag = "school_plan_transport_van_minus",
                countTag = "school_plan_transport_van_count",
                plusTag = "school_plan_transport_van_plus",
                onDecrement = {
                    if (vanSlots > TransportPlanConstants.MIN_PAID_SLOTS) vanSlots -= 1
                },
                onIncrement = {
                    if (vanSlots < TransportPlanConstants.MAX_PAID_SLOTS) vanSlots += 1
                }
            )

            Text(
                text = p10Label(isHindi, "अवधि चुनें", "Choose duration"),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.textSecondary
            )

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TransportPlanConstants.ALLOWED_MONTHS.forEach { m ->
                    val label = if (isHindi) {
                        if (m == 1) "1 माह" else "$m माह"
                    } else {
                        if (m == 1) "1 mo" else "$m mos"
                    }
                    GlassChip(
                        label = label,
                        selected = selectedMonths == m,
                        onClick = { selectedMonths = m },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("school_plan_transport_months_$m")
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(DesignTokens.Radius.button),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = p10Label(
                            isHindi,
                            "कुल अनुमानित राशि ($selectedMonths माह): ${formatIndianRupees(totalRs)}",
                            "Estimated total ($selectedMonths mo): ${formatIndianRupees(totalRs)}"
                        ),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.testTag("school_plan_transport_total_text")
                    )
                    Text(
                        text = p10Label(
                            isHindi,
                            "मासिक: ${formatIndianRupees(monthlyRs)}/माह • GST शामिल",
                            "Monthly: ${formatIndianRupees(monthlyRs)}/mo • GST included"
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }

            if (onOpenChooseTransportPlan != null) {
                PrimaryButton(
                    text = p10Label(isHindi, "परिवहन प्लान अनुरोध खोलें", "Open Transport Plan request"),
                    onClick = onOpenChooseTransportPlan,
                    isHindi = isHindi,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("school_plan_open_transport_button")
                )
            }
        }
    }
}

@Composable
private fun TransportSlotStepperRow(
    label: String,
    count: Int,
    isHindi: Boolean,
    minusTag: String,
    countTag: String,
    plusTag: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit
) {
    val colors = AppTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary,
            modifier = Modifier.weight(1f)
        )
        Surface(
            shape = RoundedCornerShape(DesignTokens.Radius.button),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                IconButton(
                    onClick = onDecrement,
                    enabled = count > TransportPlanConstants.MIN_PAID_SLOTS,
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag(minusTag)
                        .semantics {
                            contentDescription = p10Label(isHindi, "कम करें", "Decrease")
                        }
                ) {
                    Icon(
                        imageVector = Icons.Default.Remove,
                        contentDescription = null,
                        tint = if (count > TransportPlanConstants.MIN_PAID_SLOTS) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outline
                        }
                    )
                }
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .sizeIn(minWidth = 28.dp)
                        .testTag(countTag)
                )
                IconButton(
                    onClick = onIncrement,
                    enabled = count < TransportPlanConstants.MAX_PAID_SLOTS,
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag(plusTag)
                        .semantics {
                            contentDescription = p10Label(isHindi, "बढ़ाएँ", "Increase")
                        }
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        tint = if (count < TransportPlanConstants.MAX_PAID_SLOTS) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outline
                        }
                    )
                }
            }
        }
    }
}

/**
 * Expandable "Simple Rules" section + Full Terms of Service & Privacy Policy links.
 * Lists ONLY real rules verified in app code; CA/legal review note tracked in docs.
 */
@Composable
internal fun SchoolPlanSimpleRulesSection(
    isHindi: Boolean,
    onOpenTermsOfService: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit
) {
    val colors = AppTheme.colors
    var expanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("subscription_terms_section"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        InfoCard(
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { expanded = !expanded }
                    .testTag("school_plan_simple_rules_toggle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Gavel,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = p10Label(isHindi, "सरल नियम", "Simple rules"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = p10Label(
                        isHindi,
                        if (expanded) "बंद करें" else "खोलें",
                        if (expanded) "Collapse" else "Expand"
                    ),
                    tint = colors.textSecondary
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .testTag("school_plan_simple_rules_content"),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(
                        text = p10Label(
                            isHindi,
                            "• स्कूल प्लान: एक खरीद एक ही स्कूल/संगठन के सभी सदस्यों के लिए मान्य होती है। आरंभ प्लान पर 200 तक सक्रिय बच्चे मुफ्त हैं (विज्ञापन सहित); पेड प्लान पर पूरे स्कूल के लिए विज्ञापन बंद हो जाते हैं।\n" +
                                "• सुरक्षित डेटा: प्लान समाप्त होने या सीमा पार होने पर भी पुराने छात्र, फीस, अंक और उपस्थिति रिकॉर्ड कभी लॉक नहीं होते।\n" +
                                "• Google Play भुगतान: स्कूल प्लान का भुगतान Google Play से होता है; रद्द न करने तक यह अवधि अनुसार अपने आप रिन्यू होता है। रद्द या बदलाव Google Play → Payments & subscriptions से कभी भी किया जा सकता है। अंतिम कीमत चेकआउट पर Google Play पुष्टि करता है और रिफंड Google Play नीति के अनुसार होते हैं।\n" +
                                "• परिवहन (GPS) नियम: हर स्कूल को 1 बस + 1 वैन मुफ्त (बिना लाइव GPS, विज्ञापन सहित) मिलती है। पेड GPS स्लॉट की कीमत में GST शामिल है। समाप्ति के बाद ${TransportPlanConstants.DEFAULT_GRACE_HOURS} घंटे (1 दिन) की ग्रेस अवधि मिलती है; स्लॉट से अधिक वाहन (सबसे बाद में जोड़े गए) स्वतः मुफ़्त/मैनुअल मोड में चलते हैं।",
                            "• School Plan: one subscription covers every member of a single school organisation. Starter includes up to 200 active children free (with ads); paid plans remove ads for the entire school.\n" +
                                "• Data stays usable: existing student, fee, marks and attendance records are never locked even if a plan expires or active count exceeds a tier cap.\n" +
                                "• Google Play billing: School Plan payments are handled by Google Play and renew automatically unless cancelled in Google Play → Payments & subscriptions. Final price is confirmed at checkout and refunds follow Google Play policy.\n" +
                                "• Transport (GPS) rules: every school gets 1 Bus + 1 Van free (manual stop ticks, with ads, no live GPS). Paid GPS slot prices include GST. A ${TransportPlanConstants.DEFAULT_GRACE_HOURS}-hour (1-day) grace period applies after expiry; vehicles above active slots (most recently added first) work in free/manual mode."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                onClick = onOpenTermsOfService,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("subscription_full_terms_link")
            ) {
                Text(
                    text = p10Label(isHindi, "पूरी सेवा की शर्तें", "Full Terms of Service"),
                    style = MaterialTheme.typography.labelLarge
                )
            }
            TextButton(
                onClick = onOpenPrivacyPolicy,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("subscription_privacy_policy_link")
            ) {
                Text(
                    text = p10Label(isHindi, "गोपनीयता नीति", "Privacy Policy"),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}
