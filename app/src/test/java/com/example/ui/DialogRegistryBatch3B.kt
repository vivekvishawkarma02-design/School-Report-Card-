package com.example.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.example.domain.ClassDiaryEntryRecord
import com.example.domain.ExamCategoryType
import com.example.domain.ExamRoomRecord
import com.example.domain.ExamScheduleRecord
import com.example.domain.FeeMessageTemplates
import com.example.domain.HomeShortcutId
import com.example.data.LegacyBackupPayload
import com.example.domain.SignatureSlot
import com.example.domain.WhatsAppBulkQueueState
import com.example.ui.design.AppBottomSheet
import com.example.ui.design.AppDialog
import com.example.ui.design.ConfirmDialog
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassSheet

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
internal fun buildDialogRegistryBatch3B(
    vmFor: (isHindi: Boolean) -> SchoolViewModel
): List<DialogRegistryEntry> {
    val fx = DialogRegistryFixtures
    return listOf(
        // ---------------- EXAMS ----------------
        DialogRegistryEntry(
            id = "exams_create_schedule",
            module = "Exams",
            sourceFile = "ExamsDialogsAndTabs.kt",
            composableName = "CreateExamDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Create Exam Schedule",
            expectedTitleHi = "परीक्षा सारणी बनाएँ"
        ) { hi ->
            CreateExamDialog(session = fx.SESSION, isHindi = hi, onDismiss = {}, onSave = { _, _ -> })
        },
        DialogRegistryEntry(
            id = "exams_add_paper",
            module = "Exams",
            sourceFile = "ExamsDialogsAndTabs.kt",
            composableName = "AddExamPaperDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Add Exam Paper",
            expectedTitleHi = "परीक्षा पेपर जोड़ें"
        ) { hi ->
            AddExamPaperDialog(
                exam = ExamScheduleRecord(
                    id = "ex_1",
                    schoolId = fx.SCHOOL_DOC_ID,
                    session = fx.SESSION,
                    examType = ExamCategoryType.HALF_YEARLY,
                    title = "Half Yearly"
                ),
                classNames = listOf("6", "7"),
                uiState = fx.uiStateFor(hi),
                isHindi = hi,
                onDismiss = {},
                onSave = { _, _, _, _, _, _, _ -> }
            )
        },
        DialogRegistryEntry(
            id = "exams_room_editor",
            module = "Exams",
            sourceFile = "ExamsDialogsAndTabs.kt",
            composableName = "ExamRoomDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Add Exam Room",
            expectedTitleHi = "परीक्षा कक्ष जोड़ें"
        ) { hi ->
            ExamRoomDialog(
                existing = ExamRoomRecord(id = "rm_1", schoolId = fx.SCHOOL_DOC_ID, roomName = "Hall 1", capacity = 36),
                isHindi = hi,
                onDismiss = {},
                onSave = { _, _, _ -> }
            )
        },
        DialogRegistryEntry(
            id = "exams_allocate_seating",
            module = "Exams",
            sourceFile = "ExamsDialogsAndTabs.kt",
            composableName = "AllocateSeatingDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Allocate Exam Seating",
            expectedTitleHi = "परीक्षा बैठने की व्यवस्था"
        ) { hi ->
            AllocateSeatingDialog(
                exam = ExamScheduleRecord(
                    id = "ex_1",
                    schoolId = fx.SCHOOL_DOC_ID,
                    session = fx.SESSION,
                    examType = ExamCategoryType.HALF_YEARLY,
                    title = "Half Yearly"
                ),
                classNames = listOf("6", "7"),
                isHindi = hi,
                onDismiss = {},
                onConfirm = { _, _ -> }
            )
        },

        // ---------------- DIARY & BIRTHDAY ----------------
        DialogRegistryEntry(
            id = "diary_delete_entry",
            module = "Diary & Birthday",
            sourceFile = "DiaryAndBirthdayDialogs.kt",
            composableName = "DiaryDeleteEntryDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Delete Diary Entry",
            expectedTitleHi = "डायरी प्रविष्टि हटाएँ"
        ) { hi ->
            DiaryDeleteEntryDialog(
                entry = ClassDiaryEntryRecord(
                    id = "dy_1",
                    schoolId = fx.SCHOOL_DOC_ID,
                    session = fx.SESSION,
                    dateIso = fx.TODAY_ISO,
                    className = "6",
                    section = "A",
                    subjectName = "Mathematics",
                    classwork = "Ex 1.2",
                    homework = "Ex 1.3",
                    authorUid = "u_owner",
                    authorName = "R. Sharma"
                ),
                hi = hi,
                viewModel = vmFor(hi),
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "diary_photo_zoom",
            module = "Diary & Birthday",
            sourceFile = "DiaryAndBirthdayDialogs.kt",
            composableName = "DiaryPhotoZoomDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Attached Photo",
            expectedTitleHi = "संलग्न फोटो",
            expectCancelOrClose = false
        ) { hi ->
            DiaryPhotoZoomDialog(photoBase64 = "", hi = hi, onDismiss = {})
        },
        DialogRegistryEntry(
            id = "birthday_card_preview",
            module = "Diary & Birthday",
            sourceFile = "DiaryAndBirthdayDialogs.kt",
            composableName = "BirthdayCardPreviewDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Birthday Wish Card",
            expectedTitleHi = "जन्मदिन शुभकामना कार्ड"
        ) { hi ->
            BirthdayCardPreviewDialog(
                item = fx.birthdayItem,
                activeSchool = fx.schoolEntity,
                hi = hi,
                context = androidx.compose.ui.platform.LocalContext.current,
                viewModel = vmFor(hi),
                onDismiss = {}
            )
        },

        // ---------------- ADS, SETTINGS, SHORTCUTS, SIGNATURES, ID CARD, WHATSAPP, COMMON ----------------
        DialogRegistryEntry(
            id = "ads_privacy_choices",
            module = "Ads & Plan",
            sourceFile = "AdSettingsAndSubscriptionCards.kt",
            composableName = "PrivacyAndAdChoicesDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Ad Privacy & Preferences",
            expectedTitleHi = "विज्ञापन गोपनीयता और प्राथमिकताएँ",
            expectCancelOrClose = false
        ) { hi ->
            PrivacyAndAdChoicesDialog(
                isHindi = hi,
                isPrivacyOptionsRequired = false,
                onDismiss = {},
                onFeedback = {}
            )
        },
        DialogRegistryEntry(
            id = "ads_quick_reward_opt_in",
            module = "Ads & Plan",
            sourceFile = "QuickRewardOptInPanel.kt",
            composableName = "QuickRewardOptInPanel",
            kind = ModalRegistryKind.CUSTOM_DIALOG,
            expectedTitleEn = "Watch a video to go ad-free",
            expectedTitleHi = "विज्ञापन-रहित करने के लिए वीडियो देखें"
        ) { hi ->
            QuickRewardOptInPanel(
                quickMinutes = 30,
                isHindi = hi,
                onWatchVideo = {},
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "settings_legacy_backup_migration",
            module = "Settings",
            sourceFile = "SettingsScreen.kt",
            composableName = "LegacyBackupMigrationDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Import Older Backup Format"
        ) {
            LegacyBackupMigrationDialog(
                payload = LegacyBackupPayload(
                    settings = com.example.data.SchoolSettingsEntity(),
                    suggestedSchools = emptyList<com.example.data.LegacySuggestedSchool>(),
                    subjects = emptyList<com.example.data.LegacyBackupSubject>(),
                    students = listOf(
                        com.example.data.LegacyBackupStudent(
                            oldId = 101L,
                            session = fx.SESSION,
                            admNo = "A-101",
                            name = "Aarav Sharma",
                            fatherName = "R. Sharma",
                            motherName = "S. Sharma",
                            dob = "2014-05-10",
                            mobile = "9876543210",
                            address = "Jaipur",
                            photoBase64 = "",
                            className = "6",
                            section = "A",
                            rollNo = 1,
                            isSample = false
                        )
                    ),
                    marks = emptyList<com.example.data.MarkEntity>(),
                    coScholastic = emptyList<com.example.data.CoScholasticEntity>(),
                    termInfos = emptyList<com.example.data.TermInfoEntity>()
                ),
                existingSchools = listOf(fx.schoolEntity),
                onConfirm = {},
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "settings_single_input",
            module = "Settings",
            sourceFile = "SettingsScreen.kt",
            composableName = "SingleInputDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Add Academic Session"
        ) {
            SingleInputDialog(
                title = "Add Academic Session",
                label = "Session (YYYY-YYYY)",
                initialValue = "2027-2028",
                confirmLabel = "Add",
                onConfirm = {},
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "home_edit_shortcuts",
            module = "Home",
            sourceFile = "HomeDailyWorkComponents.kt",
            composableName = "EditHomeShortcutsDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Pin Quick Actions",
            expectedTitleHi = "त्वरित कार्य चुनें"
        ) { hi ->
            EditHomeShortcutsDialog(
                availableShortcuts = HomeShortcutId.entries.take(6),
                currentPinned = HomeShortcutId.entries.take(3),
                isHindi = hi,
                onDismiss = {},
                onSave = {},
                onResetToDefaults = {}
            )
        },
        DialogRegistryEntry(
            id = "signatures_upload_draw",
            module = "Signatures",
            sourceFile = "SignatureEditorComponents.kt",
            composableName = "SignatureUploadAndDrawDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Principal Signature",
            expectedTitleHi = "प्रधानाचार्य हस्ताक्षर"
        ) { hi ->
            SignatureUploadAndDrawDialog(
                target = SignatureEditorTarget(
                    schoolDocId = fx.SCHOOL_DOC_ID,
                    slot = SignatureSlot.PRINCIPAL,
                    initialLabel = "Principal"
                ),
                schoolName = fx.SCHOOL_NAME,
                isHindi = hi,
                onDismiss = {},
                onSaveProcessed = { _, _, _ -> }
            )
        },
        DialogRegistryEntry(
            id = "id_card_staff_selection",
            module = "ID Cards",
            sourceFile = "IdCardBatchPreviewComponents.kt",
            composableName = "StaffIdCardSelectionDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Select Staff for ID Cards",
            expectedTitleHi = "आईडी कार्ड के लिए स्टाफ चुनें"
        ) { hi ->
            StaffIdCardSelectionDialog(
                allStaffSubjects = listOf(fx.idCardSubjectData),
                isHindi = hi,
                onDismiss = {},
                onConfirmSelection = {}
            )
        },
        DialogRegistryEntry(
            id = "whatsapp_bulk_queue",
            module = "WhatsApp",
            sourceFile = "WhatsAppShareComponents.kt",
            composableName = "WhatsAppBulkQueueDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Fee Reminders Queue",
            expectedTitleHi = "शुल्क अनुस्मारक कतार",
            expectCancelOrClose = false
        ) { hi ->
            WhatsAppBulkQueueDialog(
                queueState = WhatsAppBulkQueueState(
                    titleEn = "Fee Reminders Queue",
                    titleHi = "शुल्क अनुस्मारक कतार"
                ),
                sentLogs = emptyList(),
                isHindi = hi,
                onUpdateState = {},
                onMarkItemSent = { _, _ -> },
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "whatsapp_templates",
            module = "WhatsApp",
            sourceFile = "WhatsAppShareComponents.kt",
            composableName = "SchoolWhatsAppTemplatesDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "School WhatsApp Templates (10)",
            expectedTitleHi = "व्हाट्सएप संदेश टेम्पलेट (10)"
        ) { hi ->
            SchoolWhatsAppTemplatesDialog(
                initialTemplates = FeeMessageTemplates(),
                isOwner = true,
                isHindi = hi,
                onSaveTemplates = { _, done -> done(true) },
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "common_confirm_danger",
            module = "Common",
            sourceFile = "CommonComponents.kt",
            composableName = "ConfirmDangerDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Delete Record?"
        ) {
            ConfirmDangerDialog(
                title = "Delete Record?",
                message = "This action permanently removes the selected record.",
                confirmLabel = "Delete",
                onConfirm = {},
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "parent_link_self_test_fullscreen",
            module = "Parent Link",
            sourceFile = "ParentLinkSelfTestScreen.kt",
            composableName = "ParentLinkSelfTestDialog",
            kind = ModalRegistryKind.FULL_SCREEN,
            expectedTitleEn = "Parent Link Self-Test",
            expectedTitleHi = "अभिभावक लिंक स्व-जाँच",
            expectCancelOrClose = false
        ) { hi ->
            ParentLinkSelfTestDialog(
                uiState = fx.uiStateFor(hi),
                viewModel = null,
                initialStudent = fx.student,
                onDismiss = {}
            )
        },

        // ---------------- SHARED MODAL PRIMITIVES & SHEET LISTS ----------------
        DialogRegistryEntry(
            id = "primitive_confirm_dialog",
            module = "Design Primitives",
            sourceFile = "AppDialogsAndSheets.kt",
            composableName = "ConfirmDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Confirm Action",
            expectedTitleHi = "कार्य की पुष्टि करें"
        ) { hi ->
            ConfirmDialog(
                title = p10Label(hi, "कार्य की पुष्टि करें", "Confirm Action"),
                message = p10Label(hi, "क्या आप इस परिवर्तन को सहेजना चाहते हैं?", "Do you want to save this change?"),
                confirmLabel = p10Label(hi, "हटाएँ", "Delete"),
                onConfirm = {},
                onDismiss = {},
                dismissLabel = p10Label(hi, "रद्द करें", "Cancel"),
                destructive = true
            )
        },
        DialogRegistryEntry(
            id = "primitive_app_dialog_lazy",
            module = "Design Primitives",
            sourceFile = "AppDialogsAndSheets.kt",
            composableName = "AppDialog(lazyContent)",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Audit List",
            expectedTitleHi = "ऑडिट सूची",
            lazyContentExpected = true
        ) { hi ->
            AppDialog(
                onDismissRequest = {},
                title = p10Label(hi, "ऑडिट सूची", "Audit List"),
                confirmLabel = p10Label(hi, "ठीक है", "Done"),
                dismissLabel = p10Label(hi, "बंद करें", "Close"),
                onConfirm = {},
                lazyContent = {
                    items(12) { idx ->
                        Text(
                            text = p10Label(hi, "प्रविष्टि #$idx", "Entry #$idx"),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("primitive_app_dialog_lazy_row_$idx")
                        )
                    }
                }
            )
        },
        DialogRegistryEntry(
            id = "primitive_app_bottom_sheet_lazy",
            module = "Design Primitives",
            sourceFile = "AppDialogsAndSheets.kt",
            composableName = "AppBottomSheet(lazyContent)",
            kind = ModalRegistryKind.BOTTOM_SHEET,
            expectedTitleEn = "Picker List",
            expectedTitleHi = "चयन सूची",
            lazyContentExpected = true
        ) { hi ->
            AppBottomSheet(
                onDismissRequest = {},
                title = p10Label(hi, "चयन सूची", "Picker List"),
                lazyContent = {
                    items(15) { idx ->
                        Text(
                            text = p10Label(hi, "विकल्प #$idx", "Option #$idx"),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("primitive_sheet_lazy_row_$idx")
                        )
                    }
                },
                footer = {
                    Text(
                        text = p10Label(hi, "सहेजने के लिए चुनें", "Select an option to save"),
                        modifier = Modifier.testTag("primitive_sheet_footer_text")
                    )
                }
            )
        },
        DialogRegistryEntry(
            id = "primitive_glass_sheet_lazy",
            module = "Design Primitives",
            sourceFile = "GlassOverlays.kt",
            composableName = "GlassSheet(lazyContent)",
            kind = ModalRegistryKind.BOTTOM_SHEET,
            expectedTitleEn = "Details Sheet",
            expectedTitleHi = "विवरण शीट",
            lazyContentExpected = true
        ) { hi ->
            GlassSheet(
                onDismissRequest = {},
                title = p10Label(hi, "विवरण शीट", "Details Sheet"),
                lazyContent = {
                    items(10) { idx ->
                        Text(
                            text = p10Label(hi, "विवरण #$idx", "Detail #$idx"),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("primitive_glass_sheet_lazy_row_$idx")
                        )
                    }
                }
            )
        },
        DialogRegistryEntry(
            id = "primitive_glass_dialog_column",
            module = "Design Primitives",
            sourceFile = "GlassOverlays.kt",
            composableName = "GlassDialog(Column)",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Quick Note",
            expectedTitleHi = "त्वरित टिप्पणी"
        ) { hi ->
            GlassDialog(
                onDismissRequest = {},
                title = p10Label(hi, "त्वरित टिप्पणी", "Quick Note"),
                confirmLabel = p10Label(hi, "सहेजें", "Save"),
                dismissLabel = p10Label(hi, "रद्द करें", "Cancel"),
                onConfirm = {}
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(p10Label(hi, "सामान्य एकल स्क्रॉल संवाद", "Standard single-scroll dialog body"))
                }
            }
        }
    )
}
