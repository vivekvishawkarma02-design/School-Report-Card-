package com.example.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.cloud.CloudMember
import com.example.domain.DayOfWeekCode
import com.example.domain.MemberStatus
import com.example.domain.TeacherProfile
import com.example.ui.design.DesignTokens
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassTextField
import com.example.ui.theme.AppTheme
import com.example.util.ImageUtils

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TeacherDetailEditDialog(
    initialTeacher: TeacherProfile,
    isNew: Boolean,
    canEdit: Boolean,
    isAdmin: Boolean = false,
    isOwner: Boolean = isAdmin,
    isHindi: Boolean = false,
    schoolItems: List<Pair<String, String>>,
    allKnownSubjects: List<String>,
    orgMembers: List<CloudMember>,
    alreadyLinkedUids: Set<String>,
    onSave: (TeacherProfile) -> Unit,
    onToggleActive: (Boolean) -> Unit,
    onPrintStaffIdCard: () -> Unit = {},
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = AppTheme.colors
    val fontScale = LocalDensity.current.fontScale
    var name by remember(initialTeacher) { mutableStateOf(initialTeacher.name) }
    var mobile by remember(initialTeacher) { mutableStateOf(initialTeacher.mobile) }
    var email by remember(initialTeacher) { mutableStateOf(initialTeacher.email) }
    var photoBase64 by remember(initialTeacher) { mutableStateOf(initialTeacher.photoBase64) }
    val selectedSchools = remember(initialTeacher) {
        mutableStateListOf<String>().apply { addAll(initialTeacher.schoolIds) }
    }
    val selectedSubjects = remember(initialTeacher) {
        mutableStateListOf<String>().apply { addAll(initialTeacher.subjects) }
    }
    var customSubjectInput by remember { mutableStateOf("") }
    var maxPerDay by remember(initialTeacher) { mutableIntStateOf(initialTeacher.maxPeriodsPerDay) }
    var maxConsecutive by remember(initialTeacher) { mutableIntStateOf(initialTeacher.maxConsecutivePeriods) }
    val selectedOffDays = remember(initialTeacher) {
        mutableStateListOf<DayOfWeekCode>().apply { addAll(initialTeacher.weeklyOffDays) }
    }
    var active by remember(initialTeacher) { mutableStateOf(initialTeacher.active) }
    var linkedMemberUid by remember(initialTeacher) { mutableStateOf(initialTeacher.linkedMemberUid) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val encoded = ImageUtils.encodeProfilePhotoUriToBase64(context, uri)
            if (encoded != null) {
                photoBase64 = encoded
            } else {
                errorMsg = if (isHindi) "चुनी हुई फ़ोटो लोड नहीं हो सकी।" else "Could not load selected image."
            }
        }
    }

    val linkableMembers = remember(orgMembers, alreadyLinkedUids) {
        orgMembers.filter {
            it.memberStatus == MemberStatus.ACTIVE && it.uid !in alreadyLinkedUids
        }.sortedBy { it.name.lowercase() }
    }

    val allSubjectChips = remember(allKnownSubjects, selectedSubjects.toList()) {
        (allKnownSubjects + selectedSubjects).map { it.trim() }.filter { it.isNotEmpty() }.distinct().sortedBy { it.lowercase() }
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = when {
            !canEdit -> if (isHindi) "शिक्षक विवरण" else "Teacher Details"
            isNew -> if (isHindi) "शिक्षक जोड़ें (बिना लॉगिन)" else "Add Teacher (No Login)"
            else -> if (isHindi) "शिक्षक संपादित करें" else "Edit Teacher"
        },
        confirmLabel = if (!canEdit) {
            if (isHindi) "बंद करें" else "Close"
        } else if (isNew) {
            if (isHindi) "शिक्षक जोड़ें" else "Add Teacher"
        } else {
            if (isHindi) "बदलाव सेव करें" else "Save Changes"
        },
        onConfirm = {
            if (!canEdit) {
                onDismiss()
                return@GlassDialog
            }
            if (name.trim().isEmpty()) {
                errorMsg = if (isHindi) "कृपया शिक्षक का नाम दर्ज करें।" else "Please enter the teacher's name."
                return@GlassDialog
            }
            errorMsg = null
            onSave(
                initialTeacher.copy(
                    name = name.trim(),
                    mobile = mobile.trim(),
                    email = email.trim(),
                    photoBase64 = photoBase64,
                    subjects = selectedSubjects.toList(),
                    schoolIds = selectedSchools.toList(),
                    maxPeriodsPerDay = maxPerDay,
                    maxConsecutivePeriods = maxConsecutive,
                    weeklyOffDays = selectedOffDays.sortedBy { it.sortOrder },
                    active = active,
                    linkedMemberUid = linkedMemberUid
                )
            )
        },
        dismissLabel = if (canEdit) (if (isHindi) "रद्द" else "Cancel") else null,
        onDismiss = if (canEdit) onDismiss else null,
        confirmTestTag = "teacher_save_button"
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
        ) {
            StudentPhotoThumbnail(
                photoBase64 = photoBase64,
                studentName = name.ifBlank { "T" },
                size = 56.dp
            )
            if (canEdit) {
                Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs + 2.dp)) {
                    GlassButton(
                        text = if (photoBase64.isBlank()) {
                            if (isHindi) "फ़ोटो जोड़ें" else "Add Photo"
                        } else {
                            if (isHindi) "फ़ोटो बदलें" else "Change Photo"
                        },
                        onClick = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        variant = GlassButtonVariant.Secondary,
                        leadingIcon = Icons.Default.AddAPhoto,
                        modifier = Modifier.testTag("teacher_pick_photo_button")
                    )
                    if (photoBase64.isNotBlank()) {
                        GlassButton(
                            text = if (isHindi) "फ़ोटो हटाएँ" else "Remove photo",
                            onClick = { photoBase64 = "" },
                            variant = GlassButtonVariant.Text,
                            isDestructive = true
                        )
                    }
                }
            }
        }

        GlassTextField(
            value = name,
            onValueChange = {
                if (canEdit) {
                    name = it
                    if (errorMsg != null) errorMsg = null
                }
            },
            readOnly = !canEdit,
            label = if (isHindi) "पूरा नाम *" else "Full Name *",
            singleLine = true,
            modifier = Modifier.testTag("teacher_name_input")
        )

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            if (AdaptiveLayoutRules.isTightLayout(maxWidth, fontScale)) {
                Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)) {
                    GlassTextField(
                        value = mobile,
                        onValueChange = { if (canEdit) mobile = it },
                        readOnly = !canEdit,
                        label = if (isHindi) "मोबाइल" else "Mobile",
                        singleLine = true,
                        modifier = Modifier.testTag("teacher_mobile_input")
                    )
                    GlassTextField(
                        value = email,
                        onValueChange = { if (canEdit) email = it },
                        readOnly = !canEdit,
                        label = if (isHindi) "ई-मेल" else "E-mail",
                        singleLine = true,
                        modifier = Modifier.testTag("teacher_email_input")
                    )
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)) {
                    Box(modifier = Modifier.weight(1f)) {
                        GlassTextField(
                            value = mobile,
                            onValueChange = { if (canEdit) mobile = it },
                            readOnly = !canEdit,
                            label = if (isHindi) "मोबाइल" else "Mobile",
                            singleLine = true,
                            modifier = Modifier.testTag("teacher_mobile_input")
                        )
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        GlassTextField(
                            value = email,
                            onValueChange = { if (canEdit) email = it },
                            readOnly = !canEdit,
                            label = if (isHindi) "ई-मेल" else "E-mail",
                            singleLine = true,
                            modifier = Modifier.testTag("teacher_email_input")
                        )
                    }
                }
            }
        }

        Text(
            text = if (isHindi) "कार्यरत स्कूल (एक या अधिक)" else "Schools They Work In (one or many)",
            style = MaterialTheme.typography.titleSmall,
            color = colors.primaryAccent
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            schoolItems.forEach { (schDocId, schName) ->
                val checked = schDocId in selectedSchools
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = DesignTokens.Spacing.minTouchTarget)
                        .clickable(enabled = canEdit) {
                            if (checked) selectedSchools.remove(schDocId) else selectedSchools.add(schDocId)
                        },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = if (canEdit) {
                            { isChecked ->
                                if (isChecked) {
                                    if (schDocId !in selectedSchools) selectedSchools.add(schDocId)
                                } else {
                                    selectedSchools.remove(schDocId)
                                }
                            }
                        } else null
                    )
                    Text(text = schName, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                }
            }
        }

        Text(
            text = if (isHindi) "पढ़ाए जाने वाले विषय" else "Subjects They Can Teach",
            style = MaterialTheme.typography.titleSmall,
            color = colors.primaryAccent
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs + 2.dp),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs + 2.dp)
        ) {
            allSubjectChips.forEach { sub ->
                val chosen = selectedSubjects.any { it.equals(sub, ignoreCase = true) }
                GlassChip(
                    label = sub,
                    selected = chosen,
                    leadingIcon = if (chosen) Icons.Default.Check else null,
                    onClick = {
                        if (canEdit) {
                            if (chosen) {
                                selectedSubjects.removeAll { it.equals(sub, ignoreCase = true) }
                            } else {
                                selectedSubjects.add(sub)
                            }
                        }
                    }
                )
            }
        }
        if (canEdit) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs + 2.dp)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    GlassTextField(
                        value = customSubjectInput,
                        onValueChange = { customSubjectInput = it },
                        label = if (isHindi) "कस्टम विषय जोड़ें" else "Add custom subject",
                        singleLine = true
                    )
                }
                GlassButton(
                    text = if (isHindi) "जोड़ें" else "Add",
                    variant = GlassButtonVariant.Secondary,
                    onClick = {
                        val clean = customSubjectInput.trim()
                        if (clean.isNotEmpty() && selectedSubjects.none { it.equals(clean, ignoreCase = true) }) {
                            selectedSubjects.add(clean)
                        }
                        customSubjectInput = ""
                    }
                )
            }
        }

        Text(
            text = if (isHindi) "पीरियड सीमाएँ" else "Period Limits",
            style = MaterialTheme.typography.titleSmall,
            color = colors.primaryAccent
        )
        StepperRow(
            label = if (isHindi) "अधिकतम पीरियड / दिन" else "Max periods per day",
            value = maxPerDay,
            min = 1,
            max = 16,
            enabled = canEdit,
            onValueChange = { maxPerDay = it },
            testTagPrefix = "teacher_max_day",
            isHindi = isHindi
        )
        StepperRow(
            label = if (isHindi) "लगातार अधिकतम पीरियड" else "Max consecutive periods",
            value = maxConsecutive,
            min = 1,
            max = 10,
            enabled = canEdit,
            onValueChange = { maxConsecutive = it },
            testTagPrefix = "teacher_max_consec",
            isHindi = isHindi
        )

        Text(
            text = if (isHindi) "साप्ताहिक अवकाश दिन" else "Weekly Off Day(s)",
            style = MaterialTheme.typography.titleSmall,
            color = colors.primaryAccent
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs + 2.dp),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs + 2.dp)
        ) {
            DayOfWeekCode.entries.forEach { day ->
                val isOff = day in selectedOffDays
                GlassChip(
                    label = day.shortLabel,
                    selected = isOff,
                    onClick = {
                        if (canEdit) {
                            if (isOff) selectedOffDays.remove(day) else selectedOffDays.add(day)
                        }
                    }
                )
            }
        }

        if (canEdit && linkableMembers.isNotEmpty()) {
            val memberOptions = listOf(
                if (isHindi) "कोई लिंक्ड लॉगिन नहीं (केवल टाइमटेबल)" else "No linked login (timetable only)"
            ) + linkableMembers.map { "${it.name.ifBlank { it.email }} (${it.orgRole.shortLabel})" }
            val currentMemberLabel = if (linkedMemberUid.isBlank()) {
                memberOptions.first()
            } else {
                val m = linkableMembers.firstOrNull { it.uid == linkedMemberUid }
                if (m != null) "${m.name.ifBlank { m.email }} (${m.orgRole.shortLabel})" else "Linked UID: $linkedMemberUid"
            }
            CompactDropdownSelector(
                label = if (isHindi) "लिंक्ड मेंबर लॉगिन" else "Linked Member Login",
                selectedValue = currentMemberLabel,
                options = memberOptions,
                onSelect = { chosen ->
                    val idx = memberOptions.indexOf(chosen)
                    linkedMemberUid = if (idx <= 0) {
                        ""
                    } else {
                        val m = linkableMembers[idx - 1]
                        if (email.isBlank() && m.email.isNotBlank()) email = m.email
                        if (mobile.isBlank() && m.mobile.isNotBlank()) mobile = m.mobile
                        m.uid
                    }
                },
                testTag = "teacher_link_member_picker"
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    if (isHindi) "सक्रिय शिक्षक" else "Active Teacher",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary
                )
                Text(
                    text = if (active) {
                        if (isHindi) "कक्षा-विषय असाइनमेंट के लिए उपलब्ध" else "Available for class-subject assignments"
                    } else {
                        if (isHindi) "निष्क्रिय (पुराने रिकॉर्ड सुरक्षित)" else "Inactive (kept for historical records)"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            Switch(
                checked = active,
                enabled = canEdit,
                onCheckedChange = { newVal ->
                    active = newVal
                    if (!isNew) onToggleActive(newVal)
                },
                modifier = Modifier.testTag("teacher_active_switch")
            )
        }

        if (!isNew && isOwner) {
            HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.6f))
            GlassButton(
                text = if (isHindi) "स्टाफ़ आईडी कार्ड प्रिंट करें" else "Print Staff ID Card",
                onClick = onPrintStaffIdCard,
                variant = GlassButtonVariant.Secondary,
                leadingIcon = Icons.Default.Badge,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("teacher_print_single_id_card_button")
            )
        }

        if (canEdit && !isNew) {
            HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.6f))
            GlassButton(
                text = if (isAdmin) {
                    if (isHindi) "हटाएँ / निष्क्रिय करें" else "Delete / Deactivate"
                } else {
                    if (isHindi) "केवल Owner" else "Owner Only"
                },
                onClick = onDelete,
                enabled = isAdmin,
                isDestructive = true,
                variant = GlassButtonVariant.Secondary,
                leadingIcon = Icons.Default.DeleteOutline,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("teacher_delete_button")
            )
        }

        errorMsg?.let { err ->
            Text(
                text = err,
                style = MaterialTheme.typography.bodySmall,
                color = colors.negativeAmount
            )
        }
    }
}

@Composable
internal fun StepperRow(
    label: String,
    value: Int,
    min: Int,
    max: Int,
    enabled: Boolean,
    onValueChange: (Int) -> Unit,
    testTagPrefix: String,
    isHindi: Boolean = false
) {
    val colors = AppTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary,
            modifier = Modifier.weight(1f)
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)
        ) {
            IconButton(
                onClick = { if (value > min) onValueChange(value - 1) },
                enabled = enabled && value > min,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("${testTagPrefix}_minus")
            ) {
                Icon(
                    Icons.Default.Remove,
                    contentDescription = if (isHindi) "$label घटाएँ" else "Decrease $label"
                )
            }
            Text(
                text = value.toString(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                modifier = Modifier.padding(horizontal = DesignTokens.Spacing.sm)
            )
            IconButton(
                onClick = { if (value < max) onValueChange(value + 1) },
                enabled = enabled && value < max,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("${testTagPrefix}_plus")
            ) {
                Icon(
                    Icons.Default.Add,
                    contentDescription = if (isHindi) "$label बढ़ाएँ" else "Increase $label"
                )
            }
        }
    }
}
