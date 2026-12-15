package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.AuthorDisplayHelper
import com.example.domain.EntityLookup
import com.example.domain.SalaryAuditLogRecord
import com.example.domain.SalaryPerDayBasis
import com.example.domain.SalaryRuleConfig
import com.example.domain.StaffSalaryProfileRecord
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.AppIcons
import com.example.ui.designsystem.CollapsibleGlassSection
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.StickyGlassActionBar
import com.example.ui.theme.AppTheme

@Composable
internal fun StaffSalarySetupTab(
    isHindi: Boolean,
    canEdit: Boolean,
    isOwner: Boolean = false,
    profiles: List<StaffSalaryProfileRecord>,
    entityLookup: EntityLookup,
    onSyncTeachers: () -> Unit,
    onAddStaff: () -> Unit,
    onEditStaff: (StaffSalaryProfileRecord) -> Unit,
    onDeleteStaff: (StaffSalaryProfileRecord) -> Unit,
    onOpenStaffIdCards: () -> Unit = {}
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing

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
            if (profiles.isEmpty()) {
                item {
                    EmptyState(
                        icon = AppIcons.Students,
                        title = p10Label(isHindi, "कोई स्टाफ सेटअप नहीं", "No Staff Salary Profiles"),
                        message = p10Label(
                            isHindi,
                            "शिक्षकों या गैर-शैक्षणिक स्टाफ (क्लर्क, ड्राइवर, चपरासी आदि) का वेतन सेटअप जोड़ने के लिए नीचे बटन दबाएँ।",
                            "Tap 'Import Teachers' or 'Add Staff' below to configure basic salary, allowances, and deductions."
                        )
                    )
                }
            } else {
                items(profiles, key = { it.id }) { prof ->
                    val resolvedStaff = entityLookup.resolveStaff(
                        staffId = prof.staffId,
                        staffUid = prof.linkedMemberUid,
                        storedName = prof.staffName,
                        isTeachingStaff = prof.isTeachingStaff
                    )
                    GlassCard(intensity = GlassIntensity.Regular) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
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
                                    text = "${prof.designation} • " +
                                        (if (prof.allSchools) p10Label(isHindi, "सभी स्कूल", "All Schools") else p10Label(isHindi, "यह स्कूल", "This School")) +
                                        (if (prof.joiningDateIso.isNotBlank()) " • ${p10Label(isHindi, "नियुक्ति", "Joining")}: ${com.example.ui.design.formatIstDateLocalized(prof.joiningDateIso, isHindi)}" else ""),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                            if (canEdit) {
                                Row {
                                    IconButton(
                                        onClick = { onEditStaff(prof) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Edit,
                                            contentDescription = "Edit staff salary",
                                            tint = colors.primaryAccent
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteStaff(prof) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Delete,
                                            contentDescription = "Delete staff salary",
                                            tint = colors.negativeAmount
                                        )
                                    }
                                }
                            }
                        }
                        Text(
                            text = p10Label(
                                isHindi,
                                "मूल: ${com.example.ui.design.formatIndianRupees(prof.basicMonthlySalaryRs)}  |  भत्ते: +${com.example.ui.design.formatIndianRupees(prof.totalAllowancesRs)}  |  कटौती: -${com.example.ui.design.formatIndianRupees(prof.totalFixedDeductionsRs)}  |  कुल: ${com.example.ui.design.formatIndianRupees(prof.grossMonthlySalaryRs)}",
                                "Basic: ${com.example.ui.design.formatIndianRupees(prof.basicMonthlySalaryRs)}  |  Allowances: +${com.example.ui.design.formatIndianRupees(prof.totalAllowancesRs)}  |  Fixed Deductions: -${com.example.ui.design.formatIndianRupees(prof.totalFixedDeductionsRs)}  |  Gross: ${com.example.ui.design.formatIndianRupees(prof.grossMonthlySalaryRs)}"
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                    }
                }
            }
        }

        if (canEdit || (isOwner && profiles.isNotEmpty())) {
            StickyGlassActionBar(applyNavigationBarInsets = false) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        if (isOwner && profiles.isNotEmpty()) {
                            GlassButton(
                                text = p10Label(isHindi, "स्टाफ़ आईडी कार्ड प्रिंट करें (${profiles.size})", "Staff ID Cards (${profiles.size})"),
                                onClick = onOpenStaffIdCards,
                                leadingIcon = Icons.Filled.Badge,
                                variant = GlassButtonVariant.Secondary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("salary_print_staff_id_cards_button")
                            )
                        }
                        if (canEdit) {
                            if (tight) {
                                GlassButton(
                                    text = p10Label(isHindi, "नया स्टाफ जोड़ें", "Add Staff"),
                                    onClick = onAddStaff,
                                    leadingIcon = Icons.Filled.Add,
                                    variant = GlassButtonVariant.Primary,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("salary_add_staff_button")
                                )
                                GlassButton(
                                    text = p10Label(isHindi, "शिक्षक इम्पोर्ट करें", "Import Teachers"),
                                    onClick = onSyncTeachers,
                                    leadingIcon = Icons.Filled.Sync,
                                    variant = GlassButtonVariant.Secondary,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("salary_sync_teachers_button")
                                )
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                                ) {
                                    GlassButton(
                                        text = p10Label(isHindi, "शिक्षक इम्पोर्ट करें", "Import Teachers"),
                                        onClick = onSyncTeachers,
                                        leadingIcon = Icons.Filled.Sync,
                                        variant = GlassButtonVariant.Secondary,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("salary_sync_teachers_button")
                                    )
                                    GlassButton(
                                        text = p10Label(isHindi, "नया स्टाफ जोड़ें", "Add Staff"),
                                        onClick = onAddStaff,
                                        leadingIcon = Icons.Filled.Add,
                                        variant = GlassButtonVariant.Primary,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("salary_add_staff_button")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SalaryRulesAndAuditTab(
    isHindi: Boolean,
    canEdit: Boolean,
    isOwner: Boolean,
    ruleConfig: SalaryRuleConfig,
    auditLogs: List<SalaryAuditLogRecord>,
    deletedUserUids: Set<String> = emptySet(),
    onSaveRuleConfig: (SalaryRuleConfig) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing

    var perDayBasis by remember(ruleConfig) { mutableStateOf(ruleConfig.perDayBasis) }
    var freeLeavesText by remember(ruleConfig) { mutableStateOf(ruleConfig.freeLeavesPerMonth.toString()) }
    var halfDayWeightText by remember(ruleConfig) { mutableStateOf(ruleConfig.halfDayAbsenceWeight.toString()) }
    var halfDayUsesFreeLeave by remember(ruleConfig) { mutableStateOf(ruleConfig.halfDayConsumesFreeLeave) }
    var lateDaysPenaltyText by remember(ruleConfig) { mutableStateOf(ruleConfig.lateDaysPerHalfDayPenalty.toString()) }
    var fixedPerDayText by remember(ruleConfig) { mutableStateOf(ruleConfig.fixedPerAbsentDayDeductionRs.toString()) }
    var allowTeacherSelfView by remember(ruleConfig) { mutableStateOf(ruleConfig.allowTeachersToViewOwnSlips) }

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
                CollapsibleGlassSection(
                    title = p10Label(
                        isHindi,
                        "स्कूल वेतन व उपस्थिति कटौती नियम",
                        "Per-School Attendance & Salary Rules"
                    ),
                    subtitle = p10Label(
                        isHindi,
                        "छुट्टी, हाफ-डे, देरी व शिक्षक पहुँच सेटिंग",
                        "Leaves, half-day, late rules & slip visibility"
                    ),
                    leadingIcon = Icons.Filled.Tune,
                    initiallyExpanded = true
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        SalaryPerDayBasis.entries.forEach { basis ->
                            GlassChip(
                                label = if (isHindi) basis.hindiLabel else basis.englishLabel,
                                selected = perDayBasis == basis,
                                onClick = { if (canEdit) perDayBasis = basis }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            GlassTextField(
                                value = freeLeavesText,
                                onValueChange = { if (canEdit) freeLeavesText = it.filter { c -> c.isDigit() } },
                                label = p10Label(isHindi, "मुफ्त छुट्टी / माह", "Free Leaves / Month"),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                            )
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            GlassTextField(
                                value = halfDayWeightText,
                                onValueChange = { if (canEdit) halfDayWeightText = it },
                                label = p10Label(isHindi, "हाफ-डे भार (0.5)", "Half-Day Weight"),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            GlassTextField(
                                value = lateDaysPenaltyText,
                                onValueChange = { if (canEdit) lateDaysPenaltyText = it.filter { c -> c.isDigit() } },
                                label = p10Label(isHindi, "कितनी देरी पर 0.5 दिन कटे (0=बंद)", "Lates per 0.5d Ded (0=Off)"),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                            )
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            GlassTextField(
                                value = fixedPerDayText,
                                onValueChange = { if (canEdit) fixedPerDayText = it.filter { c -> c.isDigit() } },
                                label = p10Label(isHindi, "निश्चित ₹/दिन (0=ऑटो)", "Fixed ₹/Day (0=Auto)"),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = p10Label(
                                isHindi,
                                "हाफ-डे को पहले मुफ्त छुट्टी में समायोजित करें",
                                "Half-days consume remaining free leave balance first"
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = halfDayUsesFreeLeave,
                            onCheckedChange = { if (canEdit) halfDayUsesFreeLeave = it }
                        )
                    }

                    HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.55f))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = p10Label(
                                    isHindi,
                                    "शिक्षकों को अपनी वेतन पर्ची देखने की अनुमति दें (केवल संस्था स्वामी)",
                                    "Allow teachers to view their own salary slips (Owner only)"
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = p10Label(
                                    isHindi,
                                    "चालू करने पर शिक्षक केवल अपनी स्वयं की वेतन पर्ची देख और डाउनलोड कर सकेंगे।",
                                    "When enabled, teachers see only their own salary slips on Teacher Home."
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                        Switch(
                            checked = allowTeacherSelfView,
                            enabled = isOwner,
                            onCheckedChange = { if (isOwner) allowTeacherSelfView = it },
                            modifier = Modifier.testTag("salary_teacher_self_view_switch")
                        )
                    }
                }
            }

            item {
                AdaptiveTitleText(
                    text = p10Label(isHindi, "वेतन ऑडिट लॉग (${auditLogs.size})", "Salary Audit Log (${auditLogs.size})"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            }

            if (auditLogs.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Filled.History,
                        title = p10Label(isHindi, "कोई ऑडिट लॉग नहीं", "No Audit Entries Yet"),
                        message = p10Label(
                            isHindi,
                            "वेतन में किए गए लॉक, अनलॉक या संशोधन बदलाव यहाँ दिखेंगे।",
                            "Salary locks, unlocks, and post-lock overrides will appear here."
                        )
                    )
                }
            } else {
                items(auditLogs.take(40), key = { it.id }) { log ->
                    GlassCard(intensity = GlassIntensity.Subtle) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = log.action,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.primaryAccent
                            )
                            Text(
                                text = log.yearMonth,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary
                            )
                        }
                        Text(
                            text = log.summary,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        if (log.reason.isNotBlank()) {
                            Text(
                                text = "Reason: ${log.reason}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                        val actorLabel = AuthorDisplayHelper.resolveAuthorName(
                            authorUid = log.actorUid,
                            storedName = log.actorName,
                            deletedUserUids = deletedUserUids,
                            fallback = ""
                        )
                        if (actorLabel.isNotBlank()) {
                            Text(
                                text = "By: $actorLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            }
        }

        if (canEdit) {
            StickyGlassActionBar(applyNavigationBarInsets = false) {
                GlassButton(
                    text = p10Label(isHindi, "वेतन नियम सेव करें", "Save Salary Rules"),
                    onClick = {
                        onSaveRuleConfig(
                            ruleConfig.copy(
                                perDayBasis = perDayBasis,
                                freeLeavesPerMonth = freeLeavesText.toIntOrNull()?.coerceIn(0, 31) ?: 1,
                                halfDayAbsenceWeight = halfDayWeightText.toDoubleOrNull()?.coerceIn(0.0, 1.0) ?: 0.5,
                                halfDayConsumesFreeLeave = halfDayUsesFreeLeave,
                                lateDaysPerHalfDayPenalty = lateDaysPenaltyText.toIntOrNull()?.coerceIn(0, 31) ?: 3,
                                fixedPerAbsentDayDeductionRs = fixedPerDayText.toIntOrNull()?.coerceAtLeast(0) ?: 0,
                                allowTeachersToViewOwnSlips = if (isOwner) allowTeacherSelfView else ruleConfig.allowTeachersToViewOwnSlips
                            )
                        )
                    },
                    leadingIcon = Icons.Filled.Save,
                    variant = GlassButtonVariant.Primary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("salary_save_rules_button")
                )
            }
        }
    }
}
