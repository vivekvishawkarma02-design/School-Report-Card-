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
import androidx.compose.ui.unit.sp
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
import com.example.domain.i18n.suiteUiStr
import com.example.domain.i18n.suiteUiFmt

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
private fun extractGraphemeClusters(word: String, maxCount: Int): List<String> {
    if (word.isEmpty() || maxCount <= 0) return emptyList()
    val iterator = java.text.BreakIterator.getCharacterInstance(Locale.ROOT)
    iterator.setText(word)
    val clusters = mutableListOf<String>()
    var start = iterator.first()
    var end = iterator.next()
    while (end != java.text.BreakIterator.DONE && clusters.size < maxCount) {
        val cluster = word.substring(start, end)
        if (cluster.isNotBlank()) clusters.add(cluster)
        start = end
        end = iterator.next()
    }
    return clusters
}

fun computeSchoolInitials(schoolName: String): String {
    val parts = schoolName
        .trim()
        .split(Regex("[\\s.,/-]+"))
        .filter { it.isNotBlank() }
    return when {
        parts.isEmpty() -> "SC"
        parts.size == 1 -> extractGraphemeClusters(parts[0], 2).joinToString("").uppercase(Locale.ROOT)
        else -> {
            val first = extractGraphemeClusters(parts[0], 1).firstOrNull().orEmpty()
            val second = extractGraphemeClusters(parts[1], 1).firstOrNull().orEmpty()
            "$first$second".uppercase(Locale.ROOT).ifBlank { "SC" }
        }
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
    val reduceMotion = LocalMotionConfig.current.reduceMotion || com.example.ui.design.LocalIsLowRamDevice.current
    val decodedBitmap: Bitmap? = remember(logoBase64) {
        ImageUtils.resolveSchoolLogoBitmap(logoBase64, maxDimPx = 256)
    }
    val initials = remember(schoolName) { computeSchoolInitials(schoolName) }
    val shape = RoundedCornerShape(AppTheme.radii.md)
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
                animation = tween(durationMillis = com.example.ui.design.DesignTokens.Motion.SHIMMER_MS, easing = LinearEasing),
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
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = shimmerAlpha))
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
    languageToggleTestTag: String = "",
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
            val isVeryTight = maxWidth < 260.dp || fontScale >= 1.5f

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (!asCard) {
                            Modifier.padding(horizontal = spacing.md, vertical = 8.dp)
                        } else {
                            Modifier
                        }
                    ),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Left + Centre: 56dp Logo + School Name + Subtitle (clickable only when switcher applies)
                    Box(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (hasDropdownActions) {
                                        Modifier
                                            .clip(RoundedCornerShape(AppTheme.radii.md))
                                            .heightIn(min = 48.dp)
                                            .minimumInteractiveComponentSize()
                                            .clickable { showMenu = true }
                                            .testTag(switcherTestTag)
                                    } else {
                                        Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag(staticTitleTestTag)
                                    }
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SchoolLogoBadge(
                                logoBase64 = schoolLogoBase64,
                                schoolName = displaySchoolName,
                                size = if (asCard) 56.dp else 44.dp,
                                isLoading = isLoadingLogo,
                                modifier = Modifier.testTag("universal_header_school_logo")
                            )

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = displaySchoolName,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (hasMultipleSchools || hasDropdownActions) {
                                        Spacer(Modifier.width(2.dp))
                                        Icon(
                                            imageVector = Icons.Default.ArrowDropDown,
                                            contentDescription = suiteUiStr(isHindi, "स्कूल बदलें", "Switch school"),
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
                                                        text = suiteUiFmt(isHindi, "{0} कक्षाएँ", "{0} classes", countFn(school.id)),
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
                                                    contentDescription = suiteUiStr(isHindi, "चयनित", "Selected"),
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
                                                text = suiteUiStr(isHindi, "स्कूल व कक्षाएँ प्रबंधित करें", "Manage Schools & Classes"),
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
                                                text = suiteUiFmt(isHindi, "संगठन बदलें ({0})", "Switch organisation ({0})", orgLabel),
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

                    // TOP-RIGHT corner: subtle compact Plan Badge (language toggle is exclusively in Settings)
                    if (showPlanChip && !isVeryTight) {
                        OwnerHeaderPlanChip(
                            planStatus = planStatus,
                            isHindi = isHindi,
                            onClick = onOpenSubscriptionScreen,
                            testTag = planChipTestTag
                        )
                    }
                }

                if (showPlanChip && isVeryTight) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("universal_header_plan_chip_stacked_row"),
                        horizontalArrangement = Arrangement.Start,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OwnerHeaderPlanChip(
                            planStatus = planStatus,
                            isHindi = isHindi,
                            onClick = onOpenSubscriptionScreen,
                            testTag = planChipTestTag
                        )
                    }
                }

                if (showReopenGuideButton && onReopenSetupGuide != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val guideShape = RoundedCornerShape(AppTheme.radii.md)
                        Surface(
                            shape = guideShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            border = BorderStroke(1.dp, colors.solidBorder),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(guideShape)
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
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = suiteUiStr(isHindi, "सेटअप गाइड", "Setup guide"),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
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

    if (asCard) {
        GlassCard(
            modifier = modifier
                .fillMaxWidth()
                .testTag(headerTestTag),
            intensity = GlassIntensity.Prominent,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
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
    planStatus.state == SchoolPlanState.TRIAL_7D -> suiteUiStr(isHindi, "ट्रायल", "Trial")
    planStatus.currentPlan.isFreeTier -> suiteUiStr(isHindi, "मुफ़्त", "Free")
    else -> planStatus.currentPlan.displayName(isHindi)
}

/**
 * Subtle compact Owner-only plan pill (~28dp visual height pinned top-right inside a >= 48dp accessible tap target):
 * - Free tier: neutral subtle surface + crisp low-alpha border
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
        MaterialTheme.colorScheme.secondaryContainer
    }
    val contentColor = if (isPaidOrTrial) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer
    }
    val borderColor = if (isPaidOrTrial) {
        colors.primaryAccent.copy(alpha = 0.28f)
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    }
    val a11yLabel = suiteUiFmt(isHindi, "स्कूल प्लान: {0}", "School Plan: {0}", label)

    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(com.example.ui.design.DesignTokens.Radius.button))
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .semantics { contentDescription = a11yLabel }
            .testTag(testTag),
        contentAlignment = Alignment.TopEnd
    ) {
        Surface(
            shape = RoundedCornerShape(com.example.ui.design.DesignTokens.Radius.button),
            color = containerColor,
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier.heightIn(min = 28.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.WorkspacePremium,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold
                    ),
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
