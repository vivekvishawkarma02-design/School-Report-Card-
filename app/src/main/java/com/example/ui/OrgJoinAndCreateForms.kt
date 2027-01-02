package com.example.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import com.example.domain.InstitutionEnvironment
import com.example.domain.SuiteFeatureModule
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassScrollableTabStrip
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.theme.AppTheme
import com.example.ui.theme.calmEnterOnce
import com.example.util.ImageUtils
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import com.example.domain.OrgCodeGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// =============================================================================
// 3. CREATE ORGANISATION SCREEN (Live code check + First School + <150 KB logo)
// =============================================================================
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateOrganisationScreen(
    state: OrgSessionUiState,
    defaultEmail: String,
    onCheckCode: (String) -> Unit,
    onSubmit: (
        orgName: String,
        orgCode: String,
        contactMobile: String,
        contactEmail: String,
        schoolName: String,
        schoolAddress: String,
        schoolMobile: String,
        schoolEmail: String,
        schoolLogoBase64: String
    ) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onGenerateCode: (() -> Unit)? = null,
    onSubmitWithEnvironment: ((
        orgName: String,
        orgCode: String,
        contactMobile: String,
        contactEmail: String,
        schoolName: String,
        schoolAddress: String,
        schoolMobile: String,
        schoolEmail: String,
        schoolLogoBase64: String,
        institutionEnvironment: InstitutionEnvironment
    ) -> Unit)? = null,
    onSubmitWithConfig: ((
        orgName: String,
        orgCode: String,
        contactMobile: String,
        contactEmail: String,
        schoolName: String,
        schoolAddress: String,
        schoolMobile: String,
        schoolEmail: String,
        schoolLogoBase64: String,
        institutionEnvironment: InstitutionEnvironment,
        enabledModules: Set<SuiteFeatureModule>
    ) -> Unit)? = null,
    isHindi: Boolean? = null
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val resolvedIsHindi = isHindi ?: remember(context) {
        com.example.data.cloud.OfflinePrefsStore(context.applicationContext).getHindiLabelsEnabled()
    }
    val scope = rememberCoroutineScope()
    val colors = AppTheme.colors

    var orgName by remember { mutableStateOf("") }
    var institutionEnvironment by remember { mutableStateOf(InstitutionEnvironment.SCHOOL) }
    var enabledModules by remember {
        mutableStateOf(SuiteFeatureModule.defaultModulesFor(InstitutionEnvironment.SCHOOL))
    }
    var fallbackGeneratedCode by remember { mutableStateOf("") }
    var contactMobile by remember { mutableStateOf("") }
    var contactEmail by remember { mutableStateOf(defaultEmail) }

    var schoolName by remember { mutableStateOf("") }
    var schoolAddress by remember { mutableStateOf("") }
    var schoolMobile by remember { mutableStateOf("") }
    var schoolEmail by remember { mutableStateOf(defaultEmail) }
    var schoolLogoBase64 by remember { mutableStateOf("") }
    var logoInfoText by remember {
        mutableStateOf(
            com.example.domain.i18n.suiteUiStr(
                resolvedIsHindi,
                "कोई लोगो नहीं चुना गया (वैकल्पिक, 150 KB से कम में स्वतः आकार)",
                "No logo chosen (optional, auto-resized under 150 KB)"
            )
        )
    }

    LaunchedEffect(Unit) {
        if (onGenerateCode != null) {
            onGenerateCode()
        } else if (fallbackGeneratedCode.isBlank()) {
            val generated = OrgCodeGenerator.generateOrgCode()
            fallbackGeneratedCode = generated
            onCheckCode(OrgCodeGenerator.storageId(generated))
        }
    }

    val logoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val encoded = withContext(Dispatchers.IO) {
                    ImageUtils.encodeUriToBase64Under150Kb(context, uri)
                }
                if (encoded != null) {
                    schoolLogoBase64 = encoded
                    val kb = (ImageUtils.estimateDecodedBytes(encoded) / 1024).coerceAtLeast(1)
                    logoInfoText = com.example.domain.i18n.suiteUiFmt(
                        resolvedIsHindi,
                        "लोगो तैयार (~{0} KB, 150 KB सीमा के भीतर)",
                        "Logo ready (~{0} KB, under 150 KB limit)",
                        kb
                    )
                } else {
                    logoInfoText = com.example.domain.i18n.suiteUiStr(
                        resolvedIsHindi,
                        "चयनित छवि लोड नहीं हो सकी",
                        "Could not load selected image"
                    )
                }
            }
        }
    }

    val reservedStorageId = when (val c = state.codeCheckState) {
        is OrgCodeCheckState.Available -> c.normalized
        else -> ""
    }
    val displayedOrgCode = when (val c = state.codeCheckState) {
        is OrgCodeCheckState.Available -> OrgCodeGenerator.displayCode(c.normalized)
        is OrgCodeCheckState.Checking -> OrgCodeGenerator.displayCode(c.normalized)
        is OrgCodeCheckState.Taken -> OrgCodeGenerator.displayCode(c.normalized)
        else -> fallbackGeneratedCode.ifBlank { "--------" }
    }
    val isCheckingCode = state.codeCheckState is OrgCodeCheckState.Checking
    val isCodeAvailable = state.codeCheckState is OrgCodeCheckState.Available
    val canSubmit = !state.isSubmitting &&
        orgName.trim().length >= 2 &&
        isCodeAvailable &&
        schoolName.trim().isNotEmpty()

    val codeCheckSupportText = when (val c = state.codeCheckState) {
        OrgCodeCheckState.Idle -> com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "सिस्टम द्वारा बनाया गया 8-अक्षरों का कोड (मैनुअल बदलाव नहीं)।", "System-generated 8-character code (cannot be edited manually).")
        is OrgCodeCheckState.Checking -> com.example.domain.i18n.suiteUiFmt(resolvedIsHindi, "{0} की उपलब्धता जाँची जा रही है…", "Checking availability for {0}…", OrgCodeGenerator.displayCode(c.normalized))
        is OrgCodeCheckState.Available -> com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "उपलब्ध — बनने के बाद स्टाफ़ के साथ साझा करने के लिए तैयार।", "Available — ready to share with staff after creation.")
        is OrgCodeCheckState.Taken -> com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "कोड पहले से उपयोग में है। दूसरा बन रहा है…", "Code already in use. Generating another…")
        is OrgCodeCheckState.Invalid -> c.reason
        is OrgCodeCheckState.Error -> c.message
    }
    val codeCheckIsError = state.codeCheckState is OrgCodeCheckState.Taken ||
        state.codeCheckState is OrgCodeCheckState.Invalid ||
        state.codeCheckState is OrgCodeCheckState.Error

    GlassBackdropCanvas(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassSurface(
                shape = RectangleShape,
                intensity = GlassIntensity.Prominent,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(
                            WindowInsets.statusBars
                                .union(WindowInsets.displayCutout)
                                .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                        )
                        .padding(horizontal = 8.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("create_org_back")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "वापस जाएँ", "Back"),
                            tint = colors.textPrimary
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        AdaptiveTitleText(
                            text = com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "नया संगठन बनाएँ", "Create Organisation"),
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.primaryAccent
                        )
                        Text(
                            text = com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "आपको पूर्ण अधिकार के साथ संगठन मालिक बनाया जाएगा", "You will become the Owner with full access"),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .windowInsetsPadding(
                        WindowInsets.navigationBars
                            .union(WindowInsets.displayCutout)
                            .union(WindowInsets.ime)
                            .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                    )
                    .padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 44.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (!state.isOnline) {
                    OfflineActionNoticeBanner(
                        message = com.example.domain.i18n.suiteUiStr(
                            resolvedIsHindi,
                            "संगठन बनाने और अद्वितीय संगठन कोड आरक्षित करने के लिए इंटरनेट कनेक्शन आवश्यक है।",
                            "Creating an organisation and reserving a unique Organisation Code requires an internet connection."
                        )
                    )
                }

                if (state.errorMessage != null) {
                    StatusMessageBox(
                        tone = StatusMessageTone.DANGER,
                        message = state.errorMessage
                    )
                }

                // Section 0: Institution Mode (School vs Coaching)
                GlassCard(modifier = Modifier.fillMaxWidth().calmEnterOnce(index = 0)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        AdaptiveTitleText(
                            text = com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "संस्थान मोड / सेटअप प्रकार", "Institution Mode / Setup Type"),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.primaryAccent
                        )
                        Text(
                            text = when (institutionEnvironment) {
                                InstitutionEnvironment.COACHING ->
                                    com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "कोचिंग सेंटर के लिए: बैच, प्रतियोगी परीक्षा ट्रैक, टेस्ट सीरीज़ रैंक, DPP व किस्त फ़ीस।", "Tailored for Coaching Centres: batches, JEE/NEET/competitive tracks, test series ranks, DPP & installment fees.")
                                InstitutionEnvironment.ACADEMY ->
                                    com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "एकेडमिक संस्थान के लिए: प्रोग्राम, सेमेस्टर, लैब मूल्यांकन, ट्रांसक्रिप्ट व मॉड्यूलर समय-सारणी।", "Tailored for Academic Institutes: programs, semester divisions, lab evaluations, transcripts & modular schedules.")
                                InstitutionEnvironment.SCHOOL ->
                                    com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "K-12 स्कूलों के लिए: कक्षाएँ, सेक्शन, हाउस/क्लब, उपस्थिति व आधिकारिक रिपोर्ट कार्ड।", "Tailored for K-12 Schools: classes, sections, houses/clubs, attendance & official report cards.")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            InstitutionEnvironment.entries.forEach { env ->
                                GlassChip(
                                    label = com.example.domain.i18n.suiteUiStr(resolvedIsHindi, env.labelHi, env.labelEn),
                                    selected = institutionEnvironment == env,
                                    enabled = !state.isSubmitting,
                                    onClick = {
                                        institutionEnvironment = env
                                        enabledModules = SuiteFeatureModule.defaultModulesFor(env)
                                    },
                                    modifier = Modifier.testTag("create_org_env_${env.wireValue}")
                                )
                            }
                        }
                        Text(
                            text = com.example.domain.i18n.suiteUiFmt(resolvedIsHindi, "सक्रिय मॉड्यूल चुनें ({0}/{1}):", "Customize Active Modules ({0}/{1}):", enabledModules.size, SuiteFeatureModule.entries.size),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.primaryAccent
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SuiteFeatureModule.entries.forEach { mod ->
                                val isOn = mod in enabledModules
                                GlassChip(
                                    label = com.example.domain.i18n.suiteUiStr(resolvedIsHindi, mod.labelHi, mod.labelEn),
                                    selected = isOn,
                                    enabled = !state.isSubmitting,
                                    onClick = {
                                        enabledModules = if (isOn && enabledModules.size > 1) {
                                            enabledModules - mod
                                        } else {
                                            enabledModules + mod
                                        }
                                    },
                                    modifier = Modifier.testTag("create_org_mod_${mod.wireKey}")
                                )
                            }
                        }
                    }
                }

                // Section 1: Organisation Details
                GlassCard(modifier = Modifier.fillMaxWidth().calmEnterOnce(index = 0)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        AdaptiveTitleText(
                            text = com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "1. संगठन विवरण", "1. Organisation Details"),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.primaryAccent
                        )
                        GlassTextField(
                            value = orgName,
                            onValueChange = { orgName = it },
                            enabled = !state.isSubmitting,
                            label = com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "संगठन का नाम *", "Organisation Name *"),
                            placeholder = com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "जैसे: आपका विद्यालय संगठन", "e.g. Your School Organisation"),
                            singleLine = true,
                            modifier = Modifier.testTag("create_org_name_input")
                        )
                        Surface(
                            shape = RoundedCornerShape(AppTheme.radii.md),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (codeCheckIsError) colors.negativeAmount else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "संगठन कोड (स्वतः निर्मित)", "Organisation Code (auto-generated)"),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.textSecondary
                                )
                                Text(
                                    text = displayedOrgCode,
                                    style = MaterialTheme.typography.headlineMedium.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 2.sp
                                    ),
                                    color = colors.primaryAccent,
                                    modifier = Modifier.testTag("create_org_code_display")
                                )
                                Text(
                                    text = codeCheckSupportText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (codeCheckIsError) colors.negativeAmount else if (isCodeAvailable) colors.positiveAmount else colors.textSecondary
                                )
                                GlassButton(
                                    text = com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "दूसरा कोड बनाएँ", "Generate Another Code"),
                                    onClick = {
                                        if (onGenerateCode != null) {
                                            onGenerateCode()
                                        } else {
                                            val generated = OrgCodeGenerator.generateOrgCode()
                                            fallbackGeneratedCode = generated
                                            onCheckCode(OrgCodeGenerator.storageId(generated))
                                        }
                                    },
                                    enabled = !state.isSubmitting && !isCheckingCode,
                                    variant = GlassButtonVariant.Secondary,
                                    leadingIcon = Icons.Default.Refresh,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("create_org_regenerate_code_button")
                                )
                            }
                        }
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            if (maxWidth >= 460.dp) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        GlassTextField(
                                            value = contactMobile,
                                            onValueChange = { contactMobile = it.take(40) },
                                            enabled = !state.isSubmitting,
                                            label = com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "संपर्क मोबाइल", "Contact Mobile"),
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                            singleLine = true
                                        )
                                    }
                                    Box(modifier = Modifier.weight(1f)) {
                                        GlassTextField(
                                            value = contactEmail,
                                            onValueChange = { contactEmail = it.take(160) },
                                            enabled = !state.isSubmitting,
                                            label = com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "संपर्क ईमेल", "Contact Email"),
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                            singleLine = true
                                        )
                                    }
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    GlassTextField(
                                        value = contactMobile,
                                        onValueChange = { contactMobile = it.take(40) },
                                        enabled = !state.isSubmitting,
                                        label = com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "संपर्क मोबाइल", "Contact Mobile"),
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                        singleLine = true
                                    )
                                    GlassTextField(
                                        value = contactEmail,
                                        onValueChange = { contactEmail = it.take(160) },
                                        enabled = !state.isSubmitting,
                                        label = com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "संपर्क ईमेल", "Contact Email"),
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                        singleLine = true
                                    )
                                }
                            }
                        }
                    }
                }

                // Section 2: First School / Coaching Details
                GlassCard(modifier = Modifier.fillMaxWidth().calmEnterOnce(index = 1)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        val envTitle = when (institutionEnvironment) {
                            InstitutionEnvironment.COACHING -> com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "2. प्रथम कोचिंग सेंटर विवरण", "2. First Coaching Centre Details")
                            InstitutionEnvironment.ACADEMY -> com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "2. प्रथम एकेडमिक संस्थान विवरण", "2. First Academic Institute Details")
                            InstitutionEnvironment.SCHOOL -> com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "2. प्रथम स्कूल विवरण", "2. First School Details")
                        }
                        val envDesc = when (institutionEnvironment) {
                            InstitutionEnvironment.COACHING -> com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "फ़ाउंडेशन, जेईई, नीट व टेस्ट सीरीज़ बैच स्वतः बन जाएँगे। बाद में और शाखाएँ जोड़ें।", "Seeds Foundation, JEE, NEET & Test-Series batches automatically. Add more branches anytime.")
                            InstitutionEnvironment.ACADEMY -> com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "जूनियर व सीनियर एकेडमिक विंग तथा प्रैक्टिकल लैब स्वतः बनेंगे। बाद में और कैंपस जोड़ें।", "Seeds Junior/Senior Academic Wings & Practical Labs automatically. Add campuses anytime.")
                            InstitutionEnvironment.SCHOOL -> com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "आप बाद में स्कूल स्क्रीन से कभी भी और स्कूल जोड़ सकते हैं।", "You can add more schools anytime later from the Schools screen.")
                        }
                        AdaptiveTitleText(
                            text = envTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.primaryAccent
                        )
                        Text(
                            text = envDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                        val unitMobileLabel = when (institutionEnvironment) {
                            InstitutionEnvironment.COACHING -> com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "कोचिंग मोबाइल", "Coaching Mobile")
                            InstitutionEnvironment.ACADEMY -> com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "संस्थान मोबाइल", "Institute Mobile")
                            InstitutionEnvironment.SCHOOL -> com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "स्कूल मोबाइल", "School Mobile")
                        }
                        val unitEmailLabel = when (institutionEnvironment) {
                            InstitutionEnvironment.COACHING -> com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "कोचिंग ईमेल", "Coaching Email")
                            InstitutionEnvironment.ACADEMY -> com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "संस्थान ईमेल", "Institute Email")
                            InstitutionEnvironment.SCHOOL -> com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "स्कूल ईमेल", "School Email")
                        }
                        val uploadLogoLabel = when (institutionEnvironment) {
                            InstitutionEnvironment.COACHING -> com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "कोचिंग लोगो अपलोड करें", "Upload Coaching Logo")
                            InstitutionEnvironment.ACADEMY -> com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "संस्थान लोगो अपलोड करें", "Upload Institute Logo")
                            InstitutionEnvironment.SCHOOL -> com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "स्कूल लोगो अपलोड करें", "Upload School Logo")
                        }
                        GlassTextField(
                            value = schoolName,
                            onValueChange = { schoolName = it.take(120) },
                            enabled = !state.isSubmitting,
                            label = if (institutionEnvironment == InstitutionEnvironment.SCHOOL)
                                com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "स्कूल का नाम *", "School Name *")
                            else
                                com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "संस्थान या कैंपस का नाम *", "Campus / Institute Name *"),
                            placeholder = if (institutionEnvironment == InstitutionEnvironment.SCHOOL)
                                com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "जैसे: आपका स्कूल नाम", "e.g. Your School Name")
                            else
                                com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "जैसे: आदर्श करियर एकेडमी", "e.g. Zenith Career Academy"),
                            singleLine = true,
                            modifier = Modifier.testTag("create_org_school_name_input")
                        )
                        GlassTextField(
                            value = schoolAddress,
                            onValueChange = { schoolAddress = it.take(300) },
                            enabled = !state.isSubmitting,
                            label = if (institutionEnvironment == InstitutionEnvironment.SCHOOL)
                                com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "स्कूल का पता", "School Address")
                            else
                                com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "कैंपस या सेंटर का पता", "Campus / Centre Address"),
                            singleLine = false,
                            maxLines = 2
                        )
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            if (maxWidth >= 460.dp) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        GlassTextField(
                                            value = schoolMobile,
                                            onValueChange = { schoolMobile = it.take(40) },
                                            enabled = !state.isSubmitting,
                                            label = unitMobileLabel,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                            singleLine = true
                                        )
                                    }
                                    Box(modifier = Modifier.weight(1f)) {
                                        GlassTextField(
                                            value = schoolEmail,
                                            onValueChange = { schoolEmail = it.take(160) },
                                            enabled = !state.isSubmitting,
                                            label = unitEmailLabel,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                            singleLine = true
                                        )
                                    }
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    GlassTextField(
                                        value = schoolMobile,
                                        onValueChange = { schoolMobile = it.take(40) },
                                        enabled = !state.isSubmitting,
                                        label = unitMobileLabel,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                        singleLine = true
                                    )
                                    GlassTextField(
                                        value = schoolEmail,
                                        onValueChange = { schoolEmail = it.take(160) },
                                        enabled = !state.isSubmitting,
                                        label = unitEmailLabel,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                        singleLine = true
                                    )
                                }
                            }
                        }

                        // School / Coaching Logo Picker (< 150 KB)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SchoolLogoAvatar(
                                logoBase64 = schoolLogoBase64,
                                schoolName = schoolName.ifBlank { com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "स्कूल", "School") },
                                size = 56.dp
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                GlassButton(
                                    text = if (schoolLogoBase64.isBlank())
                                        uploadLogoLabel
                                    else
                                        com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "लोगो बदलें", "Change Logo"),
                                    onClick = {
                                        logoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    enabled = !state.isSubmitting,
                                    variant = GlassButtonVariant.Secondary,
                                    leadingIcon = Icons.Default.PhotoLibrary,
                                    modifier = Modifier.testTag("create_org_pick_logo_button")
                                )
                                Text(
                                    text = logoInfoText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                }

                if (state.errorMessage != null) {
                    StatusMessageBox(
                        tone = StatusMessageTone.DANGER,
                        message = state.errorMessage
                    )
                }

                GlassButton(
                    text = if (state.isSubmitting)
                        com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "संगठन बन रहा है…", "Creating Organisation…")
                    else
                        com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "संगठन बनाएँ व ऐप में प्रवेश करें", "Create Organisation & Enter App"),
                    onClick = {
                        if (onSubmitWithConfig != null) {
                            onSubmitWithConfig(
                                orgName,
                                reservedStorageId,
                                contactMobile,
                                contactEmail,
                                schoolName,
                                schoolAddress,
                                schoolMobile,
                                schoolEmail,
                                schoolLogoBase64,
                                institutionEnvironment,
                                enabledModules
                            )
                        } else if (onSubmitWithEnvironment != null) {
                            onSubmitWithEnvironment(
                                orgName,
                                reservedStorageId,
                                contactMobile,
                                contactEmail,
                                schoolName,
                                schoolAddress,
                                schoolMobile,
                                schoolEmail,
                                schoolLogoBase64,
                                institutionEnvironment
                            )
                        } else {
                            onSubmit(
                                orgName,
                                reservedStorageId,
                                contactMobile,
                                contactEmail,
                                schoolName,
                                schoolAddress,
                                schoolMobile,
                                schoolEmail,
                                schoolLogoBase64
                            )
                        }
                    },
                    enabled = canSubmit,
                    leadingIcon = if (state.isSubmitting) null else Icons.Default.CheckCircle,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 54.dp)
                        .testTag("create_org_submit_button")
                )
            }
        }
    }
}

// =============================================================================
// 4. JOIN AN ORGANISATION SCREEN (Request Approval OR One-Time Invite Code)
// =============================================================================
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JoinOrganisationScreen(
    state: OrgSessionUiState,
    defaultDisplayName: String,
    onLookupCode: (String) -> Unit,
    onResetLookup: () -> Unit,
    onSubmitJoinRequest: (
        orgLookup: com.example.data.cloud.CloudOrgCodeLookup,
        displayName: String,
        phone: String,
        message: String
    ) -> Unit,
    onRedeemInviteCode: (orgCode: String, inviteCode: String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    isHindi: Boolean? = null
) {
    BackHandler(onBack = onBack)
    val joinCtx = LocalContext.current
    val resolvedIsHindi = isHindi ?: remember(joinCtx) {
        com.example.data.cloud.OfflinePrefsStore(joinCtx.applicationContext).getHindiLabelsEnabled()
    }
    val colors = AppTheme.colors

    var selectedTab by remember { mutableIntStateOf(0) }
    var orgCodeInput by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf(defaultDisplayName) }
    var phone by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var formError by remember { mutableStateOf<String?>(null) }

    var inviteOrgCode by remember { mutableStateOf("") }
    var inviteCode by remember { mutableStateOf("") }

    GlassBackdropCanvas(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassSurface(
                shape = RectangleShape,
                intensity = GlassIntensity.Prominent,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.windowInsetsPadding(
                        WindowInsets.statusBars
                            .union(WindowInsets.displayCutout)
                            .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("join_org_back")
                        ) {
                            Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "वापस जाएँ", "Back"),
                            tint = colors.textPrimary
                        )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            AdaptiveTitleText(
                                text = com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "संगठन से जुड़ें", "Join an Organisation"),
                                style = MaterialTheme.typography.titleLarge,
                                color = colors.primaryAccent
                            )
                            Text(
                                text = com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "मालिक की मंज़ूरी का अनुरोध करें या एक बार वाला आमंत्रण कोड उपयोग करें", "Request Owner approval or redeem a one-time invite"),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                    GlassScrollableTabStrip(
                        selectedTabIndex = selectedTab,
                        tabs = listOf(
                            com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "एक्सेस अनुरोध", "Request Access") to "join_tab_request",
                            com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "आमंत्रण कोड", "Invite Code") to "join_tab_invite"
                        ),
                        onSelectTab = { selectedTab = it }
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .windowInsetsPadding(
                        WindowInsets.navigationBars
                            .union(WindowInsets.displayCutout)
                            .union(WindowInsets.ime)
                            .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                    )
                    .padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 44.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (!state.isOnline) {
                    OfflineActionNoticeBanner(
                        message = com.example.domain.i18n.suiteUiStr(
                            resolvedIsHindi,
                            "संगठन खोजने, जॉइन अनुरोध भेजने या इनवाइट कोड लागू करने के लिए इंटरनेट कनेक्शन आवश्यक है।",
                            "Looking up an organisation, sending a join request, or redeeming an invite code requires an internet connection."
                        )
                    )
                }

                if (state.errorMessage != null) {
                    StatusMessageBox(
                        tone = StatusMessageTone.DANGER,
                        message = state.errorMessage
                    )
                }

                if (selectedTab == 0) {
                    // TAB 1: Lookup by Org Code -> Show ONLY org name -> Send join request
                    GlassCard(modifier = Modifier.fillMaxWidth().calmEnterOnce(index = 0)) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            AdaptiveTitleText(
                                text = com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "कोड से संगठन खोजें", "Find Organisation by Code"),
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.primaryAccent
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    GlassTextField(
                                        value = orgCodeInput,
                                        onValueChange = { raw ->
                                            orgCodeInput = raw.lowercase().filter { it in 'a'..'z' || it in '0'..'9' || it == '-' }.take(30)
                                            if (state.joinLookupState !is JoinOrgLookupState.Idle) onResetLookup()
                                        },
                                        label = com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "संगठन कोड", "Organisation Code"),
                                        placeholder = "AB123456",
                                        singleLine = true,
                                        modifier = Modifier.testTag("join_org_code_input")
                                    )
                                }
                                GlassButton(
                                    text = com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "खोजें", "Find"),
                                    onClick = { onLookupCode(orgCodeInput) },
                                    enabled = orgCodeInput.length >= 4 && state.joinLookupState !is JoinOrgLookupState.Searching,
                                    leadingIcon = Icons.Default.Search,
                                    modifier = Modifier
                                        .heightIn(min = 54.dp)
                                        .testTag("join_org_lookup_button")
                                )
                            }

                            when (val lookup = state.joinLookupState) {
                                JoinOrgLookupState.Idle -> {
                                    Text(
                                        text = com.example.domain.i18n.suiteUiStr(
                                            resolvedIsHindi,
                                            "अपने स्कूल मालिक से संगठन कोड पूछें। गोपनीयता के लिए मंज़ूरी से पहले केवल संगठन का नाम दिखेगा।",
                                            "Ask your school Owner for the Organisation Code. For privacy, only the organisation name is displayed before approval."
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                }
                                is JoinOrgLookupState.Searching -> {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        com.example.ui.designsystem.LogoLoadingInline(size = 24.dp)
                                        Text(
                                            com.example.domain.i18n.suiteUiFmt(resolvedIsHindi, "'{0}' खोजा जा रहा है…", "Looking up '{0}'…", lookup.code),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textPrimary
                                        )
                                    }
                                }
                                is JoinOrgLookupState.NotFound -> {
                                    Text(
                                        text = com.example.domain.i18n.suiteUiFmt(resolvedIsHindi, "कोड '{0}' से कोई संगठन नहीं मिला। कृपया कोड दोबारा जाँचें।", "No organisation found with code '{0}'. Please verify the code.", lookup.code),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.negativeAmount
                                    )
                                }
                                is JoinOrgLookupState.Invalid -> {
                                    Text(lookup.reason, style = MaterialTheme.typography.bodySmall, color = colors.negativeAmount)
                                }
                                is JoinOrgLookupState.Error -> {
                                    Text(lookup.message, style = MaterialTheme.typography.bodySmall, color = colors.negativeAmount)
                                }
                                is JoinOrgLookupState.Found -> {
                                    StatusMessageBox(
                                        tone = StatusMessageTone.SUCCESS,
                                        title = com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "संगठन मिल गया", "Organisation Found"),
                                        message = lookup.org.name,
                                        icon = Icons.Default.CheckCircle
                                    )

                                    GlassTextField(
                                        value = displayName,
                                        onValueChange = {
                                            displayName = it.take(120)
                                            formError = null
                                        },
                                        enabled = !state.isSubmitting,
                                        label = com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "आपका पूरा नाम *", "Your Full Name *"),
                                        singleLine = true,
                                        modifier = Modifier.testTag("join_name_input")
                                    )

                                    GlassTextField(
                                        value = phone,
                                        onValueChange = { raw ->
                                            phone = raw.filter { it.isDigit() || it == '+' || it == ' ' || it == '-' }.take(20)
                                            formError = null
                                        },
                                        enabled = !state.isSubmitting,
                                        label = com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "फ़ोन नंबर *", "Phone Number *"),
                                        placeholder = com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "जैसे: 9876543210", "e.g. 9876543210"),
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                        modifier = Modifier.testTag("join_phone_input")
                                    )

                                    GlassTextField(
                                        value = message,
                                        onValueChange = {
                                            message = it.take(400)
                                            formError = null
                                        },
                                        enabled = !state.isSubmitting,
                                        label = com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "संक्षिप्त संदेश (आप क्या पढ़ाते या करते हैं)", "Short Message (what you teach or do)"),
                                        placeholder = com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "जैसे: कक्षा 5 गणित शिक्षक / ऑफ़िस फ़ीस डेस्क", "e.g. Class 5 Math teacher / Office fee desk"),
                                        singleLine = false,
                                        maxLines = 4,
                                        modifier = Modifier.testTag("join_message_input")
                                    )

                                    Text(
                                        text = com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "अनुरोध की समीक्षा के बाद स्कूल मालिक आपकी भूमिका और अधिकार चुनेंगे।", "The school Owner will choose your role and permissions after reviewing your request."),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary
                                    )

                                    formError?.let { err ->
                                        Text(
                                            text = err,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.negativeAmount,
                                            modifier = Modifier.testTag("join_form_error")
                                        )
                                    }

                                    val validationError = com.example.domain.JoinRequestFormValidator.validate(displayName, phone, message)
                                    GlassButton(
                                        text = if (state.isSubmitting)
                                            com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "अनुरोध भेजा जा रहा है…", "Sending Request…")
                                        else
                                            com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "जॉइन अनुरोध भेजें", "Send Join Request"),
                                        onClick = {
                                            if (validationError != null) {
                                                formError = validationError
                                            } else {
                                                formError = null
                                                onSubmitJoinRequest(lookup.org, displayName.trim(), phone.trim(), message.trim())
                                            }
                                        },
                                        enabled = !state.isSubmitting,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 52.dp)
                                            .testTag("submit_join_request_button")
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // TAB 2: One-Time Invite Code (Instant join without waiting for approval)
                    GlassCard(modifier = Modifier.fillMaxWidth().calmEnterOnce(index = 0)) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Key, contentDescription = null, tint = colors.primaryAccent)
                                AdaptiveTitleText(
                                    text = com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "आमंत्रण कोड भुनाएँ", "Redeem One-Time Invite Code"),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.primaryAccent
                                )
                            }
                            Text(
                                text = com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "यदि आपके स्कूल मालिक ने एक बार वाला आमंत्रण कोड दिया है, तो तय अधिकारों के साथ तुरंत जुड़ने के लिए नीचे दर्ज करें।", "If your school Owner gave you a one-time expiring invite code, enter it below to join immediately with preset permissions."),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                            GlassTextField(
                                value = inviteOrgCode,
                                onValueChange = { raw ->
                                    inviteOrgCode = raw.lowercase().filter { it in 'a'..'z' || it in '0'..'9' || it == '-' }.take(30)
                                },
                                label = com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "संगठन कोड *", "Organisation Code *"),
                                placeholder = "AB123456",
                                singleLine = true,
                                modifier = Modifier.testTag("invite_org_code_input")
                            )
                            GlassTextField(
                                value = inviteCode,
                                onValueChange = { raw ->
                                    inviteCode = raw.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }.take(16)
                                },
                                label = com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "आमंत्रण कोड *", "One-Time Invite Code *"),
                                placeholder = "K7M9P2QR",
                                singleLine = true,
                                modifier = Modifier.testTag("invite_secret_code_input")
                            )
                            GlassButton(
                                text = if (state.isSubmitting)
                                    com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "जुड़ रहे हैं…", "Joining Organisation…")
                                else
                                    com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "तुरंत जुड़ें", "Join Immediately"),
                                onClick = { onRedeemInviteCode(inviteOrgCode, inviteCode) },
                                enabled = !state.isSubmitting && inviteOrgCode.length >= 4 && inviteCode.length >= 6,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .testTag("redeem_invite_button")
                            )
                        }
                    }
                }
            }
        }
    }
}
