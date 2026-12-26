package com.example.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.FamilyRestroom
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.SchoolEntity
import com.example.domain.StudentRegisterStatus
import com.example.ui.design.DesignTokens
import com.example.ui.design.FormField
import com.example.ui.designsystem.GlassChip

@Composable
internal fun StudentRegisterFilterBar(
    schools: List<SchoolEntity>,
    activeSchoolId: Long,
    onSelectSchool: (Long) -> Unit,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    statusFilter: StudentRegisterStatus?,
    onStatusFilterChange: (StudentRegisterStatus?) -> Unit,
    activeCount: Int,
    leftCount: Int,
    archivedCount: Int,
    nonArchivedCount: Int,
    transportCount: Int,
    isAdmin: Boolean,
    isOwner: Boolean,
    canEditRegister: Boolean,
    transportFilter: Boolean?,
    onToggleTransportFilter: () -> Unit,
    incompleteUdiseOnly: Boolean,
    schoolInfoLoaded: Boolean,
    incompleteUdiseCount: Int,
    onToggleUdiseFilter: () -> Unit,
    documentsPendingOnly: Boolean,
    docsLoadedForSchool: Boolean,
    pendingDocumentsCount: Int,
    onToggleDocumentsPendingFilter: () -> Unit,
    consentPendingOnly: Boolean,
    onToggleConsentPendingFilter: () -> Unit,
    idCardSelectionMode: Boolean,
    onToggleIdCardSelectionMode: () -> Unit,
    siblingGroupFilter: String?,
    onClearSiblingGroupFilter: () -> Unit,
    classNames: List<String>,
    selectedClassFilter: String?,
    onSelectClassFilter: (String?) -> Unit,
    availableSectionsForClass: List<String>,
    selectedSectionFilter: String?,
    onSelectSectionFilter: (String?) -> Unit,
    onOpenDocTypesManager: () -> Unit,
    onOpenDocBulkUpdate: () -> Unit,
    onExportPendingDocsPdf: () -> Unit,
    onExportPendingDocsCsv: () -> Unit,
    isHindi: Boolean,
    showSearchField: Boolean = true,
    showFilterChips: Boolean = true
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        if (showSearchField) {
            if (schools.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
                ) {
                    schools.forEach { sch ->
                        GlassChip(
                            label = sch.name,
                            selected = sch.id == activeSchoolId,
                            onClick = { onSelectSchool(sch.id) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            FormField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                label = p10Label(isHindi, "छात्र खोजें", "Search students"),
                placeholder = p10Label(
                    isHindi,
                    "नाम, प्रवेश संख्या, मोबाइल, रूट खोजें",
                    "Search name, admission no., mobile, route"
                ),
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = p10Label(isHindi, "खोजें", "Search")
                    )
                },
                trailingIcon = if (searchQuery.isNotBlank()) {
                    {
                        IconButton(
                            onClick = { onSearchQueryChange("") },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(48.dp)
                                .testTag("register_search_clear_button")
                        ) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = p10Label(isHindi, "खोज साफ़ करें", "Clear search")
                            )
                        }
                    }
                } else {
                    null
                },
                singleLine = true,
                fieldTestTag = "register_search_input",
                isHindi = isHindi
            )
        }

        if (showSearchField && showFilterChips) {
            Spacer(modifier = Modifier.height(DesignTokens.Spacing.sm))
        }

        if (showFilterChips) {
            Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .testTag("register_filter_chips_flow"),
            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassChip(
                label = p10Label(isHindi, "सक्रिय ($activeCount)", "Active ($activeCount)"),
                selected = statusFilter == StudentRegisterStatus.ACTIVE,
                onClick = { onStatusFilterChange(StudentRegisterStatus.ACTIVE) },
                modifier = Modifier.testTag("register_filter_active")
            )
            GlassChip(
                label = p10Label(isHindi, "छोड़ा या TC जारी ($leftCount)", "Left / TC issued ($leftCount)"),
                selected = statusFilter == StudentRegisterStatus.LEFT,
                onClick = { onStatusFilterChange(StudentRegisterStatus.LEFT) },
                modifier = Modifier.testTag("register_filter_left")
            )
            if (isAdmin || archivedCount > 0) {
                GlassChip(
                    label = p10Label(isHindi, "आर्काइव ($archivedCount)", "Archived ($archivedCount)"),
                    selected = statusFilter == StudentRegisterStatus.ARCHIVED,
                    onClick = { onStatusFilterChange(StudentRegisterStatus.ARCHIVED) },
                    modifier = Modifier.testTag("register_filter_archived")
                )
            }
            GlassChip(
                label = p10Label(isHindi, "सभी ($nonArchivedCount)", "All ($nonArchivedCount)"),
                selected = statusFilter == null,
                onClick = { onStatusFilterChange(null) },
                modifier = Modifier.testTag("register_filter_all")
            )
            GlassChip(
                label = p10Label(isHindi, "परिवहन ($transportCount)", "Transport ($transportCount)"),
                selected = transportFilter == true,
                leadingIcon = Icons.Filled.DirectionsBus,
                onClick = onToggleTransportFilter,
                modifier = Modifier.testTag("register_filter_transport")
            )
            GlassChip(
                label = if (schoolInfoLoaded) {
                    p10Label(
                        isHindi,
                        "UDISE+ अधूरा ($incompleteUdiseCount)",
                        "UDISE+ incomplete ($incompleteUdiseCount)"
                    )
                } else {
                    p10Label(isHindi, "UDISE+ अधूरा", "UDISE+ incomplete")
                },
                selected = incompleteUdiseOnly,
                isWarning = incompleteUdiseOnly,
                onClick = onToggleUdiseFilter,
                modifier = Modifier.testTag("register_filter_udise_incomplete")
            )
            GlassChip(
                label = if (docsLoadedForSchool) {
                    p10Label(
                        isHindi,
                        "लंबित दस्तावेज़ ($pendingDocumentsCount)",
                        "Documents pending ($pendingDocumentsCount)"
                    )
                } else {
                    p10Label(isHindi, "लंबित दस्तावेज़", "Documents pending")
                },
                selected = documentsPendingOnly,
                isWarning = documentsPendingOnly,
                onClick = onToggleDocumentsPendingFilter,
                modifier = Modifier.testTag("register_filter_documents_pending")
            )
            GlassChip(
                label = p10Label(isHindi, "सहमति लंबित", "Consent pending"),
                selected = consentPendingOnly,
                isWarning = consentPendingOnly,
                onClick = onToggleConsentPendingFilter,
                modifier = Modifier.testTag("register_filter_consent_pending")
            )
            if (isOwner) {
                GlassChip(
                    label = if (idCardSelectionMode) {
                        p10Label(isHindi, "आईडी चयन रद्द करें", "Cancel ID Select")
                    } else {
                        p10Label(isHindi, "आईडी कार्ड चुनें", "Select for ID Cards")
                    },
                    selected = idCardSelectionMode,
                    onClick = onToggleIdCardSelectionMode,
                    modifier = Modifier.testTag("register_filter_select_id_cards")
                )
            }
            if (siblingGroupFilter != null) {
                GlassChip(
                    label = p10Label(
                        isHindi,
                        "परिवार: $siblingGroupFilter ✕",
                        "Family: $siblingGroupFilter ✕"
                    ),
                    selected = true,
                    leadingIcon = Icons.Filled.FamilyRestroom,
                    onClick = onClearSiblingGroupFilter,
                    modifier = Modifier.testTag("register_filter_family")
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .testTag("register_class_filter_row"),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            GlassChip(
                label = p10Label(isHindi, "सभी कक्षाएँ", "All Classes"),
                selected = selectedClassFilter == null,
                onClick = { onSelectClassFilter(null) }
            )
            classNames.forEach { cls ->
                GlassChip(
                    label = cls,
                    selected = selectedClassFilter.equals(cls, ignoreCase = true),
                    onClick = {
                        onSelectClassFilter(
                            if (selectedClassFilter.equals(cls, ignoreCase = true)) null else cls
                        )
                    }
                )
            }
        }

        if (selectedClassFilter != null && availableSectionsForClass.size > 1) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .testTag("register_section_filter_row"),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                GlassChip(
                    label = p10Label(isHindi, "सभी सेक्शन", "All Sections"),
                    selected = selectedSectionFilter == null,
                    onClick = { onSelectSectionFilter(null) }
                )
                availableSectionsForClass.forEach { sec ->
                    GlassChip(
                        label = p10Label(isHindi, "सेक्शन $sec", "Sec $sec"),
                        selected = selectedSectionFilter.equals(sec, ignoreCase = true),
                        onClick = {
                            onSelectSectionFilter(
                                if (selectedSectionFilter.equals(sec, ignoreCase = true)) null else sec
                            )
                        }
                    )
                }
            }
        }

        if (documentsPendingOnly) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .testTag("register_documents_actions_row"),
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (canEditRegister) {
                    GlassChip(
                        label = p10Label(isHindi, "दस्तावेज़ प्रकार", "Manage Types"),
                        selected = false,
                        onClick = onOpenDocTypesManager,
                        modifier = Modifier.testTag("register_docs_manage_types_chip")
                    )
                    GlassChip(
                        label = p10Label(isHindi, "सामूहिक चिह्नित करें", "Bulk Mark"),
                        selected = false,
                        onClick = onOpenDocBulkUpdate,
                        modifier = Modifier.testTag("register_docs_bulk_mark_chip")
                    )
                }
                GlassChip(
                    label = p10Label(isHindi, "लंबित PDF", "Pending PDF"),
                    selected = false,
                    onClick = onExportPendingDocsPdf,
                    modifier = Modifier.testTag("register_docs_pending_pdf_chip")
                )
                GlassChip(
                    label = p10Label(isHindi, "लंबित CSV", "Pending CSV"),
                    selected = false,
                    onClick = onExportPendingDocsCsv,
                    modifier = Modifier.testTag("register_docs_pending_csv_chip")
                )
            }
        }
        }
    }
}
