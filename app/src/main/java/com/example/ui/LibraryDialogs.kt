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
import com.example.domain.i18n.suiteUiStr
import com.example.domain.i18n.suiteUiFmt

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
        val pricePaise = existingBook?.pricePaise ?: 0L
        mutableStateOf(
            if (pricePaise > 0L) {
                if (pricePaise % 100L == 0L) {
                    (pricePaise / 100L).toString()
                } else {
                    "${pricePaise / 100L}.${(pricePaise % 100L).toString().padStart(2, '0')}"
                }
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
            suiteUiStr(isHindi, "पुस्तक संपादित करें", "Edit Library Book")
        } else {
            suiteUiStr(isHindi, "नई पुस्तक जोड़ें", "Add Library Book")
        },
        subtitle = suiteUiFmt(isHindi, "अधिकतम {0} प्रतियाँ • परिग्रहण संख्या अद्वितीय रहती है", "Up to {0} copies • Accession numbers are unique & never reused", LibraryLimits.MAX_COPIES_PER_BOOK_DOC),
        confirmLabel = suiteUiStr(isHindi, "सहेजें", "Save Book"),
        confirmTestTag = "library_book_save_button",
        onConfirm = {
            val cleanTitle = title.trim()
            val cleanAuthor = author.trim()
            if (cleanTitle.isBlank()) {
                errorMsg = suiteUiStr(isHindi, "पुस्तक का नाम आवश्यक है।", "Book title is required.")
                return@GlassDialog
            }
            if (cleanTitle.length > LibraryLimits.MAX_TITLE_LEN) {
                errorMsg = "Title must be <= ${LibraryLimits.MAX_TITLE_LEN} characters."
                return@GlassDialog
            }
            if (cleanAuthor.isBlank()) {
                errorMsg = suiteUiStr(isHindi, "लेखक का नाम आवश्यक है।", "Author name is required.")
                return@GlassDialog
            }
            val parsedPrice = if (priceRupeesText.isBlank()) 0L else {
                LibraryMoneyFormat.parseRupeesToPaise(priceRupeesText) ?: run {
                    errorMsg = suiteUiStr(isHindi, "सही मूल्य दर्ज करें (उदा. 150 या 150.50)।", "Enter a valid price in ₹ (e.g. 150 or 150.50).")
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
        dismissLabel = suiteUiStr(isHindi, "रद्द करें", "Cancel"),
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (duplicateWarnings.isNotEmpty()) {
                val warnNames = duplicateWarnings.take(2).joinToString(", ") {
                    "${it.existingTitle} (${it.existingAuthor})"
                }
                StatusMessageBox(
                    tone = StatusMessageTone.WARNING,
                    icon = Icons.Default.WarningAmber,
                    title = suiteUiStr(isHindi, "समान पुस्तक पहले से मौजूद हो सकती है", "Possible Duplicate Title / ISBN"),
                    message = warnNames
                )
            }

            GlassTextField(
                value = title,
                onValueChange = { title = it.take(LibraryLimits.MAX_TITLE_LEN); errorMsg = null },
                label = suiteUiStr(isHindi, "पुस्तक का शीर्षक *", "Book Title *"),
                singleLine = true,
                modifier = Modifier.testTag("library_book_title_input")
            )
            GlassTextField(
                value = author,
                onValueChange = { author = it.take(LibraryLimits.MAX_AUTHOR_LEN); errorMsg = null },
                label = suiteUiStr(isHindi, "लेखक *", "Author *"),
                singleLine = true,
                modifier = Modifier.testTag("library_book_author_input")
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassTextField(
                    value = category,
                    onValueChange = { category = it.take(LibraryLimits.MAX_CATEGORY_LEN) },
                    label = suiteUiStr(isHindi, "विषय / श्रेणी", "Category / Subject"),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                GlassTextField(
                    value = shelfLocation,
                    onValueChange = { shelfLocation = it.take(LibraryLimits.MAX_SHELF_LEN) },
                    label = suiteUiStr(isHindi, "अलमारी / रैक", "Shelf Location"),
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
                    label = suiteUiStr(isHindi, "मूल्य (₹)", "Price (₹)"),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassTextField(
                    value = publisher,
                    onValueChange = { publisher = it.take(LibraryLimits.MAX_PUBLISHER_LEN) },
                    label = suiteUiStr(isHindi, "प्रकाशक", "Publisher"),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                GlassTextField(
                    value = edition,
                    onValueChange = { edition = it.take(LibraryLimits.MAX_EDITION_LEN) },
                    label = suiteUiStr(isHindi, "संस्करण", "Edition"),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassTextField(
                    value = language,
                    onValueChange = { language = it.take(LibraryLimits.MAX_LANGUAGE_LEN) },
                    label = suiteUiStr(isHindi, "भाषा", "Language"),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            Text(
                text = suiteUiFmt(isHindi, "भौतिक प्रतियाँ ({0} / {1})", "Physical Copies ({0} / {1})", copies.size, LibraryLimits.MAX_COPIES_PER_BOOK_DOC),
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
                    label = suiteUiStr(isHindi, "जोड़ें", "Qty"),
                    singleLine = true,
                    modifier = Modifier.weight(0.6f)
                )
                GlassButton(
                    text = suiteUiStr(isHindi, "अद्वितीय प्रतियाँ बनाएँ", "Generate Accessions"),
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
                                contentDescription = p10Fmt(isHindi, "प्रति {0} हटाएँ", "Remove copy {0}", copy.accessionNumber),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            errorMsg?.let { err ->
                StatusMessageBox(
                    tone = StatusMessageTone.DANGER,
                    title = suiteUiStr(isHindi, "त्रुटि", "Check Input"),
                    message = err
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
                statusMsg = suiteUiStr(isHindi, "CSV फ़ाइल पढ़ी नहीं जा सकी।", "Could not read selected CSV file.")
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
        title = suiteUiStr(isHindi, "CSV से पुस्तकें इम्पोर्ट करें", "Bulk Import Catalog (CSV)"),
        subtitle = suiteUiStr(isHindi, "UTF-8, हिंदी व दोबारा इम्पोर्ट पर सुरक्षित", "Supports BOM, Hindi & quotes • Re-importing existing accession numbers skips safely"),
        confirmLabel = if (currentPreview != null && currentPreview.hasValidRows) {
            suiteUiFmt(isHindi, "इम्पोर्ट करें ({0})", "Import {0} Copy/Copies", currentPreview.addedCopiesCount)
        } else {
            suiteUiStr(isHindi, "पूर्वावलोकन देखें", "Preview CSV")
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
                statusMsg = suiteUiStr(isHindi, "कृपया पहले CSV चुनें या पेस्ट करें।", "Choose a CSV file or paste CSV rows first.")
            }
        },
        dismissLabel = suiteUiStr(isHindi, "बंद करें", "Close"),
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassButton(
                    text = suiteUiStr(isHindi, "CSV फ़ाइल चुनें", "Pick CSV File"),
                    leadingIcon = Icons.Default.UploadFile,
                    variant = GlassButtonVariant.Secondary,
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp),
                    onClick = { filePicker.launch("text/*") }
                )
                GlassButton(
                    text = suiteUiStr(isHindi, "नमूना भरें", "Load Sample"),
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
                label = suiteUiStr(isHindi, "CSV डेटा यहाँ पेस्ट या संपादित करें", "Paste or inspect CSV rows"),
                singleLine = false,
                modifier = Modifier.fillMaxWidth().testTag("library_csv_input")
            )

            preview?.let { p ->
                StatusMessageBox(
                    tone = if (p.errors.isEmpty()) StatusMessageTone.SUCCESS else StatusMessageTone.WARNING,
                    title = suiteUiStr(isHindi, "इम्पोर्ट पूर्वावलोकन", "Import Preview"),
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

            statusMsg?.let { err ->
                StatusMessageBox(
                    tone = StatusMessageTone.DANGER,
                    title = suiteUiStr(isHindi, "त्रुटि", "Error"),
                    message = err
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
        title = suiteUiStr(isHindi, "पुस्तकालय नियम व सेटिंग्स", "Library Rules & Settings"),
        subtitle = suiteUiStr(isHindi, "सभी सीमाएँ और जुर्माने विद्यालय-अनुकूल हैं", "All limits and fines are configurable per school"),
        confirmLabel = suiteUiStr(isHindi, "नियम सहेजें", "Save Settings"),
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
        dismissLabel = suiteUiStr(isHindi, "रद्द करें", "Cancel"),
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassTextField(
                    value = accessionPrefix,
                    onValueChange = { accessionPrefix = it.take(LibraryLimits.MAX_ACCESSION_PREFIX_LEN) },
                    label = suiteUiStr(isHindi, "परिग्रहण उपसर्ग", "Accession Prefix"),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                GlassTextField(
                    value = nextAccNumber,
                    onValueChange = { nextAccNumber = it.filter { c -> c.isDigit() } },
                    label = suiteUiStr(isHindi, "अगली संख्या", "Next Number"),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassTextField(
                    value = studentLoanDays,
                    onValueChange = { studentLoanDays = it.filter { c -> c.isDigit() } },
                    label = suiteUiStr(isHindi, "छात्र अवधि (दिन)", "Student Days"),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                GlassTextField(
                    value = staffLoanDays,
                    onValueChange = { staffLoanDays = it.filter { c -> c.isDigit() } },
                    label = suiteUiStr(isHindi, "स्टाफ अवधि (दिन)", "Staff Days"),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassTextField(
                    value = studentMaxBooks,
                    onValueChange = { studentMaxBooks = it.filter { c -> c.isDigit() } },
                    label = suiteUiStr(isHindi, "छात्र सीमा", "Student Max Books"),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                GlassTextField(
                    value = staffMaxBooks,
                    onValueChange = { staffMaxBooks = it.filter { c -> c.isDigit() } },
                    label = suiteUiStr(isHindi, "स्टाफ सीमा", "Staff Max Books"),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            GlassTextField(
                value = maxRenewals,
                onValueChange = { maxRenewals = it.filter { c -> c.isDigit() } },
                label = suiteUiStr(isHindi, "अधिकतम नवीनीकरण", "Max Renewals"),
                singleLine = true
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = suiteUiStr(isHindi, "अतिदेय होने पर भी नवीनीकरण दें", "Allow Renew When Overdue"),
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
                        text = suiteUiStr(isHindi, "जुर्माना नियम सक्षम करें", "Enable Library Fines"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = suiteUiStr(isHindi, "डिफ़ॉल्ट रूप से बंद (₹0)", "OFF by default (₹0)"),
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
                        label = suiteUiStr(isHindi, "विलंब/दिन (₹)", "Late Fine/Day (₹)"),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    GlassTextField(
                        value = fineGraceDays,
                        onValueChange = { fineGraceDays = it.filter { c -> c.isDigit() } },
                        label = suiteUiStr(isHindi, "छूट दिन", "Grace Days"),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    GlassTextField(
                        value = fineCapRs,
                        onValueChange = { fineCapRs = it },
                        label = suiteUiStr(isHindi, "अधिकतम (₹)", "Max Cap (₹)"),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text(
                    text = suiteUiStr(isHindi, "क्षतिग्रस्त पुस्तक शुल्क", "Damaged Book Charge"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LibraryChargeMode.entries.forEach { mode ->
                        GlassChip(
                            selected = damagedMode == mode,
                            label = suiteUiStr(isHindi, mode.labelHi, mode.labelEn),
                            onClick = { damagedMode = mode }
                        )
                    }
                }
                if (damagedMode == LibraryChargeMode.PERCENT_OF_PRICE) {
                    GlassTextField(
                        value = damagedPercent,
                        onValueChange = { damagedPercent = it.filter { c -> c.isDigit() } },
                        label = suiteUiStr(isHindi, "पुस्तक मूल्य का %", "% of Book Price"),
                        singleLine = true
                    )
                } else {
                    GlassTextField(
                        value = damagedFixedRs,
                        onValueChange = { damagedFixedRs = it },
                        label = suiteUiStr(isHindi, "निश्चित शुल्क (₹)", "Fixed Charge (₹)"),
                        singleLine = true
                    )
                }

                Text(
                    text = suiteUiStr(isHindi, "गुम पुस्तक शुल्क", "Lost Book Charge"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LibraryChargeMode.entries.forEach { mode ->
                        GlassChip(
                            selected = lostMode == mode,
                            label = suiteUiStr(isHindi, mode.labelHi, mode.labelEn),
                            onClick = { lostMode = mode }
                        )
                    }
                }
                if (lostMode == LibraryChargeMode.PERCENT_OF_PRICE) {
                    GlassTextField(
                        value = lostPercent,
                        onValueChange = { lostPercent = it.filter { c -> c.isDigit() } },
                        label = suiteUiStr(isHindi, "पुस्तक मूल्य का %", "% of Book Price"),
                        singleLine = true
                    )
                } else {
                    GlassTextField(
                        value = lostFixedRs,
                        onValueChange = { lostFixedRs = it },
                        label = suiteUiStr(isHindi, "निश्चित शुल्क (₹)", "Fixed Charge (₹)"),
                        singleLine = true
                    )
                }

                Text(
                    text = suiteUiStr(isHindi, "राउंडिंग नियम (शुल्क नीति के समान)", "Fine Rounding Rule (matches Fee Policy)"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FeeRoundingMode.entries.forEach { rm ->
                        GlassChip(
                            selected = roundingMode == rm,
                            label = suiteUiStr(isHindi, rm.labelHi, rm.labelEn),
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
        title = suiteUiStr(isHindi, "पुस्तक वापसी", "Return Library Book"),
        subtitle = "${loan.bookTitle} [${loan.accessionNumber}] • ${loan.borrowerName}",
        confirmLabel = suiteUiStr(isHindi, "वापसी दर्ज करें", "Confirm Return"),
        confirmTestTag = "library_return_confirm_button",
        onConfirm = { onConfirmReturn(condition, fineAction, paymentMode, note) },
        dismissLabel = suiteUiStr(isHindi, "रद्द करें", "Cancel"),
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = suiteUiStr(isHindi, "पुस्तक की स्थिति चुनें:", "Book Return Condition:"),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LibraryReturnCondition.entries.forEach { cond ->
                    GlassChip(
                        selected = condition == cond,
                        label = suiteUiStr(isHindi, cond.labelHi, cond.labelEn),
                        onClick = { condition = cond }
                    )
                }
            }

            StatusMessageBox(
                tone = if (breakdown.finalRoundedPaise > 0L) StatusMessageTone.WARNING else StatusMessageTone.SUCCESS,
                title = suiteUiFmt(isHindi, "देय जुर्माना: {0}", "Calculated Fine: {0}", LibraryMoneyFormat.formatPaise(breakdown.finalRoundedPaise)),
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
                    text = suiteUiStr(isHindi, "जुर्माना निपटान विकल्प:", "Fine Action:"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (loan.borrowerType == LibraryBorrowerType.STAFF || canCollectFineToCashBook) {
                        GlassChip(
                            selected = fineAction == LibraryFineActionMode.COLLECT_NOW,
                            label = if (loan.borrowerType == LibraryBorrowerType.STUDENT) {
                                suiteUiStr(isHindi, "अभी CashBook में जमा करें", "Collect Now (CashBook)")
                            } else {
                                suiteUiStr(isHindi, "भुगतान हुआ", "Mark Paid Now")
                            },
                            onClick = { fineAction = LibraryFineActionMode.COLLECT_NOW }
                        )
                    }
                    GlassChip(
                        selected = fineAction == LibraryFineActionMode.RECORD_PENDING,
                        label = suiteUiStr(isHindi, "बकाया दर्ज करें", "Record as Pending Due"),
                        onClick = { fineAction = LibraryFineActionMode.RECORD_PENDING }
                    )
                    GlassChip(
                        selected = fineAction == LibraryFineActionMode.WAIVE,
                        label = suiteUiStr(isHindi, "माफ़ करें", "Waive Fine"),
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
                label = suiteUiStr(isHindi, "टिप्पणी (वैकल्पिक)", "Note (optional)"),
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
        title = suiteUiStr(isHindi, "बकाया पुस्तकालय जुर्माना", "Settle Library Fine"),
        subtitle = "${loan.borrowerName} • ${loan.bookTitle} [${loan.accessionNumber}]",
        confirmLabel = if (waive) {
            suiteUiStr(isHindi, "जुर्माना माफ़ करें", "Waive Fine")
        } else {
            suiteUiFmt(isHindi, "भुगतान दर्ज करें ({0})", "Collect {0}", LibraryMoneyFormat.formatPaise(loan.fineDuePaise))
        },
        confirmTestTag = "library_settle_fine_confirm_button",
        onConfirm = { onSettle(waive, paymentMode, note) },
        dismissLabel = suiteUiStr(isHindi, "रद्द करें", "Cancel"),
        onDismiss = onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (loan.borrowerType == LibraryBorrowerType.STAFF || canCollectToCashBook) {
                    GlassChip(
                        selected = !waive,
                        label = if (loan.borrowerType == LibraryBorrowerType.STUDENT) {
                            suiteUiStr(isHindi, "CashBook में जमा करें", "Collect to CashBook")
                        } else {
                            suiteUiStr(isHindi, "भुगतान दर्ज करें", "Mark Paid")
                        },
                        onClick = { waive = false }
                    )
                }
                if (canWaive) {
                    GlassChip(
                        selected = waive,
                        label = suiteUiStr(isHindi, "माफ़ करें", "Waive Fine"),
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
                label = suiteUiStr(isHindi, "टिप्पणी", "Note"),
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
        confirmLabel = suiteUiStr(isHindi, "बंद करें", "Close"),
        onConfirm = onDismiss,
        dismissLabel = suiteUiStr(isHindi, "वापस", "Back"),
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (pendingPaise > 0L) {
                StatusMessageBox(
                    tone = StatusMessageTone.WARNING,
                    title = suiteUiFmt(isHindi, "बकाया जुर्माना: {0}", "Pending Fines: {0}", LibraryMoneyFormat.formatPaise(pendingPaise)),
                    message = suiteUiStr(isHindi, "नीचे दिए गए रिकॉर्ड देखें।", "Settle from the Hub Pending Fines list.")
                )
            }
            Text(
                text = suiteUiFmt(isHindi, "वर्तमान में जारी ({0})", "Currently Held ({0})", openLoans.size),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            if (openLoans.isEmpty()) {
                Text(
                    text = suiteUiStr(isHindi, "कोई पुस्तक जारी नहीं है।", "No books currently issued."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                openLoans.forEach { loan ->
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(loan.bookTitle, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${loan.accessionNumber} • ${suiteUiStr(isHindi, "जारी", "Issued")} ${com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(loan.issueDateIso, isHindi)} • ${suiteUiStr(isHindi, "देय", "Due")} ${com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(loan.dueDateIso, isHindi)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            Text(
                text = suiteUiFmt(isHindi, "पिछला इतिहास ({0})", "Past History ({0})", historyLoans.size),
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
                            text = suiteUiStr(isHindi, loan.status.labelHi, loan.status.labelEn),
                            tone = if (loan.status.wireValue == "RETURNED") StatusMessageTone.SUCCESS else StatusMessageTone.WARNING
                        )
                    }
                }
            }
        }
    }
}
