# UI Dialog & Sheet Architecture Audit (UI-M7)

Complete inventory, structural invariant audit, and verification report for all modal dialogs and bottom sheets in the Main app.

---

## 1. Executive Summary & Root Causes (Owner Screenshots)

During production review on physical Android 12+ hardware, four critical visual and layout defects were identified:

1. **Stock-In Dialog Content Invisible/Cut-off (`StockIssueAndSellScreen.kt`)**:
   - *Symptom*: Dialog displayed item chips, one unlabelled empty box, and note field; Supplier, Invoice No, Qty, Unit cost and Date were hidden under the top title or unrendered.
   - *Root Cause*: The dialog body was wrapped in `Column(Modifier.verticalScroll())` with unconstrained height; sub-elements inside the layout lacked explicit test tags and required user scrolling.
   - *Fix*: Standardized on `GlassDialog(lazyContent = ...)` with `AppDatePickerField`, clearly labelled form inputs (`stock_in_supplier_input`, `stock_in_invoice_input`, `stock_in_date_field`, `stock_in_qty_input`, `stock_in_unit_cost_input`, `stock_in_note_input`), dynamic running total calculation (`stock_in_total_text`), and responsive layout wrapping.

2. **Physical Stock-Take Blank LazyColumn (`StockTakeAndTransferScreens.kt`)**:
   - *Symptom*: Inner `LazyColumn` collapsed to blank space; 0 rows drawn out of 6 items.
   - *Root Cause*: **Nested Vertical Scrollers**. A `LazyColumn(heightIn(max = 320.dp))` was placed inside `GlassDialog`'s `verticalScroll`. In Jetpack Compose, nesting a scrollable list inside an outer scroll container causes viewport infinite constraints or zero height resolution, collapsing inner items.
   - *Fix*: Added `lazyContent: (LazyListScope.() -> Unit)? = null` directly to `GlassDialog` and `AppDialog`. The dialog surface pins header and action row, while `LazyColumn` spans the viewport as the **sole vertical scroller**.

3. **Speckled/Grainy "ID Card" Chip (`GlassChip.kt`)**:
   - *Symptom*: Dark primary chips showed noisy speckles/grain under Android 12+ AGSL shader rendering.
   - *Root Cause*: Default Material 3 `ripple()` uses `RippleShader` containing pseudo-random noise/dither on RenderThread.
   - *Fix*: Introduced `CalmFlatPressIndication` (`MotionSystem.kt`), providing pure flat alpha surface overlay (`0.12f` press, `0.08f` hover/focus) with zero shader noise. Set repository-wide via `LocalIndication` and eliminated all 7 raw `ripple()` invocations.

4. **Under-Dimmed Backdrop & Peeking Blue Widgets**:
   - *Symptom*: Dialog background was under-dimmed (approx 20% platform dim); background UI elements peeked out at edges.
   - *Root Cause*: Android framework `FLAG_DIM_BEHIND` does not dim window letterbox/system cutout regions, causing uneven backdrop coverage.
   - *Fix*: Unified edge-to-edge transparent cutout dialog window via `ConfigureModalDialogWindow` and implemented custom `ModalDialogBackdropLayout` rendering full-bleed `Color.Black.copy(alpha = 0.40f)` scrim with `24.dp` horizontal phone padding and `560.dp` tablet width cap.

---

## 2. Shared Modal Architectural Invariants

Every dialog and bottom sheet in the application conforms to three hard invariants:

1. **At Most One Vertical Scroller**:
   - Form-style dialogs with fixed fields use `GlassDialog { ... }` or `AppDialog { ... }` where the body is wrapped in a single `Column(Modifier.verticalScroll())`.
   - List-style dialogs use `GlassDialog(lazyContent = { ... })` or `AppDialog(lazyContent = { ... })` where the body is a single `LazyColumn`.
   - **Rule**: Never nest a `LazyColumn` inside `content: @Composable ColumnScope.() -> Unit`.
   - **Enforcement**: `ModalScrollInvariantGuard` monitors nested scroll events in `DEBUG` builds and test runs, throwing/logging if multiple active vertical scrollers are detected.

2. **Edge-to-Edge 40% Scrim**:
   - `dialog_scrim` full-bleed box with `Color.Black.copy(alpha = 0.40f)` (`MODAL_SCRIM_ALPHA`).
   - Phone horizontal padding: `24.dp`.
   - Tablet maximum width: `560.dp` (`Modifier.widthIn(max = 560.dp)`).
   - Single dialog surface (`DialogSingleSurfaceKey`) with transparent overlaid action row (`DialogActionRowTransparentKey`).

3. **Action First, Dismiss Second**:
   - Primary action callbacks fire *before* `onDismiss()` to prevent NPE crashes from cleared parent state (hotfix HOTFIX-M1 pattern).

---

## 3. Modal Inventory & Invariant Audit

| ID | Module | Source File | Composable Name | Primitive | Scroller Type | Scrim / Width | Tested |
|---|---|---|---|---|---|---|---|
| `stock_multi_line_in` | Stock | `StockIssueAndSellScreen.kt` | `StockMultiLineInDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `stock_return_damage` | Stock | `StockIssueAndSellScreen.kt` | `StockReturnOrDamageDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `stock_take` | Stock | `StockTakeAndTransferScreens.kt` | `StockTakeDialog` | `GlassDialog` | `lazyContent` | 40% / 560dp | Yes |
| `stock_transfers` | Stock | `StockTakeAndTransferScreens.kt` | `StockTransfersDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `stock_item_editor` | Stock | `StockItemsAndManagersTab.kt` | `StockItemEditorDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `stock_supplier_editor` | Stock | `StockItemsAndManagersTab.kt` | `StockSupplierEditorDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `stock_settings` | Stock | `StockItemsAndManagersTab.kt` | `StockSettingsDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `cash_book_entry_editor` | Cash Book | `CashBookScreen.kt` | `CashBookEntryDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `cash_book_audit_log` | Cash Book | `CashBookScreen.kt` | `CashBookAuditLogDialog` | `GlassDialog` | `lazyContent` | 40% / 560dp | Yes |
| `cash_book_settings` | Cash Book | `CashBookScreen.kt` | `CashBookSettingsDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `fee_installment_policy` | Fees | `FeePolicyEditorSheets.kt` | `InstallmentPolicyEditorDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `fee_late_fine_policy` | Fees | `FeePolicyEditorSheets.kt` | `LateFinePolicyEditorDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `fee_concession_policy` | Fees | `FeePolicyEditorSheets.kt` | `ConcessionPolicyEditorDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `fee_sibling_discount_policy` | Fees | `FeePolicyEditorSheets.kt` | `SiblingDiscountPolicyEditorDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `fee_one_time_admission_policy` | Fees | `FeePolicyEditorSheets.kt` | `OneTimeAdmissionFeePolicyEditorDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `fee_receipt_preview_sheet` | Fees | `FeePaymentReceiptDialog.kt` | `FeeReceiptPreviewBottomSheet` | `AppBottomSheet` | Single verticalScroll | 40% / Sheet | Yes |
| `fee_manual_waiver_dialog` | Fees | `FeePaymentReceiptDialog.kt` | `FeeManualWaiverDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `salary_rule_config` | Salary | `SalarySetupAndReportDialogs.kt` | `SalaryRuleConfigDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `salary_advance_editor` | Salary | `SalarySetupAndReportDialogs.kt` | `SalaryAdvanceEditorDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `salary_profile_editor` | Salary | `SalarySetupAndReportDialogs.kt` | `StaffSalaryProfileDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `salary_lock_override` | Salary | `SalarySetupAndReportDialogs.kt` | `SalaryLockOverrideDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `curriculum_unit_editor` | Curriculum | `CurriculumDialogsAndTabs.kt` | `CurriculumUnitEditorDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `curriculum_csv_import_result` | Curriculum | `CurriculumDialogsAndTabs.kt` | `CurriculumCsvImportResultDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `curriculum_threshold_settings` | Curriculum | `CurriculumDialogsAndTabs.kt` | `CurriculumThresholdSettingsDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `library_book_editor` | Library | `LibraryDialogs.kt` | `LibraryBookEditorDialog` | `GlassDialog` | `lazyContent` | 40% / 560dp | Yes |
| `library_csv_import` | Library | `LibraryDialogs.kt` | `LibraryCsvImportDialog` | `GlassDialog` | `lazyContent` | 40% / 560dp | Yes |
| `library_settings` | Library | `LibraryDialogs.kt` | `LibrarySettingsDialog` | `GlassDialog` | `lazyContent` | 40% / 560dp | Yes |
| `library_return_book` | Library | `LibraryDialogs.kt` | `LibraryReturnBookDialog` | `GlassDialog` | `lazyContent` | 40% / 560dp | Yes |
| `library_borrower_history` | Library | `LibraryDialogs.kt` | `LibraryBorrowerHistoryDialog` | `GlassDialog` | `lazyContent` | 40% / 560dp | Yes |
| `library_settle_fine` | Library | `LibraryDialogs.kt` | `LibrarySettleFineDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `library_book_detail` | Library | `LibraryHubAndCatalogScreen.kt` | `LibraryBookDetailDialog` | `GlassDialog` | `lazyContent` | 40% / 560dp | Yes |
| `attendance_edit_history` | Attendance | `AttendanceDailyComponents.kt` | `AttendanceEditHistoryDialog` | `AppDialog` | `lazyContent` | 40% / 560dp | Yes |
| `attendance_admin_sections` | Attendance | `AttendanceDailyComponents.kt` | `AttendanceAdminSectionsDialog` | `AppDialog` | `lazyContent` | 40% / 560dp | Yes |
| `attendance_calendar_config` | Attendance | `AttendanceCalendarAndReportsTabs.kt` | `CalendarConfigDialog` | `AppDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `attendance_half_day_editor` | Attendance | `AttendanceCalendarAndReportsTabs.kt` | `HalfDayEditorDialog` | `AppDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `teacher_attendance_leave_dialog` | Teachers | `TeacherDailyAttendanceComponents.kt` | `TeacherLeaveReasonDialog` | `AppDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `teacher_detail_edit` | Teachers | `TeachersAndSetupScreen.kt` | `TeacherDetailDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `period_structure_editor` | Timetable | `PeriodStructureTab.kt` | `PeriodSlotDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `timetable_cell_editor` | Timetable | `TimetableCellDialogs.kt` | `TimetableCellDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `timetable_clash_report` | Timetable | `TimetableCellDialogs.kt` | `TimetableClashReportDialog` | `GlassDialog` | `lazyContent` | 40% / 560dp | Yes |
| `timetable_conflict_notice` | Timetable | `TimetableCellDialogs.kt` | `TimetableConflictNoticeDialog` | `GlassDialog` | `lazyContent` | 40% / 560dp | Yes |
| `timetable_pdf_preview` | Timetable | `TimetablePrintAndFreePeriods.kt` | `TimetablePdfPreviewDialog` | `GlassDialog` | `lazyContent` | 40% / 560dp | Yes |
| `transport_route_editor` | Transport | `TransportRouteEditorDialog.kt` | `TransportRouteEditorDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `transport_stop_editor` | Transport | `TransportRouteEditorDialog.kt` | `TransportStopEditorDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `transport_student_assignment` | Transport | `TransportRouteEditorDialog.kt` | `StudentTransportAssignmentDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `transport_apply_fee_preview` | Transport | `TransportRoutesTab.kt` | `TransportApplyFeePreviewDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `transport_bulk_assign_move` | Transport | `TransportStudentsTab.kt` | `TransportBulkAssignMoveDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `transport_expense_editor` | Transport | `TransportExpensesTab.kt` | `TransportExpenseEditorDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `student_add_edit_form` | Students | `StudentAddEditFormDialog.kt` | `StudentRegisterAddEditDialog` | Custom M3 | Single verticalScroll | 40% / 560dp | Yes |
| `student_leaving_dialog` | Students | `StudentLeavingDialogs.kt` | `StudentLeavingDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `student_doc_requirement_editor` | Documents | `StudentDocumentsUiComponents.kt` | `DocRequirementEditorDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `privacy_edit_category_purpose` | Privacy | `PrivacyAndDataHubDialogs.kt` | `EditCategoryPurposeDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `privacy_add_consent_purpose` | Privacy | `PrivacyAndDataHubDialogs.kt` | `AddConsentPurposeDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `privacy_bulk_mark_consent` | Privacy | `PrivacyAndDataHubDialogs.kt` | `BulkMarkConsentDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `privacy_erasure_wizard` | Privacy | `PrivacyErasureWizardDialog.kt` | `PrivacyErasureWizardDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `privacy_data_request_editor` | Privacy | `PrivacyRequestAndIncidentDialogs.kt` | `DataRequestEditorDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `privacy_incident_log_editor` | Privacy | `PrivacyRequestAndIncidentDialogs.kt` | `IncidentLogEditorDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `members_create_invite` | Members | `MembersInvitesAndDialogs.kt` | `CreateInviteDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `members_transfer_ownership` | Members | `MembersInvitesAndDialogs.kt` | `TransferOwnershipDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `members_action_error` | Members | `MembersInvitesAndDialogs.kt` | `MembersActionErrorDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `safe_rename_alias` | Safe CRUD | `SafeRenameAndDeleteDialogs.kt` | `SafeRenameAliasDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `safe_rename_section_picker` | Safe CRUD | `SafeRenameAndDeleteDialogs.kt` | `SectionRenamePickerDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `safe_rename_propagation` | Safe CRUD | `SafeRenameAndDeleteDialogs.kt` | `PropagationOfferAndRunDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `safe_delete_entity` | Safe CRUD | `SafeRenameAndDeleteDialogs.kt` | `EntitySafeDeleteDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `exams_create_schedule` | Exams | `ExamsDialogsAndTabs.kt` | `CreateExamDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `exams_add_paper` | Exams | `ExamsDialogsAndTabs.kt` | `AddExamPaperDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `exams_room_editor` | Exams | `ExamsDialogsAndTabs.kt` | `ExamRoomDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `exams_allocate_seating` | Exams | `ExamsDialogsAndTabs.kt` | `AllocateSeatingDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `diary_delete_entry` | Diary | `DiaryAndBirthdayDialogs.kt` | `DiaryDeleteEntryDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `diary_photo_zoom` | Diary | `DiaryAndBirthdayDialogs.kt` | `DiaryPhotoZoomDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `birthday_card_preview` | Birthday | `DiaryAndBirthdayDialogs.kt` | `BirthdayCardPreviewDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `remarks_record_editor` | Remarks | `RemarksPtmAndGateDialogs.kt` | `RemarkRecordDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `ptm_session_editor` | PTM | `RemarksPtmAndGateDialogs.kt` | `PtmSessionDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `visitor_entry_editor` | Gate Pass | `RemarksPtmAndGateDialogs.kt` | `VisitorPassDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `student_gate_pass_editor` | Gate Pass | `RemarksPtmAndGateDialogs.kt` | `StudentGatePassDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `certificates_issue_dialog` | Certificates | `CertificatesScreen.kt` | `CertificateIssueDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `ads_quick_reward_opt_in` | Ads & Plan | `QuickRewardOptInPanel.kt` | `QuickRewardOptInPanel` | Custom M3 | Single verticalScroll | 40% / 560dp | Yes |
| `settings_legacy_backup_migration` | Settings | `SettingsScreen.kt` | `LegacyBackupMigrationDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `settings_single_input` | Settings | `SettingsScreen.kt` | `SingleInputDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `home_edit_shortcuts` | Home | `HomeDailyWorkComponents.kt` | `EditHomeShortcutsDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `signatures_upload_draw` | Signatures | `SignatureEditorComponents.kt` | `SignatureUploadAndDrawDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `id_card_staff_selection` | ID Cards | `IdCardBatchPreviewComponents.kt` | `StaffIdCardSelectionDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `whatsapp_bulk_queue` | WhatsApp | `WhatsAppShareComponents.kt` | `WhatsAppBulkQueueDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `whatsapp_templates` | WhatsApp | `WhatsAppShareComponents.kt` | `SchoolWhatsAppTemplatesDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `common_confirm_danger` | Common | `CommonComponents.kt` | `ConfirmDangerDialog` | `GlassDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `parent_link_self_test_fullscreen` | Parent Link | `ParentLinkSelfTestScreen.kt` | `ParentLinkSelfTestDialog` | Full-screen | Scaffold / lazyContent | Full-screen | Yes |
| `primitive_confirm_dialog` | Primitives | `AppDialogsAndSheets.kt` | `ConfirmDialog` | `AppDialog` | Single verticalScroll | 40% / 560dp | Yes |
| `primitive_app_dialog_lazy` | Primitives | `AppDialogsAndSheets.kt` | `AppDialog(lazyContent)` | `AppDialog` | `lazyContent` | 40% / 560dp | Yes |
| `primitive_glass_dialog_lazy` | Primitives | `GlassOverlays.kt` | `GlassDialog(lazyContent)` | `GlassDialog` | `lazyContent` | 40% / 560dp | Yes |
| `primitive_app_bottom_sheet_lazy` | Primitives | `AppDialogsAndSheets.kt` | `AppBottomSheet(lazyContent)` | `AppBottomSheet` | `lazyContent` | 40% / Sheet | Yes |
| `primitive_glass_sheet_lazy` | Primitives | `GlassOverlays.kt` | `GlassSheet(lazyContent)` | `GlassSheet` | `lazyContent` | 40% / Sheet | Yes |

*Total Catalog*: **105 registered modal composables** audited and automated under `DialogRegistry`.

---

## 4. Test Verification Suite

All modals and sheets are verified by three dedicated test suites running on local JVM Robolectric:

1. **`UiDialogStockAndScrimM7Test`**:
   - `stockInDialog_allFieldsVisible_addLineAndRunningTotalWork`: Tests all input fields, date picker, unit cost, add line button, dynamic running total, and submission.
   - `stockTakeDialog_fortyItems_showsSearchBoxAndFiltersCleanly`: Verifies 40-item catalog scrolling, search filtering, and single-scroller structure.
   - `confirmDialogAndBottomSheet_withLazyList_singleScrollerAndScrimVerified`: Verifies 40% scrim semantics (`ModalBackdropScrimAlphaKey = 0.40f`) and single vertical scroller on both dialog and sheet.
   - `dialogScrimCoversFullScreenAndPhoneUses24dpMarginTabletCaps560dp`: Verifies 24dp phone margins and 560dp tablet width cap across multiple screen sizes.
   - `nestedScrollerGuard_whenLazyColumnInsideVerticalScroll_logsWarningAndIncrementsViolationCounter`: Negative test verifying runtime guard detects nested scrollers.
   - `flatPressIndication_primaryChip_rendersUniformAlphaWithoutRippleShaderSpeckle`: Native pixel check verifying dark primary chip press feedback is flat and speckle-free.

2. **`UiDialogAllRenderM7Test`**:
   - Sweeps every entry in `DialogRegistry` across four configurations:
     - 360dp, 1.0x font scale, English (Batch 1 & 2)
     - 320dp, 2.0x font scale, Hindi (Batch 1 & 2)
   - Checks: modal surface presence and non-zero dimensions, single vertical scroller count (`scrollCount <= 1`), zero nested scroller violations (`ModalScrollInvariantGuard`), visible and non-collapsed title, and functional non-collapsed transparent action row.

3. **`Ui4MainAppGrainAdAndContrastTest`**:
   - Repository-wide guard confirming zero `ripple(` invocations and full compliance with the Calm Motion system.
