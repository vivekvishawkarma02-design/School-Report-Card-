package com.example.ui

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.ConsentPurposeDefinition
import com.example.ui.design.AppDatePickerField
import com.example.ui.design.Avatar
import com.example.ui.design.DesignTokens
import com.example.ui.design.FormField
import com.example.ui.design.SecondaryButton
import com.example.ui.design.SectionHeader
import com.example.ui.design.TextActionButton
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StudentBasicDetailsFormSection(
    isHindi: Boolean,
    photoBase64: String,
    onChoosePhoto: () -> Unit,
    onRemovePhoto: () -> Unit,
    name: String,
    onNameChange: (String) -> Unit,
    nameError: String?,
    nameFocus: FocusRequester,
    admNo: String,
    onAdmNoChange: (String) -> Unit,
    admNoError: String?,
    admNoFocus: FocusRequester,
    admissionDate: String,
    onAdmissionDateChange: (String) -> Unit,
    availableClasses: List<String>,
    className: String,
    onClassNameChange: (String) -> Unit,
    section: String,
    onSectionChange: (String) -> Unit,
    sectionError: String?,
    sectionFocus: FocusRequester,
    rollNoText: String,
    onRollNoChange: (String) -> Unit,
    rollError: String?,
    rollFocus: FocusRequester,
    dob: String,
    onDobChange: (String) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
    ) {
        SectionHeader(
            title = p10Label(isHindi, "बुनियादी विवरण व कक्षा", "Basic & Class Details"),
            isHindi = isHindi
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md),
            modifier = Modifier.fillMaxWidth()
        ) {
            Avatar(
                name = name.ifBlank { "S" },
                photoBase64 = photoBase64,
                size = 64.dp,
                contentDescription = p10Label(isHindi, "छात्र फ़ोटो", "Student photo")
            )
            Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)) {
                SecondaryButton(
                    text = if (photoBase64.isBlank()) {
                        p10Label(isHindi, "फ़ोटो चुनें", "Choose Photo")
                    } else {
                        p10Label(isHindi, "फ़ोटो बदलें", "Change Photo")
                    },
                    isHindi = isHindi,
                    onClick = onChoosePhoto
                )
                if (photoBase64.isNotBlank()) {
                    TextActionButton(
                        text = p10Label(isHindi, "फ़ोटो हटाएँ", "Remove Photo"),
                        isHindi = isHindi,
                        onClick = onRemovePhoto
                    )
                }
            }
        }

        FormField(
            value = name,
            onValueChange = onNameChange,
            label = p10Label(isHindi, "छात्र का पूरा नाम *", "Student Full Name *"),
            errorText = nameError,
            singleLine = true,
            focusRequester = nameFocus,
            fieldTestTag = "register_dialog_name_input",
            isHindi = isHindi
        )

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
            if (tight) {
                Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)) {
                    FormField(
                        value = admNo,
                        onValueChange = onAdmNoChange,
                        label = p10Label(isHindi, "प्रवेश संख्या *", "Admission No. *"),
                        errorText = admNoError,
                        singleLine = true,
                        focusRequester = admNoFocus,
                        fieldTestTag = "register_dialog_admno_input",
                        isHindi = isHindi
                    )
                    AppDatePickerField(
                        isoDateValue = admissionDate,
                        onIsoDateSelected = onAdmissionDateChange,
                        label = p10Label(isHindi, "प्रवेश तिथि", "Admission Date"),
                        isHindi = isHindi,
                        fieldTestTag = "register_dialog_admission_date_field"
                    )
                }
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        FormField(
                            value = admNo,
                            onValueChange = onAdmNoChange,
                            label = p10Label(isHindi, "प्रवेश संख्या *", "Admission No. *"),
                            errorText = admNoError,
                            singleLine = true,
                            focusRequester = admNoFocus,
                            fieldTestTag = "register_dialog_admno_input",
                            isHindi = isHindi
                        )
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        AppDatePickerField(
                            isoDateValue = admissionDate,
                            onIsoDateSelected = onAdmissionDateChange,
                            label = p10Label(isHindi, "प्रवेश तिथि", "Admission Date"),
                            isHindi = isHindi,
                            fieldTestTag = "register_dialog_admission_date_field"
                        )
                    }
                }
            }
        }

        Text(
            text = p10Label(isHindi, "कक्षा चुनें *", "Class *"),
            style = DesignTokens.Type.scaledTextStyle(
                MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                isHindi = isHindi
            ),
            color = MaterialTheme.colorScheme.onSurface
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)
        ) {
            availableClasses.forEach { cls ->
                GlassChip(
                    label = cls,
                    selected = className.equals(cls, ignoreCase = true),
                    onClick = { onClassNameChange(cls) }
                )
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
            if (tight) {
                Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            FormField(
                                value = section,
                                onValueChange = onSectionChange,
                                label = p10Label(isHindi, "सेक्शन *", "Section *"),
                                errorText = sectionError,
                                singleLine = true,
                                focusRequester = sectionFocus,
                                isHindi = isHindi
                            )
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            FormField(
                                value = rollNoText,
                                onValueChange = onRollNoChange,
                                label = p10Label(isHindi, "रोल नं. *", "Roll No. *"),
                                errorText = rollError,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                focusRequester = rollFocus,
                                isHindi = isHindi
                            )
                        }
                    }
                    AppDatePickerField(
                        isoDateValue = dob,
                        onIsoDateSelected = onDobChange,
                        label = p10Label(isHindi, "जन्म तिथि", "Date of Birth"),
                        isHindi = isHindi,
                        fieldTestTag = "register_dialog_dob_field"
                    )
                }
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        FormField(
                            value = section,
                            onValueChange = onSectionChange,
                            label = p10Label(isHindi, "सेक्शन *", "Section *"),
                            errorText = sectionError,
                            singleLine = true,
                            focusRequester = sectionFocus,
                            isHindi = isHindi
                        )
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        FormField(
                            value = rollNoText,
                            onValueChange = onRollNoChange,
                            label = p10Label(isHindi, "रोल नं. *", "Roll No. *"),
                            errorText = rollError,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            focusRequester = rollFocus,
                            isHindi = isHindi
                        )
                    }
                    Box(modifier = Modifier.weight(1.35f)) {
                        AppDatePickerField(
                            isoDateValue = dob,
                            onIsoDateSelected = onDobChange,
                            label = p10Label(isHindi, "जन्म तिथि", "Date of Birth"),
                            isHindi = isHindi,
                            fieldTestTag = "register_dialog_dob_field"
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun StudentParentContactFormSection(
    isHindi: Boolean,
    fatherName: String,
    onFatherNameChange: (String) -> Unit,
    motherName: String,
    onMotherNameChange: (String) -> Unit,
    mobile: String,
    onMobileChange: (String) -> Unit,
    secondMobile: String,
    onSecondMobileChange: (String) -> Unit,
    address: String,
    onAddressChange: (String) -> Unit,
    previousSchool: String,
    onPreviousSchoolChange: (String) -> Unit,
    siblingGroupId: String,
    onSiblingGroupIdChange: (String) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
    ) {
        SectionHeader(
            title = p10Label(isHindi, "अभिभावक, संपर्क व पता", "Parent / Guardian & Contact"),
            isHindi = isHindi
        )

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
            if (tight) {
                Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)) {
                    FormField(
                        value = fatherName,
                        onValueChange = onFatherNameChange,
                        label = p10Label(isHindi, "पिता का नाम", "Father Name"),
                        singleLine = true,
                        fieldTestTag = "register_dialog_father_input",
                        isHindi = isHindi
                    )
                    FormField(
                        value = motherName,
                        onValueChange = onMotherNameChange,
                        label = p10Label(isHindi, "माता का नाम", "Mother Name"),
                        singleLine = true,
                        fieldTestTag = "register_dialog_mother_input",
                        isHindi = isHindi
                    )
                    FormField(
                        value = mobile,
                        onValueChange = onMobileChange,
                        label = p10Label(isHindi, "अभिभावक मोबाइल", "Guardian Mobile"),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        fieldTestTag = "register_dialog_mobile_input",
                        isHindi = isHindi
                    )
                    FormField(
                        value = secondMobile,
                        onValueChange = onSecondMobileChange,
                        label = p10Label(isHindi, "वैकल्पिक मोबाइल", "Second Mobile"),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        fieldTestTag = "register_dialog_second_mobile_input",
                        isHindi = isHindi
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            FormField(
                                value = fatherName,
                                onValueChange = onFatherNameChange,
                                label = p10Label(isHindi, "पिता का नाम", "Father Name"),
                                singleLine = true,
                                fieldTestTag = "register_dialog_father_input",
                                isHindi = isHindi
                            )
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            FormField(
                                value = motherName,
                                onValueChange = onMotherNameChange,
                                label = p10Label(isHindi, "माता का नाम", "Mother Name"),
                                singleLine = true,
                                fieldTestTag = "register_dialog_mother_input",
                                isHindi = isHindi
                            )
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            FormField(
                                value = mobile,
                                onValueChange = onMobileChange,
                                label = p10Label(isHindi, "अभिभावक मोबाइल", "Guardian Mobile"),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                fieldTestTag = "register_dialog_mobile_input",
                                isHindi = isHindi
                            )
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            FormField(
                                value = secondMobile,
                                onValueChange = onSecondMobileChange,
                                label = p10Label(isHindi, "वैकल्पिक मोबाइल", "Second Mobile"),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                fieldTestTag = "register_dialog_second_mobile_input",
                                isHindi = isHindi
                            )
                        }
                    }
                }
            }
        }

        FormField(
            value = address,
            onValueChange = onAddressChange,
            label = p10Label(isHindi, "निवास का पता", "Residential Address"),
            singleLine = false,
            maxLines = 2,
            isHindi = isHindi
        )

        FormField(
            value = previousSchool,
            onValueChange = onPreviousSchoolChange,
            label = p10Label(isHindi, "पिछला स्कूल", "Previous School"),
            singleLine = true,
            isHindi = isHindi
        )

        FormField(
            value = siblingGroupId,
            onValueChange = onSiblingGroupIdChange,
            label = p10Label(isHindi, "भाई-बहन फ़ैमिली कोड (वैकल्पिक)", "Sibling Family Code (optional)"),
            placeholder = p10Label(
                isHindi,
                "उदा. FAM-SHARMA या भाई-बहन बटन से लिंक करें",
                "e.g., FAM-SHARMA or link via Siblings button"
            ),
            singleLine = true,
            isHindi = isHindi
        )
    }
}

@Composable
internal fun StudentDpdpConsentsFormSection(
    isHindi: Boolean,
    requireConsentBeforeAdmissionComplete: Boolean,
    admissionConsentPurposes: List<ConsentPurposeDefinition>,
    checkedAdmissionConsentKeys: Set<String>,
    onToggleConsentKey: (String, Boolean) -> Unit,
    admissionRequiredDocs: List<String>
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
    ) {
        SectionHeader(
            title = p10Label(isHindi, "सहमति व दस्तावेज़", "DPDP Consents & Documents"),
            isHindi = isHindi
        )
        if (admissionConsentPurposes.isNotEmpty()) {
            Text(
                text = if (requireConsentBeforeAdmissionComplete) {
                    if (isHindi) "आवश्यक चिह्नित सहमतियाँ प्रवेश के लिए अनिवार्य हैं।"
                    else "Purposes marked Required must be checked before saving."
                } else {
                    if (isHindi) "वैकल्पिक — आप अभी या बाद में छात्र प्रोफ़ाइल से सहमति दर्ज कर सकते हैं।"
                    else "Optional (non-blocking) — you can mark consents now or later on Student Profile."
                },
                style = DesignTokens.Type.scaledTextStyle(
                    MaterialTheme.typography.bodySmall,
                    isHindi = isHindi
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            admissionConsentPurposes.forEach { purpose ->
                val isChecked = purpose.key in checkedAdmissionConsentKeys
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = DesignTokens.Spacing.minTouchTarget),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = isChecked,
                        onCheckedChange = { checked -> onToggleConsentKey(purpose.key, checked) },
                        modifier = Modifier.testTag("admission_consent_cb_${purpose.key}")
                    )
                    Text(
                        text = purpose.displayName(isHindi) +
                            if (purpose.requiredForAdmission) {
                                if (isHindi) " *" else " (Required)"
                            } else {
                                ""
                            },
                        style = DesignTokens.Type.scaledTextStyle(
                            MaterialTheme.typography.bodySmall,
                            isHindi = isHindi
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
        if (admissionRequiredDocs.isNotEmpty()) {
            StatusMessageBox(
                tone = StatusMessageTone.INFO,
                title = p10Label(
                    isHindi,
                    "प्रवेश दस्तावेज़ चेकलिस्ट (${admissionRequiredDocs.size})",
                    "Admission Document Checklist (${admissionRequiredDocs.size})"
                ),
                message = p10Label(
                    isHindi,
                    "आवश्यक दस्तावेज़: ${admissionRequiredDocs.joinToString(", ")} — प्रवेश के बाद छात्र प्रोफ़ाइल के 'दस्तावेज़' टैब में स्थिति चिह्नित करें।",
                    "Required documents: ${admissionRequiredDocs.joinToString(", ")} — mark received status under Student Profile → Documents after saving."
                ),
                modifier = Modifier
                    .padding(top = DesignTokens.Spacing.xs)
                    .testTag("admission_documents_checklist_preview")
            )
        }
    }
}
