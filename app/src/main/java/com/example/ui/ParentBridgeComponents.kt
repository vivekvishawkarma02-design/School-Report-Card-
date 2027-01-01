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
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import com.example.domain.i18n.suiteUiStr
import com.example.domain.i18n.suiteUiFmt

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
            copyTextToClipboard(context, label = suiteUiStr(isHindi, "अभिभावक लिंक कोड", "Parent link code"), text = token)
            feedback.showSuccess(
                suiteUiStr(isHindi, "पूरा लिंक कोड कॉपी हो गया।", "Full link code copied.")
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
                copyTextToClipboard(context, label = suiteUiStr(isHindi, "अभिभावक लिंक संदेश", "Parent link message"), text = shareText)
                feedback.showSuccess(
                    suiteUiStr(isHindi, "संदेश कॉपी हो गया।", "Invite message copied.")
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

    val targetUid = pendingRemoveGuardianUid
    if (targetUid != null) {
        GlassDialog(
            onDismissRequest = { pendingRemoveGuardianUid = null },
            title = suiteUiStr(isHindi, "अभिभावक एक्सेस हटाएं?", "Remove guardian access?"),
            subtitle = suiteUiFmt(isHindi, "{0} के लिए इस अभिभावक का Parent ऐप एक्सेस तुरंत बंद हो जाएगा।", "This guardian will immediately lose Parent app access for {0}.", studentName),
            confirmLabel = suiteUiStr(isHindi, "हाँ, हटाएं", "Remove"),
            onConfirm = {
                onRemoveGuardian(targetUid)
                pendingRemoveGuardianUid = null
            },
            dismissLabel = suiteUiStr(isHindi, "रद्द करें", "Cancel"),
            isDestructiveConfirm = true,
            confirmTestTag = "parent_remove_guardian_confirm_btn",
            dismissTestTag = "parent_remove_guardian_cancel_btn"
        ) {
            Text(
                text = suiteUiFmt(isHindi, "अभिभावक आईडी: {0} (फिर जोड़ने के लिए नया लिंक कोड बनाना होगा।)", "Guardian ID: {0} (A new link code will be needed to re-link.)", maskUid(targetUid)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    val targetCode = pendingRevokeCode
    if (targetCode != null) {
        GlassDialog(
            onDismissRequest = { pendingRevokeCode = null },
            title = suiteUiStr(isHindi, "लिंक कोड रद्द करें?", "Revoke link code?"),
            subtitle = suiteUiFmt(isHindi, "कोड {0} तुरंत निष्क्रिय हो जाएगा और किसी नए फ़ोन पर काम नहीं करेगा।", "Code {0} will stop working immediately for new parent links.", targetCode.code),
            confirmLabel = suiteUiStr(isHindi, "कोड रद्द करें", "Revoke code"),
            onConfirm = {
                onRevokeCode(targetCode)
                pendingRevokeCode = null
            },
            dismissLabel = suiteUiStr(isHindi, "वापस", "Back"),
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
                            text = suiteUiStr(isHindi, "अभिभावक ऐप", "Parent app"),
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
                    text = suiteUiStr(isHindi, "ताज़ा करें", "Refresh"),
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
                    ?: suiteUiStr(isHindi, "अभिभावक स्थिति लोड हो रही है…", "Checking Parent app status…")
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
                    title = suiteUiFmt(
                        isHindi,
                        "{0} विफल ({1})",
                        "{0} failed ({1})",
                        suiteUiStr(isHindi, lastError.operation.titleHi, lastError.operation.titleEn),
                        lastError.firestoreCodeName
                    ),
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
                                text = suiteUiStr(isHindi, "अभी सारांश बनाएँ", "Create summary now"),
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
                                text = suiteUiStr(isHindi, "अभिभावक-लिंक जाँच चलाएँ", "Run Parent link check"),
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
                        suiteUiStr(isHindi, "अभी सारांश नहीं बना", "No summary yet")
                    ParentLinkCardState.SUMMARY_READY_NOT_LINKED ->
                        suiteUiStr(isHindi, "सारांश तैयार • जुड़ा नहीं है", "Summary ready, not linked")
                    ParentLinkCardState.GUARDIANS_LINKED ->
                        suiteUiFmt(isHindi, "{0}/{1} अभिभावक जुड़े", "{0}/{1} guardian(s) linked", linkState.linkedCount, ChildSummaryContract.MAX_GUARDIANS_PER_CHILD)
                    ParentLinkCardState.CODE_ACTIVE -> {
                        val firstCode = linkState.activeCodes.firstOrNull()
                        val expiryText = firstCode?.let { formatEpochDateLabel(it.expiresAtMs, isHindi) }.orEmpty()
                        suiteUiFmt(isHindi, "कोड सक्रिय (समाप्ति: {0})", "Code active (expires {0})", expiryText)
                    }
                    ParentLinkCardState.LEFT_READ_ONLY -> {
                        if (linkState.readOnlyUntilMs > 0L) {
                            val untilText = formatEpochDateLabel(linkState.readOnlyUntilMs, isHindi)
                            suiteUiFmt(isHindi, "विद्यालय छोड़ा (रीड-ओनली: {0} तक)", "Left (read-only until {0})", untilText)
                        } else {
                            suiteUiStr(isHindi, "छोड़ चुके • 30 दिन रीड-ओनली", "Left • 30-day read-only")
                        }
                    }
                }

                com.example.ui.designsystem.StatusChip(
                    text = primaryStateLabel,
                    tone = when (cardState) {
                        ParentLinkCardState.GUARDIANS_LINKED -> StatusMessageTone.SUCCESS
                        ParentLinkCardState.CODE_ACTIVE -> StatusMessageTone.INFO
                        else -> StatusMessageTone.NEUTRAL
                    },
                    modifier = Modifier.testTag("parent_app_status_chip")
                )

                // If both a code is active AND guardians are linked, also show the linked guardian count badge
                if (cardState == ParentLinkCardState.CODE_ACTIVE && linkState.linkedCount > 0) {
                    com.example.ui.designsystem.StatusChip(
                        text = suiteUiFmt(isHindi, "{0}/{1} अभिभावक जुड़े", "{0}/{1} guardian(s) linked", linkState.linkedCount, ChildSummaryContract.MAX_GUARDIANS_PER_CHILD),
                        tone = StatusMessageTone.SUCCESS,
                        modifier = Modifier.testTag("parent_app_linked_count_chip")
                    )
                }

                if (!isStudentActive && linkState.readOnlyUntilMs > 0L) {
                    com.example.ui.designsystem.StatusChip(
                        text = suiteUiFmt(
                            isHindi,
                            "रीड-ओनली अंतिम तिथि: {0}",
                            "Read-only until {0}",
                            formatEpochDateLabel(linkState.readOnlyUntilMs, isHindi)
                        ),
                        tone = StatusMessageTone.WARNING,
                        modifier = Modifier.testTag("parent_app_readonly_until_chip")
                    )
                }
            }

            Text(
                text = suiteUiStr(isHindi, "अभिभावक ऐप में केवल उपस्थिति, फीस सारांश, परिणाम, सूचना और डायरी दिखती है। कोई फ़ोन नंबर, आधार या आंतरिक टिप्पणी साझा नहीं होती।", "Parent app receives only attendance, fees summary, results, notices, and diary. No phone numbers, Aadhaar, or internal remarks are shared."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Active link codes
            if (linkState.activeCodes.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = suiteUiStr(isHindi, "सक्रिय लिंक कोड", "Active link codes"),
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
                                    text = suiteUiStr(isHindi, "पूरा कोड कॉपी करें", "Copy full code"),
                                    onClick = { onCopyCode(fullToken) },
                                    leadingIcon = Icons.Default.ContentCopy,
                                    variant = GlassButtonVariant.Secondary,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("parent_copy_code_btn_${rec.code}")
                                )
                                GlassButton(
                                    text = suiteUiStr(isHindi, "WhatsApp भेजें", "Share on WhatsApp"),
                                    onClick = { onShareCodeWhatsApp(rec) },
                                    leadingIcon = Icons.Default.Share,
                                    variant = GlassButtonVariant.Primary,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("parent_share_whatsapp_btn_${rec.code}")
                                )
                                if (canGenerateCode) {
                                    GlassButton(
                                        text = suiteUiStr(isHindi, "रद्द करें", "Revoke"),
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
                            text = suiteUiStr(isHindi, "नया लिंक कोड बनाएं", "Create link code"),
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
                            text = suiteUiStr(isHindi, "अभी सारांश बनाएँ", "Create summary now"),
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
                        text = suiteUiFmt(isHindi, "अधिकतम {0} अभिभावक पहले से जुड़े हैं। नया जोड़ने से पहले किसी एक को हटाएं।", "Maximum {0} guardians are already linked. Remove one before creating a new code.", ChildSummaryContract.MAX_GUARDIANS_PER_CHILD),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Linked guardians list + Owner/Admin remove
            if (linkState.guardianUids.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = suiteUiStr(isHindi, "जुड़े हुए अभिभावक खाते", "Linked guardian accounts"),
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
                                text = suiteUiFmt(isHindi, "अभिभावक #{0}", "Guardian #{0}", idx + 1),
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
                                text = suiteUiStr(isHindi, "हटाएं", "Remove"),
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
        title = suiteUiStr(isHindi, "अभिभावक ऐप डेटा ब्रिज", "Parent App Data Bridge"),
        subtitle = suiteUiStr(isHindi, "केवल स्वामी/प्रबंधक के लिए: सभी सक्रिय छात्रों का अभिभावक सारांश सुरक्षित रूप से सिंक करें।", "Owner / Admin tool: safely publish parent summaries for all active students.")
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
                    text = suiteUiStr(isHindi, "अभिभावक डेटा सिंक करें", "Sync parent data"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Text(
                text = suiteUiStr(isHindi, "यह टूल केवल बदले हुए छात्रों के सारांश लिखता है (अपरिवर्तित छात्र स्किप होते हैं) और आप कभी भी रोककर वहीं से जारी रख सकते हैं।", "Publishes only changed child summaries in safe batches (unchanged records are skipped). You can cancel and resume anytime."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (syncProgress.isRunning) {
                LogoLoadingCard(
                    message = suiteUiStr(isHindi, "अभिभावक डेटा सिंक हो रहा है…", "Syncing parent data…"),
                    isHindi = isHindi,
                    progress = if (syncProgress.total > 0) syncProgress.fraction else null,
                    progressLabel = if (syncProgress.total > 0) {
                        "${syncProgress.processed} / ${syncProgress.total}"
                    } else {
                        null
                    },
                    cancelLabel = suiteUiStr(isHindi, "रोकें", "Cancel"),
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
                                syncProgress.isCancelled -> suiteUiFmt(isHindi, "सिंक रुका ({0}/{1}): {2} अपडेट, {3} अपरिवर्तित।", "Sync paused ({0}/{1}): {2} written, {3} unchanged.", syncProgress.processed, syncProgress.total, syncProgress.written, syncProgress.skippedUnchanged)
                                syncProgress.failed > 0 -> suiteUiFmt(isHindi, "सिंक पूरा: {0} अपडेट, {1} अपरिवर्तित, {2} लंबित।", "Sync finished: {0} written, {1} unchanged, {2} failed.", syncProgress.written, syncProgress.skippedUnchanged, syncProgress.failed)
                                else -> suiteUiFmt(isHindi, "अंतिम सिंक: {0} अपडेट, {1} अपरिवर्तित।", "Last sync: {0} written, {1} unchanged.", syncProgress.written, syncProgress.skippedUnchanged)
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
                            text = suiteUiFmt(isHindi, "जारी रखें ({0}/{1})", "Resume ({0}/{1})", syncProgress.processed, syncProgress.total),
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
                            suiteUiStr(isHindi, "नए सिरे से सिंक करें", "Restart sync")
                        } else {
                            suiteUiStr(isHindi, "अभिभावक डेटा सिंक करें", "Sync parent data")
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
                            text = suiteUiStr(isHindi, "अभिभावक-लिंक जाँच", "Parent link check"),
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
    val iso = Instant.ofEpochMilli(epochMs)
        .atZone(ZoneId.of("Asia/Kolkata"))
        .toLocalDate()
        .toString()
    return AppDateFormatter.formatDisplayDate(iso, isHindi).ifBlank { iso }
}

private fun maskUid(uid: String): String {
    val clean = uid.trim()
    if (clean.length <= 8) return clean
    return "${clean.take(4)}…${clean.takeLast(4)}"
}
