package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.cloud.CloudJoinRequest
import com.example.data.cloud.CloudMember
import com.example.data.cloud.CloudSavedRole
import com.example.domain.AccessLevel
import com.example.domain.AppModule
import com.example.domain.MemberAccessChangeDiff
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OrgMemberRoleDisplay
import com.example.domain.OrgRole
import com.example.domain.PermissionSection
import com.example.domain.RolePresetOption
import com.example.domain.SavedRoleValidator
import com.example.domain.TeacherProfile
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.theme.AppTheme

data class MemberAccessDialogResult(
    val role: OrgRole,
    val allSchools: Boolean,
    val schoolIds: List<String>,
    val permissions: MemberPermissions,
    val customRoleName: String,
    val savedRoleId: String,
    val saveAsReusableRoleName: String? = null,
    val linkTeacherProfileId: String? = null,
    val createTeacherDirectoryEntry: Boolean = false
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GroupedModulePermissionsEditor(
    permissions: MemberPermissions,
    onPermissionsChange: (MemberPermissions) -> Unit,
    actorIsOwner: Boolean,
    lockedAsAdmin: Boolean = false,
    initiallyExpandAll: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val expandedSections = remember {
        mutableStateMapOf<PermissionSection, Boolean>().apply {
            PermissionSection.entries.forEach { sec ->
                val hasActive = sec.modules.any { permissions.levelFor(it) != AccessLevel.NONE }
                this[sec] = initiallyExpandAll || hasActive
            }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Module Permissions (grouped by 5 app sections)",
            style = MaterialTheme.typography.labelLarge,
            color = colors.primaryAccent
        )
        Text(
            text = OrgMemberRoleDisplay.summarizePermissions(permissions),
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary
        )

        PermissionSection.entries.forEach { section ->
            val isExpanded = expandedSections[section] == true
            val summary = OrgMemberRoleDisplay.sectionSummary(section, permissions)
            Surface(
                shape = RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.md),
                color = colors.solidSubtleSurface,
                border = BorderStroke(1.dp, colors.solidBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("perm_section_${section.name}")
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { expandedSections[section] = !isExpanded },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = section.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = summary,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.primaryAccent
                            )
                        }
                        Icon(
                            imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (isExpanded) "Collapse ${section.title}" else "Expand ${section.title}",
                            tint = colors.textSecondary
                        )
                    }

                    if (isExpanded) {
                        HorizontalDivider(color = colors.solidBorder)
                        section.modules.forEach { module ->
                            val isSalary = module == AppModule.SALARY
                            val isViewOnly = module == AppModule.RESULT_ANALYSIS
                            val effectiveLevel = if (lockedAsAdmin && !isSalary) {
                                if (isViewOnly) AccessLevel.VIEW else AccessLevel.EDIT
                            } else {
                                permissions.levelFor(module)
                            }
                            val canEditRow = if (isSalary) actorIsOwner else !lockedAsAdmin
                            val allowedLevels = if (isViewOnly) {
                                listOf(AccessLevel.NONE, AccessLevel.VIEW)
                            } else {
                                AccessLevel.entries
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = when {
                                        isSalary -> "${module.label} (Owner-only)"
                                        isViewOnly -> "${module.label} (View-only)"
                                        else -> module.label
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.textPrimary
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    allowedLevels.forEach { lvl ->
                                        GlassChip(
                                            label = when (lvl) {
                                                AccessLevel.NONE -> "None"
                                                AccessLevel.VIEW -> "View"
                                                AccessLevel.EDIT -> "Edit"
                                            },
                                            selected = effectiveLevel == lvl ||
                                                (isViewOnly && lvl == AccessLevel.VIEW && effectiveLevel == AccessLevel.EDIT),
                                            enabled = canEditRow,
                                            onClick = {
                                                onPermissionsChange(permissions.withModule(module, lvl))
                                            },
                                            modifier = Modifier.testTag("perm_${module.key}_${lvl.wireValue}")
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MemberAccessAndApprovalDialog(
    title: String,
    subtitle: String,
    joinRequest: CloudJoinRequest? = null,
    existingMember: CloudMember? = null,
    availableSchools: List<Pair<String, String>>,
    savedRoles: List<CloudSavedRole>,
    unlinkedTeachers: List<TeacherProfile> = emptyList(),
    canEditTeachers: Boolean = false,
    actorIsOwner: Boolean,
    actorIsAdmin: Boolean,
    confirmLabel: String,
    isHindi: Boolean = false,
    onConfirm: (MemberAccessDialogResult) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    val requestedKnownRole = OrgRole.fromRawOrNull(joinRequest?.requestedRole)
    val initialRole = existingMember?.orgRole
        ?: requestedKnownRole?.takeIf { it.isTransportOnly }
        ?: OrgRole.TEACHER
    val initialCustomName = existingMember?.customRoleName.orEmpty()
    val initialSavedRoleId = existingMember?.savedRoleId.orEmpty()
    val initialPreset = when {
        existingMember != null -> RolePresetOption.inferFromMember(initialRole, initialCustomName)
        requestedKnownRole == OrgRole.DRIVER -> RolePresetOption.DRIVER
        requestedKnownRole == OrgRole.HELPER -> RolePresetOption.HELPER
        else -> RolePresetOption.TEACHER
    }
    val initialPerms = when {
        initialPreset.isTransportOnly -> MemberPermissions()
        existingMember != null -> existingMember.parsedPermissions
        else -> initialPreset.defaultPermissions()
    }
    val initialAllSchools = if (initialPreset.isTransportOnly) false else (existingMember?.allSchools ?: false)
    val initialSchools = if (initialPreset.isTransportOnly) {
        emptyList()
    } else {
        existingMember?.schools ?: availableSchools.firstOrNull()?.first?.let { listOf(it) }.orEmpty()
    }

    var selectedPreset by remember { mutableStateOf(initialPreset) }
    var selectedSavedRoleId by remember { mutableStateOf(initialSavedRoleId) }
    var role by remember { mutableStateOf(if (initialRole == OrgRole.OWNER) OrgRole.OTHER else initialRole) }
    var customRoleName by remember { mutableStateOf(initialCustomName) }
    var saveAsReusableRole by remember { mutableStateOf(false) }
    var allSchools by remember { mutableStateOf(initialAllSchools) }
    val selectedSchools = remember { mutableStateListOf<String>().apply { addAll(initialSchools) } }
    var permissions by remember { mutableStateOf(initialPerms) }

    // Teacher directory link options (when approving a Teacher)
    var teacherLinkMode by remember { mutableStateOf(if (canEditTeachers) "AUTO_CREATE" else "NONE") }
    var selectedTeacherId by remember { mutableStateOf(unlinkedTeachers.firstOrNull()?.id.orEmpty()) }

    var pendingReductionConfirm by remember { mutableStateOf<Pair<MemberAccessDialogResult, MemberAccessChangeDiff>?>(null) }

    val visiblePresets = remember(actorIsOwner) { RolePresetOption.visibleOptions(actorIsOwner) }
    val isTransportOnlyRole = role.isTransportOnly && selectedSavedRoleId.isBlank()
    val needsCustomName = selectedPreset == RolePresetOption.OTHER && selectedSavedRoleId.isBlank()
    val customNameError = if (needsCustomName || saveAsReusableRole) {
        SavedRoleValidator.validateName(
            rawName = customRoleName,
            existingNames = if (saveAsReusableRole) savedRoles.map { it.name } else emptyList()
        )
    } else null

    fun buildResult(): MemberAccessDialogResult {
        if (role.isTransportOnly) {
            return MemberAccessDialogResult(
                role = role,
                allSchools = false,
                schoolIds = emptyList(),
                permissions = MemberPermissions(),
                customRoleName = "",
                savedRoleId = "",
                saveAsReusableRoleName = null,
                linkTeacherProfileId = null,
                createTeacherDirectoryEntry = false
            )
        }
        val effectivePerms = SavedRoleValidator.sanitizePermissions(permissions, actorIsOwner).let { sanitized ->
            if (actorIsOwner || existingMember == null) sanitized
            else sanitized.copy(salary = existingMember.parsedPermissions.salary)
        }
        val effectiveAll = allSchools
        val effectiveSchools = if (effectiveAll) emptyList() else selectedSchools.toList()
        val effectiveCustomName = when {
            selectedSavedRoleId.isNotBlank() -> customRoleName.trim()
            selectedPreset == RolePresetOption.FEE_CLERK -> customRoleName.trim().ifBlank { "Fee Clerk" }
            selectedPreset == RolePresetOption.LIBRARIAN -> customRoleName.trim().ifBlank { "Librarian" }
            selectedPreset == RolePresetOption.OTHER -> customRoleName.trim()
            else -> ""
        }
        val isTeacherApprove = joinRequest != null && role == OrgRole.TEACHER && canEditTeachers
        return MemberAccessDialogResult(
            role = role,
            allSchools = effectiveAll,
            schoolIds = effectiveSchools,
            permissions = effectivePerms,
            customRoleName = effectiveCustomName,
            savedRoleId = selectedSavedRoleId,
            saveAsReusableRoleName = if (saveAsReusableRole && actorIsAdmin && selectedSavedRoleId.isBlank()) {
                effectiveCustomName.takeIf { it.isNotBlank() }
            } else null,
            linkTeacherProfileId = if (isTeacherApprove && teacherLinkMode == "LINK_EXISTING") {
                selectedTeacherId.takeIf { it.isNotBlank() }
            } else null,
            createTeacherDirectoryEntry = isTeacherApprove && teacherLinkMode == "AUTO_CREATE"
        )
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = title,
        subtitle = subtitle.ifBlank { null },
        confirmLabel = confirmLabel,
        confirmEnabled = customNameError == null,
        onConfirm = {
            val result = buildResult()
            if (existingMember != null) {
                val diff = MemberAccessChangeDiff.compute(
                    oldRole = existingMember.orgRole,
                    newRole = result.role,
                    oldCustomRoleName = existingMember.customRoleName,
                    newCustomRoleName = result.customRoleName,
                    oldAllSchools = existingMember.allSchools,
                    newAllSchools = result.allSchools,
                    oldSchoolIds = existingMember.schools,
                    newSchoolIds = result.schoolIds,
                    oldPermissions = existingMember.parsedPermissions,
                    newPermissions = result.permissions
                )
                if (diff.hasAnyReduction) {
                    pendingReductionConfirm = result to diff
                    return@GlassDialog
                }
            }
            onConfirm(result)
        },
        dismissLabel = "Cancel",
        onDismiss = onDismiss,
        confirmTestTag = "confirm_member_access_button"
    ) {
        if (joinRequest != null) {
            Surface(
                shape = RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.md),
                color = colors.solidSubtleSurface,
                border = BorderStroke(1.dp, colors.solidBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = joinRequest.email.ifBlank { "No email" } +
                            if (joinRequest.phone.isNotBlank()) " • ${joinRequest.phone}" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                    if (joinRequest.message.isNotBlank()) {
                        Text(
                            text = "\"${joinRequest.message}\"",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textPrimary
                        )
                    }
                }
            }
        }

        Text(
            text = if (isHindi) "रोल चुनें" else "Choose Role",
            style = MaterialTheme.typography.labelLarge,
            color = colors.primaryAccent
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            visiblePresets.forEach { preset ->
                GlassChip(
                    label = preset.localizedLabel(isHindi),
                    selected = selectedSavedRoleId.isBlank() && selectedPreset == preset,
                    onClick = {
                        selectedPreset = preset
                        selectedSavedRoleId = ""
                        role = preset.underlyingRole
                        customRoleName = preset.defaultCustomRoleName
                        permissions = preset.defaultPermissions()
                        if (preset.isTransportOnly) {
                            allSchools = false
                            selectedSchools.clear()
                        } else if (!allSchools && selectedSchools.isEmpty()) {
                            availableSchools.firstOrNull()?.first?.let { selectedSchools.add(it) }
                        }
                        if (preset != RolePresetOption.OTHER) saveAsReusableRole = false
                    },
                    modifier = Modifier.testTag("role_preset_${preset.name}")
                )
            }
        }
        Text(
            text = if (selectedSavedRoleId.isNotBlank()) {
                if (isHindi) {
                    "सेव्ड रोल '${customRoleName}' उपयोग में है। आप नीचे किसी भी मॉड्यूल को बदल सकते हैं।"
                } else {
                    "Using saved role '${customRoleName}'. You can adjust any module below."
                }
            } else {
                selectedPreset.localizedSubtitle(isHindi)
            },
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary
        )
        if (isTransportOnlyRole) {
            StatusMessageBox(
                tone = StatusMessageTone.INFO,
                cornerRadius = 10.dp,
                contentPadding = 10.dp,
                modifier = Modifier.testTag("driver_helper_app_hint")
            ) { palette ->
                Text(
                    text = if (isHindi) {
                        "ड्राइवर/हेल्पर केवल School Transport ऐप का उपयोग कर सकते हैं।"
                    } else {
                        "Driver/Helper can only use the School Transport app."
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.titleColor
                )
                Text(
                    text = if (isHindi) {
                        "इस रोल में मुख्य स्कूल ऐप के सभी 23 मॉड्यूल बंद (NONE) रहते हैं। स्वीकृति के बाद Transport टैब से बस लिंक कोड दें।"
                    } else {
                        "All 23 school modules stay NONE. After approving, share a bus link code from the Transport tab."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.contentColor
                )
            }
        } else if (!actorIsOwner) {
            Text(
                text = "Note: Only the organisation Owner can assign Salary permissions.",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary
            )
        }

        if (savedRoles.isNotEmpty()) {
            Text(
                text = "Saved Custom Roles",
                style = MaterialTheme.typography.labelMedium,
                color = colors.primaryAccent
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                savedRoles.forEach { saved ->
                    GlassChip(
                        label = saved.name,
                        selected = selectedSavedRoleId == saved.id,
                        onClick = {
                            selectedSavedRoleId = saved.id
                            selectedPreset = RolePresetOption.OTHER
                            role = OrgRole.OTHER
                            customRoleName = saved.name
                            permissions = saved.parsedPermissions
                            saveAsReusableRole = false
                        },
                        modifier = Modifier.testTag("saved_role_chip_${saved.id}")
                    )
                }
            }
        }

        if (selectedPreset == RolePresetOption.OTHER || selectedPreset == RolePresetOption.FEE_CLERK || selectedPreset == RolePresetOption.LIBRARIAN) {
            GlassTextField(
                value = customRoleName,
                onValueChange = {
                    customRoleName = it.take(SavedRoleValidator.MAX_NAME_LEN)
                    if (selectedSavedRoleId.isNotBlank()) selectedSavedRoleId = ""
                },
                label = if (needsCustomName) "Custom Role Name *" else "Role Label",
                placeholder = "e.g. Exam Coordinator, Lab Incharge",
                singleLine = true,
                modifier = Modifier.testTag("custom_role_name_input")
            )
            if (customNameError != null) {
                Text(
                    text = customNameError,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            if (joinRequest != null && actorIsAdmin && selectedSavedRoleId.isBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { saveAsReusableRole = !saveAsReusableRole },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = saveAsReusableRole,
                        onCheckedChange = { saveAsReusableRole = it },
                        modifier = Modifier.testTag("save_reusable_role_checkbox")
                    )
                    Text(
                        text = "Save as reusable role for this organisation",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textPrimary
                    )
                }
            }
        }

        if (!isTransportOnlyRole) {
            HorizontalDivider(color = colors.solidBorder)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Access to All Schools",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = allSchools,
                    onCheckedChange = { allSchools = it },
                    modifier = Modifier.testTag("all_schools_switch")
                )
            }

            if (!allSchools) {
                Text("Allowed Schools:", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                availableSchools.forEach { (docId, name) ->
                    val checked = docId in selectedSchools
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable {
                                if (checked) selectedSchools.remove(docId) else selectedSchools.add(docId)
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { c ->
                                if (c) {
                                    if (docId !in selectedSchools) selectedSchools.add(docId)
                                } else {
                                    selectedSchools.remove(docId)
                                }
                            }
                        )
                        Text(name, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                    }
                }
            }

            if (joinRequest != null && role == OrgRole.TEACHER && canEditTeachers) {
                HorizontalDivider(color = colors.solidBorder)
                Text(
                    text = "Link to Teacher Profile",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.primaryAccent
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GlassChip(
                        label = "Create & Link",
                        selected = teacherLinkMode == "AUTO_CREATE",
                        onClick = { teacherLinkMode = "AUTO_CREATE" },
                        modifier = Modifier.testTag("teacher_link_auto")
                    )
                    if (unlinkedTeachers.isNotEmpty()) {
                        GlassChip(
                            label = "Link Existing",
                            selected = teacherLinkMode == "LINK_EXISTING",
                            onClick = { teacherLinkMode = "LINK_EXISTING" },
                            modifier = Modifier.testTag("teacher_link_existing")
                        )
                    }
                    GlassChip(
                        label = "Link Later",
                        selected = teacherLinkMode == "NONE",
                        onClick = { teacherLinkMode = "NONE" },
                        modifier = Modifier.testTag("teacher_link_none")
                    )
                }
                if (teacherLinkMode == "LINK_EXISTING" && unlinkedTeachers.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        unlinkedTeachers.forEach { teacher ->
                            GlassChip(
                                label = teacher.name,
                                selected = selectedTeacherId == teacher.id,
                                onClick = { selectedTeacherId = teacher.id }
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = colors.solidBorder)

            GroupedModulePermissionsEditor(
                permissions = permissions,
                onPermissionsChange = { permissions = it },
                actorIsOwner = actorIsOwner,
                lockedAsAdmin = false
            )
        }
    }

    pendingReductionConfirm?.let { (result, diff) ->
        ConfirmPermissionReductionDialog(
            memberName = existingMember?.name.orEmpty(),
            diff = diff,
            onConfirm = {
                pendingReductionConfirm = null
                onConfirm(result)
            },
            onDismiss = { pendingReductionConfirm = null }
        )
    }
}

@Composable
fun ConfirmPermissionReductionDialog(
    memberName: String,
    diff: MemberAccessChangeDiff,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    GlassDialog(
        onDismissRequest = onDismiss,
        title = "Confirm Reducing Access",
        subtitle = "Changes apply immediately on the server for $memberName.",
        icon = Icons.Default.WarningAmber,
        confirmLabel = "Apply Reduced Access",
        isDestructiveConfirm = true,
        onConfirm = onConfirm,
        dismissLabel = "Go Back",
        onDismiss = onDismiss,
        confirmTestTag = "confirm_reduce_permissions_button"
    ) {
        StatusMessageBox(
            tone = StatusMessageTone.WARNING,
            cornerRadius = 10.dp,
            contentPadding = 10.dp
        ) { palette ->
            if (diff.roleDemoted) {
                Text(
                    text = "• Role lowered: ${diff.oldRole.label} → ${diff.newRole.label}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.contentColor
                )
            }
            if (diff.schoolsNarrowed) {
                Text(
                    text = "• School access narrowed to fewer schools",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.contentColor
                )
            }
            diff.reducedModules.forEach { change ->
                Text(
                    text = "• ${change.module.label}: ${change.before.label} → ${change.after.label}",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.contentColor
                )
            }
        }
        Text(
            text = "An audit log entry will record who made this change and when.",
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary
        )
    }
}

@Composable
fun RejectJoinRequestDialog(
    request: CloudJoinRequest,
    onConfirmReject: (reason: String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    var reason by remember { mutableStateOf("") }
    GlassDialog(
        onDismissRequest = onDismiss,
        title = "Reject ${request.name.ifBlank { "Applicant" }}?",
        subtitle = "You can optionally add a short note. The applicant will see it on their status screen and may send a new request later.",
        confirmLabel = "Reject Request",
        isDestructiveConfirm = true,
        onConfirm = { onConfirmReject(reason.trim()) },
        dismissLabel = "Cancel",
        onDismiss = onDismiss,
        confirmTestTag = "confirm_reject_request_button"
    ) {
        GlassTextField(
            value = reason,
            onValueChange = { reason = it.take(300) },
            label = "Reason (optional)",
            placeholder = "e.g. Please confirm your phone number with the office",
            singleLine = false,
            maxLines = 3,
            modifier = Modifier.testTag("reject_reason_input")
        )
        Text(
            text = "${reason.length}/300 characters",
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SavedRolesManagementSection(
    savedRoles: List<CloudSavedRole>,
    orgMembers: List<CloudMember>,
    actorIsOwner: Boolean,
    actorIsAdmin: Boolean,
    onSaveRole: (roleId: String?, name: String, permissions: MemberPermissions, applyToMembers: Boolean, onDone: (Boolean) -> Unit) -> Unit,
    onDeleteRole: (CloudSavedRole) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingRole by remember { mutableStateOf<CloudSavedRole?>(null) }
    var deletingRole by remember { mutableStateOf<CloudSavedRole?>(null) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (actorIsAdmin) {
            GlassButton(
                text = "New Saved Role",
                onClick = { showCreateDialog = true },
                variant = GlassButtonVariant.Primary,
                leadingIcon = Icons.Default.Add,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("create_saved_role_button")
            )
        }

        if (savedRoles.isEmpty()) {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                intensity = GlassIntensity.Subtle
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.Security, contentDescription = null, tint = colors.primaryAccent)
                    Text(
                        text = "No custom saved roles yet. Save a reusable role (e.g. Exam Coordinator or Library Staff) to assign it in one tap.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }
        } else {
            savedRoles.forEach { role ->
                val assignedCount = orgMembers.count {
                    it.status == MemberStatus.ACTIVE.wireValue && it.savedRoleId == role.id
                }
                val canDelete = actorIsAdmin && SavedRoleValidator.canDeleteSavedRole(assignedCount) == null
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("saved_role_card_${role.id}")
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                AdaptiveTitleText(
                                    text = role.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2
                                )
                                Text(
                                    text = OrgMemberRoleDisplay.summarizePermissions(role.parsedPermissions),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.primaryAccent
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.sm),
                                color = if (assignedCount > 0) MaterialTheme.colorScheme.secondaryContainer
                                else colors.solidSubtleSurface
                            ) {
                                Text(
                                    text = if (assignedCount == 0) "Unused" else "$assignedCount member(s)",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        if (actorIsAdmin) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                GlassButton(
                                    text = "Edit / Rename",
                                    onClick = { editingRole = role },
                                    variant = GlassButtonVariant.Secondary,
                                    leadingIcon = Icons.Default.Edit,
                                    modifier = Modifier.testTag("edit_saved_role_${role.id}")
                                )
                                IconButton(
                                    onClick = { deletingRole = role },
                                    enabled = canDelete,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(48.dp)
                                        .testTag("delete_saved_role_${role.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = "Delete saved role ${role.name}",
                                        tint = if (canDelete) MaterialTheme.colorScheme.error else colors.textSecondary.copy(alpha = 0.4f)
                                    )
                                }
                            }
                            if (!canDelete) {
                                Text(
                                    text = "In use by $assignedCount active member(s) — reassign them before deleting.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        SavedRoleEditorDialog(
            existingRole = null,
            existingRoleNames = savedRoles.map { it.name },
            assignedMemberCount = 0,
            actorIsOwner = actorIsOwner,
            onSave = { name, perms, applyToMembers ->
                onSaveRole(null, name, perms, applyToMembers) { ok ->
                    if (ok) showCreateDialog = false
                }
            },
            onDismiss = { showCreateDialog = false }
        )
    }

    editingRole?.let { target ->
        val assignedCount = orgMembers.count {
            it.status == MemberStatus.ACTIVE.wireValue && it.savedRoleId == target.id
        }
        SavedRoleEditorDialog(
            existingRole = target,
            existingRoleNames = savedRoles.map { it.name },
            assignedMemberCount = assignedCount,
            actorIsOwner = actorIsOwner,
            onSave = { name, perms, applyToMembers ->
                onSaveRole(target.id, name, perms, applyToMembers) { ok ->
                    if (ok) editingRole = null
                }
            },
            onDismiss = { editingRole = null }
        )
    }

    deletingRole?.let { target ->
        GlassDialog(
            onDismissRequest = { deletingRole = null },
            title = "Delete '${target.name}'?",
            subtitle = "No active members use this saved role. Deleting it removes it from role templates.",
            confirmLabel = "Delete Role",
            isDestructiveConfirm = true,
            onConfirm = {
                onDeleteRole(target)
                deletingRole = null
            },
            dismissLabel = "Cancel",
            onDismiss = { deletingRole = null },
            confirmTestTag = "confirm_delete_saved_role_button"
        ) {}
    }
}

@Composable
fun SavedRoleEditorDialog(
    existingRole: CloudSavedRole?,
    existingRoleNames: List<String>,
    assignedMemberCount: Int,
    actorIsOwner: Boolean,
    onSave: (name: String, permissions: MemberPermissions, applyToMembers: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(existingRole?.name.orEmpty()) }
    var permissions by remember { mutableStateOf(existingRole?.parsedPermissions ?: MemberPermissions()) }
    var askApplyPrompt by remember { mutableStateOf(false) }

    val nameError = SavedRoleValidator.validateName(
        rawName = name,
        existingNames = existingRoleNames,
        ignoreCurrentName = existingRole?.name
    )

    GlassDialog(
        onDismissRequest = onDismiss,
        title = if (existingRole == null) "New Saved Role" else "Edit Saved Role",
        subtitle = "Define reusable permissions across all 5 app sections.",
        confirmLabel = if (existingRole == null) "Create Role" else "Save Role",
        confirmEnabled = nameError == null,
        onConfirm = {
            if (existingRole != null && assignedMemberCount > 0) {
                askApplyPrompt = true
            } else {
                onSave(name.trim(), SavedRoleValidator.sanitizePermissions(permissions, actorIsOwner), false)
            }
        },
        dismissLabel = "Cancel",
        onDismiss = onDismiss,
        confirmTestTag = "confirm_save_role_button"
    ) {
        GlassTextField(
            value = name,
            onValueChange = { name = it.take(SavedRoleValidator.MAX_NAME_LEN) },
            label = "Role Name *",
            placeholder = "e.g. Exam Coordinator",
            singleLine = true,
            modifier = Modifier.testTag("saved_role_name_input")
        )
        if (nameError != null) {
            Text(text = nameError, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
        }
        GroupedModulePermissionsEditor(
            permissions = permissions,
            onPermissionsChange = { permissions = it },
            actorIsOwner = actorIsOwner,
            lockedAsAdmin = false
        )
    }

    if (askApplyPrompt && existingRole != null) {
        val safePerms = SavedRoleValidator.sanitizePermissions(permissions, actorIsOwner)
        GlassDialog(
            onDismissRequest = { askApplyPrompt = false },
            title = "Apply to Existing Members?",
            subtitle = "$assignedMemberCount active member(s) currently have '${existingRole.name}'. Do you want to update their permissions right away?",
            confirmLabel = "Update Role & $assignedMemberCount Member(s)",
            onConfirm = {
                askApplyPrompt = false
                onSave(name.trim(), safePerms, true)
            },
            dismissLabel = "Save Role Only",
            onDismiss = {
                askApplyPrompt = false
                onSave(name.trim(), safePerms, false)
            },
            confirmTestTag = "apply_saved_role_to_members_button",
            dismissTestTag = "save_role_only_button"
        ) {}
    }
}
