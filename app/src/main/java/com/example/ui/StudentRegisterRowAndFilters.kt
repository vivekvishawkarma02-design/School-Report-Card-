package com.example.ui

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.material.icons.filled.WarningAmber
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import com.example.ui.design.AppBottomSheet
import com.example.ui.design.Avatar
import com.example.ui.design.DesignTokens
import com.example.ui.design.InfoCard
import com.example.ui.design.PrimaryButton
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.design.formatIndianRupees
import com.example.ui.design.formatIstDateDdMmmYyyy
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassIntensity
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
    isHindi: Boolean = false,
    modifier: Modifier = Modifier
) {
    InfoCard(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = DesignTokens.Spacing.lg)
            .testTag("register_empty_state_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = DesignTokens.Spacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
        ) {
            Icon(
                imageVector = Icons.Filled.PersonAdd,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(38.dp)
            )
            AdaptiveTitleText(
                text = if (!hasAnyStudentsInSession) {
                    p10Label(isHindi, "पहला छात्र जोड़ें", "Add First Student")
                } else {
                    p10Label(
                        isHindi,
                        "वर्तमान फ़िल्टर से कोई छात्र नहीं मिला।",
                        "No students match the current filter."
                    )
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag("register_empty_state_title")
            )
            Text(
                text = if (!hasAnyStudentsInSession) {
                    if (canEditRegister) {
                        p10Label(
                            isHindi,
                            "रजिस्टर में अपना पहला छात्र जोड़ें, या CSV और Excel से बल्क इम्पोर्ट करें।",
                            "Add your first student to the register, or use Bulk Import for CSV and Excel files."
                        )
                    } else {
                        p10Label(
                            isHindi,
                            "इस स्कूल में अभी तक कोई छात्र नहीं जोड़ा गया है (केवल देखने की अनुमति)।",
                            "No students have been added to this school yet (view-only access)."
                        )
                    }
                } else {
                    p10Label(
                        isHindi,
                        "खोज या फ़िल्टर बदलें या रजिस्टर में नया छात्र जोड़ें।",
                        "Adjust search/filter chips or add a new student to the register."
                    )
                },
                style = DesignTokens.Type.scaledTextStyle(
                    MaterialTheme.typography.bodySmall,
                    isHindi = isHindi
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (canEditRegister) {
                PrimaryButton(
                    text = p10Label(isHindi, "पहला छात्र जोड़ें", "Add First Student"),
                    onClick = onAddFirstStudent,
                    leadingIcon = Icons.Filled.PersonAdd,
                    isHindi = isHindi,
                    modifier = Modifier.testTag("register_add_first_student_button")
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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
    feeRemainingDue: Int? = null,
    photoConsentWithdrawn: Boolean = false,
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

    InfoCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("register_student_card_${student.admNo}")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)) {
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
                Avatar(
                    name = student.name,
                    photoBase64 = if (photoConsentWithdrawn) "" else student.photoBase64,
                    size = 48.dp,
                    contentDescription = student.name
                )

                Spacer(modifier = Modifier.width(DesignTokens.Spacing.md))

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
                        maxLines = 2,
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
                    maxLines = 2,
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
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if ((canViewFees && feeRemainingDue != null) || cachedStudentInfo != null || (student.usesTransport && trDisplay != null && resolvedRouteStop != null)) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (canViewFees && feeRemainingDue != null) {
                        val isPaid = feeRemainingDue <= 0
                        StatusChip(
                            label = if (isPaid) {
                                p10Label(isHindi, "फीस पूर्ण", "Fees Paid")
                            } else {
                                p10Label(
                                    isHindi,
                                    "बकाया ${formatIndianRupees(feeRemainingDue)}",
                                    "Due ${formatIndianRupees(feeRemainingDue)}"
                                )
                            },
                            tone = if (isPaid) StatusTone.SUCCESS else StatusTone.WARNING,
                            leadingIcon = if (isPaid) Icons.Filled.CheckCircle else Icons.Filled.AccountBalanceWallet,
                            isHindi = isHindi,
                            modifier = Modifier.testTag("register_fee_status_${student.admNo}")
                        )
                    }

                    if (cachedStudentInfo != null) {
                        val udiseComp = remember(student, cachedStudentInfo) {
                            StudentInfoValidator.computeCompleteness(student, cachedStudentInfo)
                        }
                        val isUdiseComplete = udiseComp.isCompleteForUdise
                        StatusChip(
                            label = if (isUdiseComplete) {
                                p10Label(
                                    isHindi,
                                    "UDISE+ पूर्ण (${udiseComp.filledCount}/${udiseComp.totalRequiredCount})",
                                    "UDISE+ Complete (${udiseComp.filledCount}/${udiseComp.totalRequiredCount})"
                                )
                            } else {
                                p10Label(
                                    isHindi,
                                    "UDISE+ अधूरा (${udiseComp.filledCount}/${udiseComp.totalRequiredCount})",
                                    "UDISE+ Incomplete (${udiseComp.filledCount}/${udiseComp.totalRequiredCount})"
                                )
                            },
                            tone = if (isUdiseComplete) StatusTone.INFO else StatusTone.WARNING,
                            leadingIcon = if (isUdiseComplete) Icons.Filled.CheckCircle else Icons.Filled.WarningAmber,
                            isHindi = isHindi,
                            modifier = Modifier.testTag("register_udise_badge_${student.admNo}")
                        )
                    }

                    if (student.usesTransport && trDisplay != null && resolvedRouteStop != null) {
                        val displayRouteLabel = if (resolvedRouteStop.isRouteRemoved) {
                            resolvedRouteStop.routeNameWithStatus
                        } else {
                            trDisplay.routeName
                        }
                        val tripLabel = if (isHindi) trDisplay.tripType.labelHi else trDisplay.tripType.labelEn
                        StatusChip(
                            label = "$displayRouteLabel • $tripLabel • ${formatIndianRupees(student.transportMonthlyAmount)}/mo",
                            tone = StatusTone.INFO,
                            leadingIcon = Icons.Filled.DirectionsBus,
                            isHindi = isHindi,
                            modifier = Modifier.testTag("register_transport_chip_${student.admNo}")
                        )
                    }
                }
                if (student.usesTransport && trDisplay != null && trDisplay.attentionFlags.isNotEmpty()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WarningAmber,
                            contentDescription = null,
                            tint = colors.negativeAmount,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = trDisplay.attentionFlags.joinToString(" • ") { if (isHindi) it.labelHi else it.labelEn },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.negativeAmount,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (!isActive) {
                val formattedLeftDate = if (student.leftDate.isBlank()) {
                    "—"
                } else {
                    formatIstDateDdMmmYyyy(student.leftDate)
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
                        .clip(RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.md))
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
                        shape = RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.md),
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
                                    "$label: ${formatIstDateDdMmmYyyy(it)}"
                                }
                                val admPart = student.admissionDate.takeIf { it.isNotBlank() }?.let {
                                    val label = if (isHindi) "प्रवेश तिथि" else "Adm Date"
                                    "$label: ${formatIstDateDdMmmYyyy(it)}"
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
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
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
                                            val prefix = if (isHindi) "भाई-बहन" else "Siblings"
                                            "$prefix: ${siblings.joinToString(", ") { "${it.name} (${it.className}-${it.section})" }}"
                                        } else {
                                            val prefix = if (isHindi) "परिवार समूह" else "Family Group"
                                            "$prefix: ${student.siblingGroupId}"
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
        AppBottomSheet(
            onDismissRequest = { showMoreSheet = false },
            title = student.name,
            isHindi = isHindi
        ) {
            Text(
                text = p10Label(
                    isHindi,
                    "कक्षा ${student.className}-${student.section} • रोल ${student.rollNo} • प्रवेश ${student.admNo}",
                    "Class ${student.className}-${student.section} • Roll ${student.rollNo} • Adm ${student.admNo}"
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("register_more_sheet_${student.admNo}"),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)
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
                    label = if (isHindi) "प्रमाणपत्र (TC व बोनाफाइड)" else "Certificates (TC / Bonafide)",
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
                    label = if (isHindi) "सह-शैक्षिक" else "Co-Scholastic",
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
                            if (isHindi) "विद्यालय छोड़ा चिह्नित करें" else "Mark Left"
                        } else {
                            if (isHindi) "पुनः प्रवेश" else "Re-admit"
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
        shape = RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.md),
        color = colors.glassTintSubtle,
        border = BorderStroke(1.dp, colors.glassSubtleBorder),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.md))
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
