package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.cloud.OfflinePrefsStore
import com.example.domain.AiChatMessage
import com.example.domain.LocalSchoolAiAssistant
import com.example.domain.i18n.suiteUiFmt
import com.example.domain.i18n.suiteUiStr
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.feedback.LocalFeedbackController
import com.example.ui.theme.AppTheme
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiHelperScreen(
    uiState: SchoolUiState,
    onBack: () -> Unit,
    onOpenPaperStudio: () -> Unit = {},
    onOpenMessenger: () -> Unit = {},
    onOpenUpiQr: () -> Unit = {},
    onOpenFees: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val feedback = LocalFeedbackController.current
    val colors = AppTheme.colors
    val isHindi = uiState.phase10HindiLabels
    val offlinePrefs = remember(context) { OfflinePrefsStore(context) }
    val orgId = uiState.activeOrgId
    val userId = uiState.currentMember?.uid?.ifBlank { "local" } ?: "local"
    val env = rememberActiveInstitutionEnvironment(uiState)
    val schoolName = uiState.activeSchool.name.ifBlank { "Campus" }
    val schoolClasses = remember(uiState.schoolClasses, uiState.activeSchool.id) {
        uiState.schoolClasses.filter { it.schoolId == uiState.activeSchool.id }
    }
    val studentCount = remember(uiState.allStudents, uiState.activeSchool.id) {
        uiState.allStudents.count { it.schoolId == uiState.activeSchool.id }
    }
    val homeKpi = remember(uiState) { uiState.buildHomeDailyWorkSnapshot().kpi }

    var messages by remember(userId, orgId) {
        mutableStateOf(offlinePrefs.loadAiChatHistory(userId, orgId))
    }
    var prompt by remember { mutableStateOf("") }

    fun submitPrompt(raw: String) {
        val clean = raw.trim()
        if (clean.isBlank()) return
        val now = System.currentTimeMillis()
        val userMsg = AiChatMessage(id = UUID.randomUUID().toString().take(8), isUser = true, text = clean, timestampMs = now)
        val replyText = LocalSchoolAiAssistant.answerQuery(
            query = clean,
            environment = env,
            schoolName = schoolName,
            studentCount = studentCount,
            classCount = schoolClasses.size,
            receiptCount = uiState.feeReceipts.size,
            pendingDuesRupees = homeKpi.totalDuesRs
        )
        val aiMsg = AiChatMessage(id = UUID.randomUUID().toString().take(8), isUser = false, text = replyText, timestampMs = now + 1)
        val updated = (messages + userMsg + aiMsg).takeLast(50)
        messages = updated
        offlinePrefs.saveAiChatHistory(userId, orgId, updated)
        prompt = ""
    }

    val suggestedPrompts = listOf(
        suiteUiStr(isHindi, "बकाया फ़ीस का सारांश", "Fee dues summary"),
        suiteUiStr(isHindi, "छात्र व कक्षा जानकारी", "Student & class overview"),
        suiteUiStr(isHindi, "कोचिंग व बैच सेटअप", "Coaching & batch mode"),
        suiteUiStr(isHindi, "वीडियो कॉल व लाइव क्लास", "Live class & video calls"),
        suiteUiStr(isHindi, "UPI व पेमेंट स्लिप", "UPI fee slip setup"),
        suiteUiStr(isHindi, "ऑफ़लाइन टूल्स व क्विज़", "Offline tools & quiz")
    )

    GlassBackdropCanvas(modifier = modifier.fillMaxSize().testTag("ai_helper_screen")) {
        Column(modifier = Modifier.fillMaxSize().imePadding()) {
            GlassTopBar(
                title = suiteUiStr(isHindi, "AI सहायक", "AI Helper"),
                subtitle = suiteUiStr(isHindi, "ऑन-डिवाइस स्कूल सहायता", "On-device school assistant"),
                onNavigationClick = onBack,
                navigationContentDescription = suiteUiStr(isHindi, "वापस", "Back"),
                actions = {
                    IconButton(onClick = onOpenPaperStudio) {
                        Icon(
                            imageVector = Icons.Default.Description,
                            contentDescription = suiteUiStr(isHindi, "AI पेपर स्टूडियो", "AI Paper Studio")
                        )
                    }
                    if (messages.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                messages = emptyList()
                                offlinePrefs.saveAiChatHistory(userId, orgId, emptyList())
                                feedback.showInfo(suiteUiStr(isHindi, "नई चैट शुरू की गई।", "Started a new chat."))
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = suiteUiStr(isHindi, "चैट साफ़ करें", "Clear chat")
                            )
                        }
                    }
                }
            )

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(vertical = 12.dp)
            ) {
                if (messages.isEmpty()) {
                    item {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .background(colors.primaryAccent.copy(alpha = 0.2f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = colors.primaryAccent)
                                    }
                                    Column {
                                        Text(
                                            suiteUiStr(isHindi, "मैं आपकी क्या मदद करूँ?", "How can I help today?"),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            suiteUiFmt(
                                                isHindi,
                                                "{0} छात्र · {1} कक्षाएँ · बकाया ₹{2}",
                                                "{0} students · {1} classes · Dues ₹{2}",
                                                studentCount,
                                                schoolClasses.size,
                                                homeKpi.totalDuesRs
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textSecondary
                                        )
                                    }
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    suggestedPrompts.forEach { idea ->
                                        GlassChip(
                                            label = idea,
                                            selected = false,
                                            leadingIcon = Icons.Default.AutoAwesome,
                                            onClick = { submitPrompt(idea) }
                                        )
                                    }
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    GlassButton(
                                        text = suiteUiStr(isHindi, "AI पेपर स्टूडियो खोलें", "Open Paper Studio"),
                                        variant = GlassButtonVariant.Secondary,
                                        onClick = onOpenPaperStudio
                                    )
                                    GlassButton(
                                        text = suiteUiStr(isHindi, "मैसेंजर खोलें", "Open Messenger"),
                                        variant = GlassButtonVariant.Secondary,
                                        onClick = onOpenMessenger
                                    )
                                    if (uiState.canViewFees) {
                                        GlassButton(
                                            text = suiteUiStr(isHindi, "UPI QR", "UPI QR"),
                                            variant = GlassButtonVariant.Secondary,
                                            onClick = onOpenUpiQr
                                        )
                                        GlassButton(
                                            text = suiteUiStr(isHindi, "फ़ीस डेस्क", "Fee Desk"),
                                            variant = GlassButtonVariant.Secondary,
                                            onClick = onOpenFees
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    items(messages, key = { it.id }) { msg ->
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = if (msg.isUser) Alignment.End else Alignment.Start
                        ) {
                            Surface(
                                color = if (msg.isUser) colors.primaryAccent.copy(alpha = 0.22f) else colors.solidSurface,
                                shape = RoundedCornerShape(AppTheme.radii.lg),
                                modifier = Modifier.widthIn(max = 310.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (!msg.isUser) {
                                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                                        }
                                        Text(
                                            text = if (msg.isUser) suiteUiStr(isHindi, "आप", "You") else suiteUiStr(isHindi, "AI सहायक", "AI Helper"),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (msg.isUser) colors.textPrimary else colors.primaryAccent
                                        )
                                    }
                                    Text(text = msg.text, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                                    if (!msg.isUser) {
                                        GlassChip(
                                            label = suiteUiStr(isHindi, "कॉपी", "Copy"),
                                            selected = false,
                                            leadingIcon = Icons.Default.ContentCopy,
                                            onClick = {
                                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                cm?.setPrimaryClip(ClipData.newPlainText("AI Reply", msg.text))
                                                feedback.showSuccess(suiteUiStr(isHindi, "उत्तर कॉपी किया गया।", "Reply copied."))
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Surface(
                color = colors.solidSurface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GlassTextField(
                            value = prompt,
                            onValueChange = { prompt = it.take(400) },
                            label = suiteUiStr(isHindi, "स्कूल, फ़ीस या क्लास के बारे में पूछें…", "Ask anything about your school…"),
                            singleLine = false,
                            maxLines = 3,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { submitPrompt(prompt) },
                            modifier = Modifier.testTag("ai_helper_send_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = suiteUiStr(isHindi, "पूछें", "Send"),
                                tint = colors.primaryAccent
                            )
                        }
                    }
                    Text(
                        text = suiteUiStr(isHindi, "यह ऑन-डिवाइस सहायक आपके सिंक किए गए स्कूल डेटा से उत्तर देता है। प्रश्न-पत्र बनाने के लिए पेपर स्टूडियो खोलें।", "On-device assistant using your synced school data. Open Paper Studio for BYOK AI."),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }
            }
        }
    }
}
