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
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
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

    val (bg, fg, label) = when (entitlement.planTier) {
        TransportPlanTier.PAID -> Triple(
            colors.positiveAmountContainer,
            colors.positiveAmount,
            p10Label(isHindi, "GPS + बिना विज्ञापन", "GPS + ad-free")
        )
        TransportPlanTier.FREE -> Triple(
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
            p10Label(isHindi, "फ़्री (मैनुअल टिक, विज्ञापन)", "Free (manual ticks, ads)")
        )
        TransportPlanTier.OVER_LIMIT -> Triple(
            colors.warningMoneyDueContainer,
            colors.warningMoneyDue,
            p10Label(isHindi, "प्लान में नहीं", "Not in plan")
        )
    }

    val classPrefix = when (entitlement.vehicleClass) {
        TransportVehicleClass.BUS -> p10Label(isHindi, "बस", "Bus")
        TransportVehicleClass.VAN -> p10Label(isHindi, "वैन", "Van")
    }

    Surface(
        color = bg,
        shape = RoundedCornerShape(radii.pill),
        border = BorderStroke(1.dp, fg.copy(alpha = 0.25f)),
        modifier = modifier.testTag("vehicle_plan_tier_badge_${entitlement.busKey}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = when (entitlement.planTier) {
                    TransportPlanTier.PAID -> Icons.Default.GpsFixed
                    TransportPlanTier.FREE -> Icons.Default.DirectionsBus
                    TransportPlanTier.OVER_LIMIT -> Icons.Default.WarningAmber
                },
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = "$classPrefix • $label",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = fg,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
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

/**
 * Full-screen Owner-only "Choose Transport Plan" screen.
 * Pure state-driven so it can be thoroughly tested in Robolectric Compose tests (320dp, 1.3x font, dark/light, Hindi/English).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChooseTransportPlanScreen(
    currentPlan: TransportPlanDocument?,
    pendingRequest: TransportPlanRequestDocument?,
    routes: List<TransportRouteRecord>,
    pricing: TransportPlanPricingConfig,
    defaultOwnerPhone: String,
    isHindi: Boolean,
    isSubmitting: Boolean,
    onSubmitRequest: (
        busSlots: Int,
        vanSlots: Int,
        months: Int,
        phone: String,
        note: String,
        onDone: (Boolean, String?) -> Unit
    ) -> Unit,
    onCancelPendingRequest: ((onDone: (Boolean, String?) -> Unit) -> Unit)? = null,
    onBack: () -> Unit,
    nowMs: Long = System.currentTimeMillis()
) {
    BackHandler(onBack = onBack)

    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii

    val initialBus = pendingRequest?.requestedBusSlots
        ?: currentPlan?.safeBusSlots
        ?: 1
    val initialVan = pendingRequest?.requestedVanSlots
        ?: currentPlan?.safeVanSlots
        ?: 0
    val initialMonths = pendingRequest?.months?.takeIf { it in TransportPlanConstants.ALLOWED_MONTHS } ?: 1

    var busSlots by remember(pendingRequest, currentPlan) {
        mutableIntStateOf(initialBus.coerceIn(0, TransportPlanConstants.MAX_PAID_SLOTS))
    }
    var vanSlots by remember(pendingRequest, currentPlan) {
        mutableIntStateOf(initialVan.coerceIn(0, TransportPlanConstants.MAX_PAID_SLOTS))
    }
    var months by remember(pendingRequest) { mutableIntStateOf(initialMonths) }
    var phoneText by remember(pendingRequest, defaultOwnerPhone) {
        mutableStateOf(
            TransportPlanRequestDocument.sanitizePhone(
                pendingRequest?.contactPhone?.ifBlank { defaultOwnerPhone } ?: defaultOwnerPhone
            )
        )
    }
    var noteText by remember(pendingRequest) { mutableStateOf(pendingRequest?.note.orEmpty()) }
    var inlineError by remember { mutableStateOf<String?>(null) }
    var showConfirmPopup by remember { mutableStateOf(false) }
    var showSuccessBanner by remember { mutableStateOf(false) }

    val monthlyEstimateRs = pricing.estimateMonthlyRs(busSlots, vanSlots)
    val totalEstimateRs = pricing.estimateTotalRs(busSlots, vanSlots, months)

    val entitlementInputs = remember(routes) { TransportPlanEngine.toEntitlementInputs(routes) }
    val demotedVehicles = remember(entitlementInputs, currentPlan, busSlots, vanSlots, nowMs) {
        TransportPlanEngine.previewSlotReductionDemotions(
            vehicles = entitlementInputs,
            currentPlan = currentPlan,
            proposedBusSlots = busSlots,
            proposedVanSlots = vanSlots,
            nowMs = nowMs
        )
    }

    GlassBackdropCanvas(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .testTag("choose_transport_plan_screen")
            ) {
                // Header
                GlassSurface(
                    shape = RoundedCornerShape(0.dp),
                    intensity = GlassIntensity.Regular,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = spacing.sm, vertical = spacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("choose_plan_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = p10Label(isHindi, "वापस", "Back"),
                                tint = colors.textPrimary
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            AdaptiveTitleText(
                                text = p10Label(isHindi, "परिवहन प्लान चुनें", "Choose Transport Plan"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary,
                                maxLines = 1
                            )
                            Text(
                                text = p10Label(
                                    isHindi,
                                    "मासिक स्लॉट • लाइव GPS (हर 2 मिनट) + विज्ञापन-मुक्त ड्राइवर ऐप",
                                    "Monthly slots • Live GPS (every 2 min) + ad-free driver app"
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(spacing.md),
                    verticalArrangement = Arrangement.spacedBy(spacing.md)
                ) {
                    if (showSuccessBanner) {
                        StatusMessageBox(
                            message = p10Label(
                                isHindi,
                                "अनुरोध भेज दिया गया है। सक्रियण ऐप टीम द्वारा किया जाएगा — हम आपसे संपर्क करेंगे।",
                                "Request sent. Activation is done by the app team — we will contact you."
                            ),
                            tone = StatusMessageTone.SUCCESS,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("transport_plan_success_banner")
                        )
                    }

                    // Free allowance overview
                    GlassSurface(
                        shape = RoundedCornerShape(radii.md),
                        intensity = GlassIntensity.Subtle,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(spacing.md),
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = colors.primaryAccent,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(18.dp)
                            )
                            Text(
                                text = p10Label(
                                    isHindi,
                                    "हर स्कूल को 1 बस + 1 वैन हमेशा फ़्री मिलती है (मैनुअल स्टॉप टिक, विज्ञापन सहित)। अतिरिक्त या GPS वाले वाहनों के लिए नीचे मासिक स्लॉट चुनें।",
                                    "Every school includes 1 Bus + 1 Van FREE (manual stop ticks, with ads). Select monthly paid slots below for live GPS and an ad-free driver app."
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Bus & Van steppers
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                            SlotStepperRow(
                                title = p10Label(isHindi, "बस पेड स्लॉट", "Bus paid slots"),
                                subtitle = p10Label(
                                    isHindi,
                                    "अनुमानित ₹${pricing.safeBusPriceRs}/माह (GST सहित)",
                                    "Estimate ₹${pricing.safeBusPriceRs}/month (GST incl.)"
                                ),
                                count = busSlots,
                                onDecrement = { if (busSlots > 0) busSlots-- },
                                onIncrement = { if (busSlots < TransportPlanConstants.MAX_PAID_SLOTS) busSlots++ },
                                minusTag = "choose_plan_bus_minus",
                                countTag = "choose_plan_bus_count",
                                plusTag = "choose_plan_bus_plus",
                                isHindi = isHindi
                            )

                            HorizontalDivider(color = colors.glassSubtleBorder)

                            SlotStepperRow(
                                title = p10Label(isHindi, "वैन पेड स्लॉट", "Van paid slots"),
                                subtitle = p10Label(
                                    isHindi,
                                    "अनुमानित ₹${pricing.safeVanPriceRs}/माह (GST सहित)",
                                    "Estimate ₹${pricing.safeVanPriceRs}/month (GST incl.)"
                                ),
                                count = vanSlots,
                                onDecrement = { if (vanSlots > 0) vanSlots-- },
                                onIncrement = { if (vanSlots < TransportPlanConstants.MAX_PAID_SLOTS) vanSlots++ },
                                minusTag = "choose_plan_van_minus",
                                countTag = "choose_plan_van_count",
                                plusTag = "choose_plan_van_plus",
                                isHindi = isHindi
                            )
                        }
                    }

                    // Duration selector (1 / 3 / 6 / 12 months)
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                            Text(
                                text = p10Label(isHindi, "अवधि चुनें (महीने)", "Duration (months)"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                                verticalArrangement = Arrangement.spacedBy(spacing.xs)
                            ) {
                                TransportPlanConstants.ALLOWED_MONTHS.forEach { m ->
                                    GlassChip(
                                        label = p10Label(
                                            isHindi,
                                            if (m == 1) "1 महीना" else "$m महीने",
                                            if (m == 1) "1 month" else "$m months"
                                        ),
                                        selected = months == m,
                                        onClick = { months = m },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("choose_plan_months_$m")
                                    )
                                }
                            }
                        }
                    }

                    // Estimate card
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("choose_plan_estimate_card")
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = p10Label(isHindi, "अनुमानित शुल्क (Estimate)", "Estimated total (Estimate)"),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                Surface(
                                    color = colors.positiveAmountContainer,
                                    shape = RoundedCornerShape(radii.pill)
                                ) {
                                    Text(
                                        text = p10Label(isHindi, "GST सहित", "GST incl."),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.positiveAmount,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Text(
                                text = "₹$totalEstimateRs",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = colors.primaryAccent,
                                modifier = Modifier.testTag("choose_plan_total_price")
                            )
                            Text(
                                text = p10Label(
                                    isHindi,
                                    "₹$monthlyEstimateRs/माह × $months माह ($busSlots बस × ₹${pricing.safeBusPriceRs} + $vanSlots वैन × ₹${pricing.safeVanPriceRs})। अंतिम बिलिंग ऐप टीम द्वारा कन्फ़र्म की जाएगी।",
                                    "₹$monthlyEstimateRs/month × $months month(s) ($busSlots bus × ₹${pricing.safeBusPriceRs} + $vanSlots van × ₹${pricing.safeVanPriceRs}). Display estimate only."
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                    }

                    // Demotion warning when reducing slots below currently paid vehicles
                    if (demotedVehicles.isNotEmpty()) {
                        val names = demotedVehicles.joinToString(", ") { it.displayName.ifBlank { it.busKey } }
                        StatusMessageBox(
                            message = p10Label(
                                isHindi,
                                "स्लॉट कम करने पर ये वाहन GPS व विज्ञापन-मुक्त श्रेणी से हटकर फ़्री/सीमा से बाहर हो जाएँगे: $names",
                                "Reducing slots will move these vehicles off live GPS & ad-free: $names"
                            ),
                            tone = StatusMessageTone.WARNING,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("choose_plan_demotion_warning")
                        )
                    }

                    // Owner contact phone & note
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                            Text(
                                text = p10Label(isHindi, "संपर्क विवरण", "Owner Contact Details"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            GlassTextField(
                                value = phoneText,
                                onValueChange = {
                                    phoneText = TransportPlanRequestDocument.sanitizePhone(it)
                                    inlineError = null
                                },
                                label = p10Label(isHindi, "स्वामी का फ़ोन नंबर *", "Owner phone number *"),
                                placeholder = "+919876543210",
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("choose_plan_phone_input")
                            )
                            GlassTextField(
                                value = noteText,
                                onValueChange = {
                                    noteText = it.take(TransportPlanConstants.MAX_NOTE_LEN)
                                    inlineError = null
                                },
                                label = p10Label(isHindi, "नोट (वैकल्पिक)", "Note (optional)"),
                                placeholder = p10Label(
                                    isHindi,
                                    "कॉल करने का समय या कोई विशेष अनुरोध",
                                    "Preferred call time or any note"
                                ),
                                singleLine = false,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("choose_plan_note_input")
                            )
                        }
                    }

                    inlineError?.let { err ->
                        StatusMessageBox(
                            message = err,
                            tone = StatusMessageTone.DANGER,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("choose_plan_error_banner")
                        )
                    }

                    GlassButton(
                        text = if (isSubmitting) {
                            p10Label(isHindi, "अनुरोध भेजा जा रहा है…", "Sending request…")
                        } else {
                            p10Label(isHindi, "सक्रियण का अनुरोध करें", "Request activation")
                        },
                        onClick = {
                            val cleanPhone = TransportPlanRequestDocument.sanitizePhone(phoneText)
                            val phoneErr = TransportPlanRequestDocument.validatePhone(cleanPhone)
                            if (busSlots == 0 && vanSlots == 0 && (currentPlan?.safeBusSlots ?: 0) == 0 && (currentPlan?.safeVanSlots ?: 0) == 0) {
                                inlineError = p10Label(
                                    isHindi,
                                    "कृपया कम से कम 1 बस या 1 वैन स्लॉट चुनें।",
                                    "Please select at least 1 bus or 1 van slot."
                                )
                            } else if (phoneErr != null) {
                                inlineError = p10Label(
                                    isHindi,
                                    "कृपया मान्य फ़ोन नंबर दर्ज करें (7–15 अंक)।",
                                    phoneErr
                                )
                            } else {
                                inlineError = null
                                showConfirmPopup = true
                            }
                        },
                        enabled = !isSubmitting,
                        variant = GlassButtonVariant.Primary,
                        leadingIcon = Icons.Default.CheckCircle,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("choose_plan_submit_button")
                    )

                    if (pendingRequest != null && onCancelPendingRequest != null) {
                        GlassButton(
                            text = p10Label(isHindi, "पिछला अनुरोध रद्द करें", "Cancel pending request"),
                            onClick = {
                                onCancelPendingRequest { ok, err ->
                                    if (!ok && !err.isNullOrBlank()) {
                                        inlineError = err
                                    } else if (ok) {
                                        showSuccessBanner = false
                                    }
                                }
                            },
                            enabled = !isSubmitting,
                            variant = GlassButtonVariant.Secondary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("choose_plan_cancel_request_button")
                        )
                    }
                }
            }
        }
    }

    if (showConfirmPopup) {
        GlassDialog(
            onDismissRequest = { showConfirmPopup = false },
            title = p10Label(isHindi, "अनुरोध की पुष्टि करें", "Confirm activation request"),
            confirmLabel = p10Label(isHindi, "पुष्टि करें और भेजें", "Confirm & Send"),
            onConfirm = {
                showConfirmPopup = false
                onSubmitRequest(busSlots, vanSlots, months, phoneText, noteText) { ok, err ->
                    if (ok) {
                        inlineError = null
                        showSuccessBanner = true
                    } else {
                        inlineError = err ?: p10Label(
                            isHindi,
                            "अनुरोध नहीं भेजा जा सका।",
                            "Could not send activation request."
                        )
                    }
                }
            },
            dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("choose_plan_confirm_dialog"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = p10Label(
                        isHindi,
                        "• बस स्लॉट: $busSlots\n• वैन स्लॉट: $vanSlots\n• अवधि: $months माह\n• अनुमानित राशि: ₹$totalEstimateRs (GST सहित)\n• संपर्क नंबर: $phoneText",
                        "• Bus slots: $busSlots\n• Van slots: $vanSlots\n• Duration: $months month(s)\n• Estimate: ₹$totalEstimateRs (GST incl.)\n• Phone: $phoneText"
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary
                )
                Text(
                    text = p10Label(
                        isHindi,
                        "अभी कोई ऑनलाइन भुगतान नहीं होगा। हमारी टीम आपसे संपर्क करके प्लान सक्रिय करेगी।",
                        "No payment is charged here. Our team will contact you to activate the plan."
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        }
    }
}

@Composable
private fun SlotStepperRow(
    title: String,
    subtitle: String,
    count: Int,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    minusTag: String,
    countTag: String,
    plusTag: String,
    isHindi: Boolean
) {
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(radii.sm),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                IconButton(
                    onClick = onDecrement,
                    enabled = count > 0,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag(minusTag)
                ) {
                    Icon(
                        imageVector = Icons.Default.Remove,
                        contentDescription = p10Label(isHindi, "कम करें", "Decrease $title"),
                        tint = if (count > 0) colors.textPrimary else colors.textSecondary.copy(alpha = 0.4f)
                    )
                }
            }
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .widthIn(min = 28.dp)
                    .testTag(countTag)
            )
            Surface(
                shape = RoundedCornerShape(radii.sm),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                IconButton(
                    onClick = onIncrement,
                    enabled = count < TransportPlanConstants.MAX_PAID_SLOTS,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag(plusTag)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = p10Label(isHindi, "बढ़ाएँ", "Increase $title"),
                        tint = if (count < TransportPlanConstants.MAX_PAID_SLOTS) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            colors.textSecondary.copy(alpha = 0.4f)
                        }
                    )
                }
            }
        }
    }
}
