package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.BulkImportLimitEvaluation
import com.example.domain.OrgPlanStatusSnapshot
import com.example.domain.StudentAddLimitCheckResult
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.theme.AppTheme

/**
 * Owner-only Home warning banner shown when active children reach >= 90% of the plan cap
 * (approaching limit) or exceed the current plan cap (over limit).
 */
@Composable
fun HomePlanLimitBanner(
    planStatus: OrgPlanStatusSnapshot,
    isHindi: Boolean,
    onUpgradeClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!planStatus.shouldShowHomeApproachingBanner && !planStatus.shouldShowHomeOverLimitBanner) return
    val colors = AppTheme.colors
    val isOver = planStatus.isOverLimit
    val tint = if (isOver) colors.negativeAmountContainer else colors.warningMoneyDueContainer
    val accent = if (isOver) colors.negativeAmount else colors.warningMoneyDue
    val limitText = planStatus.chipLimitLabel(isHindi)
    val planName = planStatus.currentPlan.displayName(isHindi)
    val nextPlanName = planStatus.recommendedPlan.displayName(isHindi)

    val title = if (isOver) {
        stringResource(if (isHindi) R.string.school_plan_over_limit_title_hi else R.string.school_plan_over_limit_title_en)
    } else {
        stringResource(if (isHindi) R.string.school_plan_approaching_title_hi else R.string.school_plan_approaching_title_en)
    }

    val body = if (isOver) {
        val note = stringResource(if (isHindi) R.string.school_plan_over_limit_note_hi else R.string.school_plan_over_limit_note_en)
        p10Label(
            isHindi,
            "$planName प्लान में सक्रिय बच्चे: ${planStatus.activeChildCount}/$limitText। $note ($nextPlanName सुझावित)",
            "Active children in $planName: ${planStatus.activeChildCount}/$limitText. $note (Suggested: $nextPlanName)"
        )
    } else {
        p10Label(
            isHindi,
            "$planName प्लान सीमा के पास: ${planStatus.activeChildCount}/$limitText सक्रिय बच्चे। नए दाखिले रोकने से बचने के लिए प्लान देखें।",
            "Approaching $planName limit: ${planStatus.activeChildCount}/$limitText active children. Review plans before new admissions fill up."
        )
    }

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_plan_limit_banner"),
        tintOverride = tint,
        borderOverride = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.WarningAmber,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
        }
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
        GlassButton(
            text = stringResource(if (isHindi) R.string.school_plan_upgrade_action_hi else R.string.school_plan_upgrade_action_en),
            onClick = onUpgradeClick,
            variant = if (isOver) GlassButtonVariant.Primary else GlassButtonVariant.Secondary,
            leadingIcon = Icons.Default.ArrowUpward,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("home_plan_limit_upgrade_btn")
        )
    }
}

/**
 * Shown inside Add Student / Convert Enquiry dialogs when adding a new child is blocked by plan cap.
 * Existing student edits, fees, marks & attendance remain 100% usable.
 */
@Composable
fun StudentPlanLimitBlockedBanner(
    limitCheck: StudentAddLimitCheckResult,
    isOwner: Boolean,
    isHindi: Boolean,
    tagPrefix: String,
    onUpgradeClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (limitCheck.allowed) return
    val colors = AppTheme.colors
    val limitText = if (limitCheck.isUnlimitedDisplay) {
        if (isHindi) "असीमित" else "Unlimited"
    } else {
        limitCheck.currentLimit.toString()
    }
    val nextPlanName = limitCheck.recommendedPlan.displayName(isHindi)

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("${tagPrefix}_blocked_banner"),
        tintOverride = colors.negativeAmountContainer,
        borderOverride = BorderStroke(1.dp, colors.negativeAmount.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.WarningAmber,
                contentDescription = null,
                tint = colors.negativeAmount,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = p10Label(
                    isHindi,
                    "नया छात्र जोड़ना रुका है (${limitCheck.activeCount}/$limitText)",
                    "Adding new student paused (${limitCheck.activeCount}/$limitText)"
                ),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = colors.negativeAmount,
                modifier = Modifier.weight(1f)
            )
        }
        Text(
            text = p10Label(
                isHindi,
                "वर्तमान प्लान (${limitCheck.currentPlan.displayName(true)}) की सक्रिय छात्र सीमा पूरी हो गई है। पुराने छात्र, शुल्क, अंक व उपस्थिति 100% चालू हैं। आगे के लिए $nextPlanName चुनें।",
                "Current plan (${limitCheck.currentPlan.displayName(false)}) active limit reached. Existing students, fees, marks & attendance stay 100% editable. Upgrade to $nextPlanName to add more."
            ),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textPrimary
        )
        if (!isOwner) {
            Text(
                text = stringResource(if (isHindi) R.string.school_plan_owner_only_msg_hi else R.string.school_plan_owner_only_msg_en),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary
            )
        } else if (onUpgradeClick != null) {
            GlassButton(
                text = stringResource(if (isHindi) R.string.school_plan_upgrade_action_hi else R.string.school_plan_upgrade_action_en),
                onClick = onUpgradeClick,
                variant = GlassButtonVariant.Primary,
                leadingIcon = Icons.Default.ArrowUpward,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("${tagPrefix}_upgrade_button")
            )
        }
    }
}

/**
 * Bulk Import preview banner showing how many ADD rows exceed the current plan limit before starting.
 * Explicitly notes that matching UPDATE rows stay allowed.
 */
@Composable
fun BulkImportPlanLimitPreviewBanner(
    evaluation: BulkImportLimitEvaluation,
    isOwner: Boolean,
    isHindi: Boolean,
    onUpgradeClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (evaluation.rowsOverLimit <= 0) return
    val colors = AppTheme.colors
    val limitText = if (evaluation.isUnlimitedDisplay) {
        if (isHindi) "असीमित" else "Unlimited"
    } else {
        evaluation.currentLimit.toString()
    }
    val nextPlanName = evaluation.recommendedPlan.displayName(isHindi)

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("bulk_import_limit_preview_banner"),
        tintOverride = colors.warningMoneyDueContainer,
        borderOverride = BorderStroke(1.dp, colors.warningMoneyDue.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.WarningAmber,
                contentDescription = null,
                tint = colors.warningMoneyDue,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = p10Label(
                    isHindi,
                    "${evaluation.rowsOverLimit} पंक्तियाँ वर्तमान प्लान सीमा से अधिक हैं",
                    "${evaluation.rowsOverLimit} rows exceed current plan limit"
                ),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
        }
        Text(
            text = p10Label(
                isHindi,
                "वर्तमान सक्रिय बच्चे: ${evaluation.activeCount}/$limitText (अधिकतम ${evaluation.allowedNewAdditions} नए छात्र जुड़ सकते हैं)। मौजूदा छात्रों के UPDATE हमेशा मान्य रहेंगे — केवल अतिरिक्त ADD पंक्तियाँ छोड़ें या $nextPlanName पर अपग्रेड करें।",
                "Current active children: ${evaluation.activeCount}/$limitText (up to ${evaluation.allowedNewAdditions} new additions fit). Existing UPDATE rows stay allowed — skip extra ADD rows or upgrade to $nextPlanName."
            ),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
        if (isOwner && onUpgradeClick != null) {
            GlassButton(
                text = stringResource(if (isHindi) R.string.school_plan_upgrade_action_hi else R.string.school_plan_upgrade_action_en),
                onClick = onUpgradeClick,
                variant = GlassButtonVariant.Primary,
                leadingIcon = Icons.Default.ArrowUpward,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("bulk_import_limit_upgrade_button")
            )
        }
    }
}
