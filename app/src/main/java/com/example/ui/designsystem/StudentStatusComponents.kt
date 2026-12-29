package com.example.ui.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AssignmentTurnedIn
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.PersonOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.StudentEntity
import com.example.domain.SchoolCertificateRecord
import com.example.domain.StudentLifecycle
import com.example.domain.i18n.suiteUiStr

enum class StudentStatusChipKind {
    TC_ISSUED,
    LEFT,
    ARCHIVED
}

data class StudentStatusBadge(
    val kind: StudentStatusChipKind,
    val labelEn: String,
    val labelHi: String,
    val tcNumber: String = "",
    val dateFormatted: String = ""
) {
    fun label(isHindi: Boolean): String = if (isHindi) labelHi else labelEn
}

/**
 * Resolves the single canonical status chip for a student using [StudentLifecycle].
 * Returns null for active students (zero clutter on active rows).
 */
fun resolveStudentStatusBadge(
    student: StudentEntity,
    studentDocId: String = "",
    certificates: List<SchoolCertificateRecord> = emptyList(),
    tcIndex: StudentLifecycle.TcIssuedIndex? = null,
    schoolDocId: String = ""
): StudentStatusBadge? {
    if (StudentLifecycle.isArchived(student)) {
        return StudentStatusBadge(
            kind = StudentStatusChipKind.ARCHIVED,
            labelEn = "Archived",
            labelHi = "संग्रहीत"
        )
    }
    val tcMarker = StudentLifecycle.resolveTcMarker(
        student = student,
        studentDocId = studentDocId,
        certificates = certificates,
        tcIndex = tcIndex,
        schoolDocId = schoolDocId
    )
    if (tcMarker != null) {
        val date = StudentLifecycle.formatChipDate(tcMarker.issueDateIso.ifBlank { student.leftDate })
        return StudentStatusBadge(
            kind = StudentStatusChipKind.TC_ISSUED,
            labelEn = if (date.isNotBlank()) "TC issued · $date" else "TC issued",
            labelHi = if (date.isNotBlank()) "TC जारी · $date" else "TC जारी",
            tcNumber = tcMarker.tcNumber,
            dateFormatted = date
        )
    }
    if (StudentLifecycle.isLeft(student, studentDocId = studentDocId, certificates = certificates, tcIndex = tcIndex, schoolDocId = schoolDocId)) {
        val date = StudentLifecycle.formatChipDate(student.leftDate)
        return StudentStatusBadge(
            kind = StudentStatusChipKind.LEFT,
            labelEn = if (date.isNotBlank()) "Left · $date" else "Left",
            labelHi = if (date.isNotBlank()) "छोड़ा · $date" else "छोड़ा",
            dateFormatted = date
        )
    }
    return null
}

/**
 * Shared composable for rendering a student's name alongside their canonical lifecycle chip
 * (`TC issued · 06 Dec 2026`, `Left · 06 Dec 2026`, or `Archived`) across every student list,
 * profile, register, fee, attendance, marks, diary, gate, and certificate screen.
 *
 * Uses [FlowRow] so at 320dp width and `fontScale = 1.3f` the chip wraps cleanly without clipping.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudentNameWithStatus(
    student: StudentEntity,
    modifier: Modifier = Modifier,
    studentDocId: String = "",
    certificates: List<SchoolCertificateRecord> = emptyList(),
    tcIndex: StudentLifecycle.TcIssuedIndex? = null,
    schoolDocId: String = "",
    isHindi: Boolean = false,
    nameStyle: TextStyle = MaterialTheme.typography.titleMedium,
    nameFontWeight: FontWeight = FontWeight.SemiBold,
    nameColor: Color = MaterialTheme.colorScheme.onSurface,
    nameMaxLines: Int = 2,
    showBonafideChip: Boolean = false,
    showActiveBadge: Boolean = false,
    sessionForBonafide: String = student.session,
    nameTestTag: String? = null,
    chipTestTag: String? = null
) {
    val badge = remember(student.id, student.status, student.leftDate, student.leftTcNumber, studentDocId, tcIndex, certificates.size, schoolDocId) {
        resolveStudentStatusBadge(
            student = student,
            studentDocId = studentDocId,
            certificates = certificates,
            tcIndex = tcIndex,
            schoolDocId = schoolDocId
        )
    }
    val bonafideMarker = remember(showBonafideChip, student.id, studentDocId, certificates.size, sessionForBonafide, schoolDocId) {
        if (showBonafideChip && certificates.isNotEmpty()) {
            StudentLifecycle.resolveBonafideMarker(
                student = student,
                certificates = certificates,
                session = sessionForBonafide,
                studentDocId = studentDocId,
                schoolDocId = schoolDocId
            )
        } else {
            null
        }
    }

    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = student.name,
            style = nameStyle,
            fontWeight = nameFontWeight,
            color = nameColor,
            maxLines = nameMaxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = if (nameTestTag != null) Modifier.testTag(nameTestTag) else Modifier
        )
        if (badge != null) {
            StudentStatusChip(
                badge = badge,
                isHindi = isHindi,
                modifier = Modifier.testTag(chipTestTag ?: "student_status_chip_${student.id}")
            )
        } else if (showActiveBadge) {
            val cs = MaterialTheme.colorScheme
            StatusPillSurface(
                label = suiteUiStr(isHindi, "सक्रिय", "Active"),
                backgroundColor = cs.primaryContainer,
                contentColor = cs.onPrimaryContainer,
                borderColor = cs.primary.copy(alpha = 0.4f),
                icon = Icons.Default.CheckCircle,
                modifier = Modifier.testTag(chipTestTag ?: "student_status_chip_${student.id}")
            )
        }
        if (bonafideMarker != null) {
            BonafideStatusChip(
                marker = bonafideMarker,
                isHindi = isHindi,
                modifier = Modifier.testTag("student_bonafide_chip_${student.id}")
            )
        }
    }
}

@Composable
fun StudentStatusChip(
    badge: StudentStatusBadge,
    isHindi: Boolean,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val (bg, fg, border, icon) = when (badge.kind) {
        StudentStatusChipKind.TC_ISSUED -> Quad(
            cs.errorContainer,
            cs.onErrorContainer,
            cs.error.copy(alpha = 0.45f),
            Icons.Default.Description
        )
        StudentStatusChipKind.LEFT -> Quad(
            cs.tertiaryContainer,
            cs.onTertiaryContainer,
            cs.tertiary.copy(alpha = 0.45f),
            Icons.Default.PersonOff
        )
        StudentStatusChipKind.ARCHIVED -> Quad(
            cs.surfaceVariant,
            cs.onSurfaceVariant,
            cs.outline.copy(alpha = 0.45f),
            Icons.Default.Archive
        )
    }
    val label = badge.label(isHindi)
    StatusPillSurface(
        label = label,
        backgroundColor = bg,
        contentColor = fg,
        borderColor = border,
        icon = icon,
        modifier = modifier
    )
}

@Composable
fun BonafideStatusChip(
    marker: StudentLifecycle.BonafideIssueMarker,
    isHindi: Boolean,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val date = StudentLifecycle.formatChipDate(marker.issueDateIso)
    val label = if (isHindi) {
        if (date.isNotBlank()) "बोनाफाइड जारी · $date" else "बोनाफाइड जारी"
    } else {
        if (date.isNotBlank()) "Bonafide issued · $date" else "Bonafide issued"
    }
    StatusPillSurface(
        label = label,
        backgroundColor = cs.secondaryContainer,
        contentColor = cs.onSecondaryContainer,
        borderColor = cs.secondary.copy(alpha = 0.45f),
        icon = Icons.Default.AssignmentTurnedIn,
        modifier = modifier
    )
}

@Composable
private fun StatusPillSurface(
    label: String,
    backgroundColor: Color,
    contentColor: Color,
    borderColor: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Surface(
        color = backgroundColor,
        contentColor = contentColor,
        shape = androidx.compose.foundation.shape.CircleShape,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = label }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                softWrap = true
            )
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
