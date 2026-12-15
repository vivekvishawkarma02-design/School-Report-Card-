package com.example.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.RemarksPtmAndGateEngine
import com.example.domain.StudentLifecycle
import com.example.domain.VisitorStatus
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.designsystem.AdaptiveActionItem
import com.example.ui.designsystem.AdaptiveActionRow
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.KeyNumberSummaryCard
import com.example.ui.designsystem.StudentNameWithStatus
import com.example.ui.designsystem.SummaryDetailMetric
import com.example.ui.designsystem.rememberScrollBottomPadding
import com.example.ui.theme.AppTheme
import com.example.util.ImageUtils
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun AddAuthorizedPickupPersonDialog(
    studentName: String,
    hi: Boolean,
    onDismiss: () -> Unit,
    onSave: (personName: String, relation: String, mobile: String, photoBase64: String) -> Unit
) {
    val context = LocalContext.current
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii
    var name by remember { mutableStateOf("") }
    var relation by remember { mutableStateOf("Father") }
    var mobile by remember { mutableStateOf("") }
    var photoBase64 by remember { mutableStateOf("") }

    val photoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            val encoded = ImageUtils.encodeUriToBase64Under150Kb(context, uri)
            if (!encoded.isNullOrBlank()) {
                photoBase64 = encoded
            }
        }
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(
            hi,
            "अधिकृत पिकअप व्यक्ति जोड़ें ($studentName)",
            "Add Authorised Pickup Person ($studentName)"
        ),
        confirmLabel = p10Label(hi, "सहेजें", "Save"),
        confirmEnabled = name.trim().isNotBlank() && relation.trim().isNotBlank(),
        confirmTestTag = "auth_pickup_save_btn",
        dismissLabel = p10Label(hi, "रद्द करें", "Cancel"),
        onConfirm = { onSave(name, relation, mobile, photoBase64) }
    ) {
        GlassTextField(
            value = name,
            onValueChange = { name = it },
            label = p10Label(hi, "नाम (Name)", "Full Name"),
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("auth_pickup_name_input")
        )
        GlassTextField(
            value = relation,
            onValueChange = { relation = it },
            label = p10Label(hi, "संबंध (पिता/माता/चाचा आदि)", "Relation (Father/Mother/Uncle etc.)"),
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("auth_pickup_relation_input")
        )
        GlassTextField(
            value = mobile,
            onValueChange = { mobile = it },
            label = p10Label(hi, "मोबाइल नंबर", "Mobile Number"),
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("auth_pickup_mobile_input")
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            GlassButton(
                text = if (photoBase64.isBlank()) {
                    p10Label(hi, "फोटो जोड़ें", "Add Photo")
                } else {
                    p10Label(hi, "फोटो बदलें", "Change Photo")
                },
                onClick = {
                    photoLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                variant = GlassButtonVariant.Secondary,
                leadingIcon = Icons.Default.AddPhotoAlternate
            )
            if (photoBase64.isNotBlank()) {
                val bmp = remember(photoBase64) { ImageUtils.decodeBase64ToBitmap(photoBase64) }
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(radii.xs))
                    )
                }
            }
        }
    }
}

@Composable
internal fun DailyGateRegisterTab(
    viewModel: SchoolViewModel,
    uiState: SchoolUiState,
    hi: Boolean,
    activeSchoolDocId: String,
    session: String,
    todayIso: String,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val bottomPadding = rememberScrollBottomPadding()
    val entityLookup = rememberEntityLookup(uiState, schoolDocId = activeSchoolDocId, session = session)
    var startDateIso by remember { mutableStateOf(todayIso) }
    var endDateIso by remember { mutableStateOf(todayIso) }

    val filteredPasses = remember(
        uiState.gatePasses,
        activeSchoolDocId,
        session,
        startDateIso,
        endDateIso
    ) {
        RemarksPtmAndGateEngine.filterGatePasses(
            passes = uiState.gatePasses,
            schoolId = activeSchoolDocId,
            session = session,
            fromDateIso = startDateIso,
            toDateIso = endDateIso
        )
    }

    val saveCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.exportGateRegisterCsvToUri(
                destinationUri = uri,
                passes = filteredPasses
            )
        }
    }

    val gateTcIndex = remember(uiState.schoolCertificates) {
        StudentLifecycle.buildTcIssuedIndex(uiState.schoolCertificates)
    }
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            start = spacing.lg,
            top = spacing.md,
            end = spacing.lg,
            bottom = bottomPadding
        ),
        verticalArrangement = Arrangement.spacedBy(spacing.md)
    ) {
        item(key = "gate_reg_filters") {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                AdaptiveTitleText(
                    text = p10Label(
                        hi,
                        "दैनिक गेट रजिस्टर (${filteredPasses.size} पास)",
                        "Daily Gate Register (${filteredPasses.size} passes)"
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary
                )

                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                    if (tight) {
                        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                            GlassTextField(
                                value = startDateIso,
                                onValueChange = { startDateIso = it },
                                label = p10Label(hi, "प्रारंभ तिथि (YYYY-MM-DD)", "From Date"),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("gate_reg_from_date_input")
                            )
                            GlassTextField(
                                value = endDateIso,
                                onValueChange = { endDateIso = it },
                                label = p10Label(hi, "अंतिम तिथि (YYYY-MM-DD)", "To Date"),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("gate_reg_to_date_input")
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                        ) {
                            GlassTextField(
                                value = startDateIso,
                                onValueChange = { startDateIso = it },
                                label = p10Label(hi, "प्रारंभ तिथि (YYYY-MM-DD)", "From Date"),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("gate_reg_from_date_input")
                            )
                            GlassTextField(
                                value = endDateIso,
                                onValueChange = { endDateIso = it },
                                label = p10Label(hi, "अंतिम तिथि (YYYY-MM-DD)", "To Date"),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("gate_reg_to_date_input")
                            )
                        }
                    }
                }

                if (uiState.canExportGateRegisterCsv) {
                    AdaptiveActionRow(
                        actions = listOf(
                            AdaptiveActionItem(
                                id = "gate_save_csv",
                                label = p10Label(hi, "CSV सहेजें", "Save CSV"),
                                icon = Icons.Default.Download,
                                testTag = "gate_reg_save_csv_btn",
                                onClick = {
                                    saveCsvLauncher.launch("Gate_Register_${startDateIso}_to_${endDateIso}.csv")
                                }
                            ),
                            AdaptiveActionItem(
                                id = "gate_share_csv",
                                label = p10Label(hi, "CSV साझा करें", "Share CSV"),
                                icon = Icons.Default.Share,
                                testTag = "gate_reg_share_csv_btn",
                                onClick = {
                                    viewModel.shareGateRegisterCsv(
                                        passes = filteredPasses,
                                        startDateIso = startDateIso,
                                        endDateIso = endDateIso
                                    )
                                }
                            )
                        ),
                        collapseToOverflowWhenTight = false
                    )
                }
            }
        }

        if (filteredPasses.isEmpty()) {
            item(key = "gate_reg_empty") {
                EmptyState(
                    title = p10Label(hi, "कोई गेट पास नहीं मिला", "No gate passes found"),
                    message = p10Label(
                        hi,
                        "चयनित तिथि सीमा में कोई गेट पास नहीं मिला।",
                        "No early leave gate passes found in the selected date range."
                    ),
                    icon = Icons.Default.MeetingRoom
                )
            }
        } else {
            items(filteredPasses, key = { it.id }) { pass ->
                val resolvedStu = entityLookup.resolveStudent(
                    studentIdOrKey = pass.studentId,
                    storedName = pass.studentName,
                    storedClassName = pass.className,
                    storedSection = pass.section,
                    storedAdmNo = pass.studentAdmNo
                )
                val matchedStudentEntity = remember(uiState.allStudents, uiState.studentDocIdByLongId, pass.studentId) {
                    uiState.allStudents.firstOrNull { st ->
                        uiState.studentDocIdFor(st.id) == pass.studentId || st.id.toString() == pass.studentId
                    }
                }
                val resolvedPickup = if (!pass.isOneTimePickup && pass.pickupPersonId.isNotBlank()) {
                    entityLookup.resolveAuthorizedPickup(
                        pickupPersonId = pass.pickupPersonId,
                        storedName = pass.pickupPersonName,
                        storedRelation = pass.pickupRelation,
                        storedMobile = pass.pickupMobile
                    )
                } else {
                    null
                }
                val pickupDisplayName = resolvedPickup?.displayNameWithStatus ?: pass.pickupPersonName
                val pickupRelation = resolvedPickup?.relation ?: pass.pickupRelation
                val pickupMobile = resolvedPickup?.mobile ?: pass.pickupMobile
                val isCancelled = pass.isCancelled
                GlassCard(
                    tintOverride = if (isCancelled) colors.negativeAmountContainer else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gate_pass_card_${pass.passNumber}")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            if (matchedStudentEntity != null) {
                                StudentNameWithStatus(
                                    student = matchedStudentEntity,
                                    studentDocId = uiState.studentDocIdFor(matchedStudentEntity.id),
                                    certificates = uiState.schoolCertificates,
                                    tcIndex = gateTcIndex,
                                    schoolDocId = activeSchoolDocId,
                                    isHindi = hi,
                                    nameStyle = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "(${resolvedStu.className}-${resolvedStu.section}) • ${com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(pass.dateIso, hi)} • ${pass.leaveTime}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                            } else {
                                Text(
                                    text = "${resolvedStu.displayNameWithStatus} (${resolvedStu.className}-${resolvedStu.section})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = "${com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(pass.dateIso, hi)} • ${pass.leaveTime}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                            }
                        }
                        Spacer(Modifier.width(spacing.sm))
                        StatusChip(
                            label = if (isCancelled) {
                                p10Label(hi, "रद्द • ${pass.passNumber}", "CANCELLED • ${pass.passNumber}")
                            } else {
                                pass.passNumber
                            },
                            tone = if (isCancelled) StatusTone.ERROR else StatusTone.SUCCESS
                        )
                    }

                    if (isCancelled && pass.cancelReason.isNotBlank()) {
                        Text(
                            text = "${p10Label(hi, "रद्द कारण", "Cancelled")}: ${pass.cancelReason}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.negativeAmount
                        )
                    }

                    Text(
                        text = "${p10Label(hi, "कारण", "Reason")}: ${pass.reason}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textPrimary
                    )
                    val modeStr = if (!pass.isOneTimePickup) {
                        p10Label(hi, "अधिकृत सूची", "Authorised List")
                    } else {
                        p10Label(hi, "एक-बारगी (फ़ोन पुष्टि ✓)", "One-Time (Phone Confirmed ✓)")
                    }
                    Text(
                        text = "${p10Label(hi, "ले जाने वाले", "Taken By")}: $pickupDisplayName ($pickupRelation) • $pickupMobile [$modeStr]",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${p10Label(hi, "अनुमति", "Approved By")}: ${pass.approvedByName}" +
                                if (pass.markedHalfDayAttendance) " • Half-Day ✓" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        GlassButton(
                            text = p10Label(hi, "A5 पर्ची PDF", "A5 Slip PDF"),
                            onClick = { viewModel.previewGatePassA5Pdf(pass) },
                            variant = GlassButtonVariant.Text,
                            leadingIcon = Icons.Default.PictureAsPdf,
                            modifier = Modifier.testTag("gate_pass_reprint_btn_${pass.passNumber}")
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun VisitorRegisterTab(
    viewModel: SchoolViewModel,
    uiState: SchoolUiState,
    hi: Boolean,
    activeSchoolDocId: String,
    todayIso: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii
    val bottomPadding = rememberScrollBottomPadding()
    var filterDateIso by remember { mutableStateOf(todayIso) }

    var visitorName by remember { mutableStateOf("") }
    var visitorMobile by remember { mutableStateOf("") }
    var visitorPurpose by remember { mutableStateOf("") }
    var whomToMeet by remember { mutableStateOf("Principal / Office") }
    var timeInLabel by remember {
        mutableStateOf(SimpleDateFormat("hh:mm a", Locale.US).format(Date()))
    }
    var visitorPhotoBase64 by remember { mutableStateOf("") }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            val encoded = ImageUtils.encodeUriToBase64Under150Kb(context, uri)
            if (!encoded.isNullOrBlank()) {
                visitorPhotoBase64 = encoded
            }
        }
    }

    val visitorsForDate = remember(uiState.visitorEntries, activeSchoolDocId, filterDateIso) {
        val cleanDate = filterDateIso.trim()
        uiState.visitorEntries
            .filter { it.schoolId == activeSchoolDocId && (cleanDate.isBlank() || it.dateIso == cleanDate) }
            .sortedByDescending { it.createdAtMs }
    }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            start = spacing.lg,
            top = spacing.md,
            end = spacing.lg,
            bottom = bottomPadding
        ),
        verticalArrangement = Arrangement.spacedBy(spacing.md)
    ) {
        if (uiState.canEditGateModule) {
            item(key = "visitor_checkin_form") {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    AdaptiveTitleText(
                        text = p10Label(hi, "नया आगंतुक प्रवेश (Visitor Check-In)", "New Visitor Entry"),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary
                    )

                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                        if (tight) {
                            Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                GlassTextField(
                                    value = visitorName,
                                    onValueChange = { visitorName = it },
                                    label = p10Label(hi, "आगंतुक का नाम", "Visitor Name"),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("visitor_name_input")
                                )
                                GlassTextField(
                                    value = visitorMobile,
                                    onValueChange = { visitorMobile = it },
                                    label = p10Label(hi, "मोबाइल नंबर", "Mobile"),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("visitor_mobile_input")
                                )
                                GlassTextField(
                                    value = visitorPurpose,
                                    onValueChange = { visitorPurpose = it },
                                    label = p10Label(hi, "आने का उद्देश्य (Purpose)", "Purpose"),
                                    placeholder = p10Label(hi, "उदा. प्रवेश पूछताछ / शुल्क", "e.g. Admission Enquiry"),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("visitor_purpose_input")
                                )
                                GlassTextField(
                                    value = whomToMeet,
                                    onValueChange = { whomToMeet = it },
                                    label = p10Label(hi, "किससे मिलना है", "Whom to Meet"),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("visitor_whom_input")
                                )
                                GlassTextField(
                                    value = timeInLabel,
                                    onValueChange = { timeInLabel = it },
                                    label = p10Label(hi, "प्रवेश समय (Time In)", "Time In"),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("visitor_time_in_input")
                                )
                                GlassButton(
                                    text = if (visitorPhotoBase64.isBlank()) {
                                        p10Label(hi, "फोटो (वैकल्पिक)", "Photo (Optional)")
                                    } else {
                                        p10Label(hi, "फोटो जुड़ा ✓", "Photo Added ✓")
                                    },
                                    onClick = {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    variant = GlassButtonVariant.Secondary,
                                    leadingIcon = Icons.Default.AddPhotoAlternate,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("visitor_photo_btn")
                                )
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                                ) {
                                    GlassTextField(
                                        value = visitorName,
                                        onValueChange = { visitorName = it },
                                        label = p10Label(hi, "आगंतुक का नाम", "Visitor Name"),
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("visitor_name_input")
                                    )
                                    GlassTextField(
                                        value = visitorMobile,
                                        onValueChange = { visitorMobile = it },
                                        label = p10Label(hi, "मोबाइल नंबर", "Mobile"),
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("visitor_mobile_input")
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                                ) {
                                    GlassTextField(
                                        value = visitorPurpose,
                                        onValueChange = { visitorPurpose = it },
                                        label = p10Label(hi, "आने का उद्देश्य (Purpose)", "Purpose"),
                                        placeholder = p10Label(hi, "उदा. प्रवेश पूछताछ / शुल्क", "e.g. Admission Enquiry"),
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("visitor_purpose_input")
                                    )
                                    GlassTextField(
                                        value = whomToMeet,
                                        onValueChange = { whomToMeet = it },
                                        label = p10Label(hi, "किससे मिलना है", "Whom to Meet"),
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("visitor_whom_input")
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    GlassTextField(
                                        value = timeInLabel,
                                        onValueChange = { timeInLabel = it },
                                        label = p10Label(hi, "प्रवेश समय (Time In)", "Time In"),
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("visitor_time_in_input")
                                    )
                                    GlassButton(
                                        text = if (visitorPhotoBase64.isBlank()) {
                                            p10Label(hi, "फोटो (वैकल्पिक)", "Photo")
                                        } else {
                                            p10Label(hi, "फोटो जुड़ा ✓", "Photo ✓")
                                        },
                                        onClick = {
                                            photoPickerLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        variant = GlassButtonVariant.Secondary,
                                        leadingIcon = Icons.Default.AddPhotoAlternate,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("visitor_photo_btn")
                                    )
                                }
                            }
                        }
                    }

                    GlassButton(
                        text = p10Label(hi, "आगंतुक प्रवेश दर्ज करें", "Record Visitor Check-In"),
                        onClick = {
                            viewModel.addVisitorEntry(
                                schoolDocId = activeSchoolDocId,
                                dateIso = filterDateIso,
                                visitorName = visitorName,
                                mobile = visitorMobile,
                                purpose = visitorPurpose,
                                whomToMeet = whomToMeet,
                                timeIn = timeInLabel,
                                photoBase64 = visitorPhotoBase64
                            ) { ok, msg ->
                                viewModel.feedbackController.showResult(ok, msg)
                                if (ok) {
                                    visitorName = ""
                                    visitorMobile = ""
                                    visitorPurpose = ""
                                    visitorPhotoBase64 = ""
                                    timeInLabel = SimpleDateFormat("hh:mm a", Locale.US).format(Date())
                                }
                            }
                        },
                        enabled = visitorName.trim().isNotBlank() && visitorPurpose.trim().isNotBlank(),
                        leadingIcon = Icons.Default.Badge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("visitor_checkin_btn")
                    )
                }
            }
        }

        item(key = "visitor_summary") {
            val insideCount = visitorsForDate.count { it.isInside }
            KeyNumberSummaryCard(
                title = p10Label(hi, "आगंतुक सूची", "Visitors on Date"),
                keyValue = "${visitorsForDate.size}",
                details = listOf(
                    SummaryDetailMetric(
                        label = p10Label(hi, "अंदर", "Inside"),
                        value = "$insideCount",
                        accentColor = colors.warningMoneyDue
                    ),
                    SummaryDetailMetric(
                        label = p10Label(hi, "बाहर गए", "Signed Out"),
                        value = "${visitorsForDate.size - insideCount}",
                        accentColor = colors.positiveAmount
                    )
                ),
                extraContent = {
                    GlassTextField(
                        value = filterDateIso,
                        onValueChange = { filterDateIso = it },
                        label = p10Label(hi, "तिथि", "Date"),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            )
        }

        if (visitorsForDate.isEmpty()) {
            item(key = "visitor_empty") {
                EmptyState(
                    title = p10Label(hi, "कोई आगंतुक नहीं", "No visitor entries"),
                    message = p10Label(
                        hi,
                        "इस तिथि पर कोई आगंतुक प्रविष्टि नहीं है।",
                        "No visitor entries recorded for this date."
                    ),
                    icon = Icons.Default.Badge
                )
            }
        } else {
            items(visitorsForDate, key = { it.id }) { visitor ->
                val isInside = visitor.status == VisitorStatus.IN
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("visitor_card_${visitor.id}")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                    ) {
                        if (visitor.photoBase64.isNotBlank()) {
                            val bmp = remember(visitor.photoBase64) {
                                ImageUtils.decodeBase64ToBitmap(visitor.photoBase64)
                            }
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = visitor.visitorName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(radii.xs))
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                            ) {
                                Text(
                                    text = visitor.visitorName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                StatusChip(
                                    label = if (hi) visitor.status.labelHi else visitor.status.labelEn,
                                    tone = if (isInside) StatusTone.WARNING else StatusTone.SUCCESS
                                )
                            }
                            Text(
                                text = "${p10Label(hi, "उद्देश्य", "Purpose")}: ${visitor.purpose} • ${p10Label(hi, "मिलना", "Meet")}: ${visitor.whomToMeet}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textPrimary
                            )
                            val timeSummary = if (visitor.timeOut.isNotBlank()) {
                                "In: ${visitor.timeIn} • Out: ${visitor.timeOut}"
                            } else {
                                "In: ${visitor.timeIn}"
                            }
                            Text(
                                text = "${visitor.mobile.ifBlank { p10Label(hi, "फ़ोन नहीं", "No phone") }} • $timeSummary",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary
                            )
                        }
                    }

                    if (isInside && uiState.canEditGateModule) {
                        GlassButton(
                            text = p10Label(hi, "बाहर गए (Sign Out)", "Sign Out"),
                            onClick = {
                                viewModel.signOutVisitorEntry(visitor) { ok, msg ->
                                    viewModel.feedbackController.showResult(ok, msg)
                                }
                            },
                            variant = GlassButtonVariant.Secondary,
                            leadingIcon = Icons.AutoMirrored.Filled.ExitToApp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("visitor_signout_btn_${visitor.id}")
                        )
                    }
                }
            }
        }
    }
}
