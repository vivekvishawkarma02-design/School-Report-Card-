package com.example.ui

import com.example.domain.AdmissionEnquiryRecord
import com.example.domain.DuplicateConfidence
import com.example.domain.DuplicateStudentMatch
import com.example.domain.EnquirySettingsConfig
import com.example.domain.EntityLookup
import com.example.domain.SchoolRemarkCategoryConfig
import com.example.domain.StudentLeavingEngine

internal fun buildDialogRegistryBatch2B(
    vmFor: (isHindi: Boolean) -> SchoolViewModel
): List<DialogRegistryEntry> {
    val fx = DialogRegistryFixtures
    return listOf(
        // ---------------- STUDENT REGISTER, LEAVING, DOCUMENTS, CONSENT ----------------
        DialogRegistryEntry(
            id = "student_add_edit_form",
            module = "Students",
            sourceFile = "StudentAddEditFormDialog.kt",
            composableName = "StudentRegisterAddEditDialog",
            kind = ModalRegistryKind.CUSTOM_DIALOG,
            expectedTitleEn = "Edit Student Register",
            expectedTitleHi = "छात्र विवरण संपादित करें"
        ) { hi ->
            StudentRegisterAddEditDialog(
                viewModel = vmFor(hi),
                existingStudent = fx.student,
                allSchoolStudents = listOf(fx.student, fx.secondStudent),
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "student_class_section_change",
            module = "Students",
            sourceFile = "StudentRegisterDialogs.kt",
            composableName = "StudentClassSectionChangeDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Change Class & Section"
        ) { hi ->
            StudentClassSectionChangeDialog(
                viewModel = vmFor(hi),
                student = fx.student,
                availableClasses = listOf("6", "7", "8"),
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "student_sibling_link",
            module = "Students",
            sourceFile = "StudentRegisterDialogs.kt",
            composableName = "SiblingLinkDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Link Siblings",
            expectCancelOrClose = false
        ) { hi ->
            SiblingLinkDialog(
                viewModel = vmFor(hi),
                primaryStudent = fx.student,
                allSchoolStudents = listOf(fx.student, fx.secondStudent),
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "student_duplicate_warning",
            module = "Students",
            sourceFile = "DuplicateStudentWarningDialog.kt",
            composableName = "DuplicateStudentWarningDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Possible Duplicate Student",
            expectedTitleHi = "संभावित डुप्लिकेट छात्र"
        ) { hi ->
            DuplicateStudentWarningDialog(
                matches = listOf(
                    DuplicateStudentMatch(
                        existingStudent = fx.secondStudent,
                        confidence = DuplicateConfidence.STRONG,
                        score = 92,
                        reasonsEn = listOf("Same mobile number"),
                        reasonsHi = listOf("समान मोबाइल नंबर")
                    )
                ),
                isHindi = hi,
                onOpenExistingStudent = {},
                onConfirmCreateAnyway = {},
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "student_leaving_dues_warning",
            module = "Leaving & TC",
            sourceFile = "StudentLeavingDialogs.kt",
            composableName = "LeavingDuesWarningDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Pending Dues Before TC",
            expectedTitleHi = "TC से पहले बकाया शुल्क जाँचें"
        ) { hi ->
            LeavingDuesWarningDialog(
                student = fx.student,
                duesSummary = StudentLeavingEngine.StudentLeavingDuesSummary(
                    totalRemainingDueRs = 1500,
                    itemisedLines = listOf(
                        StudentLeavingEngine.LeavingDueLineItem("Tuition Dec", "दिसंबर ट्यूशन शुल्क", 1500)
                    ),
                    isCleared = false,
                    computedTcDuesWording = "Rs. 1,500 pending"
                ),
                isOwner = true,
                isHindi = hi,
                onCollectNow = {},
                onProceedAnyway = { _, _ -> },
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "student_leave_school_confirm",
            module = "Leaving & TC",
            sourceFile = "StudentLeavingDialogs.kt",
            composableName = "LeaveSchoolConfirmDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Leave School & Issue TC",
            expectedTitleHi = "TC जारी करें"
        ) { hi ->
            LeaveSchoolConfirmDialog(
                student = fx.student,
                issueTc = true,
                initialDateIso = fx.TODAY_ISO,
                initialReason = "Parent transfer",
                isHindi = hi,
                onConfirm = { _, _ -> },
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "student_tc_cancel_checklist",
            module = "Leaving & TC",
            sourceFile = "StudentLeavingDialogs.kt",
            composableName = "TcCancelChecklistDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "TC Cancelled — Student Restored",
            expectedTitleHi = "TC रद्द हुआ — छात्र पुनः सक्रिय हैं",
            expectCancelOrClose = false
        ) { hi ->
            TcCancelChecklistDialog(
                cert = fx.certificateRecord,
                checklist = StudentLeavingEngine.TcCancelChecklist(
                    hadTransport = true,
                    previousRouteLabel = "Route 1",
                    closedPickupCount = 1
                ),
                isHindi = hi,
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "student_readmit",
            module = "Leaving & TC",
            sourceFile = "StudentLeavingDialogs.kt",
            composableName = "ReadmitStudentDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Re-admit Left Student",
            expectedTitleHi = "छात्र का पुनः प्रवेश"
        ) { hi ->
            ReadmitStudentDialog(
                student = fx.student,
                availableSessions = listOf(fx.SESSION),
                availableClasses = listOf("6", "7"),
                defaultSession = fx.SESSION,
                isHindi = hi,
                onConfirm = { _, _, _, _ -> },
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "student_bonafide_warning",
            module = "Leaving & TC",
            sourceFile = "StudentLeavingDialogs.kt",
            composableName = "BonafideWarningConfirmDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Bonafide Certificate Warning",
            expectedTitleHi = "बोनाफाइड प्रमाण पत्र चेतावनी"
        ) { hi ->
            BonafideWarningConfirmDialog(
                student = fx.student,
                warning = StudentLeavingEngine.BonafideIssueWarning(
                    hasDuplicateInSession = true,
                    existingBonafideNumber = "BF-2026-01",
                    existingBonafideDateIso = fx.TODAY_ISO
                ),
                isHindi = hi,
                onConfirm = {},
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "student_doc_entry_edit",
            module = "Documents",
            sourceFile = "StudentDocumentsUiComponents.kt",
            composableName = "StudentDocumentEntryEditDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = fx.documentType.name,
            expectedTitleHi = fx.documentType.name
        ) { hi ->
            StudentDocumentEntryEditDialog(
                item = fx.resolvedDocumentItem,
                todayIso = fx.TODAY_ISO,
                isHindi = hi,
                onDismiss = {},
                onSave = {}
            )
        },
        DialogRegistryEntry(
            id = "student_doc_quick_start",
            module = "Documents",
            sourceFile = "StudentDocumentsUiComponents.kt",
            composableName = "StudentDocumentQuickStartDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Quick-Start Document Checklist",
            expectedTitleHi = "त्वरित दस्तावेज़ सूची"
        ) { hi ->
            StudentDocumentQuickStartDialog(isHindi = hi, onDismiss = {}, onApply = {})
        },
        DialogRegistryEntry(
            id = "student_doc_bulk_update",
            module = "Documents",
            sourceFile = "StudentDocumentsUiComponents.kt",
            composableName = "StudentDocumentBulkUpdateDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Bulk Update Documents",
            expectedTitleHi = "सामूहिक दस्तावेज़ अपडेट"
        ) { hi ->
            StudentDocumentBulkUpdateDialog(
                studentCount = 12,
                docTypes = listOf(fx.documentType),
                isHindi = hi,
                onDismiss = {},
                onApply = { _, _, _, _ -> }
            )
        },
        DialogRegistryEntry(
            id = "consent_mark_received",
            module = "Consent",
            sourceFile = "StudentProfileConsentTab.kt",
            composableName = "MarkConsentReceivedDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Mark Consent Received",
            expectedTitleHi = "सहमति प्राप्त दर्ज करें"
        ) { hi ->
            MarkConsentReceivedDialog(
                student = fx.student,
                purpose = fx.consentPurpose,
                noticeVersion = "v1",
                todayIso = fx.TODAY_ISO,
                isHi = hi,
                onDismiss = {},
                onSave = {}
            )
        },
        DialogRegistryEntry(
            id = "consent_withdraw",
            module = "Consent",
            sourceFile = "StudentProfileConsentTab.kt",
            composableName = "WithdrawConsentDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Withdraw Consent",
            expectedTitleHi = "सहमति वापस लें"
        ) { hi ->
            WithdrawConsentDialog(
                purpose = fx.consentPurpose,
                existingEntry = fx.consentEntry,
                todayIso = fx.TODAY_ISO,
                isHi = hi,
                onDismiss = {},
                onConfirmWithdraw = {}
            )
        },

        // ---------------- ENQUIRY, REMARKS, PTM, GATE ----------------
        DialogRegistryEntry(
            id = "enquiry_add_edit",
            module = "Enquiry",
            sourceFile = "EnquiryScreen.kt",
            composableName = "EnquiryAddEditDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "New Admission Enquiry",
            expectedTitleHi = "नई प्रवेश पूछताछ"
        ) { hi ->
            EnquiryAddEditDialog(
                isHindi = hi,
                existing = AdmissionEnquiryRecord(
                    id = "enq_1",
                    schoolId = fx.SCHOOL_DOC_ID,
                    session = fx.SESSION,
                    childName = "Kabir Singh",
                    classWanted = "6",
                    guardianName = "Vikram Singh",
                    mobile = "9812345678",
                    enquiryDateIso = fx.TODAY_ISO,
                    nextFollowUpDateIso = fx.TODAY_ISO
                ),
                availableClasses = listOf("5", "6", "7"),
                sources = listOf("Walk-in", "Referral"),
                todayIso = fx.TODAY_ISO,
                onDismiss = {},
                onSave = { _, _, _, _, _, _, _, _, _, done -> done(true, null) }
            )
        },
        DialogRegistryEntry(
            id = "enquiry_settings",
            module = "Enquiry",
            sourceFile = "EnquiryScreen.kt",
            composableName = "EnquirySettingsDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Enquiry Sources",
            expectedTitleHi = "पूछताछ स्रोत"
        ) { hi ->
            EnquirySettingsDialog(
                isHindi = hi,
                settings = EnquirySettingsConfig(schoolId = fx.SCHOOL_DOC_ID),
                onDismiss = {},
                onSave = { _, _ -> }
            )
        },
        DialogRegistryEntry(
            id = "remark_cancel",
            module = "Remarks & PTM",
            sourceFile = "RemarksAndPtmDialogs.kt",
            composableName = "CancelRemarkDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Cancel Remark",
            expectedTitleHi = "टिप्पणी रद्द करें"
        ) { hi ->
            CancelRemarkDialog(
                remark = fx.studentRemark,
                entityLookup = EntityLookup.EMPTY,
                hi = hi,
                viewModel = vmFor(hi),
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "remark_follow_up_done",
            module = "Remarks & PTM",
            sourceFile = "RemarksAndPtmDialogs.kt",
            composableName = "FollowUpDoneDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Mark Follow-up Done",
            expectedTitleHi = "फ़ॉलो-अप पूर्ण चिह्नित करें"
        ) { hi ->
            FollowUpDoneDialog(
                remark = fx.studentRemark.copy(followUpDateIso = fx.TODAY_ISO, followUpCompleted = false),
                entityLookup = EntityLookup.EMPTY,
                hi = hi,
                viewModel = vmFor(hi),
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "remark_categories_config",
            module = "Remarks & PTM",
            sourceFile = "RemarksAndPtmDialogs.kt",
            composableName = "RemarkCategoriesConfigDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Remark Categories",
            expectedTitleHi = "टिप्पणी श्रेणियाँ"
        ) { hi ->
            RemarkCategoriesConfigDialog(
                categoryConfig = SchoolRemarkCategoryConfig(schoolId = fx.SCHOOL_DOC_ID),
                activeSchoolDocId = fx.SCHOOL_DOC_ID,
                hi = hi,
                viewModel = vmFor(hi),
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "ptm_outcome_edit",
            module = "Remarks & PTM",
            sourceFile = "RemarksAndPtmDialogs.kt",
            composableName = "PtmOutcomeEditDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = fx.student.name
        ) { hi ->
            PtmOutcomeEditDialog(
                meeting = fx.parentMeeting,
                entry = fx.ptmEntry,
                entityLookup = EntityLookup.EMPTY,
                hi = hi,
                viewModel = vmFor(hi),
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "gate_authorized_pickup_add",
            module = "Gate Register",
            sourceFile = "GateRegisterAndVisitorTabs.kt",
            composableName = "AddAuthorizedPickupPersonDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Add Authorized Pickup Person",
            expectedTitleHi = "अधिकृत व्यक्ति जोड़ें"
        ) { hi ->
            AddAuthorizedPickupPersonDialog(
                studentName = fx.student.name,
                hi = hi,
                onDismiss = {},
                onSave = { _, _, _, _ -> }
            )
        }
    )
}
