package com.example.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.CurrencyRupee
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.PaymentMode
import com.example.domain.FeeRoundingMode
import com.example.domain.LibraryAccessionEngine
import com.example.domain.LibraryBookRecord
import com.example.domain.LibraryBorrowerType
import com.example.domain.LibraryChargeMode
import com.example.domain.LibraryCopyRecord
import com.example.domain.LibraryCopyStatus
import com.example.domain.LibraryCsvImportPreview
import com.example.domain.LibraryDateEngine
import com.example.domain.LibraryLimits
import com.example.domain.LibraryLoanRecord
import com.example.domain.LibraryMoneyFormat
import com.example.domain.LibraryPolicyEngine
import com.example.domain.LibraryReturnCondition
import com.example.domain.LibrarySettingsRecord
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.StatusChip
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import com.example.util.PdfExportHelper

/**
 * Add or Edit a Library Book along with individual physical copies and unique accession numbers.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LibraryBookEditorDialog(
    existingBook: LibraryBookRecord?,
    allBooks: List<LibraryBookRecord>,
    allLoans: List<LibraryLoanRecord>,
    settings: LibrarySettingsRecord,
    schoolDocId: String,
    isHindi: Boolean,
    onSave: (book: LibraryBookRecord, existsInCloud: Boolean, nextSeq: Int?) -> Unit,
    onDismiss: () -> Unit
) {
    val isEdit = existingBook != null
    var title by remember(existingBook) { mutableStateOf(existingBook?.title.orEmpty()) }
    var author by remember(existingBook) { mutableStateOf(existingBook?.author.orEmpty()) }
    var publisher by remember(existingBook) { mutableStateOf(existingBook?.publisher.orEmpty()) }
    var edition by remember(existingBook) { mutableStateOf(existingBook?.edition.orEmpty()) }
    var isbn by remember(existingBook) { mutableStateOf(existingBook?.isbn.orEmpty()) }
    var language by remember(existingBook) { mutableStateOf(existingBook?.language.orEmpty()) }
    var category by remember(existingBook) { mutableStateOf(existingBook?.category.orEmpty()) }
    var shelfLocation by remember(existingBook) { mutableStateOf(existingBook?.shelfLocation.orEmpty()) }
    var priceRupeesText by remember(existingBook) {
        mutableStateOf(
            if ((existingBook?.pricePaise ?: 0L) > 0L) {
                val p = existingBook!!.pricePaise
                if (p % 100L == 0L) (p / 100L).toString() else "${p / 100L}.${(p % 100L).toString().padStart(2, '0')}"
            } else ""
        )
    }

    val usedByOtherRecords = remember(allBooks, allLoans, existingBook) {
        val ownNorms = existingBook?.copies.orEmpty()
            .map { LibraryAccessionEngine.normalizeAccession(it.accessionNumber) }
            .toSet()
        LibraryAccessionEngine.collectAllUsedAccessions(
            books = allBooks.filterNot { isEdit && it.id == existingBook?.id },
            loans = allLoans
        ) - ownNorms
    }

    var nextSeqPreview by remember(settings.nextAccessionNumber) {
        mutableIntStateOf(settings.nextAccessionNumber.coerceAtLeast(1))
    }
    var copies by remember(existingBook) {
        mutableStateOf(
            if (existingBook != null && existingBook.copies.isNotEmpty()) {
                existingBook.copies
            } else {
                val (gen, next) = LibraryAccessionEngine.generateUniqueAccessions(
                    prefix = settings.accessionPrefix,
                    startNumber = settings.nextAccessionNumber,
                    count = 1,
                    usedNormalizedAccessions = usedByOtherRecords
                )
                nextSeqPreview = next
                listOf(
                    LibraryCopyRecord(
                        accessionNumber = gen.firstOrNull() ?: "${settings.accessionPrefix}0001",
                        status = LibraryCopyStatus.AVAILABLE,
                        addedDateIso = LibraryDateEngine.todayIsoIst()
                    )
                )
            }
        )
    }
    var copyAddCountText by remember { mutableStateOf("1") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val duplicateWarnings = remember(title, author, isbn, allBooks, existingBook) {
        LibraryAccessionEngine.findDuplicateWarnings(
            title = title,
            author = author,
            isbn = isbn,
            existingBooks = allBooks,
            ignoreBookId = existingBook?.id.orEmpty()
        )
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Default.MenuBook,
        title = if (isEdit) {
            if (isHindi) "पुस्तक संपादित करें" else "Edit Library Book"
        } else {
            if (isHindi) "नई पुस्तक जोड़ें" else "Add Library Book"
        },
        subtitle = if (isHindi) {
            "अधिकतम ${LibraryLimits.MAX_COPIES_PER_BOOK_DOC} प्रतियाँ • परिग्रहण संख्या अद्वितीय रहती है"
        } else {
            "Up to ${LibraryLimits.MAX_COPIES_PER_BOOK_DOC} copies • Accession numbers are unique & never reused"
        },
        confirmLabel = if (isHindi) "सहेजें" else "Save Book",
        confirmTestTag = "library_book_save_button",
        onConfirm = {
            val cleanTitle = title.trim()
            val cleanAuthor = author.trim()
            if (cleanTitle.isBlank()) {
                errorMsg = if (isHindi) "पुस्तक का नाम आवश्यक है।" else "Book title is required."
                return@GlassDialog
            }
            if (cleanTitle.length > LibraryLimits.MAX_TITLE_LEN) {
                errorMsg = "Title must be <= ${LibraryLimits.MAX_TITLE_LEN} characters."
                return@GlassDialog
            }
            if (cleanAuthor.isBlank()) {
                errorMsg = if (isHindi) "लेखक का नाम आवश्यक है।" else "Author name is required."
                return@GlassDialog
            }
            val parsedPrice = if (priceRupeesText.isBlank()) 0L else {
                LibraryMoneyFormat.parseRupeesToPaise(priceRupeesText) ?: run {
                    errorMsg = if (isHindi) "सही मूल्य दर्ज करें (उदा. 150 या 150.50)।" else "Enter a valid price in ₹ (e.g. 150 or 150.50)."
                    return@GlassDialog
                }
            }
            val accCheck = LibraryAccessionEngine.validateAccessionList(
                accessions = copies.map { it.accessionNumber },
                otherBooksUsedAccessions = usedByOtherRecords
            )
            if (accCheck != null) {
                errorMsg = accCheck
                return@GlassDialog
            }
            val savedBook = LibraryBookRecord(
                id = existingBook?.id ?: "",
                schoolId = schoolDocId,
                title = cleanTitle,
                author = cleanAuthor,
                publisher = publisher.trim(),
                edition = edition.trim(),
                isbn = isbn.trim(),
                language = language.trim(),
                category = category.trim(),
                shelfLocation = shelfLocation.trim(),
                pricePaise = parsedPrice,
                copies = copies,
                activeLoanByAccession = existingBook?.activeLoanByAccession ?: emptyMap(),
                archived = existingBook?.archived ?: false,
                hasHistory = existingBook?.hasHistory ?: false,
                totalIssuesCount = existingBook?.totalIssuesCount ?: 0
            )
            onSave(savedBook, isEdit, nextSeqPreview)
        },
        dismissLabel = if (isHindi) "रद्द करें" else "Cancel",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (duplicateWarnings.isNotEmpty()) {
                val warnNames = duplicateWarnings.take(2).joinToString(", ") {
                    "${it.existingTitle} (${it.existingAuthor})"
                }
                StatusMessageBox(
                    tone = StatusMessageTone.WARNING,
                    icon = Icons.Default.WarningAmber,
                    title = if (isHindi) "समान पुस्तक पहले से मौजूद हो सकती है" else "Possible Duplicate Title / ISBN",
                    message = warnNames
                )
            }

            GlassTextField(
                value = title,
                onValueChange = { title = it.take(LibraryLimits.MAX_TITLE_LEN); errorMsg = null },
                label = if (isHindi) "पुस्तक का शीर्षक *" else "Book Title *",
                singleLine = true,
                modifier = Modifier.testTag("library_book_title_input")
            )
            GlassTextField(
                value = author,
                onValueChange = { author = it.take(LibraryLimits.MAX_AUTHOR_LEN); errorMsg = null },
                label = if (isHindi) "लेखक *" else "Author *",
                singleLine = true,
                modifier = Modifier.testTag("library_book_author_input")
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassTextField(
                    value = category,
                    onValueChange = { category = it.take(LibraryLimits.MAX_CATEGORY_LEN) },
                    label = if (isHindi) "विषय / श्रेणी" else "Category / Subject",
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                GlassTextField(
                    value = shelfLocation,
                    onValueChange = { shelfLocation = it.take(LibraryLimits.MAX_SHELF_LEN) },
                    label = if (isHindi) "अलमारी / रैक" else "Shelf Location",
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassTextField(
                    value = isbn,
                    onValueChange = { isbn = it.take(LibraryLimits.MAX_ISBN_LEN) },
                    label = "ISBN",
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                GlassTextField(
                    value = priceRupeesText,
                    onValueChange = { priceRupeesText = it; errorMsg = null },
                    label = if (isHindi) "मूल्य (₹)" else "Price (₹)",
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassTextField(
                    value = publisher,
                    onValueChange = { publisher = it.take(LibraryLimits.MAX_PUBLISHER_LEN) },
                    label = if (isHindi) "प्रकाशक" else "Publisher",
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                GlassTextField(
                    value = edition,
                    onValueChange = { edition = it.take(LibraryLimits.MAX_EDITION_LEN) },
                    label = if (isHindi) "संस्करण" else "Edition",
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassTextField(
                    value = language,
                    onValueChange = { language = it.take(LibraryLimits.MAX_LANGUAGE_LEN) },
                    label = if (isHindi) "भाषा" else "Language",
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            Text(
                text = if (isHindi) {
                    "भौतिक प्रतियाँ (${copies.size} / ${LibraryLimits.MAX_COPIES_PER_BOOK_DOC})"
                } else {
                    "Physical Copies (${copies.size} / ${LibraryLimits.MAX_COPIES_PER_BOOK_DOC})"
                },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassTextField(
                    value = copyAddCountText,
                    onValueChange = { copyAddCountText = it.filter { c -> c.isDigit() }.take(2) },
                    label = if (isHindi) "जोड़ें" else "Qty",
                    singleLine = true,
                    modifier = Modifier.weight(0.6f)
                )
                GlassButton(
                    text = if (isHindi) "अद्वितीय प्रतियाँ बनाएँ" else "Generate Accessions",
                    leadingIcon = Icons.Default.Add,
                    variant = GlassButtonVariant.Secondary,
                    modifier = Modifier
                        .weight(1.4f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("library_generate_copies_button"),
                    onClick = {
                        val qty = copyAddCountText.toIntOrNull()?.coerceIn(1, LibraryLimits.MAX_COPIES_PER_BOOK_DOC) ?: 1
                        val remainingSlots = LibraryLimits.MAX_COPIES_PER_BOOK_DOC - copies.size
                        if (remainingSlots <= 0) {
                            errorMsg = "Maximum ${LibraryLimits.MAX_COPIES_PER_BOOK_DOC} copies per book doc reached."
                            return@GlassButton
                        }
                        val alreadyInForm = copies.map { LibraryAccessionEngine.normalizeAccession(it.accessionNumber) }.toSet()
                        val (gen, next) = LibraryAccessionEngine.generateUniqueAccessions(
                            prefix = settings.accessionPrefix,
                            startNumber = nextSeqPreview,
                            count = minOf(qty, remainingSlots),
                            usedNormalizedAccessions = usedByOtherRecords + alreadyInForm
                        )
                        nextSeqPreview = next
                        val today = LibraryDateEngine.todayIsoIst()
                        copies = copies + gen.map { acc ->
                            LibraryCopyRecord(accessionNumber = acc, status = LibraryCopyStatus.AVAILABLE, addedDateIso = today)
                        }
                        errorMsg = null
                    }
                )
            }

            copies.forEachIndexed { idx, copy ->
                val isIssued = copy.status == LibraryCopyStatus.ISSUED || copy.currentLoanId.isNotBlank()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GlassTextField(
                        value = copy.accessionNumber,
                        onValueChange = { newVal ->
                            if (!isIssued) {
                                copies = copies.toMutableList().also {
                                    it[idx] = copy.copy(accessionNumber = newVal.take(LibraryLimits.MAX_ACCESSION_LEN))
                                }
                                errorMsg = null
                            }
                        },
                        label = "#${idx + 1} ${copy.status.labelEn}",
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    if (!isIssued && copies.size > 1) {
                        IconButton(
                            onClick = {
                                copies = copies.toMutableList().also { it.removeAt(idx) }
                            },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Remove copy ${copy.accessionNumber}",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            if (errorMsg != null) {
                StatusMessageBox(
                    tone = StatusMessageTone.DANGER,
                    title = if (isHindi) "त्रुटि" else "Check Input",
                    message = errorMsg!!
                )
            }
        }
    }
}

/**
 * Bulk CSV Catalog Import Dialog with UTF-8 BOM, Hindi, quoted-comma support, idempotent re-import,
 * and automatic 50-copy batch splitting.
 */
@Composable
fun LibraryCsvImportDialog(
    viewModel: SchoolViewModel,
    isHindi: Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var rawCsvText by remember { mutableStateOf("") }
    var preview by remember { mutableStateOf<LibraryCsvImportPreview?>(null) }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            val loaded = PdfExportHelper.readTextFromUri(context, uri)
            if (loaded != null) {
                rawCsvText = loaded
                preview = viewModel.previewLibraryCatalogCsv(loaded)
                statusMsg = null
            } else {
                statusMsg = if (isHindi) "CSV फ़ाइल पढ़ी नहीं जा सकी।" else "Could not read selected CSV file."
            }
        }
    }

    val sampleCsv = remember {
        "title,author,accession_number,publisher,edition,isbn,language,category,shelf_location,price_rupees,copies\n" +
            "Panchatantra Stories,Vishnu Sharma,LIB-1001,NCERT,2025,9788174501234,Hindi,Stories,Rack A-1,120,1\n" +
            "Basic Mathematics,R.D. Sharma,,Dhanpat Rai,2026,,English,Mathematics,Rack B-2,350,3"
    }

    val currentPreview = preview
    GlassDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Default.UploadFile,
        title = if (isHindi) "CSV से पुस्तकें इम्पोर्ट करें" else "Bulk Import Catalog (CSV)",
        subtitle = if (isHindi) {
            "UTF-8, हिंदी व दोबारा इम्पोर्ट पर सुरक्षित"
        } else {
            "Supports BOM, Hindi & quotes • Re-importing existing accession numbers skips safely"
        },
        confirmLabel = if (currentPreview != null && currentPreview.hasValidRows) {
            if (isHindi) "इम्पोर्ट करें (${currentPreview.addedCopiesCount})" else "Import ${currentPreview.addedCopiesCount} Copy/Copies"
        } else {
            if (isHindi) "पूर्वावलोकन देखें" else "Preview CSV"
        },
        confirmTestTag = "library_csv_confirm_button",
        onConfirm = {
            val p = preview
            if (p != null && p.hasValidRows) {
                viewModel.commitLibraryCatalogCsv(p) { ok, err ->
                    if (ok) onDismiss() else statusMsg = err
                }
            } else if (rawCsvText.isNotBlank()) {
                preview = viewModel.previewLibraryCatalogCsv(rawCsvText)
            } else {
                statusMsg = if (isHindi) "कृपया पहले CSV चुनें या पेस्ट करें।" else "Choose a CSV file or paste CSV rows first."
            }
        },
        dismissLabel = if (isHindi) "बंद करें" else "Close",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassButton(
                    text = if (isHindi) "CSV फ़ाइल चुनें" else "Pick CSV File",
                    leadingIcon = Icons.Default.UploadFile,
                    variant = GlassButtonVariant.Secondary,
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp),
                    onClick = { filePicker.launch("text/*") }
                )
                GlassButton(
                    text = if (isHindi) "नमूना भरें" else "Load Sample",
                    variant = GlassButtonVariant.Text,
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp),
                    onClick = {
                        rawCsvText = sampleCsv
                        preview = viewModel.previewLibraryCatalogCsv(sampleCsv)
                        statusMsg = null
                    }
                )
            }

            GlassTextField(
                value = rawCsvText,
                onValueChange = {
                    rawCsvText = it
                    preview = if (it.isBlank()) null else viewModel.previewLibraryCatalogCsv(it)
                },
                label = if (isHindi) "CSV डेटा यहाँ पेस्ट या संपादित करें" else "Paste or inspect CSV rows",
                singleLine = false,
                modifier = Modifier.fillMaxWidth().testTag("library_csv_input")
            )

            preview?.let { p ->
                StatusMessageBox(
                    tone = if (p.errors.isEmpty()) StatusMessageTone.SUCCESS else StatusMessageTone.WARNING,
                    title = if (isHindi) "इम्पोर्ट पूर्वावलोकन" else "Import Preview",
                    message = buildString {
                        append("Books affected: ${p.booksToUpsert.size} • New copies: ${p.addedCopiesCount}")
                        if (p.skippedExistingAccessionsCount > 0) {
                            append(" • Skipped existing: ${p.skippedExistingAccessionsCount}")
                        }
                        if (p.overflowSplitBooksCount > 0) {
                            append(" • Split batches (>50 copies): ${p.overflowSplitBooksCount}")
                        }
                        if (p.errors.isNotEmpty()) {
                            append("\nRow issues (${p.errors.size}): ")
                            append(p.errors.take(4).joinToString("; ") { "Row ${it.rowNumber}: ${it.message}" })
                        }
                    }
                )
            }

            if (statusMsg != null) {
                StatusMessageBox(
                    tone = StatusMessageTone.DANGER,
                    title = if (isHindi) "त्रुटि" else "Error",
                    message = statusMsg!!
                )
            }
        }
    }
}

/**
 * Configurable Library Rules & Fine Settings Dialog (conservative defaults — Fines OFF by default).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LibrarySettingsDialog(
    settings: LibrarySettingsRecord,
    isHindi: Boolean,
    onSave: (LibrarySettingsRecord) -> Unit,
    onDismiss: () -> Unit
) {
    var studentLoanDays by remember(settings) { mutableStateOf(settings.studentLoanDays.toString()) }
    var staffLoanDays by remember(settings) { mutableStateOf(settings.staffLoanDays.toString()) }
    var studentMaxBooks by remember(settings) { mutableStateOf(settings.studentMaxBooks.toString()) }
    var staffMaxBooks by remember(settings) { mutableStateOf(settings.staffMaxBooks.toString()) }
    var maxRenewals by remember(settings) { mutableStateOf(settings.maxRenewals.toString()) }
    var allowRenewWhenOverdue by remember(settings) { mutableStateOf(settings.allowRenewWhenOverdue) }

    var finesEnabled by remember(settings) { mutableStateOf(settings.finesEnabled) }
    var lateFinePerDayRs by remember(settings) { mutableStateOf((settings.lateFinePerDayPaise / 100L).toString()) }
    var fineGraceDays by remember(settings) { mutableStateOf(settings.fineGraceDays.toString()) }
    var fineCapRs by remember(settings) { mutableStateOf((settings.fineCapPerBookPaise / 100L).toString()) }

    var damagedMode by remember(settings) { mutableStateOf(settings.damagedChargeMode) }
    var damagedPercent by remember(settings) { mutableStateOf(settings.damagedChargePercent.toString()) }
    var damagedFixedRs by remember(settings) { mutableStateOf((settings.damagedFixedChargePaise / 100L).toString()) }
    var lostMode by remember(settings) { mutableStateOf(settings.lostChargeMode) }
    var lostPercent by remember(settings) { mutableStateOf(settings.lostChargePercent.toString()) }
    var lostFixedRs by remember(settings) { mutableStateOf((settings.lostFixedChargePaise / 100L).toString()) }
    var roundingMode by remember(settings) { mutableStateOf(settings.roundingMode) }

    var accessionPrefix by remember(settings) { mutableStateOf(settings.accessionPrefix) }
    var nextAccNumber by remember(settings) { mutableStateOf(settings.nextAccessionNumber.toString()) }

    GlassDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Default.Tune,
        title = if (isHindi) "पुस्तकालय नियम व सेटिंग्स" else "Library Rules & Settings",
        subtitle = if (isHindi) "सभी सीमाएँ और जुर्माने विद्यालय-अनुकूल हैं" else "All limits and fines are configurable per school",
        confirmLabel = if (isHindi) "नियम सहेजें" else "Save Settings",
        confirmTestTag = "library_settings_save_button",
        onConfirm = {
            val updated = settings.copy(
                accessionPrefix = accessionPrefix.trim().ifBlank { "LIB-" },
                nextAccessionNumber = nextAccNumber.toIntOrNull()?.coerceAtLeast(1) ?: settings.nextAccessionNumber,
                studentLoanDays = studentLoanDays.toIntOrNull() ?: settings.studentLoanDays,
                staffLoanDays = staffLoanDays.toIntOrNull() ?: settings.staffLoanDays,
                studentMaxBooks = studentMaxBooks.toIntOrNull() ?: settings.studentMaxBooks,
                staffMaxBooks = staffMaxBooks.toIntOrNull() ?: settings.staffMaxBooks,
                maxRenewals = maxRenewals.toIntOrNull() ?: settings.maxRenewals,
                allowRenewWhenOverdue = allowRenewWhenOverdue,
                finesEnabled = finesEnabled,
                lateFinePerDayPaise = (LibraryMoneyFormat.parseRupeesToPaise(lateFinePerDayRs) ?: 0L),
                fineGraceDays = fineGraceDays.toIntOrNull() ?: 0,
                fineCapPerBookPaise = (LibraryMoneyFormat.parseRupeesToPaise(fineCapRs) ?: 0L),
                damagedChargeMode = damagedMode,
                damagedChargePercent = damagedPercent.toIntOrNull() ?: 50,
                damagedFixedChargePaise = (LibraryMoneyFormat.parseRupeesToPaise(damagedFixedRs) ?: 0L),
                lostChargeMode = lostMode,
                lostChargePercent = lostPercent.toIntOrNull() ?: 100,
                lostFixedChargePaise = (LibraryMoneyFormat.parseRupeesToPaise(lostFixedRs) ?: 0L),
                roundingMode = roundingMode
            ).sanitized()
            onSave(updated)
        },
        dismissLabel = if (isHindi) "रद्द करें" else "Cancel",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassTextField(
                    value = accessionPrefix,
                    onValueChange = { accessionPrefix = it.take(LibraryLimits.MAX_ACCESSION_PREFIX_LEN) },
                    label = if (isHindi) "परिग्रहण उपसर्ग" else "Accession Prefix",
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                GlassTextField(
                    value = nextAccNumber,
                    onValueChange = { nextAccNumber = it.filter { c -> c.isDigit() } },
                    label = if (isHindi) "अगली संख्या" else "Next Number",
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassTextField(
                    value = studentLoanDays,
                    onValueChange = { studentLoanDays = it.filter { c -> c.isDigit() } },
                    label = if (isHindi) "छात्र अवधि (दिन)" else "Student Days",
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                GlassTextField(
                    value = staffLoanDays,
                    onValueChange = { staffLoanDays = it.filter { c -> c.isDigit() } },
                    label = if (isHindi) "स्टाफ अवधि (दिन)" else "Staff Days",
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassTextField(
                    value = studentMaxBooks,
                    onValueChange = { studentMaxBooks = it.filter { c -> c.isDigit() } },
                    label = if (isHindi) "छात्र सीमा" else "Student Max Books",
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                GlassTextField(
                    value = staffMaxBooks,
                    onValueChange = { staffMaxBooks = it.filter { c -> c.isDigit() } },
                    label = if (isHindi) "स्टाफ सीमा" else "Staff Max Books",
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            GlassTextField(
                value = maxRenewals,
                onValueChange = { maxRenewals = it.filter { c -> c.isDigit() } },
                label = if (isHindi) "अधिकतम नवीनीकरण" else "Max Renewals",
                singleLine = true
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isHindi) "अतिदेय होने पर भी नवीनीकरण दें" else "Allow Renew When Overdue",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Switch(checked = allowRenewWhenOverdue, onCheckedChange = { allowRenewWhenOverdue = it })
            }

            HorizontalDivider()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isHindi) "जुर्माना नियम सक्षम करें" else "Enable Library Fines",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isHindi) "डिफ़ॉल्ट रूप से बंद (₹0)" else "OFF by default (₹0)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = finesEnabled,
                    onCheckedChange = { finesEnabled = it },
                    modifier = Modifier.testTag("library_settings_fines_switch")
                )
            }

            if (finesEnabled) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassTextField(
                        value = lateFinePerDayRs,
                        onValueChange = { lateFinePerDayRs = it },
                        label = if (isHindi) "विलंब/दिन (₹)" else "Late Fine/Day (₹)",
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    GlassTextField(
                        value = fineGraceDays,
                        onValueChange = { fineGraceDays = it.filter { c -> c.isDigit() } },
                        label = if (isHindi) "छूट दिन" else "Grace Days",
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    GlassTextField(
                        value = fineCapRs,
                        onValueChange = { fineCapRs = it },
                        label = if (isHindi) "अधिकतम (₹)" else "Max Cap (₹)",
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text(
                    text = if (isHindi) "क्षतिग्रस्त पुस्तक शुल्क" else "Damaged Book Charge",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LibraryChargeMode.entries.forEach { mode ->
                        GlassChip(
                            selected = damagedMode == mode,
                            label = if (isHindi) mode.labelHi else mode.labelEn,
                            onClick = { damagedMode = mode }
                        )
                    }
                }
                if (damagedMode == LibraryChargeMode.PERCENT_OF_PRICE) {
                    GlassTextField(
                        value = damagedPercent,
                        onValueChange = { damagedPercent = it.filter { c -> c.isDigit() } },
                        label = if (isHindi) "पुस्तक मूल्य का %" else "% of Book Price",
                        singleLine = true
                    )
                } else {
                    GlassTextField(
                        value = damagedFixedRs,
                        onValueChange = { damagedFixedRs = it },
                        label = if (isHindi) "निश्चित शुल्क (₹)" else "Fixed Charge (₹)",
                        singleLine = true
                    )
                }

                Text(
                    text = if (isHindi) "गुम पुस्तक शुल्क" else "Lost Book Charge",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LibraryChargeMode.entries.forEach { mode ->
                        GlassChip(
                            selected = lostMode == mode,
                            label = if (isHindi) mode.labelHi else mode.labelEn,
                            onClick = { lostMode = mode }
                        )
                    }
                }
                if (lostMode == LibraryChargeMode.PERCENT_OF_PRICE) {
                    GlassTextField(
                        value = lostPercent,
                        onValueChange = { lostPercent = it.filter { c -> c.isDigit() } },
                        label = if (isHindi) "पुस्तक मूल्य का %" else "% of Book Price",
                        singleLine = true
                    )
                } else {
                    GlassTextField(
                        value = lostFixedRs,
                        onValueChange = { lostFixedRs = it },
                        label = if (isHindi) "निश्चित शुल्क (₹)" else "Fixed Charge (₹)",
                        singleLine = true
                    )
                }

                Text(
                    text = if (isHindi) "राउंडिंग नियम (शुल्क नीति के समान)" else "Fine Rounding Rule (matches Fee Policy)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FeeRoundingMode.entries.forEach { rm ->
                        GlassChip(
                            selected = roundingMode == rm,
                            label = rm.labelEn,
                            onClick = { roundingMode = rm }
                        )
                    }
                }
            }
        }
    }
}

/**
 * Return Book Dialog with Condition (`GOOD` / `DAMAGED` / `LOST`), live fine calculation,
 * and option to collect into CashBook now, record as Pending Due, or Waive.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LibraryReturnBookDialog(
    loan: LibraryLoanRecord,
    bookPricePaise: Long,
    settings: LibrarySettingsRecord,
    canCollectFineToCashBook: Boolean,
    isHindi: Boolean,
    onConfirmReturn: (
        condition: LibraryReturnCondition,
        fineAction: LibraryFineActionMode,
        paymentMode: PaymentMode,
        fineNote: String
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val todayIso = remember { LibraryDateEngine.todayIsoIst() }
    var condition by remember { mutableStateOf(LibraryReturnCondition.GOOD) }
    val breakdown = remember(loan, bookPricePaise, condition, settings, todayIso) {
        LibraryPolicyEngine.calculateReturnFine(
            loan = loan,
            bookPricePaise = bookPricePaise,
            returnDateIso = todayIso,
            returnCondition = condition,
            settings = settings
        )
    }
    var fineAction by remember(breakdown.finalRoundedPaise, canCollectFineToCashBook) {
        mutableStateOf(
            when {
                breakdown.finalRoundedPaise <= 0L -> LibraryFineActionMode.RECORD_PENDING
                loan.borrowerType == LibraryBorrowerType.STUDENT && canCollectFineToCashBook -> LibraryFineActionMode.COLLECT_NOW
                loan.borrowerType == LibraryBorrowerType.STAFF -> LibraryFineActionMode.COLLECT_NOW
                else -> LibraryFineActionMode.RECORD_PENDING
            }
        )
    }
    var paymentMode by remember { mutableStateOf(PaymentMode.CASH) }
    var note by remember { mutableStateOf("") }

    GlassDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Default.AutoStories,
        title = if (isHindi) "पुस्तक वापसी" else "Return Library Book",
        subtitle = "${loan.bookTitle} [${loan.accessionNumber}] • ${loan.borrowerName}",
        confirmLabel = if (isHindi) "वापसी दर्ज करें" else "Confirm Return",
        confirmTestTag = "library_return_confirm_button",
        onConfirm = { onConfirmReturn(condition, fineAction, paymentMode, note) },
        dismissLabel = if (isHindi) "रद्द करें" else "Cancel",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = if (isHindi) "पुस्तक की स्थिति चुनें:" else "Book Return Condition:",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LibraryReturnCondition.entries.forEach { cond ->
                    GlassChip(
                        selected = condition == cond,
                        label = if (isHindi) cond.labelHi else cond.labelEn,
                        onClick = { condition = cond }
                    )
                }
            }

            StatusMessageBox(
                tone = if (breakdown.finalRoundedPaise > 0L) StatusMessageTone.WARNING else StatusMessageTone.SUCCESS,
                title = if (isHindi) {
                    "देय जुर्माना: ${LibraryMoneyFormat.formatPaise(breakdown.finalRoundedPaise)}"
                } else {
                    "Calculated Fine: ${LibraryMoneyFormat.formatPaise(breakdown.finalRoundedPaise)}"
                },
                message = buildString {
                    append("Overdue: ${breakdown.overdueDays} day(s)")
                    if (breakdown.billableLateDays > 0) {
                        append(" (billable: ${breakdown.billableLateDays}d -> ${LibraryMoneyFormat.formatPaise(breakdown.lateFineAfterCapPaise)})")
                    }
                    if (breakdown.conditionChargePaise > 0L) {
                        append(" • Condition charge: ${LibraryMoneyFormat.formatPaise(breakdown.conditionChargePaise)}")
                    }
                }
            )

            if (breakdown.finalRoundedPaise > 0L) {
                Text(
                    text = if (isHindi) "जुर्माना निपटान विकल्प:" else "Fine Action:",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (loan.borrowerType == LibraryBorrowerType.STAFF || canCollectFineToCashBook) {
                        GlassChip(
                            selected = fineAction == LibraryFineActionMode.COLLECT_NOW,
                            label = if (loan.borrowerType == LibraryBorrowerType.STUDENT) {
                                if (isHindi) "अभी CashBook में जमा करें" else "Collect Now (CashBook)"
                            } else {
                                if (isHindi) "भुगतान हुआ" else "Mark Paid Now"
                            },
                            onClick = { fineAction = LibraryFineActionMode.COLLECT_NOW }
                        )
                    }
                    GlassChip(
                        selected = fineAction == LibraryFineActionMode.RECORD_PENDING,
                        label = if (isHindi) "बकाया दर्ज करें" else "Record as Pending Due",
                        onClick = { fineAction = LibraryFineActionMode.RECORD_PENDING }
                    )
                    GlassChip(
                        selected = fineAction == LibraryFineActionMode.WAIVE,
                        label = if (isHindi) "माफ़ करें" else "Waive Fine",
                        onClick = { fineAction = LibraryFineActionMode.WAIVE }
                    )
                }
                if (fineAction == LibraryFineActionMode.COLLECT_NOW && loan.borrowerType == LibraryBorrowerType.STUDENT) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(PaymentMode.CASH, PaymentMode.UPI, PaymentMode.CHEQUE, PaymentMode.OTHER).forEach { pm ->
                            GlassChip(
                                selected = paymentMode == pm,
                                label = pm.label,
                                onClick = { paymentMode = pm }
                            )
                        }
                    }
                }
            }

            GlassTextField(
                value = note,
                onValueChange = { note = it.take(120) },
                label = if (isHindi) "टिप्पणी (वैकल्पिक)" else "Note (optional)",
                singleLine = true
            )
        }
    }
}

/**
 * Settle Pending Library Fine Dialog (Owner, Principal, Librarian with fees:edit, or Fee Clerk).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LibrarySettleFineDialog(
    loan: LibraryLoanRecord,
    canCollectToCashBook: Boolean,
    canWaive: Boolean,
    isHindi: Boolean,
    onSettle: (waive: Boolean, paymentMode: PaymentMode, note: String) -> Unit,
    onDismiss: () -> Unit
) {
    var waive by remember { mutableStateOf(false) }
    var paymentMode by remember { mutableStateOf(PaymentMode.CASH) }
    var note by remember { mutableStateOf("") }

    GlassDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Default.CurrencyRupee,
        title = if (isHindi) "बकाया पुस्तकालय जुर्माना" else "Settle Library Fine",
        subtitle = "${loan.borrowerName} • ${loan.bookTitle} [${loan.accessionNumber}]",
        confirmLabel = if (waive) {
            if (isHindi) "जुर्माना माफ़ करें" else "Waive Fine"
        } else {
            if (isHindi) "भुगतान दर्ज करें (${LibraryMoneyFormat.formatPaise(loan.fineDuePaise)})"
            else "Collect ${LibraryMoneyFormat.formatPaise(loan.fineDuePaise)}"
        },
        confirmTestTag = "library_settle_fine_confirm_button",
        onConfirm = { onSettle(waive, paymentMode, note) },
        dismissLabel = if (isHindi) "रद्द करें" else "Cancel",
        onDismiss = onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (loan.borrowerType == LibraryBorrowerType.STAFF || canCollectToCashBook) {
                    GlassChip(
                        selected = !waive,
                        label = if (loan.borrowerType == LibraryBorrowerType.STUDENT) {
                            if (isHindi) "CashBook में जमा करें" else "Collect to CashBook"
                        } else {
                            if (isHindi) "भुगतान दर्ज करें" else "Mark Paid"
                        },
                        onClick = { waive = false }
                    )
                }
                if (canWaive) {
                    GlassChip(
                        selected = waive,
                        label = if (isHindi) "माफ़ करें" else "Waive Fine",
                        onClick = { waive = true }
                    )
                }
            }
            if (!waive && loan.borrowerType == LibraryBorrowerType.STUDENT) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(PaymentMode.CASH, PaymentMode.UPI, PaymentMode.CHEQUE, PaymentMode.OTHER).forEach { pm ->
                        GlassChip(
                            selected = paymentMode == pm,
                            label = pm.label,
                            onClick = { paymentMode = pm }
                        )
                    }
                }
            }
            GlassTextField(
                value = note,
                onValueChange = { note = it.take(120) },
                label = if (isHindi) "टिप्पणी" else "Note",
                singleLine = true
            )
        }
    }
}

/**
 * Borrower History Dialog (Student or Staff): shows held books, past returns, and pending dues.
 */
@Composable
fun LibraryBorrowerHistoryDialog(
    borrowerName: String,
    borrowerSubtitle: String,
    loans: List<LibraryLoanRecord>,
    isHindi: Boolean,
    onDismiss: () -> Unit
) {
    val openLoans = loans.filter { it.isOpen }
    val historyLoans = loans.filterNot { it.isOpen }
    val pendingPaise = loans.filter { it.hasPendingFine }.sumOf { it.fineDuePaise }

    GlassDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Default.History,
        title = borrowerName,
        subtitle = borrowerSubtitle,
        confirmLabel = if (isHindi) "बंद करें" else "Close",
        onConfirm = onDismiss,
        dismissLabel = if (isHindi) "वापस" else "Back",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (pendingPaise > 0L) {
                StatusMessageBox(
                    tone = StatusMessageTone.WARNING,
                    title = if (isHindi) "बकाया जुर्माना: ${LibraryMoneyFormat.formatPaise(pendingPaise)}" else "Pending Fines: ${LibraryMoneyFormat.formatPaise(pendingPaise)}",
                    message = if (isHindi) "नीचे दिए गए रिकॉर्ड देखें।" else "Settle from the Hub Pending Fines list."
                )
            }
            Text(
                text = if (isHindi) "वर्तमान में जारी (${openLoans.size})" else "Currently Held (${openLoans.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            if (openLoans.isEmpty()) {
                Text(
                    text = if (isHindi) "कोई पुस्तक जारी नहीं है।" else "No books currently issued.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                openLoans.forEach { loan ->
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(loan.bookTitle, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${loan.accessionNumber} • ${if (isHindi) "जारी" else "Issued"} ${com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(loan.issueDateIso, isHindi)} • ${if (isHindi) "देय" else "Due"} ${com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(loan.dueDateIso, isHindi)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            Text(
                text = if (isHindi) "पिछला इतिहास (${historyLoans.size})" else "Past History (${historyLoans.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            historyLoans.take(25).forEach { loan ->
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(loan.bookTitle, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            val retDisplay = if (loan.returnDateIso.isBlank()) "-" else com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(loan.returnDateIso, isHindi)
                            Text(
                                "${loan.accessionNumber} • Returned $retDisplay",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusChip(
                            text = if (isHindi) loan.status.labelHi else loan.status.labelEn,
                            tone = if (loan.status.wireValue == "RETURNED") StatusMessageTone.SUCCESS else StatusMessageTone.WARNING
                        )
                    }
                }
            }
        }
    }
}
