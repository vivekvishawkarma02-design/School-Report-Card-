package com.example.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AddBusiness
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.cloud.CloudMembershipEntry
import com.example.data.cloud.CloudPendingRequestRef
import com.example.domain.OrgRole
import com.example.domain.SyncStatus
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassScrollableTabStrip
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.LoadingState
import com.example.ui.theme.AbsentAmber
import com.example.ui.theme.AbsentAmberContainer
import com.example.ui.theme.AppTheme
import com.example.ui.theme.FailRed
import com.example.ui.theme.FailRedContainer
import com.example.ui.theme.PassGreen
import com.example.ui.theme.PassGreenContainer
import com.example.ui.theme.calmEnterOnce
import com.example.util.ImageUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// =============================================================================
// 2. AFTER LOGIN: ORGANISATION PICKER / CREATE OR JOIN / WAITING FOR APPROVAL
// =============================================================================
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun OrgPickerAndOnboardingScreen(
    state: OrgSessionUiState,
    userDisplayName: String,
    userEmail: String,
    onSelectOrg: (String) -> Unit,
    onCreateOrgClick: () -> Unit,
    onJoinOrgClick: () -> Unit,
    onRefresh: () -> Unit,
    onCancelPendingRequest: (String) -> Unit,
    onOpenLegalDoc: (LegalDocType) -> Unit,
    onDeleteAccountClick: () -> Unit,
    onSignOutClick: () -> Unit,
    adsUiState: AdsUiState = AdsUiState(),
    modifier: Modifier = Modifier
) {
    val account = state.userAccount
    val memberships = account?.memberships.orEmpty()
    val pendingRequests = account?.pendingRequests.orEmpty()
    val colors = AppTheme.colors
    val density = LocalDensity.current
    val bannerEligibility = adsUiState.bannerEligibility(com.example.domain.AdScreenSurface.ORG_CHOOSER)
    val bannerRendered = bannerEligibility.allowed &&
        com.example.domain.AdUnitIdsConfig.isValidAdUnitId(adsUiState.unitIds.bannerId)
    val navBottomInset = with(density) {
        WindowInsets.navigationBars.only(WindowInsetsSides.Bottom).getBottom(this).toDp()
    }

    GlassBackdropCanvas(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Header Bar
            GlassSurface(
                shape = RoundedCornerShape(0.dp),
                intensity = GlassIntensity.Prominent,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(
                            WindowInsets.statusBars
                                .union(WindowInsets.displayCutout)
                                .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                        )
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = userDisplayName.firstOrNull()?.uppercaseChar()?.toString() ?: "U",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.primaryAccent
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            AdaptiveTitleText(
                                text = userDisplayName.ifBlank { "Signed In" },
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary,
                                maxLines = 1
                            )
                            Text(
                                text = userEmail.ifBlank { "Google Account" },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = onRefresh,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(48.dp)
                                .testTag("org_picker_refresh_button")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh status", tint = colors.primaryAccent)
                        }
                        IconButton(
                            onClick = onSignOutClick,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(48.dp)
                                .testTag("org_picker_signout_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Logout,
                                contentDescription = "Sign out",
                                tint = colors.negativeAmount
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        SyncStatusChip(
                            status = if (!state.isOnline) SyncStatus.OFFLINE
                            else if (state.isSyncingMemberships) SyncStatus.SYNCING
                            else SyncStatus.ONLINE
                        )
                    }
                }
            }

            if (state.isLoadingAccount && account == null) {
                LoadingState(
                    itemCount = 4,
                    message = "Loading your organisations…",
                    modifier = Modifier.fillMaxSize()
                )
                return@GlassBackdropCanvas
            }

            PullToRefreshBox(
                isRefreshing = state.isSyncingMemberships,
                onRefresh = onRefresh,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("org_picker_pull_to_refresh")
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        top = 16.dp,
                        end = 16.dp,
                        bottom = 16.dp + if (bannerRendered) 0.dp else navBottomInset
                    ),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                if (state.errorMessage != null) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = FailRedContainer,
                            border = BorderStroke(1.dp, FailRed.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = state.errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = FailRed,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }

                // A) Existing Organisations Picker (when user belongs to 1+ organisations)
                if (memberships.isNotEmpty()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            AdaptiveTitleText(
                                text = "Your Organisations",
                                style = MaterialTheme.typography.headlineSmall,
                                color = colors.primaryAccent
                            )
                            Text(
                                text = "Choose an organisation to open its schools, marks, and report cards.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                    itemsIndexed(memberships, key = { _, item -> item.orgId }) { index, entry ->
                        OrganisationPickerCard(
                            entry = entry,
                            onClick = { onSelectOrg(entry.orgId) },
                            modifier = Modifier.calmEnterOnce(index = index)
                        )
                    }
                } else {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            AdaptiveTitleText(
                                text = if (pendingRequests.isNotEmpty()) "Waiting for Approval" else "Get Started",
                                style = MaterialTheme.typography.headlineSmall,
                                color = colors.primaryAccent
                            )
                            Text(
                                text = if (pendingRequests.isNotEmpty())
                                    "Your request is awaiting Owner approval. You can refresh anytime or create/join another organisation."
                                else
                                    "Create a new organisation for your school(s) or join an existing one with an Organisation Code.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                }

                // B) Waiting for Approval / Pending Join Requests
                if (pendingRequests.isNotEmpty()) {
                    itemsIndexed(pendingRequests, key = { _, req -> "req_${req.orgId}" }) { idx, req ->
                        PendingJoinRequestCard(
                            req = req,
                            onRefresh = onRefresh,
                            onCancel = { onCancelPendingRequest(req.orgId) },
                            onReapply = onJoinOrgClick,
                            onOpenApproved = { onSelectOrg(req.orgId) },
                            modifier = Modifier.calmEnterOnce(index = memberships.size + idx)
                        )
                    }
                }

                // C) Always keep two big action cards: Create Organisation & Join an Organisation
                item {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (memberships.isEmpty()) "Choose an Option" else "Add Another Organisation",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                }

                item {
                    BigOnboardingActionCard(
                        title = "Create Organisation",
                        subtitle = "Set up a school or a group of schools, reserve your unique Organisation Code, and become the Owner.",
                        icon = Icons.Default.AddBusiness,
                        accent = colors.primaryAccent,
                        onClick = onCreateOrgClick,
                        testTag = "create_organisation_button",
                        modifier = Modifier.calmEnterOnce(index = 0)
                    )
                }

                item {
                    BigOnboardingActionCard(
                        title = "Join an Organisation",
                        subtitle = "Enter an Organisation Code to request access, or redeem the Owner's one-time invite code.",
                        icon = Icons.Default.GroupAdd,
                        accent = MaterialTheme.colorScheme.secondary,
                        onClick = onJoinOrgClick,
                        testTag = "join_organisation_button",
                        modifier = Modifier.calmEnterOnce(index = 1)
                    )
                }

                // Local data notice if Phase 1 Room data exists on this phone
                if (state.localMigrationSummary.hasDataToUpload) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                            border = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.CloudDone, contentDescription = null, tint = colors.primaryAccent)
                                Text(
                                    text = "Existing local data found on this phone (${state.localMigrationSummary.schoolCount} school(s), ${state.localMigrationSummary.studentCount} student(s)). After creating an organisation, you can upload it to the cloud in one tap.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textPrimary
                                )
                            }
                        }
                    }
                }

                // D) Account & Privacy Footer
                item {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = colors.solidBorder)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            GlassButton(
                                text = "Privacy Policy",
                                onClick = { onOpenLegalDoc(LegalDocType.PRIVACY_POLICY) },
                                variant = GlassButtonVariant.Text,
                                leadingIcon = Icons.Default.Policy
                            )
                            GlassButton(
                                text = "Terms of Service",
                                onClick = { onOpenLegalDoc(LegalDocType.TERMS_OF_SERVICE) },
                                variant = GlassButtonVariant.Text
                            )
                        }
                        GlassButton(
                            text = "Delete My Account",
                            onClick = onDeleteAccountClick,
                            variant = GlassButtonVariant.Secondary,
                            isDestructive = true,
                            leadingIcon = Icons.Default.DeleteForever,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("delete_account_button")
                        )
                    }
                }
            }
            }

            // Phase 16A: Adaptive Banner strictly at bottom of Organisation Chooser (never on Login, Create Org, or Join Org)
            AdaptiveAdBannerSlot(
                eligibility = bannerEligibility,
                canRequestAds = adsUiState.canRequestAdsFromConsent,
                bannerUnitId = adsUiState.unitIds.bannerId,
                testTagPrefix = "org_chooser"
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OrganisationPickerCard(
    entry: CloudMembershipEntry,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val role = OrgRole.fromRaw(entry.role)
    val colors = AppTheme.colors
    GlassCard(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag("org_card_${entry.orgCode}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Apartment,
                        contentDescription = null,
                        tint = colors.primaryAccent
                    )
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                AdaptiveTitleText(
                    text = entry.orgName.ifBlank { entry.orgCode },
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "@${entry.orgCode}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = role.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = "Enter organisation",
                tint = colors.primaryAccent
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PendingJoinRequestCard(
    req: CloudPendingRequestRef,
    onRefresh: () -> Unit,
    onCancel: () -> Unit,
    onReapply: (() -> Unit)? = null,
    onOpenApproved: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val isRejected = req.status.equals("rejected", ignoreCase = true)
    val isApproved = req.status.equals("approved", ignoreCase = true)
    val colors = AppTheme.colors
    val containerColor = when {
        isApproved -> PassGreenContainer
        isRejected -> FailRedContainer
        else -> AbsentAmberContainer
    }
    val borderColor = when {
        isApproved -> PassGreen.copy(alpha = 0.45f)
        isRejected -> FailRed.copy(alpha = 0.45f)
        else -> AbsentAmber.copy(alpha = 0.45f)
    }
    val statusAccent = when {
        isApproved -> PassGreen
        isRejected -> FailRed
        else -> AbsentAmber
    }
    Surface(
        shape = RoundedCornerShape(AppTheme.radii.lg),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .testTag("pending_request_card_${req.orgCode}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = when {
                        isApproved -> Icons.Default.CheckCircle
                        isRejected -> Icons.Default.Cancel
                        else -> Icons.Default.HourglassTop
                    },
                    contentDescription = null,
                    tint = statusAccent
                )
                Column(modifier = Modifier.weight(1f)) {
                    AdaptiveTitleText(
                        text = req.orgName.ifBlank { req.orgCode },
                        style = MaterialTheme.typography.titleMedium,
                        color = when {
                            isApproved -> PassGreen
                            isRejected -> FailRed
                            else -> Color(0xFF4E2D00)
                        }
                    )
                    Text(
                        text = when {
                            isApproved -> "Approved — your access is ready"
                            isRejected -> "Request was not approved"
                            else -> "Waiting for approval from the school Owner"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = when {
                            isApproved -> PassGreen
                            isRejected -> FailRed
                            else -> Color(0xFF6B4200)
                        }
                    )
                }
            }
            if (isRejected && req.rejectionReason.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = colors.solidSubtleSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rejection_reason_box_${req.orgCode}")
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Note from Owner:",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = FailRed
                        )
                        Text(
                            text = req.rejectionReason,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textPrimary
                        )
                    }
                }
            }
            Text(
                text = when {
                    isApproved -> "Tap Open Organisation to start working with the permissions granted by your school Owner."
                    isRejected -> "You can dismiss this card or send a new join request later."
                    else -> "School and student data remain completely hidden until the school Owner approves your request."
                },
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isApproved && onOpenApproved != null) {
                    GlassButton(
                        text = "Open Organisation",
                        onClick = onOpenApproved,
                        variant = GlassButtonVariant.Primary,
                        modifier = Modifier.testTag("open_approved_org_${req.orgCode}")
                    )
                } else {
                    GlassButton(
                        text = "Check Status",
                        onClick = onRefresh,
                        variant = GlassButtonVariant.Secondary,
                        leadingIcon = Icons.Default.Refresh,
                        modifier = Modifier.testTag("check_status_${req.orgCode}")
                    )
                    if (isRejected && onReapply != null) {
                        GlassButton(
                            text = "Send New Request",
                            onClick = onReapply,
                            variant = GlassButtonVariant.Primary,
                            modifier = Modifier.testTag("reapply_request_${req.orgCode}")
                        )
                    }
                    GlassButton(
                        text = if (isRejected) "Dismiss" else "Cancel Request",
                        onClick = onCancel,
                        variant = GlassButtonVariant.Text,
                        isDestructive = true,
                        modifier = Modifier.testTag("cancel_request_${req.orgCode}")
                    )
                }
            }
        }
    }
}

@Composable
private fun BigOnboardingActionCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    GlassCard(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = accent.copy(alpha = 0.14f),
                modifier = Modifier.size(54.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(28.dp))
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                AdaptiveTitleText(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = accent
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = title,
                tint = accent
            )
        }
    }
}

// =============================================================================
// 3. CREATE ORGANISATION SCREEN (Live code check + First School + <150 KB logo)
// =============================================================================
@Composable
fun CreateOrganisationScreen(
    state: OrgSessionUiState,
    defaultEmail: String,
    onCheckCode: (String) -> Unit,
    onSubmit: (
        orgName: String,
        orgCode: String,
        contactMobile: String,
        contactEmail: String,
        schoolName: String,
        schoolAddress: String,
        schoolMobile: String,
        schoolEmail: String,
        schoolLogoBase64: String
    ) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = AppTheme.colors

    var orgName by remember { mutableStateOf("") }
    var orgCode by remember { mutableStateOf("") }
    var contactMobile by remember { mutableStateOf("") }
    var contactEmail by remember { mutableStateOf(defaultEmail) }

    var schoolName by remember { mutableStateOf("") }
    var schoolAddress by remember { mutableStateOf("") }
    var schoolMobile by remember { mutableStateOf("") }
    var schoolEmail by remember { mutableStateOf(defaultEmail) }
    var schoolLogoBase64 by remember { mutableStateOf("") }
    var logoInfoText by remember { mutableStateOf("No logo chosen (optional, auto-resized under 150 KB)") }

    val logoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val encoded = withContext(Dispatchers.IO) {
                    ImageUtils.encodeUriToBase64Under150Kb(context, uri)
                }
                if (encoded != null) {
                    schoolLogoBase64 = encoded
                    val kb = (ImageUtils.estimateDecodedBytes(encoded) / 1024).coerceAtLeast(1)
                    logoInfoText = "Logo ready (~$kb KB, under 150 KB limit)"
                } else {
                    logoInfoText = "Could not load selected image"
                }
            }
        }
    }

    val isCodeAvailable = state.codeCheckState is OrgCodeCheckState.Available
    val canSubmit = !state.isSubmitting &&
        orgName.trim().length >= 2 &&
        isCodeAvailable &&
        schoolName.trim().isNotEmpty()

    val codeCheckSupportText = when (val c = state.codeCheckState) {
        OrgCodeCheckState.Idle -> "4–30 chars: lowercase letters, digits, hyphens"
        is OrgCodeCheckState.Checking -> "Checking availability for '${c.normalized}'…"
        is OrgCodeCheckState.Available -> "✓ '${c.normalized}' is available!"
        is OrgCodeCheckState.Taken -> "✗ '${c.normalized}' is already taken. Try another code."
        is OrgCodeCheckState.Invalid -> c.reason
        is OrgCodeCheckState.Error -> c.message
    }
    val codeCheckIsError = state.codeCheckState is OrgCodeCheckState.Taken ||
        state.codeCheckState is OrgCodeCheckState.Invalid ||
        state.codeCheckState is OrgCodeCheckState.Error

    GlassBackdropCanvas(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassSurface(
                shape = RoundedCornerShape(0.dp),
                intensity = GlassIntensity.Prominent,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(
                            WindowInsets.statusBars
                                .union(WindowInsets.displayCutout)
                                .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                        )
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("create_org_back")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = colors.textPrimary)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        AdaptiveTitleText(
                            text = "Create Organisation",
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.primaryAccent
                        )
                        Text(
                            text = "You will become the Owner with full access",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .windowInsetsPadding(
                        WindowInsets.navigationBars
                            .union(WindowInsets.displayCutout)
                            .union(WindowInsets.ime)
                            .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                    )
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (!state.isOnline) {
                    OfflineActionNoticeBanner(
                        message = "Creating an organisation and reserving a unique Organisation Code requires an internet connection."
                    )
                }

                if (state.errorMessage != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = FailRedContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = state.errorMessage,
                            color = FailRed,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                // Section 1: Organisation Details
                GlassCard(modifier = Modifier.fillMaxWidth().calmEnterOnce(index = 0)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        AdaptiveTitleText(
                            text = "1. Organisation Details",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.primaryAccent
                        )
                        GlassTextField(
                            value = orgName,
                            onValueChange = { orgName = it },
                            label = "Organisation Name *",
                            placeholder = "e.g. Your School Organisation",
                            singleLine = true,
                            modifier = Modifier.testTag("create_org_name_input")
                        )
                        GlassTextField(
                            value = orgCode,
                            onValueChange = { raw ->
                                val cleaned = raw.lowercase().filter { it in 'a'..'z' || it in '0'..'9' || it == '-' }.take(30)
                                orgCode = cleaned
                                onCheckCode(cleaned)
                            },
                            label = "Unique Organisation Code *",
                            placeholder = "e.g. your-school-code",
                            supportingText = codeCheckSupportText,
                            isError = codeCheckIsError,
                            singleLine = true,
                            modifier = Modifier.testTag("create_org_code_input")
                        )
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            if (maxWidth >= 460.dp) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        GlassTextField(
                                            value = contactMobile,
                                            onValueChange = { contactMobile = it.take(40) },
                                            label = "Contact Mobile",
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                            singleLine = true
                                        )
                                    }
                                    Box(modifier = Modifier.weight(1f)) {
                                        GlassTextField(
                                            value = contactEmail,
                                            onValueChange = { contactEmail = it.take(160) },
                                            label = "Contact Email",
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                            singleLine = true
                                        )
                                    }
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    GlassTextField(
                                        value = contactMobile,
                                        onValueChange = { contactMobile = it.take(40) },
                                        label = "Contact Mobile",
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                        singleLine = true
                                    )
                                    GlassTextField(
                                        value = contactEmail,
                                        onValueChange = { contactEmail = it.take(160) },
                                        label = "Contact Email",
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                        singleLine = true
                                    )
                                }
                            }
                        }
                    }
                }

                // Section 2: First School Details
                GlassCard(modifier = Modifier.fillMaxWidth().calmEnterOnce(index = 1)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        AdaptiveTitleText(
                            text = "2. First School Details",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.primaryAccent
                        )
                        Text(
                            text = "You can add more schools anytime later from the Schools screen.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                        GlassTextField(
                            value = schoolName,
                            onValueChange = { schoolName = it.take(120) },
                            label = "School Name *",
                            placeholder = "e.g. Your School Name",
                            singleLine = true,
                            modifier = Modifier.testTag("create_org_school_name_input")
                        )
                        GlassTextField(
                            value = schoolAddress,
                            onValueChange = { schoolAddress = it.take(300) },
                            label = "School Address",
                            singleLine = false,
                            maxLines = 2
                        )
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            if (maxWidth >= 460.dp) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        GlassTextField(
                                            value = schoolMobile,
                                            onValueChange = { schoolMobile = it.take(40) },
                                            label = "School Mobile",
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                            singleLine = true
                                        )
                                    }
                                    Box(modifier = Modifier.weight(1f)) {
                                        GlassTextField(
                                            value = schoolEmail,
                                            onValueChange = { schoolEmail = it.take(160) },
                                            label = "School Email",
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                            singleLine = true
                                        )
                                    }
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    GlassTextField(
                                        value = schoolMobile,
                                        onValueChange = { schoolMobile = it.take(40) },
                                        label = "School Mobile",
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                        singleLine = true
                                    )
                                    GlassTextField(
                                        value = schoolEmail,
                                        onValueChange = { schoolEmail = it.take(160) },
                                        label = "School Email",
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                        singleLine = true
                                    )
                                }
                            }
                        }

                        // School Logo Picker (< 150 KB)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SchoolLogoAvatar(
                                logoBase64 = schoolLogoBase64,
                                schoolName = schoolName.ifBlank { "School" },
                                size = 56.dp
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                GlassButton(
                                    text = if (schoolLogoBase64.isBlank()) "Upload School Logo" else "Change Logo",
                                    onClick = {
                                        logoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    variant = GlassButtonVariant.Secondary,
                                    leadingIcon = Icons.Default.PhotoLibrary,
                                    modifier = Modifier.testTag("create_org_pick_logo_button")
                                )
                                Text(
                                    text = logoInfoText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                }

                GlassButton(
                    text = if (state.isSubmitting) "Creating Organisation…" else "Create Organisation & Enter App",
                    onClick = {
                        onSubmit(
                            orgName,
                            orgCode,
                            contactMobile,
                            contactEmail,
                            schoolName,
                            schoolAddress,
                            schoolMobile,
                            schoolEmail,
                            schoolLogoBase64
                        )
                    },
                    enabled = canSubmit,
                    leadingIcon = if (state.isSubmitting) null else Icons.Default.CheckCircle,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 54.dp)
                        .testTag("create_org_submit_button")
                )
            }
        }
    }
}

// =============================================================================
// 4. JOIN AN ORGANISATION SCREEN (Request Approval OR One-Time Invite Code)
// =============================================================================
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JoinOrganisationScreen(
    state: OrgSessionUiState,
    defaultDisplayName: String,
    onLookupCode: (String) -> Unit,
    onResetLookup: () -> Unit,
    onSubmitJoinRequest: (
        orgLookup: com.example.data.cloud.CloudOrgCodeLookup,
        displayName: String,
        phone: String,
        message: String
    ) -> Unit,
    onRedeemInviteCode: (orgCode: String, inviteCode: String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val colors = AppTheme.colors

    var selectedTab by remember { mutableIntStateOf(0) }
    var orgCodeInput by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf(defaultDisplayName) }
    var phone by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var formError by remember { mutableStateOf<String?>(null) }

    var inviteOrgCode by remember { mutableStateOf("") }
    var inviteCode by remember { mutableStateOf("") }

    GlassBackdropCanvas(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassSurface(
                shape = RoundedCornerShape(0.dp),
                intensity = GlassIntensity.Prominent,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.windowInsetsPadding(
                        WindowInsets.statusBars
                            .union(WindowInsets.displayCutout)
                            .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("join_org_back")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = colors.textPrimary)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            AdaptiveTitleText(
                                text = "Join an Organisation",
                                style = MaterialTheme.typography.titleLarge,
                                color = colors.primaryAccent
                            )
                            Text(
                                text = "Request Owner approval or redeem a one-time invite",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                    GlassScrollableTabStrip(
                        selectedTabIndex = selectedTab,
                        tabs = listOf(
                            "Request Access" to "join_tab_request",
                            "Invite Code" to "join_tab_invite"
                        ),
                        onSelectTab = { selectedTab = it }
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .windowInsetsPadding(
                        WindowInsets.navigationBars
                            .union(WindowInsets.displayCutout)
                            .union(WindowInsets.ime)
                            .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                    )
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (!state.isOnline) {
                    OfflineActionNoticeBanner(
                        message = "Looking up an organisation, sending a join request, or redeeming an invite code requires an internet connection."
                    )
                }

                if (state.errorMessage != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = FailRedContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = state.errorMessage,
                            color = FailRed,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                if (selectedTab == 0) {
                    // TAB 1: Lookup by Org Code -> Show ONLY org name -> Send join request
                    GlassCard(modifier = Modifier.fillMaxWidth().calmEnterOnce(index = 0)) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            AdaptiveTitleText(
                                text = "Find Organisation by Code",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.primaryAccent
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    GlassTextField(
                                        value = orgCodeInput,
                                        onValueChange = { raw ->
                                            orgCodeInput = raw.lowercase().filter { it in 'a'..'z' || it in '0'..'9' || it == '-' }.take(30)
                                            if (state.joinLookupState !is JoinOrgLookupState.Idle) onResetLookup()
                                        },
                                        label = "Organisation Code",
                                        placeholder = "e.g. your-school-code",
                                        singleLine = true,
                                        modifier = Modifier.testTag("join_org_code_input")
                                    )
                                }
                                GlassButton(
                                    text = "Find",
                                    onClick = { onLookupCode(orgCodeInput) },
                                    enabled = orgCodeInput.length >= 4 && state.joinLookupState !is JoinOrgLookupState.Searching,
                                    leadingIcon = Icons.Default.Search,
                                    modifier = Modifier
                                        .heightIn(min = 54.dp)
                                        .testTag("join_org_lookup_button")
                                )
                            }

                            when (val lookup = state.joinLookupState) {
                                JoinOrgLookupState.Idle -> {
                                    Text(
                                        text = "Ask your school Owner for the Organisation Code. For privacy, only the organisation name is displayed before approval.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                }
                                is JoinOrgLookupState.Searching -> {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                        Text("Looking up '${lookup.code}'…", style = MaterialTheme.typography.bodySmall, color = colors.textPrimary)
                                    }
                                }
                                is JoinOrgLookupState.NotFound -> {
                                    Text(
                                        text = "No organisation found with code '${lookup.code}'. Please verify the code.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = FailRed
                                    )
                                }
                                is JoinOrgLookupState.Invalid -> {
                                    Text(lookup.reason, style = MaterialTheme.typography.bodySmall, color = FailRed)
                                }
                                is JoinOrgLookupState.Error -> {
                                    Text(lookup.message, style = MaterialTheme.typography.bodySmall, color = FailRed)
                                }
                                is JoinOrgLookupState.Found -> {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = PassGreenContainer,
                                        border = BorderStroke(1.dp, PassGreen.copy(alpha = 0.4f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = PassGreen)
                                            Column {
                                                Text(
                                                    text = "Organisation Found",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = PassGreen,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                AdaptiveTitleText(
                                                    text = lookup.org.name,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = colors.textPrimary
                                                )
                                            }
                                        }
                                    }

                                    GlassTextField(
                                        value = displayName,
                                        onValueChange = {
                                            displayName = it.take(120)
                                            formError = null
                                        },
                                        label = "Your Full Name *",
                                        singleLine = true,
                                        modifier = Modifier.testTag("join_name_input")
                                    )

                                    GlassTextField(
                                        value = phone,
                                        onValueChange = { raw ->
                                            phone = raw.filter { it.isDigit() || it == '+' || it == ' ' || it == '-' }.take(20)
                                            formError = null
                                        },
                                        label = "Phone Number *",
                                        placeholder = "e.g. 9876543210",
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                        modifier = Modifier.testTag("join_phone_input")
                                    )

                                    GlassTextField(
                                        value = message,
                                        onValueChange = {
                                            message = it.take(400)
                                            formError = null
                                        },
                                        label = "Short Message (what you teach or do)",
                                        placeholder = "e.g. Class 5 Math teacher / Office fee desk",
                                        singleLine = false,
                                        maxLines = 4,
                                        modifier = Modifier.testTag("join_message_input")
                                    )

                                    Text(
                                        text = "The school Owner will choose your role and permissions after reviewing your request.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary
                                    )

                                    if (formError != null) {
                                        Text(
                                            text = formError!!,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = FailRed,
                                            modifier = Modifier.testTag("join_form_error")
                                        )
                                    }

                                    val validationError = com.example.domain.JoinRequestFormValidator.validate(displayName, phone, message)
                                    GlassButton(
                                        text = if (state.isSubmitting) "Sending Request…" else "Send Join Request",
                                        onClick = {
                                            if (validationError != null) {
                                                formError = validationError
                                            } else {
                                                formError = null
                                                onSubmitJoinRequest(lookup.org, displayName.trim(), phone.trim(), message.trim())
                                            }
                                        },
                                        enabled = !state.isSubmitting,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 52.dp)
                                            .testTag("submit_join_request_button")
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // TAB 2: One-Time Invite Code (Instant join without waiting for approval)
                    GlassCard(modifier = Modifier.fillMaxWidth().calmEnterOnce(index = 0)) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Key, contentDescription = null, tint = colors.primaryAccent)
                                AdaptiveTitleText(
                                    text = "Redeem One-Time Invite Code",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.primaryAccent
                                )
                            }
                            Text(
                                text = "If your school Owner gave you a one-time expiring invite code, enter it below to join immediately with preset permissions.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                            GlassTextField(
                                value = inviteOrgCode,
                                onValueChange = { raw ->
                                    inviteOrgCode = raw.lowercase().filter { it in 'a'..'z' || it in '0'..'9' || it == '-' }.take(30)
                                },
                                label = "Organisation Code *",
                                placeholder = "e.g. your-school-code",
                                singleLine = true,
                                modifier = Modifier.testTag("invite_org_code_input")
                            )
                            GlassTextField(
                                value = inviteCode,
                                onValueChange = { raw ->
                                    inviteCode = raw.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }.take(16)
                                },
                                label = "One-Time Invite Code *",
                                placeholder = "e.g. K7M9P2QR",
                                singleLine = true,
                                modifier = Modifier.testTag("invite_secret_code_input")
                            )
                            GlassButton(
                                text = if (state.isSubmitting) "Joining Organisation…" else "Join Immediately",
                                onClick = { onRedeemInviteCode(inviteOrgCode, inviteCode) },
                                enabled = !state.isSubmitting && inviteOrgCode.length >= 4 && inviteCode.length >= 6,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .testTag("redeem_invite_button")
                            )
                        }
                    }
                }
            }
        }
    }
}
