package com.example.ui.designsystem

import android.graphics.Bitmap
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.WorkspacePremium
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.SchoolEntity
import com.example.domain.OrgPlanStatusSnapshot
import com.example.domain.SchoolPlanState
import com.example.ui.standardLanguageToggleLabel
import com.example.ui.theme.AppTheme
import com.example.ui.theme.LocalMotionConfig
import com.example.util.ImageUtils
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Shared display date formatter keeping human dates consistent across Home, Diary,
 * Student Register, Receipts, and management screens ("06 Dec 2026" / "06 दिस 2026").
 */
object AppDateFormatter {
    private val displayFormatterEn: DateTimeFormatter =
        DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH)

    private val hindiShortMonths = arrayOf(
        "जन", "फ़र", "मार्च", "अप्रैल", "मई", "जून",
        "जुल", "अग", "सित", "अक्टू", "नव", "दिस"
    )

    fun formatDisplayDate(dateIso: String, isHindi: Boolean = false): String {
        val clean = dateIso.trim()
        if (clean.isEmpty()) return ""
        return runCatching {
            val parsed = LocalDate.parse(clean)
            if (isHindi) {
                val day = parsed.dayOfMonth.toString().padStart(2, '0')
                val month = hindiShortMonths[(parsed.monthValue - 1).coerceIn(0, 11)]
                "$day $month ${parsed.year}"
            } else {
                parsed.format(displayFormatterEn)
            }
        }.getOrDefault(clean)
    }
}

/**
 * Computes crisp 1-2 character initials from a school name for the logo monogram fallback.
 * Never shows a generic graduation cap icon.
 */
fun computeSchoolInitials(schoolName: String): String {
    val parts = schoolName
        .trim()
        .split(Regex("[\\s.,/-]+"))
        .filter { it.isNotBlank() }
    return when {
        parts.isEmpty() -> "SC"
        parts.size == 1 -> parts[0].take(2).uppercase(Locale.ENGLISH)
        else -> "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
    }
}

/**
 * Reusable school logo badge (rounded square + subtle light border):
 * 1. Displays the uploaded school logo when valid Base64 is present (cached via ImageUtils).
 * 2. Shows a soft shimmer placeholder while [isLoading] is true and no logo is decoded yet.
 * 3. Falls back cleanly to the school's initials monogram when no logo is uploaded or corrupt.
 * Never uses a generic graduation cap icon.
 */
@Composable
fun SchoolLogoBadge(
    logoBase64: String,
    schoolName: String,
    size: Dp = 42.dp,
    isLoading: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val reduceMotion = LocalMotionConfig.current.reduceMotion
    val decodedBitmap: Bitmap? = remember(logoBase64) {
        ImageUtils.resolveSchoolLogoBitmap(logoBase64, maxDimPx = 256)
    }
    val initials = remember(schoolName) { computeSchoolInitials(schoolName) }
    val shape = RoundedCornerShape(12.dp)
    val badgeDescription = if (decodedBitmap != null) {
        "$schoolName logo"
    } else {
        "$schoolName monogram $initials"
    }

    val shimmerAlpha = if (isLoading && decodedBitmap == null && !reduceMotion) {
        val transition = rememberInfiniteTransition(label = "school_logo_shimmer")
        transition.animateFloat(
            initialValue = 0.25f,
            targetValue = 0.65f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "school_logo_shimmer_alpha"
        ).value
    } else {
        0.35f
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(
                when {
                    decodedBitmap != null -> Color.White
                    isLoading -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = shimmerAlpha)
                    else -> MaterialTheme.colorScheme.primaryContainer
                }
            )
            .border(
                width = 1.dp,
                color = if (decodedBitmap != null) {
                    colors.glassBorder.copy(alpha = 0.8f)
                } else {
                    colors.primaryAccent.copy(alpha = 0.28f)
                },
                shape = shape
            )
            .semantics { contentDescription = badgeDescription },
        contentAlignment = Alignment.Center
    ) {
        when {
            decodedBitmap != null -> {
                Image(
                    bitmap = decodedBitmap.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(size)
                        .padding(3.dp)
                )
            }
            isLoading -> {
                Box(
                    modifier = Modifier
                        .size(size)
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = shimmerAlpha),
                                    MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = shimmerAlpha)
                                )
                            )
                        )
                )
            }
            else -> {
                Text(
                    text = initials,
                    style = if (size >= 44.dp) {
                        MaterialTheme.typography.titleSmall
                    } else {
                        MaterialTheme.typography.labelMedium
                    },
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

/**
 * One clean, universal top school header shared by Home and all top-level section hubs.
 *
 * Shows ONLY:
 * - School logo (uploaded logo, shimmer while loading, or initials monogram — never generic cap)
 * - School name (clickable dropdown switcher ONLY if >1 school, or when org/manage actions exist)
 * - Subtitle line (date + session on Home, or session / active school context on hubs)
 * - Optional compact language toggle ("EN / हिं" / "हिं / EN") & optional Setup guide button
 *
 * Explicitly does NOT render Sync status chips, "Online" pills, or Plan/capacity chips.
 */
@Composable
fun UniversalSchoolHeader(
    schoolName: String,
    schoolLogoBase64: String,
    activeSchoolId: Long,
    switchableSchools: List<SchoolEntity>,
    subtitle: String,
    isHindi: Boolean,
    onSelectSchool: (Long) -> Unit,
    onToggleLanguage: (() -> Unit)? = null,
    onManageSchools: (() -> Unit)? = null,
    onSwitchOrganisation: (() -> Unit)? = null,
    activeOrgName: String? = null,
    planStatus: OrgPlanStatusSnapshot? = null,
    isOwner: Boolean = false,
    onOpenSubscriptionScreen: (() -> Unit)? = null,
    planChipTestTag: String = "home_plan_chip",
    showReopenGuideButton: Boolean = false,
    onReopenSetupGuide: (() -> Unit)? = null,
    classCountLookup: ((Long) -> Int)? = null,
    isLoadingLogo: Boolean = false,
    asCard: Boolean = true,
    applyStatusBarInsets: Boolean = false,
    headerTestTag: String = "universal_school_header",
    switcherTestTag: String = "home_school_switcher_trigger",
    staticTitleTestTag: String = "home_school_title_static",
    subtitleTestTag: String = "home_today_date_label",
    languageToggleTestTag: String = "phase13_language_toggle",
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val fontScale = LocalDensity.current.fontScale
    var showMenu by remember { mutableStateOf(false) }

    val hasMultipleSchools = switchableSchools.size > 1
    val hasDropdownActions = hasMultipleSchools ||
        (!asCard && (onManageSchools != null || onSwitchOrganisation != null))
    val displaySchoolName = SchoolIdentityLabels.schoolDisplayName(schoolName, isHindi)
    val showPlanChip = isOwner && planStatus != null && onOpenSubscriptionScreen != null

    val innerContent: @Composable () -> Unit = {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (applyStatusBarInsets) {
                        Modifier.windowInsetsPadding(statusBarAndCutoutTopInsets())
                    } else {
                        Modifier
                    }
                )
        ) {
            val isVeryTight = maxWidth < 340.dp || fontScale >= 1.25f

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (!asCard) {
                            Modifier.padding(horizontal = spacing.md, vertical = 10.dp)
                        } else {
                            Modifier
                        }
                    ),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Left + Centre: Logo + School Name + Subtitle (clickable only when switcher applies)
                    Box(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (hasDropdownActions) {
                                        Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .heightIn(min = 48.dp)
                                            .minimumInteractiveComponentSize()
                                            .clickable { showMenu = true }
                                            .testTag(switcherTestTag)
                                    } else {
                                        Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag(staticTitleTestTag)
                                    }
                                )
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SchoolLogoBadge(
                                logoBase64 = schoolLogoBase64,
                                schoolName = displaySchoolName,
                                size = if (asCard) 42.dp else 38.dp,
                                isLoading = isLoadingLogo,
                                modifier = Modifier.testTag("universal_header_school_logo")
                            )

                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = displaySchoolName,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary,
                                        maxLines = if (isVeryTight) 2 else 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (hasMultipleSchools || hasDropdownActions) {
                                        Spacer(Modifier.width(2.dp))
                                        Icon(
                                            imageVector = Icons.Default.ArrowDropDown,
                                            contentDescription = if (isHindi) "स्कूल बदलें" else "Switch school",
                                            tint = colors.primaryAccent,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                if (subtitle.isNotBlank()) {
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.testTag(subtitleTestTag)
                                    )
                                }
                            }
                        }

                        if (hasDropdownActions) {
                            DropdownMenu(
                                expanded = showMenu,
                                onDismissRequest = { showMenu = false },
                                modifier = Modifier.testTag("home_school_switcher_menu")
                            ) {
                                switchableSchools.forEach { school ->
                                    val isSelected = school.id == activeSchoolId
                                    val optionSchoolName = SchoolIdentityLabels.schoolDisplayName(school, isHindi)
                                    DropdownMenuItem(
                                        leadingIcon = {
                                            SchoolLogoBadge(
                                                logoBase64 = school.logoBase64,
                                                schoolName = optionSchoolName,
                                                size = 28.dp
                                            )
                                        },
                                        text = {
                                            Column {
                                                Text(
                                                    text = optionSchoolName,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                    color = if (isSelected) colors.primaryAccent else colors.textPrimary,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                classCountLookup?.let { countFn ->
                                                    Text(
                                                        text = if (isHindi) "${countFn(school.id)} कक्षाएँ" else "${countFn(school.id)} classes",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = colors.textSecondary
                                                    )
                                                }
                                            }
                                        },
                                        trailingIcon = if (isSelected) {
                                            {
                                                Icon(
                                                    imageVector = Icons.Default.Check,
                                                    contentDescription = if (isHindi) "चयनित" else "Selected",
                                                    tint = colors.primaryAccent
                                                )
                                            }
                                        } else null,
                                        onClick = {
                                            showMenu = false
                                            onSelectSchool(school.id)
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag(
                                                if (asCard) "home_school_option_${school.id}"
                                                else "switch_school_${school.id}"
                                            )
                                    )
                                }

                                if (onManageSchools != null) {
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
                                                text = if (isHindi) "स्कूल व कक्षाएँ प्रबंधित करें" else "Manage Schools & Classes",
                                                fontWeight = FontWeight.Bold,
                                                color = colors.primaryAccent,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        onClick = {
                                            showMenu = false
                                            onManageSchools()
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("switcher_manage_schools")
                                    )
                                }

                                if (onSwitchOrganisation != null && !activeOrgName.isNullOrBlank()) {
                                    val orgLabel = SchoolIdentityLabels.organisationDisplayName(activeOrgName, isHindi)
                                    DropdownMenuItem(
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Default.Apartment,
                                                contentDescription = null,
                                                tint = colors.textSecondary
                                            )
                                        },
                                        text = {
                                            Text(
                                                text = if (isHindi) "संगठन बदलें ($orgLabel)" else "Switch organisation ($orgLabel)",
                                                color = colors.textPrimary,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        onClick = {
                                            showMenu = false
                                            onSwitchOrganisation()
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("switch_org_header_button")
                                    )
                                }
                            }
                        }
                    }

                    // Right actions: compact Owner Plan chip + Language toggle (inline when room permits)
                    if (!isVeryTight && (showPlanChip || onToggleLanguage != null)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (showPlanChip) {
                                OwnerHeaderPlanChip(
                                    planStatus = planStatus!!,
                                    isHindi = isHindi,
                                    onClick = onOpenSubscriptionScreen!!,
                                    testTag = planChipTestTag
                                )
                            }
                            if (onToggleLanguage != null) {
                                HeaderLanguageToggleButton(
                                    isHindi = isHindi,
                                    onClick = onToggleLanguage,
                                    testTag = languageToggleTestTag
                                )
                            }
                        }
                    }
                }

                // Secondary compact action strip ONLY when tight (320dp / 1.3x) or when Setup guide is shown
                val showSecondaryStrip = (isVeryTight && (showPlanChip || onToggleLanguage != null)) ||
                    (showReopenGuideButton && onReopenSetupGuide != null)
                if (showSecondaryStrip) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isVeryTight && showPlanChip) {
                            OwnerHeaderPlanChip(
                                planStatus = planStatus!!,
                                isHindi = isHindi,
                                onClick = onOpenSubscriptionScreen!!,
                                testTag = planChipTestTag
                            )
                        }
                        if (isVeryTight && onToggleLanguage != null) {
                            HeaderLanguageToggleButton(
                                isHindi = isHindi,
                                onClick = onToggleLanguage,
                                testTag = languageToggleTestTag
                            )
                        }
                        if (showReopenGuideButton && onReopenSetupGuide != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                border = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.25f)),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(onClick = onReopenSetupGuide)
                                    .testTag("reopen_setup_guide_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = colors.primaryAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (isHindi) "सेटअप गाइड" else "Setup guide",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.primaryAccent,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (asCard) {
        GlassCard(
            modifier = modifier
                .fillMaxWidth()
                .testTag(headerTestTag),
            intensity = GlassIntensity.Prominent,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
        ) {
            innerContent()
        }
    } else {
        GlassSurface(
            shape = RectangleShape,
            intensity = GlassIntensity.Prominent,
            modifier = modifier
                .fillMaxWidth()
                .testTag(headerTestTag)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                innerContent()
                HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.55f))
            }
        }
    }
}

/**
 * Pure label helper for the compact Owner plan chip on Home & hub headers.
 * Never includes child counts or capacities.
 */
fun formatOwnerHeaderPlanChipLabel(
    planStatus: OrgPlanStatusSnapshot,
    isHindi: Boolean
): String = when {
    planStatus.state == SchoolPlanState.TRIAL_7D -> if (isHindi) "ट्रायल" else "Trial"
    planStatus.currentPlan.isFreeTier -> if (isHindi) "मुफ़्त" else "Free"
    else -> planStatus.currentPlan.displayName(isHindi)
}

/**
 * Compact Owner-only plan pill (~32dp visual height centered inside a >= 48dp accessible tap target):
 * - Free tier: neutral surface + crisp border
 * - Paid / Trial tier: primaryContainer + onPrimaryContainer
 * - Grace / Expired: adds a small warning indicator dot
 */
@Composable
private fun OwnerHeaderPlanChip(
    planStatus: OrgPlanStatusSnapshot,
    isHindi: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val colors = AppTheme.colors
    val label = remember(planStatus.currentPlan, planStatus.state, isHindi) {
        formatOwnerHeaderPlanChipLabel(planStatus, isHindi)
    }
    val isPaidOrTrial = !planStatus.currentPlan.isFreeTier ||
        planStatus.state == SchoolPlanState.TRIAL_7D ||
        planStatus.state == SchoolPlanState.ACTIVE_PAID
    val showWarningDot = planStatus.state == SchoolPlanState.EXPIRED_GRACE ||
        planStatus.state == SchoolPlanState.EXPIRED

    val containerColor = if (isPaidOrTrial) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        colors.solidSubtleSurface
    }
    val contentColor = if (isPaidOrTrial) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        colors.textPrimary
    }
    val borderColor = if (isPaidOrTrial) {
        colors.primaryAccent.copy(alpha = 0.35f)
    } else {
        colors.solidBorder
    }
    val a11yLabel = if (isHindi) "स्कूल प्लान: $label" else "School Plan: $label"

    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(16.dp))
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .semantics { contentDescription = a11yLabel }
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = containerColor,
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier.heightIn(min = 32.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.WorkspacePremium,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = contentColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                if (showWarningDot) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(
                                if (planStatus.state == SchoolPlanState.EXPIRED) colors.negativeAmount
                                else colors.warningMoneyDue
                            )
                            .testTag("${testTag}_warning_dot")
                    )
                }
            }
        }
    }
}

@Composable
private fun HeaderLanguageToggleButton(
    isHindi: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val colors = AppTheme.colors
    val label = standardLanguageToggleLabel(isHindi)
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.25f)),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Translate,
                contentDescription = if (isHindi) "भाषा बदलें" else "Switch language",
                tint = colors.primaryAccent,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.primaryAccent,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
