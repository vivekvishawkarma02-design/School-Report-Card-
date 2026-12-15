package com.example.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AssignmentReturn
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.StudentEntity
import com.example.domain.LibraryBookRecord
import com.example.domain.LibraryBorrowerType
import com.example.domain.LibraryCopyStatus
import com.example.domain.LibraryCsvEngine
import com.example.domain.LibraryDateEngine
import com.example.domain.LibraryLoanRecord
import com.example.domain.LibraryMoneyFormat
import com.example.domain.LibraryPolicyEngine
import com.example.domain.LibrarySettingsRecord
import com.example.domain.TeacherProfile
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.StatusChip
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.designsystem.rememberScrollBottomPadding
import com.example.ui.theme.AppTheme
import com.example.util.LibraryPdfExporter
import com.example.util.LibraryPdfReportKind
import com.example.util.PdfExportHelper
import com.example.util.WhatsAppIntentLauncher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LibraryCirculationTab(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel,
    books: List<LibraryBookRecord>,
    loans: List<LibraryLoanRecord>,
    settings: LibrarySettingsRecord,
    canManage: Boolean,
    isHindi: Boolean,
    onReturnLoan: (LibraryLoanRecord) -> Unit,
    onOpenBorrowerHistory: (String, String) -> Unit
) {
    val spacing = AppTheme.spacing
    val colors = AppTheme.colors
    val bottomPadding = rememberScrollBottomPadding()
    val todayIso = remember { LibraryDateEngine.todayIsoIst() }

    var copyQuery by remember { mutableStateOf("") }
    var selectedBookId by remember { mutableStateOf("") }
    var selectedAccession by remember { mutableStateOf("") }

    var borrowerType by remember { mutableStateOf(LibraryBorrowerType.STUDENT) }
    var borrowerQuery by remember { mutableStateOf("") }
    var selectedStudent by remember { mutableStateOf<StudentEntity?>(null) }
    var selectedStaff by remember { mutableStateOf<TeacherProfile?>(null) }
    var loanSearch by remember { mutableStateOf("") }
    var issueError by remember { mutableStateOf<String?>(null) }

    // Available physical copies across non-archived books
    val availableCopies = remember(books, copyQuery) {
        val q = copyQuery.trim().lowercase()
        books.asSequence()
            .filter { !it.archived }
            .flatMap { bk ->
                bk.copies.asSequence()
                    .filter { it.status == LibraryCopyStatus.AVAILABLE && !bk.activeLoanByAccession.containsKey(it.accessionNumber) }
                    .map { copy -> bk to copy }
            }
            .filter { (bk, copy) ->
                q.isEmpty() ||
                    copy.accessionNumber.lowercase().contains(q) ||
                    bk.title.lowercase().contains(q) ||
                    bk.author.lowercase().contains(q)
            }
            .take(30)
            .toList()
    }

    val activeStudents = remember(uiState.allStudents, uiState.activeSchool.id, uiState.filter.session, borrowerQuery) {
        val q = borrowerQuery.trim().lowercase()
        uiState.allStudents
            .filter {
                it.schoolId == uiState.activeSchool.id &&
                    it.session.equals(uiState.filter.session, ignoreCase = true) &&
                    LibraryPolicyEngine.isStudentEligibleToBorrow(it)
            }
            .filter { st ->
                q.isEmpty() ||
                    st.name.lowercase().contains(q) ||
                    st.admNo.lowercase().contains(q) ||
                    "${st.className}-${st.section}".lowercase().contains(q)
            }
            .take(25)
    }

    val activeStaff = remember(uiState.teachers, uiState.activeSchoolDocId, borrowerQuery) {
        val sch = uiState.activeSchoolDocId
        val q = borrowerQuery.trim().lowercase()
        uiState.teachers
            .filter { it.active && (it.schoolIds.isEmpty() || sch in it.schoolIds) }
            .filter { t -> q.isEmpty() || t.name.lowercase().contains(q) }
            .take(25)
    }

    val openLoans = remember(loans, loanSearch) {
        val q = loanSearch.trim().lowercase()
        loans.filter { l ->
            l.isOpen && (
                q.isEmpty() ||
                    l.bookTitle.lowercase().contains(q) ||
                    l.accessionNumber.lowercase().contains(q) ||
                    l.borrowerName.lowercase().contains(q) ||
                    l.borrowerAdmNo.lowercase().contains(q)
                )
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("library_circulation_list"),
        contentPadding = PaddingValues(start = spacing.lg, end = spacing.lg, top = spacing.md, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(spacing.md)
    ) {
        if (canManage) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth().testTag("library_issue_card")) {
                    Column(modifier = Modifier.padding(spacing.md), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        Text(
                            text = if (isHindi) "पुस्तक जारी करें" else "Issue Book",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )

                        GlassTextField(
                            value = copyQuery,
                            onValueChange = { copyQuery = it; issueError = null },
                            label = if (isHindi) "परिग्रहण संख्या या पुस्तक खोजें" else "Search available accession no. or book title",
                            leadingIcon = Icons.Default.Search,
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("library_issue_copy_search")
                        )

                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            availableCopies.take(8).forEach { (bk, cp) ->
                                val isSel = selectedBookId == bk.id && selectedAccession.equals(cp.accessionNumber, ignoreCase = true)
                                GlassChip(
                                    selected = isSel,
                                    label = "${cp.accessionNumber} • ${bk.title.take(18)}",
                                    onClick = {
                                        selectedBookId = bk.id
                                        selectedAccession = cp.accessionNumber
                                        issueError = null
                                    }
                                )
                            }
                        }

                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            LibraryBorrowerType.entries.forEach { bt ->
                                GlassChip(
                                    selected = borrowerType == bt,
                                    label = if (isHindi) bt.labelHi else bt.labelEn,
                                    onClick = {
                                        borrowerType = bt
                                        issueError = null
                                    }
                                )
                            }
                        }

                        GlassTextField(
                            value = borrowerQuery,
                            onValueChange = { borrowerQuery = it; issueError = null },
                            label = if (borrowerType == LibraryBorrowerType.STUDENT) {
                                if (isHindi) "सक्रिय छात्र नाम / प्रवेश संख्या खोजें" else "Search ACTIVE student (LEFT students blocked)"
                            } else {
                                if (isHindi) "स्टाफ नाम खोजें" else "Search active staff member"
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("library_issue_borrower_search")
                        )

                        if (borrowerType == LibraryBorrowerType.STUDENT) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                activeStudents.take(8).forEach { st ->
                                    GlassChip(
                                        selected = selectedStudent?.id == st.id,
                                        label = "${st.name} (${st.className}-${st.section})",
                                        onClick = { selectedStudent = st; issueError = null }
                                    )
                                }
                            }
                        } else {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                activeStaff.take(8).forEach { t ->
                                    GlassChip(
                                        selected = selectedStaff?.id == t.id,
                                        label = t.name,
                                        onClick = { selectedStaff = t; issueError = null }
                                    )
                                }
                            }
                        }

                        val previewDueDate = remember(borrowerType, settings, todayIso) {
                            LibraryPolicyEngine.computeDueDateIso(todayIso, borrowerType, settings)
                        }
                        val todayDisplay = com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(todayIso, isHindi)
                        val dueDisplay = com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(previewDueDate, isHindi)
                        Text(
                            text = if (isHindi) {
                                "जारी तिथि: $todayDisplay • देय वापसी तिथि: $dueDisplay (सीमा: ${LibraryPolicyEngine.maxBooksFor(borrowerType, settings)})"
                            } else {
                                "Issue Date: $todayDisplay • Due Date: $dueDisplay (Limit: ${LibraryPolicyEngine.maxBooksFor(borrowerType, settings)} books)"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )

                        if (issueError != null) {
                            StatusMessageBox(
                                tone = StatusMessageTone.DANGER,
                                title = if (isHindi) "जारी नहीं हो सका" else "Cannot Issue",
                                message = issueError!!
                            )
                        }

                        GlassButton(
                            text = if (isHindi) "पुस्तक जारी करें" else "Issue Book Now",
                            leadingIcon = Icons.Default.AutoStories,
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("library_issue_submit_btn"),
                            onClick = {
                                val targetBook = books.firstOrNull { it.id == selectedBookId }
                                if (targetBook == null || selectedAccession.isBlank()) {
                                    issueError = if (isHindi) "कृपया एक उपलब्ध प्रति चुनें।" else "Please select an available copy."
                                    return@GlassButton
                                }
                                if (borrowerType == LibraryBorrowerType.STUDENT) {
                                    val stu = selectedStudent
                                    if (stu == null) {
                                        issueError = if (isHindi) "कृपया एक सक्रिय छात्र चुनें।" else "Please select an active student."
                                        return@GlassButton
                                    }
                                    viewModel.issueLibraryBookToStudent(targetBook, selectedAccession, stu) { ok, err ->
                                        if (ok) {
                                            selectedAccession = ""
                                            issueError = null
                                        } else {
                                            issueError = err
                                        }
                                    }
                                } else {
                                    val stf = selectedStaff
                                    if (stf == null) {
                                        issueError = if (isHindi) "कृपया एक स्टाफ सदस्य चुनें।" else "Please select a staff member."
                                        return@GlassButton
                                    }
                                    viewModel.issueLibraryBookToStaff(targetBook, selectedAccession, stf) { ok, err ->
                                        if (ok) {
                                            selectedAccession = ""
                                            issueError = null
                                        } else {
                                            issueError = err
                                        }
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }

        item {
            Text(
                text = if (isHindi) "वर्तमान में जारी पुस्तकें (${openLoans.size})" else "Currently Issued (${openLoans.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            GlassTextField(
                value = loanSearch,
                onValueChange = { loanSearch = it },
                label = if (isHindi) "जारी पुस्तक / नाम / परिग्रहण संख्या खोजें" else "Search active loans",
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = spacing.xs)
            )
        }

        if (openLoans.isEmpty()) {
            item {
                EmptyState(
                    title = if (isHindi) "कोई जारी पुस्तक नहीं" else "No Active Loans",
                    message = if (isHindi) "वर्तमान में कोई पुस्तक उधार पर नहीं है।" else "All issued copies have been returned.",
                    icon = Icons.Default.AutoStories
                )
            }
        } else {
            items(openLoans, key = { it.id }) { loan ->
                val overdueDays = LibraryDateEngine.overdueDays(loan.dueDateIso, todayIso)
                GlassCard(modifier = Modifier.fillMaxWidth().testTag("library_loan_card_${loan.id}")) {
                    Column(modifier = Modifier.padding(spacing.md), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(loan.bookTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                val classPart = if (loan.borrowerClassName.isNotBlank()) " (${loan.borrowerClassName}-${loan.borrowerSection})" else ""
                                Text(
                                    text = "${loan.accessionNumber} • ${loan.borrowerName}$classPart",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                                val issuedLabel = com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(loan.issueDateIso, isHindi)
                                val dueLabel = com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(loan.dueDateIso, isHindi)
                                Text(
                                    text = if (isHindi) {
                                        "जारी: $issuedLabel • देय: $dueLabel • नवीनीकरण: ${loan.renewCount}"
                                    } else {
                                        "Issued: $issuedLabel • Due: $dueLabel • Renewals: ${loan.renewCount}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                            }
                            StatusChip(
                                text = if (overdueDays > 0) {
                                    if (isHindi) "$overdueDays दिन अतिदेय" else "${overdueDays}d overdue"
                                } else {
                                    val dueShort = com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(loan.dueDateIso, isHindi)
                                    if (isHindi) "देय $dueShort" else "Due $dueShort"
                                },
                                tone = if (overdueDays > 0) StatusMessageTone.DANGER else StatusMessageTone.INFO
                            )
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (canManage) {
                                GlassButton(
                                    text = if (isHindi) "वापसी" else "Return",
                                    leadingIcon = Icons.Default.AssignmentReturn,
                                    onClick = { onReturnLoan(loan) },
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("library_return_btn_${loan.id}")
                                )
                                GlassButton(
                                    text = if (isHindi) "नवीनीकरण" else "Renew",
                                    leadingIcon = Icons.Default.Autorenew,
                                    variant = GlassButtonVariant.Secondary,
                                    onClick = { viewModel.renewLibraryLoan(loan) },
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("library_renew_btn_${loan.id}")
                                )
                            }
                            GlassButton(
                                text = if (isHindi) "उधारकर्ता इतिहास" else "Borrower",
                                leadingIcon = Icons.Default.History,
                                variant = GlassButtonVariant.Text,
                                onClick = { onOpenBorrowerHistory(loan.borrowerId, loan.borrowerName) },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LibraryOverdueTab(
    uiState: SchoolUiState,
    books: List<LibraryBookRecord>,
    loans: List<LibraryLoanRecord>,
    settings: LibrarySettingsRecord,
    teacherAllowedClasses: Set<String>?,
    canManage: Boolean,
    isHindi: Boolean,
    onRenewLoan: (LibraryLoanRecord) -> Unit,
    onReturnLoan: (LibraryLoanRecord) -> Unit
) {
    val context = LocalContext.current
    val spacing = AppTheme.spacing
    val colors = AppTheme.colors
    val bottomPadding = rememberScrollBottomPadding()
    val todayIso = remember { LibraryDateEngine.todayIsoIst() }

    var search by remember { mutableStateOf("") }
    var selectedClass by remember { mutableStateOf("") }
    var borrowerTypeFilter by remember { mutableStateOf<LibraryBorrowerType?>(null) }

    val booksById = remember(books) { books.associateBy { it.id } }
    val allClassesInOverdue = remember(loans, teacherAllowedClasses) {
        val raw = loans.filter { it.isOpen && it.borrowerClassName.isNotBlank() }
            .map { it.borrowerClassName.trim() }
            .distinct()
            .sorted()
        if (teacherAllowedClasses != null) {
            raw.filter { cls -> teacherAllowedClasses.any { it.equals(cls, ignoreCase = true) } }
        } else raw
    }

    val overdueItems = remember(loans, booksById, settings, todayIso, selectedClass, borrowerTypeFilter, search, teacherAllowedClasses) {
        LibraryPolicyEngine.computeOverdueList(
            loans = loans,
            booksById = booksById,
            settings = settings,
            todayIso = todayIso,
            classFilter = selectedClass,
            borrowerTypeFilter = borrowerTypeFilter,
            searchQuery = search,
            teacherAllowedClasses = teacherAllowedClasses
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("library_overdue_list"),
        contentPadding = PaddingValues(start = spacing.lg, end = spacing.lg, top = spacing.md, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(spacing.sm)
    ) {
        if (teacherAllowedClasses != null) {
            item {
                StatusMessageBox(
                    tone = StatusMessageTone.INFO,
                    title = if (isHindi) "केवल आपकी कक्षाओं के अतिदेय" else "Scoped to Your Assigned Classes",
                    message = if (teacherAllowedClasses.isEmpty()) {
                        if (isHindi) "आपको कोई कक्षा आवंटित नहीं है।" else "No classes assigned in Timetable / Workload."
                    } else {
                        teacherAllowedClasses.sorted().joinToString(", ")
                    }
                )
            }
        }

        item {
            GlassTextField(
                value = search,
                onValueChange = { search = it },
                label = if (isHindi) "नाम, पुस्तक या परिग्रहण संख्या से खोजें" else "Search overdue borrower, book, or accession",
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                GlassChip(
                    selected = borrowerTypeFilter == null && selectedClass.isEmpty(),
                    label = if (isHindi) "सभी" else "All",
                    onClick = { borrowerTypeFilter = null; selectedClass = "" }
                )
                if (teacherAllowedClasses == null) {
                    GlassChip(
                        selected = borrowerTypeFilter == LibraryBorrowerType.STUDENT,
                        label = if (isHindi) "छात्र" else "Students",
                        onClick = { borrowerTypeFilter = LibraryBorrowerType.STUDENT }
                    )
                    GlassChip(
                        selected = borrowerTypeFilter == LibraryBorrowerType.STAFF,
                        label = if (isHindi) "स्टाफ" else "Staff",
                        onClick = { borrowerTypeFilter = LibraryBorrowerType.STAFF }
                    )
                }
                allClassesInOverdue.forEach { cls ->
                    GlassChip(
                        selected = selectedClass.equals(cls, ignoreCase = true),
                        label = cls,
                        onClick = { selectedClass = if (selectedClass.equals(cls, ignoreCase = true)) "" else cls }
                    )
                }
            }
        }

        if (overdueItems.isEmpty()) {
            item {
                EmptyState(
                    title = if (isHindi) "कोई अतिदेय पुस्तक नहीं" else "No Overdue Books",
                    message = if (isHindi) "सभी पुस्तकें समय पर हैं।" else "Great — no overdue library books for this filter.",
                    icon = Icons.Default.AutoStories
                )
            }
        } else {
            items(overdueItems, key = { it.loan.id }) { item ->
                val loan = item.loan
                GlassCard(modifier = Modifier.fillMaxWidth().testTag("library_overdue_card_${loan.id}")) {
                    Column(modifier = Modifier.padding(spacing.md), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(loan.borrowerName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                val clsLabel = if (loan.borrowerClassName.isNotBlank()) " • ${loan.borrowerClassName}-${loan.borrowerSection}" else ""
                                Text(
                                    text = "${loan.bookTitle} [${loan.accessionNumber}]$clsLabel",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                                Text(
                                    text = "${if (isHindi) "देय तिथि:" else "Due:"} ${com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(loan.dueDateIso, isHindi)}" +
                                        if (item.estimatedFinePaise > 0L) " • ${if (isHindi) "अनुमानित जुर्माना:" else "Est. Fine:"} ${LibraryMoneyFormat.formatPaise(item.estimatedFinePaise)}" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            StatusChip(
                                text = if (isHindi) "${item.overdueDays} दिन विलंब" else "${item.overdueDays}d late",
                                tone = StatusMessageTone.DANGER
                            )
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            GlassButton(
                                text = if (isHindi) "रिमाइंडर शेयर करें" else "Share Reminder",
                                leadingIcon = Icons.Default.Share,
                                onClick = {
                                    val msg = LibraryPolicyEngine.buildOverdueReminderText(
                                        schoolName = uiState.activeSchool.name,
                                        item = item,
                                        isHindi = isHindi
                                    )
                                    WhatsAppIntentLauncher.shareViaOtherApps(
                                        context = context,
                                        text = msg,
                                        chooserTitle = if (isHindi) "पुस्तकालय रिमाइंडर भेजें" else "Send Library Reminder"
                                    )
                                },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("library_share_reminder_${loan.id}")
                            )
                            if (canManage) {
                                GlassButton(
                                    text = if (isHindi) "वापसी" else "Return",
                                    variant = GlassButtonVariant.Secondary,
                                    onClick = { onReturnLoan(loan) },
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                )
                                GlassButton(
                                    text = if (isHindi) "नवीनीकरण" else "Renew",
                                    variant = GlassButtonVariant.Text,
                                    onClick = { onRenewLoan(loan) },
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LibraryReportsTab(
    uiState: SchoolUiState,
    books: List<LibraryBookRecord>,
    loans: List<LibraryLoanRecord>,
    settings: LibrarySettingsRecord,
    isHindi: Boolean
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val spacing = AppTheme.spacing
    val colors = AppTheme.colors
    val bottomPadding = rememberScrollBottomPadding()
    val todayIso = remember { LibraryDateEngine.todayIsoIst() }

    var selectedReport by remember { mutableStateOf(LibraryPdfReportKind.MOST_BORROWED) }
    var pendingCsvText by remember { mutableStateOf("") }

    val snapshot = remember(books, loans, settings, todayIso) {
        LibraryPolicyEngine.computeReports(books, loans, settings, todayIso)
    }

    val saveCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri: Uri? ->
        if (uri != null && pendingCsvText.isNotBlank()) {
            PdfExportHelper.writeTextToUri(context, "\uFEFF$pendingCsvText", uri)
        }
    }

    val runPdf: (Boolean) -> Unit = { printInstead ->
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                LibraryPdfExporter.generateReportPdf(
                    context = context,
                    school = uiState.activeSchool,
                    kind = selectedReport,
                    books = books,
                    snapshot = snapshot,
                    todayIso = todayIso
                )
            }
            res.onSuccess { file ->
                if (printInstead) {
                    PdfExportHelper.printPdfFile(context, file, "Library ${selectedReport.titleEn}", isLandscape = false)
                } else {
                    PdfExportHelper.shareFile(context, file, "application/pdf", selectedReport.titleEn)
                }
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("library_reports_list"),
        contentPadding = PaddingValues(start = spacing.lg, end = spacing.lg, top = spacing.md, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(spacing.md)
    ) {
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LibraryPdfReportKind.entries.forEach { kind ->
                    GlassChip(
                        selected = selectedReport == kind,
                        label = if (isHindi) kind.titleHi else kind.titleEn,
                        onClick = { selectedReport = kind }
                    )
                }
            }
        }

        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                GlassButton(
                    text = if (isHindi) "A4 PDF शेयर करें" else "Share A4 PDF",
                    leadingIcon = Icons.Default.PictureAsPdf,
                    onClick = { runPdf(false) },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("library_report_pdf_btn")
                )
                GlassButton(
                    text = if (isHindi) "प्रिंट PDF" else "Print PDF",
                    leadingIcon = Icons.Default.Print,
                    variant = GlassButtonVariant.Secondary,
                    onClick = { runPdf(true) },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                )
                GlassButton(
                    text = if (isHindi) "CSV सेव करें" else "Export CSV",
                    leadingIcon = Icons.Default.FileDownload,
                    variant = GlassButtonVariant.Secondary,
                    onClick = {
                        pendingCsvText = when (selectedReport) {
                            LibraryPdfReportKind.OVERDUE -> LibraryCsvEngine.exportOverdueCsv(snapshot.overdue)
                            LibraryPdfReportKind.LOST_OR_DAMAGED -> LibraryCsvEngine.exportLoansCsv(snapshot.lostOrDamagedLoans)
                            else -> LibraryCsvEngine.exportBooksCsv(books)
                        }
                        saveCsvLauncher.launch("library_${selectedReport.wire}_$todayIso.csv")
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("library_report_csv_btn")
                )
            }
        }

        when (selectedReport) {
            LibraryPdfReportKind.MOST_BORROWED -> {
                items(snapshot.mostBorrowed, key = { "mb_${it.book.id}" }) { row ->
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(spacing.md),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(row.book.title, fontWeight = FontWeight.Bold)
                                Text(row.book.author, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                            }
                            StatusChip(text = if (isHindi) "${row.issueCount} निर्गम" else "${row.issueCount} issues", tone = StatusMessageTone.INFO)
                        }
                    }
                }
            }
            LibraryPdfReportKind.NEVER_BORROWED -> {
                items(snapshot.neverBorrowed, key = { "nb_${it.book.id}" }) { row ->
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(spacing.md),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(row.book.title, fontWeight = FontWeight.Bold)
                                Text(row.book.author, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                            }
                            StatusChip(text = if (isHindi) "${row.book.totalCopiesCount} प्रतियाँ" else "${row.book.totalCopiesCount} copies", tone = StatusMessageTone.NEUTRAL)
                        }
                    }
                }
            }
            LibraryPdfReportKind.OVERDUE -> {
                items(snapshot.overdue, key = { "ov_${it.loan.id}" }) { item ->
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(spacing.md),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${item.loan.bookTitle} [${item.loan.accessionNumber}]", fontWeight = FontWeight.Bold)
                                Text("${item.loan.borrowerName} • ${if (isHindi) "देय" else "Due"} ${com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(item.loan.dueDateIso, isHindi)}", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                            }
                            StatusChip(text = if (isHindi) "${item.overdueDays} दिन विलंब" else "${item.overdueDays}d late", tone = StatusMessageTone.DANGER)
                        }
                    }
                }
            }
            LibraryPdfReportKind.LOST_OR_DAMAGED -> {
                items(snapshot.lostOrDamagedLoans, key = { "ld_${it.id}" }) { l ->
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(spacing.md),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${l.bookTitle} [${l.accessionNumber}]", fontWeight = FontWeight.Bold)
                                Text("${l.borrowerName} • ${com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(l.returnDateIso, isHindi)}", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                            }
                            StatusChip(text = if (isHindi) l.status.labelHi else l.status.labelEn, tone = StatusMessageTone.WARNING)
                        }
                    }
                }
            }
            LibraryPdfReportKind.CATALOG -> {
                items(books, key = { "cat_${it.id}" }) { b ->
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(spacing.md),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(b.title, fontWeight = FontWeight.Bold)
                                Text("${b.author} • ${b.shelfLocation.ifBlank { b.category }}", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                            }
                            StatusChip(text = "${b.availableCopiesCount}/${b.totalCopiesCount}", tone = StatusMessageTone.SUCCESS)
                        }
                    }
                }
            }
        }
    }
}
