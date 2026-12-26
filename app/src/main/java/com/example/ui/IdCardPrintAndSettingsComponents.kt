package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.cloud.OfflinePrefsStore
import com.example.domain.IdCardAccentPreset
import com.example.domain.IdCardDuplexFlipEdge
import com.example.domain.IdCardOrientation
import com.example.domain.IdCardPaperMode
import com.example.domain.IdCardPhotoShape
import com.example.domain.IdCardPrintSettings
import com.example.domain.IdCardSideMode
import com.example.domain.IdCardTemplate
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.feedback.LocalFeedbackController
import com.example.ui.theme.AppTheme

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
                    shape = RoundedCornerShape(AppTheme.radii.sm),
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
                text = if (isHindi) "1. कार्ड टेम्पलेट" else "1. Card Template",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
                verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)
            ) {
                IdCardTemplate.entries.forEach { template ->
                    GlassChip(
                        label = if (isHindi) template.labelHi else template.labelEn,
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
                text = if (isHindi) "3. पेपर मोड और दोनों तरफ प्रिंटिंग" else "3. Paper Mode & Front/Back Duplex Printing",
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
                    label = if (isHindi) "सिंगल कार्ड प्रिंटर" else "Single Card Printer (CR80)",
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
                    label = if (isHindi) "आगे + पीछे (दोनों तरफ)" else "Front + Back (Duplex)",
                    selected = draft.sideMode == IdCardSideMode.FRONT_AND_BACK_DUPLEX,
                    onClick = {
                        if (isOwner) persistUpdate(draft.copy(sideMode = IdCardSideMode.FRONT_AND_BACK_DUPLEX))
                    },
                    modifier = Modifier.testTag("id_card_side_mode_chip_FRONT_AND_BACK_DUPLEX")
                )
                GlassChip(
                    label = if (isHindi) "केवल आगे" else "Front Only",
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
                        label = if (isHindi) "लंबे किनारे पर पलटें" else "Flip on Long Edge",
                        selected = draft.duplexFlipEdge == IdCardDuplexFlipEdge.LONG_EDGE,
                        onClick = {
                            if (isOwner) persistUpdate(draft.copy(duplexFlipEdge = IdCardDuplexFlipEdge.LONG_EDGE))
                        },
                        modifier = Modifier.testTag("id_card_flip_edge_chip_LONG_EDGE")
                    )
                    GlassChip(
                        label = if (isHindi) "छोटे किनारे पर पलटें" else "Flip on Short Edge",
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
                text = if (isHindi) "4. फ़ोटो आकार और ब्रांड रंग"
                else "4. Photo Shape & Brand Accent Colour",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
                verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)
            ) {
                GlassChip(
                    label = if (isHindi) "गोल कोने" else "Rounded Photo",
                    selected = draft.photoShape == IdCardPhotoShape.ROUNDED,
                    onClick = {
                        if (isOwner) persistUpdate(draft.copy(photoShape = IdCardPhotoShape.ROUNDED))
                    },
                    modifier = Modifier.testTag("id_card_photo_shape_chip_ROUNDED")
                )
                GlassChip(
                    label = if (isHindi) "चौकोर" else "Square Photo",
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
                val fallbackAccent = MaterialTheme.colorScheme.primary
                IdCardAccentPreset.entries.forEach { preset ->
                    val isSelected = draft.accentColorHex.equals(preset.hex, ignoreCase = true)
                    val swatchColor = remember(preset.hex, fallbackAccent) {
                        runCatching { Color(android.graphics.Color.parseColor(preset.hex)) }
                            .getOrDefault(fallbackAccent)
                    }
                    Surface(
                        shape = CircleShape,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(CircleShape)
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
                text = if (isHindi) "5. कार्ड पर दिखने वाले फ़ील्ड और गोपनीयता"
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
                title = if (isHindi) "जन्म तिथि दिखाएं" else "Show Date of Birth (DOB)",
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

            IdCardSettingToggleRow(
                title = if (isHindi) "पीछे स्कूल ईमेल दिखाएं"
                else "Show School Email on Back",
                subtitle = if (isHindi) "वापसी पते के साथ स्कूल का ईमेल पता प्रिंट करें"
                else "Include configured school office email in the back address line",
                checked = draft.showBackSchoolEmail,
                enabled = isOwner,
                testTag = "id_card_toggle_back_email",
                onCheckedChange = { persistUpdate(draft.copy(showBackSchoolEmail = it)) }
            )

            // Locked QR Zone Row (Reserved for Transport Chapter 5, strictly OFF in Q1-c)
            Surface(
                shape = RoundedCornerShape(AppTheme.radii.sm),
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
                value = draft.schoolTagline,
                onValueChange = {
                    if (isOwner) draft = draft.copy(schoolTagline = it)
                },
                label = if (isHindi) "कार्ड हेडर टैगलाइन / मोटो (वैकल्पिक, अधिकतम 80 अक्षर)"
                else "Header Tagline / Motto (Optional, blank prints address & phone)",
                enabled = isOwner,
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("id_card_tagline_input")
            )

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
            .clip(RoundedCornerShape(AppTheme.radii.sm))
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


