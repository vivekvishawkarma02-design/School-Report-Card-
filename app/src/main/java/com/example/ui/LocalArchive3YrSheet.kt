package com.example.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.ArchivePurgeGateState
import com.example.domain.FeedbackEffectSpec
import com.example.domain.FeedbackEffectsCatalog
import com.example.domain.LocalArchive3YrEngine
import com.example.domain.LocalArchiveBundle
import com.example.domain.LocalArchiveRecord
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSheet
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import com.example.domain.i18n.suiteUiStr
import com.example.domain.i18n.suiteUiFmt

/**
 * Native In-App 3-Year Local Archive Manager, Viewer & Inline Editor (ZERO browser required).
 * Supports USB pendrive / phone storage .srcarchive / .json files via SAF OpenDocument / CreateDocument,
 * SHA-256 verification, inline editing, and 3-step Owner confirmation before cloud pruning.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun LocalArchive3YrSheet(
    orgId: String,
    schoolName: String,
    seedRecords: List<LocalArchiveRecord>,
    incomingFileUri: Uri? = null,
    isHindi: Boolean,
    onTriggerEffect: (FeedbackEffectSpec) -> Unit = {},
    onPruneConfirmed: () -> Unit = {},
    onDismiss: () -> Unit
) {
    GlassSheet(
        onDismissRequest = onDismiss,
        title = suiteUiStr(isHindi, "3-वर्षीय लोकल बैकअप व एडिटर", "3-Year Local Archive & In-App Editor")
    ) {
        LocalArchive3YrContent(
            orgId = orgId,
            schoolName = schoolName,
            seedRecords = seedRecords,
            incomingFileUri = incomingFileUri,
            isHindi = isHindi,
            onTriggerEffect = onTriggerEffect,
            onPruneConfirmed = onPruneConfirmed
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LocalArchive3YrContent(
    orgId: String,
    schoolName: String,
    seedRecords: List<LocalArchiveRecord>,
    incomingFileUri: Uri? = null,
    isHindi: Boolean,
    onTriggerEffect: (FeedbackEffectSpec) -> Unit = {},
    onPruneConfirmed: () -> Unit = {}
) {
    val context = LocalContext.current
    var loadedBundle by remember { mutableStateOf<LocalArchiveBundle?>(null) }
    var records by remember(seedRecords) { mutableStateOf(seedRecords) }
    var checksumOk by remember { mutableStateOf(false) }
    var filterCat by remember { mutableStateOf("ALL") }
    var searchQuery by remember { mutableStateOf("") }
    var editingRecord by remember { mutableStateOf<LocalArchiveRecord?>(null) }
    var editTitle by remember { mutableStateOf("") }
    var editSubtitle by remember { mutableStateOf("") }
    var editAmount by remember { mutableStateOf("") }
    var editNote by remember { mutableStateOf("") }
    var purgeGate by remember { mutableStateOf(ArchivePurgeGateState()) }
    var statusText by remember { mutableStateOf("") }

    fun loadFromUri(uri: Uri) {
        runCatching {
            val raw = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                ?: error("Could not read file")
            val (bundle, verified) = LocalArchive3YrEngine.parseAndVerifyBundle(raw).getOrThrow()
            loadedBundle = bundle
            records = bundle.records
            checksumOk = verified
            purgeGate = purgeGate.copy(checksumVerified = verified)
            statusText = if (verified) {
                suiteUiFmt(isHindi, "बैकअप फ़ाइल लोड व SHA-256 सत्यापित ({0} रिकॉर्ड)।", "Archive loaded & SHA-256 verified ({0} records).", bundle.records.size)
            } else {
                suiteUiStr(isHindi, "चेतावनी: फ़ाइल का checksum मेल नहीं खाया!", "Warning: Archive checksum mismatch — file may be modified.")
            }
            onTriggerEffect(FeedbackEffectsCatalog.find("ARCHIVE_3YR", if (verified) "IMPORTED" else "REMINDER_DUE"))
        }.onFailure { err ->
            statusText = err.message ?: "Invalid archive file"
            onTriggerEffect(FeedbackEffectsCatalog.find("ARCHIVE_3YR", "FAILED"))
        }
    }

    LaunchedEffect(incomingFileUri) {
        if (incomingFileUri != null) {
            loadFromUri(incomingFileUri)
        }
    }

    val openLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) loadFromUri(uri) }

    val saveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val payload = LocalArchive3YrEngine.serializeBundle(
                    orgId = loadedBundle?.orgId?.ifBlank { orgId } ?: orgId,
                    schoolName = loadedBundle?.schoolName?.ifBlank { schoolName } ?: schoolName,
                    records = records,
                    exportedAtMs = System.currentTimeMillis()
                )
                context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { it.write(payload) }
                checksumOk = true
                purgeGate = purgeGate.copy(backupExported = true, checksumVerified = true)
                statusText = suiteUiStr(isHindi, "फ़ाइल सुरक्षित सहेजी गई (.srcarchive / JSON, SHA-256 सहित)।", "Saved archive file with SHA-256 checksum!")
                onTriggerEffect(FeedbackEffectsCatalog.find("ARCHIVE_3YR", "BACKUP_DONE"))
            }.onFailure { err ->
                statusText = err.message ?: "Save failed"
                onTriggerEffect(FeedbackEffectsCatalog.find("ARCHIVE_3YR", "FAILED"))
            }
        }
    }

    val retention = remember(records) {
        LocalArchive3YrEngine.evaluateRetention(records, System.currentTimeMillis())
    }
    run {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatusMessageBox(
                tone = if (retention.ownerActionRequired) StatusMessageTone.DANGER else StatusMessageTone.INFO,
                title = suiteUiFmt(isHindi, "3-वर्षीय क्लाउड नीति (1,095 दिन): सक्रिय {0} | लोकल बैकअप आवश्यक {1}", "3-Year Cloud Policy (1,095 days): Active {0} | >3yr Archive Needed: {1}", retention.activeCloudCount, retention.expiredArchiveRequiredCount),
                message = suiteUiStr(isHindi, "ब्राउज़र की ज़रूरत नहीं — पेनड्राइव या फ़ोन की .srcarchive फ़ाइल सीधे इसी ऐप में खोलें, देखें और एडिट करें।", "No browser needed — open, inspect, and edit .srcarchive / .json files from phone or USB pendrive directly in-app."),
                modifier = Modifier.fillMaxWidth()
            )

            if (statusText.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(text = statusText, style = MaterialTheme.typography.labelMedium)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                GlassButton(
                    text = suiteUiStr(isHindi, "पुरानी फ़ाइल लोड करें", "Open Old File"),
                    leadingIcon = Icons.Default.FolderOpen,
                    onClick = { openLauncher.launch(arrayOf("application/json", "application/octet-stream", "*/*")) },
                    modifier = Modifier.weight(1f)
                )
                GlassButton(
                    text = suiteUiStr(isHindi, "लोकल सेव / एक्सपोर्ट", "Export Archive"),
                    leadingIcon = Icons.Default.Save,
                    variant = GlassButtonVariant.Secondary,
                    onClick = {
                        val safeName = schoolName.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "school" }
                        saveLauncher.launch("${safeName}_archive_3yr.srcarchive")
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            editingRecord?.let { target ->
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = suiteUiFmt(isHindi, "रिकॉर्ड संपादित करें ({0})", "Edit Archive Record ({0})", target.category),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        GlassTextField(value = editTitle, onValueChange = { editTitle = it }, label = suiteUiStr(isHindi, "शीर्षक / नाम", "Title / Name"))
                        GlassTextField(value = editSubtitle, onValueChange = { editSubtitle = it }, label = suiteUiStr(isHindi, "विवरण", "Subtitle"))
                        GlassTextField(value = editAmount, onValueChange = { editAmount = it.filter(Char::isDigit).take(7) }, label = "Amount (₹)")
                        GlassTextField(value = editNote, onValueChange = { editNote = it }, label = suiteUiStr(isHindi, "सुधार नोट", "Correction Note"), singleLine = false)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            GlassButton(
                                text = suiteUiStr(isHindi, "अपडेट करें", "Save Edit"),
                                onClick = {
                                    records = records.map {
                                        if (it.id == target.id) {
                                            it.copy(
                                                title = editTitle.trim(),
                                                subtitle = editSubtitle.trim(),
                                                amountInr = editAmount.toIntOrNull() ?: 0,
                                                payloadNote = editNote.trim()
                                            )
                                        } else it
                                    }
                                    editingRecord = null
                                    statusText = suiteUiStr(isHindi, "संपादन सहेजा — अब Export दबाकर फ़ाइल अपडेट करें।", "Edit applied in-memory — tap Export Archive to persist to file.")
                                    onTriggerEffect(FeedbackEffectsCatalog.find("ARCHIVE_3YR", "UPDATED"))
                                },
                                modifier = Modifier.weight(1f)
                            )
                            GlassButton(
                                text = suiteUiStr(isHindi, "रद्द", "Cancel"),
                                variant = GlassButtonVariant.Secondary,
                                onClick = { editingRecord = null }
                            )
                        }
                    }
                }
            }

            GlassTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = suiteUiStr(isHindi, "रिकॉर्ड खोजें...", "Search archive records..."),
                singleLine = true
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("ALL", "STUDENT", "FEE", "ATTENDANCE", "EXAM", "RECEIPT", "NOTE").forEach { cat ->
                    GlassChip(
                        label = cat,
                        selected = filterCat == cat,
                        onClick = { filterCat = cat }
                    )
                }
            }

            val visible = records.filter { rec ->
                (filterCat == "ALL" || rec.category.equals(filterCat, ignoreCase = true)) &&
                    (searchQuery.isBlank() || rec.title.contains(searchQuery, ignoreCase = true) || rec.subtitle.contains(searchQuery, ignoreCase = true))
            }
            visible.take(30).forEach { rec ->
                GlassSurface(
                    intensity = GlassIntensity.Subtle,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            editingRecord = rec
                            editTitle = rec.title
                            editSubtitle = rec.subtitle
                            editAmount = rec.amountInr.toString()
                            editNote = rec.payloadNote
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${rec.category} · ${rec.title}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            Text(rec.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (rec.payloadNote.isNotBlank()) {
                                Text(rec.payloadNote, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        Icon(Icons.Default.Edit, contentDescription = suiteUiStr(isHindi, "संपादित करें", "Edit"))
                    }
                }
            }

            HorizontalDivider()

            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = suiteUiStr(isHindi, "3-चरणीय ओनर पुष्टि (क्लाउड से >3yr डेटा हटाने से पहले)", "3-Step Owner Gate Before Cloud Prune (>3 Years)"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error
                    )
                    Text(
                        text = suiteUiFmt(
                            isHindi,
                            "1. एक्सपोर्ट किया गया: {0} · 2. SHA-256 सत्यापित: {1}",
                            "1. Exported: {0} · 2. SHA-256 Verified: {1}",
                            if (purgeGate.backupExported) suiteUiStr(isHindi, "हाँ", "YES") else suiteUiStr(isHindi, "नहीं", "NO"),
                            if (purgeGate.checksumVerified) suiteUiStr(isHindi, "हाँ", "YES") else suiteUiStr(isHindi, "नहीं", "NO")
                        ),
                        style = MaterialTheme.typography.labelMedium
                    )
                    GlassTextField(
                        value = purgeGate.typedPhrase,
                        onValueChange = { purgeGate = purgeGate.copy(typedPhrase = it) },
                        label = "Type \"${ArchivePurgeGateState.REQUIRED_CONFIRM_PHRASE}\" to confirm",
                        singleLine = true
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = purgeGate.ownerFinalConfirmed,
                            onCheckedChange = { purgeGate = purgeGate.copy(ownerFinalConfirmed = it) }
                        )
                        Text(
                            text = suiteUiStr(isHindi, "मैं ओनर पुष्टि करता हूँ कि लोकल फ़ाइल सुरक्षित है और 3 वर्ष से पुराना डेटा क्लाउड से हटाया जा सकता है।", "As Owner, I confirm my local backup is safe and >3-year cloud records may be purged to save storage."),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    GlassButton(
                        text = suiteUiStr(isHindi, "पुष्टि पूर्ण — >3yr क्लाउड क्लीनअप अनलॉक करें", "Confirm & Unlock >3yr Cloud Prune"),
                        leadingIcon = Icons.Default.CloudOff,
                        enabled = purgeGate.canPruneCloud,
                        onClick = {
                            onPruneConfirmed()
                            statusText = suiteUiStr(isHindi, "क्लाउड क्लीनअप अनुरोध ओनर पुष्टि के साथ दर्ज हुआ।", "Owner-confirmed >3yr cloud prune request recorded.")
                            onTriggerEffect(FeedbackEffectsCatalog.find("ARCHIVE_3YR", "ARCHIVED"))
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}
