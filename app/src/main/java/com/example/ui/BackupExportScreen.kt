package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Share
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.BackupExportScope
import com.example.domain.BackupExportZipResult
import com.example.ui.designsystem.AdaptiveActionItem
import com.example.ui.designsystem.AdaptiveActionRow
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.AppIcons
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassListItem
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.designsystem.SectionHeader
import com.example.ui.theme.AppTheme
import com.example.ui.theme.calmEnterOnce
import com.example.util.PdfExportHelper
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BackupExportScreen(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val hi = uiState.phase10HindiLabels
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val context = LocalContext.current
    val reminder = uiState.backupReminderStatus
    val isOwner = uiState.canIncludeSalaryInBackup

    var selectedScope by remember { mutableStateOf(BackupExportScope.SCHOOL) }
    var isBuilding by remember { mutableStateOf(false) }
    var pendingSaveZip by remember { mutableStateOf<BackupExportZipResult?>(null) }
    var lastGeneratedZip by remember { mutableStateOf<BackupExportZipResult?>(null) }

    val saveZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        val zipRes = pendingSaveZip ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(zipRes.zipBytes)
            }
            viewModel.emitMessage(p10Label(hi, "बैकअप ZIP सुरक्षित सहेजा गया।", "Backup ZIP saved successfully."))
        }.onFailure {
            viewModel.emitMessage(it.message ?: "Could not save backup ZIP.")
        }
    }

    GlassBackdropCanvas(
        modifier = Modifier
            .fillMaxSize()
            .testTag("phase14_backup_export_screen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(
                title = p10Label(hi, "बैकअप और एक्सपोर्ट", "Backup & Export"),
                subtitle = uiState.activeSchool.name,
                onNavigationClick = onBack,
                backTestTag = "phase14_backup_back_btn",
                applyStatusBarInsets = false
            ) {
                BilingualLanguageToggleChip(
                    isHindi = hi,
                    onToggle = { viewModel.toggleHindiLabels() }
                )
            }

            if (!uiState.canUseBackupExport) {
                BoxNoAccessSessionPromotion(
                    message = p10Label(
                        hi,
                        "डेटा बैकअप और एक्सपोर्ट केवल संस्था के स्वामी (Owner) के लिए उपलब्ध है।",
                        "Data Backup & Export is available only to the Owner."
                    )
                )
                return@GlassBackdropCanvas
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = spacing.lg, vertical = spacing.md),
                verticalArrangement = Arrangement.spacedBy(spacing.md)
            ) {
                item(key = "backup_reminder") {
                    GlassCard(
                        intensity = GlassIntensity.Prominent,
                        tintOverride = if (reminder.isOverdue30Days) {
                            colors.negativeAmountContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        },
                        borderOverride = if (reminder.isOverdue30Days) {
                            BorderStroke(1.dp, colors.negativeAmount.copy(alpha = 0.45f))
                        } else null
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudDone,
                                contentDescription = null,
                                tint = if (reminder.isOverdue30Days) colors.negativeAmount else colors.primaryAccent
                            )
                            AdaptiveTitleText(
                                text = p10Label(hi, reminder.headlineHi, reminder.headlineEn),
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Text(
                            text = p10Label(hi, reminder.subtextHi, reminder.subtextEn),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }

                item(key = "backup_personal_data_reminder") {
                    com.example.ui.designsystem.StatusMessageBox(
                        tone = com.example.ui.designsystem.StatusMessageTone.WARNING,
                        message = p10Label(
                            hi,
                            com.example.domain.PrivacyDpdpNotices.EXPORT_PERSONAL_DATA_REMINDER_HI,
                            com.example.domain.PrivacyDpdpNotices.EXPORT_PERSONAL_DATA_REMINDER_EN
                        ),
                        modifier = Modifier.testTag("backup_export_personal_data_reminder")
                    )
                }

                item(key = "backup_scope") {
                    GlassCard(intensity = GlassIntensity.Regular) {
                        AdaptiveTitleText(
                            text = p10Label(hi, "बैकअप का दायरा चुनें", "Choose Backup Scope"),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            BackupExportScope.entries.forEach { scope ->
                                GlassChip(
                                    label = p10Label(hi, scope.labelHi, scope.labelEn),
                                    selected = selectedScope == scope,
                                    onClick = { selectedScope = scope },
                                    modifier = Modifier.testTag("phase14_backup_scope_${scope.wireValue.lowercase(Locale.US)}")
                                )
                            }
                        }

                        Text(
                            text = p10Label(
                                hi,
                                "ZIP फ़ाइल में शामिल Excel-रेडी CSV तालिकाएँ:\n• README.txt, students.csv, guardians.csv, class_structure.csv\n• fee_receipts.csv, fee_dues.csv, attendance_summary.csv, marks.csv\n• teachers.csv, cash_book.csv, certificates_register.csv",
                                "Excel-ready CSV tables included in ZIP:\n• README.txt, students.csv, guardians.csv, class_structure.csv\n• fee_receipts.csv, fee_dues.csv, attendance_summary.csv, marks.csv\n• teachers.csv, cash_book.csv, certificates_register.csv"
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = colors.primaryAccent
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isOwner) {
                                    p10Label(hi, "Owner के रूप में staff_salary.csv भी शामिल होगी।", "Owner export: staff_salary.csv is included.")
                                } else {
                                    p10Label(hi, "एक्सपोर्ट में staff_salary.csv शामिल नहीं होती (केवल Owner)।", "Staff salary CSV is excluded (Owner only).")
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.primaryAccent,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        AdaptiveActionRow(
                            actions = listOf(
                                AdaptiveActionItem(
                                    id = "save_zip",
                                    label = p10Label(hi, "ZIP सहेजें", "Save ZIP"),
                                    icon = Icons.Default.Download,
                                    variant = GlassButtonVariant.Primary,
                                    enabled = !isBuilding,
                                    testTag = "phase14_save_backup_zip_btn",
                                    onClick = {
                                        isBuilding = true
                                        viewModel.buildBackupExportZip(selectedScope) { res ->
                                            isBuilding = false
                                            res.onSuccess { zipRes ->
                                                lastGeneratedZip = zipRes
                                                pendingSaveZip = zipRes
                                                saveZipLauncher.launch(zipRes.fileName)
                                            }.onFailure { err ->
                                                viewModel.emitMessage(err.message ?: "Backup failed.")
                                            }
                                        }
                                    }
                                ),
                                AdaptiveActionItem(
                                    id = "share_zip",
                                    label = p10Label(hi, "ZIP शेयर करें", "Share ZIP"),
                                    icon = Icons.Default.Share,
                                    variant = GlassButtonVariant.Secondary,
                                    enabled = !isBuilding,
                                    testTag = "phase14_share_backup_zip_btn",
                                    onClick = {
                                        isBuilding = true
                                        viewModel.buildBackupExportZip(selectedScope) { res ->
                                            isBuilding = false
                                            res.onSuccess { zipRes ->
                                                lastGeneratedZip = zipRes
                                                val dir = File(context.cacheDir, "reports").apply { mkdirs() }
                                                val file = File(dir, zipRes.fileName)
                                                file.writeBytes(zipRes.zipBytes)
                                                PdfExportHelper.shareFile(context, file, "application/zip", "Share Backup ZIP")
                                            }.onFailure { err ->
                                                viewModel.emitMessage(err.message ?: "Backup failed.")
                                            }
                                        }
                                    }
                                )
                            )
                        )

                        val generated = lastGeneratedZip
                        if (generated != null) {
                            Text(
                                text = "${generated.fileName} (${generated.includedFiles.size} files, ${generated.studentCount} students, ${generated.receiptCount} receipts)",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.primaryAccent
                            )
                        }
                    }
                }

                if (uiState.backupExportLogs.isNotEmpty()) {
                    item(key = "recent_header") {
                        SectionHeader(
                            title = p10Label(hi, "पिछले बैकअप", "Recent Manual Backups"),
                            leadingIcon = AppIcons.Backup
                        )
                    }
                    itemsIndexed(uiState.backupExportLogs.take(8), key = { _, log -> log.id }) { index, log ->
                        val dt = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US).format(Date(log.exportedAtMs))
                        val actorLabel = com.example.domain.AuthorDisplayHelper.resolveAuthorName(
                            authorUid = log.actorUid,
                            storedName = log.actorName,
                            deletedUserUids = uiState.deletedUserUids
                        )
                        GlassListItem(
                            headline = log.fileName,
                            supportingText = "${log.scope.labelEn} • ${log.studentCount} students • ${log.receiptCount} receipts" +
                                (if (log.includedSalaryCsv) " • incl. Salary" else "") +
                                "\n$dt • $actorLabel (${log.actorRole})",
                            leadingIcon = AppIcons.Backup,
                            modifier = Modifier.calmEnterOnce(index)
                        )
                    }
                }
            }
        }
    }
}
