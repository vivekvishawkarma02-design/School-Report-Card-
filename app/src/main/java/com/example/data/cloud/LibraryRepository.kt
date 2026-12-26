package com.example.data.cloud

import com.example.domain.FeeAuditLogRecord
import com.example.domain.FeeReceiptRecord
import com.example.domain.FeeReceiptStatus
import com.example.domain.LibraryBookRecord
import com.example.domain.LibraryCopyStatus
import com.example.domain.LibraryFineStatus
import com.example.domain.LibraryLimits
import com.example.domain.LibraryLoanRecord
import com.example.domain.LibraryLoanStatus
import com.example.domain.LibraryReturnCondition
import com.example.domain.LibrarySettingsRecord
import com.example.util.OperationType
import com.example.util.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.util.UUID

/**
 * On-demand cloud repository for TASK M5 — Universal Library Module:
 * - `organisations/{orgId}/libraryBooks/{bookId}`
 * - `organisations/{orgId}/libraryLoans/{loanId}`
 * - `organisations/{orgId}/librarySettings/{schoolId}`
 *
 * Cost & Safety Guarantees:
 * - Strictly ZERO persistent background listeners (zero cold-launch read cost).
 * - Single-equality `whereEqualTo("schoolId", schoolId)` queries only (zero composite indexes).
 * - Atomic Firestore transactions on Issue (prevents double-issue of any copy) and on Return / Fine
 *   settlement (updates book + loan + optional CashBook `feeReceipts` + `feeAuditLogs` together).
 */
class LibraryRepository(
    private val orgRepo: OrgCloudRepository,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val db: FirebaseFirestore get() = orgRepo.db

    private fun requireUid(): String =
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Please sign in before accessing the Library.")

    // =========================================================================
    // 1. FETCH (ON-DEMAND, ONE-SHOT CACHED PER SCHOOL)
    // =========================================================================

    suspend fun fetchBooksForSchool(
        orgId: String,
        schoolId: String
    ): Result<List<LibraryBookRecord>> {
        if (orgId.isBlank() || schoolId.isBlank()) return Result.success(emptyList())
        val colPath = "organisations/$orgId/libraryBooks"
        return try {
            requireUid()
            val snap = db.collection("organisations").document(orgId)
                .collection("libraryBooks")
                .whereEqualTo("schoolId", schoolId)
                .get()
                .await()
            ReadMeter.recordOneShotGet(colPath, snap.size())
            val list = snap.documents
                .mapNotNull { doc -> LibraryBookRecord.fromMap(doc.id, doc.data, doc.metadata.hasPendingWrites()) }
                .sortedBy { it.title.lowercase() }
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, colPath)
            Result.failure(e)
        }
    }

    suspend fun fetchLoansForSchool(
        orgId: String,
        schoolId: String
    ): Result<List<LibraryLoanRecord>> {
        if (orgId.isBlank() || schoolId.isBlank()) return Result.success(emptyList())
        val colPath = "organisations/$orgId/libraryLoans"
        return try {
            requireUid()
            val snap = db.collection("organisations").document(orgId)
                .collection("libraryLoans")
                .whereEqualTo("schoolId", schoolId)
                .get()
                .await()
            ReadMeter.recordOneShotGet(colPath, snap.size())
            val list = snap.documents
                .mapNotNull { doc -> LibraryLoanRecord.fromMap(doc.id, doc.data, doc.metadata.hasPendingWrites()) }
                .sortedWith(compareByDescending<LibraryLoanRecord> { it.issueDateIso }.thenByDescending { it.clientEditedAtMs })
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, colPath)
            Result.failure(e)
        }
    }

    suspend fun fetchLoansForBorrower(
        orgId: String,
        borrowerId: String
    ): Result<List<LibraryLoanRecord>> {
        if (orgId.isBlank() || borrowerId.isBlank()) return Result.success(emptyList())
        val colPath = "organisations/$orgId/libraryLoans"
        return try {
            requireUid()
            val snap = db.collection("organisations").document(orgId)
                .collection("libraryLoans")
                .whereEqualTo("borrowerId", borrowerId)
                .get()
                .await()
            ReadMeter.recordOneShotGet(colPath, snap.size())
            val list = snap.documents
                .mapNotNull { doc -> LibraryLoanRecord.fromMap(doc.id, doc.data, doc.metadata.hasPendingWrites()) }
                .sortedWith(compareByDescending<LibraryLoanRecord> { it.issueDateIso }.thenByDescending { it.clientEditedAtMs })
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, colPath)
            Result.failure(e)
        }
    }

    /**
     * Bounded one-shot page of library books (`limit = 100`, 0 composite indexes) with
     * `startAfter` document cursor support for large catalogs when `firestore_bounded_v2_enabled` is ON.
     */
    suspend fun fetchBooksPageForSchool(
        orgId: String,
        schoolId: String,
        startAfterDoc: DocumentSnapshot? = null,
        limit: Int = CollectionQueryLimits.D3B_LIBRARY_PAGE_SIZE
    ): Result<Pair<List<LibraryBookRecord>, DocumentSnapshot?>> {
        if (orgId.isBlank() || schoolId.isBlank()) return Result.success(emptyList<LibraryBookRecord>() to null)
        val colPath = "organisations/$orgId/libraryBooks"
        return try {
            requireUid()
            var q: Query = db.collection("organisations").document(orgId)
                .collection("libraryBooks")
                .whereEqualTo("schoolId", schoolId)
                .limit(limit.toLong())
            if (startAfterDoc != null) {
                q = q.startAfter(startAfterDoc)
            }
            val snap = q.get().await()
            ReadMeter.recordOneShotGet(colPath, snap.size(), "page_$limit")
            val list = snap.documents
                .mapNotNull { doc -> LibraryBookRecord.fromMap(doc.id, doc.data, doc.metadata.hasPendingWrites()) }
                .sortedBy { it.title.lowercase() }
            val nextCursor = if (snap.documents.size >= limit) snap.documents.lastOrNull() else null
            Result.success(list to nextCursor)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, colPath)
            Result.failure(e)
        }
    }

    /**
     * Bounded one-shot page of library loans (`limit = 100`, single-field orderBy DESC) with
     * cursor pagination support.
     */
    suspend fun fetchLoansPageForSchool(
        orgId: String,
        schoolId: String,
        startAfterDoc: DocumentSnapshot? = null,
        limit: Int = CollectionQueryLimits.D3B_LIBRARY_PAGE_SIZE
    ): Result<Pair<List<LibraryLoanRecord>, DocumentSnapshot?>> {
        if (orgId.isBlank() || schoolId.isBlank()) return Result.success(emptyList<LibraryLoanRecord>() to null)
        val colPath = "organisations/$orgId/libraryLoans"
        return try {
            requireUid()
            var q: Query = db.collection("organisations").document(orgId)
                .collection("libraryLoans")
                .orderBy("issueDateIso", Query.Direction.DESCENDING)
                .limit(limit.toLong())
            if (startAfterDoc != null) {
                q = q.startAfter(startAfterDoc)
            }
            val snap = q.get().await()
            ReadMeter.recordOneShotGet(colPath, snap.size(), "page_$limit")
            val list = snap.documents
                .mapNotNull { doc -> LibraryLoanRecord.fromMap(doc.id, doc.data, doc.metadata.hasPendingWrites()) }
                .filter { it.schoolId == schoolId }
                .sortedWith(compareByDescending<LibraryLoanRecord> { it.issueDateIso }.thenByDescending { it.clientEditedAtMs })
            val nextCursor = if (snap.documents.size >= limit) snap.documents.lastOrNull() else null
            Result.success(list to nextCursor)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, colPath)
            Result.failure(e)
        }
    }

    suspend fun getSettings(
        orgId: String,
        schoolId: String
    ): Result<LibrarySettingsRecord> {
        if (orgId.isBlank() || schoolId.isBlank()) return Result.success(LibrarySettingsRecord(schoolId = schoolId))
        val colPath = "organisations/$orgId/librarySettings"
        return try {
            requireUid()
            val snap = db.collection("organisations").document(orgId)
                .collection("librarySettings").document(schoolId)
                .get()
                .await()
            ReadMeter.recordOneShotGet(colPath, if (snap.exists()) 1 else 0)
            Result.success(
                if (snap.exists()) LibrarySettingsRecord.fromMap(snap.id, snap.data)
                else LibrarySettingsRecord(schoolId = schoolId)
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "$colPath/$schoolId")
            Result.failure(e)
        }
    }

    // =========================================================================
    // 2. CATALOG CRUD & CSV BULK IMPORT
    // =========================================================================

    suspend fun saveBook(
        orgId: String,
        book: LibraryBookRecord,
        existsInCloud: Boolean,
        actorName: String? = null
    ): Result<LibraryBookRecord> {
        val schoolId = book.schoolId.trim()
        if (orgId.isBlank() || schoolId.isBlank() || book.title.isBlank()) {
            return Result.failure(IllegalArgumentException("School and book title are required."))
        }
        val docId = book.id.ifBlank { LibraryBookRecord.makeDocId(schoolId, book.title, book.author) }
        val path = "organisations/$orgId/libraryBooks/$docId"
        return try {
            val uid = requireUid()
            val editorName = (actorName?.takeIf { it.isNotBlank() } ?: orgRepo.currentEditorName()).take(120)
            val nowMs = System.currentTimeMillis()
            val clean = book.copy(
                id = docId,
                schoolId = schoolId,
                title = book.title.trim().take(200),
                author = book.author.trim().take(120),
                updatedByUid = uid,
                updatedByName = editorName,
                clientEditedAtMs = nowMs
            )
            val ref = db.collection("organisations").document(orgId)
                .collection("libraryBooks").document(docId)
            val reallyExists = if (existsInCloud) true else {
                runCatching { ref.get().await().exists() }.getOrDefault(false)
            }
            if (reallyExists) {
                ref.update(
                    clean.toFirestoreMap(uid, editorName, nowMs, FieldValue.serverTimestamp(), null)
                ).await()
            } else {
                ref.set(
                    clean.toFirestoreMap(uid, editorName, nowMs, FieldValue.serverTimestamp(), FieldValue.serverTimestamp())
                ).await()
            }
            WriteMeter.recordWrite("libraryBooks", 1)
            orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = if (reallyExists) "LIBRARY_BOOK_UPDATED" else "LIBRARY_BOOK_CREATED",
                targetType = "libraryBook",
                targetId = docId,
                summary = "Library book '${clean.title}' (${clean.copies.size} copy/copies)".take(300),
                schoolId = schoolId
            )
            Result.success(clean)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            WriteMeter.recordFailure("libraryBooks", 1)
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteBookWithoutHistory(
        orgId: String,
        book: LibraryBookRecord
    ): Result<Unit> {
        if (orgId.isBlank() || book.id.isBlank()) {
            return Result.failure(IllegalArgumentException("Book ID is required."))
        }
        if (book.hasHistory || book.issuedCopiesCount > 0) {
            return Result.failure(
                IllegalStateException("Books with issue history cannot be deleted; archive them instead.")
            )
        }
        val path = "organisations/$orgId/libraryBooks/${book.id}"
        return try {
            requireUid()
            db.collection("organisations").document(orgId)
                .collection("libraryBooks").document(book.id)
                .delete()
                .await()
            WriteMeter.recordWrite("libraryBooks", 1)
            orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = "LIBRARY_BOOK_DELETED",
                targetType = "libraryBook",
                targetId = book.id,
                summary = "Deleted unused book '${book.title}'".take(300),
                schoolId = book.schoolId
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            WriteMeter.recordFailure("libraryBooks", 1)
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    /**
     * Commits CSV-imported new/updated books in `<= 400`-operation Firestore batches.
     */
    suspend fun commitCsvImportBooks(
        orgId: String,
        schoolId: String,
        booksToCreate: List<LibraryBookRecord>,
        booksToUpdate: List<LibraryBookRecord>,
        actorName: String? = null
    ): Result<List<LibraryBookRecord>> {
        if (booksToCreate.isEmpty() && booksToUpdate.isEmpty()) return Result.success(emptyList())
        val colPath = "organisations/$orgId/libraryBooks"
        return try {
            val uid = requireUid()
            val editorName = (actorName?.takeIf { it.isNotBlank() } ?: orgRepo.currentEditorName()).take(120)
            val nowMs = System.currentTimeMillis()
            val col = db.collection("organisations").document(orgId).collection("libraryBooks")

            val savedList = mutableListOf<LibraryBookRecord>()
            val ops = mutableListOf<Pair<LibraryBookRecord, Boolean>>() // (book, isUpdate)
            booksToCreate.forEach { b ->
                val clean = b.copy(
                    id = b.id.ifBlank { LibraryBookRecord.makeDocId(schoolId, b.title, b.author) },
                    schoolId = schoolId,
                    updatedByUid = uid,
                    updatedByName = editorName,
                    clientEditedAtMs = nowMs
                )
                ops += clean to false
            }
            booksToUpdate.forEach { b ->
                val clean = b.copy(
                    schoolId = schoolId,
                    updatedByUid = uid,
                    updatedByName = editorName,
                    clientEditedAtMs = nowMs
                )
                ops += clean to true
            }

            ops.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { (book, isUpdate) ->
                    val ref = col.document(book.id)
                    if (isUpdate) {
                        batch.update(ref, book.toFirestoreMap(uid, editorName, nowMs, FieldValue.serverTimestamp(), null))
                    } else {
                        batch.set(ref, book.toFirestoreMap(uid, editorName, nowMs, FieldValue.serverTimestamp(), FieldValue.serverTimestamp()))
                    }
                    savedList += book
                }
                batch.commit().await()
                WriteMeter.recordWrite("libraryBooks", chunk.size)
            }

            orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = "LIBRARY_CSV_IMPORTED",
                targetType = "libraryBook",
                targetId = schoolId,
                summary = "Library CSV import: ${booksToCreate.size} created, ${booksToUpdate.size} updated".take(300),
                schoolId = schoolId
            )
            Result.success(savedList)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            WriteMeter.recordFailure("libraryBooks", 1)
            handleFirestoreError(e, OperationType.WRITE, colPath)
            Result.failure(e)
        }
    }

    suspend fun saveSettings(
        orgId: String,
        settings: LibrarySettingsRecord,
        actorName: String? = null
    ): Result<LibrarySettingsRecord> {
        val schoolId = settings.schoolId.trim()
        if (orgId.isBlank() || schoolId.isBlank()) {
            return Result.failure(IllegalArgumentException("School is required."))
        }
        val path = "organisations/$orgId/librarySettings/$schoolId"
        return try {
            val uid = requireUid()
            val editorName = (actorName?.takeIf { it.isNotBlank() } ?: orgRepo.currentEditorName()).take(120)
            val nowMs = System.currentTimeMillis()
            val clean = settings.sanitized().copy(
                schoolId = schoolId,
                updatedByUid = uid,
                updatedByName = editorName,
                clientEditedAtMs = nowMs
            )
            db.collection("organisations").document(orgId)
                .collection("librarySettings").document(schoolId)
                .set(clean.toFirestoreMap(uid, editorName, nowMs, FieldValue.serverTimestamp()))
                .await()
            WriteMeter.recordWrite("librarySettings", 1)
            orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = "LIBRARY_SETTINGS_UPDATED",
                targetType = "librarySettings",
                targetId = schoolId,
                summary = "Library rules updated (student ${clean.studentLoanDays}d/${clean.studentMaxBooks}b, staff ${clean.staffLoanDays}d/${clean.staffMaxBooks}b, fines=${if (clean.finesEnabled) "ON" else "OFF"})".take(300),
                schoolId = schoolId
            )
            Result.success(clean)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            WriteMeter.recordFailure("librarySettings", 1)
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // =========================================================================
    // 3. TRANSACTIONAL ISSUE / RENEW / RETURN / FINE SETTLEMENT
    // =========================================================================

    data class IssueResult(
        val updatedBook: LibraryBookRecord,
        val createdLoan: LibraryLoanRecord
    )

    /**
     * Atomically issues one copy inside a Firestore transaction:
     * - Re-reads the book doc on server and confirms the copy exists, is `AVAILABLE`, and is NOT in
     *   `activeLoanByAccession` (double-issue impossible even under concurrent taps/devices).
     * - Sets `activeLoanByAccession[accession] = loanId`, marks the copy `ISSUED`, sets `hasHistory = true`,
     *   increments `totalIssuesCount`, and creates `libraryLoans/{loanId}` atomically.
     */
    suspend fun issueBookTransactional(
        orgId: String,
        loan: LibraryLoanRecord,
        actorName: String? = null
    ): Result<IssueResult> {
        val schoolId = loan.schoolId.trim()
        val acc = loan.accessionNumber.trim()
        if (orgId.isBlank() || schoolId.isBlank() || loan.bookId.isBlank() || acc.isBlank()) {
            return Result.failure(IllegalArgumentException("Book and accession number are required."))
        }
        val loanId = loan.id.ifBlank {
            LibraryLoanRecord.makeIdempotentDocId(schoolId, acc, loan.borrowerId, loan.issueDateIso, 0)
        }
        val path = "organisations/$orgId/libraryLoans/$loanId"
        return try {
            val uid = requireUid()
            val editorName = (actorName?.takeIf { it.isNotBlank() } ?: orgRepo.currentEditorName()).take(120)
            val nowMs = System.currentTimeMillis()
            val orgRef = db.collection("organisations").document(orgId)
            val bookRef = orgRef.collection("libraryBooks").document(loan.bookId)
            val loanRef = orgRef.collection("libraryLoans").document(loanId)

            val resultPair = db.runTransaction { txn ->
                val bookSnap = txn.get(bookRef)
                if (!bookSnap.exists()) {
                    throw IllegalStateException("Book no longer exists in catalog.")
                }
                val currentBook = LibraryBookRecord.fromMap(bookSnap.id, bookSnap.data)
                    ?: throw IllegalStateException("Could not read book record.")
                if (currentBook.archived) {
                    throw IllegalStateException("This book is archived and cannot be issued.")
                }
                val existingLoanSnap = txn.get(loanRef)
                if (existingLoanSnap.exists()) {
                    val already = LibraryLoanRecord.fromMap(existingLoanSnap.id, existingLoanSnap.data)
                    if (already != null) {
                        return@runTransaction IssueResult(currentBook, already)
                    }
                }
                if (currentBook.activeLoanByAccession.containsKey(acc)) {
                    throw IllegalStateException("Copy $acc is already issued.")
                }
                val copyIdx = currentBook.copies.indexOfFirst { it.accessionNumber.equals(acc, ignoreCase = true) }
                if (copyIdx < 0) {
                    throw IllegalStateException("Copy $acc was not found in this book.")
                }
                val targetCopy = currentBook.copies[copyIdx]
                if (targetCopy.status != LibraryCopyStatus.AVAILABLE) {
                    throw IllegalStateException("Copy $acc is ${targetCopy.status.labelEn} and cannot be issued.")
                }
                val exactAcc = targetCopy.accessionNumber
                val updatedCopies = currentBook.copies.toMutableList().apply {
                    this[copyIdx] = targetCopy.copy(status = LibraryCopyStatus.ISSUED, currentLoanId = loanId)
                }
                val updatedLock = currentBook.activeLoanByAccession + (exactAcc to loanId)
                val updatedBook = currentBook.copy(
                    copies = updatedCopies,
                    activeLoanByAccession = updatedLock,
                    hasHistory = true,
                    totalIssuesCount = currentBook.totalIssuesCount + 1,
                    updatedByUid = uid,
                    updatedByName = editorName,
                    clientEditedAtMs = nowMs
                )
                val finalizedLoan = loan.copy(
                    id = loanId,
                    accessionNumber = exactAcc,
                    bookTitle = currentBook.title,
                    status = LibraryLoanStatus.ISSUED,
                    issuedByUid = uid,
                    issuedByName = editorName,
                    updatedByUid = uid,
                    updatedByName = editorName,
                    clientEditedAtMs = nowMs
                )
                txn.update(
                    bookRef,
                    updatedBook.toFirestoreMap(uid, editorName, nowMs, FieldValue.serverTimestamp(), null)
                )
                txn.set(
                    loanRef,
                    finalizedLoan.toFirestoreMap(uid, editorName, nowMs, FieldValue.serverTimestamp(), FieldValue.serverTimestamp())
                )
                IssueResult(updatedBook, finalizedLoan)
            }.await()

            WriteMeter.recordWrite("libraryLoans", 2)
            orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = "LIBRARY_BOOK_ISSUED",
                targetType = "libraryLoan",
                targetId = loanId,
                summary = "Issued '${resultPair.createdLoan.bookTitle}' [${resultPair.createdLoan.accessionNumber}] to ${resultPair.createdLoan.borrowerName} (due ${resultPair.createdLoan.dueDateIso})".take(300),
                schoolId = schoolId
            )
            Result.success(resultPair)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            WriteMeter.recordFailure("libraryLoans", 1)
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun renewLoan(
        orgId: String,
        loan: LibraryLoanRecord,
        newDueDateIso: String,
        actorName: String? = null
    ): Result<LibraryLoanRecord> {
        if (orgId.isBlank() || loan.id.isBlank()) {
            return Result.failure(IllegalArgumentException("Loan ID is required."))
        }
        val path = "organisations/$orgId/libraryLoans/${loan.id}"
        return try {
            val uid = requireUid()
            val editorName = (actorName?.takeIf { it.isNotBlank() } ?: orgRepo.currentEditorName()).take(120)
            val nowMs = System.currentTimeMillis()
            val updated = loan.copy(
                dueDateIso = newDueDateIso,
                renewCount = loan.renewCount + 1,
                updatedByUid = uid,
                updatedByName = editorName,
                clientEditedAtMs = nowMs
            )
            db.collection("organisations").document(orgId)
                .collection("libraryLoans").document(loan.id)
                .update(updated.toFirestoreMap(uid, editorName, nowMs, FieldValue.serverTimestamp(), null))
                .await()
            WriteMeter.recordWrite("libraryLoans", 1)
            orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = "LIBRARY_LOAN_RENEWED",
                targetType = "libraryLoan",
                targetId = loan.id,
                summary = "Renewed [${loan.accessionNumber}] for ${loan.borrowerName} until $newDueDateIso (#${updated.renewCount})".take(300),
                schoolId = loan.schoolId
            )
            Result.success(updated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            WriteMeter.recordFailure("libraryLoans", 1)
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    data class ReturnResult(
        val updatedBook: LibraryBookRecord?,
        val updatedLoan: LibraryLoanRecord,
        val issuedReceipt: FeeReceiptRecord?
    )

    /**
     * Atomically returns a copy:
     * - Releases `activeLoanByAccession[accession]` and sets the copy status (`AVAILABLE` / `DAMAGED` / `LOST`).
     * - Updates the loan doc with return date, condition, and fine state (`NONE` / `PENDING` / `PAID` / `WAIVED`).
     * - When [receiptToIssue] is non-null (student fine collected immediately by caller with `fees: edit`),
     *   writes `feeReceipts/{id}` + `feeAuditLogs/{auditId}` in the SAME transaction so CashBook stays exact.
     */
    suspend fun returnBookTransactional(
        orgId: String,
        loan: LibraryLoanRecord,
        returnDateIso: String,
        condition: LibraryReturnCondition,
        fineDuePaise: Long,
        fineStatus: LibraryFineStatus,
        finePaidPaise: Long,
        fineNote: String,
        receiptToIssue: FeeReceiptRecord? = null,
        actorName: String? = null
    ): Result<ReturnResult> {
        if (orgId.isBlank() || loan.id.isBlank()) {
            return Result.failure(IllegalArgumentException("Loan ID is required."))
        }
        val path = "organisations/$orgId/libraryLoans/${loan.id}"
        return try {
            val uid = requireUid()
            val editorName = (actorName?.takeIf { it.isNotBlank() } ?: orgRepo.currentEditorName()).take(120)
            val nowMs = System.currentTimeMillis()
            val orgRef = db.collection("organisations").document(orgId)
            val bookRef = orgRef.collection("libraryBooks").document(loan.bookId)
            val loanRef = orgRef.collection("libraryLoans").document(loan.id)

            val finalizedReceipt = receiptToIssue?.let { rec ->
                val receiptDocId = rec.id.ifBlank {
                    FeeReceiptRecord.makeDocId(rec.schoolId, rec.session, rec.receiptNumber)
                }
                rec.copy(
                    id = receiptDocId,
                    receivedByUid = uid,
                    receivedByName = editorName,
                    status = FeeReceiptStatus.ISSUED,
                    issuedAtMs = nowMs
                )
            }

            val nextLoanStatus = when (condition) {
                LibraryReturnCondition.GOOD -> LibraryLoanStatus.RETURNED
                LibraryReturnCondition.DAMAGED -> LibraryLoanStatus.DAMAGED
                LibraryReturnCondition.LOST -> LibraryLoanStatus.LOST
            }
            val nextCopyStatus = when (condition) {
                LibraryReturnCondition.GOOD -> LibraryCopyStatus.AVAILABLE
                LibraryReturnCondition.DAMAGED -> LibraryCopyStatus.DAMAGED
                LibraryReturnCondition.LOST -> LibraryCopyStatus.LOST
            }

            val res = db.runTransaction { txn ->
                val bookSnap = txn.get(bookRef)
                val currentBook = if (bookSnap.exists()) {
                    LibraryBookRecord.fromMap(bookSnap.id, bookSnap.data)
                } else null

                val updatedBook = currentBook?.let { bk ->
                    val updatedCopies = bk.copies.map { c ->
                        if (c.accessionNumber.equals(loan.accessionNumber, ignoreCase = true)) {
                            c.copy(status = nextCopyStatus, currentLoanId = "")
                        } else c
                    }
                    val updatedLocks = bk.activeLoanByAccession.filterKeys {
                        !it.equals(loan.accessionNumber, ignoreCase = true)
                    }
                    bk.copy(
                        copies = updatedCopies,
                        activeLoanByAccession = updatedLocks,
                        updatedByUid = uid,
                        updatedByName = editorName,
                        clientEditedAtMs = nowMs
                    )
                }

                val updatedLoan = loan.copy(
                    returnDateIso = returnDateIso,
                    returnCondition = condition.wireValue,
                    status = nextLoanStatus,
                    fineDuePaise = fineDuePaise.coerceAtLeast(0L),
                    finePaidPaise = finePaidPaise.coerceAtLeast(0L),
                    fineStatus = fineStatus,
                    fineReceiptId = finalizedReceipt?.id.orEmpty(),
                    fineReceiptNumber = finalizedReceipt?.receiptNumber.orEmpty(),
                    note = fineNote.trim().take(LibraryLimits.MAX_NOTE_LEN),
                    returnedByUid = uid,
                    returnedByName = editorName,
                    updatedByUid = uid,
                    updatedByName = editorName,
                    clientEditedAtMs = nowMs
                )

                if (updatedBook != null) {
                    txn.update(
                        bookRef,
                        updatedBook.toFirestoreMap(uid, editorName, nowMs, FieldValue.serverTimestamp(), null)
                    )
                }
                txn.update(
                    loanRef,
                    updatedLoan.toFirestoreMap(uid, editorName, nowMs, FieldValue.serverTimestamp(), null)
                )

                if (finalizedReceipt != null) {
                    val recRef = orgRef.collection("feeReceipts").document(finalizedReceipt.id)
                    txn.set(
                        recRef,
                        finalizedReceipt.toCreateFirestoreMap() + mapOf(
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    val feeAuditId = "faud_${nowMs}_${UUID.randomUUID().toString().take(6)}"
                    val feeAudit = FeeAuditLogRecord(
                        id = feeAuditId,
                        schoolId = finalizedReceipt.schoolId,
                        session = finalizedReceipt.session,
                        action = "RECEIPT_ISSUED",
                        targetId = finalizedReceipt.id,
                        studentId = finalizedReceipt.studentId,
                        studentName = finalizedReceipt.studentName,
                        summary = "Library fine receipt ${finalizedReceipt.receiptNumber}: ₹${finalizedReceipt.amountPaid} (${finalizedReceipt.paymentMode.label})".take(350),
                        actorUid = uid,
                        actorName = editorName,
                        clientCreatedAtMs = nowMs
                    )
                    txn.set(
                        orgRef.collection("feeAuditLogs").document(feeAuditId),
                        feeAudit.toFirestoreMap() + ("createdAt" to FieldValue.serverTimestamp())
                    )
                }

                ReturnResult(updatedBook, updatedLoan, finalizedReceipt)
            }.await()

            WriteMeter.recordWrite("libraryLoans", if (finalizedReceipt != null) 4 else 2)
            orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = "LIBRARY_BOOK_RETURNED",
                targetType = "libraryLoan",
                targetId = loan.id,
                summary = "Returned [${loan.accessionNumber}] (${condition.wireValue}), fineStatus=${fineStatus.wireValue}".take(300),
                schoolId = loan.schoolId
            )
            Result.success(res)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            WriteMeter.recordFailure("libraryLoans", 1)
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Settles a previously recorded `PENDING` library fine (either paid into CashBook via `feeReceipts`
     * for students, marked `PAID` for staff, or `WAIVED`).
     * Works for both Library Managers AND Fee Clerks (`fees: edit`), updating only fine fields + `meta`
     * on the loan doc to satisfy the Fee Clerk Firestore Rule branch cleanly.
     */
    suspend fun settlePendingFineTransactional(
        orgId: String,
        loan: LibraryLoanRecord,
        newFineStatus: LibraryFineStatus,
        finePaidPaise: Long,
        fineNote: String,
        receiptToIssue: FeeReceiptRecord? = null,
        actorName: String? = null
    ): Result<Pair<LibraryLoanRecord, FeeReceiptRecord?>> {
        if (orgId.isBlank() || loan.id.isBlank()) {
            return Result.failure(IllegalArgumentException("Loan ID is required."))
        }
        val path = "organisations/$orgId/libraryLoans/${loan.id}"
        return try {
            val uid = requireUid()
            val editorName = (actorName?.takeIf { it.isNotBlank() } ?: orgRepo.currentEditorName()).take(120)
            val nowMs = System.currentTimeMillis()
            val orgRef = db.collection("organisations").document(orgId)
            val loanRef = orgRef.collection("libraryLoans").document(loan.id)

            val finalizedReceipt = receiptToIssue?.let { rec ->
                val receiptDocId = rec.id.ifBlank {
                    FeeReceiptRecord.makeDocId(rec.schoolId, rec.session, rec.receiptNumber)
                }
                rec.copy(
                    id = receiptDocId,
                    receivedByUid = uid,
                    receivedByName = editorName,
                    status = FeeReceiptStatus.ISSUED,
                    issuedAtMs = nowMs
                )
            }

            val updatedLoan = loan.copy(
                fineStatus = newFineStatus,
                finePaidPaise = finePaidPaise.coerceAtLeast(0L),
                fineReceiptId = finalizedReceipt?.id ?: loan.fineReceiptId,
                fineReceiptNumber = finalizedReceipt?.receiptNumber ?: loan.fineReceiptNumber,
                note = fineNote.trim().take(LibraryLimits.MAX_NOTE_LEN),
                updatedByUid = uid,
                updatedByName = editorName,
                clientEditedAtMs = nowMs
            )

            // Update ONLY fineStatus, finePaidPaise, fineReceiptId, meta + editor fields so Fee Clerk passes rules too
            val fullMap = updatedLoan.toFirestoreMap(uid, editorName, nowMs, FieldValue.serverTimestamp(), null)
            val fineOnlyUpdate = linkedMapOf<String, Any>(
                "fineStatus" to updatedLoan.fineStatus.wireValue,
                "finePaidPaise" to updatedLoan.finePaidPaise,
                "fineReceiptId" to updatedLoan.fineReceiptId,
                "meta" to (fullMap["meta"] ?: emptyMap<String, Any>()),
                "updatedByUid" to uid,
                "updatedByName" to editorName,
                "clientEditedAtMs" to nowMs,
                "updatedAt" to FieldValue.serverTimestamp()
            )

            db.runTransaction { txn ->
                txn.update(loanRef, fineOnlyUpdate)
                if (finalizedReceipt != null) {
                    val recRef = orgRef.collection("feeReceipts").document(finalizedReceipt.id)
                    txn.set(
                        recRef,
                        finalizedReceipt.toCreateFirestoreMap() + mapOf(
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    val feeAuditId = "faud_${nowMs}_${UUID.randomUUID().toString().take(6)}"
                    val feeAudit = FeeAuditLogRecord(
                        id = feeAuditId,
                        schoolId = finalizedReceipt.schoolId,
                        session = finalizedReceipt.session,
                        action = "RECEIPT_ISSUED",
                        targetId = finalizedReceipt.id,
                        studentId = finalizedReceipt.studentId,
                        studentName = finalizedReceipt.studentName,
                        summary = "Library fine settled ${finalizedReceipt.receiptNumber}: ₹${finalizedReceipt.amountPaid} (${finalizedReceipt.paymentMode.label})".take(350),
                        actorUid = uid,
                        actorName = editorName,
                        clientCreatedAtMs = nowMs
                    )
                    txn.set(
                        orgRef.collection("feeAuditLogs").document(feeAuditId),
                        feeAudit.toFirestoreMap() + ("createdAt" to FieldValue.serverTimestamp())
                    )
                }
            }.await()

            WriteMeter.recordWrite("libraryLoans", if (finalizedReceipt != null) 3 else 1)
            orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = if (newFineStatus == LibraryFineStatus.WAIVED) "LIBRARY_FINE_WAIVED" else "LIBRARY_FINE_COLLECTED",
                targetType = "libraryLoan",
                targetId = loan.id,
                summary = "Library fine ${newFineStatus.wireValue} for [${loan.accessionNumber}]".take(300),
                schoolId = loan.schoolId
            )
            Result.success(updatedLoan to finalizedReceipt)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            WriteMeter.recordFailure("libraryLoans", 1)
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }
}
