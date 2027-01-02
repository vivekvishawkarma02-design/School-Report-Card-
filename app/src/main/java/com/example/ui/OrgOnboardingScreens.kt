package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.cloud.CloudMembershipEntry
import com.example.data.cloud.CloudPendingRequestRef
import com.example.domain.OrgRole
import com.example.domain.SyncStatus
import com.example.ui.design.OfflineBanner
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.LoadingState
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.theme.AppTheme
import com.example.ui.theme.calmEnterOnce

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
    modifier: Modifier = Modifier,
    isHindi: Boolean? = null
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val resolvedIsHindi = isHindi ?: androidx.compose.runtime.remember(ctx) {
        com.example.data.cloud.OfflinePrefsStore(ctx.applicationContext).getHindiLabelsEnabled()
    }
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
                shape = RectangleShape,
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
                        GlassSurface(
                            shape = CircleShape,
                            intensity = GlassIntensity.Subtle,
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = com.example.domain.extractGraphemeClusters(userDisplayName.trim(), 1)
                                        .firstOrNull()
                                        ?.uppercase(java.util.Locale.ROOT)
                                        ?: "U",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.primaryAccent
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            AdaptiveTitleText(
                                text = userDisplayName.ifBlank { com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "साइन इन", "Signed In") },
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary,
                                maxLines = 1
                            )
                            Text(
                                text = userEmail.ifBlank { com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "Google खाता", "Google Account") },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            SyncStatusChip(
                                syncUiState = com.example.domain.SyncUiState(
                                    status = if (!state.isOnline) SyncStatus.OFFLINE
                                    else if (state.isSyncingMemberships) SyncStatus.SYNCING
                                    else SyncStatus.ONLINE
                                ),
                                isHindi = resolvedIsHindi
                            )
                        }
                        IconButton(
                            onClick = onRefresh,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(48.dp)
                                .testTag("org_picker_refresh_button")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "स्थिति रीफ़्रेश करें", "Refresh status"), tint = colors.primaryAccent)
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
                                contentDescription = com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "साइन आउट", "Sign out"),
                                tint = colors.negativeAmount
                            )
                        }
                    }
                }
            }

            OfflineBanner(isOffline = !state.isOnline, isHindi = resolvedIsHindi)

            if (state.isLoadingAccount && account == null) {
                LoadingState(
                    itemCount = 4,
                    message = com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "आपके संगठन लोड हो रहे हैं…", "Loading your organisations…"),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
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
                            StatusMessageBox(
                                tone = StatusMessageTone.DANGER,
                                message = state.errorMessage
                            )
                        }
                    }

                    // A) Existing Organisations Picker (when user belongs to 1+ organisations)
                    if (memberships.isNotEmpty()) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                AdaptiveTitleText(
                                    text = com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "आपके संगठन", "Your Organisations"),
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = colors.primaryAccent
                                )
                                Text(
                                    text = com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "स्कूल, अंक और रिपोर्ट कार्ड खोलने के लिए एक संगठन चुनें।", "Choose an organisation to open its schools, marks, and report cards."),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                        }
                        itemsIndexed(memberships, key = { _, item -> item.orgId }) { index, entry ->
                            OrganisationPickerCard(
                                entry = entry,
                                isHindi = resolvedIsHindi,
                                onClick = { onSelectOrg(entry.orgId) },
                                modifier = Modifier.calmEnterOnce(index = index)
                            )
                        }
                    } else {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                AdaptiveTitleText(
                                    text = if (pendingRequests.isNotEmpty())
                                        com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "मंज़ूरी की प्रतीक्षा", "Waiting for Approval")
                                    else
                                        com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "शुरू करें", "Get Started"),
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = colors.primaryAccent
                                )
                                Text(
                                    text = if (pendingRequests.isNotEmpty())
                                        com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "आपका अनुरोध मालिक की मंज़ूरी की प्रतीक्षा में है। आप कभी भी रीफ़्रेश कर सकते हैं या नया संगठन बना/जोड़ सकते हैं।", "Your request is awaiting Owner approval. You can refresh anytime or create/join another organisation.")
                                    else
                                        com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "अपने स्कूल के लिए नया संगठन बनाएँ या संगठन कोड से किसी मौजूदा संगठन से जुड़ें।", "Create a new organisation for your school(s) or join an existing one with an Organisation Code."),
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
                                isHindi = resolvedIsHindi,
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
                            text = if (memberships.isEmpty())
                                com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "एक विकल्प चुनें", "Choose an Option")
                            else
                                com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "एक और संगठन जोड़ें", "Add Another Organisation"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                    }

                    item {
                        BigOnboardingActionCard(
                            title = com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "नया संगठन बनाएँ", "Create Organisation"),
                            subtitle = com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "एक स्कूल या स्कूल समूह सेटअप करें, अपना विशिष्ट संगठन कोड सुरक्षित करें और मालिक बनें।", "Set up a school or a group of schools, reserve your unique Organisation Code, and become the Owner."),
                            icon = Icons.Default.AddBusiness,
                            accent = colors.primaryAccent,
                            onClick = onCreateOrgClick,
                            testTag = "create_organisation_button",
                            modifier = Modifier.calmEnterOnce(index = 0)
                        )
                    }

                    item {
                        BigOnboardingActionCard(
                            title = com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "संगठन से जुड़ें", "Join an Organisation"),
                            subtitle = com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "एक्सेस का अनुरोध करने के लिए संगठन कोड डालें या मालिक का एक बार वाला आमंत्रण कोड उपयोग करें।", "Enter an Organisation Code to request access, or redeem the Owner's one-time invite code."),
                            icon = Icons.Default.GroupAdd,
                            accent = MaterialTheme.colorScheme.secondary,
                            onClick = onJoinOrgClick,
                            testTag = "join_organisation_button",
                            modifier = Modifier.calmEnterOnce(index = 1)
                        )
                    }

                    // Local data notice if local Room data exists on this phone
                    if (state.localMigrationSummary.hasDataToUpload) {
                        item {
                            StatusMessageBox(
                                tone = StatusMessageTone.INFO,
                                icon = Icons.Default.CloudDone,
                                message = com.example.domain.i18n.suiteUiFmt(
                                    resolvedIsHindi,
                                    "इस फ़ोन पर स्थानीय डेटा मिला ({0} स्कूल, {1} छात्र)। संगठन बनाने के बाद आप इसे एक टैप में क्लाउड पर अपलोड कर सकते हैं।",
                                    "Existing local data found on this phone ({0} school(s), {1} student(s)). After creating an organisation, you can upload it to the cloud in one tap.",
                                    state.localMigrationSummary.schoolCount,
                                    state.localMigrationSummary.studentCount
                                )
                            )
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
                                    text = com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "गोपनीयता नीति", "Privacy Policy"),
                                    onClick = { onOpenLegalDoc(LegalDocType.PRIVACY_POLICY) },
                                    variant = GlassButtonVariant.Text,
                                    leadingIcon = Icons.Default.Policy
                                )
                                GlassButton(
                                    text = com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "सेवा की शर्तें", "Terms of Service"),
                                    onClick = { onOpenLegalDoc(LegalDocType.TERMS_OF_SERVICE) },
                                    variant = GlassButtonVariant.Text
                                )
                            }
                            GlassButton(
                                text = com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "मेरा खाता हटाएँ", "Delete My Account"),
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
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OrganisationPickerCard(
    entry: CloudMembershipEntry,
    isHindi: Boolean,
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
                shape = RoundedCornerShape(AppTheme.radii.md),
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
                val displayOrgCode = com.example.domain.OrgCodeGenerator.displayCode(entry.orgCode)
                AdaptiveTitleText(
                    text = entry.orgName.ifBlank { displayOrgCode },
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "@$displayOrgCode",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                    Surface(
                        shape = RoundedCornerShape(AppTheme.radii.xs),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = role.localizedLabel(isHindi),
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
                contentDescription = com.example.domain.i18n.suiteUiStr(
                    isHindi,
                    "संगठन खोलें",
                    "Enter organisation"
                ),
                tint = colors.primaryAccent
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PendingJoinRequestCard(
    req: CloudPendingRequestRef,
    isHindi: Boolean = false,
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
        isApproved -> colors.positiveAmountContainer
        isRejected -> colors.negativeAmountContainer
        else -> colors.warningMoneyDueContainer
    }
    val borderColor = when {
        isApproved -> colors.positiveAmount.copy(alpha = 0.55f)
        isRejected -> colors.negativeAmount.copy(alpha = 0.55f)
        else -> colors.warningMoneyDue.copy(alpha = 0.55f)
    }
    val statusAccent = when {
        isApproved -> colors.onSuccessContainer
        isRejected -> colors.onDangerContainer
        else -> colors.onWarningContainer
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
                        color = statusAccent
                    )
                    Text(
                        text = when {
                            isApproved -> com.example.domain.i18n.suiteUiStr(isHindi, "मंज़ूरी मिली — आपकी पहुँच तैयार है", "Approved — your access is ready")
                            isRejected -> com.example.domain.i18n.suiteUiStr(isHindi, "अनुरोध स्वीकार नहीं किया गया", "Request was not approved")
                            else -> com.example.domain.i18n.suiteUiStr(isHindi, "स्कूल मालिक की मंज़ूरी की प्रतीक्षा है", "Waiting for approval from the school Owner")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = statusAccent
                    )
                }
            }
            if (isRejected && req.rejectionReason.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(AppTheme.radii.sm),
                    color = colors.solidSubtleSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rejection_reason_box_${req.orgCode}")
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = com.example.domain.i18n.suiteUiStr(isHindi, "मालिक का नोट:", "Note from Owner:"),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.negativeAmount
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
                    isApproved -> com.example.domain.i18n.suiteUiStr(isHindi, "दिए गए अधिकारों के साथ काम शुरू करने के लिए 'संगठन खोलें' पर टैप करें।", "Tap Open Organisation to start working with the permissions granted by your school Owner.")
                    isRejected -> com.example.domain.i18n.suiteUiStr(isHindi, "आप इस कार्ड को हटा सकते हैं या बाद में नया अनुरोध भेज सकते हैं।", "You can dismiss this card or send a new join request later.")
                    else -> com.example.domain.i18n.suiteUiStr(isHindi, "मंज़ूरी मिलने तक स्कूल व छात्र डेटा पूरी तरह छिपा रहता है।", "School and student data remain completely hidden until the school Owner approves your request.")
                },
                style = MaterialTheme.typography.labelSmall,
                color = statusAccent
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isApproved && onOpenApproved != null) {
                    GlassButton(
                        text = com.example.domain.i18n.suiteUiStr(isHindi, "संगठन खोलें", "Open Organisation"),
                        onClick = onOpenApproved,
                        variant = GlassButtonVariant.Primary,
                        modifier = Modifier.testTag("open_approved_org_${req.orgCode}")
                    )
                } else {
                    GlassButton(
                        text = com.example.domain.i18n.suiteUiStr(isHindi, "स्थिति जाँचें", "Check Status"),
                        onClick = onRefresh,
                        variant = GlassButtonVariant.Secondary,
                        leadingIcon = Icons.Default.Refresh,
                        modifier = Modifier.testTag("check_status_${req.orgCode}")
                    )
                    if (isRejected && onReapply != null) {
                        GlassButton(
                            text = com.example.domain.i18n.suiteUiStr(isHindi, "नया अनुरोध भेजें", "Send New Request"),
                            onClick = onReapply,
                            variant = GlassButtonVariant.Primary,
                            modifier = Modifier.testTag("reapply_request_${req.orgCode}")
                        )
                    }
                    GlassButton(
                        text = if (isRejected)
                            com.example.domain.i18n.suiteUiStr(isHindi, "हटाएँ", "Dismiss")
                        else
                            com.example.domain.i18n.suiteUiStr(isHindi, "अनुरोध रद्द करें", "Cancel Request"),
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
            val badgeBg = if (accent == colors.primaryAccent) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.secondaryContainer
            }
            Surface(
                shape = RoundedCornerShape(AppTheme.radii.md),
                color = badgeBg,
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
