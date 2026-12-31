package com.example.ui

import androidx.compose.runtime.Composable
import com.example.data.cloud.LocalMigrationSummary
import com.example.data.cloud.MigrationProgress
import com.example.domain.i18n.suiteUiFmt

@Composable
internal fun WorkspaceDialogsHost(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel,
    navState: WorkspaceNavState,
    localMigrationSummary: LocalMigrationSummary,
    migrationProgress: MigrationProgress,
    deleteOrgBackupExported: Boolean,
    deleteOrgState: DeleteOrgUiState,
    onDismissAutoMigrationPrompt: () -> Unit,
    onSwitchOrganisation: (String?) -> Unit
) {
    if (navState.showMigrationDialog && localMigrationSummary.hasDataToUpload) {
        LocalDataMigrationDialog(
            orgName = uiState.activeOrg?.name.orEmpty(),
            summary = localMigrationSummary,
            progress = migrationProgress,
            onStartUpload = viewModel::uploadLocalRoomDataToCloud,
            onDismiss = {
                navState.showMigrationDialog = false
                onDismissAutoMigrationPrompt()
            },
            isHindi = uiState.phase10HindiLabels
        )
    }

    val activeOrg = uiState.activeOrg
    if (navState.showDeleteOrgDialog && activeOrg != null) {
        val org = activeOrg
        val triggerDelete: (String) -> Unit = { typedCode ->
            viewModel.deleteOrganisation(typedCode) {
                navState.showDeleteOrgDialog = false
                onSwitchOrganisation(
                    suiteUiFmt(uiState.phase10HindiLabels, "संस्थान '{0}' हमेशा के लिए डिलीट हो गया।", "Deleted organisation '{0}'.", org.name)
                )
            }
        }
        DeleteOrganisationDialog(
            orgName = org.name,
            orgCode = org.code,
            backupExported = deleteOrgBackupExported,
            suggestedBackupFileName = viewModel.suggestedBackupFileName(allSchools = true),
            onExportBackupToUri = { uri -> viewModel.exportBackupToUri(uri, allSchools = true) },
            onConfirmDelete = triggerDelete,
            onDismiss = {
                viewModel.clearDeleteOrgError()
                navState.showDeleteOrgDialog = false
            },
            isOwner = uiState.isOwner,
            deleteState = deleteOrgState,
            isHindi = uiState.phase10HindiLabels,
            onRetryDelete = triggerDelete
        )
    }

    if (navState.showSyncDetailDialog) {
        SyncStatusDetailDialog(
            syncUiState = uiState.syncUiState,
            onRetrySync = viewModel::retrySync,
            onClearError = viewModel::clearSyncError,
            onDismiss = { navState.showSyncDetailDialog = false },
            isHindi = uiState.phase10HindiLabels
        )
    }

    if (navState.showConflictHistoryDialog) {
        RequireModuleDemand(viewModel, ModuleKey.MARK_EDIT_LOGS, ModuleKey.DELETED_USERS)
        StudentMarksHistoryDialog(
            title = "${com.example.ui.designsystem.SchoolIdentityLabels.schoolDisplayName(uiState.activeSchool, uiState.phase10HindiLabels)} — Marks Edit Log",
            logs = uiState.markEditLogs,
            conflicts = uiState.markConflicts,
            deletedUserUids = uiState.deletedUserUids,
            entityLookup = rememberEntityLookup(uiState),
            hasMore = uiState.hasMoreMarkEditLogs,
            isLoadingMore = uiState.isLoadingMoreMarkEditLogs,
            onLoadMore = { viewModel.loadMoreMarkEditLogs() },
            onDismiss = { navState.showConflictHistoryDialog = false }
        )
    }
}
