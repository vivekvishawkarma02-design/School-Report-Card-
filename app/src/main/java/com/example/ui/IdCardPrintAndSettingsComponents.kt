package com.example.ui

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.SchoolEntity
import com.example.data.cloud.OfflinePrefsStore
import com.example.domain.IdCardAccentPreset
import com.example.domain.IdCardDuplexFlipEdge
import com.example.domain.IdCardLayoutEngine
import com.example.domain.IdCardOrientation
import com.example.domain.IdCardPaperMode
import com.example.domain.IdCardPhotoShape
import com.example.domain.IdCardPrintSettings
import com.example.domain.IdCardSideMode
import com.example.domain.IdCardSubjectData
import com.example.domain.IdCardSubjectKind
import com.example.domain.IdCardTemplate
import com.example.domain.ResolvedDocumentSignatures
import com.example.domain.WhatsAppMessageType
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.feedback.LocalFeedbackController
import com.example.ui.theme.AppTheme
import com.example.util.IdCardBatchPdfRequest
import com.example.util.IdCardPdfGenerationResult
import com.example.util.IdCardPdfGenerator
import com.example.util.PdfExportHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * TASK Q1-c: Per-School ID Card Templates, Orientation, Duplex, Privacy & Print Settings Card.
 * Placed inside Settings -> School Profile & Signatures and searchable from SettingsCatalog.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsIdCardConfigurationCard(
    schoolKey: String,
    session: String,
    offlinePrefs: OfflinePrefsStore,
    isOwner: Boolean,
    isHindi: Boolean,
    modifier: Modifier = Modifier,
    onSettingsSaved: (IdCardPrintSettings) -> Unit = {}
) {
    val feedback = LocalFeedbackController.current
    var draft by remember(schoolKey) {
        mutableStateOf(offlinePrefs.getIdCardPrintSettings(schoolKey))
    }

    fun persistUpdate(updated: IdCardPrintSettings, showMessage: Boolean = false) {
        val clean = updated.enforceQ1cInvariants()
        draft = clean
        offlinePrefs.setIdCardPrintSettings(schoolKey, clean)
        onSettingsSaved(clean)
        if (showMessage) {
            feedback.showSuccess(
                if (isHindi) "आईडी कार्ड टेम्पलेट और प्रिंट सेटिंग्स सहेजी गईं।"
                else "ID Card template and print settings saved."
            )
        }
    }

    GlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings_id_card_configuration_card"),
        intensity = GlassIntensity.Subtle
    ) {
        Column(
            modifier = Modifier.padding(AppTheme.spacing.md),
            verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.sm)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)
            ) {
                Icon(
                    imageVector = Icons.Default.Badge,
                    contentDescription = if (isHindi) "आईडी कार्ड सेटिंग्स" else "ID Card Settings",
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isHindi) "छात्र और स्टाफ़ आईडी कार्ड सेटअप (CR80)"
                        else "Student & Staff ID Card Setup (CR80)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isHindi) "CR80 आकार (85.6 × 54 मिमी), A4 क्रॉप मार्क, डुप्लेक्स (आगे/पीछे) और गोपनीयता टॉगल"
                        else "CR80 size (85.6 × 54 mm), A4 crop marks, duplex front/back & privacy toggles",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!isOwner) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("id_card_settings_owner_only_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(AppTheme.spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Owner only",
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (isHindi) "केवल स्कूल ओनर आईडी कार्ड टेम्पलेट बदल सकते हैं या कार्ड प्रिंट कर सकते हैं।"
                            else "Only the School Owner can modify ID card templates or print ID cards.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            // 1. Template Selection (Classic, Modern Band, Minimal)
            Text(
                text = if (isHindi) "1. कार्ड टेम्पलेट (Card Template)" else "1. Card Template",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
                verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)
            ) {
                IdCardTemplate.entries.forEach { template ->
                    GlassChip(
                        label = if (isHindi) "${template.labelHi} (${template.labelEn})" else template.labelEn,
                        selected = draft.template == template,
                        onClick = {
                            if (isOwner) persistUpdate(draft.copy(template = template))
                        },
                        modifier = Modifier.testTag("id_card_template_chip_${template.wireValue}")
                    )
                }
            }

            // 2. Orientation (Portrait 2x4=8/A4 vs Landscape 2x5=10/A4)
            Text(
                text = if (isHindi) "2. ओरिएंटेशन और प्रति A4 कार्ड संख्या" else "2. Orientation & Cards per A4 Sheet",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
                verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)
            ) {
                IdCardOrientation.entries.forEach { orientation ->
                    val label = if (orientation == IdCardOrientation.PORTRAIT) {
                        if (isHindi) "पोर्ट्रेट (54×85.6 मिमी • 8/A4)" else "Portrait (54×85.6 mm • 8/A4)"
                    } else {
                        if (isHindi) "लैंडस्केप (85.6×54 मिमी • 10/A4)" else "Landscape (85.6×54 mm • 10/A4)"
                    }
                    GlassChip(
                        label = label,
                        selected = draft.orientation == orientation,
                        onClick = {
                            if (isOwner) persistUpdate(draft.copy(orientation = orientation))
                        },
                        modifier = Modifier.testTag("id_card_orientation_chip_${orientation.wireValue}")
                    )
                }
            }

            // 3. Paper Mode & Duplex Side Mode
            Text(
                text = if (isHindi) "3. पेपर मोड और आगे/पीछे (Duplex) प्रिंटिंग" else "3. Paper Mode & Front/Back Duplex Printing",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
                verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)
            ) {
                GlassChip(
                    label = if (isHindi) "A4 शीट + क्रॉप मार्क" else "A4 Sheet + Crop Marks",
                    selected = draft.paperMode == IdCardPaperMode.A4_GRID_WITH_CROP_MARKS,
                    onClick = {
                        if (isOwner) persistUpdate(draft.copy(paperMode = IdCardPaperMode.A4_GRID_WITH_CROP_MARKS))
                    },
                    modifier = Modifier.testTag("id_card_paper_mode_chip_A4_GRID_WITH_CROP_MARKS")
                )
                GlassChip(
                    label = if (isHindi) "सिंगल कार्ड प्रिंटर (CR80)" else "Single Card Printer (CR80)",
                    selected = draft.paperMode == IdCardPaperMode.SINGLE_CARD_CR80,
                    onClick = {
                        if (isOwner) persistUpdate(draft.copy(paperMode = IdCardPaperMode.SINGLE_CARD_CR80))
                    },
                    modifier = Modifier.testTag("id_card_paper_mode_chip_SINGLE_CARD_CR80")
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
                verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)
            ) {
                GlassChip(
                    label = if (isHindi) "आगे + पीछे (Duplex)" else "Front + Back (Duplex)",
                    selected = draft.sideMode == IdCardSideMode.FRONT_AND_BACK_DUPLEX,
                    onClick = {
                        if (isOwner) persistUpdate(draft.copy(sideMode = IdCardSideMode.FRONT_AND_BACK_DUPLEX))
                    },
                    modifier = Modifier.testTag("id_card_side_mode_chip_FRONT_AND_BACK_DUPLEX")
                )
                GlassChip(
                    label = if (isHindi) "केवल आगे (Front Only)" else "Front Only",
                    selected = draft.sideMode == IdCardSideMode.FRONT_ONLY,
                    onClick = {
                        if (isOwner) persistUpdate(draft.copy(sideMode = IdCardSideMode.FRONT_ONLY))
                    },
                    modifier = Modifier.testTag("id_card_side_mode_chip_FRONT_ONLY")
                )
            }

            if (draft.sideMode == IdCardSideMode.FRONT_AND_BACK_DUPLEX &&
                draft.paperMode == IdCardPaperMode.A4_GRID_WITH_CROP_MARKS
            ) {
                Text(
                    text = if (isHindi) "डुप्लेक्स मिररिंग (पीछे के पेज का क्रम):"
                    else "Duplex Back-Page Mirroring Order:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)
                ) {
                    GlassChip(
                        label = if (isHindi) "लंबे किनारे पर पलटें (Long Edge)" else "Flip on Long Edge",
                        selected = draft.duplexFlipEdge == IdCardDuplexFlipEdge.LONG_EDGE,
                        onClick = {
                            if (isOwner) persistUpdate(draft.copy(duplexFlipEdge = IdCardDuplexFlipEdge.LONG_EDGE))
                        },
                        modifier = Modifier.testTag("id_card_flip_edge_chip_LONG_EDGE")
                    )
                    GlassChip(
                        label = if (isHindi) "छोटे किनारे पर पलटें (Short Edge)" else "Flip on Short Edge",
                        selected = draft.duplexFlipEdge == IdCardDuplexFlipEdge.SHORT_EDGE,
                        onClick = {
                            if (isOwner) persistUpdate(draft.copy(duplexFlipEdge = IdCardDuplexFlipEdge.SHORT_EDGE))
                        },
                        modifier = Modifier.testTag("id_card_flip_edge_chip_SHORT_EDGE")
                    )
                }
            }

            // 4. Photo Shape & Brand Accent Color
            Text(
                text = if (isHindi) "4. फ़ोटो आकार और ब्रांड रंग (Photo Shape & Accent Colour)"
                else "4. Photo Shape & Brand Accent Colour",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
                verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)
            ) {
                GlassChip(
                    label = if (isHindi) "गोल कोने (Rounded)" else "Rounded Photo",
                    selected = draft.photoShape == IdCardPhotoShape.ROUNDED,
                    onClick = {
                        if (isOwner) persistUpdate(draft.copy(photoShape = IdCardPhotoShape.ROUNDED))
                    },
                    modifier = Modifier.testTag("id_card_photo_shape_chip_ROUNDED")
                )
                GlassChip(
                    label = if (isHindi) "चौकोर (Square)" else "Square Photo",
                    selected = draft.photoShape == IdCardPhotoShape.SQUARE,
                    onClick = {
                        if (isOwner) persistUpdate(draft.copy(photoShape = IdCardPhotoShape.SQUARE))
                    },
                    modifier = Modifier.testTag("id_card_photo_shape_chip_SQUARE")
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
                verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)
            ) {
                IdCardAccentPreset.entries.forEach { preset ->
                    val isSelected = draft.accentColorHex.equals(preset.hex, ignoreCase = true)
                    val swatchColor = remember(preset.hex) {
                        runCatching { Color(android.graphics.Color.parseColor(preset.hex)) }
                            .getOrDefault(Color(0xFF1E3A5F))
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(enabled = isOwner) {
                                persistUpdate(draft.copy(accentColorHex = preset.hex))
                            }
                            .testTag("id_card_accent_chip_${preset.name}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(swatchColor)
                                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                            )
                            Text(
                                text = if (isHindi) preset.labelHi else preset.labelEn,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            // 5. Field Visibility & Privacy Toggles
            Text(
                text = if (isHindi) "5. कार्ड पर दिखने वाले फ़ील्ड और गोपनीयता (Fields & Privacy)"
                else "5. Visible Fields & Privacy Toggles",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )

            IdCardSettingToggleRow(
                title = if (isHindi) "पिता / अभिभावक का नाम दिखाएं" else "Show Father / Guardian Name",
                subtitle = if (isHindi) "छात्र कार्ड के सामने पिता/अभिभावक का नाम प्रिंट करें"
                else "Print father or guardian name on the front of student cards",
                checked = draft.showFatherGuardianName,
                enabled = isOwner,
                testTag = "id_card_toggle_father_name",
                onCheckedChange = { persistUpdate(draft.copy(showFatherGuardianName = it)) }
            )

            IdCardSettingToggleRow(
                title = if (isHindi) "जन्म तिथि (DOB) दिखाएं" else "Show Date of Birth (DOB)",
                subtitle = if (isHindi) "सामने की तरफ जन्म तिथि फ़ील्ड प्रिंट करें"
                else "Include Date of Birth on the front of the card",
                checked = draft.showDob,
                enabled = isOwner,
                testTag = "id_card_toggle_dob",
                onCheckedChange = { persistUpdate(draft.copy(showDob = it)) }
            )

            IdCardSettingToggleRow(
                title = if (isHindi) "छात्र मोबाइल नंबर सामने दिखाएं (डिफ़ॉल्ट बंद)"
                else "Show Student Mobile on Front (Default OFF)",
                subtitle = if (isHindi) "गोपनीयता के लिए डिफ़ॉल्ट रूप से बंद; आपातकालीन नंबर पीछे रहता है"
                else "Off by default for student privacy; emergency numbers stay on the back",
                checked = draft.showStudentMobile,
                enabled = isOwner,
                testTag = "id_card_toggle_student_mobile",
                onCheckedChange = { persistUpdate(draft.copy(showStudentMobile = it)) }
            )

            IdCardSettingToggleRow(
                title = if (isHindi) "स्टाफ़ मोबाइल नंबर सामने दिखाएं (डिफ़ॉल्ट बंद)"
                else "Show Staff Mobile on Front (Default OFF)",
                subtitle = if (isHindi) "स्टाफ़ की गोपनीयता के लिए डिफ़ॉल्ट रूप से बंद"
                else "Off by default for teacher/staff privacy on the front card face",
                checked = draft.showStaffMobile,
                enabled = isOwner,
                testTag = "id_card_toggle_staff_mobile",
                onCheckedChange = { persistUpdate(draft.copy(showStaffMobile = it)) }
            )

            IdCardSettingToggleRow(
                title = if (isHindi) "ब्लड ग्रुप दिखाएं (यदि दर्ज हो)"
                else "Show Blood Group (Only when recorded)",
                subtitle = if (isHindi) "केवल तभी प्रिंट होगा जब ब्लड ग्रुप मौजूद हो"
                else "Prints only if a valid blood group value exists for the person",
                checked = draft.showBloodGroupIfPresent,
                enabled = isOwner,
                testTag = "id_card_toggle_blood_group",
                onCheckedChange = { persistUpdate(draft.copy(showBloodGroupIfPresent = it)) }
            )

            IdCardSettingToggleRow(
                title = if (isHindi) "पीछे की तरफ घर का पता दिखाएं"
                else "Show Residential Address on Back",
                subtitle = if (isHindi) "कार्ड के पीछे छात्र/स्टाफ़ का पता प्रिंट करें"
                else "Print student/holder address on the back of the card",
                checked = draft.showBackStudentAddress,
                enabled = isOwner,
                testTag = "id_card_toggle_back_address",
                onCheckedChange = { persistUpdate(draft.copy(showBackStudentAddress = it)) }
            )

            IdCardSettingToggleRow(
                title = if (isHindi) "पीछे आपातकालीन फ़ोन नंबर दिखाएं"
                else "Show Emergency Contact Phones on Back",
                subtitle = if (isHindi) "अभिभावक और स्कूल कार्यालय का आपातकालीन नंबर"
                else "Print guardian and school office emergency contact phone numbers",
                checked = draft.showBackEmergencyPhones,
                enabled = isOwner,
                testTag = "id_card_toggle_back_emergency",
                onCheckedChange = { persistUpdate(draft.copy(showBackEmergencyPhones = it)) }
            )

            IdCardSettingToggleRow(
                title = if (isHindi) "पीछे 'मिलने पर लौटाएं' पंक्ति दिखाएं"
                else "Show 'If found please return to…' Line on Back",
                subtitle = if (isHindi) "हिंदी और अंग्रेज़ी में वापसी संदेश"
                else "Bilingual Hindi + English return line with school campus address",
                checked = draft.showBackReturnLine,
                enabled = isOwner,
                testTag = "id_card_toggle_back_return",
                onCheckedChange = { persistUpdate(draft.copy(showBackReturnLine = it)) }
            )

            IdCardSettingToggleRow(
                title = if (isHindi) "प्रिंसिपल/ओनर हस्ताक्षर और मुहर दिखाएं"
                else "Show Principal / Owner Signature & Seal",
                subtitle = if (isHindi) "स्कूल प्रोफ़ाइल में सहेजे गए हस्ताक्षर प्रिंट करें"
                else "Print configured Principal/Director signature image on cards",
                checked = draft.showPrincipalSignature,
                enabled = isOwner,
                testTag = "id_card_toggle_signature",
                onCheckedChange = { persistUpdate(draft.copy(showPrincipalSignature = it)) }
            )

            IdCardSettingToggleRow(
                title = if (isHindi) "A4 शीट पर कटिंग क्रॉप मार्क दिखाएं"
                else "Show Corner Crop Marks on A4 Sheets",
                subtitle = if (isHindi) "सटीक CR80 कटिंग के लिए कोनों पर गाइड लाइन"
                else "Print trim lines around each CR80 slot on A4 sheets",
                checked = draft.showCropMarksOnA4,
                enabled = isOwner,
                testTag = "id_card_toggle_crop_marks",
                onCheckedChange = { persistUpdate(draft.copy(showCropMarksOnA4 = it)) }
            )

            // Locked QR Zone Row (Reserved for Transport Chapter 5, strictly OFF in Q1-c)
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("id_card_qr_zone_locked_row")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .padding(horizontal = AppTheme.spacing.sm, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)
                ) {
                    Icon(
                        imageVector = Icons.Default.QrCode2,
                        contentDescription = "QR Zone",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isHindi) "QR कोड ज़ोन (ट्रांसपोर्ट के साथ आएगा)"
                            else "QR Code Zone (Coming with Transport)",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (isHindi) "कार्ड लेआउट में स्थान सुरक्षित है; ट्रांसपोर्ट मॉड्यूल के साथ सक्रिय होगा।"
                            else "Layout space is reserved; QR token printing will activate in the Transport module.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = false,
                        onCheckedChange = {},
                        enabled = false,
                        modifier = Modifier
                            .semantics {
                                disabled()
                                contentDescription = "QR Code Zone Coming with Transport"
                            }
                            .testTag("id_card_toggle_qr_zone_locked")
                    )
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            // 6. Validity Line & Short Back Instructions
            GlassTextField(
                value = draft.validityTextOverride,
                onValueChange = {
                    if (isOwner) draft = draft.copy(validityTextOverride = it)
                },
                label = if (isHindi) "वैधता टेक्स्ट (खाली छोड़ने पर 'Session $session')"
                else "Validity Text (Blank uses 'Session $session')",
                enabled = isOwner,
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("id_card_validity_input")
            )

            GlassTextField(
                value = draft.backInstructionsText,
                onValueChange = {
                    if (isOwner) draft = draft.copy(backInstructionsText = it)
                },
                label = if (isHindi) "पीछे के संक्षिप्त निर्देश (अधिकतम 160 अक्षर)"
                else "Short Back-Side Instructions (Max 160 chars)",
                enabled = isOwner,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("id_card_instructions_input")
            )

            if (isOwner) {
                GlassButton(
                    text = if (isHindi) "आईडी कार्ड सेटिंग्स सहेजें" else "Save ID Card Settings",
                    leadingIcon = Icons.Default.CheckCircle,
                    onClick = { persistUpdate(draft, showMessage = true) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("id_card_save_settings_button")
                )
            }
        }
    }
}

@Composable
private fun IdCardSettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(vertical = 4.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = if (enabled) onCheckedChange else null,
            enabled = enabled,
            modifier = Modifier.testTag(testTag)
        )
    }
}

/**
 * TASK Q1-c Part 3: Pre-generation dialog showing:
 * - Selected student/staff count & calculated page count
 * - Quick Template / Orientation / Paper / Duplex toggles
 * - Live preview of the First Page (Front + Back when duplex is selected)
 * - Missing-photo warning list with "Print anyway / फिर भी प्रिंट करें"
 * - Determinate cancellable progress card (chunks of 40 cards off the main thread)
 * - Share via Q1-a shared WhatsApp engine, Print, Save PDF, or System Share
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IdCardBatchPreviewAndGenerateDialog(
    school: SchoolEntity,
    schoolKey: String,
    session: String,
    subjects: List<IdCardSubjectData>,
    signatures: ResolvedDocumentSignatures?,
    offlinePrefs: OfflinePrefsStore,
    isOwner: Boolean,
    isHindi: Boolean,
    whatsAppController: WhatsAppShareController,
    onDismiss: () -> Unit,
    batchScopeTitle: String = ""
) {
    val context = LocalContext.current
    val feedback = LocalFeedbackController.current
    val coroutineScope = rememberCoroutineScope()

    var settings by remember(schoolKey) {
        mutableStateOf(offlinePrefs.getIdCardPrintSettings(schoolKey))
    }

    fun updateSettings(newSettings: IdCardPrintSettings) {
        val clean = newSettings.enforceQ1cInvariants()
        settings = clean
        offlinePrefs.setIdCardPrintSettings(schoolKey, clean)
    }

    var previewBitmaps by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var selectedPreviewTab by remember { mutableIntStateOf(0) }
    var isRenderingPreview by remember { mutableStateOf(false) }

    var isGeneratingPdf by remember { mutableStateOf(false) }
    var progressCompleted by remember { mutableIntStateOf(0) }
    var progressTotal by remember { mutableIntStateOf(subjects.size) }
    var generationJob by remember { mutableStateOf<Job?>(null) }
    var generationResult by remember { mutableStateOf<IdCardPdfGenerationResult?>(null) }

    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val file = generationResult?.pdfFile
        if (uri != null && file != null && file.exists()) {
            val ok = PdfExportHelper.copyFileToUri(context, file, uri)
            if (ok) {
                feedback.showSuccess(
                    if (isHindi) "आईडी कार्ड पीडीएफ डिवाइस में सहेजा गया।"
                    else "ID Cards PDF saved to device."
                )
            } else {
                feedback.showError(
                    if (isHindi) "पीडीएफ सहेजने में त्रुटि हुई।"
                    else "Failed to save ID Cards PDF."
                )
            }
        }
    }

    // Render first-page front & back preview whenever settings or subjects change
    LaunchedEffect(subjects, settings, school.name, session) {
        isRenderingPreview = true
        val request = IdCardBatchPdfRequest(
            school = school,
            session = session,
            subjects = subjects,
            settings = settings,
            signatures = signatures,
            isHindiLabels = isHindi
        )
        val rendered = withContext(Dispatchers.Default) {
            IdCardPdfGenerator.renderFirstPageFrontAndBackPreview(request = request, scale = 2)
        }
        val old = previewBitmaps
        previewBitmaps = rendered
        if (selectedPreviewTab >= rendered.size) {
            selectedPreviewTab = 0
        }
        old.forEach { bmp ->
            if (!bmp.isRecycled && !rendered.contains(bmp)) {
                bmp.recycle()
            }
        }
        isRenderingPreview = false
    }

    DisposableEffect(Unit) {
        onDispose {
            generationJob?.cancel()
            previewBitmaps.forEach { bmp ->
                if (!bmp.isRecycled) bmp.recycle()
            }
        }
    }

    val missingPhotoSubjects = remember(subjects) {
        subjects.filter { !it.hasPhoto }
    }
    val totalPagesEstimate = remember(subjects.size, settings) {
        IdCardLayoutEngine.computeTotalPdfPages(
            subjectCount = subjects.size,
            orientation = settings.orientation,
            paperMode = settings.paperMode,
            sideMode = settings.sideMode
        )
    }
    val isStaffBatch = subjects.firstOrNull()?.kind == IdCardSubjectKind.STAFF

    fun startBatchPdfGeneration() {
        if (!isOwner) {
            feedback.showInfo(
                if (isHindi) "केवल स्कूल ओनर आईडी कार्ड पीडीएफ बना या साझा कर सकते हैं।"
                else "Only the School Owner can generate or share ID cards."
            )
            return
        }
        if (subjects.isEmpty()) {
            feedback.showInfo(
                if (isHindi) "कृपया कम से कम एक छात्र या स्टाफ़ चुनें।"
                else "Please select at least one student or staff member."
            )
            return
        }
        generationJob?.cancel()
        isGeneratingPdf = true
        progressCompleted = 0
        progressTotal = subjects.size

        generationJob = coroutineScope.launch {
            try {
                val request = IdCardBatchPdfRequest(
                    school = school,
                    session = session,
                    subjects = subjects,
                    settings = settings,
                    signatures = signatures,
                    isHindiLabels = isHindi,
                    chunkSize = IdCardPdfGenerator.DEFAULT_CHUNK_SIZE
                )
                val result = withContext(Dispatchers.IO) {
                    IdCardPdfGenerator.generateIdCardsBatchPdf(
                        context = context,
                        request = request,
                        isCancelled = { !coroutineContext[Job]!!.isActive },
                        onProgress = { done, total ->
                            progressCompleted = done
                            progressTotal = total
                        }
                    )
                }
                ensureActive()
                generationResult = result
                isGeneratingPdf = false
                feedback.showSuccess(
                    if (isHindi) "${result.totalCardsRendered} आईडी कार्ड (${result.totalPages} पेज) तैयार हैं।"
                    else "Generated ${result.totalCardsRendered} ID cards (${result.totalPages} pages)."
                )
            } catch (_: CancellationException) {
                isGeneratingPdf = false
                feedback.showInfo(
                    if (isHindi) "आईडी कार्ड पीडीएफ बनाना रद्द किया गया।"
                    else "ID card PDF generation cancelled."
                )
            } catch (e: Exception) {
                isGeneratingPdf = false
                feedback.showError(
                    if (isHindi) "आईडी कार्ड बनाने में त्रुटि: ${e.message}"
                    else "Failed to generate ID cards: ${e.message}"
                )
            }
        }
    }

    val dialogConfirmLabel = if (isGeneratingPdf) {
        if (isHindi) "रद्द करें (Cancel)" else "Cancel Generation"
    } else if (missingPhotoSubjects.isNotEmpty() && generationResult == null) {
        if (isHindi) "फिर भी प्रिंट करें (${subjects.size})" else "Print Anyway (${subjects.size})"
    } else if (generationResult != null) {
        if (isHindi) "फिर से बनाएं" else "Regenerate PDF"
    } else {
        if (isHindi) "पीडीएफ बनाएं (${subjects.size})" else "Generate PDF (${subjects.size})"
    }

    GlassDialog(
        onDismissRequest = {
            generationJob?.cancel()
            onDismiss()
        },
        title = if (isStaffBatch) {
            if (isHindi) "स्टाफ़ आईडी कार्ड प्रीव्यू और प्रिंट (CR80)" else "Staff ID Cards Preview & Print (CR80)"
        } else {
            if (isHindi) "छात्र आईडी कार्ड प्रीव्यू और प्रिंट (CR80)" else "Student ID Cards Preview & Print (CR80)"
        },
        icon = Icons.Default.Badge,
        confirmLabel = dialogConfirmLabel,
        onConfirm = {
            if (isGeneratingPdf) {
                generationJob?.cancel()
            } else {
                startBatchPdfGeneration()
            }
        },
        confirmEnabled = subjects.isNotEmpty() && isOwner,
        confirmTestTag = "id_card_generate_pdf_button",
        dismissLabel = if (isHindi) "बंद करें" else "Close",
        onDismiss = {
            generationJob?.cancel()
            onDismiss()
        },
        dismissTestTag = "id_card_dialog_close_button",
        modifier = Modifier.testTag("id_card_batch_preview_dialog")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.sm)
        ) {
            // Summary Badge Row
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("id_card_batch_summary_banner")
            ) {
                Column(
                    modifier = Modifier.padding(AppTheme.spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val countLabel = if (isStaffBatch) {
                        if (isHindi) "${subjects.size} स्टाफ़ सदस्य चुने गए" else "${subjects.size} Staff selected"
                    } else {
                        if (isHindi) "${subjects.size} छात्र चुने गए" else "${subjects.size} Students selected"
                    }
                    Text(
                        text = listOfNotNull(
                            batchScopeTitle.takeIf { it.isNotBlank() },
                            countLabel,
                            if (isHindi) "$totalPagesEstimate पीडीएफ पेज" else "$totalPagesEstimate PDF page(s)"
                        ).joinToString(" • "),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isHindi) {
                            "टेम्पलेट: ${settings.template.labelHi} • ${settings.orientation.wireValue} • " +
                                if (settings.sideMode.includesBackSide) "आगे + पीछे (Duplex: ${settings.duplexFlipEdge.wireValue})"
                                else "केवल आगे"
                        } else {
                            "Template: ${settings.template.labelEn} • ${settings.orientation.wireValue} • " +
                                if (settings.sideMode.includesBackSide) "Front + Back (Duplex: ${settings.duplexFlipEdge.labelEn})"
                                else "Front Only"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Quick Layout & Template Switchers
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IdCardTemplate.entries.forEach { t ->
                    GlassChip(
                        label = if (isHindi) t.labelHi else t.labelEn,
                        selected = settings.template == t,
                        onClick = {
                            generationResult = null
                            updateSettings(settings.copy(template = t))
                        },
                        modifier = Modifier.testTag("preview_template_chip_${t.wireValue}")
                    )
                }
                IdCardOrientation.entries.forEach { o ->
                    GlassChip(
                        label = if (o == IdCardOrientation.PORTRAIT) {
                            if (isHindi) "पोर्ट्रेट (8/A4)" else "Portrait (8/A4)"
                        } else {
                            if (isHindi) "लैंडस्केप (10/A4)" else "Landscape (10/A4)"
                        },
                        selected = settings.orientation == o,
                        onClick = {
                            generationResult = null
                            updateSettings(settings.copy(orientation = o))
                        },
                        modifier = Modifier.testTag("preview_orientation_chip_${o.wireValue}")
                    )
                }
                GlassChip(
                    label = if (settings.sideMode.includesBackSide) {
                        if (isHindi) "आगे + पीछे (Duplex)" else "Front + Back (Duplex)"
                    } else {
                        if (isHindi) "केवल आगे (Front Only)" else "Front Only"
                    },
                    selected = settings.sideMode.includesBackSide,
                    onClick = {
                        generationResult = null
                        val nextSide = if (settings.sideMode == IdCardSideMode.FRONT_AND_BACK_DUPLEX) {
                            IdCardSideMode.FRONT_ONLY
                        } else {
                            IdCardSideMode.FRONT_AND_BACK_DUPLEX
                        }
                        updateSettings(settings.copy(sideMode = nextSide))
                    },
                    modifier = Modifier.testTag("preview_toggle_duplex_chip")
                )
            }

            // Missing-Photo Warning List with "Print anyway / फिर भी प्रिंट करें"
            if (missingPhotoSubjects.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("id_card_missing_photo_warning_card")
                ) {
                    Column(
                        modifier = Modifier.padding(AppTheme.spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = "Missing photos warning",
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (isHindi) {
                                    "${missingPhotoSubjects.size} कार्ड में फ़ोटो नहीं है (सिल्हूट आइकन छपेगा)"
                                } else {
                                    "${missingPhotoSubjects.size} card(s) have no photo (clean silhouette placeholder will print)"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                        val sampleNames = missingPhotoSubjects.take(6).joinToString(", ") { it.fullName }
                        val moreSuffix = if (missingPhotoSubjects.size > 6) {
                            if (isHindi) " और +${missingPhotoSubjects.size - 6} अन्य"
                            else " and +${missingPhotoSubjects.size - 6} more"
                        } else ""
                        Text(
                            text = sampleNames + moreSuffix,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // First-Page Front & Back Preview Area
            Text(
                text = if (isHindi) "पहले पेज का लाइव प्रीव्यू (Front & Back):"
                else "First Page Live Preview (Front & Back):",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )

            if (previewBitmaps.size > 1) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)
                ) {
                    GlassChip(
                        label = if (isHindi) "सामने का पेज (Front Page 1)" else "Front Page 1",
                        selected = selectedPreviewTab == 0,
                        onClick = { selectedPreviewTab = 0 },
                        modifier = Modifier.testTag("id_card_preview_tab_front")
                    )
                    GlassChip(
                        label = if (isHindi) "पीछे का पेज (Back Page 2 • Duplex)" else "Back Page 2 (Duplex Mirrored)",
                        selected = selectedPreviewTab == 1,
                        onClick = { selectedPreviewTab = 1 },
                        modifier = Modifier.testTag("id_card_preview_tab_back")
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 210.dp, max = 340.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                    .padding(8.dp)
                    .testTag("id_card_first_page_preview_box"),
                contentAlignment = Alignment.Center
            ) {
                val activeBmp = previewBitmaps.getOrNull(selectedPreviewTab)
                if (isRenderingPreview || activeBmp == null || activeBmp.isRecycled) {
                    Text(
                        text = if (isHindi) "प्रीव्यू तैयार हो रहा है…" else "Rendering first-page preview…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Image(
                        bitmap = activeBmp.asImageBitmap(),
                        contentDescription = if (selectedPreviewTab == 0) "Front ID card page preview" else "Back ID card page preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Determinate Cancellable Progress Card during batch generation
            if (isGeneratingPdf) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("id_card_generation_progress_card")
                ) {
                    Column(
                        modifier = Modifier.padding(AppTheme.spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val safeTotal = progressTotal.coerceAtLeast(1)
                        val fraction = (progressCompleted.toFloat() / safeTotal.toFloat()).coerceIn(0f, 1f)
                        Text(
                            text = if (isHindi) {
                                "आईडी कार्ड बन रहे हैं: $progressCompleted / $progressTotal (40 प्रति बैच)…"
                            } else {
                                "Generating ID cards: $progressCompleted / $progressTotal (40 per chunk)…"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        LinearProgressIndicator(
                            progress = { fraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                        GlassButton(
                            text = if (isHindi) "रद्द करें (Cancel)" else "Cancel Generation",
                            leadingIcon = Icons.Default.Close,
                            variant = GlassButtonVariant.Secondary,
                            onClick = { generationJob?.cancel() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("id_card_cancel_generation_button")
                        )
                    }
                }
            }

            // Corrupt Photo Skipped Warnings (if any occurred during batch run)
            val currentResult = generationResult
            if (currentResult != null && currentResult.skippedPhotoWarnings.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("id_card_skipped_photo_warnings")
                ) {
                    Column(
                        modifier = Modifier.padding(AppTheme.spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (isHindi) {
                                "${currentResult.skippedPhotoWarnings.size} खराब फ़ोटो को छोड़कर सिल्हूट प्रिंट किया गया:"
                            } else {
                                "Skipped ${currentResult.skippedPhotoWarnings.size} unreadable photo(s) with placeholder:"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        currentResult.skippedPhotoWarnings.take(4).forEach { warn ->
                            Text(
                                text = "• $warn",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }

            // Post-generation Share / Print / Save Action Buttons
            if (currentResult != null && currentResult.pdfFile.exists()) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                Text(
                    text = if (isHindi) {
                        "तैयार: ${currentResult.totalCardsRendered} कार्ड • ${currentResult.totalPages} पेज (${currentResult.pdfFile.name})"
                    } else {
                        "Ready: ${currentResult.totalCardsRendered} card(s) • ${currentResult.totalPages} page(s)"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )

                val singleSubject = subjects.singleOrNull()
                val shareMessage = if (singleSubject != null) {
                    if (isHindi) {
                        "${school.name} (${session}): ${singleSubject.fullName} (${singleSubject.primaryRoleOrClassLine}) का आईडी कार्ड पीडीएफ संलग्न है।"
                    } else {
                        "${school.name} ($session): Attached is the ID Card PDF for ${singleSubject.fullName} (${singleSubject.primaryRoleOrClassLine})."
                    }
                } else {
                    if (isHindi) {
                        "${school.name} (${session}): ${currentResult.totalCardsRendered} आईडी कार्ड (${currentResult.totalPages} पेज) पीडीएफ संलग्न है।"
                    } else {
                        "${school.name} ($session): Attached is the ID Cards PDF (${currentResult.totalCardsRendered} cards, ${currentResult.totalPages} pages)."
                    }
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)
                ) {
                    GlassButton(
                        text = if (isHindi) "WhatsApp पर भेजें" else "WhatsApp Share",
                        leadingIcon = Icons.AutoMirrored.Filled.Send,
                        onClick = {
                            whatsAppController.share(
                                WhatsAppShareRequest(
                                    schoolDocId = schoolKey,
                                    studentDocId = singleSubject?.uniqueId.orEmpty(),
                                    studentName = singleSubject?.fullName ?: "${subjects.size} ID Cards",
                                    className = singleSubject?.primaryRoleOrClassLine.orEmpty(),
                                    guardianName = singleSubject?.secondaryLineValue.orEmpty(),
                                    rawMobile = singleSubject?.emergencyPhone.orEmpty(),
                                    messageType = WhatsAppMessageType.GENERAL_ANNOUNCEMENT,
                                    initialMessage = shareMessage,
                                    attachmentFile = currentResult.pdfFile,
                                    attachmentMimeType = "application/pdf",
                                    attachmentLabel = currentResult.pdfFile.name,
                                    allowDirectShareWithoutPhone = true,
                                    promptSentConfirmation = singleSubject != null
                                )
                            )
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("id_card_whatsapp_share_button")
                    )

                    GlassButton(
                        text = if (isHindi) "प्रिंट करें (Print)" else "Print PDF",
                        leadingIcon = Icons.Default.Print,
                        variant = GlassButtonVariant.Secondary,
                        onClick = {
                            val isLandscapePage = settings.paperMode == IdCardPaperMode.SINGLE_CARD_CR80 &&
                                settings.orientation == IdCardOrientation.LANDSCAPE
                            PdfExportHelper.printPdfFile(
                                context = context,
                                file = currentResult.pdfFile,
                                jobName = currentResult.pdfFile.nameWithoutExtension,
                                isLandscape = isLandscapePage
                            )
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("id_card_print_pdf_button")
                    )

                    GlassButton(
                        text = if (isHindi) "पीडीएफ सहेजें (Save)" else "Save PDF",
                        leadingIcon = Icons.Default.Download,
                        variant = GlassButtonVariant.Secondary,
                        onClick = {
                            savePdfLauncher.launch(currentResult.pdfFile.name)
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("id_card_save_pdf_button")
                    )

                    GlassButton(
                        text = if (isHindi) "अन्य ऐप से साझा करें" else "Share Other",
                        leadingIcon = Icons.Default.Share,
                        variant = GlassButtonVariant.Secondary,
                        onClick = {
                            PdfExportHelper.shareFile(
                                context = context,
                                file = currentResult.pdfFile,
                                mimeType = "application/pdf",
                                chooserTitle = if (isHindi) "आईडी कार्ड पीडीएफ साझा करें" else "Share ID Cards PDF"
                            )
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("id_card_system_share_button")
                    )
                }
            }
        }
    }
}

/**
 * TASK Q1-c Part 2: Staff ID Card Selection Dialog for Teachers Directory & Staff Salary Setup.
 * Allows selecting one, many, or all staff members and launching [IdCardBatchPreviewAndGenerateDialog].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StaffIdCardSelectionDialog(
    allStaffSubjects: List<IdCardSubjectData>,
    initialSelectedIds: Set<String> = allStaffSubjects.map { it.uniqueId }.toSet(),
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onConfirmSelection: (List<IdCardSubjectData>) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedIds by remember(allStaffSubjects) {
        mutableStateOf(
            if (initialSelectedIds.isNotEmpty()) initialSelectedIds
            else allStaffSubjects.map { it.uniqueId }.toSet()
        )
    }

    val filteredStaff = remember(allStaffSubjects, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) {
            allStaffSubjects
        } else {
            allStaffSubjects.filter { s ->
                s.fullName.lowercase().contains(q) ||
                    s.primaryRoleOrClassLine.lowercase().contains(q) ||
                    s.badgeCodeLabel.lowercase().contains(q) ||
                    s.secondaryLineValue.lowercase().contains(q)
            }
        }
    }

    val chosenList = remember(allStaffSubjects, selectedIds) {
        allStaffSubjects.filter { selectedIds.contains(it.uniqueId) }
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = if (isHindi) "स्टाफ़ आईडी कार्ड चुनें (${selectedIds.size}/${allStaffSubjects.size})"
        else "Select Staff for ID Cards (${selectedIds.size}/${allStaffSubjects.size})",
        icon = Icons.Default.Badge,
        confirmLabel = if (isHindi) "प्रीव्यू और प्रिंट (${chosenList.size})" else "Preview & Print (${chosenList.size})",
        onConfirm = { onConfirmSelection(chosenList) },
        confirmEnabled = chosenList.isNotEmpty(),
        confirmTestTag = "staff_id_card_open_preview_button",
        dismissLabel = if (isHindi) "रद्द करें" else "Cancel",
        onDismiss = onDismiss,
        dismissTestTag = "staff_id_card_cancel_button",
        modifier = Modifier.testTag("staff_id_card_selection_dialog")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.sm)
        ) {
            GlassTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = if (isHindi) "नाम, पद या स्टाफ़ कोड से खोजें" else "Search by name, role or staff code",
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("staff_id_card_search_input")
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
                verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)
            ) {
                GlassChip(
                    label = if (isHindi) "सभी चुनें (${allStaffSubjects.size})" else "Select All (${allStaffSubjects.size})",
                    selected = selectedIds.size == allStaffSubjects.size && allStaffSubjects.isNotEmpty(),
                    leadingIcon = Icons.Default.SelectAll,
                    onClick = {
                        selectedIds = allStaffSubjects.map { it.uniqueId }.toSet()
                    },
                    modifier = Modifier.testTag("staff_id_card_select_all_chip")
                )
                GlassChip(
                    label = if (isHindi) "चयन हटाएं (Clear)" else "Clear Selection",
                    selected = false,
                    onClick = { selectedIds = emptySet() },
                    modifier = Modifier.testTag("staff_id_card_clear_all_chip")
                )
            }

            if (filteredStaff.isEmpty()) {
                Text(
                    text = if (isHindi) "कोई स्टाफ़ सदस्य नहीं मिला।" else "No staff members found.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = AppTheme.spacing.sm)
                )
            } else {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    filteredStaff.forEach { staff ->
                        val isChecked = selectedIds.contains(staff.uniqueId)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isChecked) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    selectedIds = if (isChecked) {
                                        selectedIds - staff.uniqueId
                                    } else {
                                        selectedIds + staff.uniqueId
                                    }
                                }
                                .testTag("staff_id_card_row_${staff.uniqueId}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { checked ->
                                        selectedIds = if (checked) {
                                            selectedIds + staff.uniqueId
                                        } else {
                                            selectedIds - staff.uniqueId
                                        }
                                    }
                                )
                                Icon(
                                    imageVector = Icons.Default.Person,
                                    contentDescription = staff.fullName,
                                    tint = if (staff.hasPhoto) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = staff.fullName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val subLine = listOfNotNull(
                                        staff.primaryRoleOrClassLine.takeIf { it.isNotBlank() },
                                        staff.badgeCodeLabel.takeIf { it.isNotBlank() },
                                        if (!staff.hasPhoto) {
                                            if (isHindi) "फ़ोटो नहीं (सिल्हूट)" else "No photo (silhouette)"
                                        } else null
                                    ).joinToString(" • ")
                                    Text(
                                        text = subLine,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}
