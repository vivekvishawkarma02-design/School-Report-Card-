package com.example.ui

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.FamilyRestroom
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.StudentEntity
import com.example.domain.EntityLookup
import com.example.domain.TransportEngine
import com.example.domain.TransportRouteRecord
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.theme.AppTheme

@Composable
fun StudentRegisterHeader(
    schoolName: String,
    session: String,
    canEditRegister: Boolean,
    isOwner: Boolean = true,
    idCardSelectionMode: Boolean,
    selectedIdCardsCount: Int,
    onBack: () -> Unit,
    onPrintIdCards: () -> Unit,
    onAddStudent: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    GlassSurface(
        shape = RoundedCornerShape(radii.lg),
        intensity = GlassIntensity.Prominent,
        modifier = modifier
            .fillMaxWidth()
            .testTag("register_header")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Row 1: Back arrow + full-width title and ellipsized single-line subtitle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("register_back_button")
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = colors.primaryAccent
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    AdaptiveTitleText(
                        text = "Student Register",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("register_header_title")
                    )
                    Text(
                        text = "$schoolName • Session $session",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("register_header_subtitle")
                    )
                }
            }

            // Row 2: Equal-width action buttons (>= 48dp tall, single-line labels)
            if (isOwner || canEditRegister) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("register_header_actions_row"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isOwner) {
                        GlassButton(
                            text = if (idCardSelectionMode && selectedIdCardsCount > 0) {
                                "ID Cards ($selectedIdCardsCount)"
                            } else {
                                "ID Cards"
                            },
                            onClick = onPrintIdCards,
                            variant = GlassButtonVariant.Secondary,
                            leadingIcon = Icons.Filled.Badge,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("register_print_id_cards_button")
                        )
                    }
                    if (canEditRegister) {
                        GlassButton(
                            text = "Add Student",
                            onClick = onAddStudent,
                            variant = GlassButtonVariant.Primary,
                            leadingIcon = Icons.Filled.PersonAdd,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("register_add_student_button")
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StudentRegisterEmptyState(
    hasAnyStudentsInSession: Boolean,
    canEditRegister: Boolean,
    onAddFirstStudent: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp)
            .testTag("register_empty_state_card"),
        contentPadding = PaddingValues(20.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.PersonAdd,
                contentDescription = null,
                tint = colors.primaryAccent,
                modifier = Modifier.size(34.dp)
            )
            AdaptiveTitleText(
                text = if (!hasAnyStudentsInSession) {
                    "Add First Student"
                } else {
                    "No students match the current filter."
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
                modifier = Modifier.testTag("register_empty_state_title")
            )
            Text(
                text = if (!hasAnyStudentsInSession) {
                    if (canEditRegister) {
                        "Add your first student to the register, or use Bulk Import for CSV and Excel files."
                    } else {
                        "No students have been added to this school yet (view-only access)."
                    }
                } else {
                    "Adjust search/filter chips or add a new student to the register."
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            if (canEditRegister) {
                GlassButton(
                    text = "Add First Student",
                    onClick = onAddFirstStudent,
                    variant = GlassButtonVariant.Primary,
                    leadingIcon = Icons.Filled.PersonAdd,
                    modifier = Modifier.testTag("register_add_first_student_button")
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StudentRegisterCard(
    student: StudentEntity,
    transportRoutes: List<TransportRouteRecord> = emptyList(),
    siblings: List<StudentEntity>,
    canEditRegister: Boolean,
    isAdmin: Boolean = false,
    isOwner: Boolean = isAdmin,
    canViewFees: Boolean,
    canViewCoScholastic: Boolean = false,
    idCardSelectionMode: Boolean,
    isSelectedForIdCard: Boolean,
    onToggleIdCardSelect: () -> Unit,
    onEditStudent: () -> Unit,
    onChangeClassSection: () -> Unit,
    onChangeStatus: () -> Unit,
    onDeleteStudent: () -> Unit = {},
    onRestoreStudent: () -> Unit = {},
    onLinkSiblings: () -> Unit,
    onFilterBySiblingGroup: (String) -> Unit,
    onPrintAdmissionForm: () -> Unit,
    onPrintSingleIdCard: () -> Unit,
    onOpenFees: () -> Unit,
    onOpenCoScholastic: () -> Unit = {},
    canViewCertificates: Boolean = false,
    onOpenCertificates: () -> Unit = {},
    onOpenSessionHistory: () -> Unit = {},
    authorizedPickupsCount: Int = 0,
    onOpenAuthorizedPickups: () -> Unit = {},
    canViewRemarksForStudent: Boolean = false,
    remarksCount: Int = 0,
    onOpenRemarks: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isActive = student.isActiveStatus
    val isArchived = student.isArchived
    val photoBitmap = remember(student.photoBase64) {
        decodeBase64Thumbnail(student.photoBase64)
    }

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("register_student_card_${student.admNo}")
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenProfile),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (idCardSelectionMode) {
                    Checkbox(
                        checked = isSelectedForIdCard,
                        onCheckedChange = { onToggleIdCardSelect() },
                        modifier = Modifier.size(48.dp)
                    )
                }
                // Avatar
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (photoBitmap != null) {
                        Image(
                            bitmap = photoBitmap.asImageBitmap(),
                            contentDescription = student.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            Icons.Default.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    FlowRow(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AdaptiveTitleText(
                            text = student.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        val colors = AppTheme.colors
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = when {
                                isActive -> colors.positiveAmountContainer
                                isArchived -> colors.warningMoneyDueContainer
                                else -> colors.negativeAmountContainer
                            }
                        ) {
                            Text(
                                text = when {
                                    isActive -> "Active"
                                    isArchived -> "Archived"
                                    else -> "Left"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = when {
                                    isActive -> colors.positiveAmount
                                    isArchived -> colors.warningMoneyDue
                                    else -> colors.negativeAmount
                                },
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = "Adm No: ${student.admNo} • Class ${student.className}-${student.section} (Roll ${student.rollNo})",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = AppTheme.colors.primaryAccent
                    )
                    if (student.dob.isNotBlank() || student.admissionDate.isNotBlank()) {
                        Text(
                            text = buildList {
                                if (student.dob.isNotBlank()) add("DOB: ${student.dob}")
                                if (student.admissionDate.isNotBlank()) add("Adm Date: ${student.admissionDate}")
                            }.joinToString(" • "),
                            style = MaterialTheme.typography.labelSmall,
                            color = AppTheme.colors.textSecondary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Details Grid
            val colors = AppTheme.colors
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "Father: ${student.fatherName.ifBlank { "—" }} • Mother: ${student.motherName.ifBlank { "—" }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textPrimary
                )
                val mobilesText = buildList {
                    if (student.mobile.isNotBlank()) add("Guardian: ${student.mobile}")
                    if (student.secondMobile.isNotBlank()) add("Alt: ${student.secondMobile}")
                }.joinToString(" • ").ifBlank { "No mobile recorded" }
                Text(
                    text = mobilesText,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                if (student.address.isNotBlank()) {
                    Text(
                        text = "Address: ${student.address}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (student.previousSchool.isNotBlank()) {
                    Text(
                        text = "Previous School: ${student.previousSchool}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }
                if (student.usesTransport) {
                    val trDisplay = remember(student, transportRoutes) {
                        TransportEngine.resolveDisplay(student, transportRoutes)
                    }
                    val resolvedRouteStop = remember(student, transportRoutes) {
                        EntityLookup(
                            transportRoutes = transportRoutes
                        ).resolveStudentTransport(student)
                    }
                    val displayRouteLabel = if (resolvedRouteStop.isRouteRemoved) {
                        resolvedRouteStop.routeNameWithStatus
                    } else {
                        trDisplay.routeName
                    }
                    val displayStopLabel = if (resolvedRouteStop.isStopRemoved) {
                        resolvedRouteStop.stopNameWithStatus
                    } else {
                        trDisplay.stopName
                    }
                    val stopPart = if (displayStopLabel.isNotBlank()) " - $displayStopLabel" else ""
                    val monthPart = if (trDisplay.effectiveStartMonth.isNotBlank()) {
                        " • Start: ${trDisplay.effectiveStartMonth}" +
                            if (trDisplay.effectiveEndMonth.isNotBlank()) "–${trDisplay.effectiveEndMonth}" else ""
                    } else ""
                    val overridePart = if (student.transportFeeOverridden) " [Overridden]" else ""
                    Text(
                        text = "Transport: $displayRouteLabel$stopPart • ${trDisplay.tripType.labelEn}$monthPart • Rs. ${student.transportMonthlyAmount}/mo$overridePart",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.primaryAccent
                    )
                    if (trDisplay.attentionFlags.isNotEmpty()) {
                        Text(
                            text = "⚠ ${trDisplay.attentionFlags.joinToString(" • ") { it.labelEn }}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.negativeAmount
                        )
                    }
                }
                if (!isActive) {
                    Text(
                        text = if (isArchived) {
                            "Archived on ${student.leftDate.ifBlank { "—" }} • Hidden from lists & dues (${student.leftReason.ifBlank { "History preserved" }})"
                        } else {
                            "Left on ${student.leftDate.ifBlank { "—" }} • Reason: ${student.leftReason.ifBlank { "—" }}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isArchived) colors.warningMoneyDue else colors.negativeAmount
                    )
                }
                if (siblings.isNotEmpty() || student.siblingGroupId.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Default.FamilyRestroom,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            text = if (siblings.isNotEmpty()) {
                                "Siblings: ${siblings.joinToString(", ") { "${it.name} (${it.className}-${it.section})" }}"
                            } else {
                                "Family Group: ${student.siblingGroupId}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.clickable {
                                if (student.siblingGroupId.isNotBlank()) {
                                    onFilterBySiblingGroup(student.siblingGroupId)
                                }
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(6.dp))

            // Action chips (all touch targets >= 48.dp, single-line ellipsis, wrapping FlowRow)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                GlassChip(
                    label = "Profile",
                    selected = true,
                    leadingIcon = Icons.Filled.Person,
                    onClick = onOpenProfile,
                    modifier = Modifier.testTag("register_profile_${student.admNo}")
                )
                if (canEditRegister) {
                    GlassChip(
                        label = "Edit",
                        selected = false,
                        leadingIcon = Icons.Filled.Edit,
                        onClick = onEditStudent,
                        modifier = Modifier.testTag("register_edit_${student.admNo}")
                    )
                    GlassChip(
                        label = "Class / Sec",
                        selected = false,
                        leadingIcon = Icons.Filled.SwapHoriz,
                        onClick = onChangeClassSection,
                        modifier = Modifier.testTag("register_change_class_${student.admNo}")
                    )
                    GlassChip(
                        label = if (isActive) "Mark Left" else "Reactivate",
                        selected = false,
                        leadingIcon = if (isActive) Icons.Filled.ExitToApp else Icons.Filled.CheckCircle,
                        onClick = onChangeStatus,
                        modifier = Modifier.testTag("register_status_${student.admNo}")
                    )
                    GlassChip(
                        label = "Siblings",
                        selected = false,
                        leadingIcon = Icons.Filled.FamilyRestroom,
                        onClick = onLinkSiblings,
                        modifier = Modifier.testTag("register_siblings_${student.admNo}")
                    )
                }
                GlassChip(
                    label = "Admission Form PDF",
                    selected = false,
                    leadingIcon = Icons.Filled.PictureAsPdf,
                    onClick = onPrintAdmissionForm,
                    modifier = Modifier.testTag("register_adm_pdf_${student.admNo}")
                )
                if (isOwner) {
                    GlassChip(
                        label = "ID Card PDF",
                        selected = false,
                        leadingIcon = Icons.Filled.Badge,
                        onClick = onPrintSingleIdCard,
                        modifier = Modifier.testTag("register_id_pdf_${student.admNo}")
                    )
                }
                if (canViewFees) {
                    GlassChip(
                        label = "Fees & Account",
                        selected = false,
                        leadingIcon = Icons.Filled.AccountBalanceWallet,
                        onClick = onOpenFees,
                        modifier = Modifier.testTag("register_open_fees_${student.admNo}")
                    )
                }
                if (canViewCertificates) {
                    GlassChip(
                        label = "Certificates (TC / Bonafide)",
                        selected = false,
                        leadingIcon = Icons.Filled.PictureAsPdf,
                        onClick = onOpenCertificates,
                        modifier = Modifier.testTag("register_open_certs_${student.admNo}")
                    )
                }
                GlassChip(
                    label = "Session History",
                    selected = false,
                    leadingIcon = Icons.Filled.School,
                    onClick = onOpenSessionHistory,
                    modifier = Modifier.testTag("register_history_${student.admNo}")
                )
                GlassChip(
                    label = "Authorised Pickups ($authorizedPickupsCount)",
                    selected = false,
                    leadingIcon = Icons.Filled.Badge,
                    onClick = onOpenAuthorizedPickups,
                    modifier = Modifier.testTag("register_pickups_${student.admNo}")
                )
                if (canViewCoScholastic) {
                    GlassChip(
                        label = "Co-Scholastic",
                        selected = false,
                        leadingIcon = Icons.Filled.FactCheck,
                        onClick = onOpenCoScholastic,
                        modifier = Modifier.testTag("register_coscholastic_${student.admNo}")
                    )
                }
                if (canViewRemarksForStudent) {
                    GlassChip(
                        label = "Remarks ($remarksCount)",
                        selected = false,
                        leadingIcon = Icons.Filled.Edit,
                        onClick = onOpenRemarks,
                        modifier = Modifier.testTag("register_remarks_${student.admNo}")
                    )
                }
                if (isArchived && isAdmin) {
                    GlassChip(
                        label = "Restore to Active",
                        selected = false,
                        leadingIcon = Icons.Filled.RestoreFromTrash,
                        onClick = onRestoreStudent,
                        modifier = Modifier.testTag("register_restore_${student.admNo}")
                    )
                }
                if (canEditRegister && isAdmin && !isArchived) {
                    GlassChip(
                        label = "Archive / Delete",
                        selected = false,
                        isWarning = true,
                        leadingIcon = Icons.Filled.DeleteOutline,
                        onClick = onDeleteStudent,
                        modifier = Modifier.testTag("register_delete_${student.admNo}")
                    )
                }
            }
        }
    }
}

internal fun decodeBase64Thumbnail(base64Str: String): android.graphics.Bitmap? {
    val clean = base64Str.trim()
    if (clean.isEmpty()) return null
    return runCatching {
        val raw = if (clean.contains(",")) clean.substringAfter(",") else clean
        val bytes = Base64.decode(raw, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }.getOrNull()
}
