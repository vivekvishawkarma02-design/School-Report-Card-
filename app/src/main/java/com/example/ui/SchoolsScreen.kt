package com.example.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Class
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ads.findActivityOrNull
import com.example.data.ClassGroupEntity
import com.example.data.SchoolClassEntity
import com.example.data.SchoolEntity
import com.example.data.SchoolTemplateSource
import com.example.domain.AppModule
import com.example.domain.NameAliasResolver
import com.example.domain.RenameAliasRecord
import com.example.domain.RenameTargetType
import com.example.ui.design.OfflineBanner
import com.example.ui.design.StatusChip as DesignStatusChip
import com.example.ui.design.StatusTone
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.theme.AbsentAmber
import com.example.ui.theme.AppTheme
import com.example.ui.theme.PassGreen
import com.example.ui.theme.calmEnterOnce
import com.example.util.ImageUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.domain.i18n.suiteUiFmt

@Composable
fun SchoolsScreen(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    LaunchedEffect(uiState.filter.session) {
        viewModel.ensureFullSessionStudentAttendanceLoaded(uiState.filter.session)
    }

    var showAddEditDialog by remember { mutableStateOf(false) }
    var editingSchool by remember { mutableStateOf<SchoolEntity?>(null) }
    var managingClassesSchoolId by remember { mutableStateOf<Long?>(null) }
    var deletingSchool by remember { mutableStateOf<SchoolEntity?>(null) }
    val canEditSchools = uiState.canEdit(AppModule.SETTINGS)
    val adsUiState by viewModel.adsUiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = remember(context) { context.findActivityOrNull() }
    val isHindi = uiState.phase10HindiLabels
    val anyDataEntryDialogOpen = showAddEditDialog || managingClassesSchoolId != null || deletingSchool != null

    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val scrollBottomPadding = com.example.ui.designsystem.rememberScrollBottomPadding(
        extraOverlayHeight = if (canEditSchools) {
            com.example.ui.designsystem.ScrollClearanceDefaults.FabExtraClearance
        } else {
            0.dp
        }
    )
    val fabBottomPadding = com.example.ui.designsystem.rememberScrollBottomPadding(
        breathingGap = spacing.lg
    )

    GlassBackdropCanvas(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    com.example.ui.designsystem.GlassTopBar(
                        title = p10Label(isHindi, "स्कूल व कक्षाएँ", "Schools & Classes"),
                        subtitle = suiteUiFmt(isHindi, "{0} सक्रिय • कुल {1} स्कूल", "{0} active • {1} total school(s)", uiState.activeSchools.size, uiState.schools.size),
                        onNavigationClick = onBack,
                        backTestTag = "schools_back_button"
                    )

                    OfflineBanner(
                        isOffline = !uiState.isOnline,
                        isHindi = isHindi,
                        modifier = Modifier.padding(horizontal = spacing.lg, vertical = spacing.xs)
                    )

                    if (uiState.schools.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = com.example.ui.designsystem.AdaptiveLayoutRules.TABLET_CONTENT_MAX_WIDTH)
                                    .padding(spacing.lg)
                            ) {
                                EmptyStatePanel(
                                    icon = Icons.Default.Apartment,
                                    title = p10Label(isHindi, "अभी कोई स्कूल नहीं जोड़ा गया", "No schools added yet"),
                                    message = if (canEditSchools)
                                        p10Label(isHindi, "अपना पहला स्कूल, लोगो, पता, कक्षाएँ और विषय जोड़ने के लिए + दबाएँ।", "Tap + to add your first school with its own logo, address, classes, and subjects.")
                                    else
                                        p10Label(isHindi, "आपके खाते को अभी कोई स्कूल नहीं सौंपा गया है।", "No schools assigned to your account yet."),
                                    actionLabel = if (canEditSchools) p10Label(isHindi, "स्कूल जोड़ें", "Add School") else null,
                                    onAction = if (canEditSchools) {
                                        {
                                            editingSchool = null
                                            showAddEditDialog = true
                                        }
                                    } else null
                                )
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .widthIn(max = com.example.ui.designsystem.AdaptiveLayoutRules.TABLET_CONTENT_MAX_WIDTH),
                                contentPadding = PaddingValues(
                                    start = spacing.lg,
                                    end = spacing.lg,
                                    top = spacing.md,
                                    bottom = scrollBottomPadding
                                ),
                                verticalArrangement = Arrangement.spacedBy(spacing.md)
                            ) {
                                itemsIndexed(uiState.schools, key = { _, it -> it.id }) { idx, school ->
                                    val studentCount = uiState.studentCountForSchool(school.id)
                                    val classCount = uiState.classCountForSchool(school.id)
                                    val isCurrent = uiState.activeSchool.id == school.id

                                    SchoolListCard(
                                        school = school,
                                        studentCount = studentCount,
                                        classCount = classCount,
                                        isCurrent = isCurrent,
                                        isHindi = isHindi,
                                        canEdit = canEditSchools,
                                        onSelect = { viewModel.selectSchool(school.id) },
                                        onEdit = {
                                            editingSchool = school
                                            showAddEditDialog = true
                                        },
                                        onManageClasses = { managingClassesSchoolId = school.id },
                                        onToggleActive = { viewModel.setSchoolActive(school, !school.active) },
                                        onDelete = { deletingSchool = school },
                                        modifier = Modifier.calmEnterOnce(index = idx)
                                    )
                                }
                            }
                        }
                    }
                }

                if (canEditSchools) {
                    FloatingActionButton(
                        onClick = {
                            editingSchool = null
                            showAddEditDialog = true
                        },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(
                                start = spacing.lg,
                                top = spacing.lg,
                                end = spacing.lg,
                                bottom = fabBottomPadding
                            )
                            .testTag("add_school_fab")
                    ) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = p10Label(isHindi, "नया स्कूल जोड़ें", "Add School")
                        )
                    }
                }
            }
        }
    }

    if (showAddEditDialog) {
        SchoolFormDialog(
            existing = editingSchool,
            existingSchools = uiState.schools,
            isHindi = isHindi,
            onSaveNew = { name, address, mobile, email, logoBase64, active, templateSource, onResult ->
                viewModel.createSchool(name, address, mobile, email, logoBase64, active, templateSource, onResult)
            },
            onSaveEdit = { updated, onResult ->
                viewModel.updateSchool(updated, onResult)
            },
            onDismiss = { showAddEditDialog = false }
        )
    }

    val targetSchoolForClasses = managingClassesSchoolId?.let { uiState.schoolById(it) }
    if (targetSchoolForClasses != null) {
        SchoolClassesManagerDialog(
            school = targetSchoolForClasses,
            uiState = uiState,
            viewModel = viewModel,
            onDismiss = { managingClassesSchoolId = null }
        )
    }

    deletingSchool?.let { school ->
        val count = uiState.studentCountForSchool(school.id)
        if (count > 0) {
            GlassDialog(
                onDismissRequest = { deletingSchool = null },
                title = p10Label(isHindi, "स्कूल हटाया नहीं जा सकता", "Cannot Delete School"),
                confirmLabel = p10Label(isHindi, "निष्क्रिय करें", "Deactivate Instead"),
                onConfirm = {
                    viewModel.setSchoolActive(school, false)
                    deletingSchool = null
                },
                dismissLabel = p10Label(isHindi, "बंद करें", "Close"),
                onDismiss = { deletingSchool = null },
                modifier = Modifier.testTag("feedback_dialog")
            ) {
                Text(
                    text = suiteUiFmt(isHindi, "'{0}' में अभी {1} छात्र हैं। पहले छात्रों को हटाएँ या स्कूल को निष्क्रिय करें।", "'{0}' still has {1} student(s). Remove its students first or deactivate the school instead.", school.name, count),
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppTheme.colors.textPrimary
                )
            }
        } else {
            ConfirmDangerDialog(
                title = suiteUiFmt(isHindi, "'{0}' हटाएँ?", "Delete '{0}'?", school.name),
                message = p10Label(isHindi, "इस स्कूल में 0 छात्र हैं। इसे हटाने से स्कूल, कक्षाएँ और विषय सेटअप स्थायी रूप से मिट जाएँगे।", "This school has 0 students. Deleting it will permanently remove the school along with its class and subject setup."),
                confirmLabel = p10Label(isHindi, "स्कूल हटाएँ", "Delete School"),
                onConfirm = {
                    viewModel.deleteSchool(school)
                    deletingSchool = null
                },
                onDismiss = { deletingSchool = null }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SchoolListCard(
    school: SchoolEntity,
    studentCount: Int,
    classCount: Int,
    isCurrent: Boolean,
    isHindi: Boolean,
    canEdit: Boolean,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onManageClasses: () -> Unit,
    onToggleActive: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    GlassCard(
        onClick = if (school.active) onSelect else null,
        borderOverride = if (isCurrent) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = modifier
            .fillMaxWidth()
            .testTag("school_card_${school.id}")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.md)
            ) {
                SchoolLogoAvatar(school = school, size = 56.dp)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        AdaptiveTitleText(
                            text = school.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                            maxLines = 2
                        )
                        DesignStatusChip(
                            label = if (school.active) {
                                p10Label(isHindi, "सक्रिय", "ACTIVE")
                            } else {
                                p10Label(isHindi, "निष्क्रिय", "INACTIVE")
                            },
                            tone = if (school.active) StatusTone.SUCCESS else StatusTone.WARNING,
                            isHindi = isHindi
                        )
                        if (isCurrent) {
                            DesignStatusChip(
                                label = p10Label(isHindi, "चयनित", "CURRENT"),
                                tone = StatusTone.INFO,
                                isHindi = isHindi
                            )
                        }
                    }
                    if (school.address.isNotBlank()) {
                        Text(
                            text = school.address,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    val contact = listOfNotNull(
                        school.mobile.takeIf { it.isNotBlank() }?.let { suiteUiFmt(isHindi, "मो.: {0}", "Mob: {0}", it) },
                        school.email.takeIf { it.isNotBlank() }
                    ).joinToString("  •  ")
                    if (contact.isNotBlank()) {
                        Text(
                            text = contact,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = suiteUiFmt(isHindi, "{0} कक्षाएँ  •  {1} छात्र", "{0} class(es)  •  {1} student(s)", classCount, studentCount) +
                            if (isCurrent) p10Label(isHindi, "  •  वर्तमान में चयनित", "  •  Currently Selected") else "",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isCurrent) colors.primaryAccent else MaterialTheme.colorScheme.secondary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            HorizontalDivider(color = colors.solidBorder)

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                verticalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                if (canEdit) {
                    GlassButton(
                        text = p10Label(isHindi, "कक्षाएँ", "Classes"),
                        onClick = onManageClasses,
                        variant = GlassButtonVariant.Secondary,
                        leadingIcon = Icons.Default.Class,
                        modifier = Modifier.testTag("manage_classes_${school.id}")
                    )
                }
                if (school.active && !isCurrent) {
                    GlassButton(
                        text = p10Label(isHindi, "बदलें", "Switch"),
                        onClick = onSelect,
                        variant = GlassButtonVariant.Secondary,
                        leadingIcon = Icons.Default.CheckCircle,
                        modifier = Modifier.testTag("use_school_${school.id}")
                    )
                }
                if (canEdit) {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(48.dp)
                            .testTag("edit_school_${school.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = p10Label(isHindi, "स्कूल संपादित करें", "Edit school"),
                            tint = colors.primaryAccent
                        )
                    }
                    IconButton(
                        onClick = onToggleActive,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(48.dp)
                            .testTag("toggle_school_active_${school.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.PowerSettingsNew,
                            contentDescription = if (school.active) {
                                p10Label(isHindi, "स्कूल निष्क्रिय करें", "Deactivate school")
                            } else {
                                p10Label(isHindi, "स्कूल सक्रिय करें", "Activate school")
                            },
                            tint = if (school.active) AbsentAmber else PassGreen
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(48.dp)
                            .testTag("delete_school_${school.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = p10Label(isHindi, "स्कूल हटाएँ", "Delete school"),
                            tint = if (studentCount == 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline
                        )
                    }
                }
            }
        }
    }
}

private enum class SchoolTemplateChoice {
    DEFAULT,
    K12,
    ACADEMY,
    COACHING,
    COPY
}

@Composable
internal fun SchoolFormDialog(
    existing: SchoolEntity?,
    existingSchools: List<SchoolEntity>,
    onSaveNew: (String, String, String, String, String, Boolean, SchoolTemplateSource, (Boolean, String?) -> Unit) -> Unit,
    onSaveEdit: (SchoolEntity, (Boolean, String?) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    isHindi: Boolean = false
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var name by remember { mutableStateOf(existing?.name ?: "") }
    var address by remember { mutableStateOf(existing?.address ?: "") }
    var mobile by remember { mutableStateOf(existing?.mobile ?: "") }
    var email by remember { mutableStateOf(existing?.email ?: "") }
    var logoBase64 by remember { mutableStateOf(existing?.logoBase64 ?: "") }
    var active by remember { mutableStateOf(existing?.active ?: true) }
    var templateChoice by remember { mutableStateOf(SchoolTemplateChoice.DEFAULT) }
    var copySourceSchoolId by remember {
        mutableLongStateOf(existingSchools.firstOrNull()?.id ?: 0L)
    }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val logoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val encoded = withContext(Dispatchers.IO) {
                    ImageUtils.encodeUriToBase64Under200Kb(context, uri)
                }
                if (encoded != null) {
                    logoBase64 = encoded
                    errorMessage = null
                } else {
                    errorMessage = p10Label(isHindi, "चयनित लोगो इमेज प्रोसेस नहीं हो सकी।", "Could not process selected logo image.")
                }
            }
        }
    }

    val logoKb = remember(logoBase64) {
        val bytes = ImageUtils.estimateDecodedBytes(logoBase64)
        if (bytes > 0) ((bytes + 1023) / 1024) else 0
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = if (existing == null) p10Label(isHindi, "स्कूल जोड़ें", "Add School") else p10Label(isHindi, "स्कूल संपादित करें", "Edit School"),
        confirmLabel = p10Label(isHindi, "सेव करें", "Save"),
        onConfirm = {
            if (name.isBlank()) {
                errorMessage = p10Label(isHindi, "स्कूल का नाम आवश्यक है।", "School name is required.")
                return@GlassDialog
            }
            if (existing == null) {
                val templateSource = when (templateChoice) {
                    SchoolTemplateChoice.K12 -> SchoolTemplateSource.K12Template
                    SchoolTemplateChoice.ACADEMY -> SchoolTemplateSource.AcademyTemplate
                    SchoolTemplateChoice.COACHING -> SchoolTemplateSource.CoachingTemplate
                    SchoolTemplateChoice.COPY -> if (copySourceSchoolId > 0L) {
                        SchoolTemplateSource.CopyFromSchool(copySourceSchoolId)
                    } else {
                        SchoolTemplateSource.DefaultTemplate
                    }
                    SchoolTemplateChoice.DEFAULT -> SchoolTemplateSource.DefaultTemplate
                }
                onSaveNew(name, address, mobile, email, logoBase64, active, templateSource) { ok, err ->
                    if (ok) onDismiss() else errorMessage = err
                }
            } else {
                onSaveEdit(
                    existing.copy(
                        name = name,
                        address = address,
                        mobile = mobile,
                        email = email,
                        logoBase64 = logoBase64,
                        active = active
                    )
                ) { ok, err ->
                    if (ok) onDismiss() else errorMessage = err
                }
            }
        },
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
        onDismiss = onDismiss,
        confirmTestTag = "save_school_button"
    ) {
        val colors = AppTheme.colors
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SchoolLogoAvatar(
                logoBase64 = logoBase64,
                schoolName = name.ifBlank { "SC" },
                size = 64.dp
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                GlassButton(
                    text = if (logoBase64.isEmpty()) p10Label(isHindi, "लोगो अपलोड (<200 KB)", "Upload Logo (<200 KB)") else p10Label(isHindi, "लोगो बदलें", "Change Logo"),
                    onClick = {
                        logoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    variant = GlassButtonVariant.Secondary,
                    leadingIcon = Icons.Default.PhotoLibrary,
                    modifier = Modifier.testTag("school_pick_logo_button")
                )
                if (logoBase64.isNotEmpty()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = suiteUiFmt(isHindi, "तैयार (~{0} KB)", "Ready (~{0} KB)", logoKb),
                            style = MaterialTheme.typography.labelSmall,
                            color = PassGreen,
                            fontWeight = FontWeight.SemiBold
                        )
                        GlassButton(
                            text = p10Label(isHindi, "हटाएँ", "Remove"),
                            onClick = { logoBase64 = "" },
                            variant = GlassButtonVariant.Text,
                            isDestructive = true
                        )
                    }
                }
            }
        }

        GlassTextField(
            value = name,
            onValueChange = { name = it },
            label = p10Label(isHindi, "स्कूल का नाम*", "School Name*"),
            placeholder = p10Label(isHindi, "उदा. आपके स्कूल का नाम", "e.g. Your School Name"),
            singleLine = true,
            modifier = Modifier.testTag("school_name_input")
        )

        GlassTextField(
            value = address,
            onValueChange = { address = it },
            label = p10Label(isHindi, "स्कूल का पता", "School Address"),
            singleLine = false,
            maxLines = 2
        )

        GlassTextField(
            value = mobile,
            onValueChange = { mobile = it },
            label = p10Label(isHindi, "मोबाइल", "Mobile"),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
        )

        GlassTextField(
            value = email,
            onValueChange = { email = it },
            label = p10Label(isHindi, "ई-मेल", "E-mail"),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(p10Label(isHindi, "सक्रिय स्कूल", "Active School"), style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                Text(
                    text = p10Label(isHindi, "शीर्ष स्कूल स्विचर में दिखाया जाता है", "Shown in the top school switcher"),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            Switch(checked = active, onCheckedChange = { active = it })
        }

        if (existing == null) {
            HorizontalDivider(color = colors.solidBorder)
            Text(
                text = p10Label(isHindi, "प्रारंभिक कक्षाएँ व विषय", "Initial Classes & Subjects"),
                style = MaterialTheme.typography.titleSmall,
                color = colors.primaryAccent
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { templateChoice = SchoolTemplateChoice.DEFAULT }
                    .testTag("school_template_default_option"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(
                    selected = templateChoice == SchoolTemplateChoice.DEFAULT,
                    onClick = { templateChoice = SchoolTemplateChoice.DEFAULT }
                )
                Column {
                    Text(
                        p10Label(isHindi, "अंतर्निहित डिफ़ॉल्ट टेम्पलेट", "Built-in Default Template"),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    Text(
                        p10Label(isHindi, "नर्सरी–UKG (7), 1st–5th (6), 6th–8th (8 विषय)", "Nursery–UKG (7), 1st–5th (6), 6th–8th (8 subjects)"),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { templateChoice = SchoolTemplateChoice.K12 }
                    .testTag("school_template_k12_option"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(
                    selected = templateChoice == SchoolTemplateChoice.K12,
                    onClick = { templateChoice = SchoolTemplateChoice.K12 }
                )
                Column {
                    Text(
                        p10Label(isHindi, "K–12 पूर्ण टेम्पलेट (नर्सरी–12वीं)", "K–12 Full Template (Nursery–12th)"),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    Text(
                        p10Label(isHindi, "9th–10th (6) और 11th–12th (6 विषय) जोड़ता है", "Adds 9th–10th (6) & 11th–12th (6 subjects)"),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { templateChoice = SchoolTemplateChoice.ACADEMY }
                    .testTag("school_template_academy_option"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(
                    selected = templateChoice == SchoolTemplateChoice.ACADEMY,
                    onClick = { templateChoice = SchoolTemplateChoice.ACADEMY }
                )
                Column {
                    Text(
                        p10Label(isHindi, "शैक्षणिक संस्थान", "Academic Institute"),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    Text(
                        p10Label(isHindi, "जूनियर/सीनियर विंग और प्रैक्टिकल लैब बनाता है", "Seeds Junior/Senior Wings & Practical Labs"),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { templateChoice = SchoolTemplateChoice.COACHING }
                    .testTag("school_template_coaching_option"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(
                    selected = templateChoice == SchoolTemplateChoice.COACHING,
                    onClick = { templateChoice = SchoolTemplateChoice.COACHING }
                )
                Column {
                    Text(
                        p10Label(isHindi, "कोचिंग व टेस्ट सीरीज़ बैच", "Coaching & Test Series Batches"),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    Text(
                        p10Label(isHindi, "फ़ाउंडेशन 8-10, JEE/NEET और प्रतियोगी बैच ट्रैक बनाता है", "Seeds Foundation 8-10, JEE/NEET & Competitive batch tracks"),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }
            }

            if (existingSchools.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { templateChoice = SchoolTemplateChoice.COPY }
                        .testTag("school_template_copy_option"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = templateChoice == SchoolTemplateChoice.COPY,
                        onClick = { templateChoice = SchoolTemplateChoice.COPY }
                    )
                    Column {
                        Text(
                            p10Label(isHindi, "मौजूदा स्कूल से कॉपी करें", "Copy from Existing School"),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        Text(
                            p10Label(isHindi, "कक्षा सूची, समूह और विषय कॉपी करता है", "Copies class list, class groups, and subject lists"),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                    }
                }

                if (templateChoice == SchoolTemplateChoice.COPY) {
                    val selectedSourceName = existingSchools
                        .firstOrNull { it.id == copySourceSchoolId }?.name
                        ?: existingSchools.first().name
                    CompactDropdownSelector(
                        label = p10Label(isHindi, "यहाँ से संरचना कॉपी करें", "Copy Structure From"),
                        selectedValue = selectedSourceName,
                        options = existingSchools.map { it.name },
                        onSelect = { chosen ->
                            existingSchools.firstOrNull { it.name == chosen }?.let {
                                copySourceSchoolId = it.id
                            }
                        }
                    )
                }
            }
        }

        errorMessage?.let { msg ->
            Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                color = colors.negativeAmount,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
internal fun SchoolClassesManagerDialog(
    school: SchoolEntity,
    uiState: SchoolUiState,
    viewModel: SchoolViewModel,
    onDismiss: () -> Unit
) {
    val isHindi = uiState.phase10HindiLabels
    val classes = uiState.classesForSchool(school.id)
    val groups = uiState.classGroupsForSchool(school.id)
    val groupById = remember(groups) { groups.associateBy { it.id } }
    val schoolDocId = uiState.schoolDocIdByLongId[school.id] ?: uiState.activeSchoolDocId
    val schoolRec = uiState.schoolRecordsByDocId[schoolDocId]
    val aliasSet = uiState.aliasSetForSchool(schoolDocId)
    val propagationState by viewModel.propagationState.collectAsStateWithLifecycle()

    var showAddClassDialog by remember { mutableStateOf(false) }
    var editingClass by remember { mutableStateOf<SchoolClassEntity?>(null) }
    var deletingClass by remember { mutableStateOf<SchoolClassEntity?>(null) }
    var showSectionRenameDialog by remember { mutableStateOf(false) }
    var activePropagationAlias by remember { mutableStateOf<RenameAliasRecord?>(null) }
    var showAddGroupDialog by remember { mutableStateOf(false) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = suiteUiFmt(isHindi, "{0} — कक्षाएँ", "{0} — Classes", school.name),
        subtitle = suiteUiFmt(isHindi, "{0} कक्षाएँ  •  {1} कक्षा समूह", "{0} class(es)  •  {1} class group(s)", classes.size, groups.size),
        confirmLabel = p10Label(isHindi, "पूर्ण", "Done"),
        onConfirm = onDismiss,
        dismissLabel = null,
        onDismiss = null
    ) {
        val colors = AppTheme.colors
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GlassButton(
                text = p10Label(isHindi, "कक्षा जोड़ें", "Add Class"),
                onClick = { showAddClassDialog = true },
                enabled = groups.isNotEmpty(),
                variant = GlassButtonVariant.Secondary,
                leadingIcon = Icons.Default.Add,
                modifier = Modifier.testTag("add_class_button")
            )
            GlassButton(
                text = p10Label(isHindi, "समूह जोड़ें", "Add Group"),
                onClick = { showAddGroupDialog = true },
                variant = GlassButtonVariant.Secondary,
                leadingIcon = Icons.Default.Add,
                modifier = Modifier.testTag("add_class_group_button")
            )
        }

        if (uiState.isAdmin && classes.isNotEmpty()) {
            GlassButton(
                text = p10Label(isHindi, "उपनाम के साथ सेक्शन बदलें", "Rename Section with Alias"),
                onClick = { showSectionRenameDialog = true },
                variant = GlassButtonVariant.Secondary,
                leadingIcon = Icons.Default.Edit,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("rename_section_alias_button")
            )
        }

        if (classes.isEmpty()) {
            Text(
                text = p10Label(
                    isHindi,
                    "अभी कोई कक्षा नहीं है। नर्सरी, 1, 9 या 10 जैसी कक्षाएँ बनाने के लिए 'कक्षा जोड़ें' दबाएँ।",
                    "No classes yet. Tap 'Add Class' to create classes such as Nursery, 1st, 9th, or 10th."
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        } else {
            classes.forEachIndexed { idx, sc ->
                val grpName = groupById[sc.classGroupId]?.shortLabel ?: p10Label(isHindi, "असाइन नहीं", "Unassigned")
                val stCount = uiState.studentCountForClass(sc)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = sc.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = suiteUiFmt(isHindi, "{0}  •  {1} छात्र", "{0}  •  {1} student(s)", grpName, stCount),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                    }
                    IconButton(
                        onClick = { viewModel.moveSchoolClass(school.id, sc.id, moveUp = true) },
                        enabled = idx > 0,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(48.dp)
                    ) {
                        Icon(Icons.Default.ArrowUpward, contentDescription = p10Label(isHindi, "कक्षा ऊपर ले जाएँ", "Move class up"), modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = { viewModel.moveSchoolClass(school.id, sc.id, moveUp = false) },
                        enabled = idx < classes.lastIndex,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(48.dp)
                    ) {
                        Icon(Icons.Default.ArrowDownward, contentDescription = p10Label(isHindi, "कक्षा नीचे ले जाएँ", "Move class down"), modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = { editingClass = sc },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(48.dp)
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = p10Label(isHindi, "कक्षा संपादित करें", "Edit class"), modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = { deletingClass = sc },
                        enabled = uiState.isAdmin,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(48.dp)
                    ) {
                        Icon(
                            Icons.Default.DeleteOutline,
                            contentDescription = p10Label(isHindi, "कक्षा हटाएँ", "Delete class"),
                            tint = if (stCount == 0 && uiState.isAdmin) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                if (idx < classes.lastIndex) {
                    HorizontalDivider(color = colors.solidBorder)
                }
            }
        }

        val savedAliases = schoolRec?.renameAliases.orEmpty()
        if (uiState.isAdmin && savedAliases.isNotEmpty()) {
            HorizontalDivider(color = colors.solidBorder)
            Text(
                text = suiteUiFmt(isHindi, "सहेजे गए नाम उपनाम ({0})", "Saved Name Aliases ({0})", savedAliases.size),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = colors.primaryAccent
            )
            savedAliases.takeLast(6).reversed().forEach { al ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${al.targetType.label}: ${al.oldName} → ${al.newName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    GlassButton(
                        text = p10Label(isHindi, "सिंक", "Sync"),
                        onClick = {
                            viewModel.clearPropagationState()
                            activePropagationAlias = al
                        },
                        variant = GlassButtonVariant.Text
                    )
                }
            }
        }
    }

    if (showAddClassDialog || editingClass != null) {
        ClassFormDialog(
            existing = editingClass,
            groups = groups,
            existingClassNames = classes.map { it.name },
            aliasSet = aliasSet,
            isAdmin = uiState.isAdmin,
            isHindi = isHindi,
            onSave = { className, groupId, onResult ->
                val target = editingClass
                if (target == null) {
                    viewModel.addSchoolClass(school.id, groupId, className, onResult)
                } else if (!className.trim().equals(target.name.trim(), ignoreCase = true)) {
                    viewModel.renameClassWithAlias(target, className, groupId) { ok, err, savedAlias ->
                        onResult(ok, err)
                        if (ok && savedAlias != null) {
                            viewModel.clearPropagationState()
                            activePropagationAlias = savedAlias
                        }
                    }
                } else {
                    viewModel.updateSchoolClass(target, className, groupId, onResult)
                }
            },
            onDismiss = {
                showAddClassDialog = false
                editingClass = null
            }
        )
    }

    deletingClass?.let { sc ->
        val summary = remember(sc, uiState.allStudents, uiState.allMarks, uiState.feeStructures, uiState.classAssignments, uiState.timetableCells) {
            viewModel.previewClassDeletion(sc)
        }
        EntitySafeDeleteDialog(
            summary = summary,
            isAdmin = uiState.isAdmin,
            onConfirmHardDelete = {
                viewModel.confirmDeleteSchoolClass(sc)
                deletingClass = null
            },
            onDismiss = { deletingClass = null }
        )
    }

    if (showSectionRenameDialog) {
        SectionRenamePickerDialog(
            schoolName = school.name,
            classes = classes.map { it.name },
            sectionsProvider = { clsName -> uiState.sectionsForSchoolClass(school.id, clsName) },
            aliasSet = aliasSet,
            isAdmin = uiState.isAdmin,
            onConfirmSectionRename = { clsScope, oldSec, newSec ->
                viewModel.renameSectionWithAlias(
                    schoolId = school.id,
                    className = clsScope,
                    oldSection = oldSec,
                    newSection = newSec
                ) { ok, _, savedAlias ->
                    if (ok) {
                        showSectionRenameDialog = false
                        if (savedAlias != null) {
                            viewModel.clearPropagationState()
                            activePropagationAlias = savedAlias
                        }
                    }
                }
            },
            onDismiss = { showSectionRenameDialog = false }
        )
    }

    activePropagationAlias?.let { alias ->
        val plan = remember(
            alias,
            uiState.allStudents,
            uiState.allMarks,
            uiState.feeStructures,
            uiState.classAssignments,
            uiState.subjectRules,
            uiState.timetableCells,
            uiState.substitutions,
            uiState.studentAttendanceSheets,
            uiState.examSchedules,
            uiState.allTeacherScopes,
            uiState.filter.session
        ) {
            viewModel.buildCurrentSessionPropagationPlan(alias)
        }
        PropagationOfferAndRunDialog(
            alias = alias,
            plan = plan,
            propagationState = propagationState,
            isAdmin = uiState.isAdmin,
            onExportBackupUri = { uri -> viewModel.exportBackupToUri(uri, allSchools = true) },
            onStartPropagation = { viewModel.runCurrentSessionPropagation(plan) },
            onDismiss = {
                viewModel.clearPropagationState()
                activePropagationAlias = null
            }
        )
    }

    if (showAddGroupDialog) {
        AddClassGroupDialog(
            schoolName = school.name,
            isHindi = isHindi,
            onSave = { name, shortLabel, subjects, onResult ->
                viewModel.addClassGroup(school.id, name, shortLabel, subjects, onResult)
            },
            onDismiss = { showAddGroupDialog = false }
        )
    }
}

@Composable
internal fun ClassFormDialog(
    existing: SchoolClassEntity?,
    groups: List<ClassGroupEntity>,
    existingClassNames: List<String> = emptyList(),
    aliasSet: com.example.domain.NameAliasSet = com.example.domain.NameAliasSet.EMPTY,
    isAdmin: Boolean = true,
    onSave: (String, Long, (Boolean, String?) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    isHindi: Boolean = false
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var selectedGroupId by remember {
        mutableLongStateOf(existing?.classGroupId ?: groups.lastOrNull()?.id ?: 0L)
    }
    var error by remember { mutableStateOf<String?>(null) }

    val selectedGroupName = groups.firstOrNull { it.id == selectedGroupId }?.name
        ?: groups.firstOrNull()?.name
        ?: p10Label(isHindi, "समूह चुनें", "Select Group")

    val isRenaming = existing != null && name.trim().isNotBlank() &&
        !name.trim().equals(existing.name.trim(), ignoreCase = true)
    val renameValidation = remember(isRenaming, name, existing?.name, existingClassNames, aliasSet) {
        if (!isRenaming || existing == null) null
        else NameAliasResolver.validateNameOrRename(
            targetType = RenameTargetType.CLASS,
            oldName = existing.name,
            newName = name.trim(),
            existingCurrentNames = existingClassNames,
            aliasSet = aliasSet
        )
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = if (existing == null) p10Label(isHindi, "कक्षा जोड़ें", "Add Class") else p10Label(isHindi, "कक्षा संपादित करें", "Edit Class"),
        confirmLabel = p10Label(isHindi, "सेव करें", "Save"),
        onConfirm = {
            if (name.isBlank()) {
                error = p10Label(isHindi, "कक्षा का नाम आवश्यक है।", "Class name is required.")
                return@GlassDialog
            }
            onSave(name, selectedGroupId) { ok, err ->
                if (ok) onDismiss() else error = err
            }
        },
        confirmEnabled = (!isRenaming || (isAdmin && renameValidation?.isAllowed != false)),
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
        onDismiss = onDismiss,
        confirmTestTag = "save_class_button"
    ) {
        if (isRenaming && !isAdmin) {
            Text(
                text = p10Label(isHindi, "केवल स्वामी ही कक्षाओं का नाम बदल सकते हैं।", "Only the Owner can rename classes."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
        GlassTextField(
            value = name,
            onValueChange = { name = it },
            label = p10Label(isHindi, "कक्षा का नाम (जैसे 9th, 10th, Playgroup)", "Class Name (e.g. 9th, 10th, Playgroup)"),
            singleLine = true,
            modifier = Modifier.testTag("class_name_input")
        )
        CompactDropdownSelector(
            label = p10Label(isHindi, "कक्षा समूह (विषय सूची)", "Class Group (Subject List)"),
            selectedValue = selectedGroupName,
            options = groups.map { it.name },
            onSelect = { chosen ->
                groups.firstOrNull { it.name == chosen }?.let { selectedGroupId = it.id }
            }
        )
        if (renameValidation != null && !renameValidation.isAllowed && renameValidation.blockingReason != null) {
            Text(
                text = renameValidation.blockingReason,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        } else if (renameValidation?.warningMessage != null) {
            Text(
                text = renameValidation.warningMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.tertiary
            )
        } else if (isRenaming) {
            Text(
                text = p10Label(isHindi, "नाम बदलने से एक उपनाम सहेजा जाता है ताकि पुराने अंक, उपस्थिति व शुल्क जुड़े रहें।", "Renaming saves a school alias so past marks, attendance & fee structures stay linked."),
                style = MaterialTheme.typography.bodySmall,
                color = AppTheme.colors.primaryAccent
            )
        }
        error?.let { msg ->
            Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
fun AddClassGroupDialog(
    schoolName: String,
    onSave: (String, String, List<String>, (Boolean, String?) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    isHindi: Boolean = false
) {
    var name by remember { mutableStateOf("") }
    var shortLabel by remember { mutableStateOf("") }
    var subjectsCsv by remember { mutableStateOf("ENGLISH, HINDI, MATHS, SCIENCE, SOCIAL SCIENCE, COMPUTER") }
    var error by remember { mutableStateOf<String?>(null) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = suiteUiFmt(isHindi, "कक्षा समूह जोड़ें ({0})", "Add Class Group ({0})", schoolName),
        confirmLabel = p10Label(isHindi, "समूह जोड़ें", "Add Group"),
        onConfirm = {
            if (name.isBlank()) {
                error = p10Label(isHindi, "समूह का नाम आवश्यक है।", "Group name is required.")
                return@GlassDialog
            }
            val subs = subjectsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            onSave(name, shortLabel, subs) { ok, err ->
                if (ok) onDismiss() else error = err
            }
        },
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
        onDismiss = onDismiss,
        confirmTestTag = "save_group_button"
    ) {
        GlassTextField(
            value = name,
            onValueChange = { name = it },
            label = p10Label(isHindi, "समूह का नाम (जैसे 9th – 10th)", "Group Name (e.g. 9th – 10th)"),
            singleLine = true,
            modifier = Modifier.testTag("group_name_input")
        )
        GlassTextField(
            value = shortLabel,
            onValueChange = { shortLabel = it },
            label = p10Label(isHindi, "संक्षिप्त चिप लेबल (जैसे 9th–10th)", "Short Chip Label (e.g. 9th–10th)"),
            singleLine = true
        )
        GlassTextField(
            value = subjectsCsv,
            onValueChange = { subjectsCsv = it },
            label = p10Label(isHindi, "प्रारंभिक विषय (कॉमा से अलग)", "Initial Subjects (comma-separated)"),
            singleLine = false,
            maxLines = 3
        )
        error?.let { msg ->
            Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
    }
}
