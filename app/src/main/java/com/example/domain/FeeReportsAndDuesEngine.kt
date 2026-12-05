package com.example.domain

import com.example.data.StudentEntity
import java.util.Locale

// ============================================================================
// REPORTS, PHONE NORMALISATION, SEND QUEUE & FEE REGISTER ENGINE
// ============================================================================

object PhoneNormalizer {
    /**
     * Normalises an Indian mobile number to `+91XXXXXXXXXX` (and `91XXXXXXXXXX` for `wa.me` links).
     * Accepts:
     * - `9839100001` (10 digits starting with 6, 7, 8, or 9)
     * - `09839100001` (11 digits with leading 0)
     * - `919839100001` or `+91 98391-00001` (12 digits starting with 91)
     * Rejects empty, <10 digits, >12 digits, or invalid leading digit.
     */
    fun normalizeIndianMobile(raw: String?): PhoneValidationResult {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) {
            return PhoneValidationResult.Invalid("Mobile number is missing")
        }
        val digitsOnly = trimmed.filter { it.isDigit() }
        val tenDigits = when {
            digitsOnly.length == 10 -> digitsOnly
            digitsOnly.length == 11 && digitsOnly.startsWith("0") -> digitsOnly.substring(1)
            digitsOnly.length == 12 && digitsOnly.startsWith("91") -> digitsOnly.substring(2)
            digitsOnly.length == 13 && digitsOnly.startsWith("091") -> digitsOnly.substring(3)
            else -> return PhoneValidationResult.Invalid("Must be a 10-digit Indian mobile number (found ${digitsOnly.length} digits)")
        }
        if (tenDigits.first() !in charArrayOf('6', '7', '8', '9')) {
            return PhoneValidationResult.Invalid("Indian mobile number must start with 6, 7, 8, or 9")
        }
        return PhoneValidationResult.Valid(
            e164WithPlus = "+91$tenDigits",
            waMeDigits = "91$tenDigits",
            tenDigitNational = tenDigits
        )
    }

    fun buildWaMeLink(waMeDigits: String, messageText: String): String {
        val encoded = buildPercentEncodedText(messageText)
        return "https://wa.me/$waMeDigits?text=$encoded"
    }

    private fun buildPercentEncodedText(input: String): String {
        val bytes = input.toByteArray(Charsets.UTF_8)
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            val ch = b.toInt() and 0xFF
            val isUnreserved = (ch in 'A'.code..'Z'.code) ||
                (ch in 'a'.code..'z'.code) ||
                (ch in '0'.code..'9'.code) ||
                ch == '-'.code || ch == '_'.code || ch == '.'.code || ch == '~'.code
            if (isUnreserved) {
                sb.append(ch.toChar())
            } else {
                sb.append('%')
                sb.append(String.format(Locale.US, "%02X", ch))
            }
        }
        return sb.toString()
    }
}

object FeeReportsAndQueueEngine {

    fun buildDayCollectionRegister(
        receipts: List<FeeReceiptRecord>,
        schoolId: String,
        session: String,
        startDateIso: String,
        endDateIso: String
    ): DayCollectionRegisterSummary {
        val inRange = receipts.filter { rcp ->
            rcp.schoolId == schoolId &&
                rcp.session.equals(session, ignoreCase = true) &&
                LeaveSubDateUtils.isDateWithinRange(rcp.receiptDateIso, startDateIso, endDateIso)
        }.sortedWith(compareBy<FeeReceiptRecord> { it.receiptDateIso }.thenBy { it.sequenceNo })

        val active = inRange.filter { !it.isCancelled }
        val cancelled = inRange.filter { it.isCancelled }

        val byMode = PaymentMode.entries.associateWith { mode ->
            active.filter { it.paymentMode == mode }.sumOf { it.amountPaid }
        }

        return DayCollectionRegisterSummary(
            startDateIso = startDateIso,
            endDateIso = endDateIso,
            activeReceipts = active,
            cancelledReceipts = cancelled,
            totalByMode = byMode,
            totalGrossBeforeConcession = active.sumOf { it.totalBeforeConcession },
            totalConcessionGiven = active.sumOf { it.concessionAmount },
            totalNetCollected = active.sumOf { it.amountPaid }
        )
    }

    fun buildDuesList(
        studentsWithDocIds: List<Pair<String, StudentEntity>>,
        schoolDocId: String,
        schoolName: String,
        structure: FeeStructureConfig,
        overridesByStudentDocId: Map<String, StudentFeeOverride>,
        receipts: List<FeeReceiptRecord>,
        classNameFilter: String? = null,
        sectionFilter: String? = null,
        monthFilter: String? = null,
        feeHeadFilter: FeeHeadType? = null,
        minimumDueAmount: Int = 1,
        includeLeftStudents: Boolean = false,
        routes: List<TransportRouteRecord> = emptyList(),
        aliasSet: NameAliasSet = NameAliasSet.EMPTY
    ): List<StudentDuesListRow> {
        val receiptsByStudent = receipts.groupBy { it.studentId }
        return studentsWithDocIds
            .filter { (_, st) ->
                st.session.equals(structure.session, ignoreCase = true) &&
                    !st.isArchived &&
                    (includeLeftStudents || st.isActiveStatus) &&
                    (classNameFilter.isNullOrBlank() || aliasSet.classesMatch(st.className, classNameFilter)) &&
                    (sectionFilter.isNullOrBlank() || aliasSet.sectionsMatch(st.section, sectionFilter, st.className))
            }
            .mapNotNull { (stuDocId, student) ->
                val account = FeeCollectionEngine.computeStudentFeeAccount(
                    structure = structure,
                    student = student,
                    studentDocId = stuDocId,
                    override = overridesByStudentDocId[stuDocId],
                    receiptsForStudent = receiptsByStudent[stuDocId].orEmpty(),
                    routes = routes,
                    aliasSet = aliasSet
                )
                val matchingCells = account.allCells.filter { cell ->
                    cell.remainingDue > 0 &&
                        (monthFilter.isNullOrBlank() || cell.monthCode.equals(monthFilter, ignoreCase = true)) &&
                        (feeHeadFilter == null || cell.headType == feeHeadFilter)
                }
                val totalDue = matchingCells.sumOf { it.remainingDue }
                if (totalDue < minimumDueAmount.coerceAtLeast(1)) return@mapNotNull null

                val breakdowns = matchingCells.map { cell ->
                    StudentDueCellBreakdown(
                        monthCode = cell.monthCode,
                        headType = cell.headType,
                        label = cell.label,
                        dueAmount = cell.remainingDue
                    )
                }
                val dueByHead = FeeHeadType.entries.associateWith { h ->
                    matchingCells.filter { it.headType == h }.sumOf { it.remainingDue }
                }.filterValues { it > 0 }
                val dueMonths = matchingCells.map { SessionMonthCode.shortLabelFor(it.monthCode) }.distinct()

                StudentDuesListRow(
                    schoolDocId = schoolDocId,
                    schoolName = schoolName,
                    studentDocId = stuDocId,
                    student = student,
                    dueBreakdowns = breakdowns,
                    dueByHead = dueByHead,
                    dueMonths = dueMonths,
                    totalDueAmount = totalDue
                )
            }
            .sortedWith(
                compareBy<StudentDuesListRow> { it.student.className.lowercase(Locale.US) }
                    .thenBy { it.student.section.uppercase(Locale.US) }
                    .thenBy { it.student.rollNo }
            )
    }

    fun buildDuesListCsv(rows: List<StudentDuesListRow>, session: String): String {
        fun esc(v: String): String {
            val clean = v.replace("\"", "\"\"")
            return if (clean.contains(',') || clean.contains('"') || clean.contains('\n')) "\"$clean\"" else clean
        }
        val sb = StringBuilder()
        sb.appendLine("School,Session,Class,Section,Roll No,Admission No,Student Name,Guardian Name,Mobile,Due Months,Previous Session Due,Tuition Due,Transport Due,Exam Due,Total Due (Rs)")
        for (r in rows) {
            val prevDue = r.dueByHead[FeeHeadType.PREVIOUS_SESSION_DUE] ?: 0
            val tuitionDue = r.dueByHead[FeeHeadType.TUITION] ?: 0
            val transportDue = r.dueByHead[FeeHeadType.TRANSPORT] ?: 0
            val examDue = FeeHeadType.examHeads.sumOf { r.dueByHead[it] ?: 0 }
            sb.appendLine(
                listOf(
                    esc(r.schoolName),
                    esc(session),
                    esc(r.student.className),
                    esc(r.student.section),
                    r.student.rollNo.toString(),
                    esc(r.student.admNo),
                    esc(r.student.name),
                    esc(r.student.fatherName.ifBlank { r.student.motherName }),
                    esc(r.student.mobile),
                    esc(r.dueMonths.joinToString(" ")),
                    prevDue.toString(),
                    tuitionDue.toString(),
                    transportDue.toString(),
                    examDue.toString(),
                    r.totalDueAmount.toString()
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    fun buildConcessionReport(
        receipts: List<FeeReceiptRecord>,
        schoolId: String,
        session: String,
        startDateIso: String? = null,
        endDateIso: String? = null
    ): List<ConcessionReportRow> {
        return receipts
            .filter { rcp ->
                !rcp.isCancelled &&
                    rcp.schoolId == schoolId &&
                    rcp.session.equals(session, ignoreCase = true) &&
                    rcp.concessionAmount > 0 &&
                    (startDateIso.isNullOrBlank() || endDateIso.isNullOrBlank() ||
                        LeaveSubDateUtils.isDateWithinRange(rcp.receiptDateIso, startDateIso, endDateIso))
            }
            .sortedWith(compareByDescending<FeeReceiptRecord> { it.receiptDateIso }.thenByDescending { it.sequenceNo })
            .map { rcp ->
                ConcessionReportRow(
                    receiptId = rcp.id,
                    receiptNumber = rcp.receiptNumber,
                    receiptDateIso = rcp.receiptDateIso,
                    studentName = rcp.studentName,
                    studentAdmNo = rcp.studentAdmNo,
                    className = rcp.className,
                    section = rcp.section,
                    totalBeforeConcession = rcp.totalBeforeConcession,
                    concessionAmount = rcp.concessionAmount,
                    concessionMode = rcp.concessionMode,
                    concessionScope = rcp.concessionScope,
                    remark = rcp.concessionRemark,
                    givenByName = rcp.concessionGivenByName.ifBlank { rcp.receivedByName },
                    approvedByAdminName = rcp.concessionApprovedByAdminName
                )
            }
    }

    fun buildOptionalItemSalesReport(
        receipts: List<FeeReceiptRecord>,
        schoolId: String,
        session: String,
        startDateIso: String? = null,
        endDateIso: String? = null
    ): List<OptionalItemSalesRow> {
        val activeReceipts = receipts.filter { rcp ->
            !rcp.isCancelled &&
                rcp.schoolId == schoolId &&
                rcp.session.equals(session, ignoreCase = true) &&
                (startDateIso.isNullOrBlank() || endDateIso.isNullOrBlank() ||
                    LeaveSubDateUtils.isDateWithinRange(rcp.receiptDateIso, startDateIso, endDateIso))
        }

        data class Acc(
            val key: String,
            val name: String,
            var qty: Int = 0,
            var gross: Int = 0,
            var netPaid: Int = 0,
            val receiptIds: MutableSet<String> = mutableSetOf()
        )

        val map = linkedMapOf<String, Acc>()
        for (rcp in activeReceipts) {
            for (line in rcp.lineItems) {
                if (line.lineType != FeeLineItemType.OPTIONAL_ITEM && line.lineType != FeeLineItemType.CUSTOM_CHARGE) continue
                val cleanDisplayName = line.title.substringBeforeLast(" (").trim().ifBlank { line.title }
                val key = line.catalogueItemId.ifBlank { cleanDisplayName.lowercase(Locale.US) }
                val acc = map.getOrPut(key) { Acc(key = key, name = cleanDisplayName) }
                acc.qty += line.quantity
                acc.gross += line.lineGrossAmount
                acc.netPaid += line.paidAllocated
                acc.receiptIds.add(rcp.id)
            }
        }
        return map.values.map { acc ->
            OptionalItemSalesRow(
                itemKey = acc.key,
                itemName = acc.name,
                totalQuantitySold = acc.qty,
                totalGrossAmount = acc.gross,
                totalNetCollected = acc.netPaid,
                receiptCount = acc.receiptIds.size
            )
        }.sortedByDescending { it.totalGrossAmount }
    }

    /**
     * Fills `{guardian}`, `{student}`, `{class}`, `{amount}`, `{months}`, `{school}` in a message template.
     */
    fun fillMessageTemplate(
        template: String,
        guardianName: String,
        studentName: String,
        classSection: String,
        amountRs: Int,
        monthsText: String,
        schoolName: String
    ): String {
        val safeGuardian = guardianName.trim().ifBlank { "Parent/Guardian" }
        val safeMonths = monthsText.trim().ifBlank { "current session" }
        return template
            .replace("{guardian}", safeGuardian, ignoreCase = true)
            .replace("{student}", studentName.trim(), ignoreCase = true)
            .replace("{class}", classSection.trim(), ignoreCase = true)
            .replace("{amount}", amountRs.toString(), ignoreCase = true)
            .replace("{months}", safeMonths, ignoreCase = true)
            .replace("{school}", schoolName.trim(), ignoreCase = true)
    }

    /**
     * Builds the WhatsApp/SMS Send Queue rows with +91 phone normalisation, prefilled template text,
     * `wa.me` URL, and duplicate-prevention sent log matching.
     */
    fun buildSendQueue(
        duesRows: List<StudentDuesListRow>,
        schoolName: String,
        templates: FeeMessageTemplates,
        messageType: FeeMessageType = FeeMessageType.FEE_DUE_REMINDER,
        customGeneralText: String = "",
        contextDateOrMonthKey: String,
        sentLogs: List<FeeMessageSentLog>,
        showPendingOnly: Boolean = false
    ): List<SendQueueGuardianRow> {
        val sentByKey = sentLogs
            .filter { it.messageType == messageType }
            .associateBy { "${it.studentId}|${it.contextKey}" }

        return duesRows.mapNotNull { row ->
            val st = row.student
            val guardian = st.fatherName.ifBlank { st.motherName }.ifBlank { "Guardian" }
            val rawMobile = st.mobile.ifBlank { st.secondMobile }
            val phoneVal = PhoneNormalizer.normalizeIndianMobile(rawMobile)
            val classSec = "${st.className}-${st.section}"
            val monthsStr = row.dueMonths.joinToString(", ").ifBlank { "Pending Months" }

            val rawTemplate = when (messageType) {
                FeeMessageType.FEE_DUE_REMINDER -> templates.feeDueTemplate
                FeeMessageType.FEE_RECEIPT -> templates.feeReceiptTemplate
                FeeMessageType.GENERAL -> customGeneralText.ifBlank { templates.generalTemplate }
                FeeMessageType.TRANSPORT_DUE_REMINDER -> templates.transportDueTemplate
            }

            val msgText = fillMessageTemplate(
                template = rawTemplate,
                guardianName = guardian,
                studentName = st.name,
                classSection = classSec,
                amountRs = row.totalDueAmount,
                monthsText = monthsStr,
                schoolName = schoolName
            )

            val contextKey = "${messageType.wireValue}_${contextDateOrMonthKey}_${row.totalDueAmount}"
            val existingSent = sentByKey["${row.studentDocId}|$contextKey"]
            if (showPendingOnly && existingSent != null) return@mapNotNull null

            val waUrl = (phoneVal as? PhoneValidationResult.Valid)?.let { valid ->
                PhoneNormalizer.buildWaMeLink(valid.waMeDigits, msgText)
            }

            SendQueueGuardianRow(
                schoolDocId = row.schoolDocId,
                schoolName = schoolName,
                studentDocId = row.studentDocId,
                student = st,
                guardianName = guardian,
                rawMobile = rawMobile,
                phoneValidation = phoneVal,
                dueAmount = row.totalDueAmount,
                dueMonthsSummary = monthsStr,
                messageType = messageType,
                contextKey = contextKey,
                messageText = msgText,
                waMeUrl = waUrl,
                sentLog = existingSent
            )
        }
    }

    // =========================================================================
    // TASK R1: SCHOOL-WIDE FEE REGISTER (FILTERING, LIVE PHONE JOIN & TOTALS)
    // =========================================================================

    fun classifyFeeType(lineItem: FeeReceiptLineItem): FeeRegisterTypeFilter {
        val headUpper = lineItem.headKey.trim().uppercase(Locale.US)
        return when {
            headUpper == FeeHeadType.TUITION.key -> FeeRegisterTypeFilter.TUITION
            headUpper == FeeHeadType.TRANSPORT.key -> FeeRegisterTypeFilter.TRANSPORT
            else -> FeeRegisterTypeFilter.OTHER
        }
    }

    fun receiptFeeTypes(receipt: FeeReceiptRecord): Set<FeeRegisterTypeFilter> {
        if (receipt.lineItems.isEmpty()) return setOf(FeeRegisterTypeFilter.OTHER)
        return receipt.lineItems.mapTo(linkedSetOf()) { classifyFeeType(it) }
    }

    fun matchesFeeTypeFilter(receipt: FeeReceiptRecord, filter: FeeRegisterTypeFilter): Boolean {
        if (filter == FeeRegisterTypeFilter.ALL) return true
        return filter in receiptFeeTypes(receipt)
    }

    fun resolveDatePresetBounds(
        preset: FeeRegisterDatePreset,
        todayIso: String,
        customFromDateIso: String? = null,
        customToDateIso: String? = null
    ): Pair<String?, String?> {
        val cleanToday = todayIso.trim().takeIf { LeaveSubDateUtils.isValidIsoDate(it) }
            ?: LeaveSubDateUtils.todayIso()
        return when (preset) {
            FeeRegisterDatePreset.ALL_DATES -> null to null
            FeeRegisterDatePreset.TODAY -> cleanToday to cleanToday
            FeeRegisterDatePreset.THIS_WEEK -> {
                val (mon, sun) = LeaveSubDateUtils.weekDateRangeFor(cleanToday)
                mon to sun
            }
            FeeRegisterDatePreset.THIS_MONTH -> {
                val ym = LeaveSubDateUtils.monthPrefix(cleanToday)
                val firstDay = "$ym-01"
                val year = ym.substringBefore("-").toIntOrNull() ?: 2026
                val month = ym.substringAfter("-").toIntOrNull() ?: 4
                val cal = java.util.GregorianCalendar(year, (month - 1).coerceIn(0, 11), 1)
                val maxDay = cal.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)
                val lastDay = String.format(Locale.US, "%s-%02d", ym, maxDay)
                firstDay to lastDay
            }
            FeeRegisterDatePreset.CUSTOM_RANGE -> {
                val f = customFromDateIso?.trim()?.takeIf { LeaveSubDateUtils.isValidIsoDate(it) }
                val t = customToDateIso?.trim()?.takeIf { LeaveSubDateUtils.isValidIsoDate(it) }
                f to t
            }
        }
    }

    /**
     * Builds the school-wide Fee Register list and footer totals from already-loaded [receipts]
     * and [entityLookup] (zero new Firestore reads).
     *
     * Phone search joins `receipt.studentId` to the CURRENT active student record via [EntityLookup]:
     * - If the student is removed or archived, phone search does not match, while search by
     *   receipt number, student name, admission no, father name, or amount continues to work.
     * - Footer totals (`activeCount`, `totalNetCollected`, `cancelledCount`, `totalCancelledAmount`,
     *   `totalByMode`, `totalGrossBeforeConcession`, `totalConcessionGiven`) use the exact same
     *   active-only summation rules as [buildDayCollectionRegister] and `CashBookEngine.computeDaySummary`
     *   (cancelled receipts are excluded from `totalNetCollected`).
     */
    fun buildFeeRegister(
        receipts: List<FeeReceiptRecord>,
        schoolId: String,
        session: String? = null,
        allSessions: Boolean = false,
        datePreset: FeeRegisterDatePreset = FeeRegisterDatePreset.ALL_DATES,
        fromDateIso: String? = null,
        toDateIso: String? = null,
        todayIso: String = LeaveSubDateUtils.todayIso(),
        classNameFilter: String? = null,
        paymentModeFilter: PaymentMode? = null,
        statusFilter: FeeRegisterStatusFilter = FeeRegisterStatusFilter.ALL,
        feeTypeFilter: FeeRegisterTypeFilter = FeeRegisterTypeFilter.ALL,
        studentIdFilter: String? = null,
        searchQuery: String = "",
        entityLookup: EntityLookup = EntityLookup.EMPTY
    ): FeeRegisterSummary {
        val (effectiveFrom, effectiveTo) = resolveDatePresetBounds(
            preset = datePreset,
            todayIso = todayIso,
            customFromDateIso = fromDateIso,
            customToDateIso = toDateIso
        )
        val cleanClass = classNameFilter?.trim().orEmpty()
        val cleanStudentId = studentIdFilter?.trim().orEmpty()
        val qRaw = searchQuery.trim()
        val qLower = qRaw.lowercase(Locale.US)
        val qDigits = qRaw.filter { it.isDigit() }
        val aliasSet = entityLookup.aliasSet

        val matchedRows = receipts
            .asSequence()
            .filter { rcp ->
                if (rcp.schoolId != schoolId) return@filter false
                if (!allSessions && !session.isNullOrBlank() && !rcp.session.equals(session, ignoreCase = true)) {
                    return@filter false
                }
                if (effectiveFrom != null && rcp.receiptDateIso < effectiveFrom) return@filter false
                if (effectiveTo != null && rcp.receiptDateIso > effectiveTo) return@filter false
                if (paymentModeFilter != null && rcp.paymentMode != paymentModeFilter) return@filter false
                val matchesStatus = when (statusFilter) {
                    FeeRegisterStatusFilter.ALL -> true
                    FeeRegisterStatusFilter.ACTIVE_ONLY -> !rcp.isCancelled
                    FeeRegisterStatusFilter.CANCELLED_ONLY -> rcp.isCancelled
                }
                if (!matchesStatus) return@filter false
                if (!matchesFeeTypeFilter(rcp, feeTypeFilter)) return@filter false
                if (cleanStudentId.isNotEmpty() && rcp.studentId != cleanStudentId) return@filter false
                true
            }
            .mapNotNull { rcp ->
                val resolved = if (rcp.studentId.isNotBlank()) {
                    entityLookup.resolveStudent(
                        studentIdOrKey = rcp.studentId,
                        storedName = rcp.studentName,
                        storedClassName = rcp.className,
                        storedSection = rcp.section,
                        storedRollNo = rcp.rollNo,
                        storedAdmNo = rcp.studentAdmNo,
                        storedGuardianName = rcp.fatherName,
                        schoolDocId = rcp.schoolId,
                        session = rcp.session
                    )
                } else null

                val liveStudent = resolved?.student?.takeIf { !resolved.isRemoved && !it.isArchived }
                val effectiveClassName = resolved?.className?.ifBlank { rcp.className } ?: rcp.className
                val effectiveSection = resolved?.section?.ifBlank { rcp.section } ?: rcp.section

                if (cleanClass.isNotEmpty()) {
                    val classMatches = rcp.className.equals(cleanClass, ignoreCase = true) ||
                        effectiveClassName.equals(cleanClass, ignoreCase = true) ||
                        aliasSet.classesMatch(rcp.className, cleanClass) ||
                        aliasSet.classesMatch(effectiveClassName, cleanClass)
                    if (!classMatches) return@mapNotNull null
                }

                val livePhones = if (liveStudent != null) {
                    listOf(liveStudent.mobile.trim(), liveStudent.secondMobile.trim())
                        .filter { it.isNotEmpty() }
                        .distinct()
                } else {
                    emptyList()
                }
                val liveFather = liveStudent?.fatherName?.trim().orEmpty()
                val displayStudentName = resolved?.displayNameWithStatus?.ifBlank { rcp.studentName } ?: rcp.studentName
                val displayFatherName = liveFather.ifBlank { rcp.fatherName }
                val displayClassSection = resolved?.classSectionLabel?.ifBlank {
                    if (effectiveSection.isNotBlank()) "$effectiveClassName - $effectiveSection" else effectiveClassName
                } ?: if (rcp.section.isNotBlank()) "${rcp.className} - ${rcp.section}" else rcp.className

                if (qLower.isNotEmpty()) {
                    val numberMatch = rcp.receiptNumber.lowercase(Locale.US).contains(qLower)
                    val nameMatch = rcp.studentName.lowercase(Locale.US).contains(qLower) ||
                        (resolved?.name?.lowercase(Locale.US)?.contains(qLower) == true)
                    val admMatch = rcp.studentAdmNo.lowercase(Locale.US).contains(qLower) ||
                        (resolved?.admNo?.lowercase(Locale.US)?.contains(qLower) == true)
                    val fatherMatch = rcp.fatherName.lowercase(Locale.US).contains(qLower) ||
                        (liveFather.isNotEmpty() && liveFather.lowercase(Locale.US).contains(qLower))
                    val phoneMatch = livePhones.any { rawPhone ->
                        val pLower = rawPhone.lowercase(Locale.US)
                        val pDigits = rawPhone.filter { it.isDigit() }
                        pLower.contains(qLower) || (qDigits.length >= 3 && pDigits.contains(qDigits))
                    }
                    val amountPaidStr = rcp.amountPaid.toString()
                    val netAmountStr = rcp.netPayableAmount.toString()
                    val grossAmountStr = rcp.totalBeforeConcession.toString()
                    val cleanAmountToken = qLower
                        .removePrefix("rs.")
                        .removePrefix("rs")
                        .removePrefix("₹")
                        .replace(",", "")
                        .trim()
                    val amountMatch = cleanAmountToken.isNotEmpty() &&
                        cleanAmountToken.all { it.isDigit() } && (
                            amountPaidStr.contains(cleanAmountToken) ||
                                netAmountStr == cleanAmountToken ||
                                grossAmountStr == cleanAmountToken
                        )

                    if (!numberMatch && !nameMatch && !admMatch && !fatherMatch && !phoneMatch && !amountMatch) {
                        return@mapNotNull null
                    }
                }

                FeeRegisterRow(
                    receipt = rcp,
                    resolvedStudentName = displayStudentName,
                    resolvedClassSection = displayClassSection,
                    resolvedFatherName = displayFatherName,
                    resolvedLivePhone = livePhones.firstOrNull().orEmpty(),
                    feeTypes = receiptFeeTypes(rcp)
                )
            }
            .sortedWith(
                compareByDescending<FeeRegisterRow> { it.receipt.receiptDateIso }
                    .thenByDescending { it.receipt.issuedAtMs }
                    .thenByDescending { it.receipt.sequenceNo }
            )
            .toList()

        val activeRows = matchedRows.filter { !it.receipt.isCancelled }
        val cancelledRows = matchedRows.filter { it.receipt.isCancelled }

        val byMode = PaymentMode.entries.associateWith { mode ->
            activeRows.filter { it.receipt.paymentMode == mode }.sumOf { it.receipt.amountPaid }
        }

        return FeeRegisterSummary(
            rows = matchedRows,
            activeReceipts = activeRows.map { it.receipt },
            cancelledReceipts = cancelledRows.map { it.receipt },
            totalRowCount = matchedRows.size,
            activeCount = activeRows.size,
            cancelledCount = cancelledRows.size,
            totalGrossBeforeConcession = activeRows.sumOf { it.receipt.totalBeforeConcession },
            totalConcessionGiven = activeRows.sumOf { it.receipt.concessionAmount },
            totalNetCollected = activeRows.sumOf { it.receipt.amountPaid },
            totalCancelledAmount = cancelledRows.sumOf { it.receipt.amountPaid },
            totalByMode = byMode,
            effectiveFromDateIso = effectiveFrom,
            effectiveToDateIso = effectiveTo
        )
    }
}
