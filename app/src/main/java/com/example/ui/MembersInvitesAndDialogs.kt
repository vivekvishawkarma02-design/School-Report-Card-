package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.cloud.CloudAuditLog
import com.example.data.cloud.CloudInviteCode
import com.example.data.cloud.CloudJoinRequest
import com.example.data.cloud.CloudMember
import com.example.domain.MemberAccessProfile
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OrgAccessEvaluator
import com.example.domain.OrgRole
import com.example.ui.design.DesignTokens
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassTextField
import com.example.ui.theme.AbsentAmber
import com.example.ui.theme.AppTheme
import com.example.ui.theme.FailRed
import com.example.domain.i18n.suiteUiStr

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun JoinRequestAdminCard(
    request: CloudJoinRequest,
    canApprove: Boolean,
    onApproveClick: () -> Unit,
    onRejectClick: () -> Unit,
    modifier: Modifier = Modifier,
    isHindi: Boolean = com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi"
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii
    val dateLabel = request.createdAt?.toDate()?.let {
        com.example.ui.design.formatIstDateTime(it.time, isHindi = isHindi)
    } ?: p10Label(isHindi, "अभी", "Just now")
    GlassCard(
        borderOverride = BorderStroke(1.dp, AbsentAmber.copy(alpha = 0.55f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("join_request_card_${request.uid}")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    AdaptiveTitleText(
                        text = request.name.ifBlank { p10Label(isHindi, "आवेदक", "Applicant") },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2
                    )
                    if (request.email.isNotBlank()) {
                        Text(
                            text = request.email,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (request.phone.isNotBlank()) {
                        Text(
                            text = p10Fmt(isHindi, "फ़ोन: {0}", "Phone: {0}", request.phone),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    val reqKnownRole = OrgRole.fromRawOrNull(request.requestedRole)
                    if (reqKnownRole != null && reqKnownRole.isTransportOnly) {
                        Text(
                            text = p10Fmt(isHindi, "अनुरोधित भूमिका: {0}", "Requested role: {0}", reqKnownRole.label),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.primaryAccent
                        )
                    }
                    Text(
                        text = p10Fmt(isHindi, "अनुरोध तिथि: {0}", "Requested on {0}", dateLabel),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }
                Spacer(modifier = Modifier.width(spacing.sm))
                StatusChip(
                    label = p10Label(isHindi, "लंबित", "Pending"),
                    tone = StatusTone.WARNING,
                    isHindi = isHindi
                )
            }
            if (request.message.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(radii.sm),
                    color = colors.solidSubtleSurface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "\"${request.message}\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textPrimary,
                        modifier = Modifier.padding(DesignTokens.Spacing.sm + 2.dp)
                    )
                }
            }
            if (canApprove) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(spacing.sm)
                ) {
                    GlassButton(
                        text = p10Label(isHindi, "स्वीकृत करें", "Approve"),
                        onClick = onApproveClick,
                        variant = GlassButtonVariant.Primary,
                        leadingIcon = Icons.Default.Check,
                        modifier = Modifier.testTag("approve_request_${request.uid}")
                    )
                    GlassButton(
                        text = p10Label(isHindi, "अस्वीकार करें", "Reject"),
                        onClick = onRejectClick,
                        variant = GlassButtonVariant.Secondary,
                        isDestructive = true,
                        leadingIcon = Icons.Default.Close,
                        modifier = Modifier.testTag("reject_request_${request.uid}")
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InviteCodeCard(
    invite: CloudInviteCode,
    orgCode: String,
    canRevoke: Boolean,
    onCopy: () -> Unit,
    onRevoke: () -> Unit,
    modifier: Modifier = Modifier,
    isHindi: Boolean = com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi"
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val expired = invite.expiredNow()
    val statusText = when {
        invite.used -> p10Label(isHindi, "उपयोग किया", "Used")
        expired -> p10Label(isHindi, "समाप्त", "Expired")
        else -> p10Label(isHindi, "सक्रिय", "Active")
    }
    val statusTone = if (invite.used || expired) StatusTone.ERROR else StatusTone.SUCCESS
    val expFormatted = invite.expiresAt?.toDate()?.let {
        com.example.ui.design.formatIstDateTime(it.time, isHindi = isHindi)
    } ?: "—"

    GlassCard(modifier = modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    AdaptiveTitleText(
                        text = invite.code,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.primaryAccent,
                        maxLines = 1
                    )
                    Text(
                        text = p10Fmt(isHindi, "संस्थान: @{0} • भूमिका: {1}", "Org: @{0} • Preset: {1}", com.example.domain.OrgCodeGenerator.displayCode(orgCode), invite.roleEnum.localizedShortLabel(isHindi)),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                StatusChip(
                    label = statusText,
                    tone = statusTone,
                    isHindi = isHindi
                )
            }
            Text(
                text = p10Fmt(
                    isHindi,
                    "समाप्ति: {0} • स्कूल: {1}",
                    "Expires: {0} • Schools: {1}",
                    expFormatted,
                    if (invite.allSchools) p10Label(isHindi, "सभी", "All") else p10Fmt(isHindi, "{0} चयनित", "{0} selected", invite.schools.size)
                ),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                verticalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                if (!invite.used && !expired) {
                    GlassButton(
                        text = p10Label(isHindi, "आमंत्रण कॉपी करें", "Copy Invite"),
                        onClick = onCopy,
                        variant = GlassButtonVariant.Secondary,
                        leadingIcon = Icons.Default.ContentCopy
                    )
                }
                if (canRevoke) {
                    GlassButton(
                        text = p10Label(isHindi, "निरस्त करें", "Revoke"),
                        onClick = onRevoke,
                        variant = GlassButtonVariant.Text,
                        isDestructive = true
                    )
                }
            }
        }
    }
}

@Composable
internal fun AuditLogRowCard(
    log: CloudAuditLog,
    deletedUserUids: Set<String> = emptySet(),
    modifier: Modifier = Modifier,
    isHindi: Boolean = com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi"
) {
    val colors = AppTheme.colors
    val timeText = log.createdAt?.toDate()?.let {
        com.example.ui.design.formatIstDateTime(it.time, isHindi = isHindi)
    } ?: p10Label(isHindi, "अभी", "Just now")
    val resolvedAuthor = com.example.domain.AuthorDisplayHelper.resolveAuthorName(
        authorUid = log.actorUid,
        storedName = log.actorName,
        deletedUserUids = deletedUserUids
    )
    GlassCard(modifier = modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AdaptiveTitleText(
                    text = log.action.replace('_', ' '),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.primaryAccent,
                    maxLines = 2,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(DesignTokens.Spacing.sm))
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                    maxLines = 1
                )
            }
            Text(log.summary, style = MaterialTheme.typography.bodySmall, color = colors.textPrimary)
            Text(
                text = p10Fmt(isHindi, "{0} द्वारा", "By {0}", resolvedAuthor),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CreateInviteDialog(
    availableSchools: List<Pair<String, String>>,
    actorIsOwner: Boolean,
    savedRoles: List<com.example.data.cloud.CloudSavedRole>,
    isHindi: Boolean = false,
    onCreate: (OrgRole, Boolean, List<String>, MemberPermissions, Int) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    var role by remember { mutableStateOf(OrgRole.TEACHER) }
    var selectedSavedRoleId by remember { mutableStateOf("") }
    var permissions by remember { mutableStateOf(MemberPermissions.presetFor(OrgRole.TEACHER)) }
    var allSchools by remember { mutableStateOf(true) }
    val selectedSchools = remember {
        mutableStateListOf<String>().apply {
            availableSchools.firstOrNull()?.first?.let { add(it) }
        }
    }
    var hours by remember { mutableIntStateOf(48) }
    val assignableRoles = remember { OrgRole.assignablePresets }
    val isTransportOnly = role.isTransportOnly && selectedSavedRoleId.isBlank()

    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, "नया एकबारगी आमंत्रण कोड", "New One-Time Invite Code"),
        confirmLabel = p10Label(isHindi, "कोड बनाएँ", "Generate Code"),
        onConfirm = {
            if (isTransportOnly) {
                onCreate(role, false, emptyList(), MemberPermissions(), hours)
            } else {
                onCreate(
                    role,
                    allSchools,
                    selectedSchools.toList(),
                    com.example.domain.SavedRoleValidator.sanitizePermissions(permissions, actorIsOwner),
                    hours
                )
            }
        },
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
        onDismiss = onDismiss,
        confirmTestTag = "confirm_create_invite_button"
    ) {
        Text(p10Label(isHindi, "प्रीसेट भूमिका", "Preset Role"), style = MaterialTheme.typography.labelLarge, color = colors.primaryAccent)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs + 2.dp),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs + 2.dp)
        ) {
            assignableRoles.forEach { preset ->
                GlassChip(
                    label = preset.localizedShortLabel(isHindi),
                    selected = selectedSavedRoleId.isBlank() && role == preset,
                    onClick = {
                        selectedSavedRoleId = ""
                        role = preset
                        permissions = MemberPermissions.presetFor(preset)
                        if (preset.isTransportOnly) {
                            allSchools = false
                            selectedSchools.clear()
                        }
                    },
                    modifier = Modifier.testTag("invite_role_${preset.name}")
                )
            }
        }
        if (isTransportOnly) {
            com.example.ui.designsystem.StatusMessageBox(
                tone = com.example.ui.designsystem.StatusMessageTone.INFO,
                cornerRadius = AppTheme.radii.sm,
                contentPadding = DesignTokens.Spacing.sm + 2.dp,
                modifier = Modifier.testTag("invite_driver_helper_hint")
            ) { palette ->
                Text(
                    text = suiteUiStr(isHindi, "ड्राइवर/हेल्पर केवल School Transport ऐप का उपयोग कर सकते हैं।", "Driver/Helper can only use the School Transport app."),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.titleColor
                )
            }
        }
        if (savedRoles.isNotEmpty()) {
            Text(p10Label(isHindi, "या सहेजी गई कस्टम भूमिका", "Or Saved Custom Role"), style = MaterialTheme.typography.labelMedium, color = colors.primaryAccent)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs + 2.dp),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs + 2.dp)
            ) {
                savedRoles.forEach { saved ->
                    GlassChip(
                        label = saved.name,
                        selected = selectedSavedRoleId == saved.id,
                        onClick = {
                            selectedSavedRoleId = saved.id
                            role = OrgRole.OTHER
                            permissions = saved.parsedPermissions
                        }
                    )
                }
            }
        }

        Text(p10Label(isHindi, "वैधता अवधि", "Expires In"), style = MaterialTheme.typography.labelLarge, color = colors.primaryAccent)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs + 2.dp),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs + 2.dp)
        ) {
            listOf(24 to p10Label(isHindi, "24 घंटे", "24h"), 48 to p10Label(isHindi, "48 घंटे", "48h"), 168 to p10Label(isHindi, "7 दिन", "7 days")).forEach { (h, label) ->
                GlassChip(
                    label = label,
                    selected = hours == h,
                    onClick = { hours = h }
                )
            }
        }

        if (!isTransportOnly) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = DesignTokens.Spacing.minTouchTarget),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(p10Label(isHindi, "सभी स्कूल", "All Schools"), style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                Switch(
                    checked = allSchools,
                    onCheckedChange = { allSchools = it }
                )
            }

            if (!allSchools) {
                availableSchools.forEach { (docId, name) ->
                    val checked = docId in selectedSchools
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = DesignTokens.Spacing.minTouchTarget)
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
        }
    }
}

@Composable
fun TransferOwnershipDialog(
    orgName: String,
    orgCode: String,
    targetMember: CloudMember,
    onConfirmTransfer: (typedOrgCode: String) -> Unit,
    onDismiss: () -> Unit,
    isHindi: Boolean = com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi"
) {
    val colors = AppTheme.colors
    var typedCode by remember { mutableStateOf("") }
    val checklist = remember(orgCode, typedCode, targetMember.uid, targetMember.status) {
        val ownerActor = MemberAccessProfile(
            uid = "__current_owner__",
            role = OrgRole.OWNER,
            status = MemberStatus.ACTIVE,
            allSchools = true,
            allowedSchoolIds = emptyList(),
            permissions = MemberPermissions.presetFor(OrgRole.OWNER)
        )
        OrgAccessEvaluator.validateOwnershipTransferConfirmation(
            actor = ownerActor,
            target = targetMember.toAccessProfile(),
            typedCode = typedCode,
            expectedOrgCode = orgCode
        )
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Fmt(isHindi, "स्वामित्व {0} को सौंपें?", "Transfer Ownership to {0}?", targetMember.name.ifBlank { targetMember.email }),
        confirmLabel = p10Label(isHindi, "स्वामित्व ट्रांसफ़र करें", "Transfer Ownership"),
        onConfirm = {
            if (checklist.canConfirmTransfer) {
                onConfirmTransfer(typedCode)
            }
        },
        confirmEnabled = checklist.canConfirmTransfer,
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
        onDismiss = onDismiss,
        confirmTestTag = "transfer_ownership_confirm_button"
    ) {
        Text(
            text = p10Fmt(isHindi, "{0} '{1}' के एकमात्र स्वामी बन जाएँगे और उन्हें सदस्य, भूमिका, हस्ताक्षर, सेटिंग्स, बैकअप व संस्थान हटाने का पूरा अधिकार मिलेगा।", "{0} will become the sole Owner of '{1}' with full control over members, roles, signatures, settings, backups, and deleting the organisation.", targetMember.name.ifBlank { targetMember.email }, orgName),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary,
            modifier = Modifier.testTag("transfer_ownership_summary_new_owner")
        )
        Text(
            text = p10Fmt(isHindi, "आपका खाता '{0}' (मानक स्टाफ भूमिका, बिना स्वामी अधिकार) में बदल जाएगा। केवल नए स्वामी ही आपकी अनुमतियाँ बदल सकते हैं या स्वामित्व वापस कर सकते हैं।", "Your account will be changed to '{0}' (standard staff role without Owner management powers). Only the new Owner will be able to change your permissions or transfer ownership back.", OrgAccessEvaluator.FORMER_OWNER_CUSTOM_ROLE_NAME),
            style = MaterialTheme.typography.bodySmall,
            color = FailRed,
            modifier = Modifier.testTag("transfer_ownership_summary_former_owner")
        )
        Text(
            text = p10Fmt(isHindi, "पुष्टि के लिए सटीक संस्थान कोड टाइप करें: {0}", "To confirm, type the exact school code: {0}", com.example.domain.OrgCodeGenerator.displayCode(checklist.expectedOrgCode)),
            style = MaterialTheme.typography.labelLarge,
            color = colors.primaryAccent,
            fontWeight = FontWeight.SemiBold
        )
        GlassTextField(
            value = typedCode,
            onValueChange = { typedCode = it },
            label = p10Fmt(isHindi, "संस्थान कोड टाइप करें ({0})", "Type School Code ({0})", checklist.expectedOrgCode),
            placeholder = checklist.expectedOrgCode,
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("transfer_ownership_code_input")
        )
    }
}

@Composable
fun MembersActionErrorDialog(
    state: com.example.util.MembersActionErrorDialogState,
    isHindi: Boolean = false,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii
    GlassDialog(
        onDismissRequest = onDismiss,
        title = state.titleEn,
        subtitle = state.titleHi.takeIf { it.isNotBlank() },
        confirmLabel = suiteUiStr(isHindi, "ठीक है", "OK"),
        onConfirm = onDismiss,
        dismissLabel = null,
        onDismiss = null,
        isDestructiveConfirm = false,
        confirmTestTag = "dismiss_members_error_dialog_button",
        modifier = Modifier.testTag("members_action_error_dialog")
    ) {
        com.example.ui.designsystem.StatusMessageBox(
            tone = com.example.ui.designsystem.StatusMessageTone.DANGER,
            cornerRadius = radii.sm,
            contentPadding = spacing.md
        ) { errPalette ->
            Text(
                text = state.stepProgressEn,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = errPalette.titleColor,
                modifier = Modifier.testTag("members_error_dialog_step_en")
            )
            if (state.stepProgressHi.isNotBlank()) {
                Text(
                    text = state.stepProgressHi,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = errPalette.contentColor,
                    modifier = Modifier.testTag("members_error_dialog_step_hi")
                )
            }
        }

        if (state.friendlyMessageEn.isNotBlank()) {
            Text(
                text = state.friendlyMessageEn,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary,
                modifier = Modifier.testTag("members_error_dialog_friendly_en")
            )
        }
        if (state.friendlyMessageHi.isNotBlank()) {
            Text(
                text = state.friendlyMessageHi,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                modifier = Modifier.testTag("members_error_dialog_friendly_hi")
            )
        }

        Surface(
            shape = RoundedCornerShape(radii.xs),
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(spacing.sm),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = suiteUiStr(isHindi, "तकनीकी विवरण", "Technical Details"),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
                Text(
                    text = state.technicalLine,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = colors.textPrimary,
                    modifier = Modifier.testTag("members_error_dialog_tech_line")
                )
            }
        }
    }
}
