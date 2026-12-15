package com.example.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.design.DesignTokens
import com.example.ui.design.ProgressRing
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.theme.AppTheme

enum class HomeOnboardingStepId {
    ADD_LOGO,
    ADD_CLASSES,
    ADD_STUDENTS,
    SET_FEE_STRUCTURE,
    INVITE_STAFF
}

data class HomeOnboardingStep(
    val id: HomeOnboardingStepId,
    val titleHi: String,
    val titleEn: String,
    val subtitleHi: String,
    val subtitleEn: String,
    val isDone: Boolean
)

data class HomeOnboardingChecklistState(
    val allSteps: List<HomeOnboardingStep>,
    val completedCount: Int,
    val totalCount: Int
) {
    val undoneSteps: List<HomeOnboardingStep>
        get() = allSteps.filterNot { it.isDone }

    val isAllDone: Boolean
        get() = undoneSteps.isEmpty()

    val progress: Float
        get() = if (totalCount <= 0) 1f else (completedCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f)
}

/**
 * Pure derivation of the 5 first-run school setup checklist items from existing [SchoolUiState].
 * Zero Firestore reads or writes.
 */
fun computeOnboardingChecklist(uiState: SchoolUiState): HomeOnboardingChecklistState {
    val activeSchool = uiState.activeSchool
    val activeSchoolId = activeSchool.id
    val activeSchoolDocId = uiState.activeSchoolDocId
    val session = uiState.filter.session

    val hasLogo = activeSchool.logoBase64.isNotBlank()
    val hasClasses = uiState.activeSchoolClasses.isNotEmpty() ||
        uiState.allStudents.any { it.schoolId == activeSchoolId && it.className.isNotBlank() }
    val hasStudents = uiState.allStudents.any { it.schoolId == activeSchoolId }
    val hasFeeStructure = uiState.feeStructures.any { fs ->
        (activeSchoolDocId.isBlank() || fs.schoolId == activeSchoolDocId) &&
            (session.isBlank() || fs.session.equals(session, ignoreCase = true))
    }
    val hasStaff = uiState.orgMembers.size > 1 || uiState.teachers.isNotEmpty()

    val steps = listOf(
        HomeOnboardingStep(
            id = HomeOnboardingStepId.ADD_LOGO,
            titleHi = "स्कूल का लोगो जोड़ें",
            titleEn = "Add school logo",
            subtitleHi = "रिपोर्ट कार्ड और रसीदों पर आपका लोगो दिखेगा",
            subtitleEn = "Shows on report cards, receipts & ID cards",
            isDone = hasLogo
        ),
        HomeOnboardingStep(
            id = HomeOnboardingStepId.ADD_CLASSES,
            titleHi = "कक्षाएँ जोड़ें",
            titleEn = "Add classes",
            subtitleHi = "अपने स्कूल की कक्षाएँ और सेक्शन सेट करें",
            subtitleEn = "Set up classes and sections for your school",
            isDone = hasClasses
        ),
        HomeOnboardingStep(
            id = HomeOnboardingStepId.ADD_STUDENTS,
            titleHi = "छात्र जोड़ें",
            titleEn = "Add students",
            subtitleHi = "छात्र रजिस्टर शुरू करें या Excel/CSV से आयात करें",
            subtitleEn = "Start your student register or bulk import",
            isDone = hasStudents
        ),
        HomeOnboardingStep(
            id = HomeOnboardingStepId.SET_FEE_STRUCTURE,
            titleHi = "फीस संरचना सेट करें",
            titleEn = "Set fee structure",
            subtitleHi = "कक्षा-वार मासिक व परीक्षा शुल्क तय करें",
            subtitleEn = "Define class-wise monthly and exam fees",
            isDone = hasFeeStructure
        ),
        HomeOnboardingStep(
            id = HomeOnboardingStepId.INVITE_STAFF,
            titleHi = "स्टाफ को आमंत्रित करें",
            titleEn = "Invite staff",
            subtitleHi = "शिक्षक, क्लर्क या सह-एडमिन जोड़ें",
            subtitleEn = "Invite teachers, fee clerks or co-admins",
            isDone = hasStaff
        )
    )
    val completed = steps.count { it.isDone }
    return HomeOnboardingChecklistState(
        allSteps = steps,
        completedCount = completed,
        totalCount = steps.size
    )
}

/**
 * Dismissible first-run onboarding checklist card for Home (Owner/Admin).
 * - Shows ONLY undone items.
 * - Automatically hides when all 5 steps are complete.
 * - Tapping any item opens the matching setup screen.
 * - Dismiss state is stored locally in [HomePrefsStore] (zero Firestore writes).
 */
@Composable
fun HomeOnboardingChecklistCard(
    state: HomeOnboardingChecklistState,
    isHindi: Boolean,
    onStepClick: (HomeOnboardingStepId) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (state.isAllDone) return

    val colors = AppTheme.colors
    val radii = AppTheme.radii
    val spacing = DesignTokens.Spacing

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_onboarding_checklist_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.md)
        ) {
            ProgressRing(
                progress = state.progress,
                label = "${state.completedCount}/${state.totalCount}",
                size = 54.dp,
                strokeWidth = 5.dp,
                tone = StatusTone.INFO,
                description = p10Label(
                    isHindi,
                    "${state.totalCount} में से ${state.completedCount} चरण पूर्ण",
                    "${state.completedCount} of ${state.totalCount} setup steps complete"
                ),
                isHindi = isHindi
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                AdaptiveTitleText(
                    text = p10Label(isHindi, "स्कूल सेटअप चेकलिस्ट", "School setup checklist"),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
                StatusChip(
                    label = p10Label(
                        isHindi,
                        "${state.undoneSteps.size} चरण बाकी",
                        "${state.undoneSteps.size} remaining"
                    ),
                    tone = StatusTone.INFO
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .defaultMinSize(minWidth = spacing.minTouchTarget, minHeight = spacing.minTouchTarget)
                    .testTag("home_onboarding_dismiss_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = p10Label(isHindi, "चेकलिस्ट बंद करें", "Dismiss setup checklist"),
                    tint = colors.textSecondary
                )
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            state.undoneSteps.forEach { step ->
                HomeOnboardingChecklistRow(
                    step = step,
                    isHindi = isHindi,
                    radius = radii.sm,
                    onClick = { onStepClick(step.id) }
                )
            }
        }
    }
}

@Composable
private fun HomeOnboardingChecklistRow(
    step: HomeOnboardingStep,
    isHindi: Boolean,
    radius: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = DesignTokens.Spacing

    GlassSurface(
        shape = RoundedCornerShape(radius),
        intensity = GlassIntensity.Subtle,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = spacing.minTouchTarget)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("home_onboarding_item_${step.id.name.lowercase()}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.md, vertical = spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.md)
        ) {
            Box(
                modifier = Modifier.size(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = stepIcon(step.id),
                    contentDescription = null,
                    tint = colors.primaryAccent,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = if (isHindi) step.titleHi else step.titleEn,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    softWrap = true
                )
                Text(
                    text = if (isHindi) step.subtitleHi else step.subtitleEn,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    softWrap = true
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

private fun stepIcon(id: HomeOnboardingStepId): ImageVector = when (id) {
    HomeOnboardingStepId.ADD_LOGO -> Icons.Filled.Image
    HomeOnboardingStepId.ADD_CLASSES -> Icons.Filled.School
    HomeOnboardingStepId.ADD_STUDENTS -> Icons.Filled.PersonAdd
    HomeOnboardingStepId.SET_FEE_STRUCTURE -> Icons.Filled.AccountBalanceWallet
    HomeOnboardingStepId.INVITE_STAFF -> Icons.Filled.GroupAdd
}
