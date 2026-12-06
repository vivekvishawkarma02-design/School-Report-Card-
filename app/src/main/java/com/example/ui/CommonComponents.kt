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
import androidx.compose.material.icons.filled.Check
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
import com.example.ui.theme.AbsentAmber
import com.example.ui.theme.AbsentAmberContainer
import com.example.ui.theme.AppTheme
import com.example.ui.theme.FailRed
import com.example.ui.theme.FailRedContainer
import com.example.ui.theme.PassGreen
import com.example.ui.theme.PassGreenContainer
import com.example.util.ImageUtils

@Composable
fun SchoolSwitcherBar(
    uiState: SchoolUiState,
    onSelectSchool: (Long) -> Unit,
    onManageSchools: () -> Unit,
    onSwitchOrganisation: () -> Unit = {},
    onSyncStatusClick: () -> Unit = {},
    onOpenConflictLog: () -> Unit = {},
    onDismissConflicts: () -> Unit = {},
    applyStatusBarInsets: Boolean = false,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val activeSchool = uiState.activeSchool
    val canManageSchools = uiState.canEdit(com.example.domain.AppModule.SETTINGS)
    val switchableSchools = remember(uiState.schools) {
        val active = uiState.schools.filter { it.active }
        active.ifEmpty { uiState.schools }
    }

    val colors = AppTheme.colors
    val radii = AppTheme.radii
    val spacing = AppTheme.spacing
    val fontScale = LocalDensity.current.fontScale

    GlassSurface(
        shape = RectangleShape,
        intensity = GlassIntensity.Prominent,
        modifier = modifier.fillMaxWidth()
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (applyStatusBarInsets) {
                        Modifier.windowInsetsPadding(
                            WindowInsets.statusBars
                                .union(WindowInsets.displayCutout)
                                .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                        )
                    } else {
                        Modifier
                    }
                )
        ) {
            val isTight = AdaptiveLayoutRules.isTightLayout(maxWidth, fontScale)

            Column(modifier = Modifier.fillMaxWidth()) {
                // Compact Multi-Tenant Organisation & Live Offline/Sync Status Header Strip
                uiState.activeOrg?.let { org ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                            .padding(horizontal = spacing.md, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .minimumInteractiveComponentSize()
                                .clickable(onClick = onSwitchOrganisation)
                                .testTag("switch_org_header_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Apartment,
                                contentDescription = "Switch organisation",
                                tint = colors.primaryAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = org.name,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            uiState.currentMember?.orgRole?.let { role ->
                                Surface(
                                    shape = RoundedCornerShape(radii.xs),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = role.shortLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.primaryAccent,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        SyncStatusChip(
                            syncUiState = uiState.syncUiState,
                            onClick = onSyncStatusClick,
                            isHindi = uiState.phase10HindiLabels
                        )
                    }
                    if (uiState.markConflicts.isNotEmpty()) {
                        ConflictNoticeBanner(
                            conflicts = uiState.markConflicts,
                            onViewLog = onOpenConflictLog,
                            onDismiss = onDismissConflicts
                        )
                    }
                    HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.55f))
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = spacing.md, vertical = spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        GlassSurface(
                            shape = RoundedCornerShape(radii.md),
                            intensity = GlassIntensity.Subtle,
                            tintOverride = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            borderOverride = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.25f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(radii.md))
                                .minimumInteractiveComponentSize()
                                .clickable(enabled = switchableSchools.size > 1 || canManageSchools) { expanded = true }
                                .testTag("top_school_switcher")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                SchoolLogoAvatar(
                                    school = activeSchool,
                                    size = 34.dp
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "ACTIVE SCHOOL (${switchableSchools.size})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.primaryAccent,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = activeSchool.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (switchableSchools.size > 1 || canManageSchools) {
                                    Icon(
                                        imageVector = Icons.Default.ArrowDropDown,
                                        contentDescription = "Switch school",
                                        tint = colors.primaryAccent
                                    )
                                }
                            }
                        }

                        DropdownMenu(
                            expanded = expanded,
                            onDismissRequest = { expanded = false }
                        ) {
                            switchableSchools.forEach { school ->
                                val isSelected = school.id == activeSchool.id
                                DropdownMenuItem(
                                    leadingIcon = {
                                        SchoolLogoAvatar(school = school, size = 28.dp)
                                    },
                                    text = {
                                        Column {
                                            Text(
                                                text = school.name,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isSelected) colors.primaryAccent else colors.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${uiState.classCountForSchool(school.id)} classes",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.textSecondary
                                            )
                                        }
                                    },
                                    trailingIcon = if (isSelected) {
                                        {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = "Selected",
                                                tint = colors.primaryAccent
                                            )
                                        }
                                    } else null,
                                    onClick = {
                                        expanded = false
                                        onSelectSchool(school.id)
                                    },
                                    modifier = Modifier.testTag("switch_school_${school.id}")
                                )
                            }
                            if (canManageSchools) {
                                HorizontalDivider()
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Apartment,
                                            contentDescription = null,
                                            tint = colors.primaryAccent
                                        )
                                    },
                                    text = {
                                        Text(
                                            text = "Manage Schools & Classes",
                                            fontWeight = FontWeight.Bold,
                                            color = colors.primaryAccent
                                        )
                                    },
                                    onClick = {
                                        expanded = false
                                        onManageSchools()
                                    },
                                    modifier = Modifier.testTag("switcher_manage_schools")
                                )
                            }
                        }
                    }

                    if (canManageSchools) {
                        AdaptiveLabel(
                            fullText = "Schools",
                            icon = Icons.Default.Tune,
                            onClick = onManageSchools,
                            contentColor = colors.primaryAccent,
                            modifier = Modifier
                                .widthIn(max = if (isTight) 52.dp else 116.dp)
                                .testTag("top_manage_schools_button")
                        )
                    }
                }
                HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.65f))
            }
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
                    contentDescription = "Select $label",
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
    val classOptions = uiState.activeSchoolClassNames.ifEmpty { listOf("No classes") }
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        CompactDropdownSelector(
            label = "Session",
            selectedValue = uiState.filter.session,
            options = uiState.settings.sessionsList(),
            onSelect = onSessionSelected,
            modifier = Modifier.weight(1.3f),
            testTag = "picker_session"
        )
        CompactDropdownSelector(
            label = "Class",
            selectedValue = uiState.effectiveClassName.ifBlank { "—" },
            options = classOptions,
            onSelect = { chosen ->
                if (chosen in uiState.activeSchoolClassNames) onClassSelected(chosen)
            },
            modifier = Modifier.weight(1f),
            testTag = "picker_class"
        )
        CompactDropdownSelector(
            label = "Sec",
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
    val customBitmap: Bitmap? = remember(logoBase64) {
        ImageUtils.resolveSchoolLogoBitmap(logoBase64)
    }
    val initials = remember(schoolName) {
        val parts = schoolName.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        when {
            parts.isEmpty() -> "SC"
            parts.size == 1 -> parts[0].take(2).uppercase()
            else -> "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
        }
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .background(if (customBitmap != null) Color.White else MaterialTheme.colorScheme.primaryContainer)
            .border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f), RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (customBitmap != null) {
            Image(
                bitmap = customBitmap.asImageBitmap(),
                contentDescription = "$schoolName logo",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(size)
                    .padding(3.dp)
            )
        } else {
            Text(
                text = initials,
                style = if (size >= 48.dp) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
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
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "Photo of $studentName",
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size)
            )
        } else {
            val initial = studentName.trim().firstOrNull()?.uppercaseChar()?.toString()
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
                    contentDescription = "Student placeholder",
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}

@Composable
fun ResultStatusBadge(status: ResultStatus, modifier: Modifier = Modifier) {
    val (bg, fg) = when (status) {
        ResultStatus.PASS -> PassGreenContainer to PassGreen
        ResultStatus.FAIL -> FailRedContainer to FailRed
        ResultStatus.PENDING -> AbsentAmberContainer to AbsentAmber
    }
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = bg,
        modifier = modifier
    ) {
        Text(
            text = status.label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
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
    onDismiss: () -> Unit
) {
    GlassDialog(
        onDismissRequest = onDismiss,
        title = title,
        confirmLabel = confirmLabel,
        onConfirm = onConfirm,
        dismissLabel = "Cancel",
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
