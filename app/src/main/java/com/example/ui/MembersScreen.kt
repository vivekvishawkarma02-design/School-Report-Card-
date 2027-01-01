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
import com.example.ui.design.DesignTokens
import com.example.ui.design.OfflineBanner
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.designsystem.AdaptiveLabel
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassScrollableTabStrip
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.theme.AppTheme
import com.example.ui.theme.PassGreen
import com.example.ui.theme.calmEnterOnce
import java.util.Locale

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.i18n.suiteUiStr
import com.example.domain.i18n.suiteUiFmt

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
    val feedbackHost = com.example.ui.design.LocalAppFeedbackHost.current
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

    val tabs = remember(isAdmin, isHindi, uiState.orgMembers.size, uiState.pendingJoinRequestCount, uiState.savedRoles.size) {
        buildList {
            add(suiteUiFmt(isHindi, "सदस्य ({0})", "Members ({0})", uiState.orgMembers.size))
            add(suiteUiFmt(isHindi, "अनुरोध ({0})", "Requests ({0})", uiState.pendingJoinRequestCount))
            add(suiteUiFmt(isHindi, "भूमिकाएँ ({0})", "Roles ({0})", uiState.savedRoles.size))
            add(suiteUiStr(isHindi, "आमंत्रण", "Invites"))
            if (isAdmin) add(suiteUiStr(isHindi, "ऑडिट लॉग", "Audit Log"))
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
                    val displayOrgCode = com.example.domain.OrgCodeAliasPlanner.effectiveDisplayCode(
                        orgCode,
                        uiState.activeOrg?.aliasCode.orEmpty()
                    )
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
                                            contentDescription = suiteUiStr(isHindi, "वापस जाएँ", "Back"),
                                            tint = colors.primaryAccent
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    AdaptiveTitleText(
                                        text = suiteUiStr(isHindi, "सदस्य व अनुमतियाँ", "Members & Access"),
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = colors.primaryAccent,
                                        maxLines = 2
                                    )
                                    val transportSummary = if (transportMemberCount > 0) {
                                        suiteUiFmt(isHindi, " • {0} ट्रांसपोर्ट", " • {0} transport", transportMemberCount)
                                    } else ""
                                    Text(
                                        text = "${com.example.ui.designsystem.SchoolIdentityLabels.labelledOrganisationName(uiState.activeOrg, isHindi)} • @$displayOrgCode • ${suiteUiFmt(isHindi, "{0} सक्रिय सदस्य", "{0} active member(s)", uiState.orgMembers.size)}$transportSummary",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (displayOrgCode.isNotBlank() && !isTight) {
                                    AdaptiveLabel(
                                        fullText = suiteUiStr(isHindi, "कोड कॉपी", "Copy Code"),
                                        shortText = suiteUiStr(isHindi, "कॉपी", "Copy"),
                                        icon = Icons.Default.ContentCopy,
                                        onClick = {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            cm?.setPrimaryClip(ClipData.newPlainText("Org Code", displayOrgCode))
                                            feedbackHost?.showSuccess(
                                                suiteUiStr(isHindi, "संगठन कोड कॉपी हो गया।", "Organisation code copied.")
                                            )
                                        },
                                        modifier = Modifier.testTag("copy_org_code_button")
                                    )
                                }
                            }
                            if (displayOrgCode.isNotBlank() && isTight) {
                                GlassButton(
                                    text = suiteUiFmt(isHindi, "कोड कॉपी (@{0})", "Copy Code (@{0})", displayOrgCode),
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        cm?.setPrimaryClip(ClipData.newPlainText("Org Code", displayOrgCode))
                                        feedbackHost?.showSuccess(
                                            suiteUiStr(isHindi, "संगठन कोड कॉपी हो गया।", "Organisation code copied.")
                                        )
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

            OfflineBanner(
                isOffline = !uiState.isOnline,
                isHindi = isHindi,
                modifier = Modifier.padding(horizontal = spacing.lg, vertical = spacing.xs)
            )

            when (selectedTab) {
                0 -> {
                    // MEMBERS DIRECTORY
                    if (uiState.orgMembers.isEmpty()) {
                        Box(modifier = Modifier.padding(spacing.lg)) {
                            EmptyStatePanel(
                                icon = Icons.Default.People,
                                title = suiteUiStr(isHindi, "कोई सदस्य नहीं मिला", "No members found"),
                                message = suiteUiStr(
                                    isHindi,
                                    "स्टाफ जोड़ने के लिए संगठन कोड साझा करें या एक बार का आमंत्रण कोड बनाएँ।",
                                    "Share your Organisation Code or create a one-time invite code to onboard staff."
                                )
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
                            if (isOwner) {
                                item(key = "org_code_alias_card_item") {
                                    OrgCodeAliasCard(
                                        org = uiState.activeOrg,
                                        isOwner = isOwner,
                                        isHindi = isHindi,
                                        onCreateAlias = { onDone -> viewModel.createOrgAliasCode(onDone) }
                                    )
                                }
                            }
                            item(key = "members_search_bar") {
                                GlassTextField(
                                    value = memberSearchQuery,
                                    onValueChange = { memberSearchQuery = it },
                                    label = suiteUiStr(isHindi, "स्टाफ या सदस्य खोजें", "Search staff or members"),
                                    placeholder = suiteUiStr(isHindi, "नाम, ईमेल या भूमिका...", "Name, email, or role..."),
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
                                                    contentDescription = suiteUiStr(isHindi, "साफ़ करें", "Clear search")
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
                                        title = suiteUiStr(isHindi, "इस फ़िल्टर में कोई सदस्य नहीं", "No members in this filter"),
                                        message = if (directoryFilter == MembersDirectoryFilter.TRANSPORT) {
                                            suiteUiStr(isHindi, "अभी कोई ड्राइवर या हेल्पर जोड़ा नहीं गया है। जॉइन रिक्वेस्ट स्वीकार करते समय Driver या Helper चुनें।", "No drivers or helpers added yet. Approve a join request or create an invite code with Driver or Helper role.")
                                        } else {
                                            suiteUiStr(isHindi, "कोई स्टाफ सदस्य नहीं मिला।", "No school staff members found.")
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
                                title = suiteUiStr(isHindi, "कोई लंबित अनुरोध नहीं", "No pending join requests"),
                                message = suiteUiFmt(
                                    isHindi,
                                    "जब कोई शिक्षक या स्टाफ '@{0}' से जुड़ने का अनुरोध भेजेगा, तो वह यहाँ दिखेगा।",
                                    "When a teacher or staff member requests to join using '@{0}', their request and message will appear here.",
                                    com.example.domain.OrgCodeAliasPlanner.effectiveDisplayCode(uiState.activeOrg?.code.orEmpty(), uiState.activeOrg?.aliasCode.orEmpty())
                                )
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
                                isHindi = isHindi,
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
                                    text = suiteUiStr(isHindi, "एक बार का आमंत्रण कोड बनाएँ", "Create One-Time Invite Code"),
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
                                    title = suiteUiStr(isHindi, "अभी कोई आमंत्रण कोड नहीं", "No invite codes yet"),
                                    message = suiteUiStr(
                                        isHindi,
                                        "पसंदीदा भूमिका, स्कूल और अनुमतियों के साथ एक बार का कोड बनाएँ ताकि भरोसेमंद स्टाफ तुरंत जुड़ सके।",
                                        "Create a one-time invite code with preset role, schools, and permissions so a trusted staff member can join immediately without waiting."
                                    )
                                )
                            }
                        } else {
                            itemsIndexed(uiState.inviteCodes, key = { _, it -> it.code }) { idx, inv ->
                                val inviteOrgDisplay = com.example.domain.OrgCodeAliasPlanner.effectiveDisplayCode(
                                    uiState.activeOrg?.code.orEmpty(),
                                    uiState.activeOrg?.aliasCode.orEmpty()
                                )
                                InviteCodeCard(
                                    invite = inv,
                                    orgCode = inviteOrgDisplay,
                                    canRevoke = isAdmin,
                                    onCopy = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        val text = suiteUiFmt(isHindi, "संगठन कोड: {0} | आमंत्रण कोड: {1}", "Org Code: {0} | Invite Code: {1}", inviteOrgDisplay, inv.code)
                                        cm?.setPrimaryClip(ClipData.newPlainText(suiteUiStr(isHindi, "स्कूल आमंत्रण", "School Invite"), text))
                                        feedbackHost?.showSuccess(
                                            suiteUiStr(isHindi, "आमंत्रण कोड कॉपी हो गया।", "Invite code copied.")
                                        )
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
                                title = suiteUiStr(isHindi, "अभी कोई ऑडिट लॉग नहीं", "No audit log entries yet"),
                                message = suiteUiStr(
                                    isHindi,
                                    "प्रमुख कार्रवाइयाँ (सदस्य स्वीकृति, भूमिका बदलाव, अंक संपादन, स्कूल अपडेट) यहाँ अपने-आप दर्ज होती हैं।",
                                    "Key actions (member approvals, role changes, marks edits, school updates) are logged automatically here."
                                )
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
                                        text = if (uiState.isLoadingMoreAuditLogs) {
                                            suiteUiStr(isHindi, "लोड हो रहा है...", "Loading...")
                                        } else {
                                            suiteUiStr(isHindi, "और लोड करें", "Load more")
                                        },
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
            title = suiteUiFmt(isHindi, "अनुमति संपादित करें: {0}", "Edit Access: {0}", member.name),
            subtitle = member.email.ifBlank { member.uid },
            existingMember = member,
            availableSchools = schoolItems,
            savedRoles = uiState.savedRoles,
            actorIsOwner = isOwner,
            actorIsAdmin = isAdmin,
            confirmLabel = suiteUiStr(isHindi, "अनुमति सेव करें", "Save Access"),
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
            title = suiteUiFmt(isHindi, "{0} को स्वीकार करें", "Approve {0}", req.name.ifBlank { suiteUiStr(isHindi, "आवेदक", "Applicant") }),
            subtitle = suiteUiStr(isHindi, "अनुमति देने से पहले भूमिका चुनें और मॉड्यूल अधिकार सेट करें।", "Choose a role and adjust module permissions before granting access."),
            joinRequest = req,
            availableSchools = schoolItems,
            savedRoles = uiState.savedRoles,
            unlinkedTeachers = unlinkedTeachers,
            canEditTeachers = uiState.canEdit(AppModule.TEACHERS),
            actorIsOwner = isOwner,
            actorIsAdmin = isAdmin,
            confirmLabel = suiteUiStr(isHindi, "स्वीकार करें व अनुमति दें", "Approve & Grant Access"),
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
            isHindi = isHindi,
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
            title = suiteUiFmt(isHindi, "{0} को हटाएँ?", "Remove {0}?", target.name),
            message = suiteUiFmt(
                isHindi,
                "इससे सर्वर पर {0} की पहुँच तुरंत रद्द हो जाती है। यदि उनका फ़ोन ऑफ़लाइन है, तो अगली बार इंटरनेट से जुड़ते ही पहुँच बंद हो जाएगी।",
                "This immediately revokes {0}'s access on the server. If their phone is offline, revocation takes effect the next time they connect to the internet.",
                target.name
            ),
            confirmLabel = suiteUiStr(isHindi, "सदस्य हटाएँ", "Remove Member"),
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
            isHindi = isHindi,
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
            label = suiteUiFmt(isHindi, "सभी ({0})", "All ({0})", totalCount),
            selected = selectedFilter == MembersDirectoryFilter.ALL,
            onClick = { onSelectFilter(MembersDirectoryFilter.ALL) },
            modifier = Modifier.testTag("members_filter_all")
        )
        GlassChip(
            label = suiteUiFmt(isHindi, "स्कूल स्टाफ ({0})", "School Staff ({0})", staffCount),
            selected = selectedFilter == MembersDirectoryFilter.STAFF,
            onClick = { onSelectFilter(MembersDirectoryFilter.STAFF) },
            modifier = Modifier.testTag("members_filter_staff")
        )
        GlassChip(
            label = suiteUiFmt(isHindi, "ट्रांसपोर्ट (ड्राइवर/हेल्पर) ({0})", "Transport (Driver/Helper) ({0})", transportCount),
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
        isRecentlyOnline -> suiteUiStr(isHindi, "अभी ऑनलाइन", "Online now")
        lastActiveMs > 0L -> suiteUiFmt(
            isHindi,
            "अंतिम सक्रिय {0}",
            "Last active {0}",
            com.example.ui.design.formatIstDateTime(lastActiveMs, isHindi = isHindi)
        )
        else -> suiteUiStr(isHindi, "हाल ही में जुड़े", "Joined recently")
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
                            text = if (isSelf) suiteUiFmt(isHindi, "{0} (आप)", "{0} (You)", member.name) else member.name,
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
                val roleTone = when {
                    member.orgRole == OrgRole.OWNER -> StatusTone.INFO
                    isTransportOnly -> StatusTone.WARNING
                    else -> StatusTone.NEUTRAL
                }
                StatusChip(
                    label = member.localizedRoleLabel(isHindi),
                    tone = roleTone,
                    modifier = Modifier.testTag("member_role_chip_${member.uid}")
                )
            }

            if (isTransportOnly) {
                val busCountText = suiteUiFmt(isHindi, "केवल School Transport ऐप • लिंक्ड बसें: {0}", "School Transport app only • Linked buses: {0}", linkedBusCount)
                Text(
                    text = busCountText,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    modifier = Modifier.testTag("member_linked_buses_${member.uid}")
                )
            } else {
                Text(
                    text = suiteUiFmt(isHindi, "स्कूल: {0} • {1}", "Schools: {0} • {1}", schoolsLabel, com.example.domain.OrgMemberRoleDisplay.summarizePermissions(member.parsedPermissions)),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                if (linkedBusCount > 0) {
                    Text(
                        text = suiteUiFmt(isHindi, "लिंक्ड बसें: {0}", "Linked buses: {0}", linkedBusCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.primaryAccent,
                        modifier = Modifier.testTag("member_linked_buses_${member.uid}")
                    )
                }
            }

            if (member.orgRole == OrgRole.TEACHER && (member.requestedSubjects.isNotEmpty() || member.requestedClasses.isNotEmpty())) {
                Text(
                    text = suiteUiFmt(isHindi, "अनुरोधित: {0} • {1}", "Requested: {0} • {1}", member.requestedClasses.joinToString(", "), member.requestedSubjects.joinToString(", ")),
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
                            text = suiteUiStr(isHindi, "अनुमति संपादित करें", "Edit Access"),
                            onClick = onEdit,
                            variant = GlassButtonVariant.Secondary,
                            leadingIcon = Icons.Default.Edit,
                            modifier = Modifier.testTag("edit_member_${member.uid}")
                        )
                    }
                    if (canTransferOwnership) {
                        GlassButton(
                            text = suiteUiStr(isHindi, "स्वामी बनाएँ", "Make Owner"),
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
                                contentDescription = suiteUiStr(isHindi, "सदस्य हटाएँ", "Remove member"),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }
}

