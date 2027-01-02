package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.print.PrintAttributes
import android.print.PrintManager
import android.provider.OpenableColumns
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.AiConnectorPrefsStore
import com.example.data.AiErpConnectorClient
import com.example.domain.AiErpConnectorEngine
import com.example.domain.AiPaperAction
import com.example.domain.AiProvider
import com.example.domain.ExamModuleType
import com.example.domain.FeedbackEffectSpec
import com.example.domain.FeedbackEffectsCatalog
import com.example.domain.PaperPrintLayout
import com.example.domain.PaperStudioRequest
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassSheet
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import kotlinx.coroutines.launch
import com.example.domain.i18n.suiteUiStr
import com.example.domain.i18n.suiteUiFmt

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AiConnectorAndPaperStudioSheet(
    schoolName: String,
    schoolAddress: String = "",
    sessionLabel: String = "2026-27",
    isHindi: Boolean,
    onTriggerEffect: (FeedbackEffectSpec) -> Unit = {},
    onDismiss: () -> Unit
) {
    GlassSheet(
        onDismissRequest = onDismiss,
        title = suiteUiStr(isHindi, "AI ERP कनेक्टर व A4 पेपर स्टूडियो", "AI ERP Connector & A4 Paper Studio")
    ) {
        AiConnectorAndPaperStudioContent(
            schoolName = schoolName,
            schoolAddress = schoolAddress,
            sessionLabel = sessionLabel,
            isHindi = isHindi,
            onTriggerEffect = onTriggerEffect
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiConnectorAndPaperStudioContent(
    schoolName: String,
    schoolAddress: String = "",
    sessionLabel: String = "2026-27",
    isHindi: Boolean,
    onTriggerEffect: (FeedbackEffectSpec) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember(context) { AiConnectorPrefsStore(context) }

    var activeTab by remember { mutableIntStateOf(1) } // 0=Connector, 1=Paper Studio, 2=A4 Print
    var provider by remember { mutableStateOf(prefs.getSelectedProvider()) }
    var apiKeyDraft by remember(provider) { mutableStateOf(prefs.getApiKey(provider)) }
    var modelDraft by remember(provider) { mutableStateOf(prefs.getModel(provider)) }

    var examModule by remember { mutableStateOf(ExamModuleType.UNIT_1) }
    var classOrBatch by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf("") }
    var maxMarksText by remember { mutableStateOf(examModule.defaultMarks.toString()) }
    var durationText by remember { mutableStateOf(examModule.defaultMinutes.toString()) }
    var schoolLogoLabel by remember {
        mutableStateOf(
            com.example.domain.computeMonogramInitials(schoolName, fallback = "SC", singleWordMaxClusters = 2)
        )
    }
    var syllabusText by remember { mutableStateOf("") }
    var roughNotesText by remember { mutableStateOf("") }
    var attachedNames by remember { mutableStateOf<List<String>>(emptyList()) }
    var paperAction by remember { mutableStateOf(AiPaperAction.GENERATE) }
    var printLayout by remember { mutableStateOf(PaperPrintLayout.ONE_PER_A4) }
    var paperOutput by remember { mutableStateOf("") }
    var isBusy by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf("") }

    val attachLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val display = runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            }.getOrNull() ?: (uri.lastPathSegment ?: "document")
            if (display !in attachedNames) {
                attachedNames = attachedNames + display
                onTriggerEffect(FeedbackEffectsCatalog.find("EXAM_PAPER", "SAVED"))
            }
        }
    }

    val currentRequest = PaperStudioRequest(
        schoolName = schoolName,
        schoolAddress = schoolAddress,
        schoolLogoLabel = schoolLogoLabel,
        sessionLabel = sessionLabel,
        examModule = examModule,
        classOrBatch = classOrBatch,
        subject = subject,
        maxMarks = maxMarksText.toIntOrNull()?.coerceIn(1, 500) ?: examModule.defaultMarks,
        durationMinutes = durationText.toIntOrNull()?.coerceIn(10, 300) ?: examModule.defaultMinutes,
        languageLabel = suiteUiStr(isHindi, "Hindi / English", "English"),
        syllabusText = syllabusText,
        roughNotesText = roughNotesText,
        attachedFileNames = attachedNames,
        layout = printLayout,
        action = paperAction
    )
    run {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GlassChip(
                    label = suiteUiStr(isHindi, "AI कनेक्टर", "AI Connector"),
                    selected = activeTab == 0,
                    leadingIcon = Icons.Default.Key,
                    onClick = { activeTab = 0 }
                )
                GlassChip(
                    label = suiteUiStr(isHindi, "पेपर स्टूडियो", "Paper Studio"),
                    selected = activeTab == 1,
                    leadingIcon = Icons.Default.AutoAwesome,
                    onClick = { activeTab = 1 }
                )
                GlassChip(
                    label = suiteUiStr(isHindi, "A4 प्रिंट लेआउट", "A4 Print Layout"),
                    selected = activeTab == 2,
                    leadingIcon = Icons.Default.Print,
                    onClick = { activeTab = 2 }
                )
            }

            if (statusMessage.isNotBlank()) {
                StatusMessageBox(
                    tone = StatusMessageTone.INFO,
                    message = statusMessage,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            HorizontalDivider()

            when (activeTab) {
                0 -> {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = suiteUiStr(isHindi, "अपना AI प्रदाता चुनें (BYOK — सुरक्षित)", "Connect Your AI Provider (BYOK)"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = suiteUiStr(isHindi, "कोई API key हार्डकोड नहीं है; key केवल इसी डिवाइस पर रहती है और साइन-आउट पर हट जाती है। बिना key के भी 'Copy Prompt' से Claude / ChatGPT / Gemini का उपयोग हो सकता है।", "No API keys are hardcoded. Keys stay strictly on-device and wipe on sign-out. You can also use Copy Prompt for free without an API key."),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                AiProvider.entries.forEach { option ->
                                    GlassChip(
                                        label = option.displayName,
                                        selected = provider == option,
                                        onClick = {
                                            provider = option
                                            prefs.setSelectedProvider(option)
                                        }
                                    )
                                }
                            }
                            GlassTextField(
                                value = modelDraft,
                                onValueChange = { modelDraft = it },
                                label = suiteUiStr(isHindi, "मॉडल आईडी", "Model ID"),
                                singleLine = true
                            )
                            GlassTextField(
                                value = apiKeyDraft,
                                onValueChange = { apiKeyDraft = it },
                                label = suiteUiFmt(isHindi, "{0} API कुंजी ({1})", "{0} API Key ({1})", provider.displayName, AiErpConnectorClient.maskKey(prefs.getApiKey(provider))),
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                GlassButton(
                                    text = suiteUiStr(isHindi, "कनेक्टर सहेजें", "Save Connector"),
                                    onClick = {
                                        prefs.setSelectedProvider(provider)
                                        prefs.setModel(provider, modelDraft)
                                        prefs.setApiKey(provider, apiKeyDraft)
                                        statusMessage = "${provider.displayName} saved locally."
                                        onTriggerEffect(FeedbackEffectsCatalog.find("AI_CONNECTOR", "LINKED"))
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                GlassButton(
                                    text = suiteUiStr(isHindi, "हटाएं", "Clear Key"),
                                    variant = GlassButtonVariant.Secondary,
                                    onClick = {
                                        apiKeyDraft = ""
                                        prefs.setApiKey(provider, "")
                                        statusMessage = "${provider.displayName} key cleared."
                                        onTriggerEffect(FeedbackEffectsCatalog.find("AI_CONNECTOR", "DELETED"))
                                    }
                                )
                            }
                        }
                    }
                }

                1 -> {
                    Text(
                        text = suiteUiStr(isHindi, "परीक्षा मॉड्यूल चुनें", "Exam Module"),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ExamModuleType.entries.forEach { mod ->
                            GlassChip(
                                label = suiteUiStr(isHindi, mod.labelHi, mod.labelEn),
                                selected = examModule == mod,
                                onClick = {
                                    examModule = mod
                                    maxMarksText = mod.defaultMarks.toString()
                                    durationText = mod.defaultMinutes.toString()
                                }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        GlassTextField(value = classOrBatch, onValueChange = { classOrBatch = it }, label = suiteUiStr(isHindi, "कक्षा / बैच", "Class / Batch"), modifier = Modifier.weight(1f))
                        GlassTextField(value = subject, onValueChange = { subject = it }, label = suiteUiStr(isHindi, "विषय", "Subject"), modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        GlassTextField(value = maxMarksText, onValueChange = { maxMarksText = it.filter(Char::isDigit).take(3) }, label = suiteUiStr(isHindi, "पूर्णांक", "Max Marks"), modifier = Modifier.weight(1f))
                        GlassTextField(value = durationText, onValueChange = { durationText = it.filter(Char::isDigit).take(3) }, label = suiteUiStr(isHindi, "समय (मि.)", "Minutes"), modifier = Modifier.weight(1f))
                    }
                    GlassTextField(value = schoolLogoLabel, onValueChange = { schoolLogoLabel = it.take(4) }, label = suiteUiStr(isHindi, "लोगो अक्षर (अधिकतम 4)", "Logo Monogram (max 4)"), modifier = Modifier.fillMaxWidth())
                    Text(
                        text = suiteUiStr(isHindi, "AI कार्य चुनें", "AI Paper Action"),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        AiPaperAction.entries.forEach { act ->
                            GlassChip(
                                label = suiteUiStr(isHindi, act.labelHi, act.labelEn),
                                selected = paperAction == act,
                                onClick = { paperAction = act }
                            )
                        }
                    }
                    GlassTextField(
                        value = syllabusText,
                        onValueChange = { syllabusText = it.take(1500) },
                        label = suiteUiStr(isHindi, "सिलेबस / अध्याय जोड़ें", "Syllabus / Chapters"),
                        singleLine = false
                    )
                    com.example.voice.VoiceInput(isHindi) { roughNotesText = com.example.voice.appendDictation(roughNotesText, it).take(3000) }
                    GlassTextField(
                        value = roughNotesText,
                        onValueChange = { roughNotesText = it.take(3000) },
                        label = suiteUiStr(isHindi, "रफ़ पेपर / किताब टेक्स्ट / ड्राफ्ट पेस्ट करें", "Rough notes / book text / teacher draft"),
                        singleLine = false
                    )
                    GlassButton(
                        text = suiteUiFmt(isHindi, "फ़ोटो / PDF / डॉक संलग्न करें ({0})", "Attach Photo / PDF / Book ({0})", attachedNames.size),
                        variant = GlassButtonVariant.Secondary,
                        leadingIcon = Icons.Default.AttachFile,
                        onClick = { attachLauncher.launch(arrayOf("image/*", "application/pdf", "text/*")) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (attachedNames.isNotEmpty()) {
                        Text(
                            text = attachedNames.joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        GlassButton(
                            text = if (isBusy) suiteUiStr(isHindi, "कार्य जारी…", "Working...") else "${provider.displayName.substringBefore(" ")} Run",
                            leadingIcon = Icons.Default.AutoAwesome,
                            enabled = !isBusy,
                            onClick = {
                                val prompt = AiErpConnectorEngine.buildPrompt(currentRequest)
                                val key = prefs.getApiKey(provider)
                                if (key.isBlank()) {
                                    activeTab = 0
                                    statusMessage = suiteUiStr(isHindi, "कृपया पहले API key जोड़ें या 'Copy Prompt' उपयोग करें।", "Add your API key first or use Copy Prompt.")
                                    onTriggerEffect(FeedbackEffectsCatalog.find("AI_CONNECTOR", "REMINDER_DUE"))
                                } else {
                                    isBusy = true
                                    scope.launch {
                                        AiErpConnectorClient.generateText(provider, key, prefs.getModel(provider), prompt)
                                            .onSuccess { text ->
                                                paperOutput = text
                                                activeTab = 2
                                                statusMessage = suiteUiStr(isHindi, "पेपर तैयार हो गया!", "Question paper ready!")
                                                onTriggerEffect(FeedbackEffectsCatalog.find("EXAM_PAPER", "GENERATED"))
                                            }
                                            .onFailure { err ->
                                                statusMessage = err.message ?: "Request failed"
                                                onTriggerEffect(FeedbackEffectsCatalog.find("EXAM_PAPER", "FAILED"))
                                            }
                                        isBusy = false
                                    }
                                }
                            }
                        )
                        GlassButton(
                            text = suiteUiStr(isHindi, "प्रॉम्प्ट कॉपी", "Copy Prompt"),
                            variant = GlassButtonVariant.Secondary,
                            leadingIcon = Icons.Default.ContentCopy,
                            onClick = {
                                val prompt = AiErpConnectorEngine.buildPrompt(currentRequest)
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("ERP Paper Prompt", prompt))
                                statusMessage = suiteUiStr(isHindi, "प्रॉम्प्ट कॉपी हुआ — किसी भी AI में पेस्ट करें।", "Prompt copied! Paste into Claude, ChatGPT, or Gemini.")
                                onTriggerEffect(FeedbackEffectsCatalog.find("EXAM_PAPER", "SENT"))
                            }
                        )
                    }
                }

                else -> {
                    Text(
                        text = suiteUiStr(isHindi, "A4 पेज प्रिंट विकल्प", "A4 Print Layout"),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PaperPrintLayout.entries.forEach { layout ->
                            GlassChip(
                                label = suiteUiStr(isHindi, layout.labelHi, layout.labelEn),
                                selected = printLayout == layout,
                                onClick = { printLayout = layout }
                            )
                        }
                    }
                    com.example.voice.VoiceInput(isHindi) { paperOutput = com.example.voice.appendDictation(paperOutput, it) }
                    GlassTextField(
                        value = paperOutput,
                        onValueChange = { paperOutput = it },
                        label = suiteUiStr(isHindi, "पेपर टेक्स्ट (यहाँ एडिट या पेस्ट करें)", "Final Paper Body (edit or paste AI result here)"),
                        singleLine = false
                    )
                    GlassButton(
                        text = suiteUiStr(isHindi, "A4 प्रिंट / PDF सेव करें", "Print A4 / Save as PDF"),
                        leadingIcon = Icons.Default.Print,
                        onClick = {
                            val html = AiErpConnectorEngine.buildA4PrintHtml(currentRequest, paperOutput, isHindi = isHindi)
                            printHtmlViaAndroid(context, "${examModule.wireValue}_${subject.ifBlank { "Paper" }}", html, printLayout == PaperPrintLayout.TWO_PER_A4)
                            statusMessage = suiteUiFmt(
                                isHindi,
                                "प्रिंट प्रीव्यू खुल रहा है ({0})।",
                                "Opening A4 Print Preview ({0}).",
                                suiteUiStr(isHindi, printLayout.labelHi, printLayout.labelEn)
                            )
                            onTriggerEffect(FeedbackEffectsCatalog.find("EXAM_PAPER", "PRINTED"))
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    GlassButton(
                        text = suiteUiStr(isHindi, "HTML शेयर करें", "Share Paper HTML"),
                        variant = GlassButtonVariant.Secondary,
                        leadingIcon = Icons.Default.Share,
                        onClick = {
                            val html = AiErpConnectorEngine.buildA4PrintHtml(currentRequest, paperOutput, isHindi = isHindi)
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/html"
                                putExtra(Intent.EXTRA_SUBJECT, "${schoolName} - ${examModule.labelEn}")
                                putExtra(Intent.EXTRA_TEXT, html)
                            }
                            runCatching { context.startActivity(Intent.createChooser(send, null)) }
                                .onSuccess {
                                    onTriggerEffect(FeedbackEffectsCatalog.find("EXAM_PAPER", "EXPORTED"))
                                }
                                .onFailure {
                                    statusMessage = suiteUiStr(isHindi, "शेयर करने के लिए कोई ऐप उपलब्ध नहीं है।", "No app available to share paper HTML.")
                                }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

private fun printHtmlViaAndroid(
    context: Context,
    jobName: String,
    html: String,
    landscape: Boolean
) {
    runCatching {
        val webView = WebView(context).apply {
            settings.javaScriptEnabled = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
        }
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String) {
                val pm = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
                val adapter = view.createPrintDocumentAdapter(jobName)
                val attrs = PrintAttributes.Builder()
                    .setMediaSize(
                        if (landscape) PrintAttributes.MediaSize.ISO_A4.asLandscape()
                        else PrintAttributes.MediaSize.ISO_A4
                    )
                    .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                    .build()
                pm.print(jobName, adapter, attrs)
            }
        }
        webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
    }
}
