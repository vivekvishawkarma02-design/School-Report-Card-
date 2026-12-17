package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.cloud.BusSummaryBusDiagnostics
import com.example.data.cloud.BusViewerPublishDiagnostics
import com.example.domain.BuiltBusSummary
import com.example.domain.BusDriverLinkState
import com.example.domain.BusLiveSnapshot
import com.example.domain.BusLiveStatusCode
import com.example.domain.BusSummaryContract
import com.example.domain.BusViewerContract
import com.example.domain.ParentLinkCardStateResolver
import com.example.domain.ParentLinkPrivacyMasker
import com.example.domain.StopLocationParser
import com.example.domain.TransportRouteRecord
import com.example.ui.design.AppDialog
import com.example.ui.design.DesignTokens
import com.example.ui.design.DestructiveButton
import com.example.ui.design.InfoCard
import com.example.ui.design.SecondaryButton
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.theme.AppTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Sibling diagnostics card ("ड्राइवर-लिंक जाँच / Driver link check") rendered inside
 * [ParentLinkSelfTestScreen] showing bus summary health, `busViewers` health,
 * and on-demand "Check Live Bus" + Staff "End stuck trip".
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
    modifier: Modifier = Modifier,
    viewerDiagnostics: BusViewerPublishDiagnostics? = null,
    liveSnapshot: BusLiveSnapshot? = null,
    liveCheckedAtMs: Long = 0L,
    isLiveChecking: Boolean = false,
    canManageLiveTrip: Boolean = false,
    onCheckLiveBus: (() -> Unit)? = null,
    onEndStuckTrip: (() -> Unit)? = null,
    vehicleEntitlement: com.example.domain.VehiclePlanEntitlement? = null
) {
    val selectedRoute = remember(routes, selectedRouteId) {
        routes.firstOrNull { it.id == selectedRouteId } ?: routes.firstOrNull()
    }
    var pendingEndStuckTripConfirm by remember { mutableStateOf(false) }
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

    InfoCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("driver_link_health_card")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
            ) {
                Icon(
                    imageVector = Icons.Default.DirectionsBus,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = p10Label(isHindi, "ड्राइवर-लिंक जाँच", "Driver link check"),
                        style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.titleSmall, isHindi),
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
                    style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                if (routes.size > 1) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)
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
                    horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)
                ) {
                    if (vehicleEntitlement != null) {
                        VehiclePlanTierBadge(
                            entitlement = vehicleEntitlement,
                            isHindi = isHindi,
                            modifier = Modifier.testTag("driver_link_health_plan_tier")
                        )
                    }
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
                            "छोटा किया गया: $truncatedLabel",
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
                    if (estimatedSnapshot != null) {
                        DriverMetaBadge(
                            text = p10Label(
                                isHindi,
                                "बोर्डिंग छात्र कुंजियाँ: ${estimatedSnapshot.childKeys.size}/${BusSummaryContract.MAX_CHILD_KEYS_PER_BUS}",
                                "Boarding keys: ${estimatedSnapshot.childKeys.size}/${BusSummaryContract.MAX_CHILD_KEYS_PER_BUS}"
                            ),
                            highlight = estimatedSnapshot.childKeysTruncated,
                            modifier = Modifier.testTag("driver_link_health_childkeys")
                        )
                    }
                }

                if (estimatedSnapshot?.childKeysTruncated == true) {
                    StatusMessageBox(
                        tone = StatusMessageTone.WARNING,
                        message = p10Label(
                            isHindi,
                            "इस बस पर ${BusSummaryContract.MAX_CHILD_KEYS_PER_BUS} से अधिक सक्रिय छात्र हैं, इसलिए बोर्डिंग अनुमति सूची ${BusSummaryContract.MAX_CHILD_KEYS_PER_BUS} पर सीमित है।",
                            "Boarding allow-list truncated at ${BusSummaryContract.MAX_CHILD_KEYS_PER_BUS} childKeys on this bus."
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("driver_link_health_over_120_warning")
                    )
                }

                if (onSyncSelectedBus != null && selectedRoute != null) {
                    SecondaryButton(
                        text = p10Label(isHindi, "बस सारांश अभी सिंक करें", "Sync bus summary now"),
                        onClick = onSyncSelectedBus,
                        leadingIcon = Icons.Default.Sync,
                        isHindi = isHindi,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("driver_link_health_sync_btn")
                    )
                }

                if (viewerDiagnostics != null || onCheckLiveBus != null) {
                    HorizontalDivider(color = AppTheme.colors.glassSubtleBorder)
                    LiveBusAndViewersSection(
                        busName = busLabel,
                        viewerDiagnostics = viewerDiagnostics,
                        liveSnapshot = liveSnapshot,
                        liveCheckedAtMs = liveCheckedAtMs,
                        isLiveChecking = isLiveChecking,
                        canManageLiveTrip = canManageLiveTrip,
                        isHindi = isHindi,
                        onCheckLiveBus = onCheckLiveBus,
                        onRequestEndStuckTrip = if (canManageLiveTrip && onEndStuckTrip != null) {
                            { pendingEndStuckTripConfirm = true }
                        } else null
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("driver_link_health_triggers"),
                    verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)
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
                        recentTriggers.forEach { ev ->
                            val ts = if (ev.timestampMs > 0L) {
                                com.example.ui.design.formatIstTimeHhMm12h(ev.timestampMs, isHindi)
                            } else "--:--"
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

    if (pendingEndStuckTripConfirm && selectedRoute != null) {
        EndStuckTripConfirmDialog(
            busName = busLabel,
            tripId = liveSnapshot?.tripId.orEmpty(),
            isHindi = isHindi,
            onDismiss = { pendingEndStuckTripConfirm = false },
            onConfirm = {
                pendingEndStuckTripConfirm = false
                onEndStuckTrip?.invoke()
            }
        )
    }
}

@Composable
internal fun EndStuckTripConfirmDialog(
    busName: String,
    tripId: String,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val tripLabel = if (tripId.isNotBlank()) " ($tripId)" else ""
    AppDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, "अटकी लाइव ट्रिप बंद करें?", "End stuck live trip?"),
        confirmLabel = p10Label(isHindi, "हाँ, बंद करें", "End Trip"),
        onConfirm = onConfirm,
        dismissLabel = p10Label(isHindi, "वापस", "Cancel"),
        onDismiss = onDismiss,
        destructive = true,
        isHindi = isHindi,
        confirmTestTag = "end_stuck_trip_confirm_button"
    ) {
        Text(
            text = p10Label(
                isHindi,
                "'$busName'$tripLabel की लाइव लोकेशन तुरंत हटा दी जाएगी और ऑडिट लॉग दर्ज होगा। क्या आप आगे बढ़ना चाहते हैं?",
                "This deletes the live bus location doc for '$busName'$tripLabel immediately and records an audit log entry. Continue?"
            ),
            style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodyMedium, isHindi),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("end_stuck_trip_confirm_body")
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LiveBusAndViewersSection(
    busName: String,
    viewerDiagnostics: BusViewerPublishDiagnostics?,
    liveSnapshot: BusLiveSnapshot?,
    liveCheckedAtMs: Long,
    isLiveChecking: Boolean,
    canManageLiveTrip: Boolean,
    isHindi: Boolean,
    onCheckLiveBus: (() -> Unit)?,
    onRequestEndStuckTrip: (() -> Unit)?
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("live_bus_section"),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)
    ) {
        Text(
            text = p10Label(isHindi, "लाइव बस व अभिभावक दर्शक", "Live Bus & Guardian Viewers"),
            style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.labelLarge, isHindi),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )

        if (viewerDiagnostics != null) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)
            ) {
                DriverMetaBadge(
                    text = p10Label(
                        isHindi,
                        "लाइव दर्शक: ${viewerDiagnostics.guardianCount}/${BusViewerContract.MAX_GUARDIAN_UIDS}",
                        "Live viewers: ${viewerDiagnostics.guardianCount}/${BusViewerContract.MAX_GUARDIAN_UIDS}"
                    ),
                    highlight = viewerDiagnostics.guardianCount > 0,
                    modifier = Modifier.testTag("bus_viewers_count_badge")
                )
                if (viewerDiagnostics.lastDocumentBytes > 0) {
                    val kbStr = String.format(Locale.US, "%.1f KB", viewerDiagnostics.lastDocumentBytes / 1024.0)
                    DriverMetaBadge(
                        text = p10Label(isHindi, "दर्शक आकार: $kbStr", "Viewers size: $kbStr"),
                        highlight = false,
                        modifier = Modifier.testTag("bus_viewers_size_badge")
                    )
                }
                if (viewerDiagnostics.lastPublishedAtMs > 0L) {
                    DriverMetaBadge(
                        text = ParentLinkCardStateResolver.formatLastSyncedLabel(viewerDiagnostics.lastPublishedAtMs, isHindi),
                        highlight = false
                    )
                }
            }
            if (viewerDiagnostics.truncated) {
                StatusMessageBox(
                    tone = StatusMessageTone.WARNING,
                    message = p10Label(
                        isHindi,
                        "240 से अधिक अभिभावक UID होने के कारण लाइव दर्शक सूची 240 पर सीमित की गई है।",
                        "Live viewer list truncated at 240 guardian UIDs; additional guardians will not see live bus location."
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bus_viewers_truncated_warning")
                )
            }
        }

        if (onCheckLiveBus != null) {
            SecondaryButton(
                text = if (isLiveChecking) {
                    p10Label(isHindi, "लाइव स्थिति जाँच रहे हैं…", "Checking live bus…")
                } else {
                    p10Label(isHindi, "लाइव बस जाँचें", "Check Live Bus")
                },
                onClick = onCheckLiveBus,
                leadingIcon = Icons.Default.Refresh,
                enabled = !isLiveChecking,
                isHindi = isHindi,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("check_live_bus_button")
            )
        }

        if (liveCheckedAtMs > 0L) {
            if (liveSnapshot == null) {
                StatusMessageBox(
                    tone = StatusMessageTone.INFO,
                    message = p10Label(
                        isHindi,
                        "'$busName' के लिए कोई लाइव ट्रिप दस्तावेज़ नहीं मिला।",
                        "No live trip document found for '$busName'."
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("live_bus_empty_box")
                )
            } else {
                val ageText = liveSnapshot.formatAge(isHindi = isHindi)
                val stale = liveSnapshot.isStale()
                val statusCode = liveSnapshot.resolvedStatusCode
                val noteCode = liveSnapshot.resolvedStatusNoteCode
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("live_bus_status_row"),
                    horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)
                ) {
                    DriverMetaBadge(
                        text = p10Label(
                            isHindi,
                            "स्थिति: ${liveSnapshot.status} • $ageText",
                            "Status: ${liveSnapshot.status} • $ageText"
                        ),
                        highlight = liveSnapshot.isRunning,
                        modifier = Modifier.testTag("live_bus_status_badge")
                    )
                    DriverMetaBadge(
                        text = p10Label(
                            isHindi,
                            "ट्रिप स्थिति: ${statusCode.labelHi}",
                            "Trip state: ${statusCode.labelEn}"
                        ),
                        highlight = statusCode == BusLiveStatusCode.DELAYED || statusCode == BusLiveStatusCode.BREAKDOWN,
                        modifier = Modifier.testTag("live_bus_status_code_badge")
                    )
                    if (noteCode != null) {
                        DriverMetaBadge(
                            text = p10Label(
                                isHindi,
                                "कारण: ${noteCode.labelHi}",
                                "Note: ${noteCode.labelEn}"
                            ),
                            highlight = true,
                            modifier = Modifier.testTag("live_bus_status_note_badge")
                        )
                    }
                    DriverMetaBadge(
                        text = p10Label(isHindi, "शिफ़्ट: ${liveSnapshot.shift}", "Shift: ${liveSnapshot.shift}"),
                        highlight = false
                    )
                    if (stale) {
                        DriverMetaBadge(
                            text = p10Label(isHindi, "पुराना (>10 मि.)", "STALE (>10m)"),
                            highlight = true,
                            modifier = Modifier.testTag("live_bus_stale_badge")
                        )
                    }
                }
                if (liveSnapshot.lat != null && liveSnapshot.lng != null) {
                    val coords = StopLocationParser.formatInput(liveSnapshot.lat, liveSnapshot.lng)
                    val acc = liveSnapshot.accuracyM?.let { " • ±${it}m" }.orEmpty()
                    val spd = liveSnapshot.speedKmh?.let { " • ${it} km/h" }.orEmpty()
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocationOn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "$coords$acc$spd",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("live_bus_coords_text")
                        )
                    }
                }
                if (canManageLiveTrip && onRequestEndStuckTrip != null) {
                    DestructiveButton(
                        text = p10Label(isHindi, "अटकी ट्रिप बंद करें", "End stuck trip"),
                        onClick = onRequestEndStuckTrip,
                        leadingIcon = Icons.Default.StopCircle,
                        enabled = !isLiveChecking,
                        isHindi = isHindi,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("end_stuck_trip_button")
                    )
                }
            }
        }
    }
}

@Composable
internal fun DriverMetaBadge(
    text: String,
    highlight: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(DesignTokens.Radius.chip),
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
            modifier = Modifier.padding(horizontal = DesignTokens.Spacing.sm, vertical = DesignTokens.Spacing.xs)
        )
    }
}
