package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AssignmentInd
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.example.R
import com.example.domain.LeaveSubDateUtils
import com.example.ui.design.DesignTokens
import com.example.ui.design.OfflineBanner
import com.example.ui.designsystem.AdaptiveContainerWidths
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassListItem
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.designsystem.SectionHeader
import com.example.ui.theme.AppTheme
import com.example.ui.theme.calmEnterOnce
import com.example.domain.i18n.suiteUiFmt
import com.example.domain.i18n.suiteUiStr

@Composable
fun SectionHomePage(
    section: NavSection,
    uiState: SchoolUiState,
    onNavigateToRoute: (String) -> Unit,
    onOpenLegalDoc: (LegalDocType) -> Unit = {},
    onOpenHelp: (() -> Unit)? = null,
    viewModel: SchoolViewModel? = null,
    modifier: Modifier = Modifier
) {
    val isHindi = uiState.phase10HindiLabels
    val spacing = AppTheme.spacing
    val colors = AppTheme.colors
    var showParentLinkSelfTestDialog by remember { mutableStateOf(false) }
    var showParentInviteSlipsDialog by remember { mutableStateOf(false) }
    var showParentAdoptionHubDialog by remember { mutableStateOf(false) }
    val promotionFlags by com.example.data.cloud.PromotionContinuityFlags.state.collectAsStateWithLifecycle()
    val adoptionFlags by com.example.data.cloud.ParentAdoptionFlags.state.collectAsStateWithLifecycle()
    val isOwnerOrAdminForParentCheck = remember(uiState.accessProfile) {
        com.example.domain.ParentBridgeAccessPolicy.isOwnerOrAdmin(uiState.accessProfile)
    }
    val canPrintInviteSlips = remember(promotionFlags.inviteSlipsEnabled, uiState.accessProfile, uiState.activeSchoolDocId) {
        shouldShowParentInviteSlipsEntry(
            flagEnabled = promotionFlags.inviteSlipsEnabled,
            accessProfile = uiState.accessProfile,
            schoolDocId = uiState.activeSchoolDocId
        )
    }
    val canOpenAdoptionHub = remember(adoptionFlags.hubEnabled, uiState.accessProfile, uiState.activeSchoolDocId) {
        com.example.domain.ParentAdoptionHubPlanner.shouldShowEntry(
            flagEnabled = adoptionFlags.hubEnabled,
            accessProfile = uiState.accessProfile,
            schoolDocId = uiState.activeSchoolDocId
        )
    }

    val cards = remember(section, uiState) {
        AppNavigationRegistry.cardsForSection(section, uiState)
    }
    val groupedCards = remember(cards) {
        cards.groupBy { it.group }
    }

    val activeRegionalCode by com.example.domain.RegionalLanguageRegistry.activeLanguageCode.collectAsStateWithLifecycle()
    val sectionTitleKey = when (section) {
        NavSection.HOME -> com.example.domain.RegionalStringKey.DASHBOARD_HOME
        NavSection.STUDENTS -> com.example.domain.RegionalStringKey.STUDENTS
        NavSection.ACADEMICS -> com.example.domain.RegionalStringKey.ACADEMICS
        NavSection.FINANCE_OPS -> com.example.domain.RegionalStringKey.FINANCE_OPS
        NavSection.MANAGE -> com.example.domain.RegionalStringKey.MANAGE
    }
    val sectionTitle = regionalLabel(
        key = sectionTitleKey,
        isHindi = isHindi,
        fallbackHindi = section.titleHi,
        fallbackEnglish = section.titleEn,
        languageCode = activeRegionalCode
    )

    GlassBackdropCanvas(
        modifier = modifier
            .fillMaxSize()
            .testTag("section_page_${section.id}")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Single clean section heading (school name & session live only in UniversalSchoolHeader).
            val liquidGlassOn = AppTheme.glass.liquidGlass
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics {
                        this[com.example.ui.designsystem.GlassLiquidEnabledKey] = liquidGlassOn
                    }
                    .testTag("section_top_bar_${section.id}")
                    .padding(horizontal = spacing.lg, vertical = spacing.sm)
            ) {
                Text(
                    text = sectionTitle,
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            val scrollBottomPadding = com.example.ui.designsystem.rememberScrollBottomPadding()
            val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.TopCenter
            ) {
                val useTwoColumns = AdaptiveLayoutRules.shouldUseTwoColumns(maxWidth, fontScale)
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = AdaptiveContainerWidths.WorkspaceContentMaxWidth)
                        .testTag("section_list_${section.id}"),
                    contentPadding = PaddingValues(
                        start = spacing.lg,
                        top = spacing.md,
                        end = spacing.lg,
                        bottom = scrollBottomPadding
                    ),
                    verticalArrangement = Arrangement.spacedBy(spacing.md)
                ) {
                if (!uiState.isOnline) {
                    item(key = "section_offline_banner_${section.id}") {
                        OfflineBanner(isOffline = true, isHindi = isHindi)
                    }
                }
                if (cards.isEmpty() && section != NavSection.MANAGE) {
                    item(key = "section_empty_${section.id}") {
                        EmptyState(
                            icon = Icons.Outlined.Lock,
                            title = suiteUiFmt(isHindi, "इस अनुभाग में कोई मॉड्यूल उपलब्ध नहीं है", "No modules available in {0}", sectionTitle),
                            message = p10Label(
                                isHindi,
                                "यदि आपको इस अनुभाग की आवश्यकता है तो अपने संगठन स्वामी से अनुमति मांगें।",
                                "Ask your organisation Owner if you need access to modules in this section."
                            ),
                            modifier = Modifier.testTag("section_empty_${section.id}")
                        )
                    }
                } else {
                    var runningCardIndex = 0
                    groupedCards.forEach { (group, groupItems) ->
                        if (group != null) {
                            item(key = "header_${group.name}") {
                                SectionHeader(
                                    title = suiteUiStr(isHindi, group.titleHi, group.titleEn),
                                    modifier = Modifier.padding(top = spacing.xs)
                                )
                            }
                        }

                        val baseIndex = runningCardIndex
                        runningCardIndex += groupItems.size

                        if (useTwoColumns && groupItems.size > 1) {
                            val pairs = groupItems.chunked(2)
                            itemsIndexed(
                                items = pairs,
                                key = { _, pair -> "card_pair_${pair.first().route}" }
                            ) { rowIdx, pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(spacing.md)
                                ) {
                                    pair.forEachIndexed { colIdx, routeInfo ->
                                        val canEdit = routeInfo.canEditResolver(uiState)
                                        val title = suiteUiStr(isHindi, routeInfo.titleHi, routeInfo.titleEn)
                                        val descHi = if (canEdit) {
                                            routeInfo.editDescriptionHi.ifBlank { routeInfo.viewOnlyDescriptionHi }
                                        } else {
                                            routeInfo.viewOnlyDescriptionHi.ifBlank { routeInfo.editDescriptionHi }
                                        }
                                        val descEn = if (canEdit) {
                                            routeInfo.editDescriptionEn.ifBlank { routeInfo.viewOnlyDescriptionEn }
                                        } else {
                                            routeInfo.viewOnlyDescriptionEn.ifBlank { routeInfo.editDescriptionEn }
                                        }
                                        val description = suiteUiStr(isHindi, descHi, descEn)
                                        val badge = routeInfo.statusBadge(uiState, isHindi)
                                        GlassListItem(
                                            headline = title,
                                            supportingText = description.ifBlank { null },
                                            overlineText = if (!canEdit && routeInfo.controllingModule != null) {
                                                p10Label(isHindi, "केवल देखने की अनुमति", "View only")
                                            } else null,
                                            badgeText = badge?.first,
                                            isWarning = badge?.second == true,
                                            leadingIcon = routeInfo.icon,
                                            trailingContent = {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                                    contentDescription = null,
                                                    tint = colors.textSecondary
                                                )
                                            },
                                            onClick = { onNavigateToRoute(routeInfo.route) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .calmEnterOnce(baseIndex + rowIdx * 2 + colIdx)
                                                .testTag(routeInfo.testTag)
                                        )
                                    }
                                    if (pair.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        } else {
                            itemsIndexed(
                                items = groupItems,
                                key = { _, item -> "card_${item.route}" }
                            ) { localIdx, routeInfo ->
                                val canEdit = routeInfo.canEditResolver(uiState)
                                val title = suiteUiStr(isHindi, routeInfo.titleHi, routeInfo.titleEn)
                                val descHi = if (canEdit) {
                                    routeInfo.editDescriptionHi.ifBlank { routeInfo.viewOnlyDescriptionHi }
                                } else {
                                    routeInfo.viewOnlyDescriptionHi.ifBlank { routeInfo.editDescriptionHi }
                                }
                                val descEn = if (canEdit) {
                                    routeInfo.editDescriptionEn.ifBlank { routeInfo.viewOnlyDescriptionEn }
                                } else {
                                    routeInfo.viewOnlyDescriptionEn.ifBlank { routeInfo.editDescriptionEn }
                                }
                                val description = suiteUiStr(isHindi, descHi, descEn)
                                val badge = routeInfo.statusBadge(uiState, isHindi)

                                GlassListItem(
                                    headline = title,
                                    supportingText = description.ifBlank { null },
                                    overlineText = if (!canEdit && routeInfo.controllingModule != null) {
                                        p10Label(isHindi, "केवल देखने की अनुमति", "View only")
                                    } else null,
                                    badgeText = badge?.first,
                                    isWarning = badge?.second == true,
                                    leadingIcon = routeInfo.icon,
                                    trailingContent = {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = colors.textSecondary
                                        )
                                    },
                                    onClick = { onNavigateToRoute(routeInfo.route) },
                                    modifier = Modifier
                                        .calmEnterOnce(baseIndex + localIdx)
                                        .testTag(routeInfo.testTag)
                                )
                            }
                        }
                    }

                    if (section == NavSection.MANAGE) {
                        if (isOwnerOrAdminForParentCheck || canPrintInviteSlips || canOpenAdoptionHub) {
                            item(key = "manage_checks_tools_header") {
                                SectionHeader(
                                    title = p10Label(isHindi, "जाँच और औज़ार", "Checks & Tools"),
                                    modifier = Modifier
                                        .padding(top = spacing.xs)
                                        .testTag("manage_checks_tools_header")
                                )
                            }
                        }

                        if (canOpenAdoptionHub) {
                            item(key = "manage_parent_adoption_hub") {
                                GlassListItem(
                                    headline = stringResource(R.string.parent_adoption_entry_title),
                                    supportingText = stringResource(R.string.parent_adoption_entry_subtitle),
                                    leadingIcon = Icons.Default.Groups,
                                    trailingContent = {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = colors.textSecondary
                                        )
                                    },
                                    onClick = { showParentAdoptionHubDialog = true },
                                    modifier = Modifier.testTag("manage_parent_adoption_hub_button")
                                )
                            }
                        }

                        if (canPrintInviteSlips) {
                            item(key = "manage_print_parent_invite_slips") {
                                GlassListItem(
                                    headline = p10Label(
                                        isHindi,
                                        "कक्षा की लिंक-पर्चियाँ छापें",
                                        "Print Class Link Slips"
                                    ),
                                    supportingText = p10Label(
                                        isHindi,
                                        "अनलिंक्ड अभिभावकों के लिए 4-पर्ची PDF",
                                        "4-up printable code slips for unlinked parents"
                                    ),
                                    leadingIcon = Icons.Default.PictureAsPdf,
                                    trailingContent = {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = colors.textSecondary
                                        )
                                    },
                                    onClick = { showParentInviteSlipsDialog = true },
                                    modifier = Modifier.testTag("print_parent_invite_slips_button")
                                )
                            }
                        }

                        if (isOwnerOrAdminForParentCheck) {
                            item(key = "manage_about_parent_link_check") {
                                GlassListItem(
                                    headline = p10Label(
                                        isHindi,
                                        "अभिभावक-लिंक जाँच",
                                        "Parent link check"
                                    ),
                                    supportingText = p10Label(
                                        isHindi,
                                        "7-चरण अभिभावक-लिंक और डेटा सत्यापन जाँच",
                                        "7-step parent-link rules and payload self-test"
                                    ),
                                    leadingIcon = Icons.Default.FactCheck,
                                    trailingContent = {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = colors.textSecondary
                                        )
                                    },
                                    onClick = { showParentLinkSelfTestDialog = true },
                                    modifier = Modifier.testTag("manage_about_parent_link_check")
                                )
                            }
                        }

                        item(key = "manage_help_entry") {
                            GlassListItem(
                                headline = p10Label(isHindi, "सहायता", "Help"),
                                supportingText = p10Label(
                                    isHindi,
                                    "संपर्क, गोपनीयता नीति, सेवा की शर्तें व ऐप संस्करण",
                                    "Contact, Privacy Policy, Terms of Service & app version"
                                ),
                                leadingIcon = Icons.Default.HelpOutline,
                                trailingContent = {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = colors.textSecondary
                                    )
                                },
                                onClick = {
                                    if (onOpenHelp != null) {
                                        onOpenHelp()
                                    } else {
                                        onOpenLegalDoc(LegalDocType.SUPPORT)
                                    }
                                },
                                modifier = Modifier.testTag("manage_help_entry")
                            )
                        }
                    }
                }
                }
            }
        }
        if (showParentLinkSelfTestDialog) {
            ParentLinkSelfTestDialog(
                uiState = uiState,
                viewModel = viewModel,
                onDismiss = { showParentLinkSelfTestDialog = false }
            )
        }
        if (showParentAdoptionHubDialog && canOpenAdoptionHub) {
            ParentAdoptionHubDialog(
                uiState = uiState,
                viewModel = viewModel,
                onOpenInviteSlips = {
                    showParentAdoptionHubDialog = false
                    if (canPrintInviteSlips) {
                        showParentInviteSlipsDialog = true
                    }
                },
                onDismiss = { showParentAdoptionHubDialog = false }
            )
        }
        if (showParentInviteSlipsDialog && canPrintInviteSlips) {
            ParentInviteSlipsDialog(
                uiState = uiState,
                viewModel = viewModel,
                onDismiss = { showParentInviteSlipsDialog = false }
            )
        }
    }
}

@Composable
fun MyExamDutiesScreen(
    uiState: SchoolUiState,
    onBack: () -> Unit,
    todayIsoOverride: String? = null,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val isHindi = uiState.phase10HindiLabels
    val spacing = AppTheme.spacing
    val todayIso = remember(todayIsoOverride) { todayIsoOverride ?: LeaveSubDateUtils.todayIsoDate() }
    val duties = uiState.ownExamDuties
    val upcomingDuties = remember(duties, todayIso) {
        duties.filter { it.dateIso >= todayIso }
    }
    val pastDuties = remember(duties, todayIso) {
        duties.filter { it.dateIso < todayIso }
    }

    GlassBackdropCanvas(
        modifier = modifier
            .fillMaxSize()
            .testTag("my_exam_duties_screen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(
                title = p10Label(isHindi, "मेरी परीक्षा ड्यूटी", "My Exam Duties"),
                subtitle = suiteUiFmt(isHindi, "{0} कक्ष निरीक्षक ड्यूटी", "{0} invigilator duty slot(s)", duties.size),
                onNavigationClick = onBack,
                applyStatusBarInsets = false,
                modifier = Modifier.testTag("my_exam_duties_top_bar")
            )

            val dutiesBottomPadding = com.example.ui.designsystem.rememberScrollBottomPadding()
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(
                    start = spacing.lg,
                    top = spacing.md,
                    end = spacing.lg,
                    bottom = dutiesBottomPadding
                ),
                verticalArrangement = Arrangement.spacedBy(spacing.md)
            ) {
                if (!uiState.isOnline) {
                    item(key = "my_exam_duties_offline_banner") {
                        OfflineBanner(isOffline = true, isHindi = isHindi)
                    }
                }
                if (duties.isEmpty()) {
                    item {
                        EmptyState(
                            icon = Icons.Default.EventNote,
                            title = p10Label(isHindi, "कोई परीक्षा ड्यूटी नहीं", "No Exam Duties Assigned"),
                            message = p10Label(
                                isHindi,
                                "जब परीक्षा समन्वयक आपको कक्ष निरीक्षक ड्यूटी देंगे, तो वह यहाँ दिखेगी।",
                                "Assigned invigilation rooms and timings will appear here automatically."
                            ),
                            modifier = Modifier.testTag("my_exam_duties_empty")
                        )
                    }
                } else {
                    if (upcomingDuties.isNotEmpty()) {
                        item(key = "upcoming_header") {
                            SectionHeader(
                                title = p10Label(isHindi, "आगामी परीक्षा ड्यूटी", "Upcoming Duties"),
                                subtitle = suiteUiFmt(isHindi, "{0} ड्यूटी शेष", "{0} scheduled", upcomingDuties.size),
                                leadingIcon = Icons.Default.AssignmentInd
                            )
                        }
                        itemsIndexed(upcomingDuties, key = { _, duty -> "up_${duty.id}" }) { index, duty ->
                            val isToday = duty.dateIso == todayIso
                            val formattedDate = com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(duty.dateIso, isHindi)
                            GlassListItem(
                                headline = "${duty.examTitle} — ${duty.roomName}",
                                supportingText = "$formattedDate • ${duty.startTime} – ${duty.endTime}",
                                overlineText = if (duty.assignedManually) {
                                    p10Label(isHindi, "मैनुअल आवंटन", "Assigned manually")
                                } else {
                                    p10Label(isHindi, "ऑटो आवंटन", "Scheduled duty")
                                },
                                badgeText = if (isToday) p10Label(isHindi, "आज", "TODAY") else formattedDate,
                                isWarning = isToday,
                                leadingIcon = Icons.Default.EventNote,
                                modifier = Modifier
                                    .calmEnterOnce(index)
                                    .testTag("my_exam_duty_item_${duty.id}")
                            )
                        }
                    }

                    if (pastDuties.isNotEmpty()) {
                        item(key = "past_header") {
                            SectionHeader(
                                title = p10Label(isHindi, "पिछली परीक्षा ड्यूटी", "Completed Duties"),
                                leadingIcon = Icons.Default.Info,
                                modifier = Modifier.padding(top = spacing.xs)
                            )
                        }
                        itemsIndexed(pastDuties, key = { _, duty -> "past_${duty.id}" }) { index, duty ->
                            val formattedDate = com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(duty.dateIso, isHindi)
                            GlassListItem(
                                headline = "${duty.examTitle} — ${duty.roomName}",
                                supportingText = "$formattedDate • ${duty.startTime} – ${duty.endTime}",
                                leadingIcon = Icons.Default.EventNote,
                                modifier = Modifier
                                    .calmEnterOnce(upcomingDuties.size + index)
                                    .testTag("my_exam_duty_item_${duty.id}")
                            )
                        }
                    }
                }
            }
        }
    }
}
