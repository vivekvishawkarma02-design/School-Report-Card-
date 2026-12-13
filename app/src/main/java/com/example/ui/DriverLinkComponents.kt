package com.example.ui

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sync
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.cloud.BusSummaryBusDiagnostics
import com.example.domain.BuiltBusSummary
import com.example.domain.BusDriverLinkState
import com.example.domain.BusSummaryContract
import com.example.domain.DriverLinkCodeEngine
import com.example.domain.DriverLinkCodeRecord
import com.example.domain.ParentLinkCardStateResolver
import com.example.domain.ParentLinkPrivacyMasker
import com.example.domain.TransportRouteRecord
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.LogoLoadingInline
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.theme.AppTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * TASK M10 — Driver Link Dialog (Transport screen) + Driver Link Health Diagnostics Card.
 *
 * - Bilingual Hindi + English, dark/light theme safe, >= 48dp touch targets, 320dp + 1.3x font safe.
 * - Zero ad spots, zero raw phone/licence/student PII exposure in codes or share messages.
 */
@Composable
fun BusDriverLinkDialog(
    route: TransportRouteRecord,
    schoolDisplayName: String,
    isHindi: Boolean,
    canManage: Boolean,
    viewModel: SchoolViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val busStates by viewModel.busLinkStates.collectAsStateWithLifecycle()
    val loadingKeys by viewModel.busLinkLoadingKeys.collectAsStateWithLifecycle()
    val diagnosticsMap by viewModel.busSummaryDiagnostics.collectAsStateWithLifecycle()

    val linkState = busStates[route.id]
    val isLoading = route.id in loadingKeys
    val diagnostics = diagnosticsMap[route.id]

    var statusBanner by remember(route.id) { mutableStateOf<Pair<StatusMessageTone, String>?>(null) }

    LaunchedEffect(route.id) {
        viewModel.loadBusDriverLinkState(route)
    }

    BusDriverLinkDialogContent(
        route = route,
        schoolDisplayName = schoolDisplayName,
        linkState = linkState,
        diagnostics = diagnostics,
        isLoading = isLoading,
        isHindi = isHindi,
        canManage = canManage,
        statusBanner = statusBanner,
        onCreateCode = {
            statusBanner = null
            viewModel.generateDriverLinkCodeForBus(route) { res ->
                res.onSuccess { rec ->
                    statusBanner = StatusMessageTone.SUCCESS to p10Label(
                        isHindi,
                        "नया ड्राइवर लिंक कोड तैयार है (${rec.code}) — 7 दिन तक 1 बार मान्य।",
                        "New driver link code created (${rec.code}) — valid 7 days, single use."
                    )
                }.onFailure { e ->
                    statusBanner = StatusMessageTone.DANGER to (e.message ?: p10Label(
                        isHindi,
                        "लिंक कोड नहीं बन सका। इंटरनेट जाँचें।",
                        "Could not create driver link code. Check internet connection."
                    ))
                }
            }
        },
        onCopyToken = { record ->
            clipboard.setText(AnnotatedString(record.linkToken))
            statusBanner = StatusMessageTone.INFO to p10Label(
                isHindi,
                "पूरा लिंक टोकन कॉपी किया गया।",
                "Full link token copied to clipboard."
            )
        },
        onShareToken = { record ->
            val message = DriverLinkCodeEngine.buildShareMessage(
                schoolName = schoolDisplayName,
                busName = route.routeName,
                busNumber = route.vehicleNumber,
                linkToken = record.linkToken,
                expiresAtMs = record.expiresAtMs,
                isHindi = isHindi
            )
            runCatching {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, message)
                }
                context.startActivity(
                    Intent.createChooser(
                        intent,
                        p10Label(isHindi, "ड्राइवर लिंक साझा करें", "Share driver link")
                    )
                )
            }
        },
        onRevokeCode = { code ->
            statusBanner = null
            viewModel.revokeDriverLinkCodeForBus(route, code) { ok, err ->
                statusBanner = if (ok) {
                    StatusMessageTone.SUCCESS to p10Label(isHindi, "लिंक कोड रद्द किया गया।", "Driver link code revoked.")
                } else {
                    StatusMessageTone.DANGER to (err ?: p10Label(isHindi, "कोड रद्द नहीं हो सका।", "Unable to revoke code."))
                }
            }
        },
        onRevokeDriver = { uid ->
            statusBanner = null
            viewModel.removeLinkedDriverFromBus(route, uid) { ok, err ->
                statusBanner = if (ok) {
                    StatusMessageTone.SUCCESS to p10Label(isHindi, "ड्राइवर को हटाया गया।", "Linked driver removed.")
                } else {
                    StatusMessageTone.DANGER to (err ?: p10Label(isHindi, "ड्राइवर हटाया नहीं जा सका।", "Unable to remove driver."))
                }
            }
        },
        onSyncSummaryNow = {
            statusBanner = null
            viewModel.syncBusSummaryNow(route) { ok, err ->
                statusBanner = if (ok) {
                    StatusMessageTone.SUCCESS to p10Label(isHindi, "बस सारांश सिंक हो गया।", "Bus summary synced.")
                } else {
                    StatusMessageTone.DANGER to (err ?: p10Label(isHindi, "सिंक विफल रहा।", "Sync failed."))
                }
            }
        },
        onDismiss = onDismiss
    )
}

/**
 * Pure state-driven Driver Link Dialog content (directly testable in Robolectric Compose UI tests).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BusDriverLinkDialogContent(
    route: TransportRouteRecord,
    schoolDisplayName: String,
    linkState: BusDriverLinkState?,
    diagnostics: BusSummaryBusDiagnostics?,
    isLoading: Boolean,
    isHindi: Boolean,
    canManage: Boolean,
    statusBanner: Pair<StatusMessageTone, String>? = null,
    onCreateCode: () -> Unit,
    onCopyToken: (DriverLinkCodeRecord) -> Unit,
    onShareToken: (DriverLinkCodeRecord) -> Unit,
    onRevokeCode: (String) -> Unit,
    onRevokeDriver: (String) -> Unit,
    onSyncSummaryNow: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii

    var pendingRevokeDriverUid by remember { mutableStateOf<String?>(null) }
    var pendingRevokeCode by remember { mutableStateOf<String?>(null) }

    val driverUids = linkState?.driverUids.orEmpty()
    val usableCodes = remember(linkState) { linkState?.activeUsableCodes().orEmpty() }
    val linkedCount = driverUids.size
    val canIssueNewCode = canManage &&
        route.active &&
        !isLoading &&
        linkedCount < BusSummaryContract.MAX_DRIVERS_PER_BUS

    val lastPublishedMs = when {
        diagnostics != null && diagnostics.lastPublishedAtMs > 0L -> diagnostics.lastPublishedAtMs
        linkState != null && linkState.publishedAtMs > 0L -> linkState.publishedAtMs
        else -> 0L
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, "ड्राइवर लिंक • ${route.routeName}", "Driver link • ${route.routeName}"),
        icon = Icons.Default.DirectionsBus,
        confirmLabel = p10Label(isHindi, "बंद करें", "Close"),
        onConfirm = onDismiss,
        dismissLabel = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("driver_link_dialog_content"),
            verticalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            // Bus identity subtitle
            val vehicleSubtitle = buildString {
                if (route.vehicleNumber.isNotBlank()) append(route.vehicleNumber)
                if (route.driverName.isNotBlank()) {
                    if (isNotEmpty()) append(" • ")
                    append(route.driverName)
                }
            }
            if (vehicleSubtitle.isNotBlank()) {
                Text(
                    text = vehicleSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }

            // Status pills
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DriverMetaBadge(
                    text = p10Label(
                        isHindi,
                        "जुड़े ड्राइवर: $linkedCount/${BusSummaryContract.MAX_DRIVERS_PER_BUS}",
                        "Linked drivers: $linkedCount/${BusSummaryContract.MAX_DRIVERS_PER_BUS}"
                    ),
                    highlight = linkedCount > 0,
                    modifier = Modifier.testTag("driver_link_count_badge")
                )
                DriverMetaBadge(
                    text = if (route.active) {
                        p10Label(isHindi, "सक्रिय बस", "Active bus")
                    } else {
                        p10Label(isHindi, "निष्क्रिय बस", "Inactive bus")
                    },
                    highlight = false
                )
                if (lastPublishedMs > 0L) {
                    DriverMetaBadge(
                        text = ParentLinkCardStateResolver.formatLastSyncedLabel(lastPublishedMs, isHindi),
                        highlight = false
                    )
                }
            }

            if (isLoading) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                ) {
                    LogoLoadingInline(size = 24.dp)
                    Text(
                        text = p10Label(isHindi, "ड्राइवर लिंक स्थिति लोड हो रही है…", "Loading driver link status…"),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }

            statusBanner?.let { (tone, msg) ->
                StatusMessageBox(
                    message = msg,
                    tone = tone,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("driver_link_status_banner")
                )
            }

            linkState?.lastError?.takeIf { it.isNotBlank() }?.let { err ->
                StatusMessageBox(
                    message = err,
                    tone = StatusMessageTone.DANGER,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (!route.active) {
                StatusMessageBox(
                    message = p10Label(
                        isHindi,
                        "यह बस रूट बंद (Inactive) है। नया ड्राइवर कोड बनाने के लिए पहले रूट को चालू करें।",
                        "This bus route is inactive. Activate the route before creating a new driver link code."
                    ),
                    tone = StatusMessageTone.WARNING,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Privacy scope explanation
            Text(
                text = p10Label(
                    isHindi,
                    "जुड़े हुए ड्राइवर को केवल अपनी बस के स्टॉप, छात्रों का नाम/कक्षा और वाहन दस्तावेज़ की अंतिम तिथियाँ (केवल पढ़ने योग्य) दिखेंगी। फ़ोन नंबर, पता, शुल्क या लाइसेंस नंबर साझा नहीं होते।",
                    "Linked drivers see only their own bus stops, student name/class, and vehicle expiry dates (read-only). Phone numbers, addresses, fees, and licence numbers are never shared."
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )

            HorizontalDivider(color = colors.glassSubtleBorder)

            // Linked Drivers Section
            Text(
                text = p10Label(isHindi, "जुड़े हुए ड्राइवर", "Linked Drivers"),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )

            if (driverUids.isEmpty()) {
                Text(
                    text = p10Label(isHindi, "अभी कोई ड्राइवर जुड़ा नहीं है।", "No driver linked yet."),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    modifier = Modifier.testTag("driver_link_empty_drivers")
                )
            } else {
                driverUids.forEachIndexed { idx, uid ->
                    val maskedTail = DriverLinkCodeEngine.maskDriverUidTail(uid)
                    GlassSurface(
                        shape = RoundedCornerShape(radii.md),
                        intensity = GlassIntensity.Subtle,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("driver_linked_row_$idx")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = colors.positiveAmount,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = p10Label(
                                        isHindi,
                                        "लिंक ✓  ($maskedTail)",
                                        "linked ✓  ($maskedTail)"
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (canManage) {
                                GlassButton(
                                    text = p10Label(isHindi, "ड्राइवर हटाएँ", "Revoke driver"),
                                    onClick = { pendingRevokeDriverUid = uid },
                                    variant = GlassButtonVariant.Secondary,
                                    isDestructive = true,
                                    leadingIcon = Icons.Default.PersonRemove,
                                    enabled = !isLoading,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("driver_revoke_btn_$idx")
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = colors.glassSubtleBorder)

            // Active Link Codes Section
            Text(
                text = p10Label(isHindi, "सक्रिय लिंक कोड (7 दिन • 1 उपयोग)", "Active Link Codes (7 days • single use)"),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )

            if (usableCodes.isEmpty()) {
                Text(
                    text = p10Label(isHindi, "कोई सक्रिय लिंक कोड नहीं है।", "No active link code."),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            } else {
                usableCodes.forEachIndexed { idx, rec ->
                    val expiryText = ParentLinkCardStateResolver.formatShortDate(rec.expiresAtMs)
                    GlassSurface(
                        shape = RoundedCornerShape(radii.md),
                        intensity = GlassIntensity.Regular,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("driver_active_code_card_$idx")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Key,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = rec.linkToken,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary,
                                    modifier = Modifier.testTag("driver_code_token_text_$idx")
                                )
                            }
                            Text(
                                text = p10Label(
                                    isHindi,
                                    "वैधता: $expiryText • शेष उपयोग: ${rec.usesLeft}/${rec.maxUses}",
                                    "Expires: $expiryText • Uses left: ${rec.usesLeft}/${rec.maxUses}"
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                                verticalArrangement = Arrangement.spacedBy(spacing.xs)
                            ) {
                                GlassButton(
                                    text = p10Label(isHindi, "टोकन कॉपी करें", "Copy token"),
                                    onClick = { onCopyToken(rec) },
                                    variant = GlassButtonVariant.Secondary,
                                    leadingIcon = Icons.Default.ContentCopy,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("driver_code_copy_btn_$idx")
                                )
                                GlassButton(
                                    text = p10Label(isHindi, "साझा करें", "Share"),
                                    onClick = { onShareToken(rec) },
                                    variant = GlassButtonVariant.Primary,
                                    leadingIcon = Icons.Default.Share,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("driver_code_share_btn_$idx")
                                )
                                if (canManage) {
                                    GlassButton(
                                        text = p10Label(isHindi, "कोड रद्द करें", "Revoke code"),
                                        onClick = { pendingRevokeCode = rec.code },
                                        variant = GlassButtonVariant.Secondary,
                                        isDestructive = true,
                                        leadingIcon = Icons.Default.Delete,
                                        enabled = !isLoading,
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("driver_code_revoke_btn_$idx")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Primary actions
            if (canManage) {
                GlassButton(
                    text = p10Label(isHindi, "नया ड्राइवर लिंक कोड बनाएँ", "Create driver link code"),
                    onClick = onCreateCode,
                    variant = GlassButtonVariant.Primary,
                    leadingIcon = Icons.Default.Link,
                    enabled = canIssueNewCode,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("driver_create_code_button")
                )
            }

            GlassButton(
                text = p10Label(isHindi, "बस सारांश अभी सिंक करें", "Sync bus summary now"),
                onClick = onSyncSummaryNow,
                variant = GlassButtonVariant.Secondary,
                leadingIcon = Icons.Default.Sync,
                enabled = !isLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("driver_sync_summary_button")
            )
        }
    }

    // Confirm revoke driver
    pendingRevokeDriverUid?.let { uidToRevoke ->
        val masked = DriverLinkCodeEngine.maskDriverUidTail(uidToRevoke)
        GlassDialog(
            onDismissRequest = { pendingRevokeDriverUid = null },
            title = p10Label(isHindi, "ड्राइवर एक्सेस हटाएँ?", "Revoke linked driver?"),
            icon = Icons.Default.PersonRemove,
            confirmLabel = p10Label(isHindi, "हाँ, हटाएँ", "Revoke"),
            onConfirm = {
                pendingRevokeDriverUid = null
                onRevokeDriver(uidToRevoke)
            },
            dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
            isDestructiveConfirm = true
        ) {
            Text(
                text = p10Label(
                    isHindi,
                    "क्या आप ड्राइवर ($masked) को '${route.routeName}' से हटाना चाहते हैं? उन्हें तुरंत इस बस का सारांश दिखना बंद हो जाएगा।",
                    "Remove driver ($masked) from '${route.routeName}'? They will immediately lose read access to this bus summary."
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary
            )
        }
    }

    // Confirm revoke code
    pendingRevokeCode?.let { codeToRevoke ->
        GlassDialog(
            onDismissRequest = { pendingRevokeCode = null },
            title = p10Label(isHindi, "लिंक कोड रद्द करें?", "Revoke link code?"),
            icon = Icons.Default.Delete,
            confirmLabel = p10Label(isHindi, "हाँ, रद्द करें", "Revoke"),
            onConfirm = {
                pendingRevokeCode = null
                onRevokeCode(codeToRevoke)
            },
            dismissLabel = p10Label(isHindi, "वापस", "Cancel"),
            isDestructiveConfirm = true
        ) {
            Text(
                text = p10Label(
                    isHindi,
                    "कोड $codeToRevoke रद्द करने के बाद इसका उपयोग नहीं किया जा सकेगा।",
                    "Once revoked, code $codeToRevoke can no longer be redeemed by any driver."
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary
            )
        }
    }
}

/**
 * Sibling diagnostics card ("ड्राइवर-लिंक जाँच / Driver link check") rendered inside
 * [ParentLinkSelfTestScreen] showing bus summary health:
 * last published time, doc size KB, truncated flag, linked driver count, and last 10 triggers.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DriverLinkHealthCard(
    routes: List<TransportRouteRecord>,
    selectedRouteId: String,
    onSelectRoute: (String) -> Unit,
    linkState: BusDriverLinkState?,
    diagnostics: BusSummaryBusDiagnostics?,
    estimatedSnapshot: BuiltBusSummary?,
    isHindi: Boolean,
    onSyncSelectedBus: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val spacing = AppTheme.spacing
    val selectedRoute = remember(routes, selectedRouteId) {
        routes.firstOrNull { it.id == selectedRouteId } ?: routes.firstOrNull()
    }
    val busKey = selectedRoute?.id.orEmpty()
    val maskedBusKey = ParentLinkPrivacyMasker.maskId4(busKey)
    val busLabel = selectedRoute?.routeName?.ifBlank { maskedBusKey } ?: p10Label(isHindi, "कोई बस नहीं", "No bus")

    val lastPublishedMs = when {
        diagnostics != null && diagnostics.lastPublishedAtMs > 0L -> diagnostics.lastPublishedAtMs
        linkState != null && linkState.publishedAtMs > 0L -> linkState.publishedAtMs
        else -> 0L
    }
    val isEstimatedOnly = (diagnostics == null || diagnostics.lastDocumentBytes <= 0) &&
        (linkState == null || !linkState.summaryExists || linkState.estimatedBytes <= 0)
    val docBytes = when {
        diagnostics != null && diagnostics.lastDocumentBytes > 0 -> diagnostics.lastDocumentBytes
        linkState != null && linkState.estimatedBytes > 0 -> linkState.estimatedBytes
        else -> estimatedSnapshot?.estimatedBytes ?: 0
    }
    val truncatedFlag = when {
        diagnostics != null && diagnostics.lastPublishedAtMs > 0L -> diagnostics.lastTruncated
        linkState != null && linkState.summaryExists -> linkState.truncated
        else -> estimatedSnapshot?.truncated ?: false
    }
    val linkedDriverCount = when {
        linkState != null -> linkState.linkedCount
        diagnostics != null -> diagnostics.linkedDriverCount
        else -> 0
    }
    val recentTriggers = diagnostics?.recentTriggers.orEmpty().take(10)

    val lastPublishedLabel = if (lastPublishedMs > 0L) {
        ParentLinkCardStateResolver.formatLastSyncedLabel(lastPublishedMs, isHindi)
    } else {
        p10Label(isHindi, "अभी प्रकाशित नहीं", "Not published yet")
    }
    val docSizeKbText = if (docBytes > 0) {
        val kb = String.format(Locale.US, "%.1f", docBytes / 1024.0)
        val suffix = if (isEstimatedOnly) p10Label(isHindi, " (अनुमानित)", " (est.)") else ""
        "$kb KB ($docBytes B)$suffix"
    } else {
        p10Label(isHindi, "0.0 KB (उपलब्ध नहीं)", "0.0 KB (not built)")
    }
    val truncatedLabel = if (truncatedFlag) {
        p10Label(isHindi, "हाँ (सीमा के कारण छोटा किया गया)", "Yes (trimmed to fit budget)")
    } else {
        p10Label(isHindi, "नहीं", "No")
    }

    GlassCard(
        intensity = GlassIntensity.Subtle,
        modifier = modifier
            .fillMaxWidth()
            .testTag("driver_link_health_card")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                Icon(
                    imageVector = Icons.Default.DirectionsBus,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = p10Label(isHindi, "ड्राइवर-लिंक जाँच", "Driver link check"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "$busLabel ($maskedBusKey)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (routes.isEmpty()) {
                Text(
                    text = p10Label(
                        isHindi,
                        "इस विद्यालय में अभी कोई ट्रांसपोर्ट रूट/बस नहीं बनी है।",
                        "No transport routes/buses configured for this school yet."
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                if (routes.size > 1) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        routes.take(8).forEach { r ->
                            GlassChip(
                                label = r.routeName.ifBlank { r.vehicleNumber.ifBlank { r.id } },
                                selected = r.id == busKey,
                                onClick = { onSelectRoute(r.id) }
                            )
                        }
                    }
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DriverMetaBadge(
                        text = p10Label(
                            isHindi,
                            "अंतिम प्रकाशन: $lastPublishedLabel",
                            "Last published: $lastPublishedLabel"
                        ),
                        highlight = false,
                        modifier = Modifier.testTag("driver_link_health_published")
                    )
                    DriverMetaBadge(
                        text = p10Label(
                            isHindi,
                            "दस्तावेज़ आकार: $docSizeKbText",
                            "Doc size: $docSizeKbText"
                        ),
                        highlight = true,
                        modifier = Modifier.testTag("driver_link_health_size")
                    )
                    DriverMetaBadge(
                        text = p10Label(
                            isHindi,
                            "छोटा किया गया (Truncated): $truncatedLabel",
                            "Truncated: $truncatedLabel"
                        ),
                        highlight = false,
                        modifier = Modifier.testTag("driver_link_health_truncated")
                    )
                    DriverMetaBadge(
                        text = p10Label(
                            isHindi,
                            "जुड़े ड्राइवर: $linkedDriverCount/${BusSummaryContract.MAX_DRIVERS_PER_BUS}",
                            "Linked drivers: $linkedDriverCount/${BusSummaryContract.MAX_DRIVERS_PER_BUS}"
                        ),
                        highlight = linkedDriverCount > 0,
                        modifier = Modifier.testTag("driver_link_health_driver_count")
                    )
                }

                if (onSyncSelectedBus != null && selectedRoute != null) {
                    GlassButton(
                        text = p10Label(isHindi, "बस सारांश अभी सिंक करें", "Sync bus summary now"),
                        onClick = onSyncSelectedBus,
                        variant = GlassButtonVariant.Secondary,
                        leadingIcon = Icons.Default.Sync,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("driver_link_health_sync_btn")
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("driver_link_health_triggers"),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DataUsage,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = p10Label(
                                isHindi,
                                "हालिया ट्रिगर (अंतिम 10):",
                                "Recent triggers fired (last 10):"
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (recentTriggers.isEmpty()) {
                        Text(
                            text = p10Label(
                                isHindi,
                                "इस सत्र में अभी कोई ट्रिगर नहीं चला।",
                                "No triggers fired in this session yet."
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }
                        recentTriggers.forEach { ev ->
                            val ts = if (ev.timestampMs > 0L) timeFmt.format(Date(ev.timestampMs)) else "--:--:--"
                            val triggerName = if (isHindi) ev.trigger.labelHi else ev.trigger.labelEn
                            val kbStr = String.format(Locale.US, "%.1f KB", ev.documentBytes / 1024.0)
                            Text(
                                text = "• $ts • $triggerName → ${ev.outcome} ($kbStr)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DriverMetaBadge(
    text: String,
    highlight: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (highlight) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (highlight) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            }
        ),
        modifier = modifier.semantics(mergeDescendants = true) {}
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = if (highlight) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}
