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
