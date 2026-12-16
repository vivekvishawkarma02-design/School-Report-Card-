package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.StudentEntity
import com.example.domain.FeeStructureConfig
import com.example.domain.SessionMonthCode
import com.example.domain.TransportEngine
import com.example.domain.TransportResolvedDisplay
import com.example.domain.TransportRouteRecord
import com.example.domain.TransportSchoolSummary
import com.example.domain.TransportStop
import com.example.domain.TransportTripType
import com.example.ui.design.DesignTokens
import com.example.ui.design.formatIndianRupees
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.CollapsibleGlassSection
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.StickyGlassActionBar
import com.example.ui.designsystem.rememberScrollBottomPadding
import com.example.ui.theme.AppTheme

private enum class TransportStudentsFilterMode(val labelEn: String, val labelHi: String) {
    ALL_TRANSPORT("On Transport", "ट्रांसपोर्ट छात्र"),
    NEEDS_ATTENTION("Needs Attention", "सुधार आवश्यक"),
    ALL_STUDENTS("All School Students", "सभी छात्र");

    fun label(isHindi: Boolean): String = if (isHindi) labelHi else labelEn
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TransportStudentsTab(
    isHindi: Boolean,
    canAssignStudents: Boolean,
    allRoutesForSchool: List<TransportRouteRecord>,
    schoolStudents: List<StudentEntity>,
    schoolSummary: TransportSchoolSummary,
    classNames: List<String>,
    structure: FeeStructureConfig,
    viewModel: SchoolViewModel,
    initialModeNeedsAttention: Boolean,
    initialPreselectedRouteId: String?,
    onConsumeStudentFilters: () -> Unit,
    onOpenStudentProfile: (StudentEntity) -> Unit = {}
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii

    var searchQuery by remember { mutableStateOf("") }
    var filterMode by remember { mutableStateOf(TransportStudentsFilterMode.ALL_TRANSPORT) }
    var routeFilterId by remember { mutableStateOf<String?>(null) }
    var classFilter by remember { mutableStateOf<String?>(null) }
    var sectionFilter by remember { mutableStateOf<String?>(null) }

    val selectedIds = remember { mutableStateListOf<Long>() }
    var showBulkAssignDialog by remember { mutableStateOf(false) }
    var bulkAssignTargetRouteDefault by remember { mutableStateOf<TransportRouteRecord?>(null) }
    var showBulkTripDialog by remember { mutableStateOf(false) }
    var showBulkMonthsDialog by remember { mutableStateOf(false) }
    var showBulkRemoveConfirm by remember { mutableStateOf(false) }
    var overrideTargetStudent by remember { mutableStateOf<Pair<StudentEntity, TransportResolvedDisplay>?>(null) }
    var editingSingleTransportStudent by remember { mutableStateOf<StudentEntity?>(null) }

    LaunchedEffect(initialModeNeedsAttention, initialPreselectedRouteId) {
        if (initialModeNeedsAttention) {
            filterMode = TransportStudentsFilterMode.NEEDS_ATTENTION
            routeFilterId = null
            onConsumeStudentFilters()
        } else if (!initialPreselectedRouteId.isNullOrBlank()) {
            filterMode = TransportStudentsFilterMode.ALL_STUDENTS
            routeFilterId = initialPreselectedRouteId
            onConsumeStudentFilters()
        }
    }

    val overCapacityRouteIds = remember(schoolSummary) {
        schoolSummary.routeSummaries.filter { it.isOverCapacity }.map { it.route.id }.toSet()
    }
    val firstChargedMonth = remember(structure) {
        TransportEngine.firstChargedTransportMonth(structure)
    }

    val resolvedStudents = remember(schoolStudents, allRoutesForSchool, overCapacityRouteIds, firstChargedMonth) {
        schoolStudents
            .sortedWith(compareBy({ it.className.lowercase() }, { it.section.lowercase() }, { it.rollNo }, { it.name.lowercase() }))
            .map { st ->
                st to TransportEngine.resolveDisplay(
                    student = st,
                    routes = allRoutesForSchool,
                    overCapacityRouteIds = overCapacityRouteIds,
                    firstChargedMonthFallback = firstChargedMonth
                )
            }
    }

    val sectionsForSelectedClass = remember(schoolStudents, classFilter) {
        if (classFilter.isNullOrBlank()) emptyList()
        else schoolStudents
            .filter { it.className.equals(classFilter, ignoreCase = true) }
            .map { it.section.uppercase().ifBlank { "A" } }
            .distinct()
            .sorted()
    }

    val filteredList = remember(resolvedStudents, searchQuery, filterMode, routeFilterId, classFilter, sectionFilter) {
        val q = searchQuery.trim().lowercase()
        resolvedStudents.filter { (st, disp) ->
            val modeOk = when (filterMode) {
                TransportStudentsFilterMode.ALL_TRANSPORT -> st.usesTransport
                TransportStudentsFilterMode.NEEDS_ATTENTION -> st.usesTransport && disp.needsAttention
                TransportStudentsFilterMode.ALL_STUDENTS -> true
            }
            val routeOk = when (routeFilterId) {
                null -> true
                "__NO_ROUTE__" -> st.usesTransport && disp.route == null
                else -> disp.route?.id == routeFilterId || st.transportRouteId == routeFilterId
            }
            val classOk = classFilter.isNullOrBlank() || st.className.equals(classFilter, ignoreCase = true)
            val secOk = sectionFilter.isNullOrBlank() || st.section.equals(sectionFilter, ignoreCase = true)
            val queryOk = q.isEmpty() ||
                st.name.lowercase().contains(q) ||
                st.admNo.lowercase().contains(q) ||
                st.mobile.lowercase().contains(q) ||
                disp.routeName.lowercase().contains(q) ||
                disp.stopName.lowercase().contains(q)
            modeOk && routeOk && classOk && secOk && queryOk
        }
    }

    val selectedStudents = remember(schoolStudents, selectedIds.toList()) {
        val set = selectedIds.toSet()
        schoolStudents.filter { it.id in set }
    }

    val scrollBottomPad = rememberScrollBottomPadding()
    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("transport_students_list"),
            contentPadding = PaddingValues(
                start = DesignTokens.Spacing.lg,
                end = DesignTokens.Spacing.lg,
                top = DesignTokens.Spacing.sm,
                bottom = if (canAssignStudents && selectedStudents.isNotEmpty()) DesignTokens.Spacing.xl else scrollBottomPad
            ),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    GlassTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = p10Label(isHindi, "छात्र खोजें", "Search Student"),
                        placeholder = p10Label(isHindi, "नाम, प्रवेश क्र., मोबाइल, रूट या स्टॉप खोजें...", "Search student, adm no, mobile, route, stop..."),
                        leadingIcon = Icons.Default.Search,
                        trailingIcon = if (searchQuery.isNotBlank()) {
                            {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = p10Label(isHindi, "खोज साफ़ करें", "Clear search"))
                                }
                            }
                        } else null,
                        singleLine = true,
                        modifier = Modifier.testTag("transport_students_search")
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        TransportStudentsFilterMode.entries.forEach { m ->
                            GlassChip(
                                label = m.label(isHindi),
                                selected = filterMode == m,
                                onClick = { filterMode = m },
                                modifier = Modifier.testTag("transport_filter_mode_${m.name.lowercase()}")
                            )
                        }
                    }

                    CollapsibleGlassSection(
                        title = p10Label(isHindi, "रूट व कक्षा फ़िल्टर", "Route & Class Filters"),
                        badgeText = listOfNotNull(
                            if (routeFilterId == "__NO_ROUTE__") "No Route"
                            else allRoutesForSchool.firstOrNull { it.id == routeFilterId }?.routeName,
                            classFilter
                        ).joinToString(" • ").ifBlank { p10Label(isHindi, "सभी", "All") },
                        initiallyExpanded = routeFilterId != null || classFilter != null
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            GlassChip(
                                label = p10Label(isHindi, "सभी रूट", "All Routes"),
                                selected = routeFilterId == null,
                                onClick = { routeFilterId = null }
                            )
                            GlassChip(
                                label = p10Label(isHindi, "बिना रूट (${schoolSummary.unassignedTransportStudents.size})", "No Route (${schoolSummary.unassignedTransportStudents.size})"),
                                selected = routeFilterId == "__NO_ROUTE__",
                                onClick = { routeFilterId = if (routeFilterId == "__NO_ROUTE__") null else "__NO_ROUTE__" }
                            )
                            allRoutesForSchool.forEach { rt ->
                                GlassChip(
                                    label = rt.routeName,
                                    selected = routeFilterId == rt.id,
                                    onClick = { routeFilterId = if (routeFilterId == rt.id) null else rt.id }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            GlassChip(
                                label = p10Label(isHindi, "सभी कक्षा", "All Classes"),
                                selected = classFilter == null,
                                onClick = { classFilter = null; sectionFilter = null }
                            )
                            classNames.forEach { cls ->
                                GlassChip(
                                    label = cls,
                                    selected = classFilter.equals(cls, ignoreCase = true),
                                    onClick = {
                                        classFilter = if (classFilter.equals(cls, ignoreCase = true)) null else cls
                                        sectionFilter = null
                                    }
                                )
                            }
                        }
                        if (sectionsForSelectedClass.size > 1) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                            ) {
                                GlassChip(
                                    label = "All Sec",
                                    selected = sectionFilter == null,
                                    onClick = { sectionFilter = null }
                                )
                                sectionsForSelectedClass.forEach { sec ->
                                    GlassChip(
                                        label = "Sec $sec",
                                        selected = sectionFilter.equals(sec, ignoreCase = true),
                                        onClick = { sectionFilter = if (sectionFilter.equals(sec, ignoreCase = true)) null else sec }
                                    )
                                }
                            }
                        }
                    }

                    GlassCard(intensity = GlassIntensity.Regular) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = p10Label(
                                    isHindi,
                                    "सूची में छात्र: ${filteredList.size} • चयनित: ${selectedStudents.size}",
                                    "Showing ${filteredList.size} student(s) • Selected: ${selectedStudents.size}"
                                ),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (canAssignStudents) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                                verticalArrangement = Arrangement.spacedBy(spacing.xs)
                            ) {
                                GlassButton(
                                    text = p10Label(isHindi, "सभी चुनें (${filteredList.size})", "Select All (${filteredList.size})"),
                                    onClick = {
                                        val allFilteredIds = filteredList.map { it.first.id }
                                        selectedIds.clear()
                                        selectedIds.addAll(allFilteredIds)
                                    },
                                    enabled = filteredList.isNotEmpty(),
                                    variant = GlassButtonVariant.Secondary,
                                    modifier = Modifier.testTag("transport_select_all_button")
                                )
                                if (selectedStudents.isNotEmpty()) {
                                    GlassButton(
                                        text = p10Label(isHindi, "चयन हटाएँ", "Clear"),
                                        onClick = { selectedIds.clear() },
                                        variant = GlassButtonVariant.Text
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (filteredList.isEmpty()) {
                item {
                    EmptyState(
                        title = p10Label(isHindi, "कोई छात्र नहीं मिला", "No Matching Students"),
                        message = p10Label(isHindi, "इस फ़िल्टर में कोई छात्र नहीं मिला।", "No students match the selected filters."),
                        icon = Icons.Default.People
                    )
                }
            } else {
                items(filteredList, key = { it.first.id }) { (student, display) ->
                    val isSelected = student.id in selectedIds
                    val resolvedRouteStop = remember(student, allRoutesForSchool) {
                        com.example.domain.EntityLookup(
                            transportRoutes = allRoutesForSchool
                        ).resolveStudentTransport(student)
                    }
                    val displayRouteLabel = if (resolvedRouteStop.isRouteRemoved) {
                        resolvedRouteStop.routeNameWithStatus
                    } else {
                        display.routeName
                    }
                    val displayStopLabel = if (resolvedRouteStop.isStopRemoved) {
                        resolvedRouteStop.stopNameWithStatus
                    } else {
                        display.stopName
                    }

                    GlassCard(
                        intensity = if (isSelected) GlassIntensity.Prominent else GlassIntensity.Regular,
                        borderOverride = when {
                            isSelected -> BorderStroke(1.5.dp, colors.primaryAccent)
                            display.needsAttention -> BorderStroke(1.dp, colors.warningMoneyDue)
                            else -> null
                        },
                        modifier = Modifier.testTag("transport_student_card_${student.admNo}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            if (canAssignStudents) {
                                Checkbox(
                                    checked = isSelected,
                                    onCheckedChange = { checked ->
                                        if (checked) {
                                            if (student.id !in selectedIds) selectedIds.add(student.id)
                                        } else {
                                            selectedIds.remove(student.id)
                                        }
                                    },
                                    modifier = Modifier.testTag("transport_select_stu_${student.admNo}")
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onOpenStudentProfile(student) }
                            ) {
                                AdaptiveTitleText(
                                    text = "${student.name} (${student.className}-${student.section} • Adm ${student.admNo})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary,
                                    maxLines = 2
                                )
                                Text(
                                    text = if (!student.usesTransport) {
                                        p10Label(isHindi, "ट्रांसपोर्ट बंद है", "Not on Transport")
                                    } else {
                                        buildString {
                                            append(displayRouteLabel)
                                            if (displayStopLabel.isNotBlank()) append(" • $displayStopLabel")
                                            append(" • ${display.tripType.label(isHindi)}")
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (student.usesTransport) colors.textPrimary else colors.textSecondary
                                )
                            }
                            if (student.usesTransport) {
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "${formatIndianRupees(display.effectiveMonthlyFeeRs)}/mo",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (display.effectiveMonthlyFeeRs > 0) colors.positiveAmount else colors.negativeAmount,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    val monthsText = if (student.transportStartMonth.isBlank()) {
                                        p10Label(isHindi, "महीना खाली", "No Start Mo")
                                    } else if (student.transportEndMonth.isNotBlank()) {
                                        "${student.transportStartMonth}–${student.transportEndMonth}"
                                    } else {
                                        "${p10Label(isHindi, "से", "From")} ${student.transportStartMonth}"
                                    }
                                    Text(
                                        text = monthsText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        if (student.transportFeeOverridden) {
                            Surface(
                                shape = RoundedCornerShape(radii.sm),
                                color = colors.warningMoneyDueContainer
                            ) {
                                Text(
                                    text = p10Label(
                                        isHindi,
                                        "ओवरराइड शुल्क (रूट दर ${formatIndianRupees(display.computedRouteOrStopFeeRs)}) • टिप्पणी: ${student.transportOverrideRemark.ifBlank { "-" }}",
                                        "Overridden (Route fee ${formatIndianRupees(display.computedRouteOrStopFeeRs)}) • ${student.transportOverrideRemark.ifBlank { "-" }}"
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.warningMoneyDue,
                                    modifier = Modifier.padding(horizontal = spacing.sm, vertical = spacing.xs)
                                )
                            }
                        }

                        if (display.attentionFlags.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                                verticalArrangement = Arrangement.spacedBy(spacing.xs)
                            ) {
                                display.attentionFlags.forEach { fl ->
                                    Surface(shape = RoundedCornerShape(radii.sm), color = colors.negativeAmountContainer) {
                                        Text(
                                            text = "⚠ ${fl.label(isHindi)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.negativeAmount,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = spacing.xs, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                            verticalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            GlassButton(
                                text = p10Label(isHindi, "प्रोफाइल", "Profile"),
                                onClick = { onOpenStudentProfile(student) },
                                variant = GlassButtonVariant.Secondary,
                                modifier = Modifier.testTag("transport_student_profile_${student.admNo}")
                            )
                            if (canAssignStudents) {
                                GlassButton(
                                    text = p10Label(isHindi, "परिवहन संपादित करें", "Edit Transport"),
                                    onClick = { editingSingleTransportStudent = student },
                                    variant = GlassButtonVariant.Secondary,
                                    leadingIcon = Icons.Default.Edit,
                                    modifier = Modifier.testTag("transport_edit_single_student_${student.admNo}")
                                )
                                GlassButton(
                                    text = if (student.usesTransport) p10Label(isHindi, "रूट/स्टॉप बदलें", "Move / Route")
                                    else p10Label(isHindi, "रूट जोड़ें", "Assign Route"),
                                    onClick = {
                                        selectedIds.clear()
                                        selectedIds.add(student.id)
                                        bulkAssignTargetRouteDefault = display.route ?: allRoutesForSchool.firstOrNull { it.active }
                                        showBulkAssignDialog = true
                                    },
                                    variant = GlassButtonVariant.Secondary,
                                    leadingIcon = Icons.Default.DirectionsBus
                                )
                                if (student.usesTransport) {
                                    GlassButton(
                                        text = p10Label(isHindi, "शुल्क ओवरराइड", "Override ₹"),
                                        onClick = { overrideTargetStudent = student to display },
                                        variant = GlassButtonVariant.Secondary,
                                        leadingIcon = Icons.Default.Edit
                                    )
                                    if (student.transportFeeOverridden && display.route != null) {
                                        GlassButton(
                                            text = p10Label(isHindi, "रूट दर ${formatIndianRupees(display.computedRouteOrStopFeeRs)} रीसेट", "Reset to ${formatIndianRupees(display.computedRouteOrStopFeeRs)}"),
                                            onClick = { viewModel.resetStudentTransportFeeToRoute(student) },
                                            variant = GlassButtonVariant.Secondary,
                                            leadingIcon = Icons.Default.RestartAlt,
                                            modifier = Modifier.testTag("transport_reset_fee_${student.admNo}")
                                        )
                                    }
                                    GlassButton(
                                        text = p10Label(isHindi, "हटाएँ", "Remove"),
                                        onClick = { viewModel.removeStudentFromTransportRoute(student) },
                                        variant = GlassButtonVariant.Secondary,
                                        isDestructive = true
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (canAssignStudents && selectedStudents.isNotEmpty()) {
            StickyGlassActionBar(
                summaryText = p10Label(isHindi, "चयनित छात्र", "Selected Students"),
                summaryValue = "${selectedStudents.size}",
                applyNavigationBarInsets = false
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    GlassButton(
                        text = p10Label(isHindi, "रूट/स्टॉप बदलें (${selectedStudents.size})", "Assign / Move (${selectedStudents.size})"),
                        onClick = {
                            bulkAssignTargetRouteDefault = allRoutesForSchool.firstOrNull { it.active }
                            showBulkAssignDialog = true
                        },
                        variant = GlassButtonVariant.Primary,
                        leadingIcon = Icons.Default.SwapHoriz,
                        modifier = Modifier.testTag("transport_bulk_assign_button")
                    )
                    GlassButton(
                        text = p10Label(isHindi, "यात्रा प्रकार", "Trip Type"),
                        onClick = { showBulkTripDialog = true },
                        variant = GlassButtonVariant.Secondary
                    )
                    GlassButton(
                        text = p10Label(isHindi, "महीने सेट करें", "Start/End Month"),
                        onClick = { showBulkMonthsDialog = true },
                        variant = GlassButtonVariant.Secondary
                    )
                    GlassButton(
                        text = p10Label(isHindi, "ट्रांसपोर्ट हटाएँ", "Remove"),
                        onClick = { showBulkRemoveConfirm = true },
                        variant = GlassButtonVariant.Secondary,
                        isDestructive = true
                    )
                }
            }
        }
    }

    if (showBulkAssignDialog && selectedStudents.isNotEmpty()) {
        BulkAssignMoveDialog(
            students = selectedStudents,
            routes = allRoutesForSchool,
            initialRoute = bulkAssignTargetRouteDefault,
            schoolStudents = schoolStudents,
            structure = structure,
            isHindi = isHindi,
            onDismiss = { showBulkAssignDialog = false },
            onConfirm = { route, stop, tripType, startMonth, endMonth, keepOverrides, setErr ->
                viewModel.bulkAssignOrMoveTransportStudents(
                    students = selectedStudents,
                    route = route,
                    stop = stop,
                    tripType = tripType,
                    startMonth = startMonth,
                    endMonth = endMonth,
                    keepCustomFeeOverrides = keepOverrides
                ) { ok, err ->
                    if (ok) {
                        showBulkAssignDialog = false
                        selectedIds.clear()
                    } else {
                        setErr(err ?: "Unable to assign route")
                    }
                }
            }
        )
    }

    if (showBulkTripDialog && selectedStudents.isNotEmpty()) {
        BulkTripTypeDialog(
            count = selectedStudents.size,
            isHindi = isHindi,
            onDismiss = { showBulkTripDialog = false },
            onConfirm = { trip, setErr ->
                viewModel.bulkChangeStudentTripType(selectedStudents, trip) { ok, err ->
                    if (ok) {
                        showBulkTripDialog = false
                        selectedIds.clear()
                    } else setErr(err ?: "Update failed")
                }
            }
        )
    }

    if (showBulkMonthsDialog && selectedStudents.isNotEmpty()) {
        BulkMonthsDialog(
            count = selectedStudents.size,
            orderedMonths = structure.monthOrder,
            isHindi = isHindi,
            onDismiss = { showBulkMonthsDialog = false },
            onConfirm = { startM, endM, setErr ->
                viewModel.bulkSetStudentTransportMonths(selectedStudents, startM, endM) { ok, err ->
                    if (ok) {
                        showBulkMonthsDialog = false
                        selectedIds.clear()
                    } else setErr(err ?: "Update failed")
                }
            }
        )
    }

    if (showBulkRemoveConfirm && selectedStudents.isNotEmpty()) {
        GlassDialog(
            onDismissRequest = { showBulkRemoveConfirm = false },
            title = p10Label(isHindi, "चयनित छात्रों से ट्रांसपोर्ट हटाएँ?", "Remove Transport (${selectedStudents.size})?"),
            confirmLabel = p10Label(isHindi, "हटाएँ", "Remove"),
            onConfirm = {
                viewModel.bulkRemoveStudentsFromTransport(selectedStudents) { ok, _ ->
                    if (ok) {
                        showBulkRemoveConfirm = false
                        selectedIds.clear()
                    }
                }
            },
            dismissLabel = p10Label(isHindi, "रद्द", "Cancel"),
            isDestructiveConfirm = true
        ) {
            Text(
                text = p10Label(
                    isHindi,
                    "चयनित ${selectedStudents.size} छात्रों का ट्रांसपोर्ट बंद हो जाएगा। पहले कट चुकी रसीदें सुरक्षित रहेंगी।",
                    "Disable transport for ${selectedStudents.size} selected student(s)? Existing paid receipts remain intact."
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary
            )
        }
    }

    overrideTargetStudent?.let { (student, display) ->
        OverrideTransportFeeDialog(
            student = student,
            display = display,
            isHindi = isHindi,
            onDismiss = { overrideTargetStudent = null },
            onConfirmOverride = { newAmt, remark, setErr ->
                viewModel.overrideStudentTransportFee(student, newAmt, remark) { ok, err ->
                    if (ok) overrideTargetStudent = null else setErr(err ?: "Override failed")
                }
            }
        )
    }

    editingSingleTransportStudent?.let { st ->
        StudentRegisterAddEditDialog(
            viewModel = viewModel,
            existingStudent = st,
            allSchoolStudents = schoolStudents,
            focusTransportSection = true,
            onDismiss = { editingSingleTransportStudent = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BulkAssignMoveDialog(
    students: List<StudentEntity>,
    routes: List<TransportRouteRecord>,
    initialRoute: TransportRouteRecord?,
    schoolStudents: List<StudentEntity>,
    structure: FeeStructureConfig,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (TransportRouteRecord, TransportStop?, TransportTripType, String, String, Boolean, (String) -> Unit) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii

    val selectableRoutes = remember(routes) { routes.filter { it.active }.ifEmpty { routes } }
    var selectedRouteId by remember { mutableStateOf(initialRoute?.id ?: selectableRoutes.firstOrNull()?.id.orEmpty()) }
    val pickedRoute = selectableRoutes.firstOrNull { it.id == selectedRouteId }
    var selectedStopId by remember(selectedRouteId) { mutableStateOf(pickedRoute?.stops?.firstOrNull()?.stopId.orEmpty()) }
    var tripType by remember {
        mutableStateOf(
            if (students.size == 1) TransportTripType.fromRaw(students.first().transportTripType)
            else TransportTripType.BOTH_WAYS
        )
    }
    val defaultMonth = remember(structure) { currentSessionMonthCode() }
    var startMonth by remember {
        mutableStateOf(
            if (students.size == 1 && students.first().transportStartMonth.isNotBlank()) {
                students.first().transportStartMonth
            } else defaultMonth
        )
    }
    var endMonth by remember {
        mutableStateOf(if (students.size == 1) students.first().transportEndMonth else "")
    }
    var keepCustomOverrides by remember { mutableStateOf(true) }
    var confirmOverCapacity by remember { mutableStateOf(false) }
    var errMsg by remember { mutableStateOf<String?>(null) }

    val pickedStop = pickedRoute?.stops?.firstOrNull { it.stopId == selectedStopId }
    val selectedIdSet = remember(students) { students.map { it.id }.toSet() }
    val exceedsCapacity = remember(pickedRoute, schoolStudents, selectedIdSet) {
        pickedRoute != null && TransportEngine.willExceedCapacity(pickedRoute, schoolStudents, selectedIdSet)
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, "रूट / स्टॉप असाइन (${students.size} छात्र)", "Assign / Move (${students.size})"),
        confirmLabel = p10Label(isHindi, "असाइन करें (${students.size})", "Assign (${students.size})"),
        onConfirm = {
            if (pickedRoute != null && (!exceedsCapacity || confirmOverCapacity)) {
                onConfirm(pickedRoute, pickedStop, tripType, startMonth, endMonth, keepCustomOverrides) { errMsg = it }
            } else if (pickedRoute != null && exceedsCapacity && !confirmOverCapacity) {
                errMsg = p10Label(isHindi, "कृपया अधिक सीट की पुष्टि करें।", "Please confirm over-capacity assignment.")
            }
        },
        dismissLabel = p10Label(isHindi, "रद्द", "Cancel"),
        confirmTestTag = "bulk_assign_confirm_button"
    ) {
        GlassSurface(
            shape = RoundedCornerShape(radii.sm),
            intensity = GlassIntensity.Subtle,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(spacing.sm), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    p10Label(isHindi, "वर्तमान रूट:", "Current Assignment:"),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                students.take(5).forEach { st ->
                    val resolved = TransportEngine.resolveDisplay(st, routes)
                    Text(
                        text = "• ${st.name}: ${if (st.usesTransport) "${resolved.routeName} / ${resolved.stopName.ifBlank { "-" }}" else "Not on transport"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (students.size > 5) {
                    Text("+ ${students.size - 5} more student(s)", style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
                }
            }
        }

        if (selectableRoutes.isEmpty()) {
            Text(
                p10Label(isHindi, "कोई रूट उपलब्ध नहीं है। पहले रूट्स टैब में रूट बनाएँ।", "No routes exist yet. Create a route in the Routes tab first."),
                color = colors.negativeAmount
            )
        } else {
            Text(p10Label(isHindi, "नया रूट चुनें:", "Destination Route:"), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                selectableRoutes.forEach { rt ->
                    GlassChip(
                        label = "${rt.routeName} (${formatIndianRupees(rt.monthlyFeeRs)})",
                        selected = selectedRouteId == rt.id,
                        onClick = { selectedRouteId = rt.id; confirmOverCapacity = false }
                    )
                }
            }

            if (pickedRoute != null && pickedRoute.stops.isNotEmpty()) {
                Text(p10Label(isHindi, "स्टॉप चुनें:", "Select Stop:"), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    pickedRoute.stops.forEach { st ->
                        val stFee = st.feeForTripType(tripType, pickedRoute)
                        GlassChip(
                            label = "${st.stopName} (${formatIndianRupees(stFee)})",
                            selected = selectedStopId == st.stopId,
                            onClick = { selectedStopId = st.stopId }
                        )
                    }
                }
            }

            Text(p10Label(isHindi, "यात्रा प्रकार:", "Trip Type:"), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                TransportTripType.entries.forEach { t ->
                    GlassChip(
                        label = t.label(isHindi),
                        selected = tripType == t,
                        onClick = { tripType = t }
                    )
                }
            }

            Text(p10Label(isHindi, "शुरुआती महीना:", "Start Month:"), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                structure.monthOrder.forEach { m ->
                    GlassChip(
                        label = m,
                        selected = startMonth.equals(m, ignoreCase = true),
                        onClick = { startMonth = m }
                    )
                }
            }

            Text(p10Label(isHindi, "अंतिम महीना (वैकल्पिक):", "Optional End Month:"), style = MaterialTheme.typography.labelMedium)
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                GlassChip(
                    label = p10Label(isHindi, "पूरा सत्र", "Full Session"),
                    selected = endMonth.isBlank(),
                    onClick = { endMonth = "" }
                )
                structure.monthOrder.forEach { m ->
                    GlassChip(
                        label = m,
                        selected = endMonth.equals(m, ignoreCase = true),
                        onClick = { endMonth = m }
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 48.dp)) {
                Checkbox(checked = keepCustomOverrides, onCheckedChange = { keepCustomOverrides = it })
                Text(p10Label(isHindi, "ओवरराइड किए गए छात्रों की कस्टम फीस रखें", "Preserve custom overridden fees"), style = MaterialTheme.typography.bodySmall)
            }

            if (exceedsCapacity && pickedRoute != null) {
                GlassSurface(
                    shape = RoundedCornerShape(radii.sm),
                    tintOverride = colors.negativeAmountContainer,
                    borderOverride = BorderStroke(1.dp, colors.negativeAmount)
                ) {
                    Column(modifier = Modifier.padding(spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.WarningAmber, contentDescription = null, tint = colors.negativeAmount, modifier = Modifier.size(18.dp))
                            Text(
                                text = p10Label(
                                    isHindi,
                                    "चेतावनी: '${pickedRoute.routeName}' की सीट क्षमता (${pickedRoute.seatCapacity}) भर जाएगी / अधिक होगी।",
                                    "Warning: Assigning to '${pickedRoute.routeName}' exceeds seat capacity (${pickedRoute.seatCapacity})."
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.negativeAmount,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 48.dp)) {
                            Checkbox(
                                checked = confirmOverCapacity,
                                onCheckedChange = { confirmOverCapacity = it; errMsg = null },
                                modifier = Modifier.testTag("over_capacity_confirm_checkbox")
                            )
                            Text(
                                p10Label(isHindi, "सीट से अधिक होने पर भी जोड़ें", "Continue with Over-Capacity flag"),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.negativeAmount
                            )
                        }
                    }
                }
            }
        }
        if (errMsg != null) Text(errMsg!!, color = colors.negativeAmount, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
internal fun OverrideTransportFeeDialog(
    student: StudentEntity,
    display: TransportResolvedDisplay,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onConfirmOverride: (Int, String, (String) -> Unit) -> Unit
) {
    val colors = AppTheme.colors
    var amountText by remember { mutableStateOf(student.transportMonthlyAmount.toString()) }
    var remark by remember { mutableStateOf(student.transportOverrideRemark) }
    var errMsg by remember { mutableStateOf<String?>(null) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, "कस्टम शुल्क: ${student.name}", "Override Fee: ${student.name}"),
        confirmLabel = p10Label(isHindi, "सेव करें", "Save Override"),
        onConfirm = {
            val amt = amountText.toIntOrNull()
            if (amt == null) {
                errMsg = "Please enter a valid monthly fee amount."
            } else if (remark.trim().isEmpty()) {
                errMsg = "Remark is mandatory for overriding a student's fee."
            } else {
                onConfirmOverride(amt, remark.trim()) { errMsg = it }
            }
        },
        dismissLabel = p10Label(isHindi, "रद्द", "Cancel")
    ) {
        Text(
            p10Label(
                isHindi,
                "रूट / स्टॉप की सामान्य दर: ${formatIndianRupees(display.computedRouteOrStopFeeRs)}/माह",
                "Computed route/stop rate: ${formatIndianRupees(display.computedRouteOrStopFeeRs)}/mo"
            ),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
        GlassTextField(
            value = amountText,
            onValueChange = { amountText = it.filter(Char::isDigit); errMsg = null },
            label = p10Label(isHindi, "नया मासिक शुल्क ₹ *", "Custom Monthly Fee ₹ *"),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true
        )
        GlassTextField(
            value = remark,
            onValueChange = { remark = it; errMsg = null },
            label = p10Label(isHindi, "कारण / टिप्पणी (अनिवार्य) *", "Override Remark (Mandatory) *"),
            singleLine = false,
            maxLines = 2
        )
        if (errMsg != null) Text(errMsg!!, color = colors.negativeAmount, style = MaterialTheme.typography.bodySmall)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BulkTripTypeDialog(
    count: Int,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (TransportTripType, (String) -> Unit) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    var trip by remember { mutableStateOf(TransportTripType.BOTH_WAYS) }
    var errMsg by remember { mutableStateOf<String?>(null) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, "यात्रा प्रकार बदलें ($count छात्र)", "Set Trip Type ($count)"),
        confirmLabel = p10Label(isHindi, "लागू करें", "Apply"),
        onConfirm = { onConfirm(trip) { errMsg = it } },
        dismissLabel = p10Label(isHindi, "रद्द", "Cancel")
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            TransportTripType.entries.forEach { t ->
                GlassChip(
                    label = t.label(isHindi),
                    selected = trip == t,
                    onClick = { trip = t }
                )
            }
        }
        if (errMsg != null) Text(errMsg!!, color = colors.negativeAmount, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
internal fun BulkMonthsDialog(
    count: Int,
    orderedMonths: List<String>,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String, String, (String) -> Unit) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val months = orderedMonths.ifEmpty { SessionMonthCode.defaultAprilToMarchOrder }
    var startM by remember { mutableStateOf(months.firstOrNull() ?: "APR") }
    var endM by remember { mutableStateOf("") }
    var errMsg by remember { mutableStateOf<String?>(null) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, "शुरुआती व अंतिम महीना ($count छात्र)", "Set Start / End Month ($count)"),
        confirmLabel = p10Label(isHindi, "सेव करें", "Save Months"),
        onConfirm = { onConfirm(startM, endM) { errMsg = it } },
        dismissLabel = p10Label(isHindi, "रद्द", "Cancel")
    ) {
        Text(p10Label(isHindi, "शुरुआती महीना:", "Start Month:"), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
            months.forEach { m ->
                GlassChip(label = m, selected = startM == m, onClick = { startM = m })
            }
        }
        Text(p10Label(isHindi, "अंतिम महीना (वैकल्पिक):", "Optional End Month:"), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
            GlassChip(label = "Full Session", selected = endM.isBlank(), onClick = { endM = "" })
            months.forEach { m ->
                GlassChip(label = m, selected = endM == m, onClick = { endM = m })
            }
        }
        if (errMsg != null) Text(errMsg!!, color = colors.negativeAmount, style = MaterialTheme.typography.bodySmall)
    }
}
