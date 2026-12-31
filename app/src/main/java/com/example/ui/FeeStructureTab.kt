package com.example.ui

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.StudentEntity
import com.example.domain.FeeAccessEvaluator
import com.example.domain.FeeHeadType
import com.example.domain.FeeStructureConfig
import com.example.domain.OptionalFeeCatalogueItem
import com.example.domain.SessionMonthCode
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AdaptiveLabel
import com.example.ui.designsystem.CollapsibleGlassSection
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.KeyNumberSummaryCard
import com.example.ui.designsystem.StickyGlassActionBar
import com.example.ui.designsystem.SummaryDetailMetric
import com.example.ui.theme.AppTheme
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FeeStructureTab(
    viewModel: SchoolViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii

    val schoolDocId = uiState.activeSchoolDocId
    val session = uiState.filter.session
    val isHindi = uiState.phase10HindiLabels
    val entityLookup = rememberEntityLookup(uiState, schoolDocId = schoolDocId, session = session)
    val canEditFees = FeeAccessEvaluator.canEditFees(uiState.accessProfile, schoolDocId) || uiState.canEditFees
    val savedStructure = remember(uiState.feeStructures, schoolDocId, session, uiState.activeSchoolClassNames) {
        uiState.feeStructureForSchool(schoolDocId, session)
    }

    var monthOrder by remember(savedStructure.id, savedStructure.clientEditedAtMs) {
        mutableStateOf(savedStructure.monthOrder.ifEmpty { SessionMonthCode.defaultAprilToMarchOrder })
    }
    var chargedMonths by remember(savedStructure.id, savedStructure.clientEditedAtMs) {
        mutableStateOf(savedStructure.chargedTuitionMonths.toSet())
    }
    var transportChargedMonths by remember(savedStructure.id, savedStructure.clientEditedAtMs) {
        mutableStateOf(savedStructure.chargedTransportMonths.toSet())
    }
    val tuitionByClassAndMonth = remember(savedStructure.id, savedStructure.clientEditedAtMs) {
        mutableStateMapOf<String, Map<String, Int>>().apply {
            putAll(savedStructure.tuitionByClassAndMonth)
        }
    }
    var examFeeHeads by remember(savedStructure.id, savedStructure.clientEditedAtMs) {
        mutableStateOf(savedStructure.examFees.ifEmpty { FeeStructureConfig.defaultExamFees(uiState.activeSchoolClassNames) })
    }
    val optionalCatalogue = remember(savedStructure.id, savedStructure.clientEditedAtMs) {
        mutableStateListOf<OptionalFeeCatalogueItem>().apply {
            addAll(savedStructure.optionalCatalogue)
        }
    }
    var concessionLimitText by remember(savedStructure.id, savedStructure.clientEditedAtMs) {
        mutableStateOf(savedStructure.maxConcessionPercentWithoutAdminApproval.toString())
    }

    var selectedTuitionClass by remember(uiState.activeSchoolClassNames) {
        mutableStateOf(uiState.activeSchoolClassNames.firstOrNull().orEmpty())
    }
    var uniformClassMonthlyText by remember(selectedTuitionClass, tuitionByClassAndMonth[selectedTuitionClass]) {
        val firstAmt = tuitionByClassAndMonth[selectedTuitionClass]?.values?.firstOrNull() ?: 0
        mutableStateOf(if (firstAmt > 0) firstAmt.toString() else "")
    }

    var showSavePastDueChoiceDialog by remember { mutableStateOf(false) }
    var editingCatalogueItem by remember { mutableStateOf<OptionalFeeCatalogueItem?>(null) }
    var showCatalogueDialog by remember { mutableStateOf(false) }
    var showAddOverrideDialog by remember { mutableStateOf(false) }

    val schoolStudents = remember(uiState.allStudents, uiState.activeSchool.id, session) {
        uiState.allStudents.filter {
            it.schoolId == uiState.activeSchool.id &&
                it.session.equals(session, ignoreCase = true) &&
                com.example.domain.StudentLifecycle.isActive(it)
        }
    }
    val schoolOverrides = remember(uiState.studentFeeOverrides, schoolDocId, session) {
        uiState.studentFeeOverrides.filter {
            it.schoolId == schoolDocId && it.session.equals(session, ignoreCase = true)
        }
    }

    fun buildCandidateConfig(): FeeStructureConfig {
        val maxLimit = (concessionLimitText.toIntOrNull() ?: 20).coerceIn(0, 100)
        return savedStructure.copy(
            schoolId = schoolDocId,
            session = session,
            monthOrder = monthOrder,
            chargedTuitionMonths = monthOrder.filter { it in chargedMonths },
            chargedTransportMonths = monthOrder.filter { it in transportChargedMonths },
            tuitionByClassAndMonth = tuitionByClassAndMonth.toMap(),
            examFees = examFeeHeads,
            optionalCatalogue = optionalCatalogue.toList(),
            maxConcessionPercentWithoutAdminApproval = maxLimit
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("phase9_fee_structure_tab")
    ) {
        val scrollBottomPadding = com.example.ui.designsystem.rememberScrollBottomPadding()
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(
                start = spacing.md,
                top = spacing.md,
                end = spacing.md,
                bottom = scrollBottomPadding
            ),
            verticalArrangement = Arrangement.spacedBy(spacing.md)
        ) {
            // Summary Header Card
            item {
                KeyNumberSummaryCard(
                    title = p10Fmt(isHindi, "शुल्क संरचना • {0}", "Fee Structure • {0}", com.example.ui.designsystem.SchoolIdentityLabels.schoolDisplayName(uiState.activeSchool)),
                    subtitle = p10Fmt(isHindi, "सत्र {0} • जारी रसीदें कभी नहीं बदलतीं", "Session {0} • Already-issued receipts never change on update", session),
                    leadingIcon = Icons.Default.Tune,
                    keyLabel = p10Label(isHindi, "सक्रिय ट्यूशन माह", "Charged Tuition Months"),
                    keyValue = p10Fmt(isHindi, "{1} में से {0} माह", "{0} of {1} months", chargedMonths.size, monthOrder.size),
                    details = listOf(
                        SummaryDetailMetric(p10Label(isHindi, "परिवहन माह", "Transport Months"), "${transportChargedMonths.size}"),
                        SummaryDetailMetric(p10Label(isHindi, "कैटलॉग वस्तुएँ", "Catalogue Items"), "${optionalCatalogue.size}"),
                        SummaryDetailMetric(p10Label(isHindi, "छात्र ओवरराइड", "Student Overrides"), "${schoolOverrides.size}")
                    )
                )
            }

            // 1. Session Months & Charged Months
            item {
                CollapsibleGlassSection(
                    title = p10Label(isHindi, "1. सत्र माह क्रम व देय माह", "1. Session Month Order & Charged Months"),
                    subtitle = p10Label(isHindi, "जिन अवकाश माह में ट्यूशन या परिवहन शुल्क न हो उन्हें हटाएँ", "Untick vacation months not charged for Tuition or Transport"),
                    leadingIcon = Icons.Default.CalendarMonth,
                    badgeText = p10Fmt(isHindi, "{0} सक्रिय", "{0} Charged", chargedMonths.size),
                    initiallyExpanded = true
                ) {
                    monthOrder.forEachIndexed { idx, mCode ->
                        val isTuitionCharged = mCode in chargedMonths
                        val isTransportCharged = mCode in transportChargedMonths
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                            if (tight) {
                                GlassSurface(
                                    shape = RoundedCornerShape(radii.md),
                                    intensity = GlassIntensity.Subtle,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(spacing.sm),
                                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "${idx + 1}. ${SessionMonthCode.fullLabelFor(mCode)} ($mCode)",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (canEditFees) {
                                                Row {
                                                    IconButton(
                                                        enabled = idx > 0,
                                                        onClick = {
                                                            val list = monthOrder.toMutableList()
                                                            val tmp = list[idx - 1]
                                                            list[idx - 1] = list[idx]
                                                            list[idx] = tmp
                                                            monthOrder = list
                                                        }
                                                    ) {
                                                        Icon(Icons.Default.ArrowUpward, contentDescription = p10Label(uiState.phase10HindiLabels, "ऊपर ले जाएँ", "Move up"), modifier = Modifier.size(18.dp))
                                                    }
                                                    IconButton(
                                                        enabled = idx < monthOrder.lastIndex,
                                                        onClick = {
                                                            val list = monthOrder.toMutableList()
                                                            val tmp = list[idx + 1]
                                                            list[idx + 1] = list[idx]
                                                            list[idx] = tmp
                                                            monthOrder = list
                                                        }
                                                    ) {
                                                        Icon(Icons.Default.ArrowDownward, contentDescription = p10Label(uiState.phase10HindiLabels, "नीचे ले जाएँ", "Move down"), modifier = Modifier.size(18.dp))
                                                    }
                                                }
                                            }
                                        }
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                                            verticalArrangement = Arrangement.spacedBy(spacing.xs)
                                        ) {
                                            GlassChip(
                                                label = p10Label(isHindi, "ट्यूशन", "Tuition"),
                                                selected = isTuitionCharged,
                                                enabled = canEditFees,
                                                onClick = {
                                                    chargedMonths = if (isTuitionCharged) chargedMonths - mCode else chargedMonths + mCode
                                                },
                                                modifier = Modifier.testTag("fee_month_tuition_toggle_$mCode")
                                            )
                                            GlassChip(
                                                label = p10Label(isHindi, "परिवहन", "Transport"),
                                                selected = isTransportCharged,
                                                enabled = canEditFees,
                                                onClick = {
                                                    transportChargedMonths = if (isTransportCharged) {
                                                        transportChargedMonths - mCode
                                                    } else {
                                                        transportChargedMonths + mCode
                                                    }
                                                },
                                                modifier = Modifier.testTag("fee_month_transport_toggle_$mCode")
                                            )
                                        }
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${idx + 1}. ${SessionMonthCode.fullLabelFor(mCode)} ($mCode)",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                                    ) {
                                        GlassChip(
                                            label = p10Label(isHindi, "ट्यूशन", "Tuition"),
                                            selected = isTuitionCharged,
                                            enabled = canEditFees,
                                            onClick = {
                                                chargedMonths = if (isTuitionCharged) chargedMonths - mCode else chargedMonths + mCode
                                            },
                                            modifier = Modifier.testTag("fee_month_tuition_toggle_$mCode")
                                        )
                                        GlassChip(
                                            label = p10Label(isHindi, "परिवहन", "Transport"),
                                            selected = isTransportCharged,
                                            enabled = canEditFees,
                                            onClick = {
                                                transportChargedMonths = if (isTransportCharged) {
                                                    transportChargedMonths - mCode
                                                } else {
                                                    transportChargedMonths + mCode
                                                }
                                            },
                                            modifier = Modifier.testTag("fee_month_transport_toggle_$mCode")
                                        )
                                        if (canEditFees) {
                                            IconButton(
                                                enabled = idx > 0,
                                                onClick = {
                                                    val list = monthOrder.toMutableList()
                                                    val tmp = list[idx - 1]
                                                    list[idx - 1] = list[idx]
                                                    list[idx] = tmp
                                                    monthOrder = list
                                                }
                                            ) {
                                                Icon(Icons.Default.ArrowUpward, contentDescription = p10Label(uiState.phase10HindiLabels, "ऊपर ले जाएँ", "Move up"), modifier = Modifier.size(18.dp))
                                            }
                                            IconButton(
                                                enabled = idx < monthOrder.lastIndex,
                                                onClick = {
                                                    val list = monthOrder.toMutableList()
                                                    val tmp = list[idx + 1]
                                                    list[idx + 1] = list[idx]
                                                    list[idx] = tmp
                                                    monthOrder = list
                                                }
                                            ) {
                                                Icon(Icons.Default.ArrowDownward, contentDescription = p10Label(uiState.phase10HindiLabels, "नीचे ले जाएँ", "Move down"), modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 2. Monthly Tuition Fee per Class & Month
            item {
                CollapsibleGlassSection(
                    title = p10Label(uiState.phase10HindiLabels, "2. प्रति कक्षा मासिक ट्यूशन शुल्क", "2. Monthly Tuition Fee per Class"),
                    subtitle = p10Label(uiState.phase10HindiLabels, "समान या माह-वार ट्यूशन दरें सेट करें", "Set uniform or month-specific tuition rates"),
                    leadingIcon = Icons.Default.Payments,
                    initiallyExpanded = true
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        uiState.activeSchoolClassNames.forEach { cls ->
                            GlassChip(
                                label = p10Fmt(uiState.phase10HindiLabels, "कक्षा {0}", "Class {0}", cls),
                                selected = selectedTuitionClass.equals(cls, ignoreCase = true),
                                onClick = { selectedTuitionClass = cls }
                            )
                        }
                    }

                    if (selectedTuitionClass.isNotBlank()) {
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                            if (tight) {
                                Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                    GlassTextField(
                                        value = uniformClassMonthlyText,
                                        onValueChange = { uniformClassMonthlyText = it.filter { ch -> ch.isDigit() } },
                                        label = p10Fmt(uiState.phase10HindiLabels, "कक्षा {0} के सभी सक्रिय माह (₹)", "All charged months Class {0} (₹)", selectedTuitionClass),
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        enabled = canEditFees,
                                        modifier = Modifier.testTag("fee_tuition_uniform_input")
                                    )
                                    if (canEditFees) {
                                        GlassButton(
                                            text = p10Label(uiState.phase10HindiLabels, "सभी माह पर लागू करें", "Apply to All Months"),
                                            onClick = {
                                                val amt = uniformClassMonthlyText.toIntOrNull() ?: 0
                                                val updatedMap = monthOrder.associateWith { m ->
                                                    if (m in chargedMonths) amt else 0
                                                }
                                                tuitionByClassAndMonth[selectedTuitionClass] = updatedMap
                                            },
                                            variant = GlassButtonVariant.Secondary,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("fee_tuition_apply_all_months_button")
                                        )
                                    }
                                }
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                                ) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        GlassTextField(
                                            value = uniformClassMonthlyText,
                                            onValueChange = { uniformClassMonthlyText = it.filter { ch -> ch.isDigit() } },
                                            label = p10Fmt(uiState.phase10HindiLabels, "कक्षा {0} के सभी सक्रिय माह (₹)", "All charged months for Class {0} (₹)", selectedTuitionClass),
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            enabled = canEditFees,
                                            modifier = Modifier.testTag("fee_tuition_uniform_input")
                                        )
                                    }
                                    if (canEditFees) {
                                        GlassButton(
                                            text = p10Label(uiState.phase10HindiLabels, "सभी माह पर लागू", "Apply All Months"),
                                            onClick = {
                                                val amt = uniformClassMonthlyText.toIntOrNull() ?: 0
                                                val updatedMap = monthOrder.associateWith { m ->
                                                    if (m in chargedMonths) amt else 0
                                                }
                                                tuitionByClassAndMonth[selectedTuitionClass] = updatedMap
                                            },
                                            variant = GlassButtonVariant.Secondary,
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("fee_tuition_apply_all_months_button")
                                        )
                                    }
                                }
                            }
                        }

                        val currentClassMap = tuitionByClassAndMonth[selectedTuitionClass].orEmpty()
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(spacing.sm)
                        ) {
                            monthOrder.filter { it in chargedMonths }.forEach { mCode ->
                                val curVal = currentClassMap[mCode] ?: 0
                                var cellText by remember(selectedTuitionClass, mCode, curVal) {
                                    mutableStateOf(curVal.toString())
                                }
                                Box(modifier = Modifier.width(126.dp)) {
                                    GlassTextField(
                                        value = cellText,
                                        onValueChange = { txt ->
                                            cellText = txt.filter { ch -> ch.isDigit() }
                                            val parsed = cellText.toIntOrNull() ?: 0
                                            val mapCopy = tuitionByClassAndMonth[selectedTuitionClass].orEmpty().toMutableMap()
                                            mapCopy[mCode] = parsed
                                            tuitionByClassAndMonth[selectedTuitionClass] = mapCopy
                                        },
                                        label = "$mCode (₹)",
                                        enabled = canEditFees,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = p10Label(
                            uiState.phase10HindiLabels,
                            "परिवहन शुल्क: छात्र रजिस्टर में प्रत्येक छात्र की मासिक परिवहन राशि से स्वतः लिया जाता है (बिना परिवहन वाले छात्रों के लिए कॉलम नहीं दिखता)।",
                            "Transport Fee: Automatically taken from each student's monthly transport amount in Student Register (non-transport students have no Transport column)."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }

            // 3. Exam Fees (Collapsible)
            item {
                CollapsibleGlassSection(
                    title = p10Label(isHindi, "3. परीक्षा शुल्क", "3. Exam Fees"),
                    subtitle = p10Label(isHindi, "UT-I, UT-II, अर्धवार्षिक व वार्षिक माह और कक्षा दरें", "UT-I, UT-II, Half-Yearly, Yearly month & class rates"),
                    leadingIcon = Icons.Default.Quiz,
                    badgeText = p10Fmt(isHindi, "{0} परीक्षाएँ", "{0} Exams", examFeeHeads.size),
                    initiallyExpanded = false
                ) {
                    examFeeHeads.forEachIndexed { headIdx, head ->
                        val headLabel = FeeHeadType.fromKey(head.examHeadKey)?.label ?: head.examHeadKey
                        GlassSurface(
                            shape = RoundedCornerShape(radii.md),
                            intensity = GlassIntensity.Subtle,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(spacing.md),
                                verticalArrangement = Arrangement.spacedBy(spacing.sm)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "$headLabel (${head.examHeadKey})",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = if (head.amountByClass.values.any { it > 0 }) p10Label(isHindi, "सक्रिय", "Active") else p10Label(isHindi, "छोड़ने हेतु 0 रखें", "Set 0 to skip"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary
                                    )
                                }

                                Text(p10Label(isHindi, "लागू माह:", "Falls in Month:"), style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                                ) {
                                    monthOrder.forEach { mCode ->
                                        GlassChip(
                                            label = mCode,
                                            selected = head.monthCode.equals(mCode, ignoreCase = true),
                                            enabled = canEditFees,
                                            onClick = {
                                                val list = examFeeHeads.toMutableList()
                                                list[headIdx] = head.copy(monthCode = mCode)
                                                examFeeHeads = list
                                            }
                                        )
                                    }
                                }

                                var allClassExamAmt by remember(head.examHeadKey) {
                                    val first = head.amountByClass.values.firstOrNull() ?: 0
                                    mutableStateOf(first.toString())
                                }
                                if (canEditFees) {
                                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                        val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                                        if (tight) {
                                            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                                                GlassTextField(
                                                    value = allClassExamAmt,
                                                    onValueChange = { allClassExamAmt = it.filter { ch -> ch.isDigit() } },
                                                    label = p10Fmt(uiState.phase10HindiLabels, "सभी कक्षाओं के लिए {0} (₹)", "{0} for all classes (₹)", headLabel),
                                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                                                )
                                                GlassButton(
                                                    text = p10Label(uiState.phase10HindiLabels, "सभी पर लागू करें", "Apply All"),
                                                    onClick = {
                                                        val amt = allClassExamAmt.toIntOrNull() ?: 0
                                                        val updatedAmounts = uiState.activeSchoolClassNames.associateWith { amt }
                                                        val list = examFeeHeads.toMutableList()
                                                        list[headIdx] = head.copy(amountByClass = updatedAmounts)
                                                        examFeeHeads = list
                                                    },
                                                    variant = GlassButtonVariant.Secondary,
                                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                                )
                                            }
                                        } else {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                                            ) {
                                                Box(modifier = Modifier.weight(1f)) {
                                                    GlassTextField(
                                                        value = allClassExamAmt,
                                                        onValueChange = { allClassExamAmt = it.filter { ch -> ch.isDigit() } },
                                                        label = p10Fmt(uiState.phase10HindiLabels, "सभी कक्षाओं के लिए {0} सेट करें (₹)", "Set {0} for all classes (₹)", headLabel),
                                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                                                    )
                                                }
                                                GlassButton(
                                                    text = p10Label(uiState.phase10HindiLabels, "सभी पर लागू करें", "Apply All"),
                                                    onClick = {
                                                        val amt = allClassExamAmt.toIntOrNull() ?: 0
                                                        val updatedAmounts = uiState.activeSchoolClassNames.associateWith { amt }
                                                        val list = examFeeHeads.toMutableList()
                                                        list[headIdx] = head.copy(amountByClass = updatedAmounts)
                                                        examFeeHeads = list
                                                    },
                                                    variant = GlassButtonVariant.Secondary,
                                                    modifier = Modifier.heightIn(min = 48.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                                ) {
                                    uiState.activeSchoolClassNames.forEach { cls ->
                                        val clsAmt = head.amountByClass[cls] ?: 0
                                        var clsText by remember(head.examHeadKey, cls, clsAmt) {
                                            mutableStateOf(clsAmt.toString())
                                        }
                                        Box(modifier = Modifier.width(116.dp)) {
                                            GlassTextField(
                                                value = clsText,
                                                onValueChange = { txt ->
                                                    clsText = txt.filter { ch -> ch.isDigit() }
                                                    val parsed = clsText.toIntOrNull() ?: 0
                                                    val mapCopy = head.amountByClass.toMutableMap()
                                                    mapCopy[cls] = parsed
                                                    val list = examFeeHeads.toMutableList()
                                                    list[headIdx] = head.copy(amountByClass = mapCopy)
                                                    examFeeHeads = list
                                                },
                                                label = "$cls (₹)",
                                                enabled = canEditFees,
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. Optional Items Catalogue (Collapsible)
            item {
                CollapsibleGlassSection(
                    title = p10Label(isHindi, "4. वैकल्पिक वस्तु कैटलॉग", "4. Optional Items Catalogue"),
                    subtitle = p10Label(isHindi, "टाई, बेल्ट, किताबें, डायरी, ड्रेस आदि", "Items like Tie, Belt, Books, Diary, Dress"),
                    leadingIcon = Icons.Default.ShoppingBag,
                    badgeText = "${optionalCatalogue.size}",
                    initiallyExpanded = false
                ) {
                    if (canEditFees) {
                        GlassButton(
                            text = p10Label(uiState.phase10HindiLabels, "कैटलॉग वस्तु जोड़ें", "Add Catalogue Item"),
                            leadingIcon = Icons.Default.Add,
                            onClick = {
                                editingCatalogueItem = null
                                showCatalogueDialog = true
                            },
                            variant = GlassButtonVariant.Secondary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("fee_catalogue_add_button")
                        )
                    }

                    optionalCatalogue.forEachIndexed { idx, item ->
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "${item.name} • ${com.example.ui.design.formatIndianRupees(item.price)}" + if (item.hidden) p10Label(isHindi, " (छुपा)", " (Hidden)") else "",
                                fontWeight = FontWeight.SemiBold,
                                color = if (item.hidden) colors.textSecondary else colors.textPrimary
                            )
                            Text(
                                text = if (item.classFilter.isEmpty()) p10Label(isHindi, "सभी कक्षाएँ", "All Classes") else p10Fmt(isHindi, "कक्षाएँ: {0}", "Classes: {0}", item.classFilter.joinToString(", ")),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary
                            )
                            if (canEditFees) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    IconButton(
                                        onClick = {
                                            editingCatalogueItem = item
                                            showCatalogueDialog = true
                                        }
                                    ) {
                                        Icon(
                                            Icons.Default.Edit,
                                            contentDescription = p10Fmt(isHindi, "{0} संपादित करें", "Edit {0}", item.name)
                                        )
                                    }
                                    IconButton(
                                        onClick = { optionalCatalogue[idx] = item.copy(hidden = !item.hidden) }
                                    ) {
                                        Icon(
                                            if (item.hidden) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                            contentDescription = if (item.hidden) p10Label(isHindi, "दिखाएँ", "Unhide") else p10Label(isHindi, "छुपाएँ", "Hide")
                                        )
                                    }
                                    IconButton(
                                        onClick = { optionalCatalogue.removeAt(idx) }
                                    ) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = p10Fmt(isHindi, "{0} हटाएँ", "Delete {0}", item.name),
                                            tint = colors.negativeAmount
                                        )
                                    }
                                }
                            }
                        }
                        HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.5f))
                    }
                }
            }

            // 5. Concession Limit & Per-Student Fee Overrides (Collapsible)
            item {
                CollapsibleGlassSection(
                    title = p10Label(isHindi, "5. छूट सीमा व ओवरराइड", "5. Concession Limit & Overrides"),
                    subtitle = p10Label(isHindi, "अधिकतम छूट % और छात्र-वार शुल्क ओवरराइड", "Max concession % & per-student head overrides"),
                    leadingIcon = Icons.Default.Tune,
                    badgeText = p10Fmt(isHindi, "{0} ओवरराइड", "{0} Overrides", schoolOverrides.size),
                    initiallyExpanded = false
                ) {
                    GlassTextField(
                        value = concessionLimitText,
                        onValueChange = { concessionLimitText = it.filter { ch -> ch.isDigit() } },
                        label = p10Label(isHindi, "स्वामी स्वीकृति बिना अधिकतम छूट % (डिफ़ॉल्ट 20%)", "Max Concession % without Owner Approval (default 20%)"),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        enabled = canEditFees && uiState.isAdmin,
                        modifier = Modifier.testTag("fee_concession_limit_input")
                    )

                    HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.5f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = p10Fmt(isHindi, "प्रति-छात्र शुल्क ओवरराइड ({0})", "Per-Student Fee Overrides ({0})", schoolOverrides.size),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = p10Label(isHindi, "अनिवार्य टिप्पणी के साथ किसी भी छात्र का शुल्क मद बदलें।", "Override any fee head for an individual student with a mandatory remark."),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                    }

                    if (canEditFees) {
                        GlassButton(
                            text = p10Label(isHindi, "ओवरराइड जोड़ें", "Add Override"),
                            leadingIcon = Icons.Default.Add,
                            onClick = { showAddOverrideDialog = true },
                            variant = GlassButtonVariant.Secondary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("fee_add_student_override_button")
                        )
                    }

                    schoolOverrides.forEach { ov ->
                        val resolvedStudent = entityLookup.resolveStudent(
                            studentIdOrKey = ov.studentId,
                            storedName = ov.studentName,
                            schoolDocId = schoolDocId,
                            session = session
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                val cellsSummary = ov.cellOverrides.entries.joinToString(", ") { (k, v) ->
                                    "${k.replace("|", " ")} → ${com.example.ui.design.formatIndianRupees(v)}"
                                }
                                Text(
                                    text = "${resolvedStudent.fullLabel} • $cellsSummary",
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                val updatedByLabel = com.example.domain.AuthorDisplayHelper.resolveAuthorName(
                                    authorUid = ov.updatedByUid,
                                    storedName = ov.updatedByName,
                                    deletedUserUids = uiState.deletedUserUids
                                )
                                Text(
                                    text = p10Fmt(isHindi, "टिप्पणी: {0} • {1} द्वारा", "Remark: {0} • by {1}", ov.remark, updatedByLabel),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                            }
                            if (canEditFees) {
                                IconButton(onClick = { viewModel.deleteStudentFeeOverride(ov) }) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = p10Label(uiState.phase10HindiLabels, "ओवरराइड हटाएँ", "Remove override"),
                                        tint = colors.negativeAmount
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (canEditFees) {
            StickyGlassActionBar(
                summaryText = p10Label(uiState.phase10HindiLabels, "बदलाव केवल बकाया शुल्क पर लागू होंगे", "Structure changes update unpaid dues only"),
                summaryValue = "$session"
            ) {
                GlassButton(
                    text = p10Label(uiState.phase10HindiLabels, "शुल्क संरचना सेव करें", "Save Fee Structure"),
                    leadingIcon = Icons.Default.Save,
                    onClick = { showSavePastDueChoiceDialog = true },
                    variant = GlassButtonVariant.Primary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("fee_structure_save_button")
                )
            }
        }
    }

    // Past-Unpaid-Dues Choice Dialog when saving structure changes
    if (showSavePastDueChoiceDialog) {
        var keepPastUnpaidAtOldRate by remember { mutableStateOf(false) }
        var cutoffMonthIdx by remember { mutableStateOf((monthOrder.size / 2).coerceAtLeast(1)) }
        var saveErr by remember { mutableStateOf<String?>(null) }

        GlassDialog(
            onDismissRequest = { showSavePastDueChoiceDialog = false },
            title = p10Label(uiState.phase10HindiLabels, "शुल्क संरचना बदलाव सेव करें", "Save Fee Structure Changes"),
            confirmLabel = p10Label(uiState.phase10HindiLabels, "पुष्टि करें व सेव करें", "Confirm & Save"),
            dismissLabel = p10Label(uiState.phase10HindiLabels, "रद्द", "Cancel"),
            confirmTestTag = "fee_structure_confirm_save_button",
            onConfirm = {
                val candidate = buildCandidateConfig()
                viewModel.saveFeeStructure(
                    updatedStructure = candidate,
                    keepPastUnpaidDuesAtOldRates = keepPastUnpaidAtOldRate,
                    monthsToPreserveOldRates = if (keepPastUnpaidAtOldRate) {
                        monthOrder.take(cutoffMonthIdx.coerceIn(0, monthOrder.size))
                    } else {
                        emptyList()
                    }
                ) { ok, err ->
                    if (ok) showSavePastDueChoiceDialog = false else saveErr = err
                }
            }
        ) {
            saveErr?.takeIf { it.isNotBlank() }?.let { errMsg ->
                Text(errMsg, color = colors.negativeAmount, style = MaterialTheme.typography.bodySmall)
            }
            Text(
                text = p10Label(
                    uiState.phase10HindiLabels,
                    "पहले से जारी रसीदें कभी नहीं बदलेंगी। मौजूदा बकाया शुल्क कैसे अपडेट किए जाएँ?",
                    "Already-issued receipts will NEVER be altered. How should existing unpaid dues be handled?"
                ),
                style = MaterialTheme.typography.bodyMedium
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(
                    selected = !keepPastUnpaidAtOldRate,
                    onClick = { keepPastUnpaidAtOldRate = false }
                )
                Text(
                    text = p10Label(
                        uiState.phase10HindiLabels,
                        "बकाया शुल्क को नई दरों पर अपडेट करें",
                        "Update unpaid dues to the new structure rates"
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(
                    selected = keepPastUnpaidAtOldRate,
                    onClick = { keepPastUnpaidAtOldRate = true }
                )
                Text(
                    text = p10Label(
                        uiState.phase10HindiLabels,
                        "पिछले बकाया माह पुरानी दर पर रखें (चुने गए माह से नई दर लागू करें)",
                        "Keep past unpaid months at old rates (apply new rates from selected month onward)"
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
            }
            if (keepPastUnpaidAtOldRate) {
                Text(p10Label(isHindi, "इस माह से नई दर लागू करें:", "Apply new rates starting from:"), style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    monthOrder.forEachIndexed { idx, mCode ->
                        GlassChip(
                            label = mCode,
                            selected = cutoffMonthIdx == idx,
                            onClick = { cutoffMonthIdx = idx }
                        )
                    }
                }
            }
        }
    }

    // Add/Edit Optional Catalogue Item Dialog
    if (showCatalogueDialog) {
        val existing = editingCatalogueItem
        var itemName by remember { mutableStateOf(existing?.name.orEmpty()) }
        var priceText by remember { mutableStateOf(existing?.price?.toString().orEmpty()) }
        val selectedClasses = remember {
            mutableStateListOf<String>().apply { addAll(existing?.classFilter.orEmpty()) }
        }
        var err by remember { mutableStateOf<String?>(null) }

        GlassDialog(
            onDismissRequest = { showCatalogueDialog = false },
            title = if (existing == null) p10Label(isHindi, "कैटलॉग वस्तु जोड़ें", "Add Catalogue Item") else p10Label(isHindi, "कैटलॉग वस्तु संपादित करें", "Edit Catalogue Item"),
            confirmLabel = p10Label(isHindi, "लागू करें", "Apply"),
            dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
            confirmTestTag = "fee_catalogue_confirm_button",
            onConfirm = {
                val cleanName = itemName.trim()
                val price = priceText.toIntOrNull()
                if (cleanName.isBlank() || price == null || price < 0) {
                    err = p10Label(isHindi, "सही वस्तु नाम और गैर-ऋणात्मक मूल्य दर्ज करें।", "Enter a valid item name and non-negative price.")
                } else {
                    val newItem = OptionalFeeCatalogueItem(
                        id = existing?.id ?: "cat_${UUID.randomUUID().toString().take(8)}",
                        name = cleanName,
                        price = price,
                        classFilter = selectedClasses.toList(),
                        hidden = existing?.hidden ?: false
                    )
                    val idx = optionalCatalogue.indexOfFirst { it.id == newItem.id }
                    if (idx >= 0) optionalCatalogue[idx] = newItem else optionalCatalogue.add(newItem)
                    showCatalogueDialog = false
                }
            }
        ) {
            err?.takeIf { it.isNotBlank() }?.let { errMsg ->
                Text(errMsg, color = colors.negativeAmount, style = MaterialTheme.typography.bodySmall)
            }
            GlassTextField(
                value = itemName,
                onValueChange = { itemName = it },
                label = p10Label(uiState.phase10HindiLabels, "वस्तु का नाम (टाई, बेल्ट, किताबें, डायरी) *", "Item Name (Tie, Belt, Books, Diary) *"),
                modifier = Modifier.testTag("fee_catalogue_name_input")
            )
            GlassTextField(
                value = priceText,
                onValueChange = { priceText = it.filter { ch -> ch.isDigit() } },
                label = p10Label(uiState.phase10HindiLabels, "डिफ़ॉल्ट मूल्य (₹) *", "Default Price (₹) *"),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.testTag("fee_catalogue_price_input")
            )
            Text(
                p10Label(uiState.phase10HindiLabels, "वैकल्पिक कक्षा फ़िल्टर (सभी कक्षाओं के लिए खाली छोड़ें):", "Optional Class Filter (leave empty for All Classes):"),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                uiState.activeSchoolClassNames.forEach { cls ->
                    val isSel = cls in selectedClasses
                    GlassChip(
                        label = cls,
                        selected = isSel,
                        onClick = { if (isSel) selectedClasses.remove(cls) else selectedClasses.add(cls) }
                    )
                }
            }
        }
    }

    // Add Student Fee Override Dialog
    if (showAddOverrideDialog) {
        var studentQuery by remember { mutableStateOf("") }
        var pickedStudent by remember { mutableStateOf<StudentEntity?>(schoolStudents.firstOrNull()) }
        var headType by remember { mutableStateOf(FeeHeadType.TUITION) }
        var selectedMonthCode by remember { mutableStateOf("ALL") }
        var amountText by remember { mutableStateOf("") }
        var remark by remember { mutableStateOf("") }
        var err by remember { mutableStateOf<String?>(null) }

        val matchingStudents = remember(schoolStudents, studentQuery) {
            val q = studentQuery.trim().lowercase()
            schoolStudents.filter {
                q.isBlank() ||
                    it.name.lowercase().contains(q) ||
                    it.admNo.lowercase().contains(q) ||
                    it.mobile.lowercase().contains(q)
            }.take(15)
        }

        GlassDialog(
            onDismissRequest = { showAddOverrideDialog = false },
            title = p10Label(uiState.phase10HindiLabels, "छात्र-वार शुल्क ओवरराइड जोड़ें", "Add Per-Student Fee Override"),
            confirmLabel = p10Label(uiState.phase10HindiLabels, "ओवरराइड सेव करें", "Save Override"),
            dismissLabel = p10Label(uiState.phase10HindiLabels, "रद्द", "Cancel"),
            onConfirm = {
                val st = pickedStudent
                val amt = amountText.toIntOrNull()
                if (st == null) {
                    err = p10Label(isHindi, "कृपया छात्र चुनें।", "Select a student.")
                } else if (amt == null) {
                    err = p10Label(isHindi, "सही राशि दर्ज करें।", "Enter a valid amount.")
                } else {
                    val effectiveMonth = if (headType.isExamHead) {
                        examFeeHeads.firstOrNull { it.examHeadKey.equals(headType.key, ignoreCase = true) }?.monthCode ?: "ALL"
                    } else {
                        selectedMonthCode.ifBlank { "ALL" }
                    }
                    viewModel.saveStudentFeeOverride(
                        student = st,
                        headType = headType,
                        monthCode = effectiveMonth,
                        overrideAmountRs = amt,
                        remark = remark
                    ) { ok, e ->
                        if (ok) showAddOverrideDialog = false else err = e
                    }
                }
            }
        ) {
            err?.takeIf { it.isNotBlank() }?.let { errMsg ->
                Text(errMsg, color = colors.negativeAmount, style = MaterialTheme.typography.bodySmall)
            }
            GlassTextField(
                value = studentQuery,
                onValueChange = { studentQuery = it },
                label = p10Label(isHindi, "छात्र खोजें (नाम / प्रवेश सं.)", "Search Student (Name / Adm No.)")
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                matchingStudents.forEach { st ->
                    GlassChip(
                        label = "${st.name} (${st.className}-${st.section})",
                        selected = pickedStudent?.id == st.id,
                        onClick = { pickedStudent = st }
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                FeeHeadType.regularHeads.forEach { ht ->
                    GlassChip(
                        label = ht.shortLabel,
                        selected = headType == ht,
                        onClick = {
                            headType = ht
                            if (ht.isExamHead) {
                                selectedMonthCode = examFeeHeads.firstOrNull {
                                    it.examHeadKey.equals(ht.key, ignoreCase = true)
                                }?.monthCode ?: "ALL"
                            }
                        }
                    )
                }
            }
            if (!headType.isExamHead) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    GlassChip(
                        label = p10Label(isHindi, "सभी सक्रिय माह", "All Charged Months"),
                        selected = selectedMonthCode == "ALL",
                        onClick = { selectedMonthCode = "ALL" }
                    )
                    monthOrder.forEach { mCode ->
                        GlassChip(
                            label = mCode,
                            selected = selectedMonthCode == mCode,
                            onClick = { selectedMonthCode = mCode }
                        )
                    }
                }
            }
            GlassTextField(
                value = amountText,
                onValueChange = { amountText = it.filter { ch -> ch.isDigit() } },
                label = p10Label(uiState.phase10HindiLabels, "संशोधित राशि (₹) *", "Overridden Amount (₹) *"),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
            GlassTextField(
                value = remark,
                onValueChange = { remark = it },
                label = p10Label(uiState.phase10HindiLabels, "अनिवार्य टिप्पणी (छात्रवृत्ति / स्टाफ पाल्य) *", "Mandatory Remark (Scholarship / Staff Ward) *")
            )
        }
    }
}
