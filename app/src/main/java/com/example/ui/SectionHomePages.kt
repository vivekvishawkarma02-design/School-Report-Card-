package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AssignmentInd
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import com.example.R
import com.example.domain.LegalConfig
import com.example.domain.LeaveSubDateUtils
import com.example.ui.design.DesignTokens
import com.example.ui.design.OfflineBanner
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

@Composable
fun SectionHomePage(
    section: NavSection,
    uiState: SchoolUiState,
    onNavigateToRoute: (String) -> Unit,
    onOpenLegalDoc: (LegalDocType) -> Unit = {},
    viewModel: SchoolViewModel? = null,
    modifier: Modifier = Modifier
) {
    val isHindi = uiState.phase10HindiLabels
    val spacing = AppTheme.spacing
    val colors = AppTheme.colors
    var showParentLinkSelfTestDialog by remember { mutableStateOf(false) }
    val isOwnerOrAdminForParentCheck = remember(uiState.accessProfile) {
        com.example.domain.ParentBridgeAccessPolicy.isOwnerOrAdmin(uiState.accessProfile)
    }

    val cards = remember(section, uiState) {
        AppNavigationRegistry.cardsForSection(section, uiState)
    }
    val groupedCards = remember(cards) {
        cards.groupBy { it.group }
    }

    val sectionTitle = if (isHindi) section.titleHi else section.titleEn
    val sectionSubtitle = when (section) {
        NavSection.HOME -> ""
        NavSection.STUDENTS -> com.example.ui.designsystem.SchoolIdentityLabels.schoolWithSessionSubtitle(
            uiState.activeSchool,
            uiState.filter.session,
            isHindi
        )
        NavSection.ACADEMICS -> p10Label(
            isHindi,
            "कक्षा ${uiState.effectiveClassName.ifBlank { "—" }}-${uiState.filter.section} • ${uiState.filter.session}",
            "Class ${uiState.effectiveClassName.ifBlank { "—" }}-${uiState.filter.section} • ${uiState.filter.session}"
        )
        NavSection.FINANCE_OPS -> p10Label(
            isHindi,
            "${com.example.ui.designsystem.SchoolIdentityLabels.schoolDisplayName(uiState.activeSchool, true)} • शुल्क, रोकड़ व संचालन",
            "${com.example.ui.designsystem.SchoolIdentityLabels.schoolDisplayName(uiState.activeSchool, false)} • Fees, Cash & Operations"
        )
        NavSection.MANAGE -> com.example.ui.designsystem.SchoolIdentityLabels.manageHubSubtitle(
            uiState.activeSchool,
            uiState.filter.session,
            isHindi
        )
    }

    GlassBackdropCanvas(
        modifier = modifier
            .fillMaxSize()
            .testTag("section_page_${section.id}")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(
                title = sectionTitle,
                subtitle = sectionSubtitle,
                navigationIcon = null,
                onNavigationClick = null,
                applyStatusBarInsets = false,
                modifier = Modifier.testTag("section_top_bar_${section.id}")
            )

            val scrollBottomPadding = com.example.ui.designsystem.rememberScrollBottomPadding()
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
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
                    item {
                        EmptyState(
                            icon = Icons.Outlined.Lock,
                            title = p10Label(
                                isHindi,
                                "इस अनुभाग में कोई मॉड्यूल उपलब्ध नहीं है",
                                "No modules available in $sectionTitle"
                            ),
                            message = p10Label(
                                isHindi,
                                "यदि आपको इस अनुभाग की आवश्यकता है तो अपने संगठन स्वामी (Owner) से अनुमति मांगें।",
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
                                    title = if (isHindi) group.titleHi else group.titleEn,
                                    modifier = Modifier.padding(top = spacing.xs)
                                )
                            }
                        }

                        val baseIndex = runningCardIndex
                        runningCardIndex += groupItems.size

                        itemsIndexed(
                            items = groupItems,
                            key = { _, item -> "card_${item.route}" }
                        ) { localIdx, routeInfo ->
                            val canEdit = routeInfo.canEditResolver(uiState)
                            val title = if (isHindi) routeInfo.titleHi else routeInfo.titleEn
                            val description = when {
                                isHindi && canEdit -> routeInfo.editDescriptionHi.ifBlank { routeInfo.viewOnlyDescriptionHi }
                                isHindi -> routeInfo.viewOnlyDescriptionHi.ifBlank { routeInfo.editDescriptionHi }
                                canEdit -> routeInfo.editDescriptionEn.ifBlank { routeInfo.viewOnlyDescriptionEn }
                                else -> routeInfo.viewOnlyDescriptionEn.ifBlank { routeInfo.editDescriptionEn }
                            }
                            val badge = routeInfo.statusBadge(uiState)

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

                    if (section == NavSection.MANAGE) {
                        item(key = "manage_about_header") {
                            SectionHeader(
                                title = p10Label(isHindi, "ऐप जानकारी व कानूनी", "About & Legal"),
                                modifier = Modifier.padding(top = spacing.xs)
                            )
                        }

                        item(key = "manage_about_version_card") {
                            val uriHandler = LocalUriHandler.current
                            GlassCard(
                                intensity = GlassIntensity.Subtle,
                                modifier = Modifier.testTag("manage_about_summary_card")
                            ) {
                                AdaptiveTitleText(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.textPrimary,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = DesignTokens.Spacing.minTouchTarget)
                                        .clickable {
                                            runCatching {
                                                uriHandler.openUri("mailto:${LegalConfig.CONTACT_EMAIL_PLACEHOLDER}")
                                            }
                                        }
                                        .testTag("manage_about_contact_email_link"),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    Text(
                                        text = LegalConfig.CONTACT_EMAIL_PLACEHOLDER,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            textDecoration = TextDecoration.Underline
                                        ),
                                        color = colors.primaryAccent,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        if (isOwnerOrAdminForParentCheck) {
                            item(key = "manage_about_parent_link_check") {
                                GlassListItem(
                                    headline = p10Label(
                                        isHindi,
                                        "अभिभावक-लिंक जाँच (Parent link check)",
                                        "Parent link check / अभिभावक-लिंक जाँच"
                                    ),
                                    supportingText = p10Label(
                                        isHindi,
                                        "7-चरण एंड-टू-एंड Firestore नियम व डेटा सत्यापन (Owner/Admin)",
                                        "7-step end-to-end Firestore rules & payload self-test (Owner/Admin)"
                                    ),
                                    leadingIcon = Icons.Default.FactCheck,
                                    onClick = { showParentLinkSelfTestDialog = true },
                                    modifier = Modifier.testTag("manage_about_parent_link_check")
                                )
                            }
                        }

                        item(key = "manage_legal_privacy") {
                            GlassListItem(
                                headline = p10Label(isHindi, "गोपनीयता नीति", "Privacy Policy"),
                                supportingText = p10Label(isHindi, "डेटा सुरक्षा व ऑफ़लाइन स्टोरेज नीति", "Data protection & offline storage policy"),
                                leadingIcon = Icons.Default.PrivacyTip,
                                onClick = { onOpenLegalDoc(LegalDocType.PRIVACY_POLICY) },
                                modifier = Modifier.testTag("manage_legal_privacy")
                            )
                        }

                        item(key = "manage_legal_terms") {
                            GlassListItem(
                                headline = p10Label(isHindi, "सेवा की शर्तें", "Terms of Service"),
                                supportingText = p10Label(isHindi, "उपयोग की शर्तें व नियम", "Terms of use & organisation responsibilities"),
                                leadingIcon = Icons.Default.Gavel,
                                onClick = { onOpenLegalDoc(LegalDocType.TERMS_OF_SERVICE) },
                                modifier = Modifier.testTag("manage_legal_terms")
                            )
                        }

                        item(key = "manage_legal_support") {
                            GlassListItem(
                                headline = p10Label(isHindi, "सहायता व संपर्क", "Support & Help"),
                                supportingText = p10Label(isHindi, "सहायता ईमेल व मार्गदर्शन", "Contact support & troubleshooting guide"),
                                leadingIcon = Icons.Default.HelpOutline,
                                onClick = { onOpenLegalDoc(LegalDocType.SUPPORT) },
                                modifier = Modifier.testTag("manage_legal_support")
                            )
                        }

                        item(key = "manage_legal_delete") {
                            GlassListItem(
                                headline = p10Label(isHindi, "खाता हटाने की जानकारी", "Delete Account Info"),
                                supportingText = p10Label(isHindi, "स्थायी खाता विलोपन प्रक्रिया देखें", "Review permanent account deletion policy"),
                                leadingIcon = Icons.Default.DeleteOutline,
                                onClick = { onOpenLegalDoc(LegalDocType.DELETE_ACCOUNT) },
                                modifier = Modifier.testTag("manage_legal_delete")
                            )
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
                subtitle = p10Label(
                    isHindi,
                    "${duties.size} कक्ष निरीक्षक ड्यूटी",
                    "${duties.size} invigilator duty slot(s)"
                ),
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
                                subtitle = p10Label(
                                    isHindi,
                                    "${upcomingDuties.size} ड्यूटी शेष",
                                    "${upcomingDuties.size} scheduled"
                                ),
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
