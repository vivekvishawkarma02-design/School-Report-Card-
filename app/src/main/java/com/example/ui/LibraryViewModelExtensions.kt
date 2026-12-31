package com.example.ui

import androidx.lifecycle.viewModelScope
import com.example.data.StudentEntity
import com.example.domain.ChildSummaryTrigger
import com.example.domain.ConcessionMode
import com.example.domain.ConcessionScope
import com.example.domain.FeeCollectionEngine
import com.example.domain.FeeLineItemType
import com.example.domain.PaymentMode
import com.example.domain.FeeReceiptLineItem
import com.example.domain.FeeReceiptRecord
import com.example.domain.FeeReceiptStatus
import com.example.domain.LibraryAccessionEngine
import com.example.domain.LibraryBookRecord
import com.example.domain.LibraryBorrowerType
import com.example.domain.LibraryCopyRecord
import com.example.domain.LibraryCopyStatus
import com.example.domain.LibraryCsvEngine
import com.example.domain.LibraryCsvImportPreview
import com.example.domain.LibraryDateEngine
import com.example.domain.LibraryFineStatus
import com.example.domain.LibraryLimits
import com.example.domain.LibraryLoanRecord
import com.example.domain.LibraryLoanStatus
import com.example.domain.LibraryPolicyEngine
import com.example.domain.LibraryReturnCondition
import com.example.domain.LibrarySettingsRecord
import com.example.domain.TeacherProfile
import com.example.util.friendlyFirestoreErrorMessage
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

/**
 * In-flight accession issue lock per session to prevent accidental double-tap double issues
 * before Firestore's transaction responds.
 */
private val inFlightLibraryIssueKeys = HashSet<String>()

enum class LibraryFineActionMode {
    RECORD_PENDING,
    COLLECT_NOW,
    WAIVE
}

/**
 * On-demand fetch for the Library module: 1 cached fetch per school per screen visit
 * (`books`, `loans`, `settings`), zero persistent background listeners.
 */
fun SchoolViewModel.loadLibraryModuleIfNeeded(forceRefresh: Boolean = false) {
    val state = uiState.value
    val orgId = state.activeOrg?.id.orEmpty()
    val schoolDocId = state.activeSchoolDocId
    if (orgId.isBlank() || schoolDocId.isBlank()) return
    if (!state.canViewLibrary) return
    if (!forceRefresh && schoolDocId in _libraryLoadedSchools.value) return

    viewModelScope.launch {
        _isLoadingLibrary.value = true
        try {
            val booksDef = async { libraryRepo.fetchBooksForSchool(orgId, schoolDocId) }
            val loansDef = async { libraryRepo.fetchLoansForSchool(orgId, schoolDocId) }
            val settingsDef = async { libraryRepo.getSettings(orgId, schoolDocId) }

            val booksRes = booksDef.await()
            val loansRes = loansDef.await()
            val settingsRes = settingsDef.await()

            var anyFailure: Throwable? = null
            booksRes.onSuccess { books ->
                _libraryBooksBySchool.value = _libraryBooksBySchool.value + (schoolDocId to books)
            }.onFailure { anyFailure = it }

            loansRes.onSuccess { loans ->
                _libraryLoansBySchool.value = _libraryLoansBySchool.value + (schoolDocId to loans)
            }.onFailure { if (anyFailure == null) anyFailure = it }

            settingsRes.onSuccess { cfg ->
                _librarySettingsBySchool.value = _librarySettingsBySchool.value + (schoolDocId to cfg)
            }

            val failure = anyFailure
            if (booksRes.isSuccess && loansRes.isSuccess) {
                _libraryLoadedSchools.value = _libraryLoadedSchools.value + schoolDocId
            } else if (failure != null) {
                emitMessage(friendlyFirestoreErrorMessage(failure, p10Label(state.phase10HindiLabels, "पुस्तकालय रिकॉर्ड लोड नहीं हो सके।", "Could not load library records.")))
            }
        } finally {
            _isLoadingLibrary.value = false
        }
    }
}

/**
 * Lightweight on-demand loader for Student TC / Leaving Clearance banner: ensures loans are loaded
 * if the user has not opened the Library hub in this session.
 */
fun SchoolViewModel.loadLibraryLoansForLeavingCheckIfNeeded(schoolDocId: String = uiState.value.activeSchoolDocId) {
    val state = uiState.value
    val orgId = state.activeOrg?.id.orEmpty()
    if (orgId.isBlank() || schoolDocId.isBlank()) return
    if (!state.canViewLibrary) return
    if (schoolDocId in _libraryLoadedSchools.value) return
    if (_libraryLoansBySchool.value.containsKey(schoolDocId)) return

    viewModelScope.launch {
        libraryRepo.fetchLoansForSchool(orgId, schoolDocId).onSuccess { loans ->
            _libraryLoansBySchool.value = _libraryLoansBySchool.value + (schoolDocId to loans)
        }
    }
}

fun SchoolViewModel.saveLibraryBook(
    book: LibraryBookRecord,
    existsInCloud: Boolean,
    nextAccessionCounterToAdvance: Int? = null,
    onComplete: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    val orgId = state.activeOrg?.id.orEmpty()
    val schoolDocId = book.schoolId.ifBlank { state.activeSchoolDocId }
    if (orgId.isBlank() || schoolDocId.isBlank()) {
        onComplete(false, p10Label(hi, "कृपया पहले एक सक्रिय क्लाउड स्कूल चुनें।", "Please select an active cloud school first."))
        return
    }
    if (!state.canManageLibrary) {
        onComplete(false, p10Label(hi, "पुस्तकालय सूची संपादित करने की अनुमति नहीं है।", "You do not have permission to edit the Library catalog."))
        return
    }
    val existingBooks = _libraryBooksBySchool.value[schoolDocId].orEmpty()
    val existingLoans = _libraryLoansBySchool.value[schoolDocId].orEmpty()
    val otherUsed = LibraryAccessionEngine.collectAllUsedAccessions(
        books = existingBooks.filterNot { existsInCloud && it.id == book.id },
        loans = existingLoans
    )
    // Preserve accession numbers already belonging to this book's historical/existing copies
    val originalBook = existingBooks.firstOrNull { it.id == book.id }
    val ownExistingAccessions = originalBook?.copies.orEmpty()
        .map { LibraryAccessionEngine.normalizeAccession(it.accessionNumber) }
        .toSet()
    val disallowedForThisBook = otherUsed - ownExistingAccessions
    val accError = LibraryAccessionEngine.validateAccessionList(
        accessions = book.copies.map { it.accessionNumber },
        otherBooksUsedAccessions = disallowedForThisBook
    )
    if (accError != null) {
        onComplete(false, accError)
        return
    }
    // Preserve locked/issued copy state on edit so active loans stay intact
    val lockedMap = originalBook?.activeLoanByAccession ?: book.activeLoanByAccession
    val normalizedCopies = book.copies.map { copy ->
        val norm = LibraryAccessionEngine.normalizeAccession(copy.accessionNumber)
        val matchedLockEntry = lockedMap.entries.firstOrNull {
            LibraryAccessionEngine.normalizeAccession(it.key) == norm
        }
        if (matchedLockEntry != null) {
            copy.copy(
                accessionNumber = copy.accessionNumber.trim(),
                status = LibraryCopyStatus.ISSUED,
                currentLoanId = matchedLockEntry.value
            )
        } else {
            copy.copy(accessionNumber = copy.accessionNumber.trim())
        }
    }
    val cleanBook = book.copy(
        schoolId = schoolDocId,
        copies = normalizedCopies,
        activeLoanByAccession = lockedMap,
        hasHistory = (originalBook?.hasHistory ?: book.hasHistory) || (originalBook?.totalIssuesCount ?: 0) > 0,
        totalIssuesCount = originalBook?.totalIssuesCount ?: book.totalIssuesCount
    )
    val actorName = state.currentMember?.name?.takeIf { it.isNotBlank() }

    viewModelScope.launch {
        _isLoadingLibrary.value = true
        try {
            val res = libraryRepo.saveBook(orgId, cleanBook, existsInCloud, actorName)
            res.onSuccess { saved ->
                val cur = _libraryBooksBySchool.value[schoolDocId].orEmpty()
                val updated = if (cur.any { it.id == saved.id }) {
                    cur.map { if (it.id == saved.id) saved else it }
                } else {
                    cur + saved
                }
                val nextBooksMap = _libraryBooksBySchool.value + (schoolDocId to updated.sortedBy { it.title.lowercase() })
                _libraryBooksBySchool.value = nextBooksMap

                // M9: If an edited book's title changed, republish summaries ONLY for students with open loans for this book.
                val titleChanged = existsInCloud && originalBook != null && originalBook.title != saved.title
                if (titleChanged) {
                    val impactedStudentIds = _libraryLoansBySchool.value[schoolDocId].orEmpty()
                        .filter { it.isOpen && it.bookId == saved.id && it.borrowerType == LibraryBorrowerType.STUDENT }
                        .map { it.borrowerId }
                        .distinct()
                    if (impactedStudentIds.isNotEmpty()) {
                        scheduleChildSummarySyncForStudentDocIds(
                            studentDocIds = impactedStudentIds,
                            schoolDocId = schoolDocId,
                            trigger = ChildSummaryTrigger.LIBRARY,
                            stateOverride = uiState.value.copy(libraryBooksBySchool = nextBooksMap)
                        )
                    }
                }

                if (nextAccessionCounterToAdvance != null) {
                    val curSettings = state.librarySettingsForSchool(schoolDocId)
                    if (nextAccessionCounterToAdvance > curSettings.nextAccessionNumber) {
                        val nextCfg = curSettings.copy(nextAccessionNumber = nextAccessionCounterToAdvance)
                        libraryRepo.saveSettings(orgId, nextCfg, actorName).onSuccess { savedCfg ->
                            _librarySettingsBySchool.value = _librarySettingsBySchool.value + (schoolDocId to savedCfg)
                        }
                    }
                }
                emitMessage(if (existsInCloud) p10Label(hi, "पुस्तक अपडेट हो गई।", "Book updated.") else p10Label(hi, "पुस्तक पुस्तकालय में जोड़ी गई।", "Book added to library."))
                onComplete(true, null)
            }.onFailure { err ->
                val msg = friendlyFirestoreErrorMessage(err, p10Label(hi, "पुस्तक सेव नहीं हो सकी।", "Could not save book."))
                emitMessage(msg)
                onComplete(false, msg)
            }
        } finally {
            _isLoadingLibrary.value = false
        }
    }
}

fun SchoolViewModel.toggleArchiveLibraryBook(
    book: LibraryBookRecord,
    archived: Boolean,
    onComplete: (Boolean, String?) -> Unit = { _, _ -> }
) {
    if (archived && book.issuedCopiesCount > 0) {
        val msg = p10Fmt(uiState.value.phase10HindiLabels, "इस पुस्तक को संग्रहीत करने से पहले सभी {0} जारी प्रतियाँ वापस करें।", "Return all {0} issued copy/copies before archiving this book.", book.issuedCopiesCount)
        onComplete(false, msg)
        return
    }
    saveLibraryBook(
        book = book.copy(archived = archived),
        existsInCloud = true,
        onComplete = onComplete
    )
}

fun SchoolViewModel.deleteUnusedLibraryBook(
    book: LibraryBookRecord,
    onComplete: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    val orgId = state.activeOrg?.id.orEmpty()
    if (orgId.isBlank() || !state.canManageLibrary) {
        onComplete(false, p10Label(hi, "अनुमति नहीं है।", "Permission denied."))
        return
    }
    if (book.hasHistory || book.issuedCopiesCount > 0) {
        onComplete(false, p10Label(hi, "जारी इतिहास वाली पुस्तकें हटाई नहीं जा सकतीं; इसके बजाय संग्रहीत करें।", "Books with issue history cannot be deleted; archive instead."))
        return
    }
    viewModelScope.launch {
        _isLoadingLibrary.value = true
        try {
            libraryRepo.deleteBookWithoutHistory(orgId, book).onSuccess {
                val cur = _libraryBooksBySchool.value[book.schoolId].orEmpty()
                _libraryBooksBySchool.value = _libraryBooksBySchool.value + (book.schoolId to cur.filterNot { it.id == book.id })
                emitMessage(p10Label(hi, "पुस्तक हटाई गई।", "Book deleted."))
                onComplete(true, null)
            }.onFailure { err ->
                val msg = friendlyFirestoreErrorMessage(err, p10Label(hi, "पुस्तक हटाई नहीं जा सकी।", "Could not delete book."))
                emitMessage(msg)
                onComplete(false, msg)
            }
        } finally {
            _isLoadingLibrary.value = false
        }
    }
}

fun SchoolViewModel.previewLibraryCatalogCsv(rawCsv: String): LibraryCsvImportPreview {
    val state = uiState.value
    val schoolDocId = state.activeSchoolDocId
    return LibraryCsvEngine.parseCatalogCsv(
        rawCsv = rawCsv,
        schoolId = schoolDocId,
        existingBooks = state.libraryBooksForSchool(schoolDocId),
        existingLoans = state.libraryLoansForSchool(schoolDocId),
        settings = state.librarySettingsForSchool(schoolDocId),
        todayIso = LibraryDateEngine.todayIsoIst()
    )
}

fun SchoolViewModel.commitLibraryCatalogCsv(
    preview: LibraryCsvImportPreview,
    onComplete: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    val orgId = state.activeOrg?.id.orEmpty()
    val schoolDocId = state.activeSchoolDocId
    if (orgId.isBlank() || schoolDocId.isBlank() || !state.canManageLibrary) {
        onComplete(false, p10Label(hi, "केवल अधिकृत पुस्तकालय प्रबंधक ही पुस्तकें आयात कर सकते हैं।", "Only authorised Library Managers can import books."))
        return
    }
    if (!preview.hasValidRows) {
        onComplete(false, p10Label(hi, "आयात करने के लिए कोई नई पंक्ति नहीं है।", "No new rows to import."))
        return
    }
    val existingIds = state.libraryBooksForSchool(schoolDocId).map { it.id }.toSet()
    val (toUpdate, toCreate) = preview.booksToUpsert.partition { it.id in existingIds }
    val actorName = state.currentMember?.name?.takeIf { it.isNotBlank() }

    viewModelScope.launch {
        _isLoadingLibrary.value = true
        try {
            libraryRepo.commitCsvImportBooks(
                orgId = orgId,
                schoolId = schoolDocId,
                booksToCreate = toCreate,
                booksToUpdate = toUpdate,
                actorName = actorName
            ).onSuccess { savedList ->
                val curById = _libraryBooksBySchool.value[schoolDocId].orEmpty()
                    .associateBy { it.id }
                    .toMutableMap()
                savedList.forEach { curById[it.id] = it }
                _libraryBooksBySchool.value = _libraryBooksBySchool.value +
                    (schoolDocId to curById.values.sortedBy { it.title.lowercase() })

                val cfg = state.librarySettingsForSchool(schoolDocId)
                if (preview.nextAccessionNumberAfter > cfg.nextAccessionNumber) {
                    libraryRepo.saveSettings(
                        orgId,
                        cfg.copy(nextAccessionNumber = preview.nextAccessionNumberAfter),
                        actorName
                    ).onSuccess { updatedCfg ->
                        _librarySettingsBySchool.value = _librarySettingsBySchool.value + (schoolDocId to updatedCfg)
                    }
                }
                emitMessage(p10Fmt(hi, "{0} पुस्तक प्रतियाँ आयात की गईं।", "Imported {0} book copy/copies.", preview.addedCopiesCount))
                onComplete(true, null)
            }.onFailure { err ->
                val msg = friendlyFirestoreErrorMessage(err, p10Label(hi, "CSV आयात विफल रहा।", "CSV import failed."))
                emitMessage(msg)
                onComplete(false, msg)
            }
        } finally {
            _isLoadingLibrary.value = false
        }
    }
}

fun SchoolViewModel.issueLibraryBookToStudent(
    book: LibraryBookRecord,
    accessionNumber: String,
    student: StudentEntity,
    onComplete: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val schoolDocId = state.activeSchoolDocId
    val studentDocId = state.studentDocIdFor(student.id).ifBlank { "stu_${student.id}" }
    executeLibraryIssue(
        book = book,
        accessionNumber = accessionNumber,
        borrowerType = LibraryBorrowerType.STUDENT,
        borrowerId = studentDocId,
        borrowerName = student.name,
        studentStatus = student.status,
        borrowerClassName = student.className,
        borrowerSection = student.section,
        borrowerAdmNo = student.admNo,
        borrowerPhone = student.mobile,
        schoolDocId = schoolDocId,
        onComplete = onComplete
    )
}

fun SchoolViewModel.issueLibraryBookToStaff(
    book: LibraryBookRecord,
    accessionNumber: String,
    teacher: TeacherProfile,
    onComplete: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    executeLibraryIssue(
        book = book,
        accessionNumber = accessionNumber,
        borrowerType = LibraryBorrowerType.STAFF,
        borrowerId = teacher.id,
        borrowerName = teacher.name,
        studentStatus = null,
        borrowerClassName = "",
        borrowerSection = "",
        borrowerAdmNo = teacher.subjects.firstOrNull().orEmpty(),
        borrowerPhone = teacher.mobile,
        schoolDocId = state.activeSchoolDocId,
        onComplete = onComplete
    )
}

private fun SchoolViewModel.executeLibraryIssue(
    book: LibraryBookRecord,
    accessionNumber: String,
    borrowerType: LibraryBorrowerType,
    borrowerId: String,
    borrowerName: String,
    studentStatus: String?,
    borrowerClassName: String,
    borrowerSection: String,
    borrowerAdmNo: String,
    borrowerPhone: String,
    schoolDocId: String,
    onComplete: (Boolean, String?) -> Unit
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    val orgId = state.activeOrg?.id.orEmpty()
    if (orgId.isBlank() || schoolDocId.isBlank()) {
        onComplete(false, p10Label(hi, "कृपया पहले एक सक्रिय क्लाउड स्कूल चुनें।", "Please select an active cloud school first."))
        return
    }
    if (!state.canManageLibrary) {
        onComplete(false, p10Label(hi, "पुस्तकें जारी करने की अनुमति नहीं है।", "You do not have permission to issue books."))
        return
    }
    val loans = state.libraryLoansForSchool(schoolDocId)
    val settings = state.librarySettingsForSchool(schoolDocId)
    val check = LibraryPolicyEngine.validateIssue(
        book = book,
        accessionNumber = accessionNumber,
        borrowerType = borrowerType,
        borrowerId = borrowerId,
        studentStatus = studentStatus,
        existingSchoolLoans = loans,
        settings = settings
    )
    if (!check.allowed) {
        onComplete(false, p10Label(hi, check.errorHi, check.errorEn))
        return
    }

    val normAcc = LibraryAccessionEngine.normalizeAccession(accessionNumber)
    val lockKey = "$schoolDocId|$normAcc"
    if (!inFlightLibraryIssueKeys.add(lockKey)) {
        onComplete(false, p10Fmt(hi, "{0} के लिए जारी अनुरोध पहले से प्रगति पर है।", "Issue request for {0} is already in progress.", accessionNumber))
        return
    }

    val todayIso = LibraryDateEngine.todayIsoIst()
    val dueDateIso = LibraryPolicyEngine.computeDueDateIso(todayIso, borrowerType, settings)
    val slotIndex = loans.count {
        it.schoolId == schoolDocId &&
            it.accessionNumber.equals(accessionNumber.trim(), ignoreCase = true) &&
            it.issueDateIso == todayIso
    }
    val loanId = LibraryLoanRecord.makeIdempotentDocId(schoolDocId, accessionNumber, borrowerId, todayIso, slotIndex)
    val draftLoan = LibraryLoanRecord(
        id = loanId,
        schoolId = schoolDocId,
        bookId = book.id,
        bookTitle = book.title,
        bookAuthor = book.author,
        accessionNumber = accessionNumber.trim(),
        borrowerType = borrowerType,
        borrowerId = borrowerId,
        borrowerName = borrowerName.trim(),
        borrowerClassName = borrowerClassName.trim(),
        borrowerSection = borrowerSection.trim(),
        borrowerAdmNo = borrowerAdmNo.trim(),
        issueDateIso = todayIso,
        dueDateIso = dueDateIso,
        renewCount = 0,
        status = LibraryLoanStatus.ISSUED,
        fineDuePaise = 0L,
        finePaidPaise = 0L,
        fineStatus = LibraryFineStatus.NONE
    )
    val actorName = state.currentMember?.name?.takeIf { it.isNotBlank() }

    viewModelScope.launch {
        try {
            val res = libraryRepo.issueBookTransactional(orgId, draftLoan, actorName)
            res.onSuccess { issued ->
                val curBooks = _libraryBooksBySchool.value[schoolDocId].orEmpty()
                val nextBooksMap = _libraryBooksBySchool.value + (
                    schoolDocId to curBooks.map { if (it.id == issued.updatedBook.id) issued.updatedBook else it }
                )
                _libraryBooksBySchool.value = nextBooksMap
                val curLoans = _libraryLoansBySchool.value[schoolDocId].orEmpty()
                    .filterNot { it.id == issued.createdLoan.id }
                val nextLoansMap = _libraryLoansBySchool.value + (
                    schoolDocId to (listOf(issued.createdLoan) + curLoans)
                )
                _libraryLoansBySchool.value = nextLoansMap
                if (issued.createdLoan.borrowerType == LibraryBorrowerType.STUDENT) {
                    scheduleChildSummarySyncForStudentDocId(
                        studentDocId = issued.createdLoan.borrowerId,
                        schoolDocId = schoolDocId,
                        trigger = ChildSummaryTrigger.LIBRARY,
                        stateOverride = uiState.value.copy(
                            libraryBooksBySchool = nextBooksMap,
                            libraryLoansBySchool = nextLoansMap
                        )
                    )
                }
                emitMessage(p10Fmt(hi, "'{0}' [{1}] जारी की गई (वापसी तिथि {2})।", "Issued '{0}' [{1}] (Due {2}).", issued.createdLoan.bookTitle, issued.createdLoan.accessionNumber, dueDateIso))
                onComplete(true, null)
            }.onFailure { err ->
                val msg = friendlyFirestoreErrorMessage(err, p10Label(hi, "पुस्तक जारी नहीं हो सकी।", "Could not issue book."))
                emitMessage(msg)
                onComplete(false, msg)
            }
        } finally {
            inFlightLibraryIssueKeys.remove(lockKey)
        }
    }
}

fun SchoolViewModel.renewLibraryLoan(
    loan: LibraryLoanRecord,
    onComplete: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    val orgId = state.activeOrg?.id.orEmpty()
    val schoolDocId = loan.schoolId.ifBlank { state.activeSchoolDocId }
    if (orgId.isBlank() || schoolDocId.isBlank() || !state.canManageLibrary) {
        onComplete(false, p10Label(hi, "अनुमति नहीं है।", "Permission denied."))
        return
    }
    val settings = state.librarySettingsForSchool(schoolDocId)
    val todayIso = LibraryDateEngine.todayIsoIst()
    val check = LibraryPolicyEngine.validateRenew(loan, todayIso, settings)
    if (!check.allowed) {
        onComplete(false, p10Label(hi, check.errorHi, check.errorEn))
        return
    }
    val newDue = LibraryPolicyEngine.computeRenewedDueDateIso(loan, todayIso, settings)
    val actorName = state.currentMember?.name?.takeIf { it.isNotBlank() }

    viewModelScope.launch {
        libraryRepo.renewLoan(orgId, loan, newDue, actorName).onSuccess { updated ->
            val cur = _libraryLoansBySchool.value[schoolDocId].orEmpty()
            val nextLoansMap = _libraryLoansBySchool.value + (
                schoolDocId to cur.map { if (it.id == updated.id) updated else it }
            )
            _libraryLoansBySchool.value = nextLoansMap
            if (updated.borrowerType == LibraryBorrowerType.STUDENT) {
                scheduleChildSummarySyncForStudentDocId(
                    studentDocId = updated.borrowerId,
                    schoolDocId = schoolDocId,
                    trigger = ChildSummaryTrigger.LIBRARY,
                    stateOverride = uiState.value.copy(libraryLoansBySchool = nextLoansMap)
                )
            }
            emitMessage(p10Fmt(hi, "{0} तक नवीनीकृत।", "Renewed until {0}.", newDue))
            onComplete(true, null)
        }.onFailure { err ->
            val msg = friendlyFirestoreErrorMessage(err, p10Label(hi, "पुस्तक अवधि नवीनीकृत नहीं हो सकी।", "Could not renew loan."))
            emitMessage(msg)
            onComplete(false, msg)
        }
    }
}

fun SchoolViewModel.returnLibraryLoan(
    loan: LibraryLoanRecord,
    condition: LibraryReturnCondition,
    fineAction: LibraryFineActionMode,
    paymentMode: PaymentMode = PaymentMode.CASH,
    fineNote: String = "",
    onComplete: (Boolean, String?, FeeReceiptRecord?) -> Unit = { _, _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    val orgId = state.activeOrg?.id.orEmpty()
    val schoolDocId = loan.schoolId.ifBlank { state.activeSchoolDocId }
    if (orgId.isBlank() || schoolDocId.isBlank() || !state.canManageLibrary) {
        onComplete(false, p10Label(hi, "पुस्तकालय पुस्तकें वापस लेने की अनुमति नहीं है।", "You do not have permission to return library books."), null)
        return
    }

    val books = state.libraryBooksForSchool(schoolDocId)
    val bookPricePaise = books.firstOrNull { it.id == loan.bookId }?.pricePaise ?: 0L
    val settings = state.librarySettingsForSchool(schoolDocId)
    val returnDateIso = LibraryDateEngine.todayIsoIst()
    val breakdown = LibraryPolicyEngine.calculateReturnFine(
        loan = loan,
        bookPricePaise = bookPricePaise,
        returnDateIso = returnDateIso,
        returnCondition = condition,
        settings = settings
    )
    val finePaise = breakdown.finalRoundedPaise

    var finalFineStatus = LibraryFineStatus.NONE
    var finalPaidPaise = 0L
    var receiptToIssue: FeeReceiptRecord? = null

    if (finePaise > 0L) {
        when (fineAction) {
            LibraryFineActionMode.WAIVE -> {
                finalFineStatus = LibraryFineStatus.WAIVED
                finalPaidPaise = 0L
            }
            LibraryFineActionMode.RECORD_PENDING -> {
                finalFineStatus = LibraryFineStatus.PENDING
                finalPaidPaise = 0L
            }
            LibraryFineActionMode.COLLECT_NOW -> {
                if (loan.borrowerType == LibraryBorrowerType.STUDENT) {
                    if (!state.canCollectLibraryFineToCashBook) {
                        // Fallback cleanly to PENDING when caller cannot write feeReceipts
                        finalFineStatus = LibraryFineStatus.PENDING
                        finalPaidPaise = 0L
                    } else {
                        val fineRs = breakdown.finalWholeRupees
                        if (fineRs <= 0) {
                            finalFineStatus = LibraryFineStatus.NONE
                        } else {
                            receiptToIssue = buildLibraryFineFeeReceipt(
                                state = state,
                                schoolDocId = schoolDocId,
                                loan = loan,
                                fineRs = fineRs,
                                condition = condition,
                                paymentMode = paymentMode,
                                receiptDateIso = returnDateIso,
                                note = fineNote
                            )
                            finalFineStatus = LibraryFineStatus.PAID
                            finalPaidPaise = fineRs.toLong() * 100L
                        }
                    }
                } else {
                    // Staff fine collected directly
                    finalFineStatus = LibraryFineStatus.PAID
                    finalPaidPaise = finePaise
                }
            }
        }
    }

    val actorName = state.currentMember?.name?.takeIf { it.isNotBlank() }

    viewModelScope.launch {
        _isLoadingLibrary.value = true
        try {
            val res = libraryRepo.returnBookTransactional(
                orgId = orgId,
                loan = loan,
                returnDateIso = returnDateIso,
                condition = condition,
                fineDuePaise = finePaise,
                fineStatus = finalFineStatus,
                finePaidPaise = finalPaidPaise,
                fineNote = fineNote,
                receiptToIssue = receiptToIssue,
                actorName = actorName
            )
            res.onSuccess { ret ->
                var nextBooksMap = _libraryBooksBySchool.value
                if (ret.updatedBook != null) {
                    val curBooks = _libraryBooksBySchool.value[schoolDocId].orEmpty()
                    nextBooksMap = _libraryBooksBySchool.value + (
                        schoolDocId to curBooks.map { if (it.id == ret.updatedBook.id) ret.updatedBook else it }
                    )
                    _libraryBooksBySchool.value = nextBooksMap
                }
                val curLoans = _libraryLoansBySchool.value[schoolDocId].orEmpty()
                val nextLoansMap = _libraryLoansBySchool.value + (
                    schoolDocId to curLoans.map { if (it.id == ret.updatedLoan.id) ret.updatedLoan else it }
                )
                _libraryLoansBySchool.value = nextLoansMap
                if (ret.updatedLoan.borrowerType == LibraryBorrowerType.STUDENT) {
                    scheduleChildSummarySyncForStudentDocId(
                        studentDocId = ret.updatedLoan.borrowerId,
                        schoolDocId = schoolDocId,
                        trigger = ChildSummaryTrigger.LIBRARY,
                        stateOverride = uiState.value.copy(
                            libraryBooksBySchool = nextBooksMap,
                            libraryLoansBySchool = nextLoansMap
                        )
                    )
                }
                val rec = ret.issuedReceipt
                val condText = when (condition) {
                    LibraryReturnCondition.GOOD -> p10Label(hi, "सही स्थिति", condition.labelEn)
                    LibraryReturnCondition.DAMAGED -> p10Label(hi, "क्षतिग्रस्त", condition.labelEn)
                    LibraryReturnCondition.LOST -> p10Label(hi, "खोई हुई", condition.labelEn)
                }
                val msg = if (rec != null) {
                    p10Fmt(hi, "पुस्तक वापस हुई ({0})। रसीद {1} रोकड़ बही में दर्ज।", "Book returned ({0}). Receipt {1} recorded in CashBook.", condText, rec.receiptNumber)
                } else {
                    p10Fmt(hi, "पुस्तक वापस हुई ({0})।", "Book returned ({0}).", condText)
                }
                emitMessage(msg)
                onComplete(true, null, rec)
            }.onFailure { err ->
                val msg = friendlyFirestoreErrorMessage(err, p10Label(hi, "पुस्तक वापसी पूरी नहीं हो सकी।", "Could not complete book return."))
                emitMessage(msg)
                onComplete(false, msg, null)
            }
        } finally {
            _isLoadingLibrary.value = false
        }
    }
}

fun SchoolViewModel.settlePendingLibraryFine(
    loan: LibraryLoanRecord,
    waive: Boolean,
    paymentMode: PaymentMode = PaymentMode.CASH,
    note: String = "",
    onComplete: (Boolean, String?, FeeReceiptRecord?) -> Unit = { _, _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    val orgId = state.activeOrg?.id.orEmpty()
    val schoolDocId = loan.schoolId.ifBlank { state.activeSchoolDocId }
    if (orgId.isBlank() || schoolDocId.isBlank()) {
        onComplete(false, p10Label(hi, "कृपया एक सक्रिय स्कूल चुनें।", "Please select an active school."), null)
        return
    }
    if (waive && !state.canManageLibrary) {
        onComplete(false, p10Label(hi, "जुर्माना केवल पुस्तकालय प्रबंधक माफ़ कर सकते हैं।", "Only Library Managers can waive fines."), null)
        return
    }
    if (!waive && loan.borrowerType == LibraryBorrowerType.STUDENT && !state.canCollectLibraryFineToCashBook) {
        onComplete(false, p10Label(hi, "छात्र पुस्तकालय जुर्माना केवल संस्था स्वामी या शुल्क क्लर्क रोकड़ बही में जमा कर सकते हैं।", "Only Owner or Fee Clerk (fees edit permission) can collect student library fines into CashBook."), null)
        return
    }
    if (!waive && loan.borrowerType == LibraryBorrowerType.STAFF && !state.canManageLibrary && !state.canCollectLibraryFineToCashBook) {
        onComplete(false, p10Label(hi, "अनुमति नहीं है।", "Permission denied."), null)
        return
    }

    val todayIso = LibraryDateEngine.todayIsoIst()
    val finePaise = loan.fineDuePaise.coerceAtLeast(0L)
    val fineRs = (finePaise / 100L).toInt().coerceAtLeast(1)

    val receiptToIssue = if (!waive && loan.borrowerType == LibraryBorrowerType.STUDENT && finePaise > 0L) {
        buildLibraryFineFeeReceipt(
            state = state,
            schoolDocId = schoolDocId,
            loan = loan,
            fineRs = fineRs,
            condition = LibraryReturnCondition.fromRaw(loan.returnCondition),
            paymentMode = paymentMode,
            receiptDateIso = todayIso,
            note = note
        )
    } else null

    val newStatus = if (waive) LibraryFineStatus.WAIVED else LibraryFineStatus.PAID
    val paidPaise = if (waive) 0L else (receiptToIssue?.amountPaid?.toLong()?.times(100L) ?: finePaise)
    val actorName = state.currentMember?.name?.takeIf { it.isNotBlank() }

    viewModelScope.launch {
        _isLoadingLibrary.value = true
        try {
            libraryRepo.settlePendingFineTransactional(
                orgId = orgId,
                loan = loan,
                newFineStatus = newStatus,
                finePaidPaise = paidPaise,
                fineNote = note,
                receiptToIssue = receiptToIssue,
                actorName = actorName
            ).onSuccess { (updatedLoan, rec) ->
                val cur = _libraryLoansBySchool.value[schoolDocId].orEmpty()
                val nextLoansMap = _libraryLoansBySchool.value + (
                    schoolDocId to cur.map { if (it.id == updatedLoan.id) updatedLoan else it }
                )
                _libraryLoansBySchool.value = nextLoansMap
                if (updatedLoan.borrowerType == LibraryBorrowerType.STUDENT) {
                    scheduleChildSummarySyncForStudentDocId(
                        studentDocId = updatedLoan.borrowerId,
                        schoolDocId = schoolDocId,
                        trigger = ChildSummaryTrigger.LIBRARY,
                        stateOverride = uiState.value.copy(libraryLoansBySchool = nextLoansMap)
                    )
                }
                val msg = when {
                    waive -> p10Label(hi, "पुस्तकालय जुर्माना माफ़ किया गया।", "Library fine waived.")
                    rec != null -> p10Fmt(hi, "जुर्माना जमा हुआ — रसीद {0} रोकड़ बही में जोड़ी गई।", "Fine collected — Receipt {0} added to CashBook.", rec.receiptNumber)
                    else -> p10Label(hi, "पुस्तकालय जुर्माना भुगतान चिह्नित।", "Library fine marked paid.")
                }
                emitMessage(msg)
                onComplete(true, null, rec)
            }.onFailure { err ->
                val msg = friendlyFirestoreErrorMessage(err, p10Label(hi, "पुस्तकालय जुर्माना अपडेट नहीं हो सका।", "Could not update library fine."))
                emitMessage(msg)
                onComplete(false, msg, null)
            }
        } finally {
            _isLoadingLibrary.value = false
        }
    }
}

fun SchoolViewModel.saveLibrarySettings(
    settings: LibrarySettingsRecord,
    onComplete: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    val orgId = state.activeOrg?.id.orEmpty()
    val schoolDocId = settings.schoolId.ifBlank { state.activeSchoolDocId }
    if (orgId.isBlank() || schoolDocId.isBlank() || !state.canManageLibrary) {
        onComplete(false, p10Label(hi, "अनुमति नहीं है।", "Permission denied."))
        return
    }
    val actorName = state.currentMember?.name?.takeIf { it.isNotBlank() }
    viewModelScope.launch {
        _isLoadingLibrary.value = true
        try {
            libraryRepo.saveSettings(orgId, settings.copy(schoolId = schoolDocId), actorName)
                .onSuccess { saved ->
                    _librarySettingsBySchool.value = _librarySettingsBySchool.value + (schoolDocId to saved)
                    emitMessage(p10Label(hi, "पुस्तकालय सेटिंग सेव हो गईं।", "Library settings saved."))
                    onComplete(true, null)
                }.onFailure { err ->
                    val msg = friendlyFirestoreErrorMessage(err, p10Label(hi, "पुस्तकालय सेटिंग सेव नहीं हो सकीं।", "Could not save library settings."))
                    emitMessage(msg)
                    onComplete(false, msg)
                }
        } finally {
            _isLoadingLibrary.value = false
        }
    }
}

private fun SchoolViewModel.buildLibraryFineFeeReceipt(
    state: SchoolUiState,
    schoolDocId: String,
    loan: LibraryLoanRecord,
    fineRs: Int,
    condition: LibraryReturnCondition,
    paymentMode: PaymentMode,
    receiptDateIso: String,
    note: String
): FeeReceiptRecord {
    val schoolStableId = state.schools.firstOrNull { state.schoolDocIdByLongId[it.id] == schoolDocId }?.id
    val matchedStudent = state.allStudents.firstOrNull { st ->
        (state.studentDocIdByLongId[st.id] ?: "stu_${st.id}") == loan.borrowerId &&
            (schoolStableId == null || st.schoolId == schoolStableId)
    }
    val uid = state.currentMember?.uid ?: currentUserId
    val uname = state.currentMember?.name?.ifBlank { state.currentMember.email } ?: "Library"
    val deviceNode = offlinePrefs.getOrCreateDeviceNodeCode(currentUserId)
    val session = state.filter.session
    val existingReceipts = state.feeReceiptsForSchoolSession(schoolDocId, session)
    val maxObserved = FeeCollectionEngine.maxObservedSequenceForNode(deviceNode, existingReceipts)
    val nextSeq = offlinePrefs.reserveNextReceiptSequence(
        orgId = state.activeOrg?.id.orEmpty(),
        schoolId = schoolDocId,
        session = session,
        deviceNodeCode = deviceNode,
        existingReceiptsMaxSeq = maxObserved
    )
    val receiptNo = FeeCollectionEngine.formatReceiptNumber(session, deviceNode, nextSeq)
    val monthCode = currentSessionMonthCode()
    val lineTitle = buildString {
        append("Library Fine: ")
        append(loan.bookTitle.take(40))
        append(" [")
        append(loan.accessionNumber)
        append("]")
        if (condition != LibraryReturnCondition.GOOD) {
            append(" (${condition.labelEn})")
        }
    }
    val lineItem = FeeReceiptLineItem(
        lineId = "lib_${loan.id}",
        lineType = FeeLineItemType.CUSTOM_CHARGE,
        monthCode = monthCode,
        headKey = "LIBRARY_FINE_${loan.id}",
        title = lineTitle,
        quantity = 1,
        unitPrice = fineRs,
        lineGrossAmount = fineRs,
        concessionAllocated = 0,
        netPayableOnLine = fineRs,
        paidAllocated = fineRs,
        balanceDueAfterLine = 0,
        saveToCatalogue = false
    )
    return FeeReceiptRecord(
        id = FeeReceiptRecord.makeDocId(schoolDocId, session, receiptNo),
        schoolId = schoolDocId,
        session = session,
        receiptNumber = receiptNo,
        deviceNodeCode = deviceNode,
        sequenceNo = nextSeq,
        receiptDateIso = receiptDateIso,
        studentId = loan.borrowerId,
        studentName = matchedStudent?.name ?: loan.borrowerName,
        studentAdmNo = matchedStudent?.admNo ?: loan.borrowerAdmNo,
        fatherName = matchedStudent?.fatherName?.ifBlank { matchedStudent.motherName } ?: "",
        className = matchedStudent?.className ?: loan.borrowerClassName,
        section = (matchedStudent?.section ?: loan.borrowerSection).uppercase().ifBlank { "A" },
        rollNo = matchedStudent?.rollNo?.coerceAtLeast(1) ?: 1,
        lineItems = listOf(lineItem),
        totalBeforeConcession = fineRs,
        concessionMode = ConcessionMode.NONE,
        concessionScope = ConcessionScope.WHOLE_RECEIPT,
        concessionAmount = 0,
        netPayableAmount = fineRs,
        amountPaid = fineRs,
        balanceDueOnReceipt = 0,
        paymentMode = paymentMode,
        paymentNote = note.trim().ifBlank { "Library fine (${loan.accessionNumber})" },
        status = FeeReceiptStatus.ISSUED,
        receivedByUid = uid,
        receivedByName = uname,
        issuedAtMs = System.currentTimeMillis()
    )
}
