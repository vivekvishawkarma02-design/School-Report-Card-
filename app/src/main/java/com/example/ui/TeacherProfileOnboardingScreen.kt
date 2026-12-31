package com.example.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.cloud.CloudMember
import com.example.domain.DefaultSchoolTemplate
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.rememberScrollBottomPadding
import com.example.ui.theme.AppTheme
import com.example.ui.theme.calmEnterOnce
import com.example.util.ImageUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// =============================================================================
// 5. TEACHER FIRST-LOGIN PROFILE ONBOARDING SCREEN
// =============================================================================
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TeacherProfileOnboardingScreen(
    orgName: String,
    member: CloudMember,
    availableClasses: List<String>,
    availableSubjects: List<String>,
    onSaveProfile: (
        name: String,
        mobile: String,
        photoBase64: String,
        requestedSubjects: List<String>,
        requestedClasses: List<String>
    ) -> Unit,
    onSwitchOrg: () -> Unit,
    modifier: Modifier = Modifier,
    isHindi: Boolean = com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi"
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = AppTheme.colors

    var name by remember(member.name) { mutableStateOf(member.name) }
    var mobile by remember(member.mobile) { mutableStateOf(member.mobile) }
    var photoBase64 by remember(member.teacherPhotoBase64) { mutableStateOf(member.teacherPhotoBase64) }
    var customSubject by remember { mutableStateOf("") }
    var customClass by remember { mutableStateOf("") }
    var isSaving by remember { mutableStateOf(false) }

    val selectedSubjects = remember {
        mutableStateListOf<String>().apply { addAll(member.requestedSubjects) }
    }
    val selectedClasses = remember {
        mutableStateListOf<String>().apply { addAll(member.requestedClasses) }
    }

    val subjectChips = remember(availableSubjects, selectedSubjects.toList()) {
        val base = availableSubjects.ifEmpty {
            listOf("ENGLISH", "HINDI", "MATHEMATICS", "SCIENCE", "SOCIAL SCIENCE", "COMPUTER", "G.K.")
        }
        (base + selectedSubjects).distinct()
    }
    val classChips = remember(availableClasses, selectedClasses.toList()) {
        val base = availableClasses.ifEmpty { DefaultSchoolTemplate.allDefaultClasses }
        (base + selectedClasses).distinct()
    }

    val photoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val encoded = withContext(Dispatchers.IO) {
                    ImageUtils.encodeProfilePhotoUriToBase64(context, uri)
                }
                if (encoded != null) photoBase64 = encoded
            }
        }
    }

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
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        AdaptiveTitleText(
                            text = p10Label(isHindi, "अपनी शिक्षक प्रोफ़ाइल पूरी करें", "Complete Your Teacher Profile"),
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.primaryAccent
                        )
                        Text(
                            text = orgName,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    GlassButton(
                        text = p10Label(isHindi, "संगठन बदलें", "Switch Org"),
                        onClick = onSwitchOrg,
                        variant = GlassButtonVariant.Text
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
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                GlassCard(modifier = Modifier.fillMaxWidth().calmEnterOnce(index = 0)) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            StudentPhotoThumbnail(
                                photoBase64 = photoBase64,
                                studentName = name.ifBlank { "T" },
                                size = 64.dp
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                GlassButton(
                                    text = if (photoBase64.isBlank()) {
                                        p10Label(isHindi, "फ़ोटो जोड़ें (वैकल्पिक)", "Add Photo (Optional)")
                                    } else {
                                        p10Label(isHindi, "फ़ोटो बदलें", "Change Photo")
                                    },
                                    onClick = {
                                        photoLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    variant = GlassButtonVariant.Secondary,
                                    leadingIcon = Icons.Default.PhotoCamera,
                                    modifier = Modifier.testTag("teacher_profile_photo_button")
                                )
                                Text(
                                    text = p10Label(isHindi, "150 KB से कम में स्वतः आकारित", "Resized automatically under 150 KB"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                            }
                        }

                        GlassTextField(
                            value = name,
                            onValueChange = { name = it.take(120) },
                            label = p10Label(isHindi, "पूरा नाम *", "Full Name *"),
                            leadingIcon = Icons.Default.Person,
                            singleLine = true,
                            modifier = Modifier.testTag("teacher_profile_name_input")
                        )

                        GlassTextField(
                            value = mobile,
                            onValueChange = { mobile = it.take(40) },
                            label = p10Label(isHindi, "मोबाइल नंबर", "Mobile Number"),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier.testTag("teacher_profile_mobile_input")
                        )
                    }
                }

                // Subjects you teach
                GlassCard(modifier = Modifier.fillMaxWidth().calmEnterOnce(index = 1)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        AdaptiveTitleText(
                            text = p10Label(isHindi, "आपके विषय (अनुरोधित)", "Subjects You Teach (Requested)"),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.primaryAccent
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            subjectChips.forEach { sub ->
                                val picked = sub in selectedSubjects
                                GlassChip(
                                    label = sub,
                                    selected = picked,
                                    onClick = {
                                        if (picked) selectedSubjects.remove(sub) else selectedSubjects.add(sub)
                                    }
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.weight(1f)) {
                                GlassTextField(
                                    value = customSubject,
                                    onValueChange = { customSubject = it.take(40) },
                                    label = p10Label(isHindi, "अन्य विषय जोड़ें", "Add another subject"),
                                    singleLine = true
                                )
                            }
                            GlassButton(
                                text = p10Label(isHindi, "जोड़ें", "Add"),
                                onClick = {
                                    val c = customSubject.trim().uppercase()
                                    if (c.isNotEmpty() && c !in selectedSubjects) selectedSubjects.add(c)
                                    customSubject = ""
                                },
                                variant = GlassButtonVariant.Secondary
                            )
                        }
                    }
                }

                // Classes you teach
                GlassCard(modifier = Modifier.fillMaxWidth().calmEnterOnce(index = 2)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        AdaptiveTitleText(
                            text = p10Label(isHindi, "आपकी कक्षाएँ (अनुरोधित)", "Classes You Teach (Requested)"),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.primaryAccent
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            classChips.forEach { cls ->
                                val picked = cls in selectedClasses
                                GlassChip(
                                    label = cls,
                                    selected = picked,
                                    onClick = {
                                        if (picked) selectedClasses.remove(cls) else selectedClasses.add(cls)
                                    }
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.weight(1f)) {
                                GlassTextField(
                                    value = customClass,
                                    onValueChange = { customClass = it.take(24) },
                                    label = p10Label(isHindi, "अन्य कक्षा जोड़ें (उदा. 9th)", "Add another class (e.g. 9th)"),
                                    singleLine = true
                                )
                            }
                            GlassButton(
                                text = p10Label(isHindi, "जोड़ें", "Add"),
                                onClick = {
                                    val c = customClass.trim()
                                    if (c.isNotEmpty() && c !in selectedClasses) selectedClasses.add(c)
                                    customClass = ""
                                },
                                variant = GlassButtonVariant.Secondary
                            )
                        }
                    }
                }

                GlassButton(
                    text = if (isSaving) {
                        p10Label(isHindi, "प्रोफ़ाइल सहेजी जा रही है…", "Saving Profile…")
                    } else {
                        p10Label(isHindi, "प्रोफ़ाइल सहेजें व स्कूल में प्रवेश करें", "Save Profile & Enter School")
                    },
                    onClick = {
                        isSaving = true
                        onSaveProfile(name, mobile, photoBase64, selectedSubjects.toList(), selectedClasses.toList())
                    },
                    enabled = !isSaving && name.trim().isNotEmpty(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 54.dp)
                        .testTag("save_teacher_profile_button")
                )
                Spacer(modifier = Modifier.height(rememberScrollBottomPadding()))
            }
        }
    }
}
