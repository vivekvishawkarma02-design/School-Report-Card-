package com.example.ui

import android.util.Base64
import com.example.domain.DocumentSignaturePrintRule
import com.example.domain.LeaveSubDateUtils
import com.example.domain.SchoolSignaturePrintConfig
import com.example.domain.SchoolSignatureVersion
import com.example.domain.SignatureDocumentType
import com.example.domain.SignatureEngine
import com.example.domain.SignatureProcessedImageResult
import com.example.domain.SignatureSlot
import com.example.util.friendlyFirestoreErrorMessage
import com.example.domain.i18n.suiteUiStr
import com.example.domain.i18n.suiteUiFmt

/**
 * ViewModel extension actions for uploading, replacing, deactivating,
 * and configuring print rules for each school's signatures and round seal.
 *
 * Strictly restricted to OWNER (`state.canManageSignatures`).
 */

fun SchoolViewModel.uploadOrReplaceSchoolSignature(
    schoolDocId: String = uiState.value.activeSchoolDocId,
    slot: SignatureSlot,
    customLabel: String = "",
    teacherId: String = "",
    imageBase64: String,
    widthPx: Int,
    heightPx: Int,
    effectiveFromIso: String = LeaveSubDateUtils.todayIso(),
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val isHindi = state.phase10HindiLabels
    if (!state.canManageSignatures) {
        val msg = suiteUiStr(isHindi, "केवल ओनर ही हस्ताक्षर या मुहर जोड़ या बदल सकते हैं।", "Only the Owner can add or replace signatures and seals.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    if (schoolDocId.isBlank()) {
        val msg = suiteUiStr(isHindi, "कृपया पहले स्कूल चुनें।", "Please select a school first.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    if (slot == SignatureSlot.CLASS_TEACHER && teacherId.trim().isBlank()) {
        val msg = suiteUiStr(isHindi, "कक्षा अध्यापक हस्ताक्षर के लिए शिक्षक चुनना आवश्यक है।", "Please select a teacher profile for the Class Teacher signature.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val resolvedLabel = when (slot) {
        SignatureSlot.CUSTOM -> customLabel.trim().ifBlank { "Accountant" }
        SignatureSlot.CLASS_TEACHER -> {
            val tName = state.effectivePhase12Teachers.firstOrNull { it.id == teacherId.trim() }?.name.orEmpty()
            customLabel.trim().ifBlank {
                if (tName.isNotBlank()) "Class Teacher ($tName)" else slot.labelEn
            }
        }
        else -> customLabel.trim().ifBlank { slot.labelEn }
    }

    val decodedBytes = runCatching { Base64.decode(imageBase64, Base64.DEFAULT) }.getOrNull()
    val validation = if (decodedBytes == null) {
        SignatureProcessedImageResult.Error(
            messageEn = "Invalid PNG image payload.",
            messageHi = "अमान्य PNG छवि डेटा।"
        )
    } else {
        SignatureEngine.validateEncodedPng(
            pngBytes = decodedBytes,
            widthPx = widthPx,
            heightPx = heightPx,
            isSeal = slot.isSeal
        )
    }
    if (validation is SignatureProcessedImageResult.Error) {
        val validationError = suiteUiStr(isHindi, validation.messageHi, validation.messageEn)
        emitMessage(validationError)
        onResult(false, validationError)
        return
    }

    val cleanEffectiveFrom = effectiveFromIso.trim().takeIf { LeaveSubDateUtils.isValidIsoDate(it) }
        ?: LeaveSubDateUtils.todayIso()
    val previousActive = state.schoolSignatures.filter { v ->
        v.schoolId == schoolDocId &&
            v.slot == slot &&
            v.active &&
            when (slot) {
                SignatureSlot.CLASS_TEACHER -> v.teacherId == teacherId.trim()
                SignatureSlot.CUSTOM -> v.label.equals(resolvedLabel, ignoreCase = true) || v.label.isBlank()
                else -> true
            }
    }

    val actor = state.currentMember?.toAccessProfile()
    if (actor == null) {
        val msg = suiteUiStr(isHindi, "सदस्य प्रोफ़ाइल उपलब्ध नहीं है।", "Member profile not loaded.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val actorName = state.currentMember.name.ifBlank { state.currentMember.email.ifBlank { "Owner" } }

    val res = signatureRepo.uploadOrReplaceSignature(
        orgId = orgId,
        schoolId = schoolDocId,
        slot = slot,
        label = resolvedLabel,
        teacherId = if (slot == SignatureSlot.CLASS_TEACHER) teacherId.trim() else "",
        imageBase64 = imageBase64,
        widthPx = widthPx,
        heightPx = heightPx,
        effectiveFromIso = cleanEffectiveFrom,
        existingVersions = state.schoolSignatures,
        actor = actor,
        actorName = actorName
    )
    res.onSuccess { created ->
        val msg = if (previousActive.isEmpty()) {
            suiteUiFmt(isHindi, "'{0}' सहेजा गया ({1} से लागू)", "Saved '{0}' (effective from {1})", created.label, created.effectiveFrom)
        } else {
            suiteUiFmt(isHindi, "'{0}' का नया संस्करण सहेजा गया (पुराने दस्तावेज़ों पर पुराना हस्ताक्षर सुरक्षित रहेगा)", "Replaced '{0}' with new version (older documents keep the previous version)", created.label)
        }
        emitMessage(msg)
        onResult(true, null)
    }.onFailure { err ->
        val msg = friendlyFirestoreErrorMessage(
            err,
            p10Label(uiState.value.phase10HindiLabels, "हस्ताक्षर सेव नहीं हो सका।", "Unable to save signature."),
            isHindi = uiState.value.phase10HindiLabels
        )
        emitMessage(msg)
        onResult(false, msg)
    }
}

fun SchoolViewModel.deactivateSchoolSignature(
    version: SchoolSignatureVersion,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val isHindi = state.phase10HindiLabels
    if (!state.canManageSignatures) {
        val msg = suiteUiStr(isHindi, "केवल ओनर ही हस्ताक्षर या मुहर निष्क्रिय कर सकते हैं।", "Only the Owner can deactivate signatures and seals.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    if (!version.active) {
        onResult(true, null)
        return
    }
    val actor = state.currentMember?.toAccessProfile()
    if (actor == null) {
        val msg = suiteUiStr(isHindi, "सदस्य प्रोफ़ाइल उपलब्ध नहीं है।", "Member profile not loaded.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val actorName = state.currentMember.name.ifBlank { state.currentMember.email.ifBlank { "Owner" } }
    signatureRepo.deactivateSignatureVersion(
        orgId = orgId,
        version = version,
        actor = actor,
        actorName = actorName
    )
        .onSuccess {
            val msg = suiteUiFmt(isHindi, "'{0}' निष्क्रिय किया गया।", "Deactivated '{0}'.", version.label)
            emitMessage(msg)
            onResult(true, null)
        }
        .onFailure { err ->
            val msg = friendlyFirestoreErrorMessage(
                err,
                p10Label(uiState.value.phase10HindiLabels, "हस्ताक्षर बंद नहीं हो सका।", "Unable to deactivate signature."),
                isHindi = uiState.value.phase10HindiLabels
            )
            emitMessage(msg)
            onResult(false, msg)
        }
}

fun SchoolViewModel.saveSchoolSignaturePrintRules(
    config: SchoolSignaturePrintConfig,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val isHindi = state.phase10HindiLabels
    if (!state.canManageSignatures) {
        val msg = suiteUiStr(isHindi, "केवल ओनर ही प्रिंट नियम बदल सकते हैं।", "Only the Owner can update signature print rules.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    if (config.schoolId.isBlank()) {
        val msg = suiteUiStr(isHindi, "कृपया पहले स्कूल चुनें।", "Please select a school first.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val actor = state.currentMember?.toAccessProfile()
    if (actor == null) {
        val msg = suiteUiStr(isHindi, "सदस्य प्रोफ़ाइल उपलब्ध नहीं है।", "Member profile not loaded.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val actorName = state.currentMember.name.ifBlank { state.currentMember.email.ifBlank { "Owner" } }
    signatureRepo.saveSchoolSignaturePrintConfig(
        orgId = orgId,
        config = config,
        actor = actor,
        actorName = actorName
    ).onSuccess {
        val msg = suiteUiStr(isHindi, "हस्ताक्षर और मुहर के प्रिंट नियम सहेजे गए।", "Saved signature & seal print rules.")
        emitMessage(msg)
        onResult(true, null)
    }.onFailure { err ->
        val msg = friendlyFirestoreErrorMessage(
            err,
            p10Label(uiState.value.phase10HindiLabels, "हस्ताक्षर प्रिंट नियम सेव नहीं हो सके।", "Unable to save signature print rules."),
            isHindi = uiState.value.phase10HindiLabels
        )
        emitMessage(msg)
        onResult(false, msg)
    }
}

fun SchoolViewModel.updateSingleDocumentSignaturePrintRule(
    schoolDocId: String = uiState.value.activeSchoolDocId,
    updatedRule: DocumentSignaturePrintRule,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val current = uiState.value.signaturePrintConfigForSchool(schoolDocId)
    val nextMap = current.rulesByDocType + (updatedRule.documentType to updatedRule)
    saveSchoolSignaturePrintRules(
        config = current.copy(schoolId = schoolDocId, rulesByDocType = nextMap),
        onResult = onResult
    )
}
