package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.EntityLookup
import com.example.domain.LeaveSubDateUtils
import com.example.domain.PaymentMode
import com.example.domain.SalaryAdvanceStatus
import com.example.domain.SalaryComponentItem
import com.example.domain.SalaryMonthlyRecord
import com.example.domain.SalaryRuleConfig
import com.example.domain.StaffSalaryAdvanceRecord
import com.example.domain.StaffSalaryProfileRecord
import com.example.ui.design.formatIndianRupees
import com.example.ui.design.formatIstDateLocalized
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.AppIcons
import com.example.ui.designsystem.CollapsibleGlassSection
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.KeyNumberSummaryCard
import com.example.ui.designsystem.StickyGlassActionBar
import com.example.ui.designsystem.SummaryDetailMetric
import com.example.ui.theme.AppTheme
import com.example.domain.i18n.suiteUiStr
import com.example.domain.i18n.suiteUiFmt

@Composable
internal fun StaffSalaryAdvancesTab(
    isHindi: Boolean,
    canEdit: Boolean,
    advances: List<StaffSalaryAdvanceRecord>,
    profiles: List<StaffSalaryProfileRecord>,
    entityLookup: EntityLookup,
    onIssueAdvanceClick: () -> Unit,
    onRepayAdvanceClick: (StaffSalaryAdvanceRecord) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii

    val totalOutstanding = advances
        .filter { it.status == SalaryAdvanceStatus.ACTIVE }
        .sumOf { it.remainingBalanceRs }
    val activeCount = advances.count { it.status == SalaryAdvanceStatus.ACTIVE }

    Column(modifier = Modifier.fillMaxSize()) {
        val scrollBottomPadding = com.example.ui.designsystem.rememberScrollBottomPadding()
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(
                start = spacing.lg,
                end = spacing.lg,
                top = spacing.md,
                bottom = scrollBottomPadding
            ),
            verticalArrangement = Arrangement.spacedBy(spacing.md)
        ) {
            item {
                KeyNumberSummaryCard(
                    title = p10Label(isHindi, "स्टाफ अग्रिम व लोन", "Staff Advances & Loans"),
                    keyLabel = p10Label(isHindi, "कुल बकाया अग्रिम / लोन", "Total Outstanding Advances"),
                    keyValue = com.example.ui.design.formatIndianRupees(totalOutstanding),
                    keyValueTestTag = "salary_advances_outstanding_value",
                    leadingIcon = AppIcons.Salary,
                    isWarning = totalOutstanding > 0,
                    badgeText = suiteUiFmt(isHindi, "{0} सक्रिय", "{0} Active", activeCount),
                    details = listOf(
                        SummaryDetailMetric(
                            label = p10Label(isHindi, "कुल रिकॉर्ड", "Total Records"),
                            value = "${advances.size}"
                        ),
                        SummaryDetailMetric(
                            label = p10Label(isHindi, "बकाया अग्रिम", "Active Advances"),
                            value = "$activeCount"
                        )
                    )
                )
            }

            if (advances.isEmpty()) {
                item {
                    EmptyState(
                        icon = AppIcons.Salary,
                        title = p10Label(isHindi, "कोई अग्रिम दर्ज नहीं", "No Advances Recorded"),
                        message = p10Label(
                            isHindi,
                            "कोई अग्रिम या लोन दर्ज नहीं है। अग्रिम देने पर हर महीने की वेतन पर्ची से किस्त अपने-आप कट सकती है।",
                            "No staff advances or loans recorded yet. Advances can deduct an automatic monthly instalment on the salary sheet."
                        )
                    )
                }
            } else {
                items(advances, key = { it.id }) { adv ->
                    val isClosed = adv.status == SalaryAdvanceStatus.CLOSED || adv.remainingBalanceRs <= 0
                    val progress = if (adv.principalAmountRs > 0) {
                        (adv.repaidAmountRs.toFloat() / adv.principalAmountRs.toFloat()).coerceIn(0f, 1f)
                    } else 1f
                    val resolvedStaff = entityLookup.resolveStaff(
                        staffId = adv.staffId,
                        staffUid = adv.staffUid,
                        storedName = adv.staffName
                    )

                    GlassCard(intensity = GlassIntensity.Regular) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                AdaptiveTitleText(
                                    text = resolvedStaff.displayNameWithStatus,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary,
                                    maxLines = 2
                                )
                                Text(
                                    text = "${formatIstDateLocalized(adv.advanceDateIso, isHindi)} • ${localizedPaymentModeLabel(adv.paymentMode, isHindi)}" +
                                        if (adv.note.isNotBlank()) " • ${adv.note}" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                            Surface(
                                color = if (isClosed) colors.positiveAmountContainer else colors.warningMoneyDueContainer,
                                shape = RoundedCornerShape(radii.sm)
                            ) {
                                Text(
                                    text = if (isClosed) {
                                        p10Label(isHindi, adv.status.hindiLabel, adv.status.englishLabel)
                                    } else {
                                        "${p10Label(isHindi, "शेष", "Balance")} ${formatIndianRupees(adv.remainingBalanceRs)}"
                                    },
                                    color = if (isClosed) colors.positiveAmount else colors.warningMoneyDue,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = spacing.sm, vertical = 4.dp)
                                )
                            }
                        }

                        LinearProgressIndicator(
                            progress = { progress },
                            color = if (isClosed) colors.positiveAmount else colors.primaryAccent,
                            trackColor = colors.solidBorder.copy(alpha = 0.35f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                        )

                        Text(
                            text = suiteUiFmt(isHindi, "मूल राशि: {0} • चुकाया गया: {1} • शेष: {2} • मासिक किस्त: {3}", "Principal: {0} • Repaid: {1} • Balance: {2} • Monthly Instalment: {3}", formatIndianRupees(adv.principalAmountRs), formatIndianRupees(adv.repaidAmountRs), formatIndianRupees(adv.remainingBalanceRs), formatIndianRupees(adv.monthlyInstalmentRs)),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textPrimary
                        )

                        if (adv.repayments.isNotEmpty()) {
                            Text(
                                text = adv.repayments.takeLast(3).joinToString("  |  ") {
                                    "${formatIstDateLocalized(it.dateIso, isHindi)}: ${formatIndianRupees(it.amountRs)} (${if (it.isAutoFromSalarySlip) p10Label(isHindi, "ऑटो पर्ची", "Auto Slip") else p10Label(isHindi, "मैनुअल", "Manual")})"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary
                            )
                        }

                        if (canEdit && !isClosed) {
                            GlassButton(
                                text = p10Label(isHindi, "किस्त / वापसी दर्ज करें", "Record Repayment"),
                                onClick = { onRepayAdvanceClick(adv) },
                                leadingIcon = AppIcons.Salary,
                                variant = GlassButtonVariant.Secondary,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        if (canEdit && profiles.isNotEmpty()) {
            StickyGlassActionBar(applyNavigationBarInsets = false) {
                GlassButton(
                    text = p10Label(isHindi, "अग्रिम दें", "Give Advance"),
                    onClick = onIssueAdvanceClick,
                    leadingIcon = Icons.Filled.Add,
                    variant = GlassButtonVariant.Primary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("salary_issue_advance_button")
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StaffSalaryProfileEditorDialog(
    existing: StaffSalaryProfileRecord?,
    ruleConfig: SalaryRuleConfig,
    schoolDocId: String,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onSave: (StaffSalaryProfileRecord) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing

    var name by remember { mutableStateOf(existing?.staffName.orEmpty()) }
    var designation by remember { mutableStateOf(existing?.designation ?: "Teacher") }
    var isTeaching by remember { mutableStateOf(existing?.isTeachingStaff ?: true) }
    var joiningDate by remember { mutableStateOf(existing?.joiningDateIso.orEmpty()) }
    var basicSalary by remember { mutableStateOf((existing?.basicMonthlySalaryRs ?: 15000).toString()) }
    var allSchools by remember { mutableStateOf(existing?.allSchools ?: false) }

    val allowances = remember {
        mutableStateListOf<SalaryComponentItem>().apply {
            addAll(existing?.allowances?.takeIf { it.isNotEmpty() } ?: ruleConfig.defaultAllowances)
        }
    }
    val deductions = remember {
        mutableStateListOf<SalaryComponentItem>().apply {
            addAll(existing?.fixedDeductions?.takeIf { it.isNotEmpty() } ?: ruleConfig.defaultDeductions)
        }
    }
    var newAllowanceName by remember { mutableStateOf("") }
    var newDeductionName by remember { mutableStateOf("") }

    val roles = listOf("Teacher", "Clerk", "Accountant", "Driver", "Peon", "Guard")

    GlassDialog(
        onDismissRequest = onDismiss,
        title = if (existing == null) p10Label(isHindi, "नया स्टाफ वेतन सेटअप", "Add Staff Salary Setup")
        else p10Label(isHindi, "वेतन सेटअप संपादित करें", "Edit Staff Salary Setup"),
        icon = AppIcons.Salary,
        confirmLabel = p10Label(isHindi, "सेव करें", "Save"),
        onConfirm = {
            val base = existing ?: StaffSalaryProfileRecord(primarySchoolId = schoolDocId)
            onSave(
                base.copy(
                    staffName = name.trim(),
                    designation = designation.trim().ifBlank { "Staff" },
                    isTeachingStaff = isTeaching,
                    joiningDateIso = joiningDate.trim(),
                    allSchools = allSchools,
                    primarySchoolId = schoolDocId,
                    basicMonthlySalaryRs = basicSalary.toIntOrNull() ?: 0,
                    allowances = allowances.toList(),
                    fixedDeductions = deductions.toList()
                )
            )
        },
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            GlassTextField(
                value = name,
                onValueChange = { name = it },
                label = p10Label(isHindi, "स्टाफ का नाम", "Staff Name"),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                roles.forEach { role ->
                    val roleLabel = when (role) {
                        "Teacher" -> p10Label(isHindi, "शिक्षक", "Teacher")
                        "Clerk" -> p10Label(isHindi, "लिपिक", "Clerk")
                        "Accountant" -> p10Label(isHindi, "लेखाकार", "Accountant")
                        "Driver" -> p10Label(isHindi, "ड्राइवर", "Driver")
                        "Peon" -> p10Label(isHindi, "चपरासी", "Peon")
                        "Guard" -> p10Label(isHindi, "गार्ड", "Guard")
                        else -> role
                    }
                    GlassChip(
                        label = roleLabel,
                        selected = designation.equals(role, ignoreCase = true),
                        onClick = {
                            designation = role
                            isTeaching = role == "Teacher"
                        }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    GlassTextField(
                        value = basicSalary,
                        onValueChange = { basicSalary = it.filter { c -> c.isDigit() } },
                        label = p10Label(isHindi, "बेसिक मासिक वेतन ₹", "Basic Salary ₹"),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
                Box(modifier = Modifier.weight(1f)) {
                    GlassTextField(
                        value = joiningDate,
                        onValueChange = { joiningDate = it },
                        label = p10Label(isHindi, "नियुक्ति तिथि", "Joining Date"),
                        placeholder = suiteUiStr(isHindi, "उदा. 2026-04-01", "e.g. 2026-04-01"),
                        singleLine = true
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = allSchools, onCheckedChange = { allSchools = it })
                Text(
                    text = p10Label(isHindi, "सभी स्कूलों में नियुक्त", "Assigned to All Schools"),
                    color = colors.textPrimary
                )
            }

            CollapsibleGlassSection(
                title = p10Label(isHindi, "भत्ते (₹)", "Allowances (₹)"),
                badgeText = "${allowances.size}",
                initiallyExpanded = true
            ) {
                allowances.forEachIndexed { idx, item ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                    ) {
                        Text(
                            text = item.name,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textPrimary
                        )
                        Box(modifier = Modifier.width(110.dp)) {
                            GlassTextField(
                                value = item.amountRs.toString(),
                                onValueChange = { v ->
                                    allowances[idx] = item.copy(amountRs = v.filter { it.isDigit() }.toIntOrNull() ?: 0)
                                },
                                label = "₹",
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                            )
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        GlassTextField(
                            value = newAllowanceName,
                            onValueChange = { newAllowanceName = it },
                            label = p10Label(isHindi, "नया भत्ता जोड़ें", "New Allowance"),
                            singleLine = true
                        )
                    }
                    GlassButton(
                        text = p10Label(isHindi, "+ जोड़ें", "+ Add"),
                        onClick = {
                            if (newAllowanceName.isNotBlank()) {
                                allowances.add(SalaryComponentItem(name = newAllowanceName.trim(), amountRs = 0))
                                newAllowanceName = ""
                            }
                        },
                        variant = GlassButtonVariant.Text
                    )
                }
            }

            CollapsibleGlassSection(
                title = p10Label(isHindi, "निश्चित कटौती (₹)", "Fixed Deductions (₹)"),
                badgeText = "${deductions.size}",
                initiallyExpanded = false
            ) {
                deductions.forEachIndexed { idx, item ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                    ) {
                        Text(
                            text = item.name,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textPrimary
                        )
                        Box(modifier = Modifier.width(110.dp)) {
                            GlassTextField(
                                value = item.amountRs.toString(),
                                onValueChange = { v ->
                                    deductions[idx] = item.copy(amountRs = v.filter { it.isDigit() }.toIntOrNull() ?: 0)
                                },
                                label = "₹",
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                            )
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        GlassTextField(
                            value = newDeductionName,
                            onValueChange = { newDeductionName = it },
                            label = p10Label(isHindi, "नई कटौती जोड़ें", "New Deduction"),
                            singleLine = true
                        )
                    }
                    GlassButton(
                        text = p10Label(isHindi, "+ जोड़ें", "+ Add"),
                        onClick = {
                            if (newDeductionName.isNotBlank()) {
                                deductions.add(SalaryComponentItem(name = newDeductionName.trim(), amountRs = 0))
                                newDeductionName = ""
                            }
                        },
                        variant = GlassButtonVariant.Text
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SalaryRecordAdjustDialog(
    record: SalaryMonthlyRecord,
    isMonthLocked: Boolean,
    isHindi: Boolean,
    entityLookup: EntityLookup,
    onDismiss: () -> Unit,
    onSave: (Int, Int, Int, Int, Int, Int, Int, String, String, (String) -> Unit) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val resolvedStaff = entityLookup.resolveStaff(
        staffId = record.staffId,
        staffUid = record.staffUid,
        storedName = record.staffName
    )
    var present by remember { mutableStateOf(record.presentDays.toString()) }
    var absent by remember { mutableStateOf(record.absentDays.toString()) }
    var leave by remember { mutableStateOf(record.onLeaveDays.toString()) }
    var halfDay by remember { mutableStateOf(record.halfDays.toString()) }
    var late by remember { mutableStateOf(record.lateDays.toString()) }
    var advanceDed by remember { mutableStateOf(record.advanceDeductionRs.toString()) }
    var isBonus by remember { mutableStateOf(record.manualAdjustmentRs >= 0) }
    var manualAdjAbs by remember { mutableStateOf(kotlin.math.abs(record.manualAdjustmentRs).toString()) }
    var remark by remember { mutableStateOf(record.adjustmentRemark) }
    var lockReason by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = suiteUiFmt(isHindi, "वेतन संशोधन: {0}", "Adjust Salary: {0}", resolvedStaff.displayNameWithStatus),
        icon = Icons.Filled.Edit,
        confirmLabel = p10Label(isHindi, "सेव करें", "Save"),
        onConfirm = {
            val adjAbs = manualAdjAbs.toIntOrNull() ?: 0
            val signedAdj = if (isBonus) adjAbs else -adjAbs
            onSave(
                present.toIntOrNull() ?: 0,
                absent.toIntOrNull() ?: 0,
                leave.toIntOrNull() ?: 0,
                halfDay.toIntOrNull() ?: 0,
                late.toIntOrNull() ?: 0,
                advanceDed.toIntOrNull() ?: 0,
                signedAdj,
                remark,
                lockReason
            ) { errorText = it }
        },
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    GlassTextField(
                        value = present,
                        onValueChange = { present = it.filter { c -> c.isDigit() } },
                        label = p10Label(isHindi, "उपस्थित", "Present"),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
                Box(modifier = Modifier.weight(1f)) {
                    GlassTextField(
                        value = absent,
                        onValueChange = { absent = it.filter { c -> c.isDigit() } },
                        label = p10Label(isHindi, "अनुपस्थित", "Absent"),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
                Box(modifier = Modifier.weight(1f)) {
                    GlassTextField(
                        value = leave,
                        onValueChange = { leave = it.filter { c -> c.isDigit() } },
                        label = p10Label(isHindi, "अवकाश", "Leave"),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    GlassTextField(
                        value = halfDay,
                        onValueChange = { halfDay = it.filter { c -> c.isDigit() } },
                        label = p10Label(isHindi, "आधा दिन", "Half-Day"),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
                Box(modifier = Modifier.weight(1f)) {
                    GlassTextField(
                        value = late,
                        onValueChange = { late = it.filter { c -> c.isDigit() } },
                        label = p10Label(isHindi, "विलंब", "Late"),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
                Box(modifier = Modifier.weight(1f)) {
                    GlassTextField(
                        value = advanceDed,
                        onValueChange = { advanceDed = it.filter { c -> c.isDigit() } },
                        label = p10Label(isHindi, "अग्रिम कटौती ₹", "Adv. Ded ₹"),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
            }

            HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.55f))
            Text(
                text = p10Label(isHindi, "हस्त समायोजन", "Hand Adjustment"),
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                GlassChip(
                    label = p10Label(isHindi, "+ बोनस / जोड़ें", "+ Bonus / Add"),
                    selected = isBonus,
                    onClick = { isBonus = true }
                )
                GlassChip(
                    label = p10Label(isHindi, "- अतिरिक्त कटौती", "- Extra Deduct"),
                    selected = !isBonus,
                    isWarning = !isBonus,
                    onClick = { isBonus = false }
                )
            }
            GlassTextField(
                value = manualAdjAbs,
                onValueChange = { manualAdjAbs = it.filter { c -> c.isDigit() }; errorText = null },
                label = p10Label(isHindi, "समायोजन राशि ₹", "Adjustment Amount ₹"),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            GlassTextField(
                value = remark,
                onValueChange = { remark = it; errorText = null },
                label = p10Label(isHindi, "टिप्पणी / कारण (अनिवार्य यदि राशि > 0)", "Remark (Mandatory when adjusted)"),
                modifier = Modifier.fillMaxWidth()
            )

            if (isMonthLocked) {
                GlassTextField(
                    value = lockReason,
                    onValueChange = { lockReason = it; errorText = null },
                    label = p10Label(isHindi, "लॉक माह में बदलाव का कारण (अनिवार्य)", "Reason for changing locked month (Required)"),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            errorText?.let { err ->
                Text(err, color = colors.negativeAmount, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private fun localizedPaymentModeLabel(mode: PaymentMode, isHindi: Boolean): String = when (mode) {
    PaymentMode.CASH -> p10Label(isHindi, "नकद", "Cash")
    PaymentMode.UPI -> p10Label(isHindi, "UPI", "UPI")
    PaymentMode.CHEQUE -> p10Label(isHindi, "चेक", "Cheque")
    PaymentMode.OTHER -> p10Label(isHindi, "अन्य", "Other")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SalaryMarkPaidDialog(
    record: SalaryMonthlyRecord,
    isMonthLocked: Boolean,
    isHindi: Boolean,
    entityLookup: EntityLookup,
    onDismiss: () -> Unit,
    onConfirmPay: (String, PaymentMode, String, String, (String) -> Unit) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val resolvedStaff = entityLookup.resolveStaff(
        staffId = record.staffId,
        staffUid = record.staffUid,
        storedName = record.staffName
    )
    var dateIso by remember { mutableStateOf(record.paidDateIso.ifBlank { LeaveSubDateUtils.todayIso() }) }
    var mode by remember { mutableStateOf(record.paymentMode) }
    var ref by remember { mutableStateOf(record.paymentReference) }
    var lockReason by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = suiteUiFmt(isHindi, "वेतन भुगतान करें: {0}", "Pay Salary: {0}", formatIndianRupees(record.netPayableRs)),
        icon = AppIcons.Salary,
        confirmLabel = p10Label(isHindi, "भुगतान पूर्ण करें", "Confirm Paid"),
        onConfirm = { onConfirmPay(dateIso, mode, ref, lockReason) { errorText = it } },
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            Text(
                text = "${resolvedStaff.displayNameWithStatus} (${record.yearMonth})" +
                    if (record.advanceDeductionRs > 0) " • ${suiteUiFmt(isHindi, "अग्रिम किस्त {0} स्वतः कटेगी", "Advance Instalment {0} will be deducted automatically", formatIndianRupees(record.advanceDeductionRs))}" else "",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
            GlassTextField(
                value = dateIso,
                onValueChange = { dateIso = it; errorText = null },
                label = p10Label(isHindi, "भुगतान तिथि", "Paid Date"),
                placeholder = suiteUiStr(isHindi, "उदा. 2026-04-30", "e.g. 2026-04-30"),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                PaymentMode.entries.forEach { pm ->
                    GlassChip(
                        label = localizedPaymentModeLabel(pm, isHindi),
                        selected = mode == pm,
                        onClick = { mode = pm }
                    )
                }
            }
            GlassTextField(
                value = ref,
                onValueChange = { ref = it },
                label = p10Label(isHindi, "भुगतान संदर्भ या चेक क्रमांक", "Reference / UTR / Cheque No."),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (isMonthLocked) {
                GlassTextField(
                    value = lockReason,
                    onValueChange = { lockReason = it; errorText = null },
                    label = p10Label(isHindi, "लॉक माह में बदलाव का कारण (अनिवार्य)", "Reason for locked month change"),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Text(
                text = p10Label(
                    isHindi,
                    "नोट: यह भुगतान कैश बुक में अपने-आप खर्च के रूप में दिखेगा (दोबारा दर्ज करने की आवश्यकता नहीं)।",
                    "Note: This salary payment automatically appears in the Cash Book as an expense without double entry."
                ),
                style = MaterialTheme.typography.labelSmall,
                color = colors.positiveAmount
            )
            errorText?.let { err ->
                Text(err, color = colors.negativeAmount, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private fun localizedPaymentModeLabel(mode: PaymentMode, isHindi: Boolean): String = when (mode) {
    PaymentMode.CASH -> p10Label(isHindi, "नकद", "Cash")
    PaymentMode.UPI -> p10Label(isHindi, "UPI", "UPI")
    PaymentMode.CHEQUE -> p10Label(isHindi, "चेक", "Cheque")
    PaymentMode.OTHER -> p10Label(isHindi, "अन्य", "Other")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun IssueSalaryAdvanceDialog(
    profiles: List<StaffSalaryProfileRecord>,
    isHindi: Boolean,
    entityLookup: EntityLookup,
    onDismiss: () -> Unit,
    onSave: (StaffSalaryProfileRecord, String, Int, Int, PaymentMode, String, (String) -> Unit) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    var selectedStaff by remember { mutableStateOf(profiles.firstOrNull()) }
    var dateIso by remember { mutableStateOf(LeaveSubDateUtils.todayIso()) }
    var principal by remember { mutableStateOf("") }
    var instalment by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf(PaymentMode.CASH) }
    var note by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, "स्टाफ अग्रिम / लोन दें", "Give Staff Advance / Loan"),
        icon = AppIcons.Salary,
        confirmLabel = p10Label(isHindi, "सेव करें", "Save"),
        onConfirm = {
            val staff = selectedStaff
            if (staff == null) {
                errorText = p10Label(isHindi, "कृपया स्टाफ चुनें", "Select a staff member")
                return@GlassDialog
            }
            onSave(
                staff,
                dateIso,
                principal.toIntOrNull() ?: 0,
                instalment.toIntOrNull() ?: 0,
                mode,
                note
            ) { errorText = it }
        },
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            Text(
                text = p10Label(isHindi, "स्टाफ चुनें:", "Select Staff:"),
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                profiles.forEach { prof ->
                    val resolvedStaff = entityLookup.resolveStaff(prof.staffId, prof.linkedMemberUid, prof.staffName, prof.isTeachingStaff)
                    GlassChip(
                        label = resolvedStaff.displayNameWithStatus,
                        selected = selectedStaff?.staffId == prof.staffId,
                        onClick = { selectedStaff = prof }
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    GlassTextField(
                        value = principal,
                        onValueChange = { principal = it.filter { c -> c.isDigit() }; errorText = null },
                        label = p10Label(isHindi, "अग्रिम राशि ₹", "Advance Amount ₹"),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
                Box(modifier = Modifier.weight(1f)) {
                    GlassTextField(
                        value = instalment,
                        onValueChange = { instalment = it.filter { c -> c.isDigit() } },
                        label = p10Label(isHindi, "मासिक किस्त ₹", "Monthly Ded. ₹"),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
            }
            GlassTextField(
                value = dateIso,
                onValueChange = { dateIso = it },
                label = p10Label(isHindi, "तिथि", "Date"),
                placeholder = suiteUiStr(isHindi, "उदा. 2026-04-30", "e.g. 2026-04-30"),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                PaymentMode.entries.forEach { pm ->
                    GlassChip(label = localizedPaymentModeLabel(pm, isHindi), selected = mode == pm, onClick = { mode = pm })
                }
            }
            GlassTextField(
                value = note,
                onValueChange = { note = it },
                label = p10Label(isHindi, "विवरण / कारण", "Note / Reason"),
                modifier = Modifier.fillMaxWidth()
            )
            errorText?.let { err ->
                Text(err, color = colors.negativeAmount, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private fun localizedPaymentModeLabel(mode: PaymentMode, isHindi: Boolean): String = when (mode) {
    PaymentMode.CASH -> p10Label(isHindi, "नकद", "Cash")
    PaymentMode.UPI -> p10Label(isHindi, "UPI", "UPI")
    PaymentMode.CHEQUE -> p10Label(isHindi, "चेक", "Cheque")
    PaymentMode.OTHER -> p10Label(isHindi, "अन्य", "Other")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ManualAdvanceRepaymentDialog(
    advance: StaffSalaryAdvanceRecord,
    isHindi: Boolean,
    entityLookup: EntityLookup,
    onDismiss: () -> Unit,
    onSave: (Int, String, PaymentMode, String, (String) -> Unit) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val resolvedStaff = entityLookup.resolveStaff(advance.staffId, advance.staffUid, advance.staffName)
    var amount by remember { mutableStateOf(advance.suggestedCurrentMonthDeductionRs.toString()) }
    var dateIso by remember { mutableStateOf(LeaveSubDateUtils.todayIso()) }
    var mode by remember { mutableStateOf(PaymentMode.CASH) }
    var note by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = suiteUiFmt(isHindi, "अग्रिम वापसी: {0}", "Advance Repayment: {0}", resolvedStaff.displayNameWithStatus),
        icon = AppIcons.Salary,
        confirmLabel = p10Label(isHindi, "सेव करें", "Save"),
        onConfirm = {
            onSave(amount.toIntOrNull() ?: 0, dateIso, mode, note) { errorText = it }
        },
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            Text(
                text = suiteUiFmt(isHindi, "शेष राशि: {0}", "Remaining Balance: {0}", formatIndianRupees(advance.remainingBalanceRs)),
                fontWeight = FontWeight.Bold,
                color = colors.primaryAccent
            )
            GlassTextField(
                value = amount,
                onValueChange = { amount = it.filter { c -> c.isDigit() }; errorText = null },
                label = p10Label(isHindi, "वापसी राशि ₹", "Repayment Amount ₹"),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            GlassTextField(
                value = dateIso,
                onValueChange = { dateIso = it },
                label = p10Label(isHindi, "तिथि", "Date"),
                placeholder = suiteUiStr(isHindi, "उदा. 2026-04-30", "e.g. 2026-04-30"),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                PaymentMode.entries.forEach { pm ->
                    GlassChip(label = localizedPaymentModeLabel(pm, isHindi), selected = mode == pm, onClick = { mode = pm })
                }
            }
            GlassTextField(
                value = note,
                onValueChange = { note = it },
                label = p10Label(isHindi, "टिप्पणी", "Note"),
                modifier = Modifier.fillMaxWidth()
            )
            errorText?.let { err ->
                Text(err, color = colors.negativeAmount, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private fun localizedPaymentModeLabel(mode: PaymentMode, isHindi: Boolean): String = when (mode) {
    PaymentMode.CASH -> p10Label(isHindi, "नकद", "Cash")
    PaymentMode.UPI -> p10Label(isHindi, "UPI", "UPI")
    PaymentMode.CHEQUE -> p10Label(isHindi, "चेक", "Cheque")
    PaymentMode.OTHER -> p10Label(isHindi, "अन्य", "Other")
}

@Composable
internal fun SalaryMonthLockDialog(
    yearMonth: String,
    currentlyLocked: Boolean,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String, (String) -> Unit) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    var note by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = if (currentlyLocked) suiteUiFmt(isHindi, "वेतन माह अनलॉक करें ({0})", "Unlock Salary Month ({0})", yearMonth)
        else suiteUiFmt(isHindi, "वेतन माह लॉक करें ({0})", "Lock Finished Salary Month ({0})", yearMonth),
        icon = if (currentlyLocked) Icons.Filled.LockOpen else Icons.Filled.Lock,
        confirmLabel = if (currentlyLocked) p10Label(isHindi, "अनलॉक करें", "Unlock") else p10Label(isHindi, "माह लॉक करें", "Lock Month"),
        onConfirm = { onConfirm(note) { errorText = it } },
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
        isDestructiveConfirm = !currentlyLocked
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            Text(
                text = if (currentlyLocked) {
                    p10Label(
                        isHindi,
                        "लॉक किए गए माह को अनलॉक करने के लिए कारण दर्ज करना अनिवार्य है। यह ऑडिट लॉग में दर्ज होगा।",
                        "Please enter a mandatory reason to unlock this finished month. This will be recorded in the salary audit log."
                    )
                } else {
                    suiteUiFmt(isHindi, "माह लॉक करने के बाद किसी भी संशोधन के लिए कारण देना अनिवार्य होगा और हर बदलाव ऑडिट लॉग में दर्ज होगा।", "Once locked by the Owner, any future changes to {0} will require a mandatory reason and will be logged.", yearMonth)
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            GlassTextField(
                value = note,
                onValueChange = { note = it; errorText = null },
                label = if (currentlyLocked) p10Label(isHindi, "अनलॉक का कारण (अनिवार्य)", "Unlock Reason (Required)")
                else p10Label(isHindi, "टिप्पणी (वैकल्पिक)", "Note (Optional)"),
                modifier = Modifier.fillMaxWidth()
            )
            errorText?.let { err ->
                Text(err, color = colors.negativeAmount, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private fun localizedPaymentModeLabel(mode: PaymentMode, isHindi: Boolean): String = when (mode) {
    PaymentMode.CASH -> p10Label(isHindi, "नकद", "Cash")
    PaymentMode.UPI -> p10Label(isHindi, "UPI", "UPI")
    PaymentMode.CHEQUE -> p10Label(isHindi, "चेक", "Cheque")
    PaymentMode.OTHER -> p10Label(isHindi, "अन्य", "Other")
}

@Composable
internal fun PostLockReasonPromptDialog(
    yearMonth: String,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    var reason by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = suiteUiFmt(isHindi, "लॉक माह ({0}) में बदलाव का कारण", "Reason for Locked Month ({0}) Change", yearMonth),
        icon = Icons.Filled.Lock,
        confirmLabel = p10Label(isHindi, "पुष्टि करें", "Confirm & Log"),
        onConfirm = {
            if (reason.trim().isEmpty()) {
                errorText = p10Label(isHindi, "लॉक माह में बदलाव के लिए कारण अनिवार्य है।", "Reason is required for locked month changes.")
            } else {
                onConfirm(reason.trim())
            }
        },
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            Text(
                text = p10Label(
                    isHindi,
                    "यह माह लॉक है। पुनः गणना या बदलाव करने के लिए कारण लिखें (ऑडिट लॉग में दर्ज होगा)।",
                    "This month is locked. Please enter a reason to recompute and log this change."
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            GlassTextField(
                value = reason,
                onValueChange = { reason = it; errorText = null },
                label = p10Label(isHindi, "कारण (अनिवार्य)", "Reason (Mandatory)"),
                modifier = Modifier.fillMaxWidth()
            )
            errorText?.let { err ->
                Text(err, color = colors.negativeAmount, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private fun localizedPaymentModeLabel(mode: PaymentMode, isHindi: Boolean): String = when (mode) {
    PaymentMode.CASH -> p10Label(isHindi, "नकद", "Cash")
    PaymentMode.UPI -> p10Label(isHindi, "UPI", "UPI")
    PaymentMode.CHEQUE -> p10Label(isHindi, "चेक", "Cheque")
    PaymentMode.OTHER -> p10Label(isHindi, "अन्य", "Other")
}
