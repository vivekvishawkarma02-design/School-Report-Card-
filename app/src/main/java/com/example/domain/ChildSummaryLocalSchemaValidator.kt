package com.example.domain

/**
 * Local schema check verifying that a [BuiltChildSummary.payload] satisfies every invariant in
 * `firestore.rules` (`x8` / `isValidChildSummaryPayload`) before sending it over the network.
 */
object ChildSummaryLocalSchemaValidator {

    val REQUIRED_TOP_LEVEL_KEYS = setOf(
        "schemaVersion",
        "orgId",
        "schoolId",
        "schoolDisplayName",
        "childKey",
        "childName",
        "className",
        "section",
        "rollNo",
        "status",
        "readOnlyUntilMs",
        "guardianUids",
        "updatedAtMs",
        "summaryHash",
        "truncated",
        "attendance",
        "fees",
        "results",
        "notices",
        "diary"
    )

    val PROMOTION_OPTIONAL_KEYS = setOf(
        "studentRootId",
        "promotedFromChildKey",
        "promotedToChildKey"
    )

    val OPTIONAL_TOP_LEVEL_KEYS = setOf(
        "photoUrl",
        "nextEvent",
        "transport",
        "curriculum",
        "library",
        "timetable",
        "calendar",
        "lastLinkCode",
        "publishedAtMs"
    ) + PROMOTION_OPTIONAL_KEYS

    val ALLOWED_TOP_LEVEL_KEYS = REQUIRED_TOP_LEVEL_KEYS + OPTIONAL_TOP_LEVEL_KEYS

    data class ValidationResult(
        val valid: Boolean,
        val failureReasonEn: String = "",
        val failureReasonHi: String = ""
    )

    fun validate(
        orgId: String,
        childKey: String,
        payload: Map<String, Any>
    ): ValidationResult {
        val keys = payload.keys
        val missing = REQUIRED_TOP_LEVEL_KEYS - keys
        if (missing.isNotEmpty()) {
            return ValidationResult(
                valid = false,
                failureReasonEn = "Missing required childSummary keys: ${missing.sorted().joinToString(", ")}",
                failureReasonHi = "childSummary में आवश्यक फ़ील्ड अनुपस्थित हैं: ${missing.sorted().joinToString(", ")}"
            )
        }
        val extra = keys - ALLOWED_TOP_LEVEL_KEYS
        if (extra.isNotEmpty()) {
            return ValidationResult(
                valid = false,
                failureReasonEn = "Disallowed top-level keys in childSummary: ${extra.sorted().joinToString(", ")}",
                failureReasonHi = "childSummary में अमान्य फ़ील्ड: ${extra.sorted().joinToString(", ")}"
            )
        }
        for (promoKey in PROMOTION_OPTIONAL_KEYS) {
            if (promoKey in payload) {
                val value = payload[promoKey] as? String
                    ?: return ValidationResult(
                        valid = false,
                        failureReasonEn = "$promoKey must be a String <= 128 chars",
                        failureReasonHi = "$promoKey 128 अक्षरों तक का पाठ होना चाहिए"
                    )
                if (value.length > 128) {
                    return ValidationResult(
                        valid = false,
                        failureReasonEn = "$promoKey length (${value.length}) exceeds 128",
                        failureReasonHi = "$promoKey की लंबाई 128 से अधिक है"
                    )
                }
            }
        }
        if ((payload["schemaVersion"] as? Number)?.toLong() != 1L) {
            return ValidationResult(
                valid = false,
                failureReasonEn = "schemaVersion must be 1",
                failureReasonHi = "schemaVersion 1 होना चाहिए"
            )
        }
        if (payload["orgId"] != orgId) {
            return ValidationResult(
                valid = false,
                failureReasonEn = "payload.orgId does not match active orgId",
                failureReasonHi = "payload.orgId सक्रिय orgId से मेल नहीं खाता"
            )
        }
        if (payload["childKey"] != childKey) {
            return ValidationResult(
                valid = false,
                failureReasonEn = "payload.childKey does not match student doc ID",
                failureReasonHi = "payload.childKey छात्र ID से मेल नहीं खाता"
            )
        }
        val schoolId = payload["schoolId"] as? String
        if (schoolId.isNullOrBlank()) {
            return ValidationResult(
                valid = false,
                failureReasonEn = "payload.schoolId is blank",
                failureReasonHi = "payload.schoolId खाली है"
            )
        }
        val status = payload["status"] as? String
        val readOnlyUntilMs = (payload["readOnlyUntilMs"] as? Number)?.toLong() ?: -1L
        if (status != ChildSummaryContract.STATUS_ACTIVE && status != ChildSummaryContract.STATUS_LEFT) {
            return ValidationResult(
                valid = false,
                failureReasonEn = "Invalid status: $status",
                failureReasonHi = "अमान्य स्थिति: $status"
            )
        }
        if (status == ChildSummaryContract.STATUS_ACTIVE && readOnlyUntilMs != 0L) {
            return ValidationResult(
                valid = false,
                failureReasonEn = "ACTIVE summary requires readOnlyUntilMs == 0",
                failureReasonHi = "ACTIVE सारांश में readOnlyUntilMs == 0 होना चाहिए"
            )
        }
        if (status == ChildSummaryContract.STATUS_LEFT && readOnlyUntilMs <= 0L) {
            return ValidationResult(
                valid = false,
                failureReasonEn = "LEFT summary requires readOnlyUntilMs > 0",
                failureReasonHi = "LEFT सारांश में readOnlyUntilMs > 0 आवश्यक है"
            )
        }
        val guardians = payload["guardianUids"] as? List<*>
        if (guardians == null || guardians.size > ChildSummaryContract.MAX_GUARDIANS_PER_CHILD) {
            return ValidationResult(
                valid = false,
                failureReasonEn = "guardianUids must be a list of at most 4 UIDs",
                failureReasonHi = "guardianUids में अधिकतम 4 UID हो सकते हैं"
            )
        }
        val updatedAtMs = (payload["updatedAtMs"] as? Number)?.toLong() ?: 0L
        if (updatedAtMs < 1577836800000L) {
            return ValidationResult(
                valid = false,
                failureReasonEn = "updatedAtMs ($updatedAtMs) must be >= 1577836800000 (2020-01-01)",
                failureReasonHi = "updatedAtMs ($updatedAtMs) >= 1577836800000 होना चाहिए"
            )
        }
        if ("publishedAtMs" in payload) {
            val publishedAtMs = (payload["publishedAtMs"] as? Number)?.toLong() ?: 0L
            if (publishedAtMs < 1577836800000L) {
                return ValidationResult(
                    valid = false,
                    failureReasonEn = "publishedAtMs ($publishedAtMs) must be >= 1577836800000 (2020-01-01)",
                    failureReasonHi = "publishedAtMs ($publishedAtMs) >= 1577836800000 होना चाहिए"
                )
            }
        }
        val attendance = payload["attendance"] as? Map<*, *>
        if (attendance != null) {
            val extraAtt = attendance.keys.mapNotNull { it as? String }.toSet() - ChildSummaryContract.ALLOWED_ATTENDANCE_KEYS
            if (extraAtt.isNotEmpty()) {
                return ValidationResult(
                    valid = false,
                    failureReasonEn = "Disallowed attendance keys: ${extraAtt.sorted().joinToString(", ")}",
                    failureReasonHi = "attendance में अमान्य फ़ील्ड: ${extraAtt.sorted().joinToString(", ")}"
                )
            }
            val recentDays = attendance["recentDays"] as? List<*>
            if (recentDays != null && recentDays.size > ChildSummaryContract.MAX_ATTENDANCE_RECENT_DAYS) {
                return ValidationResult(
                    valid = false,
                    failureReasonEn = "attendance.recentDays (${recentDays.size}) exceeds ${ChildSummaryContract.MAX_ATTENDANCE_RECENT_DAYS}",
                    failureReasonHi = "attendance.recentDays (${recentDays.size}) सीमा ${ChildSummaryContract.MAX_ATTENDANCE_RECENT_DAYS} से अधिक है"
                )
            }
        }
        val fees = payload["fees"] as? Map<*, *>
        if (fees != null) {
            val extraFees = fees.keys.mapNotNull { it as? String }.toSet() - ChildSummaryContract.ALLOWED_FEES_KEYS
            if (extraFees.isNotEmpty()) {
                return ValidationResult(
                    valid = false,
                    failureReasonEn = "Disallowed fees keys: ${extraFees.sorted().joinToString(", ")}",
                    failureReasonHi = "fees में अमान्य फ़ील्ड: ${extraFees.sorted().joinToString(", ")}"
                )
            }
            val lastReceipts = fees["lastReceipts"] as? List<*>
            if (lastReceipts != null && lastReceipts.size > ChildSummaryContract.MAX_RECENT_RECEIPTS) {
                return ValidationResult(
                    valid = false,
                    failureReasonEn = "fees.lastReceipts (${lastReceipts.size}) exceeds ${ChildSummaryContract.MAX_RECENT_RECEIPTS}",
                    failureReasonHi = "fees.lastReceipts (${lastReceipts.size}) सीमा ${ChildSummaryContract.MAX_RECENT_RECEIPTS} से अधिक है"
                )
            }
            val installments = fees["installments"] as? List<*>
            if (installments != null && installments.size > ChildSummaryContract.MAX_INSTALLMENTS) {
                return ValidationResult(
                    valid = false,
                    failureReasonEn = "fees.installments (${installments.size}) exceeds ${ChildSummaryContract.MAX_INSTALLMENTS}",
                    failureReasonHi = "fees.installments (${installments.size}) सीमा ${ChildSummaryContract.MAX_INSTALLMENTS} से अधिक है"
                )
            }
            val policyNote = fees["policyNote"] as? String
            if (policyNote != null && policyNote.length > ChildSummaryContract.MAX_POLICY_NOTE_CHARS) {
                return ValidationResult(
                    valid = false,
                    failureReasonEn = "fees.policyNote length (${policyNote.length}) exceeds ${ChildSummaryContract.MAX_POLICY_NOTE_CHARS}",
                    failureReasonHi = "fees.policyNote की लंबाई ${ChildSummaryContract.MAX_POLICY_NOTE_CHARS} से अधिक है"
                )
            }
        }
        val results = payload["results"] as? List<*>
        if (results != null && results.size > ChildSummaryContract.MAX_RESULTS) {
            return ValidationResult(
                valid = false,
                failureReasonEn = "results (${results.size}) exceeds ${ChildSummaryContract.MAX_RESULTS}",
                failureReasonHi = "results (${results.size}) सीमा ${ChildSummaryContract.MAX_RESULTS} से अधिक है"
            )
        }
        if ("curriculum" in payload) {
            val curriculum = payload["curriculum"] as? List<*>
                ?: return ValidationResult(
                    valid = false,
                    failureReasonEn = "curriculum must be a list",
                    failureReasonHi = "curriculum एक सूची होनी चाहिए"
                )
            if (curriculum.size > ChildSummaryContract.MAX_CURRICULUM_SUBJECTS) {
                return ValidationResult(
                    valid = false,
                    failureReasonEn = "curriculum (${curriculum.size}) exceeds ${ChildSummaryContract.MAX_CURRICULUM_SUBJECTS}",
                    failureReasonHi = "curriculum (${curriculum.size}) सीमा ${ChildSummaryContract.MAX_CURRICULUM_SUBJECTS} से अधिक है"
                )
            }
            for ((idx, entry) in curriculum.withIndex()) {
                val map = entry as? Map<*, *>
                    ?: return ValidationResult(
                        valid = false,
                        failureReasonEn = "curriculum[$idx] must be a map",
                        failureReasonHi = "curriculum[$idx] अमान्य प्रविष्टि है"
                    )
                val entryKeys = map.keys.mapNotNull { it as? String }.toSet()
                val extraCurr = entryKeys - ChildSummaryContract.ALLOWED_CURRICULUM_ITEM_KEYS
                if (extraCurr.isNotEmpty()) {
                    return ValidationResult(
                        valid = false,
                        failureReasonEn = "Disallowed curriculum[$idx] keys: ${extraCurr.sorted().joinToString(", ")}",
                        failureReasonHi = "curriculum[$idx] में अमान्य फ़ील्ड: ${extraCurr.sorted().joinToString(", ")}"
                    )
                }
                val subj = map["subject"] as? String
                val completed = (map["completedChapters"] as? Number)?.toInt() ?: -1
                val total = (map["totalChapters"] as? Number)?.toInt() ?: -1
                val pct = (map["percentDone"] as? Number)?.toInt() ?: -1
                if (subj.isNullOrBlank() || subj.length > ChildSummaryContract.MAX_CURRICULUM_SUBJECT_CHARS ||
                    completed < 0 || total < 0 || pct !in 0..100
                ) {
                    return ValidationResult(
                        valid = false,
                        failureReasonEn = "Invalid curriculum[$idx] values",
                        failureReasonHi = "curriculum[$idx] में अमान्य मान हैं"
                    )
                }
                val nextTitle = map["nextChapterTitle"] as? String
                if (nextTitle != null && nextTitle.length > ChildSummaryContract.MAX_CURRICULUM_CHAPTER_TITLE_CHARS) {
                    return ValidationResult(
                        valid = false,
                        failureReasonEn = "curriculum[$idx].nextChapterTitle exceeds ${ChildSummaryContract.MAX_CURRICULUM_CHAPTER_TITLE_CHARS}",
                        failureReasonHi = "curriculum[$idx].nextChapterTitle सीमा से अधिक है"
                    )
                }
                val nextEnd = map["nextPlannedEnd"] as? String
                if (nextEnd != null && !CurriculumDateMath.isValidIsoDate(nextEnd)) {
                    return ValidationResult(
                        valid = false,
                        failureReasonEn = "curriculum[$idx].nextPlannedEnd must be yyyy-MM-dd",
                        failureReasonHi = "curriculum[$idx].nextPlannedEnd दिनांक yyyy-MM-dd होना चाहिए"
                    )
                }
            }
        }
        if ("library" in payload) {
            val library = payload["library"] as? Map<*, *>
                ?: return ValidationResult(
                    valid = false,
                    failureReasonEn = "library must be a map",
                    failureReasonHi = "library एक ऑब्जेक्ट होना चाहिए"
                )
            val libKeys = library.keys.mapNotNull { it as? String }.toSet()
            val extraLib = libKeys - ChildSummaryContract.ALLOWED_LIBRARY_KEYS
            if (extraLib.isNotEmpty()) {
                return ValidationResult(
                    valid = false,
                    failureReasonEn = "Disallowed library keys: ${extraLib.sorted().joinToString(", ")}",
                    failureReasonHi = "library में अमान्य फ़ील्ड: ${extraLib.sorted().joinToString(", ")}"
                )
            }
            val openLoans = library["openLoans"] as? List<*>
                ?: return ValidationResult(
                    valid = false,
                    failureReasonEn = "library.openLoans must be a list",
                    failureReasonHi = "library.openLoans एक सूची होनी चाहिए"
                )
            if (openLoans.size > ChildSummaryContract.MAX_LIBRARY_OPEN_LOANS) {
                return ValidationResult(
                    valid = false,
                    failureReasonEn = "library.openLoans (${openLoans.size}) exceeds ${ChildSummaryContract.MAX_LIBRARY_OPEN_LOANS}",
                    failureReasonHi = "library.openLoans (${openLoans.size}) सीमा ${ChildSummaryContract.MAX_LIBRARY_OPEN_LOANS} से अधिक है"
                )
            }
            val openCount = (library["openCount"] as? Number)?.toInt() ?: -1
            val overdueCount = (library["overdueCount"] as? Number)?.toInt() ?: -1
            if (openCount < 0 || overdueCount < 0 || overdueCount > openCount) {
                return ValidationResult(
                    valid = false,
                    failureReasonEn = "library counts invalid (openCount=$openCount, overdueCount=$overdueCount)",
                    failureReasonHi = "library गणना अमान्य है"
                )
            }
            if ("pendingFinePaise" in library) {
                val fine = (library["pendingFinePaise"] as? Number)?.toLong() ?: -1L
                if (fine < 0L || fine > 1_000_000_000L) {
                    return ValidationResult(
                        valid = false,
                        failureReasonEn = "library.pendingFinePaise ($fine) out of range",
                        failureReasonHi = "library.pendingFinePaise ($fine) अमान्य है"
                    )
                }
            }
            for ((idx, loanEntry) in openLoans.withIndex()) {
                val lm = loanEntry as? Map<*, *>
                    ?: return ValidationResult(
                        valid = false,
                        failureReasonEn = "library.openLoans[$idx] must be a map",
                        failureReasonHi = "library.openLoans[$idx] अमान्य प्रविष्टि है"
                    )
                val loanKeys = lm.keys.mapNotNull { it as? String }.toSet()
                val extraLoan = loanKeys - ChildSummaryContract.ALLOWED_LIBRARY_LOAN_KEYS
                if (extraLoan.isNotEmpty()) {
                    return ValidationResult(
                        valid = false,
                        failureReasonEn = "Disallowed library.openLoans[$idx] keys: ${extraLoan.sorted().joinToString(", ")}",
                        failureReasonHi = "library.openLoans[$idx] में अमान्य फ़ील्ड"
                    )
                }
                val title = lm["title"] as? String
                val dueDate = lm["dueDate"] as? String
                val overdue = lm["overdue"] as? Boolean
                if (title.isNullOrBlank() || title.length > ChildSummaryContract.MAX_LIBRARY_BOOK_TITLE_CHARS ||
                    dueDate == null || !LibraryDateEngine.isValidIsoDate(dueDate) || overdue == null
                ) {
                    return ValidationResult(
                        valid = false,
                        failureReasonEn = "Invalid library.openLoans[$idx] values",
                        failureReasonHi = "library.openLoans[$idx] में अमान्य मान हैं"
                    )
                }
            }
        }
        val diary = payload["diary"] as? List<*>
        if (diary != null && diary.size > ChildSummaryContract.MAX_DIARY_ENTRIES) {
            return ValidationResult(
                valid = false,
                failureReasonEn = "diary (${diary.size}) exceeds ${ChildSummaryContract.MAX_DIARY_ENTRIES}",
                failureReasonHi = "diary (${diary.size}) सीमा ${ChildSummaryContract.MAX_DIARY_ENTRIES} से अधिक है"
            )
        }
        if ("transport" in payload) {
            val tr = payload["transport"] as? Map<*, *>
                ?: return ValidationResult(
                    valid = false,
                    failureReasonEn = "transport must be a map",
                    failureReasonHi = "transport एक ऑब्जेक्ट होना चाहिए"
                )
            val extraTr = tr.keys.mapNotNull { it as? String }.toSet() - ChildSummaryContract.ALLOWED_TRANSPORT_KEYS
            if (extraTr.isNotEmpty()) {
                return ValidationResult(
                    valid = false,
                    failureReasonEn = "Disallowed transport keys: ${extraTr.sorted().joinToString(", ")}",
                    failureReasonHi = "transport में अमान्य फ़ील्ड: ${extraTr.sorted().joinToString(", ")}"
                )
            }
            val stopId = tr["stopId"] as? String
            if (stopId != null && stopId.length > 64) {
                return ValidationResult(
                    valid = false,
                    failureReasonEn = "transport.stopId exceeds 64 chars",
                    failureReasonHi = "transport.stopId 64 अक्षरों से अधिक है"
                )
            }
            val pickupOrder = (tr["pickupOrder"] as? Number)?.toInt()
            if ("pickupOrder" in tr && (pickupOrder == null || pickupOrder !in 0..99)) {
                return ValidationResult(
                    valid = false,
                    failureReasonEn = "transport.pickupOrder must be 0..99",
                    failureReasonHi = "transport.pickupOrder 0..99 होना चाहिए"
                )
            }
            val dropOrder = (tr["dropOrder"] as? Number)?.toInt()
            if ("dropOrder" in tr && (dropOrder == null || dropOrder !in 0..99)) {
                return ValidationResult(
                    valid = false,
                    failureReasonEn = "transport.dropOrder must be 0..99",
                    failureReasonHi = "transport.dropOrder 0..99 होना चाहिए"
                )
            }
            val shift = tr["shift"] as? String
            if ("shift" in tr && (shift == null || shift !in ChildSummaryM17Contract.VALID_TRANSPORT_SHIFTS)) {
                return ValidationResult(
                    valid = false,
                    failureReasonEn = "transport.shift must be MORNING, EVENING, or BOTH",
                    failureReasonHi = "transport.shift अमान्य है"
                )
            }
            val pickupTime = tr["pickupTime"] as? String
            if ("pickupTime" in tr && (pickupTime == null || !ChildSummaryM17Contract.TIME_HHMM_REGEX.matches(pickupTime))) {
                return ValidationResult(
                    valid = false,
                    failureReasonEn = "transport.pickupTime must be HH:mm or empty",
                    failureReasonHi = "transport.pickupTime HH:mm होना चाहिए"
                )
            }
            val dropTime = tr["dropTime"] as? String
            if ("dropTime" in tr && (dropTime == null || !ChildSummaryM17Contract.TIME_HHMM_REGEX.matches(dropTime))) {
                return ValidationResult(
                    valid = false,
                    failureReasonEn = "transport.dropTime must be HH:mm or empty",
                    failureReasonHi = "transport.dropTime HH:mm होना चाहिए"
                )
            }
        }
        if ("timetable" in payload) {
            val tt = payload["timetable"] as? Map<*, *>
                ?: return ValidationResult(
                    valid = false,
                    failureReasonEn = "timetable must be a map",
                    failureReasonHi = "timetable एक ऑब्जेक्ट होना चाहिए"
                )
            val ttKeys = tt.keys.mapNotNull { it as? String }.toSet()
            val extraTt = ttKeys - ChildSummaryM17Contract.ALLOWED_TIMETABLE_KEYS
            if (extraTt.isNotEmpty() || "updatedAtMs" !in ttKeys || "days" !in ttKeys) {
                return ValidationResult(
                    valid = false,
                    failureReasonEn = "timetable must contain only updatedAtMs and days",
                    failureReasonHi = "timetable में केवल updatedAtMs और days होने चाहिए"
                )
            }
            val ttUpdated = (tt["updatedAtMs"] as? Number)?.toLong() ?: 0L
            if (ttUpdated < 1577836800000L) {
                return ValidationResult(
                    valid = false,
                    failureReasonEn = "timetable.updatedAtMs invalid",
                    failureReasonHi = "timetable.updatedAtMs अमान्य है"
                )
            }
            val days = tt["days"] as? List<*>
                ?: return ValidationResult(
                    valid = false,
                    failureReasonEn = "timetable.days must be a list",
                    failureReasonHi = "timetable.days एक सूची होनी चाहिए"
                )
            if (days.size > ChildSummaryM17Contract.MAX_TIMETABLE_DAYS) {
                return ValidationResult(
                    valid = false,
                    failureReasonEn = "timetable.days (${days.size}) exceeds ${ChildSummaryM17Contract.MAX_TIMETABLE_DAYS}",
                    failureReasonHi = "timetable.days सीमा से अधिक है"
                )
            }
            for ((dIdx, dayItem) in days.withIndex()) {
                val dm = dayItem as? Map<*, *>
                    ?: return ValidationResult(
                        valid = false,
                        failureReasonEn = "timetable.days[$dIdx] must be a map",
                        failureReasonHi = "timetable.days[$dIdx] अमान्य है"
                    )
                val dmKeys = dm.keys.mapNotNull { it as? String }.toSet()
                if (dmKeys != ChildSummaryM17Contract.ALLOWED_TIMETABLE_DAY_KEYS) {
                    return ValidationResult(
                        valid = false,
                        failureReasonEn = "timetable.days[$dIdx] has invalid keys",
                        failureReasonHi = "timetable.days[$dIdx] में अमान्य फ़ील्ड"
                    )
                }
                val dayNum = (dm["day"] as? Number)?.toInt() ?: -1
                val periods = dm["periods"] as? List<*>
                if (dayNum !in 1..7 || periods == null || periods.size > ChildSummaryM17Contract.MAX_TIMETABLE_PERIODS_PER_DAY) {
                    return ValidationResult(
                        valid = false,
                        failureReasonEn = "timetable.days[$dIdx] has invalid day or periods count",
                        failureReasonHi = "timetable.days[$dIdx] अमान्य है"
                    )
                }
                for ((pIdx, pItem) in periods.withIndex()) {
                    val pm = pItem as? Map<*, *>
                        ?: return ValidationResult(
                            valid = false,
                            failureReasonEn = "timetable.days[$dIdx].periods[$pIdx] must be a map",
                            failureReasonHi = "timetable पीरियड अमान्य है"
                        )
                    val pKeys = pm.keys.mapNotNull { it as? String }.toSet()
                    val extraP = pKeys - ChildSummaryM17Contract.ALLOWED_TIMETABLE_PERIOD_KEYS
                    if (extraP.isNotEmpty() || "n" !in pKeys || "subject" !in pKeys || "time" !in pKeys) {
                        return ValidationResult(
                            valid = false,
                            failureReasonEn = "timetable period has disallowed/missing keys: ${extraP.sorted().joinToString(", ")}",
                            failureReasonHi = "timetable पीरियड में अमान्य फ़ील्ड"
                        )
                    }
                    val n = (pm["n"] as? Number)?.toInt() ?: -1
                    val subj = pm["subject"] as? String
                    val time = pm["time"] as? String
                    if (n !in 1..ChildSummaryM17Contract.MAX_TIMETABLE_PERIOD_NUMBER ||
                        subj == null || subj.length > ChildSummaryM17Contract.MAX_TIMETABLE_SUBJECT_CHARS ||
                        time == null || time.length > ChildSummaryM17Contract.MAX_TIMETABLE_TIME_CHARS ||
                        ("breakAfter" in pm && pm["breakAfter"] !is Boolean)
                    ) {
                        return ValidationResult(
                            valid = false,
                            failureReasonEn = "timetable.days[$dIdx].periods[$pIdx] values out of range",
                            failureReasonHi = "timetable पीरियड मान अमान्य हैं"
                        )
                    }
                }
            }
        }
        if ("calendar" in payload) {
            val cal = payload["calendar"] as? List<*>
                ?: return ValidationResult(
                    valid = false,
                    failureReasonEn = "calendar must be a list",
                    failureReasonHi = "calendar एक सूची होनी चाहिए"
                )
            if (cal.size > ChildSummaryM17Contract.MAX_CALENDAR_ITEMS) {
                return ValidationResult(
                    valid = false,
                    failureReasonEn = "calendar (${cal.size}) exceeds ${ChildSummaryM17Contract.MAX_CALENDAR_ITEMS}",
                    failureReasonHi = "calendar (${cal.size}) सीमा ${ChildSummaryM17Contract.MAX_CALENDAR_ITEMS} से अधिक है"
                )
            }
            for ((idx, item) in cal.withIndex()) {
                val cm = item as? Map<*, *>
                    ?: return ValidationResult(
                        valid = false,
                        failureReasonEn = "calendar[$idx] must be a map",
                        failureReasonHi = "calendar[$idx] अमान्य प्रविष्टि है"
                    )
                val cKeys = cm.keys.mapNotNull { it as? String }.toSet()
                val extraC = cKeys - ChildSummaryM17Contract.ALLOWED_CALENDAR_ITEM_KEYS
                if (extraC.isNotEmpty() || "dateIso" !in cKeys || "title" !in cKeys || "kind" !in cKeys) {
                    return ValidationResult(
                        valid = false,
                        failureReasonEn = "calendar[$idx] has invalid keys",
                        failureReasonHi = "calendar[$idx] में अमान्य फ़ील्ड"
                    )
                }
                val dateIso = cm["dateIso"] as? String
                val endDateIso = cm["endDateIso"] as? String
                val title = cm["title"] as? String
                val kind = cm["kind"] as? String
                if (dateIso == null || !ChildSummaryM17Contract.ISO_DATE_REGEX.matches(dateIso) ||
                    ("endDateIso" in cm && (endDateIso == null || !ChildSummaryM17Contract.ISO_DATE_REGEX.matches(endDateIso) || endDateIso < dateIso)) ||
                    title.isNullOrBlank() || title.length > ChildSummaryM17Contract.MAX_CALENDAR_TITLE_CHARS ||
                    kind == null || kind !in ChildSummaryM17Contract.VALID_CALENDAR_KINDS
                ) {
                    return ValidationResult(
                        valid = false,
                        failureReasonEn = "Invalid calendar[$idx] values",
                        failureReasonHi = "calendar[$idx] में अमान्य मान हैं"
                    )
                }
            }
        }
        val sizeBytes = ChildSummaryEngine.estimateUtf8DocumentBytes(payload)
        if (sizeBytes > ChildSummaryContract.MAX_DOCUMENT_BYTES) {
            return ValidationResult(
                valid = false,
                failureReasonEn = "Payload size ($sizeBytes B) exceeds ${ChildSummaryContract.MAX_DOCUMENT_BYTES} B cap",
                failureReasonHi = "डेटा आकार ($sizeBytes B) ${ChildSummaryContract.MAX_DOCUMENT_BYTES} B सीमा से अधिक है"
            )
        }
        return ValidationResult(valid = true)
    }
}
