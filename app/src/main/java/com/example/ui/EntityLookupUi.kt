package com.example.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.EntityLookup

@Composable
fun rememberEntityLookup(
    uiState: SchoolUiState,
    schoolDocId: String = uiState.activeSchoolDocId,
    session: String = uiState.filter.session
): EntityLookup {
    return remember(
        uiState.allStudents,
        uiState.studentDocIdByLongId,
        uiState.schoolDocIdByLongId,
        uiState.effectivePhase12Teachers,
        uiState.staffSalaryProfiles,
        uiState.transportRoutes,
        uiState.schoolClasses,
        uiState.authorizedPickups,
        schoolDocId,
        session
    ) {
        uiState.entityLookup(schoolDocId = schoolDocId, session = session)
    }
}

@Composable
fun RemovedEntityBadge(
    modifier: Modifier = Modifier,
    label: String = "Removed"
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.xs),
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
        )
    }
}
