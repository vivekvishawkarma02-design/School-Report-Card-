package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.cloud.CloudAuditLog
import com.example.data.cloud.CloudInviteCode
import com.example.data.cloud.CloudJoinRequest
import com.example.data.cloud.CloudMember
import com.example.domain.AccessLevel
import com.example.domain.AppModule
import com.example.domain.MemberAccessProfile
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OrgAccessEvaluator
import com.example.domain.OrgRole
import com.example.ui.designsystem.AdaptiveLabel
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AdaptiveTitleText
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
import com.example.ui.theme.AbsentAmber
import com.example.ui.theme.AppTheme
import com.example.ui.theme.FailRed
import com.example.ui.theme.PassGreen
import com.example.ui.theme.calmEnterOnce
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

import androidx.lifecycle.compose.collectAsStateWithLifecycle

internal enum class MembersDirectoryFilter {
    ALL,
    STAFF,
    TRANSPORT
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MembersScreen(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (onBack != null) {
        BackHandler(onBack = onBack)
    }
    val context = LocalContext.current
    val isHindi = uiState.phase10HindiLabels
    val canEditMembers = uiState.canManageMembers()
    val isAdmin = uiState.isAdmin
    val isOwner = uiState.isOwner
    val busLinkStates by viewModel.busLinkStates.collectAsStateWithLifecycle()

    val linkedBusCountByUid = remember(busLinkStates) {
        val counts = HashMap<String, Int>()
        busLinkStates.values.forEach { state ->
            state.driverUids.forEach { uid ->
                if (uid.isNotBlank()) counts[uid] = (counts[uid] ?: 0) + 1
            }
        }
        counts
    }
    val transportMemberCount = remember(uiState.orgMembers) {
        uiState.orgMembers.count { it.isTransportOnly }
    }
    val staffMemberCount = uiState.orgMembers.size - transportMemberCount
    var directoryFilter by remember { mutableStateOf(MembersDirectoryFilter.ALL) }
    var memberSearchQuery by remember { mutableStateOf("") }
    val filteredMembers = remember(uiState.orgMembers, directoryFilter, memberSearchQuery) {
        val byCategory = when (directoryFilter) {
            MembersDirectoryFilter.ALL -> uiState.orgMembers
            MembersDirectoryFilter.STAFF -> uiState.orgMembers.filterNot { it.isTransportOnly }
            MembersDirectoryFilter.TRANSPORT -> uiState.orgMembers.filter { it.isTransportOnly }
        }
        val q = memberSearchQuery.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) {
            byCategory
        } else {
            byCategory.filter { member ->
                member.name.lowercase(Locale.ROOT).contains(q) ||
                    member.email.lowercase(Locale.ROOT).contains(q) ||
                    member.role.lowercase(Locale.ROOT).contains(q) ||
                    OrgRole.fromRaw(member.role).label.lowercase(Locale.ROOT).contains(q)
            }
        }
    }

    val tabs = remember(isAdmin, uiState.orgMembers.size, uiState.pendingJoinRequestCount, uiState.savedRoles.size) {
        buildList {
            add("Members (${uiState.orgMembers.size})")
            add("Requests (${uiState.pendingJoinRequestCount})")
            add("Roles (${uiState.savedRoles.size})")
            add("Invites")
            if (isAdmin) add("Audit Log")
        }
    }
    var selectedTab by remember { mutableIntStateOf(0) }
    if (selectedTab >= tabs.size) selectedTab = 0

    var editingMember by remember { mutableStateOf<CloudMember?>(null) }
    var removingMember by remember { mutableStateOf<CloudMember?>(null) }
    var transferTarget by remember { mutableStateOf<CloudMember?>(null) }
    var approvingRequest by remember { mutableStateOf<CloudJoinRequest?>(null) }
    var rejectingRequest by remember { mutableStateOf<CloudJoinRequest?>(null) }
    var showCreateInviteDialog by remember { mutableStateOf(false) }

    val schoolItems = remember(uiState.schools, uiState.schoolDocIdByLongId) {
        uiState.schools.mapNotNull { sch ->
            val docId = uiState.schoolDocIdByLongId[sch.id] ?: return@mapNotNull null
            docId to sch.name
        }
    }

    val density = LocalDensity.current
    val fontScale = density.fontScale
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val scrollBottomPadding = com.example.ui.designsystem.rememberScrollBottomPadding()

    GlassBackdropCanvas(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header + Org Code Copy Bar
            GlassSurface(
                shape = RectangleShape,
                intensity = GlassIntensity.Prominent,
                modifier = Modifier.fillMaxWidth()
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(
                            WindowInsets.statusBars
                                .union(WindowInsets.displayCutout)
                                .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                        )
                ) {
                    val isTight = AdaptiveLayoutRules.isTightLayout(maxWidth, fontScale)
                    val orgCode = uiState.activeOrg?.code.orEmpty()
                    Column {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = spacing.lg, vertical = spacing.md),
                            verticalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                            ) {
                                if (onBack != null) {
                                    IconButton(
                                        onClick = onBack,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .size(48.dp)
                                            .testTag("members_back_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = "Back",
                                            tint = colors.primaryAccent
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    AdaptiveTitleText(
                                        text = "Members & Access",
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = colors.primaryAccent,
                                        maxLines = 2
                                    )
                                    val transportSummary = if (transportMemberCount > 0) {
                                        if (isHindi) " • $transportMemberCount ट्रांसपोर्ट" else " • $transportMemberCount transport"
                                    } else ""
                                    Text(
                                        text = "${com.example.ui.designsystem.SchoolIdentityLabels.labelledOrganisationName(uiState.activeOrg, isHindi)} • @$orgCode • ${uiState.orgMembers.size} ${if (isHindi) "सक्रिय सदस्य" else "active member(s)"}$transportSummary",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (orgCode.isNotBlank() && !isTight) {
                                    AdaptiveLabel(
                                        fullText = "Copy Code",
                                        shortText = "Copy",
                                        icon = Icons.Default.ContentCopy,
                                        onClick = {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cm.setPrimaryClip(ClipData.newPlainText("Org Code", orgCode))
                                        },
                                        modifier = Modifier.testTag("copy_org_code_button")
                                    )
                                }
                            }
                            if (orgCode.isNotBlank() && isTight) {
                                GlassButton(
                                    text = "Copy Code (@$orgCode)",
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("Org Code", orgCode))
                                    },
                                    variant = GlassButtonVariant.Secondary,
                                    leadingIcon = Icons.Default.ContentCopy,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("copy_org_code_button")
                                )
                            }
                        }

                        GlassScrollableTabStrip(
                            selectedTabIndex = selectedTab,
                            tabs = tabs.mapIndexed { idx, label -> label to "members_tab_$idx" },
                            onSelectTab = { selectedTab = it }
                        )
                    }
                }
            }

            if (!uiState.isOnline) {
                OfflineActionNoticeBanner(
                    message = "You are offline. Cached member details are visible, while approvals, invite codes, role changes, and removals require an internet connection.",
                    modifier = Modifier.padding(horizontal = spacing.lg, vertical = spacing.sm)
                )
            }

            when (selectedTab) {
                0 -> {
                    // MEMBERS DIRECTORY
                    if (uiState.orgMembers.isEmpty()) {
                        Box(modifier = Modifier.padding(spacing.lg)) {
                            EmptyStatePanel(
                                icon = Icons.Default.People,
                                title = "No members found",
                                message = "Share your Organisation Code or create a one-time invite code to onboard staff."
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = spacing.lg,
                                top = spacing.lg,
                                end = spacing.lg,
                                bottom = scrollBottomPadding
                            ),
                            verticalArrangement = Arrangement.spacedBy(spacing.md)
                        ) {
                            item(key = "members_search_bar") {
                                GlassTextField(
                                    value = memberSearchQuery,
                                    onValueChange = { memberSearchQuery = it },
                                    label = if (isHindi) "स्टाफ या सदस्य खोजें" else "Search staff or members",
                                    placeholder = if (isHindi) "नाम, ईमेल या भूमिका..." else "Name, email, or role...",
                                    singleLine = true,
                                    leadingIcon = Icons.Default.Search,
                                    trailingIcon = if (memberSearchQuery.isNotBlank()) {
                                        {
                                            IconButton(
                                                onClick = { memberSearchQuery = "" },
                                                modifier = Modifier.testTag("members_search_clear_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Close,
                                                    contentDescription = if (isHindi) "साफ़ करें" else "Clear search"
                                                )
                                            }
                                        }
                                    } else null,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("members_search_input")
                                )
                            }
                            item(key = "members_filter_chips") {
                                MembersDirectoryFilterBar(
                                    selectedFilter = directoryFilter,
                                    totalCount = uiState.orgMembers.size,
                                    staffCount = staffMemberCount,
                                    transportCount = transportMemberCount,
                                    isHindi = isHindi,
                                    onSelectFilter = { directoryFilter = it }
                                )
                            }
                            if (filteredMembers.isEmpty()) {
                                item(key = "members_filter_empty") {
                                    EmptyStatePanel(
                                        icon = Icons.Default.People,
                                        title = if (isHindi) "इस फ़िल्टर में कोई सदस्य नहीं" else "No members in this filter",
                                        message = if (directoryFilter == MembersDirectoryFilter.TRANSPORT) {
                                            if (isHindi) {
                                                "अभी कोई ड्राइवर या हेल्पर जोड़ा नहीं गया है। जॉइन रिक्वेस्ट स्वीकार करते समय Driver या Helper चुनें।"
                                            } else {
                                                "No drivers or helpers added yet. Approve a join request or create an invite code with Driver or Helper role."
                                            }
                                        } else {
                                            if (isHindi) "कोई स्टाफ सदस्य नहीं मिला।" else "No school staff members found."
                                        }
                                    )
                                }
                            } else {
                                itemsIndexed(filteredMembers, key = { _, it -> it.uid }) { idx, member ->
                                    val isSelf = member.uid == uiState.currentMember?.uid
                                    val canEditThis = canEditMembers &&
                                        OrgAccessEvaluator.canEditTargetMember(uiState.accessProfile, member.toAccessProfile())
                                    val canRemoveThis = isAdmin &&
                                        OrgAccessEvaluator.canRemoveMember(
                                            uiState.accessProfile,
                                            member.toAccessProfile(),
                                            uiState.orgMembers.map { it.toAccessProfile() }
                                        ) == null
                                    val canTransferThis = isOwner &&
                                        !member.isTransportOnly &&
                                        OrgAccessEvaluator.canTransferOwnership(uiState.accessProfile, member.toAccessProfile()) == null

                                    MemberCard(
                                        member = member,
                                        isSelf = isSelf,
                                        isHindi = isHindi,
                                        linkedBusCount = linkedBusCountByUid[member.uid] ?: 0,
                                        schoolNamesByDocId = schoolItems.toMap(),
                                        canEdit = canEditThis,
                                        canRemove = canRemoveThis,
                                        canTransferOwnership = canTransferThis,
                                        onEdit = { editingMember = member },
                                        onRemove = { removingMember = member },
                                        onTransfer = { transferTarget = member },
                                        modifier = Modifier.calmEnterOnce(index = idx)
                                    )
                                }
                            }
                        }
                    }
                }

                1 -> {
                    // PENDING & RECENT JOIN REQUESTS
                    val pendingOnly = uiState.joinRequests.filter { it.status == "pending" }
                    if (pendingOnly.isEmpty()) {
                        Box(modifier = Modifier.padding(spacing.lg)) {
                            EmptyStatePanel(
                                icon = Icons.Default.PersonAdd,
                                title = "No pending join requests",
                                message = "When a teacher or staff member requests to join using '@${uiState.activeOrg?.code.orEmpty()}', their request and message will appear here."
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = spacing.lg,
                                top = spacing.lg,
                                end = spacing.lg,
                                bottom = scrollBottomPadding
                            ),
                            verticalArrangement = Arrangement.spacedBy(spacing.md)
                        ) {
                            itemsIndexed(pendingOnly, key = { _, it -> it.uid }) { idx, req ->
                                JoinRequestAdminCard(
                                    request = req,
                                    canApprove = canEditMembers,
                                    onApproveClick = { approvingRequest = req },
                                    onRejectClick = { rejectingRequest = req },
                                    modifier = Modifier.calmEnterOnce(index = idx)
                                )
                            }
                        }
                    }
                }

                2 -> {
                    // SAVED CUSTOM ROLES
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = spacing.lg,
                            top = spacing.lg,
                            end = spacing.lg,
                            bottom = scrollBottomPadding
                        ),
                        verticalArrangement = Arrangement.spacedBy(spacing.md)
                    ) {
                        item {
                            SavedRolesManagementSection(
                                savedRoles = uiState.savedRoles,
                                orgMembers = uiState.orgMembers,
                                actorIsOwner = isOwner,
                                actorIsAdmin = isAdmin,
                                onSaveRole = { roleId, name, perms, applyToMembers, onDone ->
                                    viewModel.saveSavedRole(
                                        roleId = roleId,
                                        name = name,
                                        permissions = perms,
                                        applyToExistingMembers = applyToMembers
                                    ) { ok, _ -> onDone(ok) }
                                },
                                onDeleteRole = { role -> viewModel.deleteSavedRole(role) }
                            )
                        }
                    }
                }

                3 -> {
                    // ONE-TIME INVITE CODES
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = spacing.lg,
                            top = spacing.lg,
                            end = spacing.lg,
                            bottom = scrollBottomPadding
                        ),
                        verticalArrangement = Arrangement.spacedBy(spacing.md)
                    ) {
                        if (isAdmin) {
                            item {
                                GlassButton(
                                    text = "Create One-Time Invite Code",
                                    onClick = { showCreateInviteDialog = true },
                                    variant = GlassButtonVariant.Primary,
                                    leadingIcon = Icons.Default.Add,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("create_invite_code_button")
                                )
                            }
                        }
                        if (uiState.inviteCodes.isEmpty()) {
                            item {
                                EmptyStatePanel(
                                    icon = Icons.Default.Key,
                                    title = "No invite codes yet",
                                    message = "Create a one-time invite code with preset role, schools, and permissions so a trusted staff member can join immediately without waiting."
                                )
                            }
                        } else {
                            itemsIndexed(uiState.inviteCodes, key = { _, it -> it.code }) { idx, inv ->
                                InviteCodeCard(
                                    invite = inv,
                                    orgCode = uiState.activeOrg?.code.orEmpty(),
                                    canRevoke = isAdmin,
                                    onCopy = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        val text = "Org Code: ${uiState.activeOrg?.code.orEmpty()} | Invite Code: ${inv.code}"
                                        cm.setPrimaryClip(ClipData.newPlainText("School Invite", text))
                                    },
                                    onRevoke = { viewModel.deleteInviteCode(inv.code) },
                                    modifier = Modifier.calmEnterOnce(index = idx)
                                )
                            }
                        }
                    }
                }

                4 -> {
                    // AUDIT LOG (Admins ONLY)
                    if (uiState.auditLogs.isEmpty()) {
                        Box(modifier = Modifier.padding(spacing.lg)) {
                            EmptyStatePanel(
                                icon = Icons.Default.History,
                                title = "No audit log entries yet",
                                message = "Key actions (member approvals, role changes, marks edits, school updates) are logged automatically here."
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = spacing.lg,
                                top = spacing.lg,
                                end = spacing.lg,
                                bottom = scrollBottomPadding
                            ),
                            verticalArrangement = Arrangement.spacedBy(spacing.sm)
                        ) {
                            itemsIndexed(uiState.auditLogs, key = { _, it -> it.id }) { idx, log ->
                                AuditLogRowCard(
                                    log = log,
                                    deletedUserUids = uiState.deletedUserUids,
                                    modifier = Modifier.calmEnterOnce(index = idx)
                                )
                            }
                            if (uiState.hasMoreAuditLogs) {
                                item(key = "audit_logs_load_more") {
                                    GlassButton(
                                        text = if (uiState.isLoadingMoreAuditLogs) "Loading..." else "Load more",
                                        onClick = { viewModel.loadMoreAuditLogs() },
                                        enabled = !uiState.isLoadingMoreAuditLogs,
                                        variant = GlassButtonVariant.Secondary,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Dialog: Edit Existing Member Access
    editingMember?.let { member ->
        MemberAccessAndApprovalDialog(
            title = "Edit Access: ${member.name}",
            subtitle = member.email.ifBlank { member.uid },
            existingMember = member,
            availableSchools = schoolItems,
            savedRoles = uiState.savedRoles,
            actorIsOwner = isOwner,
            actorIsAdmin = isAdmin,
            confirmLabel = "Save Access",
            isHindi = isHindi,
            onConfirm = { res ->
                viewModel.updateMemberAccess(
                    targetMember = member,
                    newRole = res.role,
                    allSchools = res.allSchools,
                    allowedSchoolIds = res.schoolIds,
                    permissions = res.permissions,
                    customRoleName = res.customRoleName,
                    savedRoleId = res.savedRoleId
                ) { ok, _ ->
                    if (ok) editingMember = null
                }
            },
            onDismiss = { editingMember = null }
        )
    }

    // Dialog: Approve Pending Join Request (choose role, saved/custom role, schools, permissions, teacher link)
    approvingRequest?.let { req ->
        val unlinkedTeachers = remember(uiState.teachers) {
            uiState.teachers.filter { it.active && it.linkedMemberUid.isBlank() }
        }
        MemberAccessAndApprovalDialog(
            title = "Approve ${req.name.ifBlank { "Applicant" }}",
            subtitle = "Choose a role and adjust module permissions before granting access.",
            joinRequest = req,
            availableSchools = schoolItems,
            savedRoles = uiState.savedRoles,
            unlinkedTeachers = unlinkedTeachers,
            canEditTeachers = uiState.canEdit(AppModule.TEACHERS),
            actorIsOwner = isOwner,
            actorIsAdmin = isAdmin,
            confirmLabel = "Approve & Grant Access",
            isHindi = isHindi,
            onConfirm = { res ->
                viewModel.approveJoinRequest(
                    request = req,
                    assignedRole = res.role,
                    allSchools = res.allSchools,
                    allowedSchoolIds = res.schoolIds,
                    permissions = res.permissions,
                    customRoleName = res.customRoleName,
                    savedRoleId = res.savedRoleId,
                    saveAsReusableRoleName = res.saveAsReusableRoleName,
                    linkTeacherProfileId = res.linkTeacherProfileId,
                    createTeacherDirectoryEntry = res.createTeacherDirectoryEntry
                ) { ok, _ ->
                    if (ok) approvingRequest = null
                }
            },
            onDismiss = { approvingRequest = null }
        )
    }

    // Dialog: Reject Pending Join Request (optional short reason)
    rejectingRequest?.let { req ->
        RejectJoinRequestDialog(
            request = req,
            onConfirmReject = { reason ->
                viewModel.rejectJoinRequest(req, reason)
                rejectingRequest = null
            },
            onDismiss = { rejectingRequest = null }
        )
    }

    // Dialog: Create One-Time Invite Code
    if (showCreateInviteDialog) {
        CreateInviteDialog(
            availableSchools = schoolItems,
            actorIsOwner = isOwner,
            savedRoles = uiState.savedRoles,
            isHindi = isHindi,
            onCreate = { role, allSchools, schools, perms, hours ->
                viewModel.createInviteCode(role, allSchools, schools, perms, hours) {
                    showCreateInviteDialog = false
                }
            },
            onDismiss = { showCreateInviteDialog = false }
        )
    }

    // Dialog: Confirm Remove Member
    removingMember?.let { target ->
        ConfirmDangerDialog(
            title = "Remove ${target.name}?",
            message = "This immediately revokes ${target.name}'s access on the server. If their phone is offline, revocation takes effect the next time they connect to the internet.",
            confirmLabel = "Remove Member",
            onConfirm = {
                viewModel.removeMember(target)
                removingMember = null
            },
            onDismiss = { removingMember = null }
        )
    }

    // Dialog: Confirm Transfer Ownership (with typed school code)
    transferTarget?.let { target ->
        TransferOwnershipDialog(
            orgName = uiState.activeOrg?.name.orEmpty(),
            orgCode = uiState.activeOrg?.code.orEmpty(),
            targetMember = target,
            onConfirmTransfer = { typedCode ->
                viewModel.transferOwnership(target, typedCode) {
                    transferTarget = null
                }
            },
            onDismiss = { transferTarget = null }
        )
    }

    // FIX-P3: Centered step-aware error dialog for Members & Access actions
    uiState.membersActionErrorDialog?.let { errorDialog ->
        MembersActionErrorDialog(
            state = errorDialog,
            onDismiss = { viewModel.dismissMembersActionErrorDialog() }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MembersDirectoryFilterBar(
    selectedFilter: MembersDirectoryFilter,
    totalCount: Int,
    staffCount: Int,
    transportCount: Int,
    isHindi: Boolean,
    onSelectFilter: (MembersDirectoryFilter) -> Unit,
    modifier: Modifier = Modifier
) {
    FlowRow(
        modifier = modifier
            .fillMaxWidth()
            .testTag("members_filter_bar"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        GlassChip(
            label = if (isHindi) "सभी ($totalCount)" else "All ($totalCount)",
            selected = selectedFilter == MembersDirectoryFilter.ALL,
            onClick = { onSelectFilter(MembersDirectoryFilter.ALL) },
            modifier = Modifier.testTag("members_filter_all")
        )
        GlassChip(
            label = if (isHindi) "स्कूल स्टाफ ($staffCount)" else "School Staff ($staffCount)",
            selected = selectedFilter == MembersDirectoryFilter.STAFF,
            onClick = { onSelectFilter(MembersDirectoryFilter.STAFF) },
            modifier = Modifier.testTag("members_filter_staff")
        )
        GlassChip(
            label = if (isHindi) "ट्रांसपोर्ट (ड्राइवर/हेल्पर) ($transportCount)" else "Transport (Driver/Helper) ($transportCount)",
            selected = selectedFilter == MembersDirectoryFilter.TRANSPORT,
            onClick = { onSelectFilter(MembersDirectoryFilter.TRANSPORT) },
            modifier = Modifier.testTag("members_filter_transport")
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MemberCard(
    member: CloudMember,
    isSelf: Boolean,
    schoolNamesByDocId: Map<String, String>,
    canEdit: Boolean,
    canRemove: Boolean,
    canTransferOwnership: Boolean,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
    onTransfer: () -> Unit,
    modifier: Modifier = Modifier,
    isHindi: Boolean = false,
    linkedBusCount: Int = 0
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val isTransportOnly = member.isTransportOnly
    val lastActiveMs = member.lastActiveAt?.toDate()?.time ?: 0L
    val isRecentlyOnline = lastActiveMs > 0L && (System.currentTimeMillis() - lastActiveMs) < 5 * 60_000L
    val lastActiveText = when {
        isRecentlyOnline -> "Online now"
        lastActiveMs > 0L -> "Last active ${SimpleDateFormat("dd MMM, hh:mm a", Locale.US).format(Date(lastActiveMs))}"
        else -> "Joined recently"
    }
    val schoolsLabel = if (member.orgRole == OrgRole.OWNER || member.allSchools) {
        "All schools"
    } else if (member.schools.isEmpty()) {
        "No schools assigned"
    } else {
        member.schools.mapNotNull { schoolNamesByDocId[it] }.ifEmpty { member.schools }.joinToString(", ")
    }

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("member_card_${member.uid}")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                StudentPhotoThumbnail(
                    photoBase64 = member.teacherPhotoBase64,
                    studentName = member.name.ifBlank { "M" },
                    size = 44.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AdaptiveTitleText(
                            text = if (isSelf) "${member.name} (You)" else member.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = CircleShape,
                            color = if (isRecentlyOnline) PassGreen else MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.size(8.dp)
                        ) {}
                    }
                    Text(
                        text = "${member.email.ifBlank { member.mobile }} • $lastActiveText",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val badgeBg = when {
                    member.orgRole == OrgRole.OWNER -> MaterialTheme.colorScheme.primaryContainer
                    isTransportOnly -> MaterialTheme.colorScheme.tertiaryContainer
                    else -> MaterialTheme.colorScheme.secondaryContainer
                }
                val badgeFg = when {
                    member.orgRole == OrgRole.OWNER -> MaterialTheme.colorScheme.primary
                    isTransportOnly -> MaterialTheme.colorScheme.onTertiaryContainer
                    else -> MaterialTheme.colorScheme.onSecondaryContainer
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = badgeBg,
                    modifier = Modifier.testTag("member_role_chip_${member.uid}")
                ) {
                    Text(
                        text = member.localizedRoleLabel(isHindi),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = badgeFg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if (isTransportOnly) {
                val busCountText = if (isHindi) {
                    "केवल School Transport ऐप • लिंक्ड बसें: $linkedBusCount"
                } else {
                    "School Transport app only • Linked buses: $linkedBusCount"
                }
                Text(
                    text = busCountText,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    modifier = Modifier.testTag("member_linked_buses_${member.uid}")
                )
            } else {
                Text(
                    text = "Schools: $schoolsLabel • ${com.example.domain.OrgMemberRoleDisplay.summarizePermissions(member.parsedPermissions)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                if (linkedBusCount > 0) {
                    Text(
                        text = if (isHindi) "लिंक्ड बसें: $linkedBusCount" else "Linked buses: $linkedBusCount",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.primaryAccent,
                        modifier = Modifier.testTag("member_linked_buses_${member.uid}")
                    )
                }
            }

            if (member.orgRole == OrgRole.TEACHER && (member.requestedSubjects.isNotEmpty() || member.requestedClasses.isNotEmpty())) {
                Text(
                    text = "Requested: ${member.requestedClasses.joinToString(", ")} • ${member.requestedSubjects.joinToString(", ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            if (canEdit || canRemove || canTransferOwnership) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(spacing.sm)
                ) {
                    if (canEdit) {
                        GlassButton(
                            text = "Edit Access",
                            onClick = onEdit,
                            variant = GlassButtonVariant.Secondary,
                            leadingIcon = Icons.Default.Edit,
                            modifier = Modifier.testTag("edit_member_${member.uid}")
                        )
                    }
                    if (canTransferOwnership) {
                        GlassButton(
                            text = "Make Owner",
                            onClick = onTransfer,
                            variant = GlassButtonVariant.Secondary,
                            leadingIcon = Icons.Default.SwapHoriz,
                            modifier = Modifier.testTag("transfer_owner_${member.uid}")
                        )
                    }
                    if (canRemove) {
                        IconButton(
                            onClick = onRemove,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(48.dp)
                                .testTag("remove_member_${member.uid}")
                        ) {
                            Icon(
                                Icons.Default.DeleteOutline,
                                contentDescription = "Remove member",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun JoinRequestAdminCard(
    request: CloudJoinRequest,
    canApprove: Boolean,
    onApproveClick: () -> Unit,
    onRejectClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val dateLabel = request.createdAt?.toDate()?.let {
        SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US).format(it)
    } ?: "Just now"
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
                        text = request.name.ifBlank { "Applicant" },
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
                            text = "Phone: ${request.phone}",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    val reqKnownRole = OrgRole.fromRawOrNull(request.requestedRole)
                    if (reqKnownRole != null && reqKnownRole.isTransportOnly) {
                        Text(
                            text = "Requested role: ${reqKnownRole.label}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.primaryAccent
                        )
                    }
                    Text(
                        text = "Requested on $dateLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }
                Spacer(modifier = Modifier.width(spacing.sm))
                val pendingPalette = com.example.ui.designsystem.statusMessagePalette(
                    com.example.ui.designsystem.StatusMessageTone.WARNING,
                    colors
                )
                Surface(shape = RoundedCornerShape(8.dp), color = pendingPalette.containerColor) {
                    Text(
                        text = "Pending",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = pendingPalette.titleColor,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            if (request.message.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = colors.solidSubtleSurface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "\"${request.message}\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textPrimary,
                        modifier = Modifier.padding(10.dp)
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
                        text = "Approve",
                        onClick = onApproveClick,
                        variant = GlassButtonVariant.Primary,
                        leadingIcon = Icons.Default.Check,
                        modifier = Modifier.testTag("approve_request_${request.uid}")
                    )
                    GlassButton(
                        text = "Reject",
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
private fun InviteCodeCard(
    invite: CloudInviteCode,
    orgCode: String,
    canRevoke: Boolean,
    onCopy: () -> Unit,
    onRevoke: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val expired = invite.expiredNow()
    val statusText = when {
        invite.used -> "Used"
        expired -> "Expired"
        else -> "Active"
    }
    val badgePalette = com.example.ui.designsystem.statusMessagePalette(
        if (invite.used || expired) com.example.ui.designsystem.StatusMessageTone.DANGER
        else com.example.ui.designsystem.StatusMessageTone.SUCCESS,
        colors
    )
    val badgeBg = badgePalette.containerColor
    val badgeFg = badgePalette.titleColor
    val expFormatted = invite.expiresAt?.toDate()?.let {
        SimpleDateFormat("dd MMM, hh:mm a", Locale.US).format(it)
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
                        text = "Org: @$orgCode • Preset: ${invite.roleEnum.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                Surface(shape = RoundedCornerShape(8.dp), color = badgeBg) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = badgeFg,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            Text(
                text = "Expires: $expFormatted • Schools: ${if (invite.allSchools) "All" else "${invite.schools.size} selected"}",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                verticalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                if (!invite.used && !expired) {
                    GlassButton(
                        text = "Copy Invite",
                        onClick = onCopy,
                        variant = GlassButtonVariant.Secondary,
                        leadingIcon = Icons.Default.ContentCopy
                    )
                }
                if (canRevoke) {
                    GlassButton(
                        text = "Revoke",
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
private fun AuditLogRowCard(
    log: CloudAuditLog,
    deletedUserUids: Set<String> = emptySet(),
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val timeText = log.createdAt?.toDate()?.let {
        SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US).format(it)
    } ?: "Just now"
    val resolvedAuthor = com.example.domain.AuthorDisplayHelper.resolveAuthorName(
        authorUid = log.actorUid,
        storedName = log.actorName,
        deletedUserUids = deletedUserUids
    )
    GlassCard(modifier = modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                    maxLines = 1
                )
            }
            Text(log.summary, style = MaterialTheme.typography.bodySmall, color = colors.textPrimary)
            Text(
                text = "By $resolvedAuthor",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateInviteDialog(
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
        title = "New One-Time Invite Code",
        confirmLabel = "Generate Code",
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
        dismissLabel = "Cancel",
        onDismiss = onDismiss,
        confirmTestTag = "confirm_create_invite_button"
    ) {
        Text("Preset Role", style = MaterialTheme.typography.labelLarge, color = colors.primaryAccent)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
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
                cornerRadius = 10.dp,
                contentPadding = 10.dp,
                modifier = Modifier.testTag("invite_driver_helper_hint")
            ) { palette ->
                Text(
                    text = if (isHindi) {
                        "ड्राइवर/हेल्पर केवल School Transport ऐप का उपयोग कर सकते हैं।"
                    } else {
                        "Driver/Helper can only use the School Transport app."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.titleColor
                )
            }
        }
        if (savedRoles.isNotEmpty()) {
            Text("Or Saved Custom Role", style = MaterialTheme.typography.labelMedium, color = colors.primaryAccent)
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
                            role = OrgRole.OTHER
                            permissions = saved.parsedPermissions
                        }
                    )
                }
            }
        }

        Text("Expires In", style = MaterialTheme.typography.labelLarge, color = colors.primaryAccent)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(24 to "24h", 48 to "48h", 168 to "7 days").forEach { (h, label) ->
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
                    .heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("All Schools", style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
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
        }
    }
}

@Composable
fun TransferOwnershipDialog(
    orgName: String,
    orgCode: String,
    targetMember: CloudMember,
    onConfirmTransfer: (typedOrgCode: String) -> Unit,
    onDismiss: () -> Unit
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
        title = "Transfer Ownership to ${targetMember.name.ifBlank { targetMember.email }}?",
        confirmLabel = "Transfer Ownership",
        onConfirm = {
            if (checklist.canConfirmTransfer) {
                onConfirmTransfer(typedCode)
            }
        },
        confirmEnabled = checklist.canConfirmTransfer,
        dismissLabel = "Cancel",
        onDismiss = onDismiss,
        confirmTestTag = "transfer_ownership_confirm_button"
    ) {
        Text(
            text = "${targetMember.name.ifBlank { targetMember.email }} will become the sole Owner of '$orgName' with full control over members, roles, signatures, settings, backups, and deleting the organisation.",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary,
            modifier = Modifier.testTag("transfer_ownership_summary_new_owner")
        )
        Text(
            text = "Your account will be changed to '${OrgAccessEvaluator.FORMER_OWNER_CUSTOM_ROLE_NAME}' (standard staff role without Owner management powers). Only the new Owner will be able to change your permissions or transfer ownership back.",
            style = MaterialTheme.typography.bodySmall,
            color = FailRed,
            modifier = Modifier.testTag("transfer_ownership_summary_former_owner")
        )
        Text(
            text = "To confirm, type the exact school code: ${checklist.expectedOrgCode}",
            style = MaterialTheme.typography.labelLarge,
            color = colors.primaryAccent,
            fontWeight = FontWeight.SemiBold
        )
        GlassTextField(
            value = typedCode,
            onValueChange = { typedCode = it },
            label = "Type School Code (${checklist.expectedOrgCode})",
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
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    GlassDialog(
        onDismissRequest = onDismiss,
        title = state.titleEn,
        subtitle = state.titleHi.takeIf { it.isNotBlank() },
        confirmLabel = "OK / ठीक है",
        onConfirm = onDismiss,
        dismissLabel = null,
        onDismiss = null,
        isDestructiveConfirm = false,
        confirmTestTag = "dismiss_members_error_dialog_button",
        modifier = Modifier.testTag("members_action_error_dialog")
    ) {
        com.example.ui.designsystem.StatusMessageBox(
            tone = com.example.ui.designsystem.StatusMessageTone.DANGER,
            cornerRadius = 10.dp,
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
            shape = RoundedCornerShape(8.dp),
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
                    text = "Technical Details / तकनीकी विवरण",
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



