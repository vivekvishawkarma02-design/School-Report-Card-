package com.example.ui

import com.example.domain.CashBookEntryType
import com.example.domain.CashBookSettingsConfig
import com.example.domain.ConcessionPolicySpec
import com.example.domain.CurriculumCsvImportResult
import com.example.domain.CurriculumThresholdSettings
import com.example.domain.EntityLookup
import com.example.domain.InstallmentPolicySpec
import com.example.domain.LateFinePolicySpec
import com.example.domain.SalaryRuleConfig
import com.example.domain.SiblingDiscountPolicySpec
import com.example.domain.OneTimeAdmissionFeePolicySpec
import com.example.domain.StockSettings
import com.example.domain.StockTransactionType
import com.example.domain.StudentAttendanceEntry
import com.example.domain.StudentAttendanceEditLog
import com.example.domain.SectionDailyAttendanceStatus
import com.example.domain.LibraryFineStatus

internal fun buildDialogRegistryBatch1(
    vmFor: (isHindi: Boolean) -> SchoolViewModel
): List<DialogRegistryEntry> {
    val fx = DialogRegistryFixtures
    return listOf(
        // ---------------- STOCK ----------------
        DialogRegistryEntry(
            id = "stock_multi_line_in",
            module = "Stock",
            sourceFile = "StockIssueAndSellScreen.kt",
            composableName = "StockMultiLineInDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Record Purchase (Stock-In)",
            expectedTitleHi = "स्टॉक खरीद"
        ) { hi ->
            StockMultiLineInDialog(
                isHindi = hi,
                summaries = fx.stockSummaries,
                suppliers = fx.stockSuppliers,
                onDismiss = {},
                onSubmit = { _, _, _, _, _, _ -> }
            )
        },
        DialogRegistryEntry(
            id = "stock_return_damage",
            module = "Stock",
            sourceFile = "StockIssueAndSellScreen.kt",
            composableName = "StockReturnOrDamageDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Damage / Write-off",
            expectedTitleHi = "क्षति / राइट-ऑफ"
        ) { hi ->
            StockReturnOrDamageDialog(
                isHindi = hi,
                txType = StockTransactionType.DAMAGE_LOSS,
                summary = fx.stockSummaries.first(),
                onDismiss = {},
                onConfirm = { _, _, _, _ -> }
            )
        },
        DialogRegistryEntry(
            id = "stock_take",
            module = "Stock",
            sourceFile = "StockTakeAndTransferScreens.kt",
            composableName = "StockTakeDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Physical Stock-Take",
            expectedTitleHi = "भौतिक स्टॉक मिलान",
            lazyContentExpected = true
        ) { hi ->
            StockTakeDialog(
                isHindi = hi,
                summaries = fx.stockSummaries,
                onDismiss = {},
                onSubmit = { _, _ -> }
            )
        },
        DialogRegistryEntry(
            id = "stock_transfers",
            module = "Stock",
            sourceFile = "StockTakeAndTransferScreens.kt",
            composableName = "StockTransfersDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Inter-School Stock Transfers",
            expectedTitleHi = "शाखा स्टॉक स्थानांतरण",
            expectCancelOrClose = false,
            lazyContentExpected = true
        ) { hi ->
            StockTransfersDialog(
                isHindi = hi,
                activeSchoolDocId = fx.SCHOOL_DOC_ID,
                schoolNamesByDocId = mapOf(
                    fx.SCHOOL_DOC_ID to fx.SCHOOL_NAME,
                    "sch_m7_2" to fx.secondSchoolEntity.name
                ),
                itemsInActiveSchool = fx.stockItems,
                transfers = listOf(fx.stockTransfer),
                onDismiss = {},
                onCreateTransfer = { _, _, _, _, _ -> },
                onResolveTransfer = { _, _ -> }
            )
        },
        DialogRegistryEntry(
            id = "stock_quick_start_categories",
            module = "Stock",
            sourceFile = "StockItemsAndManagersTab.kt",
            composableName = "StockQuickStartCategoriesDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Quick-Start Categories",
            expectedTitleHi = "त्वरित श्रेणियाँ"
        ) { hi ->
            StockQuickStartCategoriesDialog(isHindi = hi, onDismiss = {}, onApply = {})
        },
        DialogRegistryEntry(
            id = "stock_item_editor",
            module = "Stock",
            sourceFile = "StockItemsAndManagersTab.kt",
            composableName = "StockItemEditorDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Edit Stock Item",
            expectedTitleHi = "वस्तु संपादित करें"
        ) { hi ->
            StockItemEditorDialog(
                isHindi = hi,
                schoolDocId = fx.SCHOOL_DOC_ID,
                existing = fx.stockItems.first(),
                categories = fx.stockCategories,
                availableUnits = listOf("pcs", "set", "box"),
                defaultThreshold = 5,
                onDismiss = {},
                onSave = { _, _ -> }
            )
        },
        DialogRegistryEntry(
            id = "stock_categories_manager",
            module = "Stock",
            sourceFile = "StockItemsAndManagersTab.kt",
            composableName = "StockCategoriesManagerDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Stock Categories",
            expectedTitleHi = "स्टॉक श्रेणियाँ",
            expectCancelOrClose = false
        ) { hi ->
            StockCategoriesManagerDialog(
                isHindi = hi,
                schoolDocId = fx.SCHOOL_DOC_ID,
                categories = fx.stockCategories,
                onDismiss = {},
                onSaveCategory = {},
                onQuickStart = {}
            )
        },
        DialogRegistryEntry(
            id = "stock_suppliers_manager",
            module = "Stock",
            sourceFile = "StockItemsAndManagersTab.kt",
            composableName = "StockSuppliersManagerDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Suppliers / Vendors",
            expectedTitleHi = "आपूर्तिकर्ता / विक्रेता",
            expectCancelOrClose = false
        ) { hi ->
            StockSuppliersManagerDialog(
                isHindi = hi,
                schoolDocId = fx.SCHOOL_DOC_ID,
                suppliers = fx.stockSuppliers,
                onDismiss = {},
                onSaveSupplier = {}
            )
        },
        DialogRegistryEntry(
            id = "stock_settings",
            module = "Stock",
            sourceFile = "StockItemsAndManagersTab.kt",
            composableName = "StockSettingsDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Stock Settings",
            expectedTitleHi = "स्टॉक सेटिंग्स"
        ) { hi ->
            StockSettingsDialog(
                isHindi = hi,
                settings = StockSettings(schoolId = fx.SCHOOL_DOC_ID),
                canEditNegativePolicy = true,
                onDismiss = {},
                onSave = {}
            )
        },

        // ---------------- FEES & POLICY ----------------
        DialogRegistryEntry(
            id = "fee_receipt_preview_sheet",
            module = "Fees",
            sourceFile = "FeePaymentReceiptDialog.kt",
            composableName = "FeeReceiptPreviewBottomSheet",
            kind = ModalRegistryKind.BOTTOM_SHEET,
            expectedTitleEn = "Fee Receipt",
            expectedTitleHi = "शुल्क रसीद"
        ) { hi ->
            FeeReceiptPreviewBottomSheet(
                receipt = fx.feeReceipt,
                schoolName = fx.SCHOOL_NAME,
                isHindi = hi,
                onPrintPdf = {},
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "fee_cancel_receipt",
            module = "Fees",
            sourceFile = "FeePaymentReceiptDialog.kt",
            composableName = "CancelFeeReceiptDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Cancel Receipt",
            expectedTitleHi = "रसीद रद्द करें"
        ) { hi ->
            CancelFeeReceiptDialog(
                target = fx.feeReceipt,
                onDismiss = {},
                onConfirmCancel = { _, _, done -> done(true, null) },
                isHindi = hi
            )
        },
        DialogRegistryEntry(
            id = "fee_whatsapp_sent",
            module = "Fees",
            sourceFile = "FeePaymentReceiptDialog.kt",
            composableName = "FeeWhatsAppSentDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Did you send the WhatsApp message?",
            expectedTitleHi = "क्या आपने व्हाट्सएप संदेश भेज दिया?"
        ) { hi ->
            FeeWhatsAppSentDialog(
                studentName = fx.student.name,
                e164 = "+919876543210",
                msgTypeLabel = "Receipt",
                onDismiss = {},
                onConfirmSent = {},
                isHindi = hi
            )
        },
        DialogRegistryEntry(
            id = "fee_waive_late_fine",
            module = "Fees",
            sourceFile = "FeePolicyCollectionComponents.kt",
            composableName = "LateFineWaiveReasonDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Waive Late Fine",
            expectedTitleHi = "विलंब शुल्क माफ़ करें"
        ) { hi ->
            LateFineWaiveReasonDialog(
                fineRupees = 100,
                initialReason = "",
                isHindi = hi,
                onConfirmWaive = {},
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "fee_late_fine_policy",
            module = "Fees",
            sourceFile = "FeePolicyEditorSheets.kt",
            composableName = "LateFinePolicyEditorDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Late Fine Rule",
            expectedTitleHi = "विलंब शुल्क नियम"
        ) { hi ->
            LateFinePolicyEditorDialog(
                initial = LateFinePolicySpec(enabled = true, amountPaise = 5000L),
                isHindi = hi,
                onSave = {},
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "fee_installment_policy",
            module = "Fees",
            sourceFile = "FeePolicyEditorSheets.kt",
            composableName = "InstallmentPolicyEditorDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Installments / Quarters",
            expectedTitleHi = "किस्त / तिमाही नियम"
        ) { hi ->
            InstallmentPolicyEditorDialog(
                initial = InstallmentPolicySpec(),
                classNames = listOf("6", "7"),
                isHindi = hi,
                onSave = {},
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "fee_sibling_discount_policy",
            module = "Fees",
            sourceFile = "FeePolicyEditorSheets.kt",
            composableName = "SiblingDiscountPolicyEditorDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Sibling Discount",
            expectedTitleHi = "भाई-बहन छूट"
        ) { hi ->
            SiblingDiscountPolicyEditorDialog(
                initial = SiblingDiscountPolicySpec(),
                isHindi = hi,
                onSave = {},
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "fee_concession_policy",
            module = "Fees",
            sourceFile = "FeePolicySecondaryEditorSheets.kt",
            composableName = "ConcessionPolicyEditorDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Staff & RTE Concessions",
            expectedTitleHi = "स्टाफ और आरटीई छूट"
        ) { hi ->
            ConcessionPolicyEditorDialog(
                initial = ConcessionPolicySpec(),
                isHindi = hi,
                onSave = {},
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "fee_one_time_admission_policy",
            module = "Fees",
            sourceFile = "FeePolicySecondaryEditorSheets.kt",
            composableName = "OneTimeAdmissionPolicyEditorDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "One-Time & Caution Fee",
            expectedTitleHi = "एकमुश्त और कॉशन मनी शुल्क"
        ) { hi ->
            OneTimeAdmissionPolicyEditorDialog(
                initial = OneTimeAdmissionFeePolicySpec(),
                isHindi = hi,
                onSave = {},
                onDismiss = {}
            )
        },

        // ---------------- SALARY ----------------
        DialogRegistryEntry(
            id = "salary_profile_editor",
            module = "Salary",
            sourceFile = "SalaryAdvancesAndDialogs.kt",
            composableName = "StaffSalaryProfileEditorDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Edit Salary Profile",
            expectedTitleHi = "वेतन प्रोफ़ाइल संपादित करें"
        ) { hi ->
            StaffSalaryProfileEditorDialog(
                existing = fx.salaryProfile,
                ruleConfig = SalaryRuleConfig(),
                schoolDocId = fx.SCHOOL_DOC_ID,
                isHindi = hi,
                onDismiss = {},
                onSave = {}
            )
        },
        DialogRegistryEntry(
            id = "salary_record_adjust",
            module = "Salary",
            sourceFile = "SalaryAdvancesAndDialogs.kt",
            composableName = "SalaryRecordAdjustDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Adjust Salary",
            expectedTitleHi = "वेतन समायोजन"
        ) { hi ->
            SalaryRecordAdjustDialog(
                record = fx.salaryRecord,
                isMonthLocked = false,
                isHindi = hi,
                entityLookup = EntityLookup.EMPTY,
                onDismiss = {},
                onSave = { _, _, _, _, _, _, _, _, _, _ -> }
            )
        },
        DialogRegistryEntry(
            id = "salary_mark_paid",
            module = "Salary",
            sourceFile = "SalaryAdvancesAndDialogs.kt",
            composableName = "SalaryMarkPaidDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Mark Salary Paid",
            expectedTitleHi = "वेतन भुगतान दर्ज करें"
        ) { hi ->
            SalaryMarkPaidDialog(
                record = fx.salaryRecord,
                isMonthLocked = false,
                isHindi = hi,
                entityLookup = EntityLookup.EMPTY,
                onDismiss = {},
                onConfirmPay = { _, _, _, _, _ -> }
            )
        },
        DialogRegistryEntry(
            id = "salary_issue_advance",
            module = "Salary",
            sourceFile = "SalaryAdvancesAndDialogs.kt",
            composableName = "IssueSalaryAdvanceDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Issue Salary Advance",
            expectedTitleHi = "अग्रिम राशि दें"
        ) { hi ->
            IssueSalaryAdvanceDialog(
                profiles = listOf(fx.salaryProfile),
                isHindi = hi,
                entityLookup = EntityLookup.EMPTY,
                onDismiss = {},
                onSave = { _, _, _, _, _, _, _ -> }
            )
        },
        DialogRegistryEntry(
            id = "salary_manual_repayment",
            module = "Salary",
            sourceFile = "SalaryAdvancesAndDialogs.kt",
            composableName = "ManualAdvanceRepaymentDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Record Cash Repayment",
            expectedTitleHi = "नकद वापसी दर्ज करें"
        ) { hi ->
            ManualAdvanceRepaymentDialog(
                advance = fx.salaryAdvance,
                isHindi = hi,
                entityLookup = EntityLookup.EMPTY,
                onDismiss = {},
                onSave = { _, _, _, _, _ -> }
            )
        },
        DialogRegistryEntry(
            id = "salary_month_lock",
            module = "Salary",
            sourceFile = "SalaryAdvancesAndDialogs.kt",
            composableName = "SalaryMonthLockDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Lock Salary Month",
            expectedTitleHi = "माह लॉक करें"
        ) { hi ->
            SalaryMonthLockDialog(
                yearMonth = "2026-12",
                currentlyLocked = false,
                isHindi = hi,
                onDismiss = {},
                onConfirm = { _, _ -> }
            )
        },
        DialogRegistryEntry(
            id = "salary_post_lock_reason",
            module = "Salary",
            sourceFile = "SalaryAdvancesAndDialogs.kt",
            composableName = "PostLockReasonPromptDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Re-open / Edit Locked Month",
            expectedTitleHi = "लॉक माह संशोधन कारण"
        ) { hi ->
            PostLockReasonPromptDialog(
                yearMonth = "2026-12",
                isHindi = hi,
                onDismiss = {},
                onConfirm = {}
            )
        },

        // ---------------- LIBRARY & CASHBOOK ----------------
        DialogRegistryEntry(
            id = "library_book_editor",
            module = "Library",
            sourceFile = "LibraryDialogs.kt",
            composableName = "LibraryBookEditorDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Edit Book",
            expectedTitleHi = "पुस्तक संपादित करें"
        ) { hi ->
            LibraryBookEditorDialog(
                existingBook = fx.libraryBook,
                allBooks = listOf(fx.libraryBook),
                allLoans = listOf(fx.libraryLoan),
                settings = fx.librarySettings,
                schoolDocId = fx.SCHOOL_DOC_ID,
                isHindi = hi,
                onSave = { _, _, _ -> },
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "library_return_book",
            module = "Library",
            sourceFile = "LibraryDialogs.kt",
            composableName = "LibraryReturnBookDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Return Book",
            expectedTitleHi = "पुस्तक वापसी"
        ) { hi ->
            LibraryReturnBookDialog(
                loan = fx.libraryLoan,
                bookPricePaise = 25000L,
                settings = fx.librarySettings,
                canCollectFineToCashBook = true,
                isHindi = hi,
                onConfirmReturn = { _, _, _, _ -> },
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "library_settle_fine",
            module = "Library",
            sourceFile = "LibraryDialogs.kt",
            composableName = "LibrarySettleFineDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Settle Pending Fine",
            expectedTitleHi = "बकाया जुर्माना निपटाएँ"
        ) { hi ->
            LibrarySettleFineDialog(
                loan = fx.libraryLoan.copy(fineDuePaise = 5000L, fineStatus = LibraryFineStatus.PENDING),
                canCollectToCashBook = true,
                canWaive = true,
                isHindi = hi,
                onSettle = { _, _, _ -> },
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "library_borrower_history",
            module = "Library",
            sourceFile = "LibraryDialogs.kt",
            composableName = "LibraryBorrowerHistoryDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = fx.student.name,
            expectedTitleHi = fx.student.name,
            expectCancelOrClose = false
        ) { hi ->
            LibraryBorrowerHistoryDialog(
                borrowerName = fx.student.name,
                borrowerSubtitle = "Class 6-A",
                loans = listOf(fx.libraryLoan),
                isHindi = hi,
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "library_settings",
            module = "Library",
            sourceFile = "LibraryDialogs.kt",
            composableName = "LibrarySettingsDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Library Settings",
            expectedTitleHi = "पुस्तकालय सेटिंग्स"
        ) { hi ->
            LibrarySettingsDialog(settings = fx.librarySettings, isHindi = hi, onSave = {}, onDismiss = {})
        },
        DialogRegistryEntry(
            id = "library_book_detail",
            module = "Library",
            sourceFile = "LibraryHubAndCatalogScreen.kt",
            composableName = "LibraryBookDetailDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = fx.libraryBook.title,
            expectedTitleHi = fx.libraryBook.title,
            expectCancelOrClose = false
        ) { hi ->
            LibraryBookDetailDialog(
                book = fx.libraryBook,
                bookLoans = listOf(fx.libraryLoan),
                canManage = true,
                isHindi = hi,
                onEdit = {},
                onToggleArchive = {},
                onDelete = {},
                onReturnLoan = {},
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "library_csv_import",
            module = "Library",
            sourceFile = "LibraryDialogs.kt",
            composableName = "LibraryCsvImportDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Import Books CSV",
            expectedTitleHi = "CSV से पुस्तकें आयात करें"
        ) { hi ->
            LibraryCsvImportDialog(viewModel = vmFor(hi), isHindi = hi, onDismiss = {})
        },
        DialogRegistryEntry(
            id = "cashbook_add_edit_sheet",
            module = "CashBook",
            sourceFile = "CashBookDialogs.kt",
            composableName = "CashBookAddEditEntryDialog",
            kind = ModalRegistryKind.BOTTOM_SHEET,
            expectedTitleEn = "Add Expense",
            expectedTitleHi = "खर्च जोड़ें"
        ) { hi ->
            CashBookAddEditEntryDialog(
                isHindi = hi,
                dateIso = fx.TODAY_ISO,
                entryType = CashBookEntryType.EXPENSE,
                editingEntry = null,
                settings = CashBookSettingsConfig(schoolId = fx.SCHOOL_DOC_ID),
                isAdmin = true,
                activeAdmins = listOf(fx.ownerMember),
                onDismiss = {},
                onSaveNew = { _, _, _, _, _, _, _, _, done -> done(true, null) },
                onSaveEdit = { _, _, _, _, _, _, _, _, _, _, done -> done(true, null) }
            )
        },

        // ---------------- ATTENDANCE ----------------
        DialogRegistryEntry(
            id = "attendance_student_chooser_sheet",
            module = "Attendance",
            sourceFile = "AttendanceDailyComponents.kt",
            composableName = "AttendanceStudentChooserSheet",
            kind = ModalRegistryKind.BOTTOM_SHEET,
            expectedTitleEn = fx.student.name,
            expectedTitleHi = fx.student.name
        ) { hi ->
            AttendanceStudentChooserSheet(
                student = fx.student,
                currentEntry = StudentAttendanceEntry(),
                isHindi = hi,
                onApply = { _, _ -> },
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "attendance_exception",
            module = "Attendance",
            sourceFile = "AttendanceDailyComponents.kt",
            composableName = "AttendanceExceptionDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Mark School Exception",
            expectedTitleHi = "विद्यालय अपवाद चिह्नित करें"
        ) { hi ->
            AttendanceExceptionDialog(
                selectedDateIso = fx.TODAY_ISO,
                schoolName = fx.SCHOOL_NAME,
                initialNote = "Heavy Rain",
                isHindi = hi,
                onAddException = {},
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "attendance_edit_history",
            module = "Attendance",
            sourceFile = "AttendanceDailyComponents.kt",
            composableName = "AttendanceEditHistoryDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Attendance Edit History",
            expectedTitleHi = "हाज़िरी संपादन इतिहास",
            expectCancelOrClose = false,
            lazyContentExpected = true
        ) { hi ->
            AttendanceEditHistoryDialog(
                className = "6",
                section = "A",
                selectedDateIso = fx.TODAY_ISO,
                logs = listOf(
                    StudentAttendanceEditLog(
                        id = "log_1",
                        editorName = "R. Sharma",
                        summary = "Marked 28/30 Present",
                        clientEditedAtMs = 1765780000000L
                    )
                ),
                deletedUserUids = emptySet(),
                hasMore = false,
                isLoadingMore = false,
                isHindi = hi,
                onLoadMore = {},
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "attendance_admin_sections",
            module = "Attendance",
            sourceFile = "AttendanceDailyComponents.kt",
            composableName = "AttendanceAdminSectionsDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "All Sections Attendance",
            expectedTitleHi = "सभी सेक्शन की हाज़िरी",
            expectCancelOrClose = false,
            lazyContentExpected = true
        ) { hi ->
            AttendanceAdminSectionsDialog(
                selectedDateIso = fx.TODAY_ISO,
                schoolName = fx.SCHOOL_NAME,
                sectionStatuses = listOf(
                    SectionDailyAttendanceStatus(
                        schoolDocId = fx.SCHOOL_DOC_ID,
                        schoolName = fx.SCHOOL_NAME,
                        className = "6",
                        section = "A",
                        date = fx.TODAY_ISO,
                        taken = true,
                        totalStudents = 30,
                        presentEquivalent = 28,
                        halfDayCount = 0,
                        absentCount = 2,
                        leaveCount = 0
                    )
                ),
                isHindi = hi,
                onSelectSection = { _, _ -> },
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "attendance_add_holiday",
            module = "Attendance",
            sourceFile = "AttendanceCalendarAndReportsTabs.kt",
            composableName = "AddHolidayDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Add Holiday",
            expectedTitleHi = "अवकाश जोड़ें"
        ) { hi ->
            AddHolidayDialog(defaultDate = fx.TODAY_ISO, isHindi = hi, onAdd = {}, onDismiss = {})
        },
        DialogRegistryEntry(
            id = "attendance_add_half_working_day",
            module = "Attendance",
            sourceFile = "AttendanceCalendarAndReportsTabs.kt",
            composableName = "AddHalfWorkingDayDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Add Half Working Day",
            expectedTitleHi = "अर्ध-कार्यदिवस जोड़ें"
        ) { hi ->
            AddHalfWorkingDayDialog(defaultDate = fx.TODAY_ISO, isHindi = hi, onAdd = {}, onDismiss = {})
        },

        // ---------------- CURRICULUM ----------------
        DialogRegistryEntry(
            id = "curriculum_chapter_progress",
            module = "Curriculum",
            sourceFile = "CurriculumEditorAndDialogs.kt",
            composableName = "CurriculumChapterProgressDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = fx.curriculumChapter.title,
            expectedTitleHi = fx.curriculumChapter.title
        ) { hi ->
            CurriculumChapterProgressDialog(
                plan = fx.curriculumPlan,
                chapter = fx.curriculumChapter,
                isHindi = hi,
                onDismiss = {},
                onSave = { _, _, _ -> }
            )
        },
        DialogRegistryEntry(
            id = "curriculum_create_plan",
            module = "Curriculum",
            sourceFile = "CurriculumEditorAndDialogs.kt",
            composableName = "CurriculumCreatePlanDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Create Subject Plan",
            expectedTitleHi = "विषय योजना बनाएँ"
        ) { hi ->
            CurriculumCreatePlanDialog(
                schoolDocId = fx.SCHOOL_DOC_ID,
                session = fx.SESSION,
                availableClasses = listOf("6", "7"),
                subjectsForClass = { listOf("Mathematics", "Science") },
                isHindi = hi,
                onDismiss = {},
                onCreate = { _, _ -> }
            )
        },
        DialogRegistryEntry(
            id = "curriculum_chapter_edit",
            module = "Curriculum",
            sourceFile = "CurriculumEditorAndDialogs.kt",
            composableName = "CurriculumChapterEditDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Edit Chapter",
            expectedTitleHi = "अध्याय संपादित करें"
        ) { hi ->
            CurriculumChapterEditDialog(
                existingChapter = fx.curriculumChapter,
                isHindi = hi,
                onDismiss = {},
                onSave = {}
            )
        },
        DialogRegistryEntry(
            id = "curriculum_copy_plan",
            module = "Curriculum",
            sourceFile = "CurriculumEditorAndDialogs.kt",
            composableName = "CurriculumCopyPlanDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Copy Syllabus Plan",
            expectedTitleHi = "पाठ्यक्रम योजना कॉपी करें"
        ) { hi ->
            CurriculumCopyPlanDialog(
                allPlans = listOf(fx.curriculumPlan),
                preselectedPlan = fx.curriculumPlan,
                activeSession = fx.SESSION,
                availableClasses = listOf("6", "7"),
                subjectsForClass = { listOf("Mathematics", "Science") },
                isHindi = hi,
                onDismiss = {},
                onCopy = { _, _, _, _, _, _ -> }
            )
        },
        DialogRegistryEntry(
            id = "curriculum_csv_import",
            module = "Curriculum",
            sourceFile = "CurriculumEditorAndDialogs.kt",
            composableName = "CurriculumCsvImportDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Bulk CSV Syllabus Import",
            expectedTitleHi = "CSV पाठ्यक्रम आयात"
        ) { hi ->
            CurriculumCsvImportDialog(
                session = fx.SESSION,
                isHindi = hi,
                onPreview = { CurriculumCsvImportResult(plans = emptyList(), totalRowsParsed = 0, validChapterCount = 0, preservedProgressCount = 0, errors = emptyList()) },
                onImport = { _, _ -> },
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "curriculum_templates",
            module = "Curriculum",
            sourceFile = "CurriculumEditorAndDialogs.kt",
            composableName = "CurriculumTemplatesDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Saved Syllabus Templates",
            expectedTitleHi = "सहेजे गए टेम्पलेट",
            expectCancelOrClose = false
        ) { hi ->
            CurriculumTemplatesDialog(
                templates = listOf(fx.curriculumTemplate),
                availableClasses = listOf("6", "7"),
                subjectsForClass = { listOf("Mathematics") },
                isHindi = hi,
                onApply = { _, _, _, done -> done(true, null) },
                onDelete = {},
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "curriculum_save_template",
            module = "Curriculum",
            sourceFile = "CurriculumEditorAndDialogs.kt",
            composableName = "CurriculumSaveTemplateDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Save as Template",
            expectedTitleHi = "टेम्पलेट सहेजें"
        ) { hi ->
            CurriculumSaveTemplateDialog(
                plan = fx.curriculumPlan,
                isHindi = hi,
                onDismiss = {},
                onSave = { _, _, _ -> }
            )
        },
        DialogRegistryEntry(
            id = "curriculum_thresholds",
            module = "Curriculum",
            sourceFile = "CurriculumEditorAndDialogs.kt",
            composableName = "CurriculumThresholdsDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Curriculum Alert Thresholds",
            expectedTitleHi = "पाठ्यक्रम चेतावनी सीमा"
        ) { hi ->
            CurriculumThresholdsDialog(
                current = CurriculumThresholdSettings(schoolId = fx.SCHOOL_DOC_ID),
                isHindi = hi,
                onDismiss = {},
                onSave = { _, _ -> }
            )
        }
    )
}
