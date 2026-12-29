package com.example.ui.design

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.OrgPlanStatusSnapshot
import com.example.domain.SchoolPlanState
import com.example.domain.SchoolPlanTier
import com.example.domain.i18n.suiteUiStr

/**
 * Pure label resolver for the top-bar plan badge.
 * Never includes student counts or numeric limits — only the concise plan/state label.
 */
fun formatPlanBadgeLabel(
    planStatus: OrgPlanStatusSnapshot,
    isHindi: Boolean
): String {
    if (planStatus.state == SchoolPlanState.TRIAL_7D) {
        return suiteUiStr(isHindi, "ट्रायल", "Trial")
    }
    return when (planStatus.currentPlan) {
        SchoolPlanTier.AARAMBH -> suiteUiStr(isHindi, "मुफ़्त", "Free")
        SchoolPlanTier.VIKAS -> suiteUiStr(isHindi, "विकास", "Growth")
        SchoolPlanTier.UNNATI -> suiteUiStr(isHindi, "उन्नति", "Advance")
        SchoolPlanTier.SHIKHAR -> suiteUiStr(isHindi, "शिखर", "Peak")
        SchoolPlanTier.ASEEM -> suiteUiStr(isHindi, "असीम", "Unlimited")
    }
}

/**
 * Maps [OrgPlanStatusSnapshot] to its semantic [StatusTone].
 */
fun planBadgeTone(planStatus: OrgPlanStatusSnapshot): StatusTone = when {
    planStatus.isOverLimit || planStatus.state == SchoolPlanState.EXPIRED -> StatusTone.ERROR
    planStatus.state == SchoolPlanState.EXPIRED_GRACE -> StatusTone.WARNING
    planStatus.state == SchoolPlanState.TRIAL_7D -> StatusTone.INFO
    planStatus.state == SchoolPlanState.ACTIVE_PAID -> StatusTone.SUCCESS
    else -> StatusTone.NEUTRAL
}

/**
 * Compact read-only top-right plan badge displaying the organisation's current subscription plan.
 *
 * Visual pill is ~28 dp high (12 sp text + small icon) anchored top-right inside a >= 48 dp touch
 * target. Renders nothing when [isLoaded] is false or [planStatus] is null so there is zero
 * flicker or placeholder text during initial startup.
 */
@Composable
fun PlanStatusBadge(
    planStatus: OrgPlanStatusSnapshot?,
    isLoaded: Boolean,
    isHindi: Boolean,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null
) {
    if (!isLoaded || planStatus == null) return

    val label = remember(planStatus.currentPlan, planStatus.state, isHindi) {
        formatPlanBadgeLabel(planStatus, isHindi)
    }
    val tone = remember(planStatus.state, planStatus.isOverLimit) {
        planBadgeTone(planStatus)
    }
    val showAttentionDot = planStatus.state == SchoolPlanState.EXPIRED_GRACE ||
        planStatus.state == SchoolPlanState.EXPIRED ||
        planStatus.isOverLimit
    val a11yDescription = if (isHindi) {
        if (onClick != null) "स्कूल प्लान: $label। प्लान विवरण खोलने के लिए टैप करें"
        else "स्कूल प्लान: $label"
    } else {
        if (onClick != null) "School plan: $label. Tap to view plan details"
        else "School plan: $label"
    }

    val palette = semanticColorsFor(tone)
    val badgeContainerColor = if (tone == StatusTone.NEUTRAL) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        palette.container
    }
    val badgeContentColor = if (tone == StatusTone.NEUTRAL) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        palette.content
    }
    val badgeBorderColor = if (tone == StatusTone.NEUTRAL) {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    } else {
        palette.border
    }
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .heightIn(min = DesignTokens.Spacing.minTouchTarget)
            .semantics { contentDescription = a11yDescription }
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Button,
                        onClick = onClick
                    )
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.TopEnd
    ) {
        Surface(
            shape = RoundedCornerShape(DesignTokens.Radius.button),
            color = badgeContainerColor,
            border = BorderStroke(1.dp, badgeBorderColor),
            modifier = Modifier.heightIn(min = 28.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (leadingIcon != null) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = badgeContentColor,
                        modifier = Modifier.size(13.dp)
                    )
                }
                Text(
                    text = label,
                    style = DesignTokens.Type.scaledTextStyle(
                        MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        isHindi = isHindi
                    ),
                    color = badgeContentColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                if (showAttentionDot) {
                    Surface(
                        shape = CircleShape,
                        color = palette.solid,
                        modifier = Modifier.size(6.dp)
                    ) {}
                }
            }
        }
    }
}
