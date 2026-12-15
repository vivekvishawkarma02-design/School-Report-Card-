package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.HomeWork
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.example.LocalAppLockController
import com.example.ads.findActivityOrNull
import com.example.data.StudentEntity
import com.example.domain.BloodGroupOption
import com.example.domain.MinorityGroup
import com.example.domain.SocialCategory
import com.example.domain.StudentGender
import com.example.domain.StudentInfoGroup
import com.example.domain.StudentInfoRecord
import com.example.domain.StudentInfoValidator
import com.example.ui.designsystem.AppDateFormatter
import com.example.ui.designsystem.CollapsibleGlassSection
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.LoadingState
import com.example.ui.designsystem.SectionHeader
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.designsystem.rememberScrollBottomPadding
import com.example.ui.feedback.LocalFeedbackController
import com.example.ui.theme.AppTheme
import com.example.util.BiometricAuthResult
import com.example.util.BiometricLockAuthenticator
import kotlinx.coroutines.launch
import java.util.Locale

private object DisabledTextToolbar : TextToolbar {
    override val status: TextToolbarStatus = TextToolbarStatus.Hidden
    override fun hide() = Unit
    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?
    ) = Unit
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StudentProfileCompleteInfoTab(
    student: StudentEntity,
    stuDocKey: String,
    schoolDocId: String,
    uiState: SchoolUiState,
    viewModel: SchoolViewModel?,
    isHindi: Boolean,
    onEditStudent: () -> Unit
) {
    val context = LocalContext.current
    val feedback = LocalFeedbackController.current
    val appLockController = LocalAppLockController.current
    val colors = AppTheme.colors
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(stuDocKey) {
        viewModel?.loadStudentInfoIfNeeded(stuDocKey)
    }

    val isLoading = stuDocKey in uiState.studentInfoLoadingDocIds
    val existingRecord = uiState.studentInfoByDocId[stuDocKey]
        ?: StudentInfoRecord(studentId = stuDocKey, schoolId = schoolDocId)
    val canEdit = uiState.canEditStudentInfoForStudent(schoolDocId)

    // Group 1 state
    var pen by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.pen) }
    var apaarId by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.apaarId) }
    var aadhaarLast4 by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.aadhaarLast4) }
    var aadhaarOnFile by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.aadhaarOnFile) }
    var birthRegNo by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.birthRegNo) }
    var gender by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.gender) }
    var bloodGroup by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.bloodGroup) }
    var nationality by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.nationality) }
    var motherTongue by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.motherTongue) }

    // Group 2 state
    var socialCategory by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.socialCategory) }
    var minorityGroup by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.minorityGroup) }
    var religion by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.religion) }
    var bplCard by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.bplCard) }
    var bplNumber by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.bplNumber) }
    var ewsEligible by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.ewsEligible) }
    var cwsn by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.cwsn) }
    var disabilityType by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.disabilityType) }
    var freeTextbook by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.freeTextbook) }
    var freeUniform by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.freeUniform) }
    var freeTransportFacility by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.freeTransportFacility) }
    var scholarshipType by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.scholarshipType) }

    // Group 3 state
    var guardianName by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.guardianName) }
    var guardianRelation by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.guardianRelation) }
    var parentEmail by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.parentEmail) }
    var fatherQualification by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.fatherQualification) }
    var fatherOccupation by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.fatherOccupation) }
    var motherQualification by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.motherQualification) }
    var motherOccupation by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.motherOccupation) }
    var annualIncomeText by remember(stuDocKey, existingRecord) {
        mutableStateOf(if (existingRecord.annualFamilyIncome > 0L) existingRecord.annualFamilyIncome.toString() else "")
    }
    var bankAccountHolder by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.bankAccountHolder) }
    var bankName by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.bankName) }
    var bankAccountNumber by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.bankAccountNumber) }
    var bankIfsc by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.bankIfsc) }

    // Group 4 state
    var villageOrWard by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.villageOrWard) }
    var blockOrTaluka by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.blockOrTaluka) }
    var district by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.district) }
    var stateName by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.stateName) }
    var pincode by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.pincode) }
    var habitation by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.habitation) }
    var permanentAddress by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.permanentAddress) }

    // Group 5 state
    var previousClass by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.previousClass) }
    var previousResult by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.previousResult) }
    var previousPercentage by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.previousPercentage) }
    var previousAttendanceText by remember(stuDocKey, existingRecord) {
        mutableStateOf(if (existingRecord.previousAttendanceDays > 0) existingRecord.previousAttendanceDays.toString() else "")
    }
    var tcNumber by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.tcNumber) }
    var tcDate by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.tcDate) }
    var mediumOfInstruction by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.mediumOfInstruction) }
    var streamName by remember(stuDocKey, existingRecord) { mutableStateOf(existingRecord.streamName) }

    // Section expand controls + biometric Aadhaar reveal
    var expandedIdentity by remember(stuDocKey) { mutableStateOf(true) }
    var expandedCategory by remember(stuDocKey) { mutableStateOf(false) }
    var expandedFamily by remember(stuDocKey) { mutableStateOf(false) }
    var expandedAddress by remember(stuDocKey) { mutableStateOf(false) }
    var expandedPrevious by remember(stuDocKey) { mutableStateOf(false) }
    var isAadhaarRevealed by remember(stuDocKey) { mutableStateOf(false) }

    DisposableEffect(stuDocKey) {
        onDispose { isAadhaarRevealed = false }
    }

    val draftRecord = StudentInfoRecord(
        studentId = stuDocKey,
        schoolId = schoolDocId,
        pen = pen,
        apaarId = apaarId,
        aadhaarLast4 = StudentInfoValidator.sanitizeAadhaarLast4(aadhaarLast4),
        aadhaarOnFile = aadhaarOnFile,
        birthRegNo = birthRegNo,
        gender = gender,
        bloodGroup = bloodGroup,
        nationality = nationality,
        motherTongue = motherTongue,
        socialCategory = socialCategory,
        minorityGroup = minorityGroup,
        religion = religion,
        bplCard = bplCard,
        bplNumber = bplNumber,
        ewsEligible = ewsEligible,
        cwsn = cwsn,
        disabilityType = disabilityType,
        freeTextbook = freeTextbook,
        freeUniform = freeUniform,
        freeTransportFacility = freeTransportFacility,
        scholarshipType = scholarshipType,
        guardianName = guardianName,
        guardianRelation = guardianRelation,
        parentEmail = parentEmail,
        fatherQualification = fatherQualification,
        fatherOccupation = fatherOccupation,
        motherQualification = motherQualification,
        motherOccupation = motherOccupation,
        annualFamilyIncome = annualIncomeText.filter { it.isDigit() }.toLongOrNull() ?: 0L,
        bankAccountHolder = bankAccountHolder,
        bankName = bankName,
        bankAccountNumber = bankAccountNumber,
        bankIfsc = bankIfsc,
        villageOrWard = villageOrWard,
        blockOrTaluka = blockOrTaluka,
        district = district,
        stateName = stateName,
        pincode = pincode,
        habitation = habitation,
        permanentAddress = permanentAddress,
        previousClass = previousClass,
        previousResult = previousResult,
        previousPercentage = previousPercentage,
        previousAttendanceDays = previousAttendanceText.filter { it.isDigit() }.toIntOrNull() ?: 0,
        tcNumber = tcNumber,
        tcDate = tcDate,
        mediumOfInstruction = mediumOfInstruction,
        streamName = streamName
    )

    val validationByField = remember(draftRecord) {
        StudentInfoValidator.validate(draftRecord).associateBy { it.fieldKey }
    }
    val completeness = remember(student, draftRecord) {
        StudentInfoValidator.computeCompleteness(student, draftRecord)
    }
    val bottomPadding = rememberScrollBottomPadding()

    fun toggleAadhaarVisibility() {
        if (isAadhaarRevealed) {
            isAadhaarRevealed = false
            return
        }
        val lockEnabled = appLockController?.uiState?.value?.isEnabled == true
        if (!lockEnabled) {
            isAadhaarRevealed = true
            return
        }
        val activity = context.findActivityOrNull() as? FragmentActivity
        com.example.util.AppLockController.notifyGlobalOverlaySheetLaunched("aadhaar_reveal_biometric")
        BiometricLockAuthenticator(context).authenticate(
            activity = activity,
            preferDeviceCredentialOnly = false,
            isHindi = isHindi
        ) { result ->
            when (result) {
                is BiometricAuthResult.Success -> isAadhaarRevealed = true
                is BiometricAuthResult.Cancelled -> Unit
                is BiometricAuthResult.NotEnrolled -> feedback.showError(
                    if (isHindi) result.messageHi else result.messageEn
                )
                is BiometricAuthResult.Lockout -> feedback.showError(
                    if (isHindi) result.messageHi else result.messageEn
                )
                is BiometricAuthResult.HardwareError -> feedback.showError(
                    if (isHindi) result.messageHi else result.messageEn
                )
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = bottomPadding)
            .testTag("profile_complete_info_tab_content"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (isLoading) {
            LoadingState(
                itemCount = 2,
                showHeaderSkeleton = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("complete_info_loading_skeleton")
            )
        }

        // Completeness progress & quick-jump missing chips
        GlassCard(
            intensity = GlassIntensity.Prominent,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("complete_info_completeness_card")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isHindi) "UDISE+ पूर्णता स्थिति" else "UDISE+ Info Completeness",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Surface(
                    shape = RoundedCornerShape(AppTheme.radii.pill),
                    color = if (completeness.isCompleteForUdise) colors.positiveAmountContainer else colors.warningMoneyDueContainer
                ) {
                    Text(
                        text = "${completeness.filledCount}/${completeness.totalRequiredCount}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (completeness.isCompleteForUdise) colors.positiveAmount else colors.warningMoneyDue,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { completeness.progressFraction },
                color = if (completeness.isCompleteForUdise) colors.positiveAmount else colors.primaryAccent,
                trackColor = colors.solidSubtleSurface,
                modifier = Modifier.fillMaxWidth()
            )
            if (completeness.isCompleteForUdise) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = colors.positiveAmount,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (isHindi) "UDISE+ के सभी अनिवार्य फ़ील्ड पूरे हैं।" else "All mandatory UDISE+ fields are complete.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.positiveAmount,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (isHindi) "अपूर्ण फ़ील्ड (खोलने के लिए टैप करें):" else "Missing UDISE+ fields (tap to open section):",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    completeness.missingKeys.forEachIndexed { idx, key ->
                        val label = if (isHindi) completeness.missingLabelsHi[idx] else completeness.missingLabelsEn[idx]
                        GlassChip(
                            label = label,
                            selected = false,
                            isWarning = true,
                            onClick = {
                                when (key) {
                                    "gender", "motherTongue" -> expandedIdentity = true
                                    "socialCategory" -> {
                                        expandedCategory = true
                                        scope.launch { scrollState.animateScrollTo(400) }
                                    }
                                    "district", "pincode" -> {
                                        expandedAddress = true
                                        scope.launch { scrollState.animateScrollTo(900) }
                                    }
                                    else -> onEditStudent()
                                }
                            },
                            modifier = Modifier.testTag("complete_info_missing_chip_$key")
                        )
                    }
                }
            }
        }

        // Core reused fields card (read-only mirror of StudentEntity)
        GlassCard(
            intensity = GlassIntensity.Subtle,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("complete_info_core_reused_card")
        ) {
            SectionHeader(
                title = if (isHindi) "मुख्य छात्र रिकॉर्ड (रजिस्टर से साझा)" else "Core Register Record (Reused)",
                subtitle = if (isHindi) "नाम, जन्म तिथि, मोबाइल व पता रजिस्टर से सिंक रहते हैं" else "Synced with Student Register; edit from Register dialog"
            )
            Spacer(modifier = Modifier.height(6.dp))
            ProfileKeyValueRow(
                label = if (isHindi) "प्रवेश संख्या" else "Admission No.",
                value = student.admNo.ifBlank { "—" },
                highlightWarning = student.admNo.isBlank()
            )
            ProfileKeyValueRow(
                label = if (isHindi) "जन्म तिथि" else "Date of Birth",
                value = AppDateFormatter.formatDisplayDate(student.dob, isHindi).ifBlank { "—" },
                highlightWarning = student.dob.isBlank()
            )
            ProfileKeyValueRow(
                label = if (isHindi) "प्रवेश तिथि" else "Admission Date",
                value = AppDateFormatter.formatDisplayDate(student.admissionDate, isHindi).ifBlank { "—" },
                highlightWarning = student.admissionDate.isBlank()
            )
            ProfileKeyValueRow(
                label = if (isHindi) "पिता / माता" else "Father / Mother",
                value = listOf(student.fatherName, student.motherName).filter { it.isNotBlank() }.joinToString(" / ").ifBlank { "—" },
                highlightWarning = student.fatherName.isBlank() && student.motherName.isBlank()
            )
            ProfileKeyValueRow(
                label = if (isHindi) "मोबाइल" else "Guardian Mobile",
                value = student.mobile.ifBlank { "—" },
                highlightWarning = student.mobile.isBlank()
            )
            ProfileKeyValueRow(
                label = if (isHindi) "पता" else "Address",
                value = student.address.ifBlank { "—" },
                highlightWarning = student.address.isBlank() && permanentAddress.isBlank()
            )
            if (student.previousSchool.isNotBlank()) {
                ProfileKeyValueRow(
                    label = if (isHindi) "पिछला स्कूल" else "Previous School",
                    value = student.previousSchool
                )
            }
            if (uiState.canEditStudentRegister) {
                Spacer(modifier = Modifier.height(8.dp))
                GlassButton(
                    text = if (isHindi) "मुख्य विवरण संपादित करें" else "Edit Core Details",
                    leadingIcon = Icons.Default.Edit,
                    variant = GlassButtonVariant.Secondary,
                    onClick = onEditStudent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("complete_info_edit_core_btn")
                )
            }
        }

        // ==================== GROUP 1: IDENTITY & GOVT IDs ====================
        CollapsibleGlassSection(
            title = if (isHindi) StudentInfoGroup.IDENTITY_IDS.titleHi else StudentInfoGroup.IDENTITY_IDS.titleEn,
            leadingIcon = Icons.Default.Badge,
            expandedState = expandedIdentity,
            onToggleExpanded = { expandedIdentity = it },
            headerTestTag = "complete_info_group_identity"
        ) {
            StatusMessageBox(
                tone = StatusMessageTone.INFO,
                icon = Icons.Default.Lock,
                message = if (isHindi) {
                    "गोपनीयता सुरक्षा: पूरा 12 अंकों का आधार कभी सेव नहीं होता — केवल अंतिम 4 अंक या 'फ़ाइल पर' विकल्प रखा जाता है।"
                } else {
                    "Privacy guard: Full 12-digit Aadhaar is never stored — only trailing 4 digits and 'On File' flag are saved."
                }
            )
            GlassTextField(
                value = pen,
                onValueChange = { pen = it.filter { ch -> ch.isDigit() }.take(11) },
                label = if (isHindi) "PEN (11 अंक - UDISE+)" else "PEN (11-digit Permanent Education No.)",
                readOnly = !canEdit,
                isError = validationByField.containsKey("pen"),
                supportingText = validationByField["pen"]?.let { if (isHindi) it.messageHi else it.messageEn },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.testTag("complete_info_pen_input")
            )
            GlassTextField(
                value = apaarId,
                onValueChange = { apaarId = it.filter { ch -> ch.isDigit() }.take(12) },
                label = if (isHindi) "APAAR / ABC आईडी (12 अंक)" else "APAAR / ABC ID (12 digits)",
                readOnly = !canEdit,
                isError = validationByField.containsKey("apaarId"),
                supportingText = validationByField["apaarId"]?.let { if (isHindi) it.messageHi else it.messageEn },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.testTag("complete_info_apaar_input")
            )

            // Biometric-guarded Aadhaar Last-4 field with clipboard disabled
            CompositionLocalProvider(LocalTextToolbar provides DisabledTextToolbar) {
                GlassTextField(
                    value = if (isAadhaarRevealed) {
                        aadhaarLast4
                    } else {
                        StudentInfoValidator.formatMaskedAadhaar(aadhaarLast4, aadhaarOnFile)
                    },
                    onValueChange = { raw ->
                        if (isAadhaarRevealed && canEdit) {
                            aadhaarLast4 = StudentInfoValidator.sanitizeAadhaarLast4(raw)
                        }
                    },
                    label = if (isHindi) "आधार के अंतिम 4 अंक" else "Aadhaar Last 4 Digits Only",
                    readOnly = !isAadhaarRevealed || !canEdit,
                    isError = validationByField.containsKey("aadhaarLast4"),
                    supportingText = validationByField["aadhaarLast4"]?.let {
                        if (isHindi) it.messageHi else it.messageEn
                    } ?: if (!isAadhaarRevealed) {
                        if (isHindi) "देखने या बदलने के लिए आँख आइकन दबाएँ" else "Tap eye icon to reveal or edit last 4 digits"
                    } else null,
                    trailingIcon = {
                        IconButton(
                            onClick = ::toggleAadhaarVisibility,
                            modifier = Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .testTag("complete_info_aadhaar_eye_btn")
                        ) {
                            Icon(
                                imageVector = if (isAadhaarRevealed) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (isAadhaarRevealed) {
                                    if (isHindi) "आधार छिपाएँ" else "Hide Aadhaar"
                                } else {
                                    if (isHindi) "आधार दिखाएँ" else "Reveal Aadhaar"
                                }
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.testTag("complete_info_aadhaar_last4_input")
                )
            }

            BooleanSettingRow(
                label = if (isHindi) "आधार दस्तावेज़ स्कूल फ़ाइल पर उपलब्ध" else "Aadhaar copy on school file",
                checked = aadhaarOnFile,
                enabled = canEdit,
                onCheckedChange = { aadhaarOnFile = it },
                testTag = "complete_info_aadhaar_on_file_switch"
            )

            GlassTextField(
                value = birthRegNo,
                onValueChange = { birthRegNo = it.take(64) },
                label = if (isHindi) "जन्म पंजीकरण संख्या" else "Birth Registration No.",
                readOnly = !canEdit
            )

            Text(
                text = if (isHindi) "लिंग (Gender) *" else "Gender *",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.textSecondary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StudentGender.entries.filter { it != StudentGender.UNSPECIFIED }.forEach { opt ->
                    GlassChip(
                        label = if (isHindi) opt.labelHi else opt.labelEn,
                        selected = gender == opt.wireValue,
                        enabled = canEdit,
                        onClick = { gender = if (gender == opt.wireValue) "" else opt.wireValue },
                        modifier = Modifier.testTag("complete_info_gender_${opt.name}")
                    )
                }
            }

            Text(
                text = if (isHindi) "रक्त समूह (Blood Group)" else "Blood Group",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.textSecondary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                BloodGroupOption.entries.filter { it != BloodGroupOption.UNSPECIFIED }.forEach { bg ->
                    GlassChip(
                        label = bg.wireValue,
                        selected = bloodGroup == bg.wireValue,
                        enabled = canEdit,
                        onClick = { bloodGroup = if (bloodGroup == bg.wireValue) "" else bg.wireValue }
                    )
                }
            }

            GlassTextField(
                value = nationality,
                onValueChange = { nationality = it.take(60) },
                label = if (isHindi) "राष्ट्रीयता" else "Nationality",
                readOnly = !canEdit
            )
            GlassTextField(
                value = motherTongue,
                onValueChange = { motherTongue = it.take(60) },
                label = if (isHindi) "मातृभाषा (जैसे Hindi, English) *" else "Mother Tongue (e.g. Hindi) *",
                readOnly = !canEdit,
                modifier = Modifier.testTag("complete_info_mother_tongue_input")
            )

            if (canEdit) {
                GroupSaveButton(
                    label = if (isHindi) "पहचान विवरण सहेजें" else "Save Identity & Govt IDs",
                    testTag = "complete_info_save_identity_btn",
                    onClick = {
                        isAadhaarRevealed = false
                        viewModel?.saveStudentInfoGroup(
                            studentDocId = stuDocKey,
                            schoolDocId = schoolDocId,
                            draftRecord = draftRecord,
                            group = StudentInfoGroup.IDENTITY_IDS
                        )
                    }
                )
            }
        }

        // ==================== GROUP 2: CATEGORY & FACILITIES ====================
        CollapsibleGlassSection(
            title = if (isHindi) StudentInfoGroup.CATEGORY_FACILITIES.titleHi else StudentInfoGroup.CATEGORY_FACILITIES.titleEn,
            leadingIcon = Icons.Default.Category,
            expandedState = expandedCategory,
            onToggleExpanded = { expandedCategory = it },
            headerTestTag = "complete_info_group_category"
        ) {
            Text(
                text = if (isHindi) "सामाजिक वर्ग (Social Category) *" else "Social Category *",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.textSecondary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SocialCategory.entries.filter { it != SocialCategory.UNSPECIFIED }.forEach { cat ->
                    GlassChip(
                        label = if (isHindi) cat.labelHi else cat.labelEn,
                        selected = socialCategory == cat.wireValue,
                        enabled = canEdit,
                        onClick = { socialCategory = if (socialCategory == cat.wireValue) "" else cat.wireValue },
                        modifier = Modifier.testTag("complete_info_social_${cat.name}")
                    )
                }
            }

            Text(
                text = if (isHindi) "अल्पसंख्यक समूह (Minority Group)" else "Minority Group",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.textSecondary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MinorityGroup.entries.filter { it != MinorityGroup.UNSPECIFIED }.forEach { min ->
                    GlassChip(
                        label = if (isHindi) min.labelHi else min.labelEn,
                        selected = minorityGroup == min.wireValue,
                        enabled = canEdit,
                        onClick = { minorityGroup = if (minorityGroup == min.wireValue) "" else min.wireValue }
                    )
                }
            }

            GlassTextField(
                value = religion,
                onValueChange = { religion = it.take(60) },
                label = if (isHindi) "धर्म (Religion)" else "Religion",
                readOnly = !canEdit
            )

            BooleanSettingRow(
                label = if (isHindi) "BPL कार्ड धारक" else "BPL Card Holder",
                checked = bplCard,
                enabled = canEdit,
                onCheckedChange = { bplCard = it }
            )
            if (bplCard) {
                GlassTextField(
                    value = bplNumber,
                    onValueChange = { bplNumber = it.take(64) },
                    label = if (isHindi) "BPL कार्ड संख्या" else "BPL Card No.",
                    readOnly = !canEdit
                )
            }
            BooleanSettingRow(
                label = if (isHindi) "EWS / वंचित वर्ग पात्र (RTE 25%)" else "EWS / Disadvantaged Eligible",
                checked = ewsEligible,
                enabled = canEdit,
                onCheckedChange = { ewsEligible = it }
            )
            BooleanSettingRow(
                label = if (isHindi) "विशेष आवश्यकता वाले बच्चे (CWSN)" else "Child With Special Needs (CWSN)",
                checked = cwsn,
                enabled = canEdit,
                onCheckedChange = { cwsn = it }
            )
            if (cwsn) {
                GlassTextField(
                    value = disabilityType,
                    onValueChange = { disabilityType = it.take(80) },
                    label = if (isHindi) "दिव्यांगता का प्रकार" else "Disability Type",
                    readOnly = !canEdit
                )
            }
            BooleanSettingRow(
                label = if (isHindi) "निःशुल्क पाठ्यपुस्तक सुविधा" else "Free Textbook Facility",
                checked = freeTextbook,
                enabled = canEdit,
                onCheckedChange = { freeTextbook = it }
            )
            BooleanSettingRow(
                label = if (isHindi) "निःशुल्क गणवेश (Uniform) सुविधा" else "Free Uniform Facility",
                checked = freeUniform,
                enabled = canEdit,
                onCheckedChange = { freeUniform = it }
            )
            BooleanSettingRow(
                label = if (isHindi) "निःशुल्क परिवहन / एस्कॉर्ट सुविधा" else "Free Transport Facility",
                checked = freeTransportFacility,
                enabled = canEdit,
                onCheckedChange = { freeTransportFacility = it }
            )
            GlassTextField(
                value = scholarshipType,
                onValueChange = { scholarshipType = it.take(80) },
                label = if (isHindi) "छात्रवृत्ति विवरण (यदि लागू हो)" else "Scholarship Type / Scheme",
                readOnly = !canEdit
            )

            if (canEdit) {
                GroupSaveButton(
                    label = if (isHindi) "श्रेणी और सुविधाएँ सहेजें" else "Save Category & Facilities",
                    testTag = "complete_info_save_category_btn",
                    onClick = {
                        viewModel?.saveStudentInfoGroup(
                            studentDocId = stuDocKey,
                            schoolDocId = schoolDocId,
                            draftRecord = draftRecord,
                            group = StudentInfoGroup.CATEGORY_FACILITIES
                        )
                    }
                )
            }
        }

        // ==================== GROUP 3: FAMILY & BANK DETAILS ====================
        CollapsibleGlassSection(
            title = if (isHindi) StudentInfoGroup.FAMILY_BANK.titleHi else StudentInfoGroup.FAMILY_BANK.titleEn,
            leadingIcon = Icons.Default.AccountBalance,
            expandedState = expandedFamily,
            onToggleExpanded = { expandedFamily = it },
            headerTestTag = "complete_info_group_family"
        ) {
            GlassTextField(
                value = guardianName,
                onValueChange = { guardianName = it.take(120) },
                label = if (isHindi) "कानूनी अभिभावक (यदि माता-पिता से अलग)" else "Legal Guardian (if other than parents)",
                readOnly = !canEdit
            )
            GlassTextField(
                value = guardianRelation,
                onValueChange = { guardianRelation = it.take(60) },
                label = if (isHindi) "अभिभावक से संबंध" else "Guardian Relation",
                readOnly = !canEdit
            )
            GlassTextField(
                value = parentEmail,
                onValueChange = { parentEmail = it.take(120) },
                label = if (isHindi) "अभिभावक ईमेल" else "Parent Email",
                readOnly = !canEdit,
                isError = validationByField.containsKey("parentEmail"),
                supportingText = validationByField["parentEmail"]?.let { if (isHindi) it.messageHi else it.messageEn },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
            )
            GlassTextField(
                value = fatherQualification,
                onValueChange = { fatherQualification = it.take(80) },
                label = if (isHindi) "पिता की शैक्षणिक योग्यता" else "Father Qualification",
                readOnly = !canEdit
            )
            GlassTextField(
                value = fatherOccupation,
                onValueChange = { fatherOccupation = it.take(80) },
                label = if (isHindi) "पिता का व्यवसाय" else "Father Occupation",
                readOnly = !canEdit
            )
            GlassTextField(
                value = motherQualification,
                onValueChange = { motherQualification = it.take(80) },
                label = if (isHindi) "माता की शैक्षणिक योग्यता" else "Mother Qualification",
                readOnly = !canEdit
            )
            GlassTextField(
                value = motherOccupation,
                onValueChange = { motherOccupation = it.take(80) },
                label = if (isHindi) "माता का व्यवसाय" else "Mother Occupation",
                readOnly = !canEdit
            )
            GlassTextField(
                value = annualIncomeText,
                onValueChange = { annualIncomeText = it.filter { ch -> ch.isDigit() }.take(10) },
                label = if (isHindi) "वार्षिक पारिवारिक आय (₹)" else "Annual Family Income (Rs.)",
                readOnly = !canEdit,
                isError = validationByField.containsKey("annualFamilyIncome"),
                supportingText = validationByField["annualFamilyIncome"]?.let { if (isHindi) it.messageHi else it.messageEn },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
            GlassTextField(
                value = bankAccountHolder,
                onValueChange = { bankAccountHolder = it.take(120) },
                label = if (isHindi) "बैंक खाता धारक का नाम" else "Bank Account Holder Name",
                readOnly = !canEdit
            )
            GlassTextField(
                value = bankName,
                onValueChange = { bankName = it.take(100) },
                label = if (isHindi) "बैंक का नाम" else "Bank Name",
                readOnly = !canEdit
            )
            GlassTextField(
                value = bankAccountNumber,
                onValueChange = { bankAccountNumber = it.filter { ch -> ch.isDigit() }.take(30) },
                label = if (isHindi) "बैंक खाता संख्या" else "Bank Account Number",
                readOnly = !canEdit,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
            GlassTextField(
                value = bankIfsc,
                onValueChange = { bankIfsc = it.uppercase(Locale.US).take(11) },
                label = if (isHindi) "IFSC कोड (जैसे SBIN0001234)" else "Bank IFSC Code (e.g. SBIN0001234)",
                readOnly = !canEdit,
                isError = validationByField.containsKey("bankIfsc"),
                supportingText = validationByField["bankIfsc"]?.let { if (isHindi) it.messageHi else it.messageEn },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters)
            )

            if (canEdit) {
                GroupSaveButton(
                    label = if (isHindi) "परिवार व बैंक विवरण सहेजें" else "Save Family & Bank Details",
                    testTag = "complete_info_save_family_btn",
                    onClick = {
                        viewModel?.saveStudentInfoGroup(
                            studentDocId = stuDocKey,
                            schoolDocId = schoolDocId,
                            draftRecord = draftRecord,
                            group = StudentInfoGroup.FAMILY_BANK
                        )
                    }
                )
            }
        }

        // ==================== GROUP 4: ADDRESS & LOCATION ====================
        CollapsibleGlassSection(
            title = if (isHindi) StudentInfoGroup.ADDRESS_LOCATION.titleHi else StudentInfoGroup.ADDRESS_LOCATION.titleEn,
            leadingIcon = Icons.Default.HomeWork,
            expandedState = expandedAddress,
            onToggleExpanded = { expandedAddress = it },
            headerTestTag = "complete_info_group_address"
        ) {
            GlassTextField(
                value = villageOrWard,
                onValueChange = { villageOrWard = it.take(100) },
                label = if (isHindi) "गाँव / वार्ड" else "Village / Ward",
                readOnly = !canEdit
            )
            GlassTextField(
                value = habitation,
                onValueChange = { habitation = it.take(100) },
                label = if (isHindi) "मोहल्ला / बस्ती (Habitation)" else "Habitation / Locality",
                readOnly = !canEdit
            )
            GlassTextField(
                value = blockOrTaluka,
                onValueChange = { blockOrTaluka = it.take(100) },
                label = if (isHindi) "ब्लॉक / तहसील" else "Block / Taluka",
                readOnly = !canEdit
            )
            GlassTextField(
                value = district,
                onValueChange = { district = it.take(100) },
                label = if (isHindi) "जिला (District) *" else "District *",
                readOnly = !canEdit,
                modifier = Modifier.testTag("complete_info_district_input")
            )
            GlassTextField(
                value = stateName,
                onValueChange = { stateName = it.take(80) },
                label = if (isHindi) "राज्य (State)" else "State",
                readOnly = !canEdit
            )
            GlassTextField(
                value = pincode,
                onValueChange = { pincode = it.filter { ch -> ch.isDigit() }.take(6) },
                label = if (isHindi) "पिनकोड (6 अंक) *" else "Pincode (6 digits) *",
                readOnly = !canEdit,
                isError = validationByField.containsKey("pincode"),
                supportingText = validationByField["pincode"]?.let { if (isHindi) it.messageHi else it.messageEn },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.testTag("complete_info_pincode_input")
            )
            GlassTextField(
                value = permanentAddress,
                onValueChange = { permanentAddress = it.take(300) },
                label = if (isHindi) "स्थायी पता (यदि वर्तमान पते से अलग)" else "Permanent Address (if different)",
                readOnly = !canEdit,
                singleLine = false,
                maxLines = 3
            )

            if (canEdit) {
                GroupSaveButton(
                    label = if (isHindi) "पता और स्थान सहेजें" else "Save Address & Location",
                    testTag = "complete_info_save_address_btn",
                    onClick = {
                        viewModel?.saveStudentInfoGroup(
                            studentDocId = stuDocKey,
                            schoolDocId = schoolDocId,
                            draftRecord = draftRecord,
                            group = StudentInfoGroup.ADDRESS_LOCATION
                        )
                    }
                )
            }
        }

        // ==================== GROUP 5: PREVIOUS SCHOOL & ACADEMIC ====================
        CollapsibleGlassSection(
            title = if (isHindi) StudentInfoGroup.PREVIOUS_ACADEMIC.titleHi else StudentInfoGroup.PREVIOUS_ACADEMIC.titleEn,
            leadingIcon = Icons.Default.School,
            expandedState = expandedPrevious,
            onToggleExpanded = { expandedPrevious = it },
            headerTestTag = "complete_info_group_previous"
        ) {
            GlassTextField(
                value = previousClass,
                onValueChange = { previousClass = it.take(40) },
                label = if (isHindi) "पिछली कक्षा" else "Previous Class",
                readOnly = !canEdit
            )
            GlassTextField(
                value = previousResult,
                onValueChange = { previousResult = it.take(40) },
                label = if (isHindi) "पिछला परिणाम (Pass/Promoted)" else "Previous Result (Pass / Promoted)",
                readOnly = !canEdit
            )
            GlassTextField(
                value = previousPercentage,
                onValueChange = { previousPercentage = it.take(20) },
                label = if (isHindi) "पिछला प्रतिशत (%)" else "Previous Percentage (%)",
                readOnly = !canEdit
            )
            GlassTextField(
                value = previousAttendanceText,
                onValueChange = { previousAttendanceText = it.filter { ch -> ch.isDigit() }.take(3) },
                label = if (isHindi) "पिछले वर्ष उपस्थिति (दिन)" else "Previous Year Attendance (Days)",
                readOnly = !canEdit,
                isError = validationByField.containsKey("previousAttendanceDays"),
                supportingText = validationByField["previousAttendanceDays"]?.let { if (isHindi) it.messageHi else it.messageEn },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
            GlassTextField(
                value = tcNumber,
                onValueChange = { tcNumber = it.take(60) },
                label = if (isHindi) "पिछला TC नंबर" else "Previous TC Number",
                readOnly = !canEdit
            )
            GlassTextField(
                value = tcDate,
                onValueChange = { tcDate = it.take(24) },
                label = if (isHindi) "पिछली TC तिथि (YYYY-MM-DD / DD/MM/YYYY)" else "Previous TC Date (YYYY-MM-DD / DD/MM/YYYY)",
                readOnly = !canEdit,
                isError = validationByField.containsKey("tcDate"),
                supportingText = validationByField["tcDate"]?.let { if (isHindi) it.messageHi else it.messageEn }
            )
            GlassTextField(
                value = mediumOfInstruction,
                onValueChange = { mediumOfInstruction = it.take(60) },
                label = if (isHindi) "शिक्षण माध्यम (जैसे Hindi/English)" else "Medium of Instruction (Hindi/English)",
                readOnly = !canEdit
            )
            GlassTextField(
                value = streamName,
                onValueChange = { streamName = it.take(60) },
                label = if (isHindi) "स्ट्रीम (कक्षा 11–12 हेतु)" else "Stream (Arts/Science/Commerce, Class 11–12)",
                readOnly = !canEdit
            )

            if (canEdit) {
                GroupSaveButton(
                    label = if (isHindi) "पिछला शैक्षणिक विवरण सहेजें" else "Save Previous Academic Details",
                    testTag = "complete_info_save_previous_btn",
                    onClick = {
                        viewModel?.saveStudentInfoGroup(
                            studentDocId = stuDocKey,
                            schoolDocId = schoolDocId,
                            draftRecord = draftRecord,
                            group = StudentInfoGroup.PREVIOUS_ACADEMIC
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun BooleanSettingRow(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String? = null
) {
    val colors = AppTheme.colors
    Surface(
        shape = RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.md),
        color = colors.glassTintSubtle,
        border = BorderStroke(1.dp, colors.glassSubtleBorder),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.md))
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = colors.textPrimary,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            )
            Switch(
                checked = checked,
                onCheckedChange = if (enabled) onCheckedChange else null,
                enabled = enabled,
                modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier
            )
        }
    }
}

@Composable
private fun GroupSaveButton(
    label: String,
    testTag: String,
    onClick: () -> Unit
) {
    GlassButton(
        text = label,
        leadingIcon = Icons.Default.Save,
        variant = GlassButtonVariant.Primary,
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag(testTag)
    )
}
