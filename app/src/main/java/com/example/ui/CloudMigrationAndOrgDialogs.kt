package com.example.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.cloud.CloudMarkEditLog
import com.example.data.cloud.CloudMembershipEntry
import com.example.data.cloud.LocalMigrationSummary
import com.example.data.cloud.MigrationProgress
import com.example.domain.AuthMethod
import com.example.domain.AuthorDisplayHelper
import com.example.domain.MarkComponent
import com.example.domain.MarkConflictNotice
import com.example.domain.OfflineSyncEngine
import com.example.domain.OrgAccessEvaluator
import com.example.domain.SyncStatus
import com.example.domain.SyncUiState
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassTextField
import com.example.ui.theme.AbsentAmber
import com.example.ui.theme.AbsentAmberContainer
import com.example.ui.theme.AppTheme
import com.example.ui.theme.FailRed
import com.example.ui.theme.FailRedContainer
import com.example.ui.theme.PassGreen
import com.example.ui.theme.PassGreenContainer
import com.example.util.formatTechnicalLineLabel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SyncStatusChip(
    status: SyncStatus,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    SyncStatusChip(
        syncUiState = SyncUiState(status = status),
        onClick = onClick,
        modifier = modifier
    )
}

@Composable
fun SyncStatusChip(
    syncUiState: SyncUiState,
    onClick: (() -> Unit)? = null,
    isHindi: Boolean = false,
    modifier: Modifier = Modifier
) {
    val (bg, fg, icon) = when (syncUiState.status) {
        SyncStatus.ONLINE -> Triple(PassGreenContainer, PassGreen, Icons.Default.CloudDone)
        SyncStatus.OFFLINE -> Triple(AbsentAmberContainer, AbsentAmber, Icons.Default.CloudOff)
        SyncStatus.SYNCING -> Triple(AbsentAmberContainer, AbsentAmber, Icons.Default.CloudSync)
        SyncStatus.ERROR -> Triple(FailRedContainer, FailRed, Icons.Default.ErrorOutline)
    }
    val label = if (isHindi) {
        when (syncUiState.status) {
            SyncStatus.ONLINE -> "ऑनलाइन"
            SyncStatus.OFFLINE -> if (syncUiState.pendingCount > 0) "ऑफ़लाइन (${syncUiState.pendingCount})" else "ऑफ़लाइन"
            SyncStatus.SYNCING -> if (syncUiState.pendingCount > 0) "सिंक (${syncUiState.pendingCount})" else "सिंक…"
            SyncStatus.ERROR -> "सिंक त्रुटि"
        }
    } else {
        syncUiState.chipLabel
    }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.4f)),
        modifier = modifier
            .then(
                if (onClick != null) {
                    Modifier
                        .minimumInteractiveComponentSize()
                        .clickable(onClick = onClick)
                } else {
                    Modifier
                }
            )
            .testTag("sync_status_chip")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = fg,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun OfflineActionNoticeBanner(
    message: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = AbsentAmberContainer,
        border = BorderStroke(1.dp, AbsentAmber.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("offline_action_notice_banner")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.WifiOff,
                contentDescription = "Offline",
                tint = AbsentAmber,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun ConflictNoticeBanner(
    conflicts: List<MarkConflictNotice>,
    onViewLog: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (conflicts.isEmpty()) return
    Surface(
        color = AbsentAmberContainer,
        border = BorderStroke(1.dp, AbsentAmber.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("mark_conflict_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Info,
                contentDescription = "Marks updated",
                tint = AbsentAmber,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Some of your changes were replaced by newer ones",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                val first = conflicts.first()
                val summary = if (conflicts.size == 1) {
                    "${first.studentName} (${first.subjectName}): ${first.yourValue} → ${first.winningValue} by ${first.winnerName}"
                } else {
                    "${conflicts.size} mark entries were updated by a newer edit on another device."
                }
                Text(
                    text = summary,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            GlassButton(
                text = "View Log",
                onClick = onViewLog,
                variant = GlassButtonVariant.Text,
                modifier = Modifier.testTag("conflict_banner_view_log_button")
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("conflict_banner_dismiss_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Dismiss conflict notice",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

data class DeleteOrgUiState(
    val isDeleting: Boolean = false,
    val stepIndex: Int = 0,
    val totalSteps: Int = 5,
    val stepLabelEn: String = "",
    val stepLabelHi: String = "",
    val errorMessage: String? = null,
    val technicalErrorLine: String? = null
)

@Composable
fun SyncStatusDetailDialog(
    syncUiState: SyncUiState,
    onRetrySync: () -> Unit,
    onClearError: () -> Unit,
    onDismiss: () -> Unit,
    isHindi: Boolean = false
) {
    val lastSyncedLabel = remember(syncUiState.lastSyncedAtMs, isHindi) {
        if (syncUiState.lastSyncedAtMs > 0L) {
            SimpleDateFormat("dd MMM, hh:mm:ss a", Locale.US).format(Date(syncUiState.lastSyncedAtMs))
        } else {
            if (isHindi) "सर्वर पुष्टि की प्रतीक्षा है" else "Waiting for server confirmation"
        }
    }

    val needsRetry = syncUiState.status == SyncStatus.ERROR || syncUiState.pendingCount > 0
    val statusIcon = when (syncUiState.status) {
        SyncStatus.ONLINE -> Icons.Default.CloudDone
        SyncStatus.OFFLINE -> Icons.Default.CloudOff
        SyncStatus.SYNCING -> Icons.Default.CloudSync
        SyncStatus.ERROR -> Icons.Default.ErrorOutline
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = if (isHindi) "ऑफ़लाइन और क्लाउड सिंक" else "Offline & Cloud Sync",
        icon = statusIcon,
        confirmLabel = if (needsRetry) {
            if (isHindi) "फिर से सिंक करें" else "Retry Sync"
        } else {
            if (isHindi) "बंद करें" else "Close"
        },
        onConfirm = {
            if (needsRetry) onRetrySync()
            onDismiss()
        },
        dismissLabel = if (syncUiState.status == SyncStatus.ERROR) {
            if (isHindi) "त्रुटि हटाएं" else "Dismiss Error"
        } else null,
        onDismiss = if (syncUiState.status == SyncStatus.ERROR) {
            {
                onClearError()
                onDismiss()
            }
        } else null,
        confirmTestTag = if (needsRetry) "sync_dialog_retry_button" else "glass_dialog_confirm"
    ) {
        val colors = AppTheme.colors
        Text(
            text = when (syncUiState.status) {
                SyncStatus.ONLINE -> if (isHindi) {
                    "क्लाउड से जुड़ा हुआ है और सारा डेटा अपडेट है।"
                } else {
                    "Connected and up to date with Google Cloud Firestore."
                }
                SyncStatus.OFFLINE -> if (isHindi) {
                    "आप ऑफ़लाइन हैं। सभी बदलाव फ़ोन पर सुरक्षित हैं और इंटरनेट आने पर अपने आप क्लाउड पर अपलोड हो जाएंगे।"
                } else {
                    "You are offline. All marks, student edits, attendance, and co-scholastic changes save immediately on this phone and upload automatically in order when internet returns."
                }
                SyncStatus.SYNCING -> if (isHindi) {
                    "${syncUiState.pendingCount} लंबित बदलाव क्लाउड पर अपलोड हो रहे हैं…"
                } else {
                    "Uploading ${syncUiState.pendingCount} pending change(s) to the cloud in order…"
                }
                SyncStatus.ERROR -> if (isHindi) {
                    "क्लाउड पर बदलाव अपलोड करते समय सिंक त्रुटि हुई।"
                } else {
                    "A sync error occurred while uploading changes to the cloud."
                }
            },
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary
        )

        if (!syncUiState.errorMessage.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = FailRedContainer,
                border = BorderStroke(1.dp, FailRed.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = syncUiState.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = FailRed
                    )
                    if (!syncUiState.technicalErrorLine.isNullOrBlank()) {
                        Text(
                            text = formatTechnicalLineLabel(syncUiState.technicalErrorLine, isHindi),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = FailRed.copy(alpha = 0.85f),
                            modifier = Modifier.testTag("sync_error_technical_line")
                        )
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(10.dp),
            color = colors.solidSubtleSurface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = if (isHindi) "लंबित अपलोड: ${syncUiState.pendingCount}" else "Pending uploads: ${syncUiState.pendingCount}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Text(
                    text = if (isHindi) "अंतिम क्लाउड सिंक: $lastSyncedLabel" else "Last cloud sync: $lastSyncedLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
                Text(
                    text = if (isHindi) {
                        "ऑफ़लाइन डिस्क कैश: ${OfflineSyncEngine.FIRESTORE_CACHE_SIZE_MB} MB (Firestore सिंगल सोर्स ऑफ़ ट्रुथ)"
                    } else {
                        "Offline disk cache: ${OfflineSyncEngine.FIRESTORE_CACHE_SIZE_MB} MB (Firestore single source of truth)"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
            }
        }
    }
}

@Composable
fun StudentMarksHistoryDialog(
    title: String,
    logs: List<CloudMarkEditLog>,
    conflicts: List<MarkConflictNotice> = emptyList(),
    deletedUserUids: Set<String> = emptySet(),
    entityLookup: com.example.domain.EntityLookup = com.example.domain.EntityLookup.EMPTY,
    hasMore: Boolean = false,
    isLoadingMore: Boolean = false,
    onLoadMore: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = title,
        icon = Icons.Default.History,
        confirmLabel = "Close",
        onConfirm = onDismiss,
        dismissLabel = null,
        onDismiss = null,
        confirmTestTag = "close_marks_history_button"
    ) {
        val colors = AppTheme.colors
        if (conflicts.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = AbsentAmberContainer,
                border = BorderStroke(1.dp, AbsentAmber.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Replaced Offline Edits (Latest Edit Won)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = AbsentAmber
                    )
                    conflicts.forEach { c ->
                        val compLabel = MarkComponent.fromKey(c.componentKey)?.shortLabel ?: c.componentKey
                        val resolvedConflictStu = if (c.studentDocId.isNotBlank()) {
                            entityLookup.resolveStudent(c.studentDocId, storedName = c.studentName).displayNameWithStatus
                        } else {
                            c.studentName
                        }
                        Text(
                            text = "• $resolvedConflictStu — ${c.subjectName} ($compLabel): your '${c.yourValue}' → '${c.winningValue}' by ${c.winnerName}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }

        if (logs.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 20.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No mark edits recorded yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            }
        } else {
            logs.forEach { entry ->
                val compLabel = MarkComponent.fromKey(entry.componentKey)?.shortLabel ?: entry.componentKey
                val timestampMs = entry.createdAt?.toDate()?.time?.takeIf { it > 0L } ?: entry.clientEditedAtMs
                val timeText = if (timestampMs > 0L) dateFormat.format(Date(timestampMs)) else "Just now"
                val oldDisplay = entry.oldValue.ifBlank { "—" }
                val newDisplay = entry.newValue.ifBlank { "(cleared)" }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = colors.solidSubtleSurface,
                    border = BorderStroke(1.dp, colors.solidBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("mark_edit_log_row_${entry.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${entry.subjectName} • $compLabel",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = colors.primaryAccent,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (entry.hasPendingWrites) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = AbsentAmberContainer
                                ) {
                                    Text(
                                        text = "Pending",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = AbsentAmber,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                        if (entry.studentName.isNotBlank() || entry.studentId.isNotBlank()) {
                            val resolvedLogStu = if (entry.studentId.isNotBlank()) {
                                entityLookup.resolveStudent(
                                    studentIdOrKey = entry.studentId,
                                    storedName = entry.studentName,
                                    storedClassName = entry.className
                                ).fullLabel
                            } else {
                                "${entry.studentName}${if (entry.className.isNotBlank()) " (${entry.className})" else ""}"
                            }
                            Text(
                                text = resolvedLogStu,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textPrimary
                            )
                        }
                        Text(
                            text = "$oldDisplay  →  $newDisplay",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        HorizontalDivider(color = colors.solidBorder)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            val resolvedEditor = AuthorDisplayHelper.resolveAuthorName(
                                authorUid = entry.editorUid,
                                storedName = entry.editorName,
                                deletedUserUids = deletedUserUids
                            )
                            Text(
                                text = "By $resolvedEditor",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary
                            )
                            Text(
                                text = timeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            }
            if (hasMore && onLoadMore != null) {
                GlassButton(
                    text = if (isLoadingMore) "Loading..." else "Load more",
                    onClick = onLoadMore,
                    enabled = !isLoadingMore,
                    variant = GlassButtonVariant.Secondary,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
fun LocalDataMigrationDialog(
    orgName: String,
    summary: LocalMigrationSummary,
    progress: MigrationProgress,
    onStartUpload: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    GlassDialog(
        onDismissRequest = { if (!progress.isRunning) onDismiss() },
        title = "Upload This Phone's Data",
        icon = Icons.Default.CloudUpload,
        confirmLabel = when {
            progress.finished -> "Done"
            progress.isRunning -> "Uploading…"
            progress.error != null -> "Retry Upload"
            else -> "Upload to Cloud"
        },
        onConfirm = {
            if (progress.finished) onDismiss() else onStartUpload()
        },
        confirmEnabled = progress.finished || !progress.isRunning,
        confirmTestTag = if (progress.finished) "finish_local_migration_button" else "start_local_migration_button",
        dismissLabel = if (!progress.isRunning && !progress.finished) "Later" else null,
        onDismiss = if (!progress.isRunning && !progress.finished) onDismiss else null
    ) {
        Text(
            text = "Existing offline data found on this phone: ${summary.schoolCount} school(s), ${summary.studentCount} student(s), and ${summary.markCount} mark(s).",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary
        )
        Text(
            text = "Upload everything into '$orgName' in batches. Your local phone data stays untouched as a safety copy, and running this upload again never creates duplicates.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )

        if (progress.isRunning || progress.finished || progress.error != null) {
            val fraction = if (progress.totalSteps > 0) {
                (progress.completedSteps.toFloat() / progress.totalSteps.toFloat()).coerceIn(0f, 1f)
            } else 0f
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = progress.error ?: progress.statusText,
                style = MaterialTheme.typography.labelMedium,
                color = if (progress.error != null) FailRed else colors.primaryAccent
            )
        }
    }
}

@Composable
fun DeleteOrganisationDialog(
    orgName: String,
    orgCode: String,
    backupExported: Boolean,
    suggestedBackupFileName: String,
    onExportBackupToUri: (android.net.Uri) -> Unit,
    onConfirmDelete: (typedCode: String) -> Unit,
    onDismiss: () -> Unit,
    isOwner: Boolean = true,
    deleteState: DeleteOrgUiState = DeleteOrgUiState(),
    isHindi: Boolean = false,
    onRetryDelete: ((typedCode: String) -> Unit)? = null
) {
    val colors = AppTheme.colors
    var typedCode by remember { mutableStateOf("") }
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) onExportBackupToUri(uri)
    }

    val codeMatches = OrgAccessEvaluator.normalizeOrgCode(orgCode).isNotBlank() &&
        OrgAccessEvaluator.normalizeOrgCode(typedCode) == OrgAccessEvaluator.normalizeOrgCode(orgCode)
    val bothConditionsMet = isOwner && backupExported && codeMatches

    GlassDialog(
        onDismissRequest = { if (!deleteState.isDeleting) onDismiss() },
        title = if (isHindi) "पूरा संस्थान हमेशा के लिए डिलीट करें?" else "Delete Whole Organisation Forever?",
        icon = Icons.Default.WarningAmber,
        confirmLabel = if (deleteState.isDeleting) {
            if (isHindi) "डिलीट हो रहा है…" else "Deleting…"
        } else {
            if (isHindi) "संस्थान हमेशा के लिए डिलीट करें" else "Delete Organisation Forever"
        },
        onConfirm = { onConfirmDelete(typedCode) },
        confirmEnabled = bothConditionsMet && !deleteState.isDeleting,
        isDestructiveConfirm = true,
        confirmTestTag = "confirm_delete_org_button",
        dismissLabel = if (deleteState.isDeleting) null else (if (isHindi) "रद्द करें" else "Cancel"),
        onDismiss = if (deleteState.isDeleting) null else onDismiss
    ) {
        // Red destructive warning card detailing everything permanently erased
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = FailRedContainer,
            border = BorderStroke(1.dp, FailRed.copy(alpha = 0.45f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("delete_org_warning_card")
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = if (isHindi) {
                        "चेतावनी: यह कार्रवाई वापस नहीं ली जा सकती!"
                    } else {
                        "Warning: This action cannot be undone!"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = FailRed
                )
                Text(
                    text = if (isHindi) {
                        "'$orgName' को डिलीट करने से इसके सभी स्कूल, छात्र, अंक, रिपोर्ट कार्ड, उपस्थिति, फ़ीस रसीदें, कैश बुक, सैलरी, प्रमाण-पत्र, हस्ताक्षर व स्कूल मुहर, रजिस्टर, स्टाफ़ सदस्य और '@$orgCode' कोड हमेशा के लिए मिट जाएंगे।"
                    } else {
                        "Deleting '$orgName' will permanently erase all its schools, students, marks, report cards, attendance, fee receipts, cash book, salary records, certificates, signatures & school seal, registers, staff memberships, and release '@$orgCode' forever."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = FailRed
                )
            }
        }

        // Owner-only guard banner (never block silently)
        if (!isOwner) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = FailRedContainer,
                border = BorderStroke(1.dp, FailRed.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (isHindi) {
                        "केवल संस्थान का मालिक (Owner) ही पूरा संस्थान डिलीट कर सकता है।"
                    } else {
                        "Only the Organisation Owner can delete the whole organisation."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = FailRed,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        // Live step-by-step progress card while deleting (replaces silent/frozen state)
        if (deleteState.isDeleting) {
            val fraction = (deleteState.stepIndex.coerceAtLeast(1).toFloat() /
                deleteState.totalSteps.coerceAtLeast(1).toFloat()).coerceIn(0.05f, 1f)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.solidSubtleSurface,
                border = BorderStroke(1.dp, FailRed.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("delete_org_progress_card")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (isHindi) {
                            "चरण ${deleteState.stepIndex} / ${deleteState.totalSteps} — कृपया ऐप बंद न करें"
                        } else {
                            "Step ${deleteState.stepIndex} of ${deleteState.totalSteps} — Please keep the app open"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = FailRed
                    )
                    LinearProgressIndicator(
                        progress = { fraction },
                        color = FailRed,
                        trackColor = FailRedContainer,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = if (isHindi) {
                            deleteState.stepLabelHi.ifBlank { deleteState.stepLabelEn }
                        } else {
                            deleteState.stepLabelEn
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textPrimary
                    )
                }
            }
        } else {
            // 2-condition ticking checklist
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.solidSubtleSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("delete_org_checklist_card")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (isHindi) {
                            "डिलीट बटन चालू करने के लिए दोनों शर्तें पूरी करें:"
                        } else {
                            "Complete both checks to enable permanent delete:"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )

                    // Condition 1: Backup saved
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (backupExported) PassGreenContainer else AbsentAmberContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (backupExported) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                    contentDescription = if (backupExported) "Backup saved" else "Backup required",
                                    tint = if (backupExported) PassGreen else AbsentAmber,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = if (backupExported) {
                                        if (isHindi) "1. JSON बैकअप सेव हो गया है" else "1. Backup saved (JSON exported)"
                                    } else {
                                        if (isHindi) "1. पहले JSON बैकअप सेव करें (ज़रूरी)" else "1. Save a JSON backup first (Required)"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (backupExported) PassGreen else AbsentAmber
                                )
                            }
                            GlassButton(
                                text = if (backupExported) {
                                    if (isHindi) "बैकअप दोबारा सेव करें" else "Export Backup Again"
                                } else {
                                    if (isHindi) "JSON बैकअप सेव करें" else "Export Backup JSON"
                                },
                                onClick = { exportLauncher.launch(suggestedBackupFileName) },
                                variant = GlassButtonVariant.Secondary,
                                leadingIcon = Icons.Default.Download,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("delete_org_export_backup_button")
                            )
                        }
                    }

                    // Condition 2: Organisation code typed correctly
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (codeMatches) PassGreenContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (codeMatches) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                    contentDescription = if (codeMatches) "Code matches" else "Code pending",
                                    tint = if (codeMatches) PassGreen else colors.textSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = if (codeMatches) {
                                        if (isHindi) "2. संस्थान कोड '$orgCode' सही टाइप किया गया" else "2. Code '$orgCode' typed correctly"
                                    } else {
                                        if (isHindi) "2. पुष्टि के लिए संस्थान कोड '$orgCode' टाइप करें" else "2. Type organisation code '$orgCode' to confirm"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (codeMatches) PassGreen else colors.textPrimary
                                )
                            }
                            GlassTextField(
                                value = typedCode,
                                onValueChange = { typedCode = it },
                                label = if (isHindi) "संस्थान कोड ($orgCode)" else "Organisation code ($orgCode)",
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("delete_org_code_input")
                            )
                        }
                    }
                }
            }
        }

        // Real error card with technical line + Retry button on failure
        if (!deleteState.isDeleting && !deleteState.errorMessage.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = FailRedContainer,
                border = BorderStroke(1.dp, FailRed.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("delete_org_error_card")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = deleteState.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = FailRed
                    )
                    if (!deleteState.technicalErrorLine.isNullOrBlank()) {
                        Text(
                            text = formatTechnicalLineLabel(deleteState.technicalErrorLine, isHindi),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = FailRed.copy(alpha = 0.85f),
                            modifier = Modifier.testTag("delete_org_error_technical_line")
                        )
                    }
                    if (bothConditionsMet) {
                        GlassButton(
                            text = if (isHindi) "फिर से प्रयास करें (Retry)" else "Retry Delete",
                            onClick = { (onRetryDelete ?: onConfirmDelete)(typedCode) },
                            variant = GlassButtonVariant.Secondary,
                            leadingIcon = Icons.Default.Refresh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("delete_org_retry_button")
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun DeleteAccountDialog(
    memberships: List<CloudMembershipEntry>,
    reauthMethod: AuthMethod,
    userEmail: String,
    isDeleting: Boolean,
    errorMessage: String?,
    onConfirmDeleteWithPassword: (password: String, deleteOwnedOrgsConfirmed: Boolean) -> Unit,
    onConfirmDeleteWithGoogle: (deleteOwnedOrgsConfirmed: Boolean) -> Unit,
    onTransferOwnershipClick: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    val domainMemberships = remember(memberships) { memberships.map { it.toDomain() } }
    val ownedOrgs = remember(domainMemberships) { OrgAccessEvaluator.ownedActiveOrganisations(domainMemberships) }
    val isSoleOwner = ownedOrgs.isNotEmpty()

    var deleteWholeOrgConfirmed by remember { mutableStateOf(false) }
    var typedOrgConfirmation by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    val ownerValidationError = remember(domainMemberships, deleteWholeOrgConfirmed, typedOrgConfirmation) {
        if (!isSoleOwner || !deleteWholeOrgConfirmed) null
        else OrgAccessEvaluator.validateOwnerAccountAndOrgDeletion(domainMemberships, typedOrgConfirmation)
    }

    val canSubmitDeletion = if (!isSoleOwner) {
        !isDeleting && (reauthMethod == AuthMethod.GOOGLE || password.isNotBlank())
    } else {
        !isDeleting &&
            deleteWholeOrgConfirmed &&
            ownerValidationError == null &&
            (reauthMethod == AuthMethod.GOOGLE || password.isNotBlank())
    }

    val showDeleteAction = !isSoleOwner || deleteWholeOrgConfirmed
    val confirmLabelText = if (!showDeleteAction) {
        "Close"
    } else if (isDeleting) {
        "Deleting…"
    } else {
        when {
            isSoleOwner && reauthMethod == AuthMethod.GOOGLE -> "Verify Google & Delete Org + Account"
            isSoleOwner -> "Verify & Delete Org + Account"
            reauthMethod == AuthMethod.GOOGLE -> "Verify with Google & Delete"
            else -> "Verify & Delete Account"
        }
    }

    GlassDialog(
        onDismissRequest = { if (!isDeleting) onDismiss() },
        title = "Delete My Account",
        icon = Icons.Default.WarningAmber,
        confirmLabel = confirmLabelText,
        onConfirm = {
            if (!showDeleteAction) {
                onDismiss()
            } else if (reauthMethod == AuthMethod.EMAIL_PASSWORD) {
                onConfirmDeleteWithPassword(password, isSoleOwner && deleteWholeOrgConfirmed)
            } else {
                onConfirmDeleteWithGoogle(isSoleOwner && deleteWholeOrgConfirmed)
            }
        },
        confirmEnabled = if (showDeleteAction) canSubmitDeletion else !isDeleting,
        isDestructiveConfirm = showDeleteAction,
        confirmTestTag = if (showDeleteAction) "confirm_delete_account_button" else "close_delete_account_button",
        dismissLabel = if (showDeleteAction && !isDeleting) "Cancel" else null,
        onDismiss = if (showDeleteAction && !isDeleting) onDismiss else null
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = FailRedContainer,
            border = BorderStroke(1.dp, FailRed.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "What WILL be deleted immediately:",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = FailRed
                )
                Text(
                    text = "• Your Firebase sign-in login (${userEmail.ifBlank { "current user" }}) and user profile\n• All organisation memberships, role permissions, teacher scopes & pending join requests\n• Local offline cache and preferences stored on this phone",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textPrimary
                )
            }
        }

        if (!isSoleOwner) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "What will NOT be deleted (unless an Owner deletes the organisation):",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.primaryAccent
                    )
                    Text(
                        text = "• School records you created (student marks, attendance sheets, fee receipts, certificates, cash book entries & audit logs) remain in the organisation so school work is not broken.\n• Your author name on those historical entries will display as \"${AuthorDisplayHelper.DELETED_USER_LABEL}\".",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textPrimary
                    )
                }
            }
        } else {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = AbsentAmberContainer,
                border = BorderStroke(1.dp, AbsentAmber.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "You are the Owner of: ${ownedOrgs.joinToString(", ") { "${it.orgName} (@${it.orgCode})" }}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Choose one option before deleting your account:",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textPrimary
                    )
                    if (onTransferOwnershipClick != null) {
                        GlassButton(
                            text = "1. Transfer Ownership First (Recommended)",
                            onClick = {
                                onDismiss()
                                onTransferOwnershipClick()
                            },
                            enabled = !isDeleting,
                            variant = GlassButtonVariant.Secondary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("delete_account_transfer_ownership_button")
                        )
                    } else {
                        Text(
                            text = "1. Transfer Ownership (Recommended): Open your organisation → Members → select an active member → Make Owner.",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (deleteWholeOrgConfirmed) FailRedContainer else colors.solidSubtleSurface,
                border = BorderStroke(1.dp, if (deleteWholeOrgConfirmed) FailRed else colors.solidBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable(enabled = !isDeleting) {
                                deleteWholeOrgConfirmed = !deleteWholeOrgConfirmed
                            }
                            .testTag("delete_account_whole_org_checkbox_row")
                    ) {
                        Checkbox(
                            checked = deleteWholeOrgConfirmed,
                            onCheckedChange = { deleteWholeOrgConfirmed = it },
                            enabled = !isDeleting,
                            colors = CheckboxDefaults.colors(checkedColor = FailRed),
                            modifier = Modifier.testTag("delete_account_whole_org_checkbox")
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "2. Delete the whole organisation(s) & all data instead",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (deleteWholeOrgConfirmed) FailRed else colors.textPrimary
                        )
                    }

                    if (deleteWholeOrgConfirmed) {
                        Text(
                            text = "PERMANENT WARNING — EVERYTHING BELOW WILL BE DESTROYED FOREVER:\n• All schools, classes, teachers, timetables & students\n• All marks, co-scholastic grades & attendance sheets\n• All fee structures, receipts, certificates, cash book & salary records\n• All staff memberships & invite codes (Tip: Export a JSON backup in Settings first if needed)",
                            style = MaterialTheme.typography.bodySmall,
                            color = FailRed
                        )
                        val expectedPrompt = if (ownedOrgs.size == 1) {
                            "Type '${ownedOrgs.first().orgCode}' to confirm"
                        } else {
                            "Type DELETE ALL ORGANISATIONS to confirm"
                        }
                        GlassTextField(
                            value = typedOrgConfirmation,
                            onValueChange = { typedOrgConfirmation = it },
                            label = expectedPrompt,
                            singleLine = true,
                            enabled = !isDeleting,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("delete_account_org_confirm_input")
                        )
                    }
                }
            }
        }

        if (showDeleteAction) {
            if (reauthMethod == AuthMethod.EMAIL_PASSWORD) {
                Text(
                    text = "Re-authentication required — enter your password:",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                GlassTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = "Current Password",
                    singleLine = true,
                    enabled = !isDeleting,
                    trailingIcon = {
                        IconButton(
                            onClick = { showPassword = !showPassword },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (showPassword) "Hide password" else "Show password"
                            )
                        }
                    },
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("delete_account_password_input")
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Re-authentication required: Tapping the button below asks you to confirm with your Google account before deletion.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textPrimary,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }

        if (isDeleting) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        if (!errorMessage.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = FailRedContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("delete_account_error")
            ) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = FailRed,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }
    }
}

