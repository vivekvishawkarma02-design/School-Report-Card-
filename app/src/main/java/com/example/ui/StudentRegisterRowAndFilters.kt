package com.example.ui

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.FamilyRestroom
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.StudentEntity
import com.example.domain.EntityLookup
import com.example.domain.SchoolCertificateRecord
import com.example.domain.StudentInfoRecord
import com.example.domain.StudentInfoValidator
import com.example.domain.StudentLifecycle
import com.example.domain.TransportEngine
import com.example.domain.TransportRouteRecord
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.AppDateFormatter
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSheet
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.LocalEnforceStatusBarTopInsetsInGlassTopBar
import com.example.ui.designsystem.LocalStatusBarTopInsetConsumed
import com.example.ui.designsystem.SchoolIdentityLabels
import com.example.ui.designsystem.StudentNameWithStatus
import com.example.ui.designsystem.statusBarAndCutoutTopInsets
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
    applyStatusBarInsets: Boolean = true,
    isHindi: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val shouldApplyTopInsets = (applyStatusBarInsets || LocalEnforceStatusBarTopInsetsInGlassTopBar.current) &&
        !LocalStatusBarTopInsetConsumed.current
    val topBarInsetsModifier = if (shouldApplyTopInsets) {
        Modifier.windowInsetsPadding(statusBarAndCutoutTopInsets())
    } else {
        Modifier
    }

    GlassSurface(
        shape = RectangleShape,
        intensity = GlassIntensity.Prominent,
        modifier = modifier
            .fillMaxWidth()
            .testTag("register_header")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(topBarInsetsModifier)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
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
                        contentDescription = if (isHindi) "वापस" else "Back",
                        tint = colors.primaryAccent
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    AdaptiveTitleText(
                        text = if (isHindi) "छात्र रजिस्टर" else "Student Register",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("register_header_title")
                    )
                    Text(
                        text = SchoolIdentityLabels.schoolWithSessionSubtitle(schoolName, session, isHindi),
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
                                if (isHindi) "आईडी कार्ड ($selectedIdCardsCount)" else "ID Cards ($selectedIdCardsCount)"
                            } else {
                                if (isHindi) "आईडी कार्ड" else "ID Cards"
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
                            text = if (isHindi) "छात्र जोड़ें" else "Add Student",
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

@OptIn(ExperimentalMaterial3Api::class)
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
    studentDocId: String = "",
    certificates: List<SchoolCertificateRecord> = emptyList(),
    tcIndex: StudentLifecycle.TcIssuedIndex? = null,
    schoolDocId: String = "",
    cachedStudentInfo: StudentInfoRecord? = null,
    isHindi: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val isActive = StudentLifecycle.isActive(
        student,
        studentDocId = studentDocId,
        certificates = certificates,
        tcIndex = tcIndex,
        schoolDocId = schoolDocId
    )
    val isArchived = StudentLifecycle.isArchived(student)
    val photoBitmap = remember(student.photoBase64) {
        decodeBase64Thumbnail(student.photoBase64)
    }
    var detailsExpanded by remember(student.id) { mutableStateOf(false) }
    var showMoreSheet by remember(student.id) { mutableStateOf(false) }

    val trDisplay = remember(student, transportRoutes) {
        if (student.usesTransport) TransportEngine.resolveDisplay(student, transportRoutes) else null
    }
    val resolvedRouteStop = remember(student, transportRoutes) {
        if (student.usesTransport) {
            EntityLookup(transportRoutes = transportRoutes).resolveStudentTransport(student)
        } else {
            null
        }
    }
    val hasExpandableDetails = student.dob.isNotBlank() ||
        student.admissionDate.isNotBlank() ||
        student.address.isNotBlank() ||
        student.previousSchool.isNotBlank() ||
        siblings.isNotEmpty() ||
        student.siblingGroupId.isNotBlank() ||
        (student.usesTransport && trDisplay != null && (trDisplay.stopName.isNotBlank() || trDisplay.effectiveStartMonth.isNotBlank()))

    val showEditInPrimaryRow = !canViewFees && canEditRegister

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("register_student_card_${student.admNo}")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .border(1.dp, colors.glassSubtleBorder, CircleShape),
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
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    StudentNameWithStatus(
                        student = student,
                        studentDocId = studentDocId,
                        certificates = certificates,
                        tcIndex = tcIndex,
                        schoolDocId = schoolDocId,
                        isHindi = isHindi,
                        nameStyle = MaterialTheme.typography.titleMedium,
                        nameFontWeight = FontWeight.Bold,
                        nameColor = colors.textPrimary
                    )
                    Text(
                        text = if (isHindi) {
                            "कक्षा ${student.className}-${student.section} • रोल ${student.rollNo} • प्रवेश ${student.admNo}"
                        } else {
                            "Class ${student.className}-${student.section} • Roll ${student.rollNo} • Adm ${student.admNo}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.primaryAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (isHindi) {
                        "पिता: ${student.fatherName.ifBlank { "—" }} • माता: ${student.motherName.ifBlank { "—" }}"
                    } else {
                        "Father: ${student.fatherName.ifBlank { "—" }} • Mother: ${student.motherName.ifBlank { "—" }}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val mobilesText = buildList {
                    if (student.mobile.isNotBlank()) add(if (isHindi) "अभिभावक: ${student.mobile}" else "Guardian: ${student.mobile}")
                    if (student.secondMobile.isNotBlank()) add(if (isHindi) "वैकल्पिक: ${student.secondMobile}" else "Alt: ${student.secondMobile}")
                }.joinToString(" • ").ifBlank { if (isHindi) "मोबाइल दर्ज नहीं" else "No mobile recorded" }
                Text(
                    text = mobilesText,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (cachedStudentInfo != null) {
                val udiseComp = remember(student, cachedStudentInfo) {
                    StudentInfoValidator.computeCompleteness(student, cachedStudentInfo)
                }
                val isUdiseComplete = udiseComp.isCompleteForUdise
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isUdiseComplete) colors.glassTintSubtle else colors.warningMoneyDueContainer,
                    border = BorderStroke(
                        1.dp,
                        if (isUdiseComplete) colors.glassSubtleBorder else colors.warningMoneyDue.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier.testTag("register_udise_badge_${student.admNo}")
                ) {
                    Text(
                        text = if (isUdiseComplete) {
                            if (isHindi) "UDISE+ पूर्ण (${udiseComp.filledCount}/${udiseComp.totalRequiredCount})"
                            else "UDISE+ Complete (${udiseComp.filledCount}/${udiseComp.totalRequiredCount})"
                        } else {
                            if (isHindi) "UDISE+ अधूरा (${udiseComp.filledCount}/${udiseComp.totalRequiredCount})"
                            else "UDISE+ Incomplete (${udiseComp.filledCount}/${udiseComp.totalRequiredCount})"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isUdiseComplete) colors.primaryAccent else colors.warningMoneyDue,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            if (student.usesTransport && trDisplay != null && resolvedRouteStop != null) {
                val displayRouteLabel = if (resolvedRouteStop.isRouteRemoved) {
                    resolvedRouteStop.routeNameWithStatus
                } else {
                    trDisplay.routeName
                }
                val tripLabel = if (isHindi) trDisplay.tripType.labelHi else trDisplay.tripType.labelEn
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = colors.glassTintSubtle,
                    border = BorderStroke(1.dp, colors.glassSubtleBorder),
                    modifier = Modifier.testTag("register_transport_chip_${student.admNo}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DirectionsBus,
                            contentDescription = null,
                            tint = colors.primaryAccent,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "$displayRouteLabel • $tripLabel • Rs. ${student.transportMonthlyAmount}/mo",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (trDisplay.attentionFlags.isNotEmpty()) {
                    Text(
                        text = "⚠ ${trDisplay.attentionFlags.joinToString(" • ") { if (isHindi) it.labelHi else it.labelEn }}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.negativeAmount,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (!isActive) {
                val formattedLeftDate = if (student.leftDate.isBlank()) {
                    "—"
                } else {
                    AppDateFormatter.formatDisplayDate(student.leftDate, isHindi)
                }
                Text(
                    text = if (isArchived) {
                        if (isHindi) {
                            "आर्काइव: $formattedLeftDate • ${student.leftReason.ifBlank { "इतिहास सुरक्षित" }}"
                        } else {
                            "Archived on $formattedLeftDate • ${student.leftReason.ifBlank { "History preserved" }}"
                        }
                    } else {
                        if (isHindi) {
                            "विद्यालय छोड़ा: $formattedLeftDate • कारण: ${student.leftReason.ifBlank { "—" }}"
                        } else {
                            "Left on $formattedLeftDate • Reason: ${student.leftReason.ifBlank { "—" }}"
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isArchived) colors.warningMoneyDue else colors.negativeAmount,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (hasExpandableDetails) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { detailsExpanded = !detailsExpanded }
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                        .testTag("register_more_details_${student.admNo}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (detailsExpanded) {
                            if (isHindi) "विवरण छिपाएँ" else "Hide details"
                        } else {
                            if (isHindi) "अधिक विवरण" else "More details"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.primaryAccent
                    )
                    Icon(
                        imageVector = if (detailsExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = null,
                        tint = colors.primaryAccent,
                        modifier = Modifier.size(18.dp)
                    )
                }

                if (detailsExpanded) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = colors.glassTintSubtle,
                        border = BorderStroke(1.dp, colors.glassSubtleBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("register_more_details_body_${student.admNo}")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (student.dob.isNotBlank() || student.admissionDate.isNotBlank()) {
                                val dobPart = student.dob.takeIf { it.isNotBlank() }?.let {
                                    val label = if (isHindi) "जन्म तिथि" else "DOB"
                                    "$label: ${AppDateFormatter.formatDisplayDate(it, isHindi)}"
                                }
                                val admPart = student.admissionDate.takeIf { it.isNotBlank() }?.let {
                                    val label = if (isHindi) "प्रवेश तिथि" else "Adm Date"
                                    "$label: ${AppDateFormatter.formatDisplayDate(it, isHindi)}"
                                }
                                Text(
                                    text = listOfNotNull(dobPart, admPart).joinToString(" • "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textPrimary
                                )
                            }
                            if (student.address.isNotBlank()) {
                                Text(
                                    text = "${if (isHindi) "पता" else "Address"}: ${student.address}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                            if (student.previousSchool.isNotBlank()) {
                                Text(
                                    text = "${if (isHindi) "पिछला स्कूल" else "Previous School"}: ${student.previousSchool}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                            if (student.usesTransport && trDisplay != null && resolvedRouteStop != null) {
                                val stopLabel = if (resolvedRouteStop.isStopRemoved) {
                                    resolvedRouteStop.stopNameWithStatus
                                } else {
                                    trDisplay.stopName
                                }
                                val monthRange = if (trDisplay.effectiveStartMonth.isNotBlank()) {
                                    trDisplay.effectiveStartMonth +
                                        if (trDisplay.effectiveEndMonth.isNotBlank()) "–${trDisplay.effectiveEndMonth}" else ""
                                } else ""
                                val trExtra = buildList {
                                    if (stopLabel.isNotBlank()) add("${if (isHindi) "स्टॉप" else "Stop"}: $stopLabel")
                                    if (monthRange.isNotBlank()) add("${if (isHindi) "अवधि" else "Months"}: $monthRange")
                                    if (student.transportFeeOverridden) add(if (isHindi) "कस्टम शुल्क" else "Overridden")
                                }.joinToString(" • ")
                                if (trExtra.isNotBlank()) {
                                    Text(
                                        text = trExtra,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                }
                            }
                            if (siblings.isNotEmpty() || student.siblingGroupId.isNotBlank()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier
                                        .heightIn(min = 36.dp)
                                        .clickable {
                                            if (student.siblingGroupId.isNotBlank()) {
                                                onFilterBySiblingGroup(student.siblingGroupId)
                                            }
                                        }
                                ) {
                                    Icon(
                                        Icons.Default.FamilyRestroom,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = colors.primaryAccent
                                    )
                                    Text(
                                        text = if (siblings.isNotEmpty()) {
                                            "Siblings: ${siblings.joinToString(", ") { "${it.name} (${it.className}-${it.section})" }}"
                                        } else {
                                            "Family Group: ${student.siblingGroupId}"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.primaryAccent
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = colors.glassSubtleBorder)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("register_primary_actions_${student.admNo}"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassButton(
                    text = if (isHindi) "प्रोफ़ाइल" else "Profile",
                    onClick = onOpenProfile,
                    variant = GlassButtonVariant.Primary,
                    leadingIcon = Icons.Filled.Person,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("register_profile_${student.admNo}")
                )
                if (canViewFees) {
                    GlassButton(
                        text = if (isHindi) "फीस" else "Fees",
                        onClick = onOpenFees,
                        variant = GlassButtonVariant.Secondary,
                        leadingIcon = Icons.Filled.AccountBalanceWallet,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("register_open_fees_${student.admNo}")
                    )
                } else if (showEditInPrimaryRow) {
                    GlassButton(
                        text = if (isHindi) "संपादित करें" else "Edit",
                        onClick = onEditStudent,
                        variant = GlassButtonVariant.Secondary,
                        leadingIcon = Icons.Filled.Edit,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("register_edit_${student.admNo}")
                    )
                }
                GlassButton(
                    text = if (isHindi) "अधिक" else "More",
                    onClick = { showMoreSheet = true },
                    variant = GlassButtonVariant.Secondary,
                    leadingIcon = Icons.Filled.MoreHoriz,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("register_more_${student.admNo}")
                )
            }
        }
    }

    if (showMoreSheet) {
        GlassSheet(
            onDismissRequest = { showMoreSheet = false },
            title = student.name,
            subtitle = "Class ${student.className}-${student.section} • Roll ${student.rollNo} • Adm ${student.admNo}"
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("register_more_sheet_${student.admNo}"),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
            if (canEditRegister) {
                StudentActionSheetGroupHeader(if (isHindi) "छात्र प्रबंधन" else "Student")
                if (!showEditInPrimaryRow) {
                    StudentActionSheetRow(
                        label = if (isHindi) "विवरण संपादित करें" else "Edit Student",
                        icon = Icons.Filled.Edit,
                        testTag = "register_edit_${student.admNo}",
                        onClick = {
                            showMoreSheet = false
                            onEditStudent()
                        }
                    )
                }
                StudentActionSheetRow(
                    label = if (isHindi) "कक्षा / सेक्शन बदलें" else "Class / Sec",
                    icon = Icons.Filled.SwapHoriz,
                    testTag = "register_change_class_${student.admNo}",
                    onClick = {
                        showMoreSheet = false
                        onChangeClassSection()
                    }
                )
                StudentActionSheetRow(
                    label = if (isHindi) "भाई-बहन लिंक करें" else "Siblings",
                    icon = Icons.Filled.FamilyRestroom,
                    testTag = "register_siblings_${student.admNo}",
                    onClick = {
                        showMoreSheet = false
                        onLinkSiblings()
                    }
                )
            }

            StudentActionSheetGroupHeader(if (isHindi) "दस्तावेज़ और PDF" else "Documents")
            StudentActionSheetRow(
                label = if (isHindi) "प्रवेश फ़ॉर्म PDF" else "Admission Form PDF",
                icon = Icons.Filled.PictureAsPdf,
                testTag = "register_adm_pdf_${student.admNo}",
                onClick = {
                    showMoreSheet = false
                    onPrintAdmissionForm()
                }
            )
            if (isOwner) {
                StudentActionSheetRow(
                    label = if (isHindi) "आईडी कार्ड PDF" else "ID Card PDF",
                    icon = Icons.Filled.Badge,
                    testTag = "register_id_pdf_${student.admNo}",
                    onClick = {
                        showMoreSheet = false
                        onPrintSingleIdCard()
                    }
                )
            }
            if (canViewCertificates) {
                StudentActionSheetRow(
                    label = if (isHindi) "प्रमाणपत्र (TC / बोनाफाइड)" else "Certificates (TC / Bonafide)",
                    icon = Icons.Filled.PictureAsPdf,
                    testTag = "register_open_certs_${student.admNo}",
                    onClick = {
                        showMoreSheet = false
                        onOpenCertificates()
                    }
                )
            }

            StudentActionSheetGroupHeader(if (isHindi) "इतिहास और रिकॉर्ड" else "History & Records")
            StudentActionSheetRow(
                label = if (isHindi) "सत्र इतिहास" else "Session History",
                icon = Icons.Filled.School,
                testTag = "register_history_${student.admNo}",
                onClick = {
                    showMoreSheet = false
                    onOpenSessionHistory()
                }
            )
            StudentActionSheetRow(
                label = if (isHindi) "अधिकृत पिकअप ($authorizedPickupsCount)" else "Authorised Pickups ($authorizedPickupsCount)",
                icon = Icons.Filled.Badge,
                testTag = "register_pickups_${student.admNo}",
                onClick = {
                    showMoreSheet = false
                    onOpenAuthorizedPickups()
                }
            )
            if (canViewCoScholastic) {
                StudentActionSheetRow(
                    label = if (isHindi) "सह-शैक्षणिक (Co-Scholastic)" else "Co-Scholastic",
                    icon = Icons.Filled.FactCheck,
                    testTag = "register_coscholastic_${student.admNo}",
                    onClick = {
                        showMoreSheet = false
                        onOpenCoScholastic()
                    }
                )
            }
            if (canViewRemarksForStudent) {
                StudentActionSheetRow(
                    label = if (isHindi) "टिप्पणियाँ ($remarksCount)" else "Remarks ($remarksCount)",
                    icon = Icons.Filled.Edit,
                    testTag = "register_remarks_${student.admNo}",
                    onClick = {
                        showMoreSheet = false
                        onOpenRemarks()
                    }
                )
            }

            val hasStatusActions = (canEditRegister && isOwner && !isArchived) ||
                (isArchived && isAdmin) ||
                (canEditRegister && isAdmin && !isArchived)
            if (hasStatusActions) {
                StudentActionSheetGroupHeader(if (isHindi) "स्थिति" else "Status")
                if (canEditRegister && isOwner && !isArchived) {
                    StudentActionSheetRow(
                        label = if (isActive) {
                            if (isHindi) "विद्यालय छोड़ा (Mark Left)" else "Mark Left"
                        } else {
                            if (isHindi) "पुनः प्रवेश (Re-admit)" else "Re-admit"
                        },
                        icon = if (isActive) Icons.Filled.ExitToApp else Icons.Filled.CheckCircle,
                        testTag = "register_status_${student.admNo}",
                        onClick = {
                            showMoreSheet = false
                            onChangeStatus()
                        }
                    )
                }
                if (isArchived && isAdmin) {
                    StudentActionSheetRow(
                        label = if (isHindi) "सक्रिय में पुनर्स्थापित करें" else "Restore to Active",
                        icon = Icons.Filled.RestoreFromTrash,
                        testTag = "register_restore_${student.admNo}",
                        onClick = {
                            showMoreSheet = false
                            onRestoreStudent()
                        }
                    )
                }
                if (canEditRegister && isAdmin && !isArchived) {
                    StudentActionSheetRow(
                        label = if (isHindi) "आर्काइव / हटाएँ" else "Archive / Delete",
                        icon = Icons.Filled.DeleteOutline,
                        isDestructive = true,
                        testTag = "register_delete_${student.admNo}",
                        onClick = {
                            showMoreSheet = false
                            onDeleteStudent()
                        }
                    )
                }
            }
            }
        }
    }
}

@Composable
private fun StudentActionSheetGroupHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = AppTheme.colors.textSecondary,
        modifier = Modifier.padding(top = 4.dp)
    )
}

@Composable
private fun StudentActionSheetRow(
    label: String,
    icon: ImageVector,
    testTag: String,
    isDestructive: Boolean = false,
    onClick: () -> Unit
) {
    val colors = AppTheme.colors
    val tint = if (isDestructive) colors.negativeAmount else colors.primaryAccent
    val textColor = if (isDestructive) colors.negativeAmount else colors.textPrimary
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.glassTintSubtle,
        border = BorderStroke(1.dp, colors.glassSubtleBorder),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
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
