package com.example.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.example.domain.TransportPlanPricingConfig
import com.example.domain.TransportPlanRequestDocument
import com.example.domain.TransportRouteRecord
import com.example.ui.design.AppDialog
import com.example.ui.design.AppTopBar
import com.example.ui.design.DesignTokens
import com.example.ui.design.FormField
import com.example.ui.design.InfoCard
import com.example.ui.design.LocalAppFeedbackHost
import com.example.ui.design.PrimaryButton
import com.example.ui.design.SecondaryButton
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.design.formatIndianRupees
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.designsystem.rememberScrollBottomPadding
import com.example.ui.theme.AppTheme

/**
 * Full-screen Owner-only "Choose Transport Plan" screen.
 * Pure state-driven so it can be thoroughly tested in Robolectric Compose tests
 * (320dp, 1.3x/2.0x font, dark/light, Hindi/English).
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
    val feedback = LocalAppFeedbackHost.current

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
    var phoneError by remember { mutableStateOf<String?>(null) }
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
    val scrollBottomPad = rememberScrollBottomPadding()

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
                AppTopBar(
                    title = p10Label(isHindi, "परिवहन प्लान चुनें", "Choose Transport Plan"),
                    subtitle = p10Label(
                        isHindi,
                        "मासिक स्लॉट • लाइव GPS (हर 2 मिनट) + विज्ञापन-मुक्त ड्राइवर ऐप",
                        "Monthly slots • Live GPS (every 2 min) + ad-free driver app"
                    ),
                    onBack = onBack,
                    backTestTag = "choose_plan_back_button",
                    isHindi = isHindi
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(
                            start = DesignTokens.Spacing.lg,
                            end = DesignTokens.Spacing.lg,
                            top = DesignTokens.Spacing.md,
                            bottom = scrollBottomPad
                        ),
                    verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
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
                    InfoCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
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
                                style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi),
                                color = colors.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Bus & Van steppers
                    InfoCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)) {
                            SlotStepperRow(
                                title = p10Label(isHindi, "बस पेड स्लॉट", "Bus paid slots"),
                                subtitle = p10Label(
                                    isHindi,
                                    "अनुमानित ${formatIndianRupees(pricing.safeBusPriceRs.toLong())}/माह (GST सहित)",
                                    "Estimate ${formatIndianRupees(pricing.safeBusPriceRs.toLong())}/month (GST incl.)"
                                ),
                                count = busSlots,
                                onDecrement = { if (busSlots > 0) busSlots-- },
                                onIncrement = { if (busSlots < TransportPlanConstants.MAX_PAID_SLOTS) busSlots++ },
                                minusTag = "choose_plan_bus_minus",
                                countTag = "choose_plan_bus_count",
                                plusTag = "choose_plan_bus_plus",
                                isHindi = isHindi
                            )

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            SlotStepperRow(
                                title = p10Label(isHindi, "वैन पेड स्लॉट", "Van paid slots"),
                                subtitle = p10Label(
                                    isHindi,
                                    "अनुमानित ${formatIndianRupees(pricing.safeVanPriceRs.toLong())}/माह (GST सहित)",
                                    "Estimate ${formatIndianRupees(pricing.safeVanPriceRs.toLong())}/month (GST incl.)"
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
                    InfoCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)) {
                            Text(
                                text = p10Label(isHindi, "अवधि चुनें (महीने)", "Duration (months)"),
                                style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.titleSmall, isHindi),
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm),
                                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)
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
                                            .heightIn(min = DesignTokens.Spacing.minTouchTarget)
                                            .testTag("choose_plan_months_$m")
                                    )
                                }
                            }
                        }
                    }

                    // Estimate card
                    InfoCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("choose_plan_estimate_card")
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = p10Label(isHindi, "अनुमानित शुल्क", "Estimated total"),
                                    style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.labelLarge, isHindi),
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                StatusChip(
                                    label = p10Label(isHindi, "GST सहित", "GST incl."),
                                    tone = StatusTone.SUCCESS,
                                    isHindi = isHindi
                                )
                            }
                            Text(
                                text = formatIndianRupees(totalEstimateRs.toLong()),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.testTag("choose_plan_total_price")
                            )
                            val busUnitFmt = formatIndianRupees(pricing.safeBusPriceRs.toLong())
                            val vanUnitFmt = formatIndianRupees(pricing.safeVanPriceRs.toLong())
                            Text(
                                text = p10Label(
                                    isHindi,
                                    "${formatIndianRupees(monthlyEstimateRs.toLong())}/माह × $months माह ($busSlots बस × $busUnitFmt + $vanSlots वैन × $vanUnitFmt)। अंतिम बिलिंग ऐप टीम द्वारा कन्फ़र्म की जाएगी।",
                                    "${formatIndianRupees(monthlyEstimateRs.toLong())}/month × $months month(s) ($busSlots bus × $busUnitFmt + $vanSlots van × $vanUnitFmt). Display estimate only."
                                ),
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
                    InfoCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)) {
                            Text(
                                text = p10Label(isHindi, "संपर्क विवरण", "Owner Contact Details"),
                                style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.titleSmall, isHindi),
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            FormField(
                                value = phoneText,
                                onValueChange = {
                                    phoneText = TransportPlanRequestDocument.sanitizePhone(it)
                                    phoneError = null
                                    inlineError = null
                                },
                                label = p10Label(isHindi, "स्वामी का फ़ोन नंबर *", "Owner phone number *"),
                                placeholder = "+919876543210",
                                errorText = phoneError,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                isHindi = isHindi,
                                fieldTestTag = "choose_plan_phone_input",
                                modifier = Modifier.fillMaxWidth()
                            )
                            FormField(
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
                                isHindi = isHindi,
                                fieldTestTag = "choose_plan_note_input",
                                modifier = Modifier.fillMaxWidth()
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

                    PrimaryButton(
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
                                val localizedPhoneErr = p10Label(
                                    isHindi,
                                    "कृपया मान्य फ़ोन नंबर दर्ज करें (7–15 अंक)।",
                                    phoneErr
                                )
                                phoneError = localizedPhoneErr
                                inlineError = localizedPhoneErr
                            } else {
                                phoneError = null
                                inlineError = null
                                showConfirmPopup = true
                            }
                        },
                        enabled = !isSubmitting,
                        loading = isSubmitting,
                        leadingIcon = Icons.Default.CheckCircle,
                        isHindi = isHindi,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("choose_plan_submit_button")
                    )

                    if (pendingRequest != null && onCancelPendingRequest != null) {
                        SecondaryButton(
                            text = p10Label(isHindi, "पिछला अनुरोध रद्द करें", "Cancel pending request"),
                            onClick = {
                                onCancelPendingRequest { ok, err ->
                                    if (!ok && !err.isNullOrBlank()) {
                                        inlineError = err
                                        feedback?.showError(err)
                                    } else if (ok) {
                                        showSuccessBanner = false
                                        feedback?.showSuccess(
                                            p10Label(isHindi, "अनुरोध रद्द कर दिया गया", "Pending request cancelled")
                                        )
                                    }
                                }
                            },
                            enabled = !isSubmitting,
                            isHindi = isHindi,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("choose_plan_cancel_request_button")
                        )
                    }
                }
            }
        }
    }

    if (showConfirmPopup) {
        AppDialog(
            onDismissRequest = { showConfirmPopup = false },
            title = p10Label(isHindi, "अनुरोध की पुष्टि करें", "Confirm activation request"),
            confirmLabel = p10Label(isHindi, "पुष्टि करें और भेजें", "Confirm & Send"),
            onConfirm = {
                showConfirmPopup = false
                onSubmitRequest(busSlots, vanSlots, months, phoneText, noteText) { ok, err ->
                    if (ok) {
                        inlineError = null
                        showSuccessBanner = true
                        feedback?.showSuccess(
                            p10Label(isHindi, "सक्रियण अनुरोध भेजा गया", "Activation request sent")
                        )
                    } else {
                        val msg = err ?: p10Label(
                            isHindi,
                            "अनुरोध नहीं भेजा जा सका।",
                            "Could not send activation request."
                        )
                        inlineError = msg
                        feedback?.showError(msg)
                    }
                }
            },
            dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
            onDismiss = { showConfirmPopup = false },
            isHindi = isHindi
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("choose_plan_confirm_dialog"),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
            ) {
                Text(
                    text = p10Label(
                        isHindi,
                        "• बस स्लॉट: $busSlots\n• वैन स्लॉट: $vanSlots\n• अवधि: $months माह\n• अनुमानित राशि: ${formatIndianRupees(totalEstimateRs)} (जीएसटी सहित)\n• संपर्क नंबर: $phoneText",
                        "• Bus slots: $busSlots\n• Van slots: $vanSlots\n• Duration: $months month(s)\n• Estimate: ${formatIndianRupees(totalEstimateRs)} (GST incl.)\n• Phone: $phoneText"
                    ),
                    style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodyMedium, isHindi),
                    color = colors.textPrimary
                )
                Text(
                    text = p10Label(
                        isHindi,
                        "अभी कोई ऑनलाइन भुगतान नहीं होगा। हमारी टीम आपसे संपर्क करके प्लान सक्रिय करेगी।",
                        "No payment is charged here. Our team will contact you to activate the plan."
                    ),
                    style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi),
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
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.titleSmall, isHindi),
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi),
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(DesignTokens.Spacing.sm))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)
        ) {
            Surface(
                shape = RoundedCornerShape(DesignTokens.Radius.button),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                IconButton(
                    onClick = onDecrement,
                    enabled = count > 0,
                    modifier = Modifier
                        .size(DesignTokens.Spacing.minTouchTarget)
                        .testTag(minusTag)
                ) {
                    Icon(
                        imageVector = Icons.Default.Remove,
                        contentDescription = p10Label(isHindi, "कम करें $title", "Decrease $title"),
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
                shape = RoundedCornerShape(DesignTokens.Radius.button),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                IconButton(
                    onClick = onIncrement,
                    enabled = count < TransportPlanConstants.MAX_PAID_SLOTS,
                    modifier = Modifier
                        .size(DesignTokens.Spacing.minTouchTarget)
                        .testTag(plusTag)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = p10Label(isHindi, "बढ़ाएँ $title", "Increase $title"),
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
