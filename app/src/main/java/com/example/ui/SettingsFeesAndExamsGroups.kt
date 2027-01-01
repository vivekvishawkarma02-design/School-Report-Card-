package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.cloud.AcademicDepthFlags
import com.example.data.cloud.AcademicDepthPrefsStore
import com.example.data.cloud.OfflinePrefsStore
import com.example.domain.AppModule
import com.example.domain.ExamType
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.SectionHeader
import com.example.domain.i18n.suiteUiStr
import com.example.domain.i18n.suiteUiFmt

// =============================================================================
// GROUP 4: MEMBERS & PERMISSIONS
// =============================================================================

@Composable
internal fun SettingsMembersPermissionsGroupContent(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel? = null,
    onExecuteAction: (SettingsJumpAction) -> Unit
) {
    val hi = uiState.phase10HindiLabels
    val entries = remember(uiState) {
        SettingsCatalog.entriesForGroup(SettingsGroupId.MEMBERS_PERMISSIONS, uiState)
    }

    SectionHeader(
        title = suiteUiStr(hi, "स्टाफ़ सदस्य, भूमिकाएँ व मॉड्यूल अनुमतियाँ", "Staff Members, Roles & Module Permissions"),
        subtitle = suiteUiStr(hi, "संगठन के सदस्यों, जॉइन अनुरोधों, सहेजी गई भूमिकाओं और प्रत्येक मॉड्यूल की View/Edit अनुमति प्रबंधित करें।", "Manage organisation members, pending join requests, saved custom roles, and View/Edit permissions for every module.")
    )

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_members_summary_card"),
        intensity = GlassIntensity.Subtle
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val activeCount = uiState.orgMembers.count { it.status == "active" }
            val pendingCount = uiState.pendingJoinRequestCount
            val savedRolesCount = uiState.savedRoles.size
            Text(
                text = suiteUiFmt(hi, "सक्रिय सदस्य: {0} • लंबित अनुरोध: {1} • सहेजी भूमिकाएँ: {2}", "Active members: {0} • Pending requests: {1} • Saved roles: {2}", activeCount, pendingCount, savedRolesCount),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = if (hi) {
                    "आपकी वर्तमान भूमिका: ${uiState.currentMember?.displayRoleLabel ?: "Member"}"
                } else {
                    "Your current role: ${uiState.currentMember?.displayRoleLabel ?: "Member"}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    ScatteredConfigLinkList(
        entries = entries,
        uiState = uiState,
        onExecuteAction = onExecuteAction
    )

    if (uiState.isAdmin || uiState.canView(AppModule.MEMBERS)) {
        SectionHeader(
            title = suiteUiStr(hi, "सहेजी गई कस्टम भूमिकाएँ", "Saved Custom Roles"),
            subtitle = suiteUiStr(hi, "कस्टम भूमिकाएँ बनाएँ, नाम बदलें या संपादित करें। उपयोग में न होने पर ही हटाया जा सकता है।", "Create, rename, or edit reusable custom roles. Roles can only be deleted when no active member uses them.")
        )
        SavedRolesManagementSection(
            savedRoles = uiState.savedRoles,
            orgMembers = uiState.orgMembers,
            actorIsOwner = uiState.isOwner,
            actorIsAdmin = uiState.isAdmin,
            isHindi = hi,
            onSaveRole = { roleId, name, perms, applyToMembers, onDone ->
                val vm = viewModel
                if (vm != null) {
                    vm.saveSavedRole(
                        roleId = roleId,
                        name = name,
                        permissions = perms,
                        applyToExistingMembers = applyToMembers
                    ) { ok, _ -> onDone(ok) }
                } else {
                    onDone(false)
                }
            },
            onDeleteRole = { role -> viewModel?.deleteSavedRole(role) }
        )
    }
}

// =============================================================================
// GROUP 5: FEES, MONEY & TRANSPORT
// =============================================================================

@Composable
internal fun SettingsFeesMoneyTransportGroupContent(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel? = null,
    onExecuteAction: (SettingsJumpAction) -> Unit
) {
    val hi = uiState.phase10HindiLabels
    val entries = remember(uiState) {
        SettingsCatalog.entriesForGroup(SettingsGroupId.FEES_MONEY_TRANSPORT, uiState)
    }
    var showTemplatesDialog by remember { mutableStateOf(false) }

    SectionHeader(
        title = suiteUiStr(hi, "शुल्क, रोकड़ बही, परिवहन व वेतन नियम", "Fees, Cash Book, Transport & Salary Setup"),
        subtitle = suiteUiStr(hi, "सभी वित्तीय व परिवहन नियमों को एक ही स्थान से खोलें और प्रबंधित करें।", "Open and configure all financial, transport, salary, and WhatsApp message templates from one place.")
    )

    ScatteredConfigLinkList(
        entries = entries,
        uiState = uiState,
        onExecuteAction = { action ->
            if (action == SettingsJumpAction.OPEN_FEE_TEMPLATES && viewModel != null) {
                showTemplatesDialog = true
            } else {
                onExecuteAction(action)
            }
        }
    )

    if (uiState.canViewFees || uiState.isOwner) {
        SettingsFeeCardTemplateCard(
            orgId = uiState.activeOrgId,
            schoolDocId = uiState.activeSchoolDocId,
            canEdit = uiState.canEdit(AppModule.FEES) || uiState.isOwner,
            isHindi = hi
        )
    }

    if (showTemplatesDialog) {
        val struct = uiState.feeStructureForSchool(uiState.activeSchoolDocId, uiState.filter.session)
        SchoolWhatsAppTemplatesDialog(
            initialTemplates = struct.messageTemplates,
            isOwner = uiState.isOwner,
            isHindi = hi,
            onSaveTemplates = { templates, onDone ->
                val vm = viewModel
                if (vm == null) {
                    onDone(false)
                } else {
                    vm.saveOwnerWhatsAppTemplates(
                        schoolDocId = uiState.activeSchoolDocId,
                        session = uiState.filter.session,
                        templates = templates
                    ) { ok, _ -> onDone(ok) }
                }
            },
            onDismiss = { showTemplatesDialog = false }
        )
    }
}

// =============================================================================
// GROUP 6: EXAMS, ATTENDANCE & REPORTS
// =============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsExamsAttendanceReportsGroupContent(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel?,
    onExecuteAction: (SettingsJumpAction) -> Unit
) {
    val hi = uiState.phase10HindiLabels
    val canEditSettings = uiState.canEdit(AppModule.SETTINGS)
    val settings = uiState.settings
    val activeSchool = uiState.activeSchool
    var passPercentText by remember(settings.passPercent) { mutableStateOf(settings.passPercent.toString()) }

    val printCtName = uiState.activeSchoolPrintClassTeacherName
    val checkReady = uiState.activeSchoolCheckReportReady
    val openExams = uiState.activeSchoolOpenExams

    val schDocId = uiState.activeSchoolDocId
    val autoFillAttendance = uiState.activeSchoolAutoFillAttendance
    val savedDaysBack = uiState.activeSchoolClassTeacherDaysBack
    var daysBackText by remember(schDocId, savedDaysBack) { mutableStateOf(savedDaysBack.toString()) }

    SectionHeader(
        title = suiteUiStr(hi, "उत्तीर्ण प्रतिशत व रिपोर्ट कार्ड विकल्प", "Pass Percentage & Report Card Options"),
        subtitle = suiteUiStr(hi, "10+30+60 परीक्षा योजना, उत्तीर्ण प्रतिशत और A4 रिपोर्ट कार्ड प्रिंट विकल्प।", "Configure the 10+30+60 exam structure, pass percentage, and A4 report card print options.")
    )

    // 1. Pass % & Annual Card Options
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_exam_rules_card"),
        intensity = GlassIntensity.Subtle
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = suiteUiStr(hi, "उत्तीर्ण प्रतिशत व वार्षिक कार्ड विकल्प", "Pass Percentage & Annual Card Options"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )

            GlassTextField(
                value = passPercentText,
                onValueChange = { raw ->
                    val cleaned = raw.filter { ch -> ch.isDigit() }.take(3)
                    passPercentText = cleaned
                    cleaned.toIntOrNull()?.takeIf { it in 1..100 }?.let { pct ->
                        if (pct != settings.passPercent && canEditSettings) {
                            viewModel?.updateSettings(settings.copy(passPercent = pct), "Pass % set to $pct%")
                        }
                    }
                },
                enabled = canEditSettings,
                label = suiteUiStr(hi, "उत्तीर्ण प्रतिशत (%)", "Pass %"),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_pass_threshold_input")
            )

            com.example.ui.designsystem.GlassSurface(
                shape = RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.md),
                intensity = GlassIntensity.Subtle,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(
                        text = "Unified Exam Structure: IA (10) + U.T. (30) + Exam (60) = 100",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Used consistently for both Term-I and Term-II (Annual Grand Total = 200 per subject).",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val cfgHi = uiState.phase10HindiLabels
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = p10Label(cfgHi, "वार्षिक कार्ड पर फ़ोटो व प्रवेश क्र. दिखाएँ", "Show photo and admission no on Annual card"),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = p10Label(cfgHi, "स्कूल के मुद्रित वार्षिक कार्ड लेआउट के अनुरूप डिफ़ॉल्ट रूप से बंद", "Off by default to match the school's printed Annual card layout"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.showPhotoAndAdmOnAnnual,
                    onCheckedChange = { checked ->
                        viewModel?.updateSettings(
                            settings.copy(showPhotoAndAdmOnAnnual = checked),
                            if (checked) p10Label(cfgHi, "वार्षिक कार्ड पर फ़ोटो व प्रवेश क्र. चालू", "Photo & Adm No. enabled on Annual card") else p10Label(cfgHi, "वार्षिक कार्ड पर फ़ोटो व प्रवेश क्र. छिपाए गए", "Photo & Adm No. hidden on Annual card")
                        )
                    },
                    enabled = canEditSettings,
                    modifier = Modifier.testTag("toggle_photo_adm_annual")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val cfgHi = uiState.phase10HindiLabels
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = p10Label(cfgHi, "वार्षिक कार्ड पर कक्षा रैंक दिखाएँ", "Show Class Rank on Annual Card"),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = p10Label(cfgHi, "स्कूल, सत्र, कक्षा व सेक्शन के कुल अंकों के आधार पर रैंक", "Ranked by overall total within school, session, class & section"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.showClassRank,
                    onCheckedChange = { checked ->
                        viewModel?.updateSettings(settings.copy(showClassRank = checked))
                    },
                    enabled = canEditSettings,
                    modifier = Modifier.testTag("toggle_class_rank")
                )
            }
        }
    }

    // 2. Per-School Report Card Links & Open Exams for Teachers
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_report_links_card"),
        intensity = GlassIntensity.Subtle
    ) {
        val cfgHi = uiState.phase10HindiLabels
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = p10Fmt(cfgHi, "रिपोर्ट कार्ड लिंक व खुली परीक्षाएँ ({0})", "Report Card Links & Open Exams ({0})", activeSchool.name),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = p10Label(cfgHi, "प्रत्येक स्कूल के वैकल्पिक स्विच (डिफ़ॉल्ट रूप से बंद) और वे परीक्षाएँ जिनमें शिक्षक अंक दर्ज कर सकते हैं।", "Per-school optional switches (both OFF by default so existing report card layouts stay untouched) and which exams teachers can enter marks for."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = p10Label(cfgHi, "रिपोर्ट पर कक्षा शिक्षक का नाम प्रिंट करें", "Print Class Teacher's name on reports"),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = p10Label(cfgHi, "UT, अर्धवार्षिक व वार्षिक PDF पर कक्षा शिक्षक के हस्ताक्षर के नीचे नाम दिखता है", "Shows assigned Class Teacher name under \"CLASS TEACHER'S SIGN\" on UT, Half-Yearly & Annual PDFs"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = printCtName,
                    onCheckedChange = { checked ->
                        viewModel?.updateSchoolReportCardLinks(
                            schoolId = activeSchool.id,
                            printClassTeacherNameOnReports = checked,
                            checkReportCardsReadyBeforeBatch = checkReady,
                            openExamsForTeachers = openExams
                        )
                    },
                    enabled = canEditSettings,
                    modifier = Modifier.testTag("toggle_print_class_teacher_name")
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = p10Label(cfgHi, "बैच एक्सपोर्ट से पहले \"रिपोर्ट कार्ड तैयार\" जाँच", "\"Report cards ready\" check before batch export"),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = p10Label(cfgHi, "यदि अंक, उपस्थिति, सह-शैक्षिक ग्रेड या टिप्पणी छूटी हो तो छात्र सूची सहित चेतावनी देता है", "Warns with a student list if marks, attendance, co-scholastic grades, or remarks are missing"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = checkReady,
                    onCheckedChange = { checked ->
                        viewModel?.updateSchoolReportCardLinks(
                            schoolId = activeSchool.id,
                            printClassTeacherNameOnReports = printCtName,
                            checkReportCardsReadyBeforeBatch = checked,
                            openExamsForTeachers = openExams
                        )
                    },
                    enabled = canEditSettings,
                    modifier = Modifier.testTag("toggle_report_cards_ready_check")
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text(
                text = p10Label(cfgHi, "शिक्षक अंक प्रविष्टि के लिए खुली परीक्षाएँ", "Exams Open for Teacher Marks Entry"),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = p10Label(cfgHi, "शिक्षक केवल नीचे चालू परीक्षाओं में अंक संपादित कर सकते हैं (मालिक के पास पूर्ण पहुँच रहती है)।", "Teachers can only edit marks for exams toggled ON below (Owner keeps full access)."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ExamType.entries.forEach { exam ->
                    val isOpen = openExams.any { it.equals(exam.name, ignoreCase = true) }
                    GlassChip(
                        label = if (isOpen) p10Fmt(cfgHi, "{0} • खुला", "{0} • Open", exam.label) else p10Fmt(cfgHi, "{0} • बंद", "{0} • Closed", exam.label),
                        selected = isOpen,
                        enabled = canEditSettings,
                        onClick = {
                            if (canEditSettings) {
                                val updated = if (isOpen) {
                                    openExams.filterNot { it.equals(exam.name, ignoreCase = true) }
                                } else {
                                    (openExams + exam.name).distinct()
                                }
                                viewModel?.updateSchoolReportCardLinks(
                                    schoolId = activeSchool.id,
                                    printClassTeacherNameOnReports = printCtName,
                                    checkReportCardsReadyBeforeBatch = checkReady,
                                    openExamsForTeachers = updated
                                )
                            }
                        },
                        modifier = Modifier.testTag("open_exam_chip_${exam.name}")
                    )
                }
            }
        }
    }

    // 3. Per-School Student Attendance Settings
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_student_attendance_card"),
        intensity = GlassIntensity.Subtle
    ) {
        val cfgHi = uiState.phase10HindiLabels
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = p10Fmt(cfgHi, "छात्र उपस्थिति सेटिंग्स ({0})", "Student Attendance Settings ({0})", activeSchool.name),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = p10Label(cfgHi, "दैनिक उपस्थिति रिपोर्ट कार्ड से कैसे जुड़ेगी और कक्षा शिक्षक कितने पिछले दिन संपादित कर सकते हैं।", "Controls how daily student attendance links to report cards and how many past days a Class Teacher may edit."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = p10Label(cfgHi, "दैनिक उपस्थिति से रिपोर्ट कार्ड उपस्थिति स्वतः भरें", "Fill report card attendance automatically from daily attendance"),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = p10Label(cfgHi, "डिफ़ॉल्ट रूप से बंद ताकि मौजूदा रिपोर्ट कार्ड न बदलें। चालू होने पर मैनुअल मान 'मैनुअल' बैज के साथ सुरक्षित रहते हैं।", "OFF by default so existing report cards stay untouched. When ON, manually typed values remain protected with a Manual badge."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = autoFillAttendance,
                    onCheckedChange = { checked ->
                        if (schDocId.isNotBlank()) {
                            viewModel?.updateSchoolAttendanceSettings(
                                schoolDocId = schDocId,
                                autoFillReportAttendance = checked,
                                classTeacherDaysBack = (daysBackText.toIntOrNull() ?: savedDaysBack).coerceIn(0, 365)
                            )
                        }
                    },
                    enabled = canEditSettings,
                    modifier = Modifier.testTag("toggle_autofill_report_attendance")
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            val attFontScale = LocalDensity.current.fontScale
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val isTight = AdaptiveLayoutRules.isTightLayout(maxWidth, attFontScale)
                val daysField: @Composable (Modifier) -> Unit = { mod ->
                    GlassTextField(
                        value = daysBackText,
                        onValueChange = { daysBackText = it.filter(Char::isDigit).take(3) },
                        enabled = canEditSettings,
                        label = p10Label(cfgHi, "कक्षा शिक्षक संपादन सीमा (पिछले दिन)", "Class teacher edit limit (days back)"),
                        supportingText = p10Label(cfgHi, "डिफ़ॉल्ट 7 दिन (0–365)। मालिक के पास हमेशा असीमित पहुँच है।", "Default 7 days (0–365). Owner always has unlimited access."),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = mod.testTag("input_class_teacher_days_back")
                    )
                }
                val saveBtn: @Composable (Modifier) -> Unit = { mod ->
                    GlassButton(
                        text = p10Label(cfgHi, "सहेजें", "Save"),
                        onClick = {
                            val days = (daysBackText.toIntOrNull() ?: 7).coerceIn(0, 365)
                            daysBackText = days.toString()
                            if (schDocId.isNotBlank()) {
                                viewModel?.updateSchoolAttendanceSettings(
                                    schoolDocId = schDocId,
                                    autoFillReportAttendance = autoFillAttendance,
                                    classTeacherDaysBack = days
                                )
                            }
                        },
                        variant = GlassButtonVariant.Primary,
                        enabled = canEditSettings,
                        modifier = mod.testTag("save_class_teacher_days_back_button")
                    )
                }
                if (isTight) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        daysField(Modifier.fillMaxWidth())
                        saveBtn(Modifier.fillMaxWidth())
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        daysField(Modifier.weight(1f))
                        saveBtn(Modifier)
                    }
                }
            }
        }
    }

    val depthFlags by AcademicDepthFlags.state.collectAsState()
    if (depthFlags.gradingStructureEnabled || depthFlags.resultFeeWithholdEnabled) {
        val context = LocalContext.current
        val prefsStore = remember(context) { OfflinePrefsStore(context) }
        val depthPrefs = remember(context) { AcademicDepthPrefsStore(context) }
        val orgKey = uiState.activeOrgId

        if (depthFlags.gradingStructureEnabled) {
            var showGradingStructureDialog by remember { mutableStateOf(false) }
            var gradingConfig by remember(orgKey, schDocId) {
                mutableStateOf(prefsStore.loadAcademicGradingStructure(orgKey, schDocId))
            }

            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_d5b_grading_structure_card"),
                intensity = GlassIntensity.Subtle
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = suiteUiStr(hi, "कस्टम ग्रेडिंग व विषय-विभाजन", "Custom Grading & Subject Splits"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = if (hi) {
                            val stateLabel = if (gradingConfig.enabled) "सक्रिय (डिफ़ॉल्ट ${gradingConfig.defaultPassPercent}%)" else "बंद (33% डिफ़ॉल्ट)"
                            "स्थिति: $stateLabel • स्प्लिट नियम: ${gradingConfig.subjectSplits.size}"
                        } else {
                            val stateLabel = if (gradingConfig.enabled) "Active (default ${gradingConfig.defaultPassPercent}%)" else "OFF (legacy 33% default)"
                            "Status: $stateLabel • Split rules: ${gradingConfig.subjectSplits.size}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    GlassButton(
                        text = suiteUiStr(hi, "ग्रेडिंग व स्प्लिट नियम कॉन्फ़िगर करें", "Configure Grading & Splits"),
                        onClick = { showGradingStructureDialog = true },
                        variant = GlassButtonVariant.Secondary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("settings_d5b_grading_configure_button")
                    )
                }
            }

            if (showGradingStructureDialog) {
                GradingStructureSettingsDialog(
                    initialConfig = gradingConfig,
                    isHindi = hi,
                    canEdit = canEditSettings,
                    onDismiss = { showGradingStructureDialog = false },
                    onSave = { updated ->
                        prefsStore.saveAcademicGradingStructure(orgKey, schDocId, updated)
                        gradingConfig = prefsStore.loadAcademicGradingStructure(orgKey, schDocId)
                    }
                )
            }
        }

        if (depthFlags.resultFeeWithholdEnabled) {
            var showWithholdDialog by remember { mutableStateOf(false) }
            var withholdPolicy by remember(orgKey, schDocId) {
                mutableStateOf(depthPrefs.loadResultFeeWithholdPolicy(orgKey, schDocId))
            }

            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_d5b_fee_withhold_card"),
                intensity = GlassIntensity.Subtle
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = suiteUiStr(hi, "शुल्क बकाया परिणाम रोक नियम", "Fee-Due Result Withhold Policy"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = if (hi) {
                            if (withholdPolicy.enabled) "सक्रिय • सीमा: ₹${withholdPolicy.minDueThresholdRs} से अधिक बकाया" else "बंद (परिणाम रोके नहीं जाते)"
                        } else {
                            if (withholdPolicy.enabled) "Active • Hold when due > Rs.${withholdPolicy.minDueThresholdRs}" else "OFF (results not held)"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    GlassButton(
                        text = suiteUiStr(hi, "परिणाम रोक नीति सेट करें", "Configure Result Fee Hold"),
                        onClick = { showWithholdDialog = true },
                        variant = GlassButtonVariant.Secondary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("settings_d5b_fee_withhold_button")
                    )
                }
            }

            if (showWithholdDialog) {
                ResultFeeWithholdPolicyDialog(
                    initialPolicy = withholdPolicy,
                    isHindi = hi,
                    canEdit = canEditSettings,
                    onDismiss = { showWithholdDialog = false },
                    onSave = { updated ->
                        depthPrefs.saveResultFeeWithholdPolicy(orgKey, schDocId, updated)
                        withholdPolicy = depthPrefs.loadResultFeeWithholdPolicy(orgKey, schDocId)
                    }
                )
            }
        }
    }

    val linkedEntries = remember(uiState) {
        SettingsCatalog.entriesForGroup(SettingsGroupId.EXAMS_ATTENDANCE_REPORTS, uiState)
            .filter { it.action != SettingsJumpAction.OPEN_GROUP_PAGE }
    }
    if (linkedEntries.isNotEmpty()) {
        SectionHeader(
            title = suiteUiStr(hi, "छात्र टिप्पणी श्रेणियाँ व जन्मदिन सेटिंग्स", "Remark Categories & Birthday Wishes Setup"),
            subtitle = suiteUiStr(hi, "टिप्पणी श्रेणियाँ और जन्मदिन बधाई टेम्पलेट खोलने के लिए नीचे टैप करें।", "Open Student Remark Categories or Birthday Wishes & Exclusions setup.")
        )
        ScatteredConfigLinkList(
            entries = linkedEntries,
            uiState = uiState,
            onExecuteAction = onExecuteAction
        )
    }
}
