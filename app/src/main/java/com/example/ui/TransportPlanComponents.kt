package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.TransportPlanConstants
import com.example.domain.TransportPlanDocument
import com.example.domain.TransportPlanEngine
import com.example.domain.TransportPlanEvaluation
import com.example.domain.TransportPlanLifecycleState
import com.example.domain.TransportPlanPricingConfig
import com.example.domain.TransportPlanRequestDocument
import com.example.domain.TransportPlanTier
import com.example.domain.TransportRouteRecord
import com.example.domain.TransportVehicleClass
import com.example.domain.VehiclePlanEntitlement
import com.example.ui.design.DesignTokens
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.design.formatIstDateDdMmmYyyy
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.theme.AppTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

internal fun formatIstDateLabel(epochMs: Long): String {
    if (epochMs <= 0L) return "—"
    val fmt = SimpleDateFormat("dd MMM yyyy", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("Asia/Kolkata")
    }
    return fmt.format(Date(epochMs))
}

internal fun formatIstDateTimeLabel(epochMs: Long): String {
    if (epochMs <= 0L) return "—"
    val fmt = SimpleDateFormat("dd MMM, hh:mm a", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("Asia/Kolkata")
    }
    return fmt.format(Date(epochMs))
}

/**
 * Compact per-vehicle tier badge used on route cards, driver link sheets, and driver diagnostics.
 */
@Composable
fun VehiclePlanTierBadge(
    entitlement: VehiclePlanEntitlement,
    isHindi: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val radii = AppTheme.radii

    val (tone, icon, label) = when (entitlement.planTier) {
        TransportPlanTier.PAID -> Triple(
            StatusTone.SUCCESS,
            Icons.Default.GpsFixed,
            p10Label(isHindi, "GPS + बिना विज्ञापन", "GPS + ad-free")
        )
        TransportPlanTier.FREE -> Triple(
            StatusTone.INFO,
            Icons.Default.DirectionsBus,
            p10Label(isHindi, "फ़्री (मैनुअल टिक, विज्ञापन)", "Free (manual ticks, ads)")
        )
        TransportPlanTier.OVER_LIMIT -> Triple(
            StatusTone.WARNING,
            Icons.Default.WarningAmber,
            p10Label(isHindi, "प्लान में नहीं", "Not in plan")
        )
    }

    val classPrefix = when (entitlement.vehicleClass) {
        TransportVehicleClass.BUS -> p10Label(isHindi, "बस", "Bus")
        TransportVehicleClass.VAN -> p10Label(isHindi, "वैन", "Van")
    }

    StatusChip(
        label = "$classPrefix • $label",
        tone = tone,
        leadingIcon = icon,
        isHindi = isHindi,
        modifier = modifier.testTag("vehicle_plan_tier_badge_${entitlement.busKey}")
    )
}

/**
 * Calm inline notice shown on vehicles marked OVER_LIMIT (works like Free until a slot is added).
 */
@Composable
fun VehicleOverLimitNotice(
    entitlement: VehiclePlanEntitlement,
    isHindi: Boolean,
    modifier: Modifier = Modifier
) {
    if (entitlement.planTier != TransportPlanTier.OVER_LIMIT) return
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    val text = if (entitlement.planMessageCode == TransportPlanConstants.MSG_PLAN_EXPIRED) {
        p10Label(
            isHindi,
            "परिवहन प्लान समाप्त हो गया है। GPS चालू रखने और विज्ञापन हटाने के लिए प्लान नवीनीकृत करें।",
            "Your transport plan expired. Renew a slot to enable GPS and remove ads."
        )
    } else {
        p10Label(
            isHindi,
            "यह वाहन आपके प्लान में शामिल नहीं है। GPS चालू करने और विज्ञापन हटाने के लिए स्लॉट जोड़ें।",
            "This vehicle is not covered by your plan. Add a slot to enable GPS and remove ads."
        )
    }

    GlassSurface(
        shape = RoundedCornerShape(radii.sm),
        intensity = GlassIntensity.Subtle,
        tintOverride = colors.warningMoneyDueContainer,
        borderOverride = BorderStroke(1.dp, colors.warningMoneyDue.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("vehicle_over_limit_notice_${entitlement.busKey}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.WarningAmber,
                contentDescription = null,
                tint = colors.warningMoneyDue,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(16.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/**
 * Top summary card on the Transport screen showing free allowance, paid slots, validity,
 * expiry-within-3-days warning, pending request status, and Owner-only "Choose plan" button.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TransportPlanSummaryCard(
    evaluation: TransportPlanEvaluation,
    routes: List<TransportRouteRecord>,
    pendingRequest: TransportPlanRequestDocument?,
    isOwner: Boolean,
    isHindi: Boolean,
    onOpenChoosePlan: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii

    val (stateBg, stateFg, stateLabel) = when (evaluation.state) {
        TransportPlanLifecycleState.NO_PLAN -> Triple(
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
            p10Label(isHindi, "फ़्री प्लान", "No plan")
        )
        TransportPlanLifecycleState.ACTIVE -> Triple(
            colors.positiveAmountContainer,
            colors.positiveAmount,
            p10Label(isHindi, "सक्रिय", "Active")
        )
        TransportPlanLifecycleState.IN_GRACE -> Triple(
            colors.warningMoneyDueContainer,
            colors.warningMoneyDue,
            p10Label(isHindi, "ग्रेस अवधि", "Grace")
        )
        TransportPlanLifecycleState.EXPIRED -> Triple(
            colors.negativeAmountContainer,
            colors.negativeAmount,
            p10Label(isHindi, "समाप्त", "Expired")
        )
    }

    val routeNamesByKey = remember(routes) {
        routes.associate { r ->
            r.id to (r.routeName.ifBlank { r.vehicleNumber.ifBlank { r.id } })
        }
    }

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("transport_plan_summary_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.GpsFixed,
                        contentDescription = null,
                        tint = colors.primaryAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    AdaptiveTitleText(
                        text = p10Label(isHindi, "परिवहन प्लान", "Transport Plan"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        maxLines = 1
                    )
                }
                Spacer(Modifier.width(spacing.xs))
                Surface(
                    color = stateBg,
                    shape = RoundedCornerShape(radii.pill),
                    modifier = Modifier.testTag("transport_plan_state_badge")
                ) {
                    Text(
                        text = stateLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = stateFg,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = p10Label(
                    isHindi,
                    "फ़्री सुविधा: ${evaluation.busFreeAllowance} बस + ${evaluation.vanFreeAllowance} वैन (बिना GPS, विज्ञापन सहित)",
                    "Free allowance: ${evaluation.busFreeAllowance} bus + ${evaluation.vanFreeAllowance} van (no GPS, with ads)"
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                PlanStatPill(
                    text = p10Label(
                        isHindi,
                        "पेड बस स्लॉट: ${evaluation.effectiveBusSlots}/${TransportPlanConstants.MAX_PAID_SLOTS} (${evaluation.activeBusCount} सक्रिय)",
                        "Bus slots: ${evaluation.effectiveBusSlots}/${TransportPlanConstants.MAX_PAID_SLOTS} (${evaluation.activeBusCount} active)"
                    ),
                    highlight = evaluation.effectiveBusSlots > 0
                )
                PlanStatPill(
                    text = p10Label(
                        isHindi,
                        "पेड वैन स्लॉट: ${evaluation.effectiveVanSlots}/${TransportPlanConstants.MAX_PAID_SLOTS} (${evaluation.activeVanCount} सक्रिय)",
                        "Van slots: ${evaluation.effectiveVanSlots}/${TransportPlanConstants.MAX_PAID_SLOTS} (${evaluation.activeVanCount} active)"
                    ),
                    highlight = evaluation.effectiveVanSlots > 0
                )
                if (evaluation.totalOverLimitCount > 0) {
                    PlanStatPill(
                        text = p10Label(
                            isHindi,
                            "प्लान से बाहर: ${evaluation.totalOverLimitCount}",
                            "Not in plan: ${evaluation.totalOverLimitCount}"
                        ),
                        warning = true
                    )
                }
            }

            if (evaluation.validUntilMs > 0L) {
                val dateLabel = formatIstDateLabel(evaluation.validUntilMs)
                val validityText = when (evaluation.state) {
                    TransportPlanLifecycleState.ACTIVE -> p10Label(
                        isHindi,
                        "मान्य तिथि: $dateLabel (${evaluation.daysLeft} दिन शेष)",
                        "Valid until: $dateLabel (${evaluation.daysLeft} days left)"
                    )
                    TransportPlanLifecycleState.IN_GRACE -> p10Label(
                        isHindi,
                        "तिथि समाप्त ($dateLabel) — ग्रेस अवधि ${formatIstDateTimeLabel(evaluation.graceUntilMs)} तक सक्रिय",
                        "Validity ended ($dateLabel) — grace active until ${formatIstDateTimeLabel(evaluation.graceUntilMs)}"
                    )
                    TransportPlanLifecycleState.EXPIRED -> p10Label(
                        isHindi,
                        "प्लान $dateLabel को समाप्त हुआ — वाहन फ़्री मोड में चल रहे हैं",
                        "Plan expired on $dateLabel — vehicles are running in Free mode"
                    )
                    TransportPlanLifecycleState.NO_PLAN -> ""
                }
                if (validityText.isNotEmpty()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Schedule,
                            contentDescription = null,
                            tint = stateFg,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = validityText,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = colors.textPrimary
                        )
                    }
                }
            }

            if (evaluation.isExpiringSoon) {
                val affectedNames = evaluation.paidBusKeys.mapNotNull { routeNamesByKey[it] }
                val namesJoined = affectedNames.joinToString(", ")
                StatusMessageBox(
                    message = if (evaluation.state == TransportPlanLifecycleState.IN_GRACE) {
                        p10Label(
                            isHindi,
                            "ग्रेस अवधि चल रही है। जल्द ही नवीनीकरण न होने पर इन वाहनों से GPS और विज्ञापन-मुक्त सुविधा हट जाएगी: $namesJoined",
                            "Grace period active. Renew soon or these vehicles will lose GPS and ad-free status: $namesJoined"
                        )
                    } else {
                        p10Label(
                            isHindi,
                            "आपका परिवहन प्लान ${evaluation.daysLeft} दिन में समाप्त हो रहा है। नवीनीकरण न होने पर ये वाहन फ़्री मोड में चले जाएँगे: $namesJoined",
                            "Transport plan expires in ${evaluation.daysLeft} day(s). These vehicles will lose GPS and ad-free status unless renewed: $namesJoined"
                        )
                    },
                    tone = StatusMessageTone.WARNING,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("transport_plan_expiry_warning")
                )
            }

            if (evaluation.ignoredPinBusKeys.isNotEmpty()) {
                val extraNames = evaluation.ignoredPinBusKeys.mapNotNull { routeNamesByKey[it] }.joinToString(", ")
                StatusMessageBox(
                    message = p10Label(
                        isHindi,
                        "उपलब्ध पेड स्लॉट से अधिक वाहन पिन किए गए हैं। अतिरिक्त पिन को अनदेखा किया गया: $extraNames",
                        "More vehicles are pinned than your paid slots. Extra pins are not covered: $extraNames"
                    ),
                    tone = StatusMessageTone.INFO,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("transport_plan_extra_pins_warning")
                )
            }

            if (isOwner && pendingRequest != null) {
                StatusMessageBox(
                    message = p10Label(
                        isHindi,
                        "सक्रियण अनुरोध भेजा जा चुका है: ${pendingRequest.requestedBusSlots} बस + ${pendingRequest.requestedVanSlots} वैन (${pendingRequest.months} माह) — हमारी टीम आपसे संपर्क करेगी।",
                        "Activation requested: ${pendingRequest.requestedBusSlots} bus + ${pendingRequest.requestedVanSlots} van (${pendingRequest.months} mo) — our team will contact you."
                    ),
                    tone = StatusMessageTone.INFO,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("transport_plan_pending_request_banner")
                )
            }

            if (isOwner) {
                GlassButton(
                    text = if (evaluation.hasEffectivePaidSlots) {
                        p10Label(isHindi, "प्लान चुनें / बदलें", "Choose or Update Plan")
                    } else {
                        p10Label(isHindi, "प्लान चुनें", "Choose Plan")
                    },
                    onClick = onOpenChoosePlan,
                    variant = GlassButtonVariant.Primary,
                    leadingIcon = Icons.Default.GpsFixed,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("transport_plan_choose_button")
                )
            }
        }
    }
}

@Composable
private fun PlanStatPill(
    text: String,
    highlight: Boolean = false,
    warning: Boolean = false
) {
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    val (bg, fg) = when {
        warning -> colors.warningMoneyDueContainer to colors.warningMoneyDue
        highlight -> colors.positiveAmountContainer to colors.positiveAmount
        else -> MaterialTheme.colorScheme.surfaceVariant to colors.textSecondary
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(radii.pill)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

/**
 * Owner-only switch row inside [TransportRouteEditorDialog] to pin a vehicle to a paid slot.
 */
@Composable
fun VehiclePlanPinSwitchSection(
    planPinned: Boolean,
    onPinnedChange: (Boolean) -> Unit,
    currentClassPaidSlots: Int,
    otherPinnedInClassCount: Int,
    vehicleClass: TransportVehicleClass,
    isHindi: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    val wouldExceedCap = planPinned && (otherPinnedInClassCount + 1 > currentClassPaidSlots)
    val classLabel = when (vehicleClass) {
        TransportVehicleClass.BUS -> p10Label(isHindi, "बस", "Bus")
        TransportVehicleClass.VAN -> p10Label(isHindi, "वैन", "Van")
    }

    GlassSurface(
        shape = RoundedCornerShape(radii.md),
        intensity = GlassIntensity.Subtle,
        modifier = modifier
            .fillMaxWidth()
            .testTag("route_dialog_plan_pin_section")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PushPin,
                        contentDescription = null,
                        tint = if (planPinned) colors.primaryAccent else colors.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text(
                            text = p10Label(
                                isHindi,
                                "इस वाहन के लिए पेड स्लॉट उपयोग करें",
                                "Use paid slot for this vehicle"
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = p10Label(
                                isHindi,
                                "उपलब्ध पेड $classLabel स्लॉट: $currentClassPaidSlots",
                                "Available paid $classLabel slots: $currentClassPaidSlots"
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .minimumInteractiveComponentSize()
                        .toggleable(
                            value = planPinned,
                            role = Role.Switch,
                            onValueChange = onPinnedChange
                        )
                        .testTag("route_dialog_plan_pin_switch"),
                    contentAlignment = Alignment.Center
                ) {
                    Switch(
                        checked = planPinned,
                        onCheckedChange = null
                    )
                }
            }

            if (wouldExceedCap) {
                Text(
                    text = if (currentClassPaidSlots == 0) {
                        p10Label(
                            isHindi,
                            "अभी कोई सक्रिय पेड $classLabel स्लॉट नहीं है — प्लान सक्रिय होने पर यह वाहन प्राथमिकता पाएगा।",
                            "No active paid $classLabel slot yet — this vehicle will be prioritised once a paid slot is active."
                        )
                    } else {
                        p10Label(
                            isHindi,
                            "चेतावनी: ${otherPinnedInClassCount + 1} वाहन पिन हैं, पर केवल $currentClassPaidSlots पेड $classLabel स्लॉट हैं। अतिरिक्त पिन को स्लॉट नहीं मिलेगा।",
                            "Heads up: ${otherPinnedInClassCount + 1} vehicles are pinned, but you have $currentClassPaidSlots paid $classLabel slot(s). Extra pins will be ignored."
                        )
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.warningMoneyDue,
                    modifier = Modifier.testTag("route_dialog_plan_pin_warning")
                )
            }
        }
    }
}

