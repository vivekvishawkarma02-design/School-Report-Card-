package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.data.StudentEntity
import com.example.domain.FeeHeadType
import com.example.domain.FeePolicyConfig
import com.example.domain.FeePolicyEngine
import com.example.domain.FeePolicyInputLine
import com.example.domain.FeeRoundingMode
import com.example.domain.InstitutionEnvironment
import com.example.domain.LeaveSubDateUtils
import com.example.domain.OneTimeStudentApplicability
import com.example.domain.StudentFeeOverride
import com.example.ui.design.formatIndianRupees
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.designsystem.SectionHeader
import com.example.ui.designsystem.StatusChip
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.designsystem.rememberScrollBottomPadding
import com.example.ui.theme.AppTheme
import kotlin.math.roundToLong

private enum class FeePolicyEditorTarget {
    LATE_FINE,
    INSTALLMENTS,
    SIBLING_DISCOUNT,
    CONCESSION,
    ONE_TIME_ADMISSION
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FeePolicySettingsScreen(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel? = null,
    onSavePolicyOverride: ((FeePolicyConfig, (Boolean, String?) -> Unit) -> Unit)? = null,
    onBack: () -> Unit
) {
    val hi = uiState.phase10HindiLabels
    val schoolDocId = uiState.activeSchoolDocId
    val schoolDisplayName = com.example.ui.designsystem.SchoolIdentityLabels.schoolDisplayName(
        uiState.activeSchool,
        hi
    )
    val savedPolicy = remember(uiState.feePolicies, schoolDocId) {
        uiState.feePolicyForSchool(schoolDocId)
    }
    var draftPolicy by remember(savedPolicy) { mutableStateOf(savedPolicy) }
    var activeEditor by remember { mutableStateOf<FeePolicyEditorTarget?>(null) }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var saveAuditNote by remember { mutableStateOf("") }

    val canEdit = uiState.canEditFeePolicyForSchool(schoolDocId)
    val hasUnsavedChanges = draftPolicy != savedPolicy
    val validationIssues = remember(draftPolicy) {
        FeePolicyEngine.validatePolicy(draftPolicy)
    }
    val hasBlockingErrors = validationIssues.any { it.isBlocking }

    // Live "Try it / आज़माएँ" calculator state (empty amount by default — no preset fee numbers)
    var trySampleRupeesText by remember { mutableStateOf("") }
    var tryDueDateIso by remember { mutableStateOf(LeaveSubDateUtils.todayIso()) }
    var tryAsOfDateIso by remember { mutableStateOf(LeaveSubDateUtils.todayIso()) }
    var tryChildOrder by remember { mutableStateOf(1) }
    var trySelectedConcessionId by remember { mutableStateOf("") }
    var tryNewAdmission by remember { mutableStateOf(true) }

    val requestExit: () -> Unit = {
        if (hasUnsavedChanges) {
            showDiscardDialog = true
        } else {
            onBack()
        }
    }

    BackHandler(onBack = requestExit)

    val bottomPadding = rememberScrollBottomPadding()
    val policyAuditLogs = remember(uiState.feeAuditLogs, schoolDocId) {
        uiState.feeAuditLogs.filter {
            it.action == "FEE_POLICY_SAVED" &&
                (schoolDocId.isBlank() || it.schoolId == schoolDocId)
        }.take(8)
    }

    GlassBackdropCanvas(
        modifier = Modifier
            .fillMaxSize()
            .testTag("fee_policy_settings_screen")
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                val env = rememberActiveInstitutionEnvironment(uiState)
                GlassTopBar(
                    title = if (env == InstitutionEnvironment.SCHOOL) {
                        if (hi) "फ़ीस नियम" else "Fee Rules"
                    } else {
                        if (hi) "बैच फ़ीस नियम" else "Batch Fee Rules"
                    },
                    subtitle = if (hi) {
                        "$schoolDisplayName • संस्करण ${savedPolicy.policyRevision}"
                    } else {
                        "$schoolDisplayName • Revision ${savedPolicy.policyRevision}"
                    },
                    onNavigationClick = requestExit
                )
            }
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
                    .padding(horizontal = AppTheme.spacing.md)
                    .testTag("fee_policy_settings_list"),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    top = AppTheme.spacing.md,
                    bottom = bottomPadding
                ),
                verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.md)
            ) {
                if (!canEdit) {
                    item(key = "view_only_banner") {
                        StatusMessageBox(
                            tone = StatusMessageTone.INFO,
                            icon = Icons.Default.Lock,
                            title = if (hi) "केवल देखने की अनुमति" else "View-Only Access",
                            message = if (hi) {
                                "फ़ीस नियम केवल स्कूल स्वामी, व्यवस्थापक, या सेटिंग्स व फ़ीस संपादन अनुमति वाले सदस्य बदल सकते हैं।"
                            } else {
                                "Only the School Owner, Admin, or members with Fees/Settings Edit access can modify fee rules."
                            },
                            modifier = Modifier.testTag("fee_policy_view_only_banner")
                        )
                    }
                }

                if (validationIssues.isNotEmpty()) {
                    item(key = "validation_banner") {
                        val firstMsg = if (hi) validationIssues.first().messageHi else validationIssues.first().messageEn
                        StatusMessageBox(
                            tone = StatusMessageTone.WARNING,
                            icon = Icons.Default.Warning,
                            title = if (hi) "कृपया ये नियम जांचें (${validationIssues.size})" else "Check Configuration (${validationIssues.size})",
                            message = firstMsg,
                            modifier = Modifier.testTag("fee_policy_validation_banner")
                        )
                    }
                }

                item(key = "general_settings_card") {
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 720.dp)
                            .testTag("fee_policy_general_card"),
                        intensity = GlassIntensity.Subtle
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (hi) "सामान्य फ़ीस नीति" else "General Policy Settings",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    softWrap = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp)
                                )
                                StatusChip(
                                    text = if (draftPolicy.isAllOff) {
                                        if (hi) "सभी बंद" else "All OFF"
                                    } else {
                                        if (hi) "कस्टम नियम चालू" else "Custom Rules ON"
                                    },
                                    tone = if (draftPolicy.isAllOff) StatusMessageTone.NEUTRAL else StatusMessageTone.SUCCESS
                                )
                            }

                            Text(
                                text = if (hi) {
                                    "प्रत्येक नियम डिफ़ॉल्ट रूप से बंद रहता है। चालू किए गए नियम तय तिथि के बाद की रसीदों और बकाया पर लागू होंगे — पुरानी रसीदें अपरिवर्तित रहेंगी।"
                                } else {
                                    "Every rule defaults to OFF. Enabled rules apply from the effective date onward without altering past issued receipts."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = AppTheme.colors.textSecondary
                            )

                            GlassTextField(
                                value = draftPolicy.effectiveFromDateIso,
                                onValueChange = { raw ->
                                    if (canEdit) {
                                        draftPolicy = draftPolicy.copy(effectiveFromDateIso = raw.trim())
                                    }
                                },
                                label = if (hi) "लागू होने की तिथि (खाली = तुरंत)" else "Effective From Date (blank = immediate)",
                                placeholder = if (hi) "उदा. 2026-04-01" else "e.g. 2026-04-01",
                                enabled = canEdit,
                                modifier = Modifier.testTag("fee_policy_effective_date_input")
                            )

                            Text(
                                text = if (hi) "रुपये राउंडिंग मोड" else "Rupee Rounding Mode",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FeeRoundingMode.entries.forEach { rm ->
                                    GlassChip(
                                        label = if (hi) rm.labelHi else rm.labelEn,
                                        selected = draftPolicy.roundingMode == rm,
                                        enabled = canEdit,
                                        onClick = {
                                            draftPolicy = draftPolicy.copy(roundingMode = rm)
                                        },
                                        modifier = Modifier.testTag("fee_policy_rounding_${rm.wireValue}")
                                    )
                                }
                            }
                        }
                    }
                }

                // 5 RULE CARDS
                item(key = "rule_late_fine") {
                    FeeRuleGroupCard(
                        title = if (hi) "1. विलंब शुल्क" else "1. Late Fine",
                        summary = FeePolicyEngine.summarizeLateFineRule(draftPolicy.lateFinePolicy, hi),
                        enabled = draftPolicy.lateFinePolicy.enabled,
                        canEdit = canEdit,
                        cardTestTag = "fee_policy_card_late_fine",
                        switchTestTag = "fee_policy_switch_late_fine",
                        configureTestTag = "fee_policy_configure_late_fine",
                        isHindi = hi,
                        onToggle = { turnOn ->
                            if (turnOn && draftPolicy.lateFinePolicy.amountPaise <= 0L && draftPolicy.lateFinePolicy.percentBps <= 0) {
                                activeEditor = FeePolicyEditorTarget.LATE_FINE
                            } else {
                                draftPolicy = draftPolicy.copy(
                                    lateFinePolicy = draftPolicy.lateFinePolicy.copy(enabled = turnOn)
                                )
                            }
                        },
                        onConfigure = { activeEditor = FeePolicyEditorTarget.LATE_FINE }
                    )
                }

                item(key = "rule_installments") {
                    FeeRuleGroupCard(
                        title = if (hi) "2. किस्त योजनाएँ" else "2. Installments",
                        summary = FeePolicyEngine.summarizeInstallmentRule(draftPolicy.installmentPolicy, hi),
                        enabled = draftPolicy.installmentPolicy.enabled,
                        canEdit = canEdit,
                        cardTestTag = "fee_policy_card_installments",
                        switchTestTag = "fee_policy_switch_installments",
                        configureTestTag = "fee_policy_configure_installments",
                        isHindi = hi,
                        onToggle = { turnOn ->
                            if (turnOn && draftPolicy.installmentPolicy.plans.isEmpty()) {
                                activeEditor = FeePolicyEditorTarget.INSTALLMENTS
                            } else {
                                draftPolicy = draftPolicy.copy(
                                    installmentPolicy = draftPolicy.installmentPolicy.copy(enabled = turnOn)
                                )
                            }
                        },
                        onConfigure = { activeEditor = FeePolicyEditorTarget.INSTALLMENTS }
                    )
                }

                item(key = "rule_sibling_discount") {
                    FeeRuleGroupCard(
                        title = if (hi) "3. भाई-बहन छूट" else "3. Sibling Discount",
                        summary = FeePolicyEngine.summarizeSiblingDiscountRule(draftPolicy.siblingDiscountPolicy, hi),
                        enabled = draftPolicy.siblingDiscountPolicy.enabled,
                        canEdit = canEdit,
                        cardTestTag = "fee_policy_card_sibling",
                        switchTestTag = "fee_policy_switch_sibling",
                        configureTestTag = "fee_policy_configure_sibling",
                        isHindi = hi,
                        onToggle = { turnOn ->
                            if (turnOn && draftPolicy.siblingDiscountPolicy.tiers.isEmpty()) {
                                activeEditor = FeePolicyEditorTarget.SIBLING_DISCOUNT
                            } else {
                                draftPolicy = draftPolicy.copy(
                                    siblingDiscountPolicy = draftPolicy.siblingDiscountPolicy.copy(enabled = turnOn)
                                )
                            }
                        },
                        onConfigure = { activeEditor = FeePolicyEditorTarget.SIBLING_DISCOUNT }
                    )
                }

                item(key = "rule_concession") {
                    FeeRuleGroupCard(
                        title = if (hi) "4. छात्रवृत्ति और छूट" else "4. Scholarship & Concession",
                        summary = FeePolicyEngine.summarizeConcessionRule(draftPolicy.concessionPolicy, hi),
                        enabled = draftPolicy.concessionPolicy.enabled,
                        canEdit = canEdit,
                        cardTestTag = "fee_policy_card_concession",
                        switchTestTag = "fee_policy_switch_concession",
                        configureTestTag = "fee_policy_configure_concession",
                        isHindi = hi,
                        onToggle = { turnOn ->
                            if (turnOn && draftPolicy.concessionPolicy.types.isEmpty()) {
                                activeEditor = FeePolicyEditorTarget.CONCESSION
                            } else {
                                draftPolicy = draftPolicy.copy(
                                    concessionPolicy = draftPolicy.concessionPolicy.copy(enabled = turnOn)
                                )
                            }
                        },
                        onConfigure = { activeEditor = FeePolicyEditorTarget.CONCESSION }
                    )
                }

                item(key = "rule_one_time_admission") {
                    FeeRuleGroupCard(
                        title = if (hi) "5. प्रवेश व एकमुश्त शुल्क" else "5. Admission / One-Time Fees",
                        summary = FeePolicyEngine.summarizeOneTimeAdmissionRule(draftPolicy.oneTimeAdmissionPolicy, hi),
                        enabled = draftPolicy.oneTimeAdmissionPolicy.enabled,
                        canEdit = canEdit,
                        cardTestTag = "fee_policy_card_one_time",
                        switchTestTag = "fee_policy_switch_one_time",
                        configureTestTag = "fee_policy_configure_one_time",
                        isHindi = hi,
                        onToggle = { turnOn ->
                            if (turnOn && draftPolicy.oneTimeAdmissionPolicy.heads.isEmpty()) {
                                activeEditor = FeePolicyEditorTarget.ONE_TIME_ADMISSION
                            } else {
                                draftPolicy = draftPolicy.copy(
                                    oneTimeAdmissionPolicy = draftPolicy.oneTimeAdmissionPolicy.copy(enabled = turnOn)
                                )
                            }
                        },
                        onConfigure = { activeEditor = FeePolicyEditorTarget.ONE_TIME_ADMISSION }
                    )
                }

                // LIVE TRY-IT PREVIEW CALCULATOR
                item(key = "try_it_preview") {
                    val samplePaise = ((trySampleRupeesText.trim().toDoubleOrNull() ?: 0.0) * 100.0)
                        .roundToLong()
                        .coerceAtLeast(0L)
                    val previewResult = remember(
                        draftPolicy,
                        samplePaise,
                        tryDueDateIso,
                        tryAsOfDateIso,
                        tryChildOrder,
                        trySelectedConcessionId,
                        tryNewAdmission,
                        uiState.filter.session
                    ) {
                        val syntheticFamily = if (tryChildOrder > 1) {
                            (1..tryChildOrder).map { idx ->
                                val stDocId = if (idx == tryChildOrder) "preview_target" else "preview_sib_$idx"
                                stDocId to StudentEntity(
                                    id = idx.toLong(),
                                    schoolId = uiState.activeSchool.id,
                                    session = uiState.filter.session,
                                    admNo = "PRV-$idx",
                                    name = "Student $idx",
                                    fatherName = "",
                                    motherName = "",
                                    dob = "201${5 + idx}-01-01",
                                    mobile = "",
                                    address = "",
                                    className = uiState.activeSchoolClassNames.firstOrNull().orEmpty(),
                                    section = "A",
                                    rollNo = idx,
                                    siblingGroupId = "PREVIEW_FAM"
                                )
                            }
                        } else emptyList()
                        val targetStudent = syntheticFamily.lastOrNull()?.second ?: StudentEntity(
                            id = 1L,
                            schoolId = uiState.activeSchool.id,
                            session = uiState.filter.session,
                            admNo = "PRV-1",
                            name = "Sample Student",
                            fatherName = "",
                            motherName = "",
                            dob = "2016-01-01",
                            mobile = "",
                            address = "",
                            className = uiState.activeSchoolClassNames.firstOrNull().orEmpty(),
                            section = "A",
                            rollNo = 1,
                            admissionDate = if (tryNewAdmission) tryAsOfDateIso else "2020-04-01"
                        )
                        val lines = buildList {
                            if (samplePaise > 0L) {
                                add(
                                    FeePolicyInputLine(
                                        lineId = "PREVIEW|${FeeHeadType.TUITION.key}",
                                        headKey = FeeHeadType.TUITION.key,
                                        title = if (hi) "नमूना मासिक शुल्क" else "Sample Tuition Fee",
                                        monthCode = "APR",
                                        baseAmountPaise = samplePaise,
                                        explicitDueDateIso = tryDueDateIso.trim()
                                    )
                                )
                            }
                            if (draftPolicy.oneTimeAdmissionPolicy.enabled) {
                                draftPolicy.oneTimeAdmissionPolicy.heads.forEach { head ->
                                    val matches = when (head.studentApplicability) {
                                        OneTimeStudentApplicability.NEW_ONLY -> tryNewAdmission
                                        OneTimeStudentApplicability.OLD_ONLY -> !tryNewAdmission
                                        OneTimeStudentApplicability.ALL -> true
                                    }
                                    if (matches && head.defaultAmountPaise > 0L) {
                                        add(
                                            FeePolicyInputLine(
                                                lineId = "ONETIME|${head.id}",
                                                headKey = head.headKey(),
                                                title = head.name,
                                                baseAmountPaise = head.defaultAmountPaise,
                                                isOneTimeAdmissionHead = true,
                                                isRefundableOneTime = head.refundable
                                            )
                                        )
                                    }
                                }
                            }
                        }
                        val effectiveOverride = if (trySelectedConcessionId.isNotBlank()) {
                            StudentFeeOverride(
                                schoolId = schoolDocId,
                                session = uiState.filter.session,
                                studentId = "preview_target",
                                studentName = targetStudent.name,
                                concessionTypeId = trySelectedConcessionId,
                                remark = "Preview"
                            )
                        } else null
                        FeePolicyEngine.evaluateFeeCalculation(
                            policy = draftPolicy,
                            inputLines = lines,
                            student = targetStudent,
                            studentDocId = "preview_target",
                            session = uiState.filter.session,
                            asOfDateIso = tryAsOfDateIso.trim(),
                            override = effectiveOverride,
                            allSchoolStudentsWithDocIds = syntheticFamily,
                            classOrder = uiState.activeSchoolClassNames,
                            applySiblingDiscountToggle = tryChildOrder > 1,
                            confirmHeuristicSiblingDiscount = true
                        )
                    }

                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 720.dp)
                            .testTag("fee_policy_try_it_card"),
                        intensity = GlassIntensity.Regular
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                androidx.compose.material3.Icon(
                                    imageVector = Icons.Default.Calculate,
                                    contentDescription = null,
                                    tint = AppTheme.colors.primaryAccent
                                )
                                Column {
                                    Text(
                                        text = if (hi) "आज़माएँ — लाइव गणना पूर्वावलोकन" else "Try It — Live Policy Preview",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (hi) {
                                            "कोई भी नमूना शुल्क दर्ज कर सभी नियमों का कुल योग देखें"
                                        } else {
                                            "Enter any sample fee amount to test how your rules calculate"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = AppTheme.colors.textSecondary
                                    )
                                }
                            }

                            GlassTextField(
                                value = trySampleRupeesText,
                                onValueChange = { trySampleRupeesText = it },
                                label = if (hi) "नमूना शुल्क राशि (₹)" else "Sample Base Fee (₹)",
                                placeholder = if (hi) "उदा. 2000" else "e.g. 2000",
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.testTag("fee_policy_try_amount_input")
                            )

                            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                val tightDates = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                                if (tightDates) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        GlassTextField(
                                            value = tryDueDateIso,
                                            onValueChange = { tryDueDateIso = it.trim() },
                                            label = if (hi) "नियत तिथि" else "Due Date",
                                            placeholder = if (hi) "उदा. 2026-07-10" else "e.g. 2026-07-10",
                                            modifier = Modifier.fillMaxWidth().testTag("fee_policy_try_due_date_input")
                                        )
                                        GlassTextField(
                                            value = tryAsOfDateIso,
                                            onValueChange = { tryAsOfDateIso = it.trim() },
                                            label = if (hi) "भुगतान तिथि" else "Pay Date",
                                            placeholder = if (hi) "उदा. 2026-07-15" else "e.g. 2026-07-15",
                                            modifier = Modifier.fillMaxWidth().testTag("fee_policy_try_pay_date_input")
                                        )
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            GlassTextField(
                                                value = tryDueDateIso,
                                                onValueChange = { tryDueDateIso = it.trim() },
                                                label = if (hi) "नियत तिथि" else "Due Date",
                                                placeholder = if (hi) "उदा. 2026-07-10" else "e.g. 2026-07-10",
                                                modifier = Modifier.testTag("fee_policy_try_due_date_input")
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            GlassTextField(
                                                value = tryAsOfDateIso,
                                                onValueChange = { tryAsOfDateIso = it.trim() },
                                                label = if (hi) "भुगतान तिथि" else "Pay Date",
                                                placeholder = if (hi) "उदा. 2026-07-15" else "e.g. 2026-07-15",
                                                modifier = Modifier.testTag("fee_policy_try_pay_date_input")
                                            )
                                        }
                                    }
                                }
                            }

                            if (draftPolicy.siblingDiscountPolicy.enabled) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf(1, 2, 3).forEach { ord ->
                                        GlassChip(
                                            label = when (ord) {
                                                1 -> if (hi) "पहला बच्चा" else "1st child"
                                                2 -> if (hi) "दूसरा बच्चा" else "2nd child"
                                                else -> if (hi) "तीसरा बच्चा" else "3rd child"
                                            },
                                            selected = tryChildOrder == ord,
                                            onClick = { tryChildOrder = ord }
                                        )
                                    }
                                }
                            }

                            if (draftPolicy.concessionPolicy.enabled && draftPolicy.concessionPolicy.types.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    GlassChip(
                                        label = if (hi) "कोई छात्रवृत्ति नहीं" else "No Scholarship",
                                        selected = trySelectedConcessionId.isBlank(),
                                        onClick = { trySelectedConcessionId = "" }
                                    )
                                    draftPolicy.concessionPolicy.types.forEach { ct ->
                                        GlassChip(
                                            label = ct.name,
                                            selected = trySelectedConcessionId == ct.id,
                                            onClick = { trySelectedConcessionId = ct.id }
                                        )
                                    }
                                }
                            }

                            if (draftPolicy.oneTimeAdmissionPolicy.enabled) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (hi) "नया प्रवेश छात्र" else "Simulate New Admission",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Switch(checked = tryNewAdmission, onCheckedChange = { tryNewAdmission = it })
                                }
                            }

                            HorizontalDivider()

                            Column(
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.testTag("fee_policy_try_it_breakdown")
                            ) {
                                PreviewSummaryRow(
                                    label = if (hi) "मूल शुल्क + एकमुश्त" else "Base + One-Time Fee",
                                    value = formatIndianRupees(previewResult.baseTotalRupees)
                                )
                                if (previewResult.siblingDiscountTotalRupees > 0) {
                                    PreviewSummaryRow(
                                        label = if (hi) "भाई-बहन छूट" else "Sibling Discount",
                                        value = "-${formatIndianRupees(previewResult.siblingDiscountTotalRupees)}",
                                        valueColor = AppTheme.colors.positiveAmount
                                    )
                                }
                                if (previewResult.scholarshipConcessionTotalRupees > 0) {
                                    PreviewSummaryRow(
                                        label = if (hi) "छात्रवृत्ति / छूट" else "Scholarship / Concession",
                                        value = "-${formatIndianRupees(previewResult.scholarshipConcessionTotalRupees)}",
                                        valueColor = AppTheme.colors.positiveAmount
                                    )
                                }
                                if (previewResult.lateFineComputedRupees > 0) {
                                    PreviewSummaryRow(
                                        label = if (hi) "विलंब शुल्क" else "Late Fine",
                                        value = "+${formatIndianRupees(previewResult.lateFineComputedRupees)}",
                                        valueColor = AppTheme.colors.warningMoneyDue
                                    )
                                }
                                PreviewSummaryRow(
                                    label = if (hi) "कुल देय राशि" else "Net Payable Total",
                                    value = formatIndianRupees(previewResult.netPayableTotalRupees),
                                    isBold = true
                                )
                            }
                        }
                    }
                }

                if (canEdit) {
                    item(key = "save_controls") {
                        GlassCard(
                            modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp),
                            intensity = GlassIntensity.Prominent
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (hasUnsavedChanges) {
                                    GlassTextField(
                                        value = saveAuditNote,
                                        onValueChange = { saveAuditNote = it },
                                        label = if (hi) "बदलाव टिप्पणी (वैकल्पिक)" else "Change Note (optional)",
                                        placeholder = if (hi) "उदा. सत्र 2026-27 हेतु नया नियम" else "e.g. Updated session policy",
                                        modifier = Modifier.testTag("fee_policy_audit_note_input")
                                    )
                                }
                                GlassButton(
                                    text = if (isSaving) {
                                        if (hi) "सहेजा जा रहा है..." else "Saving..."
                                    } else {
                                        if (hi) "फ़ीस नियम सहेजें" else "Save Fee Rules"
                                    },
                                    leadingIcon = Icons.Default.Check,
                                    enabled = !isSaving && !hasBlockingErrors && (hasUnsavedChanges || onSavePolicyOverride != null),
                                    variant = GlassButtonVariant.Primary,
                                    onClick = {
                                        isSaving = true
                                        val callback: (Boolean, String?) -> Unit = { ok, _ ->
                                            isSaving = false
                                            if (ok) saveAuditNote = ""
                                        }
                                        if (onSavePolicyOverride != null) {
                                            onSavePolicyOverride(draftPolicy, callback)
                                        } else {
                                            viewModel?.saveFeePolicy(
                                                updatedPolicy = draftPolicy,
                                                auditNote = saveAuditNote.trim(),
                                                onResult = callback
                                            ) ?: callback(false, "No ViewModel")
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("fee_policy_save_button")
                                )
                            }
                        }
                    }
                }

                if (policyAuditLogs.isNotEmpty()) {
                    item(key = "change_log_header") {
                        SectionHeader(
                            title = if (hi) "नियम बदलाव लॉग" else "Policy Change Log",
                            subtitle = if (hi) "हाल में सहेजे गए फ़ीस नियम परिवर्तन" else "Recent saved policy updates"
                        )
                    }
                    items(policyAuditLogs, key = { it.id }) { log ->
                        GlassCard(
                            modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp),
                            intensity = GlassIntensity.Subtle
                        ) {
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                androidx.compose.material3.Icon(
                                    imageVector = Icons.Default.History,
                                    contentDescription = null,
                                    tint = AppTheme.colors.primaryAccent
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = log.summary,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = log.actorName.ifBlank { log.actorUid },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AppTheme.colors.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(8.dp)) }
            }
        }
    }

    when (activeEditor) {
        FeePolicyEditorTarget.LATE_FINE -> {
            LateFinePolicyEditorDialog(
                initial = draftPolicy.lateFinePolicy,
                isHindi = hi,
                onSave = { updated ->
                    draftPolicy = draftPolicy.copy(lateFinePolicy = updated)
                    activeEditor = null
                },
                onDismiss = { activeEditor = null }
            )
        }
        FeePolicyEditorTarget.INSTALLMENTS -> {
            InstallmentPolicyEditorDialog(
                initial = draftPolicy.installmentPolicy,
                classNames = uiState.activeSchoolClassNames,
                isHindi = hi,
                onSave = { updated ->
                    draftPolicy = draftPolicy.copy(installmentPolicy = updated)
                    activeEditor = null
                },
                onDismiss = { activeEditor = null }
            )
        }
        FeePolicyEditorTarget.SIBLING_DISCOUNT -> {
            SiblingDiscountPolicyEditorDialog(
                initial = draftPolicy.siblingDiscountPolicy,
                isHindi = hi,
                onSave = { updated ->
                    draftPolicy = draftPolicy.copy(siblingDiscountPolicy = updated)
                    activeEditor = null
                },
                onDismiss = { activeEditor = null }
            )
        }
        FeePolicyEditorTarget.CONCESSION -> {
            ConcessionPolicyEditorDialog(
                initial = draftPolicy.concessionPolicy,
                isHindi = hi,
                onSave = { updated ->
                    draftPolicy = draftPolicy.copy(concessionPolicy = updated)
                    activeEditor = null
                },
                onDismiss = { activeEditor = null }
            )
        }
        FeePolicyEditorTarget.ONE_TIME_ADMISSION -> {
            OneTimeAdmissionPolicyEditorDialog(
                initial = draftPolicy.oneTimeAdmissionPolicy,
                isHindi = hi,
                onSave = { updated ->
                    draftPolicy = draftPolicy.copy(oneTimeAdmissionPolicy = updated)
                    activeEditor = null
                },
                onDismiss = { activeEditor = null }
            )
        }
        null -> Unit
    }

    if (showDiscardDialog) {
        GlassDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = if (hi) "बिना सहेजे बाहर जाएँ?" else "Discard Unsaved Changes?",
            confirmLabel = if (hi) "छोड़ें" else "Discard",
            dismissLabel = if (hi) "यहीं रहें" else "Keep Editing",
            isDestructiveConfirm = true,
            confirmTestTag = "fee_policy_discard_confirm",
            onConfirm = {
                showDiscardDialog = false
                onBack()
            },
            onDismiss = { showDiscardDialog = false }
        ) {
            StatusMessageBox(
                tone = StatusMessageTone.WARNING,
                icon = Icons.Default.Info,
                message = if (hi) {
                    "आपने फ़ीस नियमों में बदलाव किए हैं जो अभी सहेजे नहीं गए हैं।"
                } else {
                    "You have unsaved changes to this school's fee rules."
                }
            )
        }
    }
}

@Composable
private fun FeeRuleGroupCard(
    title: String,
    summary: String,
    enabled: Boolean,
    canEdit: Boolean,
    cardTestTag: String,
    switchTestTag: String,
    configureTestTag: String,
    isHindi: Boolean,
    onToggle: (Boolean) -> Unit,
    onConfigure: () -> Unit
) {
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 720.dp)
            .testTag(cardTestTag),
        intensity = if (enabled) GlassIntensity.Regular else GlassIntensity.Subtle
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (enabled) AppTheme.colors.textPrimary else AppTheme.colors.textSecondary
                    )
                }
                Switch(
                    checked = enabled,
                    enabled = canEdit,
                    onCheckedChange = onToggle,
                    modifier = Modifier.testTag(switchTestTag)
                )
            }
            if (canEdit) {
                GlassButton(
                    text = if (isHindi) "नियम सेटअप / संपादित करें" else "Configure Rule",
                    leadingIcon = Icons.Default.Edit,
                    variant = GlassButtonVariant.Secondary,
                    onClick = onConfigure,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag(configureTestTag)
                )
            }
        }
    }
}

@Composable
private fun PreviewSummaryRow(
    label: String,
    value: String,
    valueColor: Color = AppTheme.colors.textPrimary,
    isBold: Boolean = false
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
        if (tight) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = label,
                    style = if (isBold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall,
                    fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal,
                    color = AppTheme.colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = value,
                    style = if (isBold) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isBold) FontWeight.Bold else FontWeight.SemiBold,
                    color = valueColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = if (isBold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall,
                    fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal,
                    color = AppTheme.colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                Text(
                    text = value,
                    style = if (isBold) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isBold) FontWeight.Bold else FontWeight.SemiBold,
                    color = valueColor
                )
            }
        }
    }
}
