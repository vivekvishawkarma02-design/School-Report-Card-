package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.FamilyRestroom
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.StudentEntity
import com.example.data.cloud.ParentSyncProgress
import com.example.domain.ChildParentLinkState
import com.example.domain.ChildSummaryContract
import com.example.domain.ParentBridgeAccessPolicy
import com.example.domain.ParentLinkCardState
import com.example.domain.ParentLinkCardStateResolver
import com.example.domain.ParentLinkCodeEngine
import com.example.domain.ParentLinkCodeRecord
import com.example.domain.ParentLinkRecoveryAction
import com.example.domain.StudentLifecycle
import com.example.domain.WhatsAppMessageType
import com.example.ui.designsystem.AppDateFormatter
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.LogoLoadingCard
import com.example.ui.designsystem.LogoLoadingInline
import com.example.ui.designsystem.SchoolIdentityLabels
import com.example.ui.designsystem.SectionHeader
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.feedback.LocalFeedbackController
import kotlinx.coroutines.flow.MutableStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// =============================================================================
// 1. STUDENT PROFILE OVERVIEW: "PARENT APP" LINKING CARD
// =============================================================================

@Composable
fun StudentProfileParentAppCard(
    student: StudentEntity,
    stuDocKey: String,
    schoolDocId: String,
    uiState: SchoolUiState,
    viewModel: SchoolViewModel?,
    whatsAppController: WhatsAppShareController?,
    isHindi: Boolean,
    modifier: Modifier = Modifier
) {
    val fallbackStatesFlow = remember { MutableStateFlow<Map<String, ChildParentLinkState>>(emptyMap()) }
    val fallbackLoadingFlow = remember { MutableStateFlow<Set<String>>(emptySet()) }
    val linkStates by (viewModel?.childLinkStates ?: fallbackStatesFlow).collectAsStateWithLifecycle()
    val loadingKeys by (viewModel?.childLinkLoadingKeys ?: fallbackLoadingFlow).collectAsStateWithLifecycle()

    val isStudentActive = remember(student, stuDocKey, schoolDocId, uiState.schoolCertificates) {
        StudentLifecycle.isActive(
            student = student,
            studentDocId = stuDocKey,
            certificates = uiState.schoolCertificates,
            schoolDocId = schoolDocId
        )
    }
    val canGenerateCode = remember(uiState.accessProfile, schoolDocId) {
        ParentBridgeAccessPolicy.canGenerateOrRevokeLinkCode(uiState.accessProfile, schoolDocId)
    }
    val canWriteSummary = remember(uiState.accessProfile, schoolDocId) {
        ParentBridgeAccessPolicy.canWriteChildSummary(uiState.accessProfile, schoolDocId)
    }
    val canRemoveGuardian = remember(uiState.accessProfile, schoolDocId) {
        ParentBridgeAccessPolicy.canRemoveGuardian(uiState.accessProfile, schoolDocId)
    }
    val isOwnerOrAdmin = remember(uiState.accessProfile) {
        ParentBridgeAccessPolicy.isOwnerOrAdmin(uiState.accessProfile)
    }
    val schoolDisplayName = remember(student.schoolId, uiState.schools, uiState.activeSchool, isHindi) {
        SchoolIdentityLabels.schoolDisplayName(
            school = uiState.schoolById(student.schoolId) ?: uiState.activeSchool,
            isHindi = isHindi
        )
    }
    val context = LocalContext.current
    val feedback = LocalFeedbackController.current
    var showSelfTestDialog by remember { mutableStateOf(false) }

    LaunchedEffect(stuDocKey, viewModel) {
        if (stuDocKey.isNotBlank() && viewModel != null) {
            viewModel.loadChildParentLinkState(stuDocKey, userInitiated = false)
        }
    }

    val linkState = linkStates[stuDocKey] ?: ChildParentLinkState(childKey = stuDocKey)
    val isLoading = stuDocKey in loadingKeys

    StudentProfileParentAppCardContent(
        studentName = student.name,
        classSectionLabel = "${student.className}-${student.section.uppercase(Locale.US).ifBlank { "A" }}",
        schoolDisplayName = schoolDisplayName,
        isStudentActive = isStudentActive,
        linkState = linkState,
        isLoading = isLoading,
        canGenerateCode = canGenerateCode,
        canWriteSummary = canWriteSummary,
        canRemoveGuardian = canRemoveGuardian,
        isOwnerOrAdmin = isOwnerOrAdmin,
        isHindi = isHindi,
        onRefresh = {
            if (stuDocKey.isNotBlank()) {
                viewModel?.loadChildParentLinkState(stuDocKey, userInitiated = true)
            }
        },
        onCreateSummaryNow = {
            viewModel?.bootstrapSingleStudentSummaryNow(student = student)
        },
        onCreateLinkCode = {
            viewModel?.generateParentLinkCodeForStudent(student = student)
        },
        onOpenSelfTest = if (isOwnerOrAdmin) {
            { showSelfTestDialog = true }
        } else null,
        onCopyCode = { token ->
            copyTextToClipboard(context, label = "Parent link code", text = token)
            feedback.showSuccess(
                if (isHindi) "पूरा लिंक कोड कॉपी हो गया।"
                else "Full link code copied."
            )
        },
        onShareCodeWhatsApp = { rec ->
            val shareText = ParentLinkCodeEngine.buildShareMessage(
                schoolDisplayName = schoolDisplayName,
                childName = student.name,
                classSection = "${student.className}-${student.section.uppercase(Locale.US).ifBlank { "A" }}",
                code = rec.code,
                expiryDisplayDate = formatEpochDateLabel(rec.expiresAtMs, isHindi),
                isHindi = isHindi,
                orgId = rec.orgId
            )
            if (whatsAppController != null) {
                whatsAppController.share(
                    WhatsAppShareRequest(
                        schoolDocId = schoolDocId,
                        studentDocId = stuDocKey,
                        studentName = student.name,
                        className = student.className,
                        section = student.section,
                        guardianName = student.fatherName.ifBlank { student.motherName },
                        rawMobile = student.mobile,
                        messageType = WhatsAppMessageType.GENERAL_ANNOUNCEMENT,
                        contextDetail = "parent_link_${rec.code}",
                        initialMessage = shareText,
                        allowDirectShareWithoutPhone = true,
                        promptSentConfirmation = false
                    )
                )
            } else {
                copyTextToClipboard(context, label = "Parent link message", text = shareText)
                feedback.showSuccess(
                    if (isHindi) "संदेश कॉपी हो गया।" else "Invite message copied."
                )
            }
        },
        onRevokeCode = { rec ->
            viewModel?.revokeParentLinkCode(childKey = stuDocKey, schoolDocId = schoolDocId, code = rec.code)
        },
        onRemoveGuardian = { uid ->
            viewModel?.removeLinkedGuardian(
                childKey = stuDocKey,
                guardianUid = uid,
                schoolDocId = schoolDocId
            )
        },
        modifier = modifier
    )

    if (showSelfTestDialog) {
        ParentLinkSelfTestDialog(
            uiState = uiState,
            viewModel = viewModel,
            initialStudent = student,
            onDismiss = { showSelfTestDialog = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudentProfileParentAppCardContent(
    studentName: String,
    classSectionLabel: String,
    schoolDisplayName: String,
    isStudentActive: Boolean,
    linkState: ChildParentLinkState,
    isLoading: Boolean,
    canGenerateCode: Boolean,
    canRemoveGuardian: Boolean,
    isHindi: Boolean,
    onRefresh: () -> Unit,
    onCreateLinkCode: () -> Unit,
    onCopyCode: (String) -> Unit,
    onShareCodeWhatsApp: (ParentLinkCodeRecord) -> Unit,
    onRevokeCode: (ParentLinkCodeRecord) -> Unit,
    onRemoveGuardian: (String) -> Unit,
    modifier: Modifier = Modifier,
    canWriteSummary: Boolean = canGenerateCode,
    isOwnerOrAdmin: Boolean = canRemoveGuardian,
    onCreateSummaryNow: () -> Unit = onCreateLinkCode,
    onOpenSelfTest: (() -> Unit)? = null
) {
    var pendingRemoveGuardianUid by remember { mutableStateOf<String?>(null) }
    var pendingRevokeCode by remember { mutableStateOf<ParentLinkCodeRecord?>(null) }

    val cardState = remember(linkState, isStudentActive) {
        ParentLinkCardStateResolver.resolve(
            linkState = linkState,
            isStudentActive = isStudentActive
        )
    }
    val lastSyncedLabel = remember(linkState.updatedAtMs, isHindi) {
        ParentLinkCardStateResolver.formatLastSyncedLabel(
            updatedAtMs = linkState.updatedAtMs,
            isHindi = isHindi
        )
    }

    if (pendingRemoveGuardianUid != null) {
        val targetUid = pendingRemoveGuardianUid!!
        GlassDialog(
            onDismissRequest = { pendingRemoveGuardianUid = null },
            title = if (isHindi) "अभिभावक एक्सेस हटाएं?" else "Remove guardian access?",
            subtitle = if (isHindi) {
                "$studentName के लिए इस अभिभावक का Parent ऐप एक्सेस तुरंत बंद हो जाएगा।"
            } else {
                "This guardian will immediately lose Parent app access for $studentName."
            },
            confirmLabel = if (isHindi) "हाँ, हटाएं" else "Remove",
            onConfirm = {
                pendingRemoveGuardianUid = null
                onRemoveGuardian(targetUid)
            },
            dismissLabel = if (isHindi) "रद्द करें" else "Cancel",
            isDestructiveConfirm = true,
            confirmTestTag = "parent_remove_guardian_confirm_btn",
            dismissTestTag = "parent_remove_guardian_cancel_btn"
        ) {
            Text(
                text = if (isHindi) {
                    "अभिभावक आईडी: ${maskUid(targetUid)} (फिर जोड़ने के लिए नया लिंक कोड बनाना होगा।)"
                } else {
                    "Guardian ID: ${maskUid(targetUid)} (A new link code will be needed to re-link.)"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (pendingRevokeCode != null) {
        val targetCode = pendingRevokeCode!!
        GlassDialog(
            onDismissRequest = { pendingRevokeCode = null },
            title = if (isHindi) "लिंक कोड रद्द करें?" else "Revoke link code?",
            subtitle = if (isHindi) {
                "कोड ${targetCode.code} तुरंत निष्क्रिय हो जाएगा और किसी नए फ़ोन पर काम नहीं करेगा।"
            } else {
                "Code ${targetCode.code} will stop working immediately for new parent links."
            },
            confirmLabel = if (isHindi) "कोड रद्द करें" else "Revoke code",
            onConfirm = {
                pendingRevokeCode = null
                onRevokeCode(targetCode)
            },
            dismissLabel = if (isHindi) "वापस" else "Back",
            isDestructiveConfirm = true,
            confirmTestTag = "parent_revoke_code_confirm_btn",
            dismissTestTag = "parent_revoke_code_cancel_btn"
        )
    }

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("profile_overview_parent_app_card"),
        intensity = GlassIntensity.Subtle
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.FamilyRestroom,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = if (isHindi) "अभिभावक ऐप (Parent app)" else "Parent app",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "$schoolDisplayName • $classSectionLabel",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                GlassButton(
                    text = if (isHindi) "ताज़ा करें" else "Refresh",
                    onClick = onRefresh,
                    leadingIcon = Icons.Default.Refresh,
                    variant = GlassButtonVariant.Text,
                    enabled = !isLoading,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("parent_app_refresh_btn")
                )
            }

            // Visible "Last synced: ..." line from updatedAtMs
            Text(
                text = lastSyncedLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("parent_app_last_synced_text")
            )

            // Loading / Determinate 2-step bootstrap indicator
            if (isLoading) {
                val bootstrapStep = linkState.bootstrapStep
                val loadingText = bootstrapStep?.label(isHindi)
                    ?: if (isHindi) "अभिभावक स्थिति लोड हो रही है…" else "Checking Parent app status…"
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.testTag("parent_app_loading_inline")
                ) {
                    LogoLoadingInline(isHindi = isHindi)
                    Text(
                        text = loadingText,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (bootstrapStep != null) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (bootstrapStep != null) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.testTag("parent_app_bootstrap_step_text")
                    )
                }
            }

            // Inline error banner with specific operation + exception code + recovery action
            val lastError = linkState.lastError
            if (lastError != null) {
                StatusMessageBox(
                    tone = StatusMessageTone.DANGER,
                    title = if (isHindi) {
                        "${lastError.operation.titleHi} विफल (${lastError.firestoreCodeName})"
                    } else {
                        "${lastError.operation.titleEn} failed (${lastError.firestoreCodeName})"
                    },
                    message = lastError.message(isHindi),
                    icon = Icons.Default.ErrorOutline,
                    modifier = Modifier.testTag("parent_app_error_box")
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        if (lastError.recoveryAction == ParentLinkRecoveryAction.CREATE_SUMMARY_NOW && canWriteSummary) {
                            GlassButton(
                                text = if (isHindi) "अभी सारांश बनाएँ" else "Create summary now",
                                onClick = onCreateSummaryNow,
                                leadingIcon = Icons.Default.CloudSync,
                                variant = GlassButtonVariant.Primary,
                                enabled = !isLoading,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("parent_error_create_summary_btn")
                            )
                        }
                        if (isOwnerOrAdmin && onOpenSelfTest != null) {
                            GlassButton(
                                text = if (isHindi) "अभिभावक-लिंक जाँच चलाएँ" else "Run Parent link check",
                                onClick = onOpenSelfTest,
                                leadingIcon = Icons.Default.FactCheck,
                                variant = GlassButtonVariant.Secondary,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("parent_error_open_self_test_btn")
                            )
                        }
                    }
                }
            }

            // 5-state machine status badges
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val primaryStateLabel = when (cardState) {
                    ParentLinkCardState.NO_SUMMARY_YET ->
                        if (isHindi) "अभी सारांश नहीं बना" else "No summary yet"
                    ParentLinkCardState.SUMMARY_READY_NOT_LINKED ->
                        if (isHindi) "सारांश तैयार • जुड़ा नहीं है" else "Summary ready, not linked"
                    ParentLinkCardState.GUARDIANS_LINKED ->
                        if (isHindi) {
                            "${linkState.linkedCount}/${ChildSummaryContract.MAX_GUARDIANS_PER_CHILD} अभिभावक जुड़े"
                        } else {
                            "${linkState.linkedCount}/${ChildSummaryContract.MAX_GUARDIANS_PER_CHILD} guardian(s) linked"
                        }
                    ParentLinkCardState.CODE_ACTIVE -> {
                        val firstCode = linkState.activeCodes.firstOrNull()
                        val expiryText = firstCode?.let { formatEpochDateLabel(it.expiresAtMs, isHindi) }.orEmpty()
                        if (isHindi) {
                            "कोड सक्रिय (समाप्ति: $expiryText)"
                        } else {
                            "Code active (expires $expiryText)"
                        }
                    }
                    ParentLinkCardState.LEFT_READ_ONLY -> {
                        if (linkState.readOnlyUntilMs > 0L) {
                            val untilText = formatEpochDateLabel(linkState.readOnlyUntilMs, isHindi)
                            if (isHindi) {
                                "विद्यालय छोड़ा (रीड-ओनली: $untilText तक)"
                            } else {
                                "Left (read-only until $untilText)"
                            }
                        } else {
                            if (isHindi) "छोड़ चुके • 30 दिन रीड-ओनली" else "Left • 30-day read-only"
                        }
                    }
                }

                GlassChip(
                    label = primaryStateLabel,
                    selected = cardState == ParentLinkCardState.GUARDIANS_LINKED ||
                        cardState == ParentLinkCardState.CODE_ACTIVE,
                    onClick = {},
                    modifier = Modifier.testTag("parent_app_status_chip")
                )

                // If both a code is active AND guardians are linked, also show the linked guardian count badge
                if (cardState == ParentLinkCardState.CODE_ACTIVE && linkState.linkedCount > 0) {
                    GlassChip(
                        label = if (isHindi) {
                            "${linkState.linkedCount}/${ChildSummaryContract.MAX_GUARDIANS_PER_CHILD} अभिभावक जुड़े"
                        } else {
                            "${linkState.linkedCount}/${ChildSummaryContract.MAX_GUARDIANS_PER_CHILD} guardian(s) linked"
                        },
                        selected = true,
                        onClick = {},
                        modifier = Modifier.testTag("parent_app_linked_count_chip")
                    )
                }

                if (!isStudentActive && linkState.readOnlyUntilMs > 0L) {
                    GlassChip(
                        label = if (isHindi) {
                            "रीड-ओनली अंतिम तिथि: ${formatEpochDateLabel(linkState.readOnlyUntilMs, true)}"
                        } else {
                            "Read-only until ${formatEpochDateLabel(linkState.readOnlyUntilMs, false)}"
                        },
                        selected = false,
                        onClick = {},
                        modifier = Modifier.testTag("parent_app_readonly_until_chip")
                    )
                }
            }

            Text(
                text = if (isHindi) {
                    "अभिभावक ऐप में केवल उपस्थिति, फीस सारांश, परिणाम, सूचना और डायरी दिखती है। कोई फ़ोन नंबर, आधार या आंतरिक टिप्पणी साझा नहीं होती।"
                } else {
                    "Parent app receives only attendance, fees summary, results, notices, and diary. No phone numbers, Aadhaar, or internal remarks are shared."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Active link codes
            if (linkState.activeCodes.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = if (isHindi) "सक्रिय लिंक कोड" else "Active link codes",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                linkState.activeCodes.forEach { rec ->
                    val fullToken = remember(rec.orgId, rec.code) { rec.linkToken }
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("parent_active_code_row_${rec.code}"),
                        shape = RoundedCornerShape(com.example.ui.design.DesignTokens.Radius.button),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = rec.code,
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("parent_link_code_text_${rec.code}")
                                )
                                Text(
                                    text = fullToken,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = FontFamily.Monospace
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("parent_link_token_text_${rec.code}")
                                )
                                Text(
                                    text = if (isHindi) {
                                        "वैध: ${formatEpochDateLabel(rec.expiresAtMs, true)} • उपयोग शेष: ${rec.usesLeft}"
                                    } else {
                                        "Valid till ${formatEpochDateLabel(rec.expiresAtMs, false)} • Uses left: ${rec.usesLeft}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                GlassButton(
                                    text = if (isHindi) "पूरा कोड कॉपी करें" else "Copy full code",
                                    onClick = { onCopyCode(fullToken) },
                                    leadingIcon = Icons.Default.ContentCopy,
                                    variant = GlassButtonVariant.Secondary,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("parent_copy_code_btn_${rec.code}")
                                )
                                GlassButton(
                                    text = if (isHindi) "WhatsApp भेजें" else "Share on WhatsApp",
                                    onClick = { onShareCodeWhatsApp(rec) },
                                    leadingIcon = Icons.Default.Share,
                                    variant = GlassButtonVariant.Primary,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("parent_share_whatsapp_btn_${rec.code}")
                                )
                                if (canGenerateCode) {
                                    GlassButton(
                                        text = if (isHindi) "रद्द करें" else "Revoke",
                                        onClick = { pendingRevokeCode = rec },
                                        leadingIcon = Icons.Default.Block,
                                        variant = GlassButtonVariant.Secondary,
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("parent_revoke_code_btn_${rec.code}")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Create new link code CTA (ACTIVE students only, under 4 guardian cap)
            if ((canGenerateCode || canWriteSummary) && isStudentActive) {
                val limitReached = !linkState.canAddMoreGuardians
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (canGenerateCode) {
                        GlassButton(
                            text = if (isHindi) "नया लिंक कोड बनाएं" else "Create link code",
                            onClick = onCreateLinkCode,
                            leadingIcon = Icons.Default.Key,
                            variant = GlassButtonVariant.Primary,
                            enabled = !isLoading && !limitReached,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("parent_create_code_btn")
                        )
                    }
                    if (cardState == ParentLinkCardState.NO_SUMMARY_YET && canWriteSummary) {
                        GlassButton(
                            text = if (isHindi) "अभी सारांश बनाएँ" else "Create summary now",
                            onClick = onCreateSummaryNow,
                            leadingIcon = Icons.Default.CloudSync,
                            variant = GlassButtonVariant.Secondary,
                            enabled = !isLoading,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("parent_create_summary_now_btn")
                        )
                    }
                }
                if (limitReached && canGenerateCode) {
                    Text(
                        text = if (isHindi) {
                            "अधिकतम ${ChildSummaryContract.MAX_GUARDIANS_PER_CHILD} अभिभावक पहले से जुड़े हैं। नया जोड़ने से पहले किसी एक को हटाएं।"
                        } else {
                            "Maximum ${ChildSummaryContract.MAX_GUARDIANS_PER_CHILD} guardians are already linked. Remove one before creating a new code."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Linked guardians list + Owner/Admin remove
            if (linkState.guardianUids.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = if (isHindi) "जुड़े हुए अभिभावक खाते" else "Linked guardian accounts",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                linkState.guardianUids.forEachIndexed { idx, uid ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp)
                            .testTag("parent_linked_guardian_row_$idx"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isHindi) "अभिभावक #${idx + 1}" else "Guardian #${idx + 1}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = maskUid(uid),
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (canRemoveGuardian) {
                            GlassButton(
                                text = if (isHindi) "हटाएं" else "Remove",
                                onClick = { pendingRemoveGuardianUid = uid },
                                leadingIcon = Icons.Default.PersonRemove,
                                variant = GlassButtonVariant.Secondary,
                                enabled = !isLoading,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("parent_remove_guardian_btn_$idx")
                            )
                        }
                    }
                }
            }
        }
    }
}

// =============================================================================
// 2. SETTINGS (DATA & BACKUP): OWNER/ADMIN "SYNC PARENT DATA" CARD
// =============================================================================

@Composable
fun SettingsParentDataSyncCard(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel?,
    isHindi: Boolean,
    modifier: Modifier = Modifier,
    onOpenParentLinkCheck: (() -> Unit)? = null
) {
    if (!ParentBridgeAccessPolicy.canRunManualParentSync(uiState.accessProfile)) return
    val fallbackProgress = remember { MutableStateFlow(ParentSyncProgress()) }
    val syncProgress by (viewModel?.parentSyncProgress ?: fallbackProgress).collectAsStateWithLifecycle()

    SettingsParentDataSyncCardContent(
        syncProgress = syncProgress,
        isHindi = isHindi,
        onStartSync = { resume -> viewModel?.startManualParentDataSync(resumeFromLastIndex = resume) },
        onCancelSync = { viewModel?.cancelManualParentDataSync() },
        onOpenParentLinkCheck = onOpenParentLinkCheck,
        modifier = modifier
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsParentDataSyncCardContent(
    syncProgress: ParentSyncProgress,
    isHindi: Boolean,
    onStartSync: (resume: Boolean) -> Unit,
    onCancelSync: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenParentLinkCheck: (() -> Unit)? = null
) {
    SectionHeader(
        title = if (isHindi) "अभिभावक ऐप डेटा ब्रिज" else "Parent App Data Bridge",
        subtitle = if (isHindi) {
            "केवल Owner/Admin के लिए: सभी सक्रिय छात्रों का अभिभावक सारांश सुरक्षित रूप से सिंक करें।"
        } else {
            "Owner / Admin tool: safely publish parent summaries for all active students."
        }
    )

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings_parent_data_sync_card"),
        intensity = GlassIntensity.Subtle
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.CloudSync,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = if (isHindi) "अभिभावक डेटा सिंक करें" else "Sync parent data",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Text(
                text = if (isHindi) {
                    "यह टूल केवल बदले हुए छात्रों के सारांश लिखता है (अपरिवर्तित छात्र स्किप होते हैं) और आप कभी भी रोककर वहीं से जारी रख सकते हैं।"
                } else {
                    "Publishes only changed child summaries in safe batches (unchanged records are skipped). You can cancel and resume anytime."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (syncProgress.isRunning) {
                LogoLoadingCard(
                    message = if (isHindi) {
                        "अभिभावक डेटा सिंक हो रहा है…"
                    } else {
                        "Syncing parent data…"
                    },
                    isHindi = isHindi,
                    progress = if (syncProgress.total > 0) syncProgress.fraction else null,
                    progressLabel = if (syncProgress.total > 0) {
                        "${syncProgress.processed} / ${syncProgress.total}"
                    } else {
                        null
                    },
                    cancelLabel = if (isHindi) "रोकें (Cancel)" else "Cancel",
                    onCancel = onCancelSync,
                    modifier = Modifier.testTag("settings_parent_sync_progress_card")
                )
            } else {
                if (syncProgress.isCompleted || syncProgress.isCancelled || syncProgress.written > 0 || syncProgress.skippedUnchanged > 0) {
                    Surface(
                        shape = RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.md),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val summaryText = when {
                                syncProgress.isCancelled -> if (isHindi) {
                                    "सिंक रुका (${syncProgress.processed}/${syncProgress.total}): ${syncProgress.written} अपडेट, ${syncProgress.skippedUnchanged} अपरिवर्तित।"
                                } else {
                                    "Sync paused (${syncProgress.processed}/${syncProgress.total}): ${syncProgress.written} written, ${syncProgress.skippedUnchanged} unchanged."
                                }
                                syncProgress.failed > 0 -> if (isHindi) {
                                    "सिंक पूरा: ${syncProgress.written} अपडेट, ${syncProgress.skippedUnchanged} अपरिवर्तित, ${syncProgress.failed} लंबित।"
                                } else {
                                    "Sync finished: ${syncProgress.written} written, ${syncProgress.skippedUnchanged} unchanged, ${syncProgress.failed} failed."
                                }
                                else -> if (isHindi) {
                                    "अंतिम सिंक: ${syncProgress.written} अपडेट, ${syncProgress.skippedUnchanged} अपरिवर्तित।"
                                } else {
                                    "Last sync: ${syncProgress.written} written, ${syncProgress.skippedUnchanged} unchanged."
                                }
                            }
                            Text(
                                text = summaryText,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.testTag("settings_parent_sync_status_text")
                            )
                        }
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (syncProgress.canResume) {
                        GlassButton(
                            text = if (isHindi) {
                                "जारी रखें (${syncProgress.processed}/${syncProgress.total})"
                            } else {
                                "Resume (${syncProgress.processed}/${syncProgress.total})"
                            },
                            onClick = { onStartSync(true) },
                            leadingIcon = Icons.Default.PlayArrow,
                            variant = GlassButtonVariant.Primary,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("settings_parent_sync_resume_btn")
                        )
                    }
                    GlassButton(
                        text = if (syncProgress.canResume) {
                            if (isHindi) "नए सिरे से सिंक करें" else "Restart sync"
                        } else {
                            if (isHindi) "अभिभावक डेटा सिंक करें" else "Sync parent data"
                        },
                        onClick = { onStartSync(false) },
                        leadingIcon = Icons.Default.CloudSync,
                        variant = if (syncProgress.canResume) GlassButtonVariant.Secondary else GlassButtonVariant.Primary,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("settings_parent_sync_start_btn")
                    )
                    if (onOpenParentLinkCheck != null) {
                        GlassButton(
                            text = if (isHindi) "अभिभावक-लिंक जाँच" else "Parent link check",
                            onClick = onOpenParentLinkCheck,
                            leadingIcon = Icons.Default.FactCheck,
                            variant = GlassButtonVariant.Secondary,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("settings_parent_sync_open_check_btn")
                        )
                    }
                }
            }
        }
    }
}

private fun copyTextToClipboard(context: Context, label: String, text: String) {
    runCatching {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
    }
}

private fun formatEpochDateLabel(epochMs: Long, isHindi: Boolean): String {
    if (epochMs <= 0L) return "—"
    val iso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(epochMs))
    return AppDateFormatter.formatDisplayDate(iso, isHindi).ifBlank { iso }
}

private fun maskUid(uid: String): String {
    val clean = uid.trim()
    if (clean.length <= 8) return clean
    return "${clean.take(4)}…${clean.takeLast(4)}"
}
