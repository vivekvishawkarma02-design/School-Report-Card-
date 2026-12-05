package com.example.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.RectF
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.RotateLeft
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.domain.DocumentSignaturePrintRule
import com.example.domain.LeaveSubDateUtils
import com.example.domain.SchoolSignaturePrintConfig
import com.example.domain.SchoolSignatureVersion
import com.example.domain.SignatureBitmapCache
import com.example.domain.SignatureDocumentType
import com.example.domain.SignatureEngine
import com.example.domain.SignatureProcessedImageResult
import com.example.domain.SignatureSlot
import com.example.domain.TcSealPosition
import com.example.domain.TcSealSizePreset
import com.example.ui.designsystem.AdaptiveActionItem
import com.example.ui.designsystem.AdaptiveActionRow
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.CollapsibleGlassSection
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassScrollableTabStrip
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.designsystem.KeyNumberSummaryCard
import com.example.ui.designsystem.SectionHeader
import com.example.ui.theme.AppTheme
import kotlin.math.roundToInt

data class SignatureEditorTarget(
    val schoolDocId: String,
    val slot: SignatureSlot,
    val initialLabel: String,
    val teacherId: String = "",
    val teacherName: String = "",
    val existingVersion: SchoolSignatureVersion? = null
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SignaturesScreen(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel? = null,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val hi = uiState.phase10HindiLabels
    val colors = AppTheme.colors
    val canManage = uiState.canManageSignatures

    val availableSchools = remember(uiState.activeSchools, uiState.schools, uiState.activeSchool) {
        val list = uiState.activeSchools.ifEmpty { uiState.schools }
        if (list.isEmpty()) listOf(uiState.activeSchool) else list
    }
    var selectedSchoolDocId by remember(uiState.activeSchoolDocId) {
        mutableStateOf(
            uiState.activeSchoolDocId.ifBlank {
                availableSchools.firstOrNull()?.let { "school_${it.id}" } ?: "school_1"
            }
        )
    }
    val selectedSchool = remember(availableSchools, selectedSchoolDocId) {
        availableSchools.firstOrNull { "school_${it.id}" == selectedSchoolDocId }
            ?: availableSchools.first()
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var editorTarget by remember { mutableStateOf<SignatureEditorTarget?>(null) }
    var showAddCustomSlotDialog by remember { mutableStateOf(false) }
    var customSlotDraftLabel by remember { mutableStateOf("") }
    var confirmDeactivateTarget by remember { mutableStateOf<SchoolSignatureVersion?>(null) }

    val schoolSignaturesForSelected = remember(uiState.schoolSignatures, selectedSchoolDocId) {
        uiState.schoolSignatures
            .filter { it.schoolId == selectedSchoolDocId }
            .sortedWith(
                compareByDescending<SchoolSignatureVersion> { it.active }
                    .thenByDescending { it.effectiveFrom }
                    .thenByDescending { it.createdAtMs }
            )
    }
    val activeSignaturesForSelected = remember(schoolSignaturesForSelected) {
        schoolSignaturesForSelected.filter { it.active }
    }
    val printConfig = remember(uiState.schoolSignaturePrintConfigs, selectedSchoolDocId) {
        uiState.signaturePrintConfigForSchool(selectedSchoolDocId)
    }
    val teachersForSchool = remember(uiState.effectivePhase12Teachers, selectedSchoolDocId) {
        uiState.effectivePhase12Teachers
            .filter { it.active && (it.schoolIds.isEmpty() || selectedSchoolDocId in it.schoolIds) }
            .sortedBy { it.name.lowercase() }
    }
    val classTeacherSectionsByTeacherId = remember(uiState.classAssignments, selectedSchoolDocId) {
        uiState.classAssignments
            .filter { it.schoolId == selectedSchoolDocId && it.classTeacherId.isNotBlank() }
            .groupBy { it.classTeacherId }
            .mapValues { (_, list) -> list.joinToString(", ") { it.classSectionLabel } }
    }

    GlassBackdropCanvas(
        modifier = modifier
            .fillMaxSize()
            .testTag("phase_s1_signatures_screen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(
                title = if (hi) "हस्ताक्षर और स्कूल मुहर" else "Signatures & School Seal",
                subtitle = if (hi) {
                    "${selectedSchool.name} • एक बार अपलोड करें, हर दस्तावेज़ पर छापें"
                } else {
                    "${selectedSchool.name} • Upload once, print on every document"
                },
                navigationIcon = Icons.AutoMirrored.Filled.ArrowBack,
                onNavigationClick = onBack,
                navigationContentDescription = if (hi) "वापस" else "Back",
                applyStatusBarInsets = false,
                actions = {
                    GlassChip(
                        label = if (canManage) {
                            if (hi) "स्वामी (Owner)" else "Owner"
                        } else {
                            if (hi) "केवल प्रिंट" else "Print Only"
                        },
                        selected = canManage,
                        onClick = {}
                    )
                }
            )

            GlassScrollableTabStrip(
                selectedTabIndex = selectedTab,
                tabs = listOf(
                    (if (hi) "हस्ताक्षर व मुहर (${activeSignaturesForSelected.size})" else "Signatures & Seal (${activeSignaturesForSelected.size})") to "signatures_tab_slots",
                    (if (hi) "प्रिंट नियम (8)" else "Print Rules (8)") to "signatures_tab_rules"
                ),
                onSelectTab = { selectedTab = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .testTag("signatures_tab_strip")
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("signatures_content_list"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "permission_banner") {
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("signatures_admin_lock_banner"),
                        intensity = GlassIntensity.Subtle
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (canManage) Icons.Default.Verified else Icons.Default.Lock,
                                contentDescription = if (canManage) "Owner access" else "View only",
                                tint = if (canManage) colors.primaryAccent else colors.textSecondary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (canManage) {
                                        if (hi) "स्वामी (Owner) नियंत्रण सक्रिय" else "Owner Controls Active"
                                    } else {
                                        if (hi) "केवल स्कूल स्वामी (Owner) बदल सकते हैं" else "Read-Only: Owner Only"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = if (hi) {
                                        "केवल स्कूल स्वामी (OWNER) हस्ताक्षर या स्कूल मुहर जोड़, बदल या निष्क्रिय कर सकते हैं। पुराने जारी दस्तावेज़ (रसीद, प्रमाणपत्र) अपनी जारी तिथि वाले संस्करण का ही उपयोग करते हैं।"
                                    } else {
                                        "Only the school OWNER can add, replace, or deactivate signatures and seals. Reprinting an old receipt or certificate automatically uses the signature version that applied on its date."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                }

                if (availableSchools.size > 1) {
                    item(key = "school_selector") {
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("signatures_school_selector_card"),
                            intensity = GlassIntensity.Subtle
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = if (hi) "स्कूल शाखा चुनें (प्रत्येक स्कूल का अपना सेट है)" else "Select School Branch (Each school has its own set)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    availableSchools.forEach { school ->
                                        val docId = "school_${school.id}"
                                        val countForSchool = uiState.schoolSignatures.count {
                                            it.schoolId == docId && it.active
                                        }
                                        GlassChip(
                                            label = "${school.name} ($countForSchool)",
                                            selected = docId == selectedSchoolDocId,
                                            onClick = { selectedSchoolDocId = docId },
                                            modifier = Modifier.testTag("signatures_school_chip_${school.id}")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "summary_metrics") {
                    val activeSealCount = activeSignaturesForSelected.count { it.slot == SignatureSlot.SCHOOL_SEAL }
                    val activeSigCount = activeSignaturesForSelected.count { it.slot != SignatureSlot.SCHOOL_SEAL }
                    val historicalVersionsCount = schoolSignaturesForSelected.size
                    KeyNumberSummaryCard(
                        title = if (hi) "${selectedSchool.name} • हस्ताक्षर सारांश" else "${selectedSchool.name} • Signature Summary",
                        keyValue = "$activeSigCount + $activeSealCount",
                        keyLabel = if (hi) "सक्रिय हस्ताक्षर + मुहर" else "Active Signatures + Seal",
                        subtitle = if (hi) {
                            "कुल संस्करण (इतिहास सहित): $historicalVersionsCount • अधिकतम आकार: ≤ 80 KB PNG"
                        } else {
                            "Total versions kept for historical reprints: $historicalVersionsCount • Max size: ≤ 80 KB PNG"
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("signatures_summary_card")
                    )
                }

                if (selectedTab == 0) {
                    item(key = "core_slots_header") {
                        SectionHeader(
                            title = if (hi) "मुख्य हस्ताक्षर और स्कूल मुहर" else "Official Signatures & School Seal",
                            subtitle = if (hi) {
                                "कैमरा/गैलरी से अपलोड करें या उंगली से बनाएं। सफेद पृष्ठभूमि स्वतः पारदर्शी हो जाती है।"
                            } else {
                                "Upload from camera/gallery or draw with your finger. Auto background removal creates a transparent PNG."
                            }
                        )
                    }

                    val standardSlots = listOf(
                        SignatureSlot.PRINCIPAL,
                        SignatureSlot.SCHOOL_SEAL,
                        SignatureSlot.DIRECTOR_OWNER,
                        SignatureSlot.EXAM_INCHARGE,
                        SignatureSlot.FEE_CLERK
                    )

                    items(standardSlots, key = { "std_slot_${it.name}" }) { slot ->
                        val activeVer = SignatureEngine.resolveVersionForDate(
                            allVersions = schoolSignaturesForSelected,
                            schoolId = selectedSchoolDocId,
                            slot = slot,
                            documentDateIso = LeaveSubDateUtils.todayIso()
                        )
                        val versionCount = schoolSignaturesForSelected.count { it.slot == slot }
                        SignatureSlotCard(
                            slot = slot,
                            title = if (hi) slot.labelHi else slot.labelEn,
                            subtitle = if (hi) slot.labelEn else slot.labelHi,
                            activeVersion = activeVer,
                            totalVersionsCount = versionCount,
                            canManage = canManage,
                            isHindi = hi,
                            testTagPrefix = "sig_slot_${slot.name.lowercase()}",
                            onUploadOrReplace = {
                                editorTarget = SignatureEditorTarget(
                                    schoolDocId = selectedSchoolDocId,
                                    slot = slot,
                                    initialLabel = activeVer?.label?.ifBlank { slot.labelEn }
                                        ?: slot.labelEn,
                                    existingVersion = activeVer
                                )
                            },
                            onDeactivate = { ver -> confirmDeactivateTarget = ver }
                        )
                    }

                    item(key = "class_teachers_section") {
                        CollapsibleGlassSection(
                            title = if (hi) {
                                "कक्षा शिक्षक हस्ताक्षर (${teachersForSchool.size} शिक्षक)"
                            } else {
                                "Class Teacher Signatures (${teachersForSchool.size} Teachers)"
                            },
                            subtitle = if (hi) {
                                "प्रत्येक शिक्षक प्रोफ़ाइल से जुड़ा एक हस्ताक्षर (रिपोर्ट कार्ड और टीसी के लिए)"
                            } else {
                                "Linked to each teacher profile by teacherId (printed on Report Cards & optional on TC)"
                            },
                            initiallyExpanded = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("signatures_class_teachers_section")
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (teachersForSchool.isEmpty()) {
                                    Text(
                                        text = if (hi) {
                                            "इस स्कूल में अभी कोई शिक्षक प्रोफ़ाइल नहीं है। आप एक सामान्य कक्षा शिक्षक हस्ताक्षर भी अपलोड कर सकते हैं।"
                                        } else {
                                            "No teacher profiles found for this school yet. You can still upload a fallback Class Teacher signature below."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                }

                                val genericTeacherVer = SignatureEngine.resolveVersionForDate(
                                    allVersions = schoolSignaturesForSelected,
                                    schoolId = selectedSchoolDocId,
                                    slot = SignatureSlot.CLASS_TEACHER,
                                    documentDateIso = LeaveSubDateUtils.todayIso(),
                                    teacherId = ""
                                )
                                SignatureSlotCard(
                                    slot = SignatureSlot.CLASS_TEACHER,
                                    title = if (hi) "सामान्य कक्षा शिक्षक (डिफ़ॉल्ट)" else "Default Class Teacher (Fallback)",
                                    subtitle = if (hi) "जब किसी कक्षा का विशिष्ट शिक्षक निर्धारित न हो" else "Used when a class has no assigned teacher signature",
                                    activeVersion = genericTeacherVer,
                                    totalVersionsCount = schoolSignaturesForSelected.count {
                                        it.slot == SignatureSlot.CLASS_TEACHER && it.teacherId.isBlank()
                                    },
                                    canManage = canManage,
                                    isHindi = hi,
                                    testTagPrefix = "sig_slot_class_teacher_default",
                                    onUploadOrReplace = {
                                        editorTarget = SignatureEditorTarget(
                                            schoolDocId = selectedSchoolDocId,
                                            slot = SignatureSlot.CLASS_TEACHER,
                                            initialLabel = SignatureSlot.CLASS_TEACHER.labelEn,
                                            teacherId = "",
                                            existingVersion = genericTeacherVer
                                        )
                                    },
                                    onDeactivate = { ver -> confirmDeactivateTarget = ver }
                                )

                                teachersForSchool.forEach { teacher ->
                                    val tId = teacher.id
                                    val activeTeacherVer = SignatureEngine.resolveVersionForDate(
                                        allVersions = schoolSignaturesForSelected,
                                        schoolId = selectedSchoolDocId,
                                        slot = SignatureSlot.CLASS_TEACHER,
                                        documentDateIso = LeaveSubDateUtils.todayIso(),
                                        teacherId = tId
                                    )
                                    val assignedClasses = listOfNotNull(
                                        classTeacherSectionsByTeacherId[tId]?.takeIf { it.isNotBlank() },
                                        teacher.subjects.takeIf { it.isNotEmpty() }?.take(2)?.joinToString(", ")
                                    ).joinToString(" • ")

                                    SignatureSlotCard(
                                        slot = SignatureSlot.CLASS_TEACHER,
                                        title = "${teacher.name} (Class Teacher)",
                                        subtitle = assignedClasses.ifBlank { "ID: $tId" },
                                        activeVersion = activeTeacherVer,
                                        totalVersionsCount = schoolSignaturesForSelected.count {
                                            it.slot == SignatureSlot.CLASS_TEACHER && it.teacherId == tId
                                        },
                                        canManage = canManage,
                                        isHindi = hi,
                                        testTagPrefix = "sig_slot_teacher_${teacher.id}",
                                        onUploadOrReplace = {
                                            editorTarget = SignatureEditorTarget(
                                                schoolDocId = selectedSchoolDocId,
                                                slot = SignatureSlot.CLASS_TEACHER,
                                                initialLabel = "Class Teacher (${teacher.name})",
                                                teacherId = tId,
                                                teacherName = teacher.name,
                                                existingVersion = activeTeacherVer
                                            )
                                        },
                                        onDeactivate = { ver -> confirmDeactivateTarget = ver }
                                    )
                                }
                            }
                        }
                    }

                    item(key = "custom_slots_section") {
                        val customLabels = remember(schoolSignaturesForSelected) {
                            schoolSignaturesForSelected
                                .filter { it.slot == SignatureSlot.CUSTOM }
                                .map { it.label.ifBlank { "Custom" } }
                                .distinct()
                        }
                        CollapsibleGlassSection(
                            title = if (hi) {
                                "कस्टम हस्ताक्षर स्लॉट (${customLabels.size})"
                            } else {
                                "Custom Signature Slots (${customLabels.size})"
                            },
                            subtitle = if (hi) {
                                "स्वामी द्वारा परिभाषित पद (जैसे 'Accountant', 'Hostel Warden')"
                            } else {
                                "Owner-defined signature roles (for example, 'Accountant', 'Coordinator')"
                            },
                            initiallyExpanded = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("signatures_custom_slots_section")
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (customLabels.isEmpty()) {
                                    Text(
                                        text = if (hi) {
                                            "अभी कोई कस्टम हस्ताक्षर स्लॉट नहीं जोड़ा गया है (उदाहरण: 'Accountant')।"
                                        } else {
                                            "No custom signature slot added yet (for example, 'Accountant')."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                }

                                customLabels.forEachIndexed { idx, customLabel ->
                                    val activeCustomVer = SignatureEngine.resolveVersionForDate(
                                        allVersions = schoolSignaturesForSelected,
                                        schoolId = selectedSchoolDocId,
                                        slot = SignatureSlot.CUSTOM,
                                        documentDateIso = LeaveSubDateUtils.todayIso(),
                                        customLabel = customLabel
                                    )
                                    SignatureSlotCard(
                                        slot = SignatureSlot.CUSTOM,
                                        title = customLabel,
                                        subtitle = if (hi) "कस्टम हस्ताक्षर स्लॉट" else "Custom Signature Slot",
                                        activeVersion = activeCustomVer,
                                        totalVersionsCount = schoolSignaturesForSelected.count {
                                            it.slot == SignatureSlot.CUSTOM && it.label.equals(customLabel, ignoreCase = true)
                                        },
                                        canManage = canManage,
                                        isHindi = hi,
                                        testTagPrefix = "sig_slot_custom_$idx",
                                        onUploadOrReplace = {
                                            editorTarget = SignatureEditorTarget(
                                                schoolDocId = selectedSchoolDocId,
                                                slot = SignatureSlot.CUSTOM,
                                                initialLabel = customLabel,
                                                existingVersion = activeCustomVer
                                            )
                                        },
                                        onDeactivate = { ver -> confirmDeactivateTarget = ver }
                                    )
                                }

                                if (canManage) {
                                    GlassButton(
                                        text = if (hi) "+ नया कस्टम स्लॉट जोड़ें (जैसे Accountant)" else "+ Add Custom Slot (e.g. Accountant)",
                                        onClick = {
                                            customSlotDraftLabel = "Accountant"
                                            showAddCustomSlotDialog = true
                                        },
                                        variant = GlassButtonVariant.Secondary,
                                        leadingIcon = Icons.Default.Add,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("signatures_add_custom_slot_button")
                                    )
                                }
                            }
                        }
                    }
                } else {
                    item(key = "print_rules_header") {
                        SectionHeader(
                            title = if (hi) "दस्तावेज़ प्रिंट नियम (${selectedSchool.name})" else "Document Print Rules (${selectedSchool.name})",
                            subtitle = if (hi) {
                                "चुनें कि किस दस्तावेज़ पर कौन-से हस्ताक्षर और मुहर छपेंगे। खाली स्लॉट पर नाम के साथ खाली लाइन छपेगी।"
                            } else {
                                "Configure which signature slots and school seal print on each document type. If a configured slot has no uploaded image, a clean blank labelled line is printed for hand signing."
                            }
                        )
                    }

                    items(SignatureDocumentType.entries, key = { "rule_${it.name}" }) { docType ->
                        val rule = printConfig.ruleFor(docType)
                        DocumentPrintRuleCard(
                            docType = docType,
                            rule = rule,
                            canManage = canManage,
                            isHindi = hi,
                            onUpdateRule = { updatedRule ->
                                viewModel?.updateSingleDocumentSignaturePrintRule(
                                    schoolDocId = selectedSchoolDocId,
                                    updatedRule = updatedRule
                                )
                            }
                        )
                    }

                    if (canManage) {
                        item(key = "reset_default_rules") {
                            GlassButton(
                                text = if (hi) "डिफ़ॉल्ट प्रिंट नियम पुनर्स्थापित करें" else "Reset Print Rules to Sensible Defaults",
                                onClick = {
                                    viewModel?.saveSchoolSignaturePrintRules(
                                        SchoolSignaturePrintConfig(schoolId = selectedSchoolDocId)
                                    )
                                },
                                variant = GlassButtonVariant.Secondary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("signatures_reset_default_rules_button")
                            )
                        }
                    }
                }

                item(key = "bottom_spacer") {
                    Spacer(modifier = Modifier.height(32.dp))
                }
            }
        }
    }

    if (showAddCustomSlotDialog) {
        GlassDialog(
            onDismissRequest = { showAddCustomSlotDialog = false },
            title = if (hi) "कस्टम हस्ताक्षर स्लॉट जोड़ें" else "Add Custom Signature Slot",
            confirmLabel = if (hi) "हस्ताक्षर अपलोड करें" else "Continue to Upload",
            onConfirm = {
                val cleanLabel = customSlotDraftLabel.trim().ifBlank { "Accountant" }
                showAddCustomSlotDialog = false
                editorTarget = SignatureEditorTarget(
                    schoolDocId = selectedSchoolDocId,
                    slot = SignatureSlot.CUSTOM,
                    initialLabel = cleanLabel
                )
            },
            dismissLabel = if (hi) "रद्द करें" else "Cancel",
            onDismiss = { showAddCustomSlotDialog = false },
            confirmTestTag = "custom_slot_dialog_continue_button"
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (hi) {
                        "पद का नाम दर्ज करें जो दस्तावेज़ पर हस्ताक्षर लाइन के नीचे छपेगा (जैसे Accountant, Bursar, Coordinator):"
                    } else {
                        "Enter the role label to print below the signature line (for example: Accountant, Bursar, Hostel Warden):"
                    },
                    style = MaterialTheme.typography.bodySmall
                )
                GlassTextField(
                    value = customSlotDraftLabel,
                    onValueChange = { customSlotDraftLabel = it.take(60) },
                    label = if (hi) "कस्टम पद नाम" else "Custom Role Label",
                    placeholder = "Accountant",
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_slot_label_input")
                )
            }
        }
    }

    confirmDeactivateTarget?.let { targetVer ->
        GlassDialog(
            onDismissRequest = { confirmDeactivateTarget = null },
            title = if (hi) "हस्ताक्षर निष्क्रिय करें?" else "Deactivate Signature Version?",
            confirmLabel = if (hi) "निष्क्रिय करें" else "Deactivate",
            onConfirm = {
                viewModel?.deactivateSchoolSignature(version = targetVer)
                confirmDeactivateTarget = null
            },
            dismissLabel = if (hi) "रद्द करें" else "Cancel",
            onDismiss = { confirmDeactivateTarget = null },
            isDestructiveConfirm = true,
            confirmTestTag = "confirm_deactivate_signature_button"
        ) {
            Text(
                text = if (hi) {
                    "यह संस्करण नए दस्तावेज़ों पर नहीं छपेगा (जब तक नया अपलोड न किया जाए, खाली लाइन छपेगी)। पुराने इतिहास के लिए यह रिकॉर्ड सुरक्षित रहेगा।"
                } else {
                    "This version will stop printing on new documents (a blank labelled line will print instead until a new version is uploaded). The version record remains archived in history."
                },
                style = MaterialTheme.typography.bodySmall
            )
        }
    }

    editorTarget?.let { target ->
        SignatureUploadAndDrawDialog(
            target = target,
            schoolName = selectedSchool.name,
            isHindi = hi,
            onDismiss = { editorTarget = null },
            onSaveProcessed = { label, effectiveFrom, processed ->
                viewModel?.uploadOrReplaceSchoolSignature(
                    schoolDocId = target.schoolDocId,
                    slot = target.slot,
                    customLabel = label,
                    teacherId = target.teacherId,
                    imageBase64 = processed.base64,
                    widthPx = processed.widthPx,
                    heightPx = processed.heightPx,
                    effectiveFromIso = effectiveFrom,
                    onResult = { ok, _ ->
                        if (ok) editorTarget = null
                    }
                )
                if (viewModel == null) {
                    editorTarget = null
                }
            }
        )
    }
}

@Composable
private fun SignatureSlotCard(
    slot: SignatureSlot,
    title: String,
    subtitle: String,
    activeVersion: SchoolSignatureVersion?,
    totalVersionsCount: Int,
    canManage: Boolean,
    isHindi: Boolean,
    testTagPrefix: String,
    onUploadOrReplace: () -> Unit,
    onDeactivate: (SchoolSignatureVersion) -> Unit
) {
    val colors = AppTheme.colors
    val decodedBitmap = remember(activeVersion?.id, activeVersion?.imageBase64) {
        activeVersion?.let { SignatureBitmapCache.getOrDecode(it.id, it.imageBase64) }
    }

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("${testTagPrefix}_card"),
        intensity = GlassIntensity.Regular
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CheckerboardPreviewBox(
                    bitmap = decodedBitmap,
                    isSeal = slot.isSeal,
                    modifier = Modifier
                        .size(
                            width = if (slot.isSeal) 76.dp else 112.dp,
                            height = 68.dp
                        )
                        .testTag("${testTagPrefix}_thumbnail")
                )

                Column(modifier = Modifier.weight(1f)) {
                    AdaptiveTitleText(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    if (activeVersion != null) {
                        Text(
                            text = if (isHindi) {
                                "सक्रिय • प्रभावी: ${activeVersion.effectiveFrom} • ${activeVersion.widthPx}×${activeVersion.heightPx} px (v$totalVersionsCount)"
                            } else {
                                "Active • Effective: ${activeVersion.effectiveFrom} • ${activeVersion.widthPx}×${activeVersion.heightPx} px (v$totalVersionsCount)"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.primaryAccent,
                            fontWeight = FontWeight.SemiBold
                        )
                    } else {
                        Text(
                            text = if (isHindi) {
                                "खाली स्लॉट — दस्तावेज़ पर हाथ से हस्ताक्षर के लिए खाली लाइन छपेगी"
                            } else {
                                "Empty slot — prints a clean blank labelled line for hand signing"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                    }
                }
            }

            if (canManage) {
                val actions = buildList {
                    add(
                        AdaptiveActionItem(
                            id = "upload",
                            label = if (activeVersion == null) {
                                if (isHindi) "अपलोड / बनाएं" else "Upload / Draw"
                            } else {
                                if (isHindi) "बदलें (नया संस्करण)" else "Replace (New Version)"
                            },
                            icon = if (activeVersion == null) Icons.Default.Upload else Icons.Default.Edit,
                            testTag = "${testTagPrefix}_upload_button",
                            variant = if (activeVersion == null) GlassButtonVariant.Primary else GlassButtonVariant.Secondary,
                            onClick = onUploadOrReplace
                        )
                    )
                    if (activeVersion != null) {
                        add(
                            AdaptiveActionItem(
                                id = "deactivate",
                                label = if (isHindi) "निष्क्रिय करें" else "Deactivate",
                                icon = Icons.Default.DeleteOutline,
                                testTag = "${testTagPrefix}_deactivate_button",
                                variant = GlassButtonVariant.Secondary,
                                isDestructive = true,
                                onClick = { onDeactivate(activeVersion) }
                            )
                        )
                    }
                }
                AdaptiveActionRow(
                    actions = actions,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
fun CheckerboardPreviewBox(
    bitmap: Bitmap?,
    isSeal: Boolean,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 10.dp
) {
    val colors = AppTheme.colors
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .border(1.dp, colors.solidBorder, RoundedCornerShape(cornerRadius)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cellSize = 8.dp.toPx()
            val cols = (size.width / cellSize).toInt() + 1
            val rows = (size.height / cellSize).toInt() + 1
            val lightSquare = Color(0xFFF4F6F9)
            val darkSquare = Color(0xFFDCE2EC)
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    val isEven = (r + c) % 2 == 0
                    drawRect(
                        color = if (isEven) lightSquare else darkSquare,
                        topLeft = Offset(c * cellSize, r * cellSize),
                        size = Size(cellSize, cellSize)
                    )
                }
            }
        }

        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = if (isSeal) "School seal preview" else "Signature preview",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(6.dp)
            )
        } else {
            Text(
                text = if (isSeal) "No Seal" else "Empty",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF5A6578),
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DocumentPrintRuleCard(
    docType: SignatureDocumentType,
    rule: DocumentSignaturePrintRule,
    canManage: Boolean,
    isHindi: Boolean,
    onUpdateRule: (DocumentSignaturePrintRule) -> Unit
) {
    val colors = AppTheme.colors
    val tagPrefix = "print_rule_${docType.name.lowercase()}"

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("${tagPrefix}_card"),
        intensity = GlassIntensity.Regular
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    AdaptiveTitleText(
                        text = if (isHindi) docType.titleHi else docType.titleEn,
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = if (isHindi) docType.titleEn else docType.titleHi,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                Switch(
                    checked = rule.enabledByDefault,
                    onCheckedChange = { enabled ->
                        if (canManage) {
                            onUpdateRule(rule.copy(enabledByDefault = enabled))
                        }
                    },
                    enabled = canManage,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("${tagPrefix}_default_switch")
                )
            }

            Text(
                text = if (isHindi) "छपने वाले स्लॉट चुनें:" else "Slots printed on this document:",
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary
            )

            val selectableSlots = listOf(
                SignatureSlot.PRINCIPAL,
                SignatureSlot.DIRECTOR_OWNER,
                SignatureSlot.EXAM_INCHARGE,
                SignatureSlot.FEE_CLERK,
                SignatureSlot.CLASS_TEACHER,
                SignatureSlot.SCHOOL_SEAL,
                SignatureSlot.CUSTOM
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                selectableSlots.forEach { slot ->
                    val isSelected = slot in rule.slots
                    GlassChip(
                        label = if (isHindi) slot.labelHi else slot.labelEn,
                        selected = isSelected,
                        onClick = {
                            if (canManage) {
                                val nextSlots = if (isSelected) {
                                    rule.slots - slot
                                } else {
                                    rule.slots + slot
                                }
                                onUpdateRule(rule.copy(slots = nextSlots))
                            }
                        },
                        leadingIcon = if (isSelected) Icons.Default.Check else null,
                        modifier = Modifier.testTag("${tagPrefix}_slot_${slot.name.lowercase()}")
                    )
                }
            }

            if (docType == SignatureDocumentType.TRANSFER_CERTIFICATE) {
                HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.6f))
                Text(
                    text = if (isHindi) {
                        "स्थानांतरण प्रमाणपत्र (TC) विशेष मुहर व कक्षा शिक्षक सेटिंग्स"
                    } else {
                        "Transfer Certificate (TC) Seal Placement & Class Teacher Options"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.primaryAccent
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (isHindi) "TC पर कक्षा शिक्षक हस्ताक्षर शामिल करें" else "Include Class Teacher signature on TC",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = rule.tcIncludeClassTeacher || SignatureSlot.CLASS_TEACHER in rule.slots,
                        onCheckedChange = { includeCt ->
                            if (canManage) {
                                val updatedSlots = if (includeCt) {
                                    (listOf(SignatureSlot.CLASS_TEACHER) + rule.slots).distinct()
                                } else {
                                    rule.slots - SignatureSlot.CLASS_TEACHER
                                }
                                onUpdateRule(
                                    rule.copy(
                                        tcIncludeClassTeacher = includeCt,
                                        slots = updatedSlots
                                    )
                                )
                            }
                        },
                        enabled = canManage,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("tc_include_class_teacher_switch")
                    )
                }

                Text(
                    text = if (isHindi) "प्रधानाचार्य हस्ताक्षर के पास स्कूल मुहर की स्थिति:" else "School Seal Position (beside Principal signature):",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TcSealPosition.entries.forEach { pos ->
                        GlassChip(
                            label = if (isHindi) pos.labelHi else pos.labelEn,
                            selected = rule.tcSealPosition == pos,
                            onClick = {
                                if (canManage) {
                                    onUpdateRule(rule.copy(tcSealPosition = pos))
                                }
                            },
                            modifier = Modifier.testTag("tc_seal_pos_${pos.name.lowercase()}")
                        )
                    }
                }

                Text(
                    text = if (isHindi) "TC पर स्कूल मुहर का आकार:" else "School Seal Size on TC:",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TcSealSizePreset.entries.forEach { sizePreset ->
                        GlassChip(
                            label = if (isHindi) sizePreset.labelHi else sizePreset.labelEn,
                            selected = rule.tcSealSize == sizePreset,
                            onClick = {
                                if (canManage) {
                                    onUpdateRule(rule.copy(tcSealSize = sizePreset))
                                }
                            },
                            modifier = Modifier.testTag("tc_seal_size_${sizePreset.name.lowercase()}")
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SignatureUploadAndDrawDialog(
    target: SignatureEditorTarget,
    schoolName: String,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onSaveProcessed: (label: String, effectiveFromIso: String, processed: SignatureProcessedImageResult.Success) -> Unit
) {
    val context = LocalContext.current
    val colors = AppTheme.colors
    val isSeal = target.slot.isSeal

    var inputMode by remember { mutableIntStateOf(0) }
    var customLabel by remember(target) { mutableStateOf(target.initialLabel) }
    var effectiveFromIso by remember { mutableStateOf(LeaveSubDateUtils.todayIso()) }

    var rawUploadedBitmap by remember(target) {
        mutableStateOf(
            target.existingVersion?.let {
                SignatureBitmapCache.getOrDecode(it.id, it.imageBase64)
            }
        )
    }

    var rotationDegrees by remember { mutableIntStateOf(0) }
    var cropHorizontalPct by remember { mutableFloatStateOf(0f) }
    var cropVerticalPct by remember { mutableFloatStateOf(0f) }

    var autoRemoveWhiteBg by remember { mutableStateOf(true) }
    var bgRemoveStrength by remember { mutableFloatStateOf(0.55f) }
    var keepColors by remember(isSeal) { mutableStateOf(isSeal) }

    val drawnStrokes = remember { mutableStateListOf<List<Pair<Float, Float>>>() }
    val activeStroke = remember { mutableStateListOf<Pair<Float, Float>>() }
    var canvasWidthPx by remember { mutableIntStateOf(600) }
    var canvasHeightPx by remember { mutableIntStateOf(240) }
    var strokeCreationCounter by remember { mutableIntStateOf(0) }

    var localError by remember { mutableStateOf<String?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            }.onSuccess { bmp ->
                if (bmp != null) {
                    rawUploadedBitmap = bmp
                    rotationDegrees = 0
                    cropHorizontalPct = 0f
                    cropVerticalPct = 0f
                    inputMode = 0
                    localError = null
                } else {
                    localError = "Could not decode the selected image."
                }
            }.onFailure { e ->
                localError = e.message ?: "Failed to read image."
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bmp ->
        if (bmp != null) {
            rawUploadedBitmap = bmp
            rotationDegrees = 0
            cropHorizontalPct = 0f
            cropVerticalPct = 0f
            inputMode = 0
            localError = null
        }
    }

    val sourceBitmapForProcessing: Bitmap? = remember(
        inputMode,
        rawUploadedBitmap,
        strokeCreationCounter,
        canvasWidthPx,
        canvasHeightPx,
        isSeal
    ) {
        if (inputMode == 1) {
            if (drawnStrokes.isEmpty()) {
                null
            } else {
                val cw = canvasWidthPx.coerceAtLeast(100).toFloat()
                val ch = canvasHeightPx.coerceAtLeast(80).toFloat()
                val normalized = drawnStrokes.map { stroke ->
                    stroke.map { (x, y) -> (x / cw).coerceIn(0f, 1f) to (y / ch).coerceIn(0f, 1f) }
                }
                SignatureEngine.renderStrokesToBitmap(
                    strokes = normalized,
                    isSeal = isSeal
                )
            }
        } else {
            rawUploadedBitmap
        }
    }

    val processedOutcome: SignatureProcessedImageResult? = remember(
        sourceBitmapForProcessing,
        inputMode,
        rotationDegrees,
        cropHorizontalPct,
        cropVerticalPct,
        autoRemoveWhiteBg,
        bgRemoveStrength,
        keepColors,
        isSeal
    ) {
        val src = sourceBitmapForProcessing ?: return@remember null
        if (inputMode == 1) {
            SignatureEngine.processAndEncodeSignaturePng(
                source = src,
                isSeal = isSeal,
                autoRemoveWhiteBg = false,
                bgRemovalStrength = 0f,
                keepColors = true
            )
        } else {
            val cropped = SignatureEngine.cropAndRotateBitmap(
                source = src,
                cropRectNormalized = RectF(
                    cropHorizontalPct,
                    cropVerticalPct,
                    1f - cropHorizontalPct,
                    1f - cropVerticalPct
                ),
                rotationDegrees = rotationDegrees
            )
            SignatureEngine.processAndEncodeSignaturePng(
                source = cropped,
                isSeal = isSeal,
                autoRemoveWhiteBg = autoRemoveWhiteBg,
                bgRemovalStrength = bgRemoveStrength,
                keepColors = keepColors
            )
        }
    }

    val processedSuccess = processedOutcome as? SignatureProcessedImageResult.Success
    val processedError = (processedOutcome as? SignatureProcessedImageResult.Error)?.let {
        if (isHindi) it.messageHi else it.messageEn
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = if (isHindi) {
            "${target.slot.labelHi} • अपलोड / बनाएं"
        } else {
            "${target.slot.labelEn} • Upload or Draw"
        },
        confirmLabel = if (isHindi) "हस्ताक्षर सहेजें" else "Save Signature",
        onConfirm = {
            val result = processedSuccess
            if (result == null) {
                localError = processedError ?: "Please upload an image or draw a signature first."
                return@GlassDialog
            }
            onSaveProcessed(
                customLabel.trim().ifBlank { target.slot.labelEn },
                effectiveFromIso.trim().ifBlank { LeaveSubDateUtils.todayIso() },
                result
            )
        },
        confirmEnabled = processedSuccess != null,
        dismissLabel = if (isHindi) "रद्द करें" else "Cancel",
        onDismiss = onDismiss,
        confirmTestTag = "sig_dialog_save_button",
        dismissTestTag = "sig_dialog_cancel_button"
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GlassChip(
                    label = if (isHindi) "गैलरी / कैमरा अपलोड" else "Camera or Gallery",
                    selected = inputMode == 0,
                    leadingIcon = Icons.Default.Image,
                    onClick = { inputMode = 0 },
                    modifier = Modifier.testTag("sig_dialog_mode_upload_chip")
                )
                GlassChip(
                    label = if (isHindi) "उंगली से बनाएं" else "Draw with Finger",
                    selected = inputMode == 1,
                    leadingIcon = Icons.Default.Draw,
                    onClick = { inputMode = 1 },
                    modifier = Modifier.testTag("sig_dialog_mode_draw_chip")
                )
            }

            if (target.slot == SignatureSlot.CUSTOM || target.slot == SignatureSlot.CLASS_TEACHER) {
                GlassTextField(
                    value = customLabel,
                    onValueChange = { customLabel = it.take(60) },
                    label = if (isHindi) "दस्तावेज़ पर छपने वाला पद नाम" else "Printed Label Below Signature",
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sig_dialog_label_input")
                )
            }

            GlassTextField(
                value = effectiveFromIso,
                onValueChange = { effectiveFromIso = it.take(10) },
                label = if (isHindi) "प्रभावी तिथि (YYYY-MM-DD)" else "Effective From Date (YYYY-MM-DD)",
                placeholder = LeaveSubDateUtils.todayIso(),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sig_dialog_effective_from_input")
            )

            if (inputMode == 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GlassButton(
                        text = if (isHindi) "गैलरी चुनें" else "Gallery",
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        variant = GlassButtonVariant.Secondary,
                        leadingIcon = Icons.Default.Image,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("sig_dialog_pick_gallery_button")
                    )
                    GlassButton(
                        text = if (isHindi) "कैमरा" else "Camera",
                        onClick = { cameraLauncher.launch(null) },
                        variant = GlassButtonVariant.Secondary,
                        leadingIcon = Icons.Default.CameraAlt,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("sig_dialog_take_photo_button")
                    )
                }

                if (rawUploadedBitmap != null) {
                    GlassSurface(
                        shape = RoundedCornerShape(12.dp),
                        intensity = GlassIntensity.Subtle,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isHindi) "घुमाएँ और क्रॉप करें" else "Crop & Rotate",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    GlassChip(
                                        label = "↺ -90°",
                                        selected = false,
                                        leadingIcon = Icons.Default.RotateLeft,
                                        onClick = { rotationDegrees = (rotationDegrees - 90) % 360 },
                                        modifier = Modifier.testTag("sig_dialog_rotate_left_button")
                                    )
                                    GlassChip(
                                        label = "↻ +90°",
                                        selected = false,
                                        leadingIcon = Icons.Default.RotateRight,
                                        onClick = { rotationDegrees = (rotationDegrees + 90) % 360 },
                                        modifier = Modifier.testTag("sig_dialog_rotate_right_button")
                                    )
                                }
                            }

                            Text(
                                text = if (isHindi) {
                                    "किनारे का मार्जिन ट्रिम करें: ${(cropHorizontalPct * 100).roundToInt()}%"
                                } else {
                                    "Trim Side Edges: ${(cropHorizontalPct * 100).roundToInt()}%"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary
                            )
                            Slider(
                                value = cropHorizontalPct,
                                onValueChange = {
                                    cropHorizontalPct = it.coerceIn(0f, 0.35f)
                                    cropVerticalPct = (it * 0.7f).coerceIn(0f, 0.30f)
                                },
                                valueRange = 0f..0.35f,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("sig_dialog_crop_slider")
                            )
                        }
                    }

                    GlassSurface(
                        shape = RoundedCornerShape(12.dp),
                        intensity = GlassIntensity.Subtle,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(
                                        text = if (isHindi) "सफेद पृष्ठभूमि स्वतः हटाएं" else "Auto remove white background",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = if (isHindi) "कागज़ की पृष्ठभूमि को पारदर्शी बनाता है" else "Makes paper background transparent over documents",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                }
                                Switch(
                                    checked = autoRemoveWhiteBg,
                                    onCheckedChange = { autoRemoveWhiteBg = it },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("sig_dialog_remove_bg_switch")
                                )
                            }

                            if (autoRemoveWhiteBg) {
                                Text(
                                    text = if (isHindi) {
                                        "पृष्ठभूमि हटाने की शक्ति (Strength): ${(bgRemoveStrength * 100).roundToInt()}%"
                                    } else {
                                        "Background Removal Strength: ${(bgRemoveStrength * 100).roundToInt()}%"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                                Slider(
                                    value = bgRemoveStrength,
                                    onValueChange = { bgRemoveStrength = it },
                                    valueRange = 0.05f..0.95f,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("sig_dialog_strength_slider")
                                )
                            }

                            if (isSeal) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(
                                            text = if (isHindi) "मुहर के रंग बनाए रखें (Keep colours)" else "Keep colours (do not turn black & white)",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = if (isHindi) "नीली/बैंगनी स्याही वाली स्कूल मुहर के लिए" else "Preserves blue/violet/red stamp ink colour",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary
                                        )
                                    }
                                    Switch(
                                        checked = keepColors,
                                        onCheckedChange = { keepColors = it },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("sig_dialog_keep_colors_switch")
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isHindi) "नीचे खाली कैनवास पर उंगली से हस्ताक्षर करें:" else "Draw your signature with your finger below:",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textSecondary
                        )
                        GlassChip(
                            label = if (isHindi) "साफ़ करें" else "Clear Canvas",
                            selected = false,
                            leadingIcon = Icons.Default.Clear,
                            onClick = {
                                drawnStrokes.clear()
                                activeStroke.clear()
                                strokeCreationCounter++
                            },
                            modifier = Modifier.testTag("sig_dialog_clear_canvas_button")
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (isSeal) 190.dp else 140.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White)
                            .border(1.5.dp, colors.primaryAccent.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                            .testTag("sig_dialog_drawing_canvas")
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { offset ->
                                        activeStroke.clear()
                                        activeStroke.add(offset.x to offset.y)
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        activeStroke.add(change.position.x to change.position.y)
                                    },
                                    onDragEnd = {
                                        if (activeStroke.isNotEmpty()) {
                                            drawnStrokes.add(activeStroke.toList())
                                            activeStroke.clear()
                                            strokeCreationCounter++
                                        }
                                    },
                                    onDragCancel = {
                                        activeStroke.clear()
                                    }
                                )
                            }
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            canvasWidthPx = size.width.roundToInt().coerceAtLeast(100)
                            canvasHeightPx = size.height.roundToInt().coerceAtLeast(80)

                            val guideY = size.height * 0.78f
                            drawLine(
                                color = Color(0xFFD0D7E2),
                                start = Offset(20f, guideY),
                                end = Offset(size.width - 20f, guideY),
                                strokeWidth = 2f
                            )

                            val allStrokes = drawnStrokes + if (activeStroke.isNotEmpty()) listOf(activeStroke.toList()) else emptyList()
                            allStrokes.forEach { stroke ->
                                if (stroke.size == 1) {
                                    val pt = stroke.first()
                                    drawCircle(
                                        color = Color(0xFF0F2547),
                                        radius = 3.5f,
                                        center = Offset(pt.first, pt.second)
                                    )
                                } else if (stroke.size > 1) {
                                    val path = Path().apply {
                                        moveTo(stroke.first().first, stroke.first().second)
                                        for (i in 1 until stroke.size) {
                                            lineTo(stroke[i].first, stroke[i].second)
                                        }
                                    }
                                    drawPath(
                                        path = path,
                                        color = Color(0xFF0F2547),
                                        style = Stroke(
                                            width = 5.5f,
                                            cap = StrokeCap.Round,
                                            join = StrokeJoin.Round
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (isHindi) "पारदर्शिता पूर्वावलोकन (चेकरबोर्ड पर)" else "Transparency Preview (over checkerboard)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                CheckerboardPreviewBox(
                    bitmap = processedSuccess?.bitmap,
                    isSeal = isSeal,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (isSeal) 130.dp else 100.dp)
                        .testTag("sig_dialog_checkerboard_preview")
                )

                if (processedSuccess != null) {
                    val kb = processedSuccess.pngBytes.size / 1024.0
                    val maxDimText = if (isSeal) "≤ 500×500 px" else "≤ 600×240 px"
                    Text(
                        text = String.format(
                            java.util.Locale.US,
                            "PNG Output: %d×%d px (%s) • %.1f KB / 80.0 KB max",
                            processedSuccess.widthPx,
                            processedSuccess.heightPx,
                            maxDimText,
                            kb
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.primaryAccent,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.testTag("sig_dialog_output_stats")
                    )
                }
            }

            SampleDocumentSignaturePreview(
                schoolName = schoolName,
                roleLabel = customLabel.ifBlank { target.slot.labelEn },
                isSeal = isSeal,
                previewBitmap = processedSuccess?.bitmap,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sig_dialog_sample_doc_preview")
            )

            val errText = localError ?: processedError
            if (!errText.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sig_dialog_error_banner")
                ) {
                    Text(
                        text = errText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SampleDocumentSignaturePreview(
    schoolName: String,
    roleLabel: String,
    isSeal: Boolean,
    previewBitmap: Bitmap?,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFFFFFDF9),
        border = BorderStroke(1.dp, Color(0xFFD0D7E2)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "LIVE SAMPLE DOCUMENT PREVIEW",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF475569),
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = schoolName,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF64748B),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Text(
                text = "This certifies that the student record and official particulars above are verified and issued on ${LeaveSubDateUtils.todayIso()}.",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF334155)
            )

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(1f)
                ) {
                    if (isSeal && previewBitmap != null) {
                        Image(
                            bitmap = previewBitmap.asImageBitmap(),
                            contentDescription = "Sample seal on document",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(56.dp)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .border(1.dp, Color(0xFF94A3B8), RoundedCornerShape(24.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "SEAL",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF64748B)
                            )
                        }
                    }
                    Text(
                        text = "School Seal",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF475569)
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(1f)
                ) {
                    if (!isSeal && previewBitmap != null) {
                        Image(
                            bitmap = previewBitmap.asImageBitmap(),
                            contentDescription = "Sample signature on document",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .width(120.dp)
                                .height(42.dp)
                        )
                    } else {
                        Spacer(modifier = Modifier.height(34.dp))
                    }
                    HorizontalDivider(
                        modifier = Modifier.width(120.dp),
                        thickness = 1.dp,
                        color = Color(0xFF334155)
                    )
                    Text(
                        text = roleLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF1E293B),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
