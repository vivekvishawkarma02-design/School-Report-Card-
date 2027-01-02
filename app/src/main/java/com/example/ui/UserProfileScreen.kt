package com.example.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.cloud.OfflinePrefsStore
import com.example.domain.MessengerCatalogRules
import com.example.domain.SuiteUserProfile
import com.example.domain.i18n.suiteUiFmt
import com.example.domain.i18n.suiteUiStr
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.designsystem.rememberScrollBottomPadding
import com.example.ui.feedback.LocalFeedbackController
import com.example.ui.theme.AppTheme
import com.example.util.ImageUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun UserProfileScreen(
    uiState: SchoolUiState,
    onBack: () -> Unit,
    onSyncMemberProfile: ((name: String, mobile: String, photoBase64: String, subjects: List<String>, classes: List<String>) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val feedback = LocalFeedbackController.current
    val colors = AppTheme.colors
    val isHindi = uiState.phase10HindiLabels
    val orgId = uiState.activeOrgId
    val member = uiState.currentMember
    val uid = member?.uid?.ifBlank { "local" } ?: "local"
    val offlinePrefs = remember(context) { OfflinePrefsStore(context) }

    val initialProfile = remember(uid, orgId, member) {
        val local = offlinePrefs.loadUserProfile(uid, orgId)
        local.copy(
            displayName = local.displayName.ifBlank { member?.name.orEmpty() },
            phone = local.phone.ifBlank { member?.mobile.orEmpty() },
            photoBase64 = local.photoBase64.ifBlank { member?.teacherPhotoBase64.orEmpty() }
        )
    }

    var displayName by remember(initialProfile) { mutableStateOf(initialProfile.displayName) }
    var phone by remember(initialProfile) { mutableStateOf(initialProfile.phone) }
    var address by remember(initialProfile) { mutableStateOf(initialProfile.address) }
    var bio by remember(initialProfile) { mutableStateOf(initialProfile.bio) }
    var photoBase64 by remember(initialProfile) { mutableStateOf(initialProfile.photoBase64) }
    var savedNotice by remember { mutableStateOf(false) }

    val previewDraft = SuiteUserProfile(
        uid = uid,
        displayName = displayName,
        phone = phone,
        address = address,
        bio = bio,
        photoBase64 = photoBase64
    )
    val photoBitmap = remember(photoBase64) {
        if (photoBase64.isNotBlank()) ImageUtils.decodeBase64ToBitmap(photoBase64, maxDimPx = 256) else null
    }

    val photoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val encoded = withContext(Dispatchers.IO) {
                    ImageUtils.encodeProfilePhotoUriToBase64(context, uri)
                }
                if (encoded != null) {
                    photoBase64 = encoded
                    savedNotice = false
                } else {
                    feedback.showError(suiteUiStr(isHindi, "फ़ोटो लोड नहीं हो सकी।", "Could not read selected photo."))
                }
            }
        }
    }

    GlassBackdropCanvas(modifier = modifier.fillMaxSize().testTag("user_profile_screen")) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(
                title = suiteUiStr(isHindi, "मेरी प्रोफ़ाइल", "My Profile"),
                subtitle = suiteUiStr(isHindi, "School Report Card · फ़ोटो, नाम, फ़ोन और पता", "School Report Card · Photo, name, phone & address"),
                onNavigationClick = onBack,
                navigationContentDescription = suiteUiStr(isHindi, "वापस", "Back")
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .padding(bottom = rememberScrollBottomPadding()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (photoBitmap != null) {
                            Image(
                                bitmap = photoBitmap.asImageBitmap(),
                                contentDescription = suiteUiStr(isHindi, "प्रोफ़ाइल फ़ोटो", "Profile photo"),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(92.dp).clip(CircleShape)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(92.dp)
                                    .clip(CircleShape)
                                    .background(colors.primaryAccent.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = MessengerCatalogRules.monogramFor(displayName.ifBlank { "U" }),
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.primaryAccent
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GlassButton(
                                text = suiteUiStr(isHindi, "फ़ोटो बदलें", "Change Photo"),
                                leadingIcon = Icons.Default.PhotoCamera,
                                onClick = {
                                    photoLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier.testTag("user_profile_pick_photo_btn")
                            )
                            if (photoBase64.isNotBlank()) {
                                GlassButton(
                                    text = suiteUiStr(isHindi, "हटाएँ", "Remove"),
                                    leadingIcon = Icons.Default.DeleteOutline,
                                    variant = GlassButtonVariant.Secondary,
                                    onClick = {
                                        photoBase64 = ""
                                        savedNotice = false
                                    }
                                )
                            }
                        }
                        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = suiteUiFmt(isHindi, "प्रोफ़ाइल पूर्णता: {0}%", "Profile completeness: {0}%", previewDraft.completenessPercent),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textSecondary
                            )
                            LinearProgressIndicator(
                                progress = { previewDraft.completenessPercent / 100f },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                GlassCard(intensity = GlassIntensity.Subtle, modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassTextField(
                            value = displayName,
                            onValueChange = { displayName = it.take(80); savedNotice = false },
                            label = suiteUiStr(isHindi, "पूरा नाम", "Full Name"),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("user_profile_name_field")
                        )
                        GlassTextField(
                            value = phone,
                            onValueChange = { phone = it.take(20); savedNotice = false },
                            label = suiteUiStr(isHindi, "मोबाइल / फ़ोन नंबर", "Phone / Mobile Number"),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("user_profile_phone_field")
                        )
                        GlassTextField(
                            value = address,
                            onValueChange = { address = it.take(240); savedNotice = false },
                            label = suiteUiStr(isHindi, "पूरा पता", "Full Address"),
                            singleLine = false,
                            maxLines = 3,
                            modifier = Modifier.fillMaxWidth().testTag("user_profile_address_field")
                        )
                        GlassTextField(
                            value = bio,
                            onValueChange = { bio = it.take(160); savedNotice = false },
                            label = suiteUiStr(isHindi, "बायो / पद / परिचय", "About / Designation / Status"),
                            singleLine = false,
                            maxLines = 2,
                            modifier = Modifier.fillMaxWidth().testTag("user_profile_bio_field")
                        )
                    }
                }

                if (member != null || uiState.activeOrg != null) {
                    GlassCard(intensity = GlassIntensity.Subtle, modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                suiteUiStr(isHindi, "खाता जानकारी", "Account Details"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            if (member?.email?.isNotBlank() == true) {
                                Text(
                                    suiteUiFmt(isHindi, "ईमेल: {0}", "Email: {0}", member.email),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StatusChip(
                                    label = member?.orgRole?.name ?: if (uiState.isOwner) "OWNER" else "MEMBER",
                                    tone = StatusTone.INFO
                                )
                                uiState.activeOrg?.name?.takeIf { it.isNotBlank() }?.let { org ->
                                    StatusChip(label = org, tone = StatusTone.NEUTRAL)
                                }
                            }
                        }
                    }
                }

                if (savedNotice) {
                    StatusMessageBox(
                        tone = StatusMessageTone.SUCCESS,
                        message = suiteUiStr(isHindi, "आपकी प्रोफ़ाइल सुरक्षित सहेजी गई है।", "Your profile has been saved.")
                    )
                }

                GlassButton(
                    text = suiteUiStr(isHindi, "प्रोफ़ाइल सहेजें", "Save Profile"),
                    leadingIcon = Icons.Default.Save,
                    enabled = displayName.trim().length >= 2,
                    onClick = {
                        val toSave = previewDraft.copy(
                            displayName = displayName.trim(),
                            phone = phone.trim(),
                            address = address.trim(),
                            bio = bio.trim(),
                            photoBase64 = photoBase64,
                            updatedAtMs = System.currentTimeMillis()
                        )
                        offlinePrefs.saveUserProfile(uid, orgId, toSave)
                        if (member != null && onSyncMemberProfile != null) {
                            onSyncMemberProfile(
                                toSave.displayName,
                                toSave.phone,
                                toSave.photoBase64,
                                member.requestedSubjects,
                                member.requestedClasses
                            )
                        }
                        savedNotice = true
                        feedback.showSuccess(suiteUiStr(isHindi, "प्रोफ़ाइल सहेजी गई!", "Profile saved!"))
                    },
                    modifier = Modifier.fillMaxWidth().testTag("user_profile_save_btn")
                )

                Text(
                    text = suiteUiStr(
                        isHindi,
                        "नाम, फ़ोन व फ़ोटो सदस्य खाते में सिंक होते हैं; पता और बायो इस डिवाइस पर सुरक्षित रहते हैं।",
                        "Name, phone & photo sync with your member profile; address & about stay saved securely on this device."
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
            }
        }
    }
}
