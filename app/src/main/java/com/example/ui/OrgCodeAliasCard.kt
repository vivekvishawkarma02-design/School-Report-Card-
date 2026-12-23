package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Key
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.example.R
import com.example.data.cloud.CloudOrganisation
import com.example.data.cloud.OrgCodeAliasFlags
import com.example.domain.OrgCodeAliasEligibility
import com.example.domain.OrgCodeAliasPlanner
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.theme.AppTheme

/**
 * ORG-CODE-2 — Owner-only card in Members & Access for creating and displaying an optional
 * immutable 8-character short school code (`aliasCode`).
 *
 * Uses [GlassCard], [GlassButton], and [GlassDialog] (zero AlertDialog, zero Brush, zero `!!`).
 */
@Composable
fun OrgCodeAliasCard(
    org: CloudOrganisation?,
    isOwner: Boolean,
    isHindi: Boolean,
    onCreateAlias: (onDone: (Result<String>) -> Unit) -> Unit,
    modifier: Modifier = Modifier
) {
    if (!isOwner || org == null) return

    val flagEnabled = OrgCodeAliasFlags.isAliasCodeEnabled()
    val displayInfo = remember(org.code, org.aliasCode) {
        OrgCodeAliasPlanner.resolveDisplayInfo(org.code, org.aliasCode)
    }
    val eligibility = remember(flagEnabled, isOwner, org.code, org.aliasCode) {
        OrgCodeAliasPlanner.evaluateEligibility(
            featureEnabled = flagEnabled,
            isOwner = isOwner,
            primaryCode = org.code,
            existingAliasCode = org.aliasCode
        )
    }

    // Show card ONLY when an alias already exists OR when owner is eligible to create one.
    if (!displayInfo.hasAlias && eligibility != OrgCodeAliasEligibility.Eligible) return

    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val context = LocalContext.current

    var showConfirmDialog by remember { mutableStateOf(false) }
    var isCreating by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    GlassCard(
        intensity = GlassIntensity.Regular,
        modifier = modifier
            .fillMaxWidth()
            .testTag("org_code_alias_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            if (displayInfo.hasAlias) {
                Text(
                    text = stringResource(R.string.org_alias_share_heading),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = displayInfo.aliasDisplayCode,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.primaryAccent,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("org_alias_display_code")
                    )
                    GlassButton(
                        text = stringResource(R.string.org_alias_copy_action),
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("School Code", displayInfo.aliasDisplayCode))
                        },
                        variant = GlassButtonVariant.Secondary,
                        leadingIcon = Icons.Default.ContentCopy,
                        modifier = Modifier.testTag("org_alias_copy_btn")
                    )
                }
                Text(
                    text = stringResource(R.string.org_alias_legacy_heading),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(top = spacing.xs)
                )
                Text(
                    text = displayInfo.primaryDisplayCode,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    modifier = Modifier.testTag("org_alias_legacy_code")
                )
                Text(
                    text = stringResource(R.string.org_alias_both_work_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
            } else {
                Text(
                    text = stringResource(R.string.org_alias_create_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                Text(
                    text = stringResource(R.string.org_alias_create_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.negativeAmount,
                        modifier = Modifier.testTag("org_alias_error_text")
                    )
                }
                GlassButton(
                    text = if (isCreating) {
                        stringResource(R.string.org_alias_creating_action)
                    } else {
                        stringResource(R.string.org_alias_create_action)
                    },
                    onClick = {
                        errorMessage = null
                        showConfirmDialog = true
                    },
                    enabled = !isCreating,
                    variant = GlassButtonVariant.Primary,
                    leadingIcon = Icons.Default.Key,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("org_alias_create_btn")
                )
            }
        }
    }

    if (showConfirmDialog && !displayInfo.hasAlias) {
        GlassDialog(
            onDismissRequest = { if (!isCreating) showConfirmDialog = false },
            title = stringResource(R.string.org_alias_confirm_title),
            subtitle = stringResource(R.string.org_alias_confirm_body),
            icon = Icons.Default.Key,
            confirmLabel = stringResource(R.string.org_alias_confirm_action),
            confirmEnabled = !isCreating,
            dismissLabel = if (isCreating) null else stringResource(R.string.org_alias_cancel_action),
            onDismiss = if (isCreating) null else ({ showConfirmDialog = false }),
            confirmTestTag = "org_alias_confirm_btn",
            dismissTestTag = "org_alias_cancel_btn",
            onConfirm = {
                showConfirmDialog = false
                isCreating = true
                errorMessage = null
                onCreateAlias { result ->
                    isCreating = false
                    result.onFailure { err ->
                        errorMessage = err.message ?: if (isHindi) {
                            "छोटा स्कूल कोड नहीं बन सका। कृपया पुनः प्रयास करें।"
                        } else {
                            "Could not create a short school code. Please try again."
                        }
                    }
                }
            }
        )
    }
}
