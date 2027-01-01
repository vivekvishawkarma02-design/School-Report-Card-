package com.example.ui

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.domain.i18n.suiteUiStr
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalDensity
import com.example.data.SchoolEntity
import com.example.domain.ResultStatus
import com.example.ui.designsystem.AdaptiveLabel
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.SchoolLogoBadge
import com.example.ui.designsystem.StatusChip
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.designsystem.UniversalSchoolHeader
import com.example.ui.theme.AppTheme
import com.example.util.ImageUtils
import com.example.domain.i18n.suiteUiFmt

@Composable
fun SchoolSwitcherBar(
    uiState: SchoolUiState,
    onSelectSchool: (Long) -> Unit,
    onManageSchools: () -> Unit,
    onSwitchOrganisation: () -> Unit = {},
    onSyncStatusClick: () -> Unit = {},
    onOpenConflictLog: () -> Unit = {},
    onDismissConflicts: () -> Unit = {},
    onToggleHindiLabels: (() -> Unit)? = null,
    onOpenSubscriptionScreen: (() -> Unit)? = null,
    onOpenMessenger: (() -> Unit)? = null,
    onOpenAiHelper: (() -> Unit)? = null,
    messengerUnreadCount: Int = 0,
    applyStatusBarInsets: Boolean = false,
    modifier: Modifier = Modifier
) {
    val activeSchool = uiState.activeSchool
    val canManageSchools = uiState.canEdit(com.example.domain.AppModule.SETTINGS)
    val isHindi = uiState.phase10HindiLabels
    val switchableSchools = remember(uiState.schools) {
        val active = uiState.schools.filter { it.active }
        active.ifEmpty { uiState.schools }
    }
    val sessionSubtitle = remember(uiState.filter.session, isHindi) {
        if (uiState.filter.session.isNotBlank()) {
            suiteUiFmt(isHindi, "सत्र {0}", "Session {0}", uiState.filter.session)
        } else {
            ""
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        UniversalSchoolHeader(
            schoolName = com.example.ui.designsystem.SchoolIdentityLabels.schoolDisplayName(activeSchool, isHindi),
            schoolLogoBase64 = activeSchool.logoBase64,
            activeSchoolId = activeSchool.id,
            switchableSchools = switchableSchools,
            subtitle = sessionSubtitle,
            isHindi = isHindi,
            onSelectSchool = onSelectSchool,
            onToggleLanguage = null,
            onManageSchools = if (canManageSchools) onManageSchools else null,
            onSwitchOrganisation = if (uiState.activeOrg != null) onSwitchOrganisation else null,
            activeOrgName = uiState.activeOrg?.let {
                com.example.ui.designsystem.SchoolIdentityLabels.organisationDisplayName(it, isHindi)
            },
            planStatus = if (uiState.isInitialized) uiState.orgPlanStatus else null,
            isOwner = uiState.isOwner,
            onOpenSubscriptionScreen = onOpenSubscriptionScreen,
            planChipTestTag = "hub_plan_chip",
            classCountLookup = { schoolId -> uiState.classCountForSchool(schoolId) },
            isLoadingLogo = !uiState.isInitialized,
            asCard = false,
            applyStatusBarInsets = applyStatusBarInsets,
            headerTestTag = "universal_hub_school_header",
            switcherTestTag = "top_school_switcher",
            staticTitleTestTag = "top_school_switcher",
            subtitleTestTag = "hub_session_subtitle",
            trailingActions = if (onOpenAiHelper != null || onOpenMessenger != null) {
                {
                    if (onOpenAiHelper != null) {
                        androidx.compose.material3.IconButton(
                            onClick = onOpenAiHelper,
                            modifier = Modifier.testTag("header_ai_helper_button")
                        ) {
                            Icon(
                                imageVector = androidx.compose.material.icons.Icons.Default.AutoAwesome,
                                contentDescription = suiteUiStr(isHindi, "AI सहायक", "AI Helper"),
                                tint = AppTheme.colors.primaryAccent
                            )
                        }
                    }
                    if (onOpenMessenger != null) {
                        androidx.compose.material3.IconButton(
                            onClick = onOpenMessenger,
                            modifier = Modifier.testTag("header_messenger_button")
                        ) {
                            if (messengerUnreadCount > 0) {
                                androidx.compose.material3.BadgedBox(
                                    badge = {
                                        androidx.compose.material3.Badge {
                                            Text(if (messengerUnreadCount > 9) "9+" else "$messengerUnreadCount")
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = androidx.compose.material.icons.Icons.Default.Forum,
                                        contentDescription = suiteUiStr(isHindi, "कैंपस मैसेंजर", "Campus Messenger"),
                                        tint = AppTheme.colors.primaryAccent
                                    )
                                }
                            } else {
                                Icon(
                                    imageVector = androidx.compose.material.icons.Icons.Default.Forum,
                                    contentDescription = suiteUiStr(isHindi, "कैंपस मैसेंजर", "Campus Messenger"),
                                    tint = AppTheme.colors.primaryAccent
                                )
                            }
                        }
                    }
                }
            } else null
        )
        if (uiState.markConflicts.isNotEmpty()) {
            ConflictNoticeBanner(
                conflicts = uiState.markConflicts,
                onViewLog = onOpenConflictLog,
                onDismiss = onDismissConflicts,
                isHindi = uiState.phase10HindiLabels
            )
        }
    }
}

@Composable
fun CompactDropdownSelector(
    label: String,
    selectedValue: String,
    options: List<String>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = ""
) {
    var expanded by remember { mutableStateOf(false) }

    val colors = AppTheme.colors
    val radii = AppTheme.radii

    Box(modifier = modifier) {
        GlassSurface(
            shape = RoundedCornerShape(radii.md),
            intensity = GlassIntensity.Subtle,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .minimumInteractiveComponentSize()
                .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier)
                .clickable { expanded = true }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = selectedValue.ifBlank { "—" },
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = p10Fmt(
                        com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi",
                        "{0} चुनें",
                        "Select {0}",
                        label
                    ),
                    tint = colors.primaryAccent,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = option,
                            fontWeight = if (option == selectedValue) FontWeight.Bold else FontWeight.Normal,
                            color = if (option == selectedValue) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    }
                )
            }
        }
    }
}

@Composable
fun SessionClassSectionBar(
    uiState: SchoolUiState,
    onSessionSelected: (String) -> Unit,
    onClassSelected: (String) -> Unit,
    onSectionSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val isHindi = uiState.phase10HindiLabels
    val classOptions = uiState.activeSchoolClassNames.ifEmpty { listOf(p10Label(isHindi, "कोई कक्षा नहीं", "No classes")) }
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        CompactDropdownSelector(
            label = p10Label(isHindi, "सत्र", "Session"),
            selectedValue = uiState.filter.session,
            options = uiState.settings.sessionsList(),
            onSelect = onSessionSelected,
            modifier = Modifier.weight(1.3f),
            testTag = "picker_session"
        )
        CompactDropdownSelector(
            label = p10Label(isHindi, "कक्षा", "Class"),
            selectedValue = uiState.effectiveClassName.ifBlank { "—" },
            options = classOptions,
            onSelect = { chosen ->
                if (chosen in uiState.activeSchoolClassNames) onClassSelected(chosen)
            },
            modifier = Modifier.weight(1f),
            testTag = "picker_class"
        )
        CompactDropdownSelector(
            label = p10Label(isHindi, "सेक्शन", "Sec"),
            selectedValue = uiState.filter.section,
            options = uiState.availableSections,
            onSelect = onSectionSelected,
            modifier = Modifier.weight(0.75f),
            testTag = "picker_section"
        )
    }
}

@Composable
fun SchoolLogoAvatar(
    school: SchoolEntity,
    size: Dp = 54.dp,
    modifier: Modifier = Modifier
) {
    SchoolLogoAvatar(
        logoBase64 = school.logoBase64,
        schoolName = school.name,
        size = size,
        modifier = modifier
    )
}

@Composable
fun SchoolLogoAvatar(
    logoBase64: String,
    schoolName: String,
    size: Dp = 54.dp,
    modifier: Modifier = Modifier
) {
    SchoolLogoBadge(
        logoBase64 = logoBase64,
        schoolName = schoolName,
        size = size,
        modifier = modifier
    )
}

@Composable
fun StudentPhotoThumbnail(
    photoBase64: String,
    studentName: String,
    size: Dp = 46.dp,
    modifier: Modifier = Modifier
) {
    val bitmap: Bitmap? = remember(photoBase64) { ImageUtils.decodeBase64ToBitmap(photoBase64) }
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.md))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.md)),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = p10Fmt(
                    com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi",
                    "{0} का फ़ोटो",
                    "Photo of {0}",
                    studentName
                ),
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size)
            )
        } else {
            val initial = com.example.domain.extractGraphemeClusters(studentName.trim(), 1)
                .firstOrNull()
                ?.uppercase(java.util.Locale.ROOT)
            if (initial != null) {
                Text(
                    text = initial,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontWeight = FontWeight.Bold
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = p10Label(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "छात्र प्लेसहोल्डर", "Student placeholder"),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}

@Composable
fun ResultStatusBadge(status: ResultStatus, modifier: Modifier = Modifier) {
    val tone = when (status) {
        ResultStatus.PASS -> StatusMessageTone.SUCCESS
        ResultStatus.FAIL -> StatusMessageTone.DANGER
        ResultStatus.PENDING -> StatusMessageTone.WARNING
    }
    StatusChip(
        text = status.label,
        tone = tone,
        cornerRadius = 6.dp,
        modifier = modifier
    )
}

@Composable
fun EmptyStatePanel(
    icon: ImageVector,
    title: String,
    message: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    EmptyState(
        icon = icon,
        title = title,
        message = message,
        actionLabel = actionLabel,
        onAction = onAction,
        modifier = modifier
    )
}

@Composable
fun ConfirmDangerDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    isHindi: Boolean = com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi"
) {
    GlassDialog(
        onDismissRequest = onDismiss,
        title = title,
        confirmLabel = confirmLabel,
        onConfirm = onConfirm,
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
        onDismiss = onDismiss,
        isDestructiveConfirm = true,
        confirmTestTag = "confirm_danger_button",
        modifier = Modifier.testTag("feedback_dialog")
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = AppTheme.colors.textSecondary
        )
    }
}
