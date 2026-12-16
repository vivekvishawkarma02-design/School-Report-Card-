package com.example.ui

import com.example.data.SchoolSettingsEntity
import com.example.data.cloud.CloudJoinRequest
import com.example.data.cloud.CloudMembershipEntry
import com.example.data.cloud.LocalMigrationSummary
import com.example.data.cloud.MigrationProgress
import com.example.data.cloud.CloudMarkEditLog
import com.example.data.LegacyBackupPayload
import com.example.domain.AuthMethod
import com.example.domain.CurrentSessionPropagationPlan
import com.example.domain.DataPrincipalRequestRecord
import com.example.domain.EntityLinkedRecordsSummary
import com.example.domain.IncidentLogRecord
import com.example.domain.MemberAccessChangeDiff
import com.example.domain.MemberPermissions
import com.example.domain.NameAliasSet
import com.example.domain.OrgRole
import com.example.domain.RenameAliasRecord
import com.example.domain.RenameTargetType
import com.example.domain.SyncStatus
import com.example.domain.SyncUiState
import com.example.util.MembersActionErrorDialogState

internal fun buildDialogRegistryBatch3A(
    vmFor: (isHindi: Boolean) -> SchoolViewModel
): List<DialogRegistryEntry> {
    val fx = DialogRegistryFixtures
    return listOf(
        // ---------------- PRIVACY & DPDP ----------------
        DialogRegistryEntry(
            id = "privacy_edit_category_purpose",
            module = "Privacy",
            sourceFile = "PrivacyAndDataHubDialogs.kt",
            composableName = "EditCategoryPurposeDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Edit Purpose Statement",
            expectedTitleHi = "उद्देश्य विवरण संपादित करें"
        ) { hi ->
            EditCategoryPurposeDialog(initialDraft = "Attendance & academics", isHi = hi, onDismiss = {}, onApply = {})
        },
        DialogRegistryEntry(
            id = "privacy_add_consent_purpose",
            module = "Privacy",
            sourceFile = "PrivacyAndDataHubDialogs.kt",
            composableName = "AddConsentPurposeDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Add Consent Purpose",
            expectedTitleHi = "सहमति उद्देश्य जोड़ें"
        ) { hi ->
            AddConsentPurposeDialog(isHi = hi, existingCount = 2, onDismiss = {}, onAdd = {})
        },
        DialogRegistryEntry(
            id = "privacy_bulk_mark_consent",
            module = "Privacy",
            sourceFile = "PrivacyAndDataHubDialogs.kt",
            composableName = "BulkMarkConsentDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Bulk Record Consent",
            expectedTitleHi = "सामूहिक सहमति दर्ज करें"
        ) { hi ->
            BulkMarkConsentDialog(
                isHi = hi,
                purposes = listOf(fx.consentPurpose),
                targetStudents = listOf(fx.student, fx.secondStudent),
                classLabel = "Class 6-A",
                onDismiss = {},
                onConfirm = { _, _ -> }
            )
        },
        DialogRegistryEntry(
            id = "privacy_erasure_wizard",
            module = "Privacy",
            sourceFile = "PrivacyErasureWizardDialog.kt",
            composableName = "PrivacyErasureWizardDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Erase / Anonymize Student Data",
            expectedTitleHi = "छात्र डेटा हटाएँ / गुमनाम करें"
        ) { hi ->
            PrivacyErasureWizardDialog(
                uiState = fx.uiStateFor(hi),
                viewModel = null,
                preselectedStudent = fx.student,
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "privacy_data_request_editor",
            module = "Privacy",
            sourceFile = "PrivacyRequestAndIncidentDialogs.kt",
            composableName = "DataRequestEditorDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "New Parent Privacy Request",
            expectedTitleHi = "नया अभिभावक निजता अनुरोध"
        ) { hi ->
            DataRequestEditorDialog(
                initial = DataPrincipalRequestRecord(schoolId = fx.SCHOOL_DOC_ID, studentDisplayName = fx.student.name),
                students = listOf(fx.student),
                studentDocIdByLongId = mapOf(101L to "101"),
                isHi = hi,
                onDismiss = {},
                onSave = {}
            )
        },
        DialogRegistryEntry(
            id = "privacy_edit_incident_guidance",
            module = "Privacy",
            sourceFile = "PrivacyRequestAndIncidentDialogs.kt",
            composableName = "EditIncidentGuidanceDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Edit Incident Guidance",
            expectedTitleHi = "घटना मार्गदर्शन संपादित करें"
        ) { hi ->
            EditIncidentGuidanceDialog(initialGuidance = "Notify Principal within 2 hours.", isHi = hi, onDismiss = {}, onSave = {})
        },
        DialogRegistryEntry(
            id = "privacy_incident_log_editor",
            module = "Privacy",
            sourceFile = "PrivacyRequestAndIncidentDialogs.kt",
            composableName = "IncidentLogEditorDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Log Security Incident",
            expectedTitleHi = "सुरक्षा घटना दर्ज करें"
        ) { hi ->
            IncidentLogEditorDialog(
                initial = IncidentLogRecord(schoolId = fx.SCHOOL_DOC_ID, whatHappened = "Shared tablet lost"),
                isHi = hi,
                onDismiss = {},
                onSave = {}
            )
        },

        // ---------------- MEMBERS, CLOUD & ORG ----------------
        DialogRegistryEntry(
            id = "members_create_invite",
            module = "Members",
            sourceFile = "MembersInvitesAndDialogs.kt",
            composableName = "CreateInviteDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Create Invite Code",
            expectedTitleHi = "आमंत्रण कोड बनाएँ"
        ) { hi ->
            CreateInviteDialog(
                availableSchools = listOf(fx.SCHOOL_DOC_ID to fx.SCHOOL_NAME),
                actorIsOwner = true,
                savedRoles = listOf(fx.savedRole),
                isHindi = hi,
                onCreate = { _, _, _, _, _ -> },
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "members_transfer_ownership",
            module = "Members",
            sourceFile = "MembersInvitesAndDialogs.kt",
            composableName = "TransferOwnershipDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Transfer Ownership"
        ) {
            TransferOwnershipDialog(
                orgName = fx.SCHOOL_NAME,
                orgCode = "ORG123",
                targetMember = fx.teacherMember,
                onConfirmTransfer = {},
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "members_action_error",
            module = "Members",
            sourceFile = "MembersInvitesAndDialogs.kt",
            composableName = "MembersActionErrorDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Action Failed",
            expectedTitleHi = "कार्य विफल रहा",
            expectCancelOrClose = false
        ) { hi ->
            MembersActionErrorDialog(
                state = MembersActionErrorDialogState(
                    titleEn = "Action Failed",
                    titleHi = "कार्य विफल रहा",
                    stepProgressEn = "Step 1 of 1",
                    stepProgressHi = "चरण 1 / 1",
                    friendlyMessageEn = "Unable to update member access while offline.",
                    friendlyMessageHi = "ऑफ़लाइन रहते हुए सदस्य अनुमति अपडेट नहीं हो सकी।",
                    technicalLine = "UNAVAILABLE"
                ),
                isHindi = hi,
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "members_permission_reduction_confirm",
            module = "Members",
            sourceFile = "MembersRoleAndApprovalDialogs.kt",
            composableName = "ConfirmPermissionReductionDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Confirm Access Reduction"
        ) {
            ConfirmPermissionReductionDialog(
                memberName = fx.teacherMember.name,
                diff = MemberAccessChangeDiff(
                    roleChanged = true,
                    roleDemoted = false,
                    oldRole = OrgRole.OWNER,
                    newRole = OrgRole.TEACHER,
                    customRoleLabelChanged = false,
                    schoolsNarrowed = false,
                    moduleChanges = emptyList()
                ),
                onConfirm = {},
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "members_reject_join_request",
            module = "Members",
            sourceFile = "MembersRoleAndApprovalDialogs.kt",
            composableName = "RejectJoinRequestDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Reject Join Request"
        ) {
            RejectJoinRequestDialog(
                request = CloudJoinRequest(id = "req_1", name = "Amit Kumar", email = "amit@school.test"),
                onConfirmReject = {},
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "members_saved_role_editor",
            module = "Members",
            sourceFile = "MembersRoleAndApprovalDialogs.kt",
            composableName = "SavedRoleEditorDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Edit Saved Role"
        ) {
            SavedRoleEditorDialog(
                existingRole = fx.savedRole,
                existingRoleNames = listOf(fx.savedRole.name),
                assignedMemberCount = 1,
                actorIsOwner = true,
                onSave = { _, _, _ -> },
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "cloud_sync_status_detail",
            module = "Cloud & Org",
            sourceFile = "CloudMigrationAndOrgDialogs.kt",
            composableName = "SyncStatusDetailDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Cloud Sync Status",
            expectedTitleHi = "क्लाउड सिंक स्थिति"
        ) { hi ->
            SyncStatusDetailDialog(
                syncUiState = SyncUiState(status = SyncStatus.ONLINE, pendingCount = 0),
                onRetrySync = {},
                onClearError = {},
                onDismiss = {},
                isHindi = hi
            )
        },
        DialogRegistryEntry(
            id = "cloud_student_marks_history",
            module = "Cloud & Org",
            sourceFile = "CloudMigrationAndOrgDialogs.kt",
            composableName = "StudentMarksHistoryDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Marks Edit History",
            expectedTitleHi = "अंक संपादन इतिहास",
            expectCancelOrClose = false
        ) { hi ->
            StudentMarksHistoryDialog(
                title = "Marks Edit History",
                logs = listOf(CloudMarkEditLog(id = "ml_1", subjectName = "Mathematics", editorName = "R. Sharma")),
                isHindi = hi,
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "cloud_local_migration",
            module = "Cloud & Org",
            sourceFile = "CloudMigrationAndOrgDialogs.kt",
            composableName = "LocalDataMigrationDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Upload Existing Device Data"
        ) {
            LocalDataMigrationDialog(
                orgName = fx.SCHOOL_NAME,
                summary = LocalMigrationSummary(schoolCount = 1, studentCount = 45, markCount = 240, hasDataToUpload = true),
                progress = MigrationProgress(),
                onStartUpload = {},
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "cloud_delete_organisation",
            module = "Cloud & Org",
            sourceFile = "CloudMigrationAndOrgDialogs.kt",
            composableName = "DeleteOrganisationDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Delete Organisation",
            expectedTitleHi = "संगठन हटाएँ"
        ) { hi ->
            DeleteOrganisationDialog(
                orgName = fx.SCHOOL_NAME,
                orgCode = "ORG123",
                backupExported = true,
                suggestedBackupFileName = "backup.json",
                onExportBackupToUri = {},
                onConfirmDelete = {},
                onDismiss = {},
                isHindi = hi
            )
        },
        DialogRegistryEntry(
            id = "cloud_delete_account",
            module = "Cloud & Org",
            sourceFile = "CloudMigrationAndOrgDialogs.kt",
            composableName = "DeleteAccountDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Delete Account",
            expectedTitleHi = "खाता हटाएँ"
        ) { hi ->
            DeleteAccountDialog(
                memberships = listOf(CloudMembershipEntry(orgId = "org_m7", orgName = fx.SCHOOL_NAME, orgCode = "ORG123")),
                reauthMethod = AuthMethod.EMAIL_PASSWORD,
                userEmail = "owner@school.test",
                isDeleting = false,
                errorMessage = null,
                onConfirmDeleteWithPassword = { _, _ -> },
                onConfirmDeleteWithGoogle = {},
                onDismiss = {},
                isHindi = hi
            )
        },

        // ---------------- SCHOOLS, PROMOTION & SAFE RENAME ----------------
        DialogRegistryEntry(
            id = "schools_form",
            module = "Schools",
            sourceFile = "SchoolsScreen.kt",
            composableName = "SchoolFormDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Edit School"
        ) {
            SchoolFormDialog(
                existing = fx.schoolEntity,
                existingSchools = listOf(fx.schoolEntity),
                onSaveNew = { _, _, _, _, _, _, _, done -> done(true, null) },
                onSaveEdit = { _, done -> done(true, null) },
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "schools_classes_manager",
            module = "Schools",
            sourceFile = "SchoolsScreen.kt",
            composableName = "SchoolClassesManagerDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "${fx.schoolEntity.name} — Classes",
            expectCancelOrClose = false
        ) { hi ->
            SchoolClassesManagerDialog(
                school = fx.schoolEntity,
                uiState = fx.uiStateFor(hi),
                viewModel = vmFor(hi),
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "schools_class_form",
            module = "Schools",
            sourceFile = "SchoolsScreen.kt",
            composableName = "ClassFormDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Edit Class"
        ) {
            ClassFormDialog(
                existing = fx.schoolClass,
                groups = listOf(fx.classGroup),
                onSave = { _, _, done -> done(true, null) },
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "schools_add_class_group",
            module = "Schools",
            sourceFile = "SchoolsScreen.kt",
            composableName = "AddClassGroupDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Add Class Group"
        ) {
            AddClassGroupDialog(
                schoolName = fx.SCHOOL_NAME,
                onSave = { _, _, _, done -> done(true, null) },
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "session_promotion_grace",
            module = "Promotion",
            sourceFile = "SessionPromotionDialogsAndSummary.kt",
            composableName = "SessionPromotionGraceDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Approve Grace Promotion",
            expectedTitleHi = "ग्रेस पदोन्नति स्वीकृत करें"
        ) { hi ->
            SessionPromotionGraceDialog(
                graceTarget = fx.promotionDraft,
                approverDisplayName = "R. Sharma",
                hi = hi,
                onApprove = {},
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "session_promotion_roll",
            module = "Promotion",
            sourceFile = "SessionPromotionDialogsAndSummary.kt",
            composableName = "SessionPromotionRollDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Edit Class / Roll Number",
            expectedTitleHi = "कक्षा / अनुक्रमांक संपादित करें"
        ) { hi ->
            SessionPromotionRollDialog(
                rollTarget = fx.promotionDraft,
                hi = hi,
                onSave = { _, _ -> },
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "session_promotion_confirm",
            module = "Promotion",
            sourceFile = "SessionPromotionDialogsAndSummary.kt",
            composableName = "SessionPromotionConfirmDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Confirm Session Promotion",
            expectedTitleHi = "सत्र पदोन्नति की पुष्टि करें"
        ) { hi ->
            SessionPromotionConfirmDialog(
                fromSession = "2025-2026",
                newSessionName = fx.SESSION,
                hi = hi,
                onConfirm = {},
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "session_promotion_undo",
            module = "Promotion",
            sourceFile = "SessionPromotionDialogsAndSummary.kt",
            composableName = "SessionPromotionUndoDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Undo Session Promotion",
            expectedTitleHi = "सत्र पदोन्नति वापस लें"
        ) { hi ->
            SessionPromotionUndoDialog(
                undoTarget = fx.transitionRecord,
                reasonHi = "रोलबैक",
                reasonEn = "Rollback safe",
                requiresNewDataWarning = false,
                warningItemsLabel = "",
                hi = hi,
                onConfirm = {},
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "safe_rename_alias",
            module = "Safe CRUD",
            sourceFile = "SafeRenameAndDeleteDialogs.kt",
            composableName = "SafeRenameAliasDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Rename Class",
            expectedTitleHi = "Rename Class"
        ) {
            SafeRenameAliasDialog(
                title = "Rename Class",
                entityLabel = "Class",
                oldName = "6",
                targetType = RenameTargetType.CLASS,
                existingCurrentNames = listOf("5", "6", "7"),
                aliasSet = NameAliasSet.EMPTY,
                isAdmin = true,
                onConfirmRename = {},
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "safe_rename_section_picker",
            module = "Safe CRUD",
            sourceFile = "SafeRenameAndDeleteDialogs.kt",
            composableName = "SectionRenamePickerDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Rename Section (${fx.SCHOOL_NAME})"
        ) {
            SectionRenamePickerDialog(
                schoolName = fx.SCHOOL_NAME,
                classes = listOf("6", "7"),
                sectionsProvider = { listOf("A", "B") },
                aliasSet = NameAliasSet.EMPTY,
                isAdmin = true,
                onConfirmSectionRename = { _, _, _ -> },
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "safe_rename_propagation",
            module = "Safe CRUD",
            sourceFile = "SafeRenameAndDeleteDialogs.kt",
            composableName = "PropagationOfferAndRunDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Update Existing Session Records?"
        ) {
            PropagationOfferAndRunDialog(
                alias = RenameAliasRecord(targetType = RenameTargetType.CLASS, oldName = "6", newName = "VI"),
                plan = CurrentSessionPropagationPlan(
                    targetType = RenameTargetType.CLASS,
                    schoolId = fx.SCHOOL_DOC_ID,
                    session = fx.SESSION,
                    classNameScope = "6",
                    oldName = "6",
                    newName = "VI",
                    collections = emptyList()
                ),
                propagationState = PropagationProgressState(),
                isAdmin = true,
                onExportBackupUri = {},
                onStartPropagation = {},
                onDismiss = {}
            )
        },
        DialogRegistryEntry(
            id = "safe_delete_entity",
            module = "Safe CRUD",
            sourceFile = "SafeRenameAndDeleteDialogs.kt",
            composableName = "EntitySafeDeleteDialog",
            kind = ModalRegistryKind.DIALOG,
            expectedTitleEn = "Delete Class"
        ) {
            EntitySafeDeleteDialog(
                summary = EntityLinkedRecordsSummary(
                    entityTypeLabel = "Class",
                    entityTitle = "Class 6",
                    modules = emptyList(),
                    activeStudentsCount = 0
                ),
                isAdmin = true,
                onConfirmHardDelete = {},
                onDismiss = {}
            )
        }
    )
}
