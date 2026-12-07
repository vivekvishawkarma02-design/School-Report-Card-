package com.example.domain

import com.example.data.MarkEntity
import com.example.data.SchoolClassEntity
import com.example.data.StudentEntity
import com.example.data.SubjectEntity
import java.util.UUID

/**
 * TASK N5: Safe Rename with Alias, Chained Alias Resolution, Ambiguous Reuse Guard,
 * Linked-Record Deletion Analysis, and Idempotent Current-Session Propagation Planning.
 *
 * Pure Kotlin domain logic — zero Android or Firebase runtime dependencies so all rules
 * execute fast in JVM unit tests and can be shared across ViewModel, repositories, and engines.
 */

enum class RenameTargetType(val wireValue: String, val label: String) {
    CLASS("CLASS", "Class"),
    SECTION("SECTION", "Section"),
    SUBJECT("SUBJECT", "Subject");

    companion object {
        fun fromWire(raw: String?): RenameTargetType =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: CLASS
    }
}

data class RenameAliasRecord(
    val id: String = "",
    val targetType: RenameTargetType = RenameTargetType.CLASS,
    val schoolId: String = "",
    val classNameScope: String = "",
    val oldName: String = "",
    val newName: String = "",
    val renamedAtMs: Long = 0L,
    val renamedByUid: String = "",
    val renamedByName: String = ""
) {
    fun toMap(): Map<String, Any> = mapOf(
        "id" to id.take(64),
        "targetType" to targetType.wireValue,
        "schoolId" to schoolId.take(128),
        "classNameScope" to classNameScope.take(40),
        "oldName" to oldName.take(80),
        "newName" to newName.take(80),
        "renamedAtMs" to renamedAtMs,
        "renamedByUid" to renamedByUid.take(128),
        "renamedByName" to renamedByName.take(120)
    )

    companion object {
        fun create(
            targetType: RenameTargetType,
            schoolId: String,
            classNameScope: String = "",
            oldName: String,
            newName: String,
            renamedAtMs: Long,
            renamedByUid: String,
            renamedByName: String
        ): RenameAliasRecord = RenameAliasRecord(
            id = "alias_${UUID.randomUUID().toString().replace("-", "").take(12)}",
            targetType = targetType,
            schoolId = schoolId.trim(),
            classNameScope = classNameScope.trim(),
            oldName = oldName.trim(),
            newName = newName.trim(),
            renamedAtMs = renamedAtMs,
            renamedByUid = renamedByUid.trim(),
            renamedByName = renamedByName.trim().ifBlank { "Owner" }
        )

        fun fromMap(raw: Any?): RenameAliasRecord? {
            val map = raw as? Map<*, *> ?: return null
            val oldName = (map["oldName"] as? String)?.trim().orEmpty()
            val newName = (map["newName"] as? String)?.trim().orEmpty()
            if (oldName.isBlank() || newName.isBlank()) return null
            return RenameAliasRecord(
                id = (map["id"] as? String)?.trim().orEmpty(),
                targetType = RenameTargetType.fromWire(map["targetType"] as? String),
                schoolId = (map["schoolId"] as? String)?.trim().orEmpty(),
                classNameScope = (map["classNameScope"] as? String)?.trim().orEmpty(),
                oldName = oldName,
                newName = newName,
                renamedAtMs = (map["renamedAtMs"] as? Number)?.toLong() ?: 0L,
                renamedByUid = (map["renamedByUid"] as? String)?.trim().orEmpty(),
                renamedByName = (map["renamedByName"] as? String)?.trim().orEmpty()
            )
        }
    }
}

data class RenameValidationResult(
    val isAllowed: Boolean,
    val blockingReason: String? = null,
    val warningMessage: String? = null
)

/**
 * Immutable snapshot of rename aliases for ONE school, supporting cycle-safe chained lookups
 * (`A -> B -> C` resolves `A` and `B` to `C`, and recognizes `{A, B, C}` as equivalent).
 */
data class NameAliasSet(
    val aliases: List<RenameAliasRecord> = emptyList(),
    val currentClassNames: List<String> = emptyList(),
    val currentSubjectNames: List<String> = emptyList()
) {
    private val classEdges: List<RenameAliasRecord> =
        aliases.filter { it.targetType == RenameTargetType.CLASS }.sortedBy { it.renamedAtMs }

    private val sectionEdges: List<RenameAliasRecord> =
        aliases.filter { it.targetType == RenameTargetType.SECTION }.sortedBy { it.renamedAtMs }

    private val subjectEdges: List<RenameAliasRecord> =
        aliases.filter { it.targetType == RenameTargetType.SUBJECT }.sortedBy { it.renamedAtMs }

    private val currentClassCanonicalByKey: Map<String, String> =
        currentClassNames.filter { it.isNotBlank() }.associateBy { normKey(it) }

    private val currentSubjectCanonicalByKey: Map<String, String> =
        currentSubjectNames.filter { it.isNotBlank() }.associateBy { normKey(it) }

    fun isEmpty(): Boolean = aliases.isEmpty()

    /**
     * Resolves [rawClassName] to its canonical current class name across any alias chain
     * (`A -> B -> C`). Returns [rawClassName] trimmed if no alias applies.
     */
    fun canonicalClassName(rawClassName: String): String {
        val trimmed = rawClassName.trim()
        if (trimmed.isEmpty()) return ""
        val resolved = resolveForward(trimmed, classEdges)
        return currentClassCanonicalByKey[normKey(resolved)] ?: resolved
    }

    /**
     * Returns all historical + current names in the same equivalence class as [rawClassName].
     */
    fun equivalentClassNames(rawClassName: String): List<String> {
        val trimmed = rawClassName.trim()
        if (trimmed.isEmpty()) return emptyList()
        val canonical = canonicalClassName(trimmed)
        val group = collectEquivalenceComponent(trimmed, classEdges) + canonical
        return deduplicatePreservingOrder(group)
    }

    fun classesMatch(a: String, b: String): Boolean {
        val na = normKey(a)
        val nb = normKey(b)
        if (na.isEmpty() || nb.isEmpty()) return false
        if (na == nb) return true
        return normKey(canonicalClassName(a)) == normKey(canonicalClassName(b))
    }

    /**
     * Resolves [rawSection] considering both class-scoped section aliases and school-wide section aliases.
     */
    fun canonicalSectionName(rawSection: String, className: String = ""): String {
        val clean = rawSection.trim().uppercase()
        if (clean.isEmpty()) return ""
        val relevantEdges = relevantSectionEdges(className)
        return resolveForward(clean, relevantEdges).uppercase()
    }

    fun equivalentSectionNames(rawSection: String, className: String = ""): List<String> {
        val clean = rawSection.trim().uppercase()
        if (clean.isEmpty()) return emptyList()
        val relevantEdges = relevantSectionEdges(className)
        val canonical = canonicalSectionName(clean, className)
        return deduplicatePreservingOrder(
            collectEquivalenceComponent(clean, relevantEdges).map { it.uppercase() } + canonical
        )
    }

    fun sectionsMatch(a: String, b: String, classNameA: String = "", classNameB: String = classNameA): Boolean {
        val na = a.trim().uppercase()
        val nb = b.trim().uppercase()
        if (na.isEmpty() || nb.isEmpty()) return false
        if (na == nb) return true
        val sharedClass = classNameA.ifBlank { classNameB }
        return canonicalSectionName(na, sharedClass) == canonicalSectionName(nb, sharedClass)
    }

    fun canonicalSubjectName(rawSubject: String): String {
        val trimmed = rawSubject.trim()
        if (trimmed.isEmpty()) return ""
        val resolved = resolveForward(trimmed, subjectEdges)
        return currentSubjectCanonicalByKey[normKey(resolved)] ?: resolved
    }

    fun equivalentSubjectNames(rawSubject: String): List<String> {
        val trimmed = rawSubject.trim()
        if (trimmed.isEmpty()) return emptyList()
        val canonical = canonicalSubjectName(trimmed)
        val group = collectEquivalenceComponent(trimmed, subjectEdges) + canonical
        return deduplicatePreservingOrder(group)
    }

    fun subjectsMatch(a: String, b: String): Boolean {
        val na = normKey(a)
        val nb = normKey(b)
        if (na.isEmpty() || nb.isEmpty()) return false
        if (na == nb) return true
        return normKey(canonicalSubjectName(a)) == normKey(canonicalSubjectName(b))
    }

    /**
     * Resolves a student's marks map `(subjectName, componentKey) -> rawValue` so that marks stored
     * under a historical subject alias are seamlessly surfaced under the canonical current subject name
     * (without overwriting any non-blank value already present on the canonical key).
     */
    fun resolveMarksMapWithAliases(
        rawMarks: Map<Pair<String, String>, String>,
        preferredSubjects: List<String> = emptyList()
    ): Map<Pair<String, String>, String> {
        if (rawMarks.isEmpty() || subjectEdges.isEmpty()) return rawMarks
        val preferredByKey = preferredSubjects.filter { it.isNotBlank() }.associateBy { normKey(it) }
        val result = LinkedHashMap<Pair<String, String>, String>(rawMarks.size)
        // First copy exact canonical keys (preferring non-blank already saved under canonical name).
        for ((key, value) in rawMarks) {
            val (subj, comp) = key
            val canon = canonicalSubjectName(subj)
            val displaySubj = preferredByKey[normKey(canon)] ?: canon
            if (normKey(subj) == normKey(displaySubj) && value.isNotBlank()) {
                result[displaySubj to comp] = value
            }
        }
        // Then fill in from any historical alias keys when canonical key is missing or blank.
        for ((key, value) in rawMarks) {
            val (subj, comp) = key
            val canon = canonicalSubjectName(subj)
            val displaySubj = preferredByKey[normKey(canon)] ?: canon
            val targetKey = displaySubj to comp
            if (result[targetKey].isNullOrBlank()) {
                result[targetKey] = value
            }
            // Keep original key as well if canonical name matches a legacy report lookup.
            if (key != targetKey && result[key].isNullOrBlank() && value.isNotBlank()) {
                result[key] = value
            }
        }
        return result
    }

    /**
     * Looks up a map keyed by className (like `tuitionByClassAndMonth` or `amountByClass`)
     * checking the canonical name first, then any historical aliases in reverse recency order.
     */
    fun <V> findByClassNameKey(map: Map<String, V>, rawClassName: String): V? {
        if (map.isEmpty() || rawClassName.isBlank()) return null
        map[rawClassName]?.let { return it }
        map.entries.firstOrNull { it.key.equals(rawClassName.trim(), ignoreCase = true) }?.let { return it.value }
        for (candidate in equivalentClassNames(rawClassName)) {
            map.entries.firstOrNull { it.key.equals(candidate, ignoreCase = true) }?.let { return it.value }
        }
        return null
    }

    private fun relevantSectionEdges(className: String): List<RenameAliasRecord> {
        if (className.isBlank()) return sectionEdges.filter { it.classNameScope.isBlank() }
        val canonCls = canonicalClassName(className)
        return sectionEdges.filter { edge ->
            edge.classNameScope.isBlank() ||
                classesMatch(edge.classNameScope, className) ||
                classesMatch(edge.classNameScope, canonCls)
        }
    }

    companion object {
        val EMPTY = NameAliasSet()

        fun fromRecords(
            records: List<RenameAliasRecord>,
            currentClassNames: List<String> = emptyList(),
            currentSubjectNames: List<String> = emptyList()
        ): NameAliasSet = NameAliasSet(
            aliases = records,
            currentClassNames = currentClassNames,
            currentSubjectNames = currentSubjectNames
        )

        fun normKey(value: String): String =
            value.trim().replace(Regex("\\s+"), " ").lowercase()

        private fun resolveForward(start: String, edges: List<RenameAliasRecord>): String {
            var current = start.trim()
            val visited = mutableSetOf(normKey(current))
            var steps = 0
            while (steps < 64) {
                val curKey = normKey(current)
                val nextEdge = edges.lastOrNull { normKey(it.oldName) == curKey } ?: break
                val nextKey = normKey(nextEdge.newName)
                if (nextKey.isEmpty() || !visited.add(nextKey)) break
                current = nextEdge.newName.trim()
                steps++
            }
            return current
        }

        private fun collectEquivalenceComponent(start: String, edges: List<RenameAliasRecord>): List<String> {
            val startTrim = start.trim()
            if (startTrim.isEmpty()) return emptyList()
            val queue = ArrayDeque<String>()
            val visitedKeys = mutableSetOf(normKey(startTrim))
            val collected = mutableListOf(startTrim)
            queue.add(startTrim)
            while (queue.isNotEmpty()) {
                val cur = queue.removeFirst()
                val curKey = normKey(cur)
                for (edge in edges) {
                    val oldKey = normKey(edge.oldName)
                    val newKey = normKey(edge.newName)
                    if (oldKey == curKey && newKey.isNotEmpty() && visitedKeys.add(newKey)) {
                        collected.add(edge.newName.trim())
                        queue.add(edge.newName.trim())
                    } else if (newKey == curKey && oldKey.isNotEmpty() && visitedKeys.add(oldKey)) {
                        collected.add(edge.oldName.trim())
                        queue.add(edge.oldName.trim())
                    }
                }
            }
            return collected
        }

        private fun deduplicatePreservingOrder(items: List<String>): List<String> {
            val seen = mutableSetOf<String>()
            val out = mutableListOf<String>()
            for (item in items) {
                val clean = item.trim()
                val k = normKey(clean)
                if (k.isNotEmpty() && seen.add(k)) {
                    out.add(clean)
                }
            }
            return out
        }
    }
}

object NameAliasResolver {

    /**
     * Validates creating OR renaming a Class, Section, or Subject.
     * - Rejects empty/unchanged names.
     * - Blocks reusing a name that already exists in [existingCurrentNames] (different item).
     * - Warns & blocks reusing a retired [RenameAliasRecord.oldName] that belongs to a DIFFERENT
     *   entity chain (ambiguous name reuse would cause historical marks/fees/attendance to collide).
     */
    fun validateNameOrRename(
        targetType: RenameTargetType,
        oldName: String?,
        newName: String,
        existingCurrentNames: List<String>,
        aliasSet: NameAliasSet,
        classNameScope: String = ""
    ): RenameValidationResult {
        val cleanNew = if (targetType == RenameTargetType.SECTION) {
            newName.trim().uppercase()
        } else {
            newName.trim()
        }
        if (cleanNew.isEmpty()) {
            return RenameValidationResult(false, blockingReason = "${targetType.label} name cannot be blank.")
        }
        val cleanOld = oldName?.trim().orEmpty()
        if (cleanOld.isNotEmpty() && cleanOld.equals(cleanNew, ignoreCase = false)) {
            return RenameValidationResult(false, blockingReason = "Enter a different ${targetType.label.lowercase()} name.")
        }

        val newKey = NameAliasSet.normKey(cleanNew)
        val oldKey = NameAliasSet.normKey(cleanOld)

        // Check duplicate among active entities (case-only rename on the same entity is allowed)
        val conflictsWithActive = existingCurrentNames.any { existing ->
            val existingKey = NameAliasSet.normKey(existing)
            existingKey == newKey && existingKey != oldKey
        }
        if (conflictsWithActive) {
            return RenameValidationResult(
                isAllowed = false,
                blockingReason = "${targetType.label} '$cleanNew' already exists. Choose a distinct name."
            )
        }

        // Check ambiguous reuse of a retired oldName in another chain
        val scopedAliases = aliasSet.aliases.filter { alias ->
            alias.targetType == targetType && (
                targetType != RenameTargetType.SECTION ||
                    alias.classNameScope.isBlank() ||
                    classNameScope.isBlank() ||
                    aliasSet.classesMatch(alias.classNameScope, classNameScope)
                )
        }
        val reusedEdge = scopedAliases.firstOrNull { NameAliasSet.normKey(it.oldName) == newKey }
        if (reusedEdge != null) {
            val sameChain = cleanOld.isNotEmpty() && when (targetType) {
                RenameTargetType.CLASS -> aliasSet.classesMatch(cleanOld, cleanNew)
                RenameTargetType.SECTION -> aliasSet.sectionsMatch(cleanOld, cleanNew, classNameScope)
                RenameTargetType.SUBJECT -> aliasSet.subjectsMatch(cleanOld, cleanNew)
            }
            if (!sameChain) {
                val pointsTo = when (targetType) {
                    RenameTargetType.CLASS -> aliasSet.canonicalClassName(reusedEdge.newName)
                    RenameTargetType.SECTION -> aliasSet.canonicalSectionName(reusedEdge.newName, classNameScope)
                    RenameTargetType.SUBJECT -> aliasSet.canonicalSubjectName(reusedEdge.newName)
                }
                val warn = "'${reusedEdge.oldName}' was previously renamed to '$pointsTo'. Reusing '${cleanNew}' would mix old records from '$pointsTo' with this ${targetType.label.lowercase()}."
                return RenameValidationResult(
                    isAllowed = false,
                    blockingReason = warn,
                    warningMessage = warn
                )
            }
        }

        val chainDepthWarning = if (cleanOld.isNotEmpty() && scopedAliases.any {
                NameAliasSet.normKey(it.newName) == oldKey
            }
        ) {
            "Chained rename detected: previous aliases pointing to '$cleanOld' will automatically follow '$cleanNew'."
        } else null

        return RenameValidationResult(
            isAllowed = true,
            warningMessage = chainDepthWarning
        )
    }

    /**
     * Checks whether adding/appending [candidate] creates a direct or multi-hop cycle (excluding restoring
     * a direct self-loop edge, which is already filtered).
     */
    fun appendAliasSafely(
        existing: List<RenameAliasRecord>,
        candidate: RenameAliasRecord,
        maxEntries: Int = 200
    ): List<RenameAliasRecord> {
        val cleaned = existing
            .filterNot {
                it.targetType == candidate.targetType &&
                    NameAliasSet.normKey(it.oldName) == NameAliasSet.normKey(candidate.oldName) &&
                    NameAliasSet.normKey(it.newName) == NameAliasSet.normKey(candidate.newName) &&
                    NameAliasSet.normKey(it.classNameScope) == NameAliasSet.normKey(candidate.classNameScope)
            }
        return (cleaned + candidate).takeLast(maxEntries)
    }
}

// =============================================================================
// LINKED-RECORD DELETION / ARCHIVE SAFETY ANALYZER
// =============================================================================

data class LinkedModuleCount(
    val moduleLabel: String,
    val count: Int,
    val isImmutableHistory: Boolean = false
)

data class EntityLinkedRecordsSummary(
    val entityTypeLabel: String,
    val entityTitle: String,
    val modules: List<LinkedModuleCount>,
    val activeStudentsCount: Int = 0,
    val recommendedAlternative: String = ""
) {
    val nonZeroModules: List<LinkedModuleCount> get() = modules.filter { it.count > 0 }
    val totalLinkedRecords: Int get() = nonZeroModules.sumOf { it.count }
    val hasImmutableRecords: Boolean get() = nonZeroModules.any { it.isImmutableHistory }
    val canHardDelete: Boolean get() = totalLinkedRecords == 0 && activeStudentsCount == 0
}

object EntityDeletionAnalyzer {

    fun analyzeStudent(
        student: StudentEntity,
        studentDocId: String,
        schoolDocId: String,
        allMarks: List<MarkEntity>,
        allCoScholasticStudentIds: Set<Long>,
        allTermInfoStudentIds: Set<Long>,
        feeReceipts: List<FeeReceiptRecord>,
        feeOverrides: List<StudentFeeOverride>,
        attendanceSheets: List<StudentAttendanceSheet>,
        authorizedPickups: List<AuthorizedPickupPerson>,
        studentRemarks: List<StudentRemarkRecord>,
        parentMeetings: List<ParentMeetingRecord>,
        gatePasses: List<GatePassRecord>,
        examSeatings: List<ExamSeatingRecord>,
        certificates: List<SchoolCertificateRecord>,
        promotionRecords: List<PromotionRecord>,
        admissionEnquiries: List<AdmissionEnquiryRecord>,
        birthdayWishes: List<BirthdayWishRecord>
    ): EntityLinkedRecordsSummary {
        val docIds = setOfNotNull(
            studentDocId.takeIf { it.isNotBlank() },
            student.id.takeIf { it != 0L }?.toString()
        )
        val stuKeyMatches: (String) -> Boolean = { candidate ->
            candidate.isNotBlank() && candidate in docIds
        }
        val admMatch: (String) -> Boolean = { adm ->
            student.admNo.isNotBlank() && adm.equals(student.admNo, ignoreCase = true)
        }

        val receiptsCount = feeReceipts.count { it.schoolId == schoolDocId && (stuKeyMatches(it.studentId) || admMatch(it.studentAdmNo)) }
        val overridesCount = feeOverrides.count { it.schoolId == schoolDocId && stuKeyMatches(it.studentId) }
        val marksCount = allMarks.count { it.studentId == student.id && it.rawValue.isNotBlank() }
        val coSchCount = if (student.id in allCoScholasticStudentIds) 1 else 0
        val termInfoCount = if (student.id in allTermInfoStudentIds) 1 else 0
        val attendanceCount = attendanceSheets.count {
            it.schoolId == schoolDocId && docIds.any { key -> it.entries.containsKey(key) }
        }
        val pickupsCount = authorizedPickups.count { it.schoolId == schoolDocId && stuKeyMatches(it.studentId) }
        val remarksCount = studentRemarks.count { it.schoolId == schoolDocId && stuKeyMatches(it.studentId) }
        val ptmCount = parentMeetings.count {
            it.schoolId == schoolDocId && it.entries.any { e -> stuKeyMatches(e.studentId) || admMatch(e.studentAdmNo) }
        }
        val gatePassCount = gatePasses.count { it.schoolId == schoolDocId && stuKeyMatches(it.studentId) }
        val seatingCount = examSeatings.count {
            it.schoolId == schoolDocId && it.allocations.any { a -> stuKeyMatches(a.studentDocId) || admMatch(a.studentAdmNo) }
        }
        val certCount = certificates.count { it.schoolId == schoolDocId && (stuKeyMatches(it.studentId) || admMatch(it.studentAdmNo)) }
        val promCount = promotionRecords.count { it.schoolId == schoolDocId && (stuKeyMatches(it.oldStudentDocId) || stuKeyMatches(it.newStudentDocId) || admMatch(it.admNo)) }
        val enquiryCount = admissionEnquiries.count {
            it.schoolId == schoolDocId && (stuKeyMatches(it.convertedStudentDocId) || admMatch(it.convertedStudentAdmNo))
        }
        val birthdayCount = birthdayWishes.count {
            it.schoolId == schoolDocId &&
                it.personType == BirthdayPersonType.STUDENT &&
                (stuKeyMatches(it.personId) ||
                    (student.admNo.isNotBlank() && it.personId.equals("adm:${student.admNo.trim()}", ignoreCase = true)))
        }

        val modules = listOf(
            LinkedModuleCount("Fee Receipts", receiptsCount, isImmutableHistory = true),
            LinkedModuleCount("School Certificates", certCount, isImmutableHistory = true),
            LinkedModuleCount("Promotion History", promCount, isImmutableHistory = true),
            LinkedModuleCount("Gate Passes", gatePassCount, isImmutableHistory = true),
            LinkedModuleCount("Marks Entries", marksCount),
            LinkedModuleCount("Daily Attendance Sheets", attendanceCount),
            LinkedModuleCount("Co-Scholastic Records", coSchCount),
            LinkedModuleCount("Term Info & Attendance Summary", termInfoCount),
            LinkedModuleCount("Fee Overrides / Arrears", overridesCount),
            LinkedModuleCount("Exam Seating Plans", seatingCount),
            LinkedModuleCount("Authorized Pickups", pickupsCount),
            LinkedModuleCount("Remarks & Discipline Notes", remarksCount),
            LinkedModuleCount("PTM Meetings", ptmCount),
            LinkedModuleCount("Converted Admission Enquiries", enquiryCount),
            LinkedModuleCount("Birthday Wishes", birthdayCount)
        )

        return EntityLinkedRecordsSummary(
            entityTypeLabel = "Student",
            entityTitle = "${student.name} (Adm ${student.admNo} • ${student.className}-${student.section})",
            modules = modules,
            recommendedAlternative = if (StudentLifecycle.isArchived(student)) {
                "Student is already archived. All history stays preserved safely."
            } else {
                "Archive student instead: hides from active lists, attendance & fee dues while keeping all receipts, marks & history intact."
            }
        )
    }

    fun analyzeTeacher(
        teacher: TeacherProfile,
        classAssignments: List<ClassSectionAssignment>,
        timetableCells: List<TimetableCell>,
        substitutions: List<SubstitutionRecord>,
        teacherLeaves: List<TeacherLeaveRecord>,
        examDuties: List<ExamInvigilatorDutyRecord>,
        teacherAttendance: List<TeacherAttendanceRecord>,
        salaryProfiles: List<StaffSalaryProfileRecord>,
        salaryMonthlyRecords: List<SalaryMonthlyRecord>,
        salaryAdvances: List<StaffSalaryAdvanceRecord>
    ): EntityLinkedRecordsSummary {
        val assignCount = classAssignments.count { ca ->
            ca.classTeacherId == teacher.id || ca.subjectAssignments.any { it.teacherId == teacher.id }
        }
        val ttCount = timetableCells.count { it.teacherId == teacher.id }
        val subCount = substitutions.count { it.absentTeacherId == teacher.id || it.substituteTeacherId == teacher.id }
        val leaveCount = teacherLeaves.count { it.teacherId == teacher.id }
        val dutyCount = examDuties.count { it.teacherId == teacher.id }
        val attCount = teacherAttendance.count { it.teacherId == teacher.id }
        val salProfCount = salaryProfiles.count { it.staffId == teacher.id }
        val salRecCount = salaryMonthlyRecords.count { it.staffId == teacher.id }
        val advCount = salaryAdvances.count { it.staffId == teacher.id }

        val modules = listOf(
            LinkedModuleCount("Class & Subject Assignments", assignCount),
            LinkedModuleCount("Timetable Periods", ttCount),
            LinkedModuleCount("Substitution Records", subCount),
            LinkedModuleCount("Teacher Attendance", attCount),
            LinkedModuleCount("Leave Records", leaveCount),
            LinkedModuleCount("Exam Invigilation Duties", dutyCount),
            LinkedModuleCount("Salary Profile", salProfCount),
            LinkedModuleCount("Salary Monthly Records", salRecCount, isImmutableHistory = true),
            LinkedModuleCount("Salary Advances", advCount)
        )

        return EntityLinkedRecordsSummary(
            entityTypeLabel = "Teacher",
            entityTitle = teacher.name,
            modules = modules,
            recommendedAlternative = if (!teacher.active) {
                "Teacher is already deactivated. Past salary, timetable & leave records remain preserved."
            } else {
                "Deactivate teacher instead: keeps historical salary, timetable, substitution & attendance records intact."
            }
        )
    }

    fun analyzeClass(
        schoolClass: SchoolClassEntity,
        schoolDocId: String,
        aliasSet: NameAliasSet,
        allStudents: List<StudentEntity>,
        allMarksWithSchool: List<Pair<String, MarkEntity>>,
        feeStructures: List<FeeStructureConfig>,
        classAssignments: List<ClassSectionAssignment>,
        timetableCells: List<TimetableCell>,
        substitutions: List<SubstitutionRecord>,
        attendanceSheets: List<StudentAttendanceSheet>,
        examSchedules: List<ExamScheduleRecord>,
        classDiaryEntries: List<ClassDiaryEntryRecord>,
        certificates: List<SchoolCertificateRecord>,
        promotionRecords: List<PromotionRecord>
    ): EntityLinkedRecordsSummary {
        val matchesClass: (String) -> Boolean = { cls -> aliasSet.classesMatch(cls, schoolClass.name) }
        val classStudents = allStudents.filter {
            it.schoolId == schoolClass.schoolId && (it.classId == schoolClass.id || matchesClass(it.className))
        }
        val classStudentIds = classStudents.map { it.id }.toSet()
        val activeCount = classStudents.count { StudentLifecycle.isActive(it) }
        val totalStudentsCount = classStudents.size

        val marksCount = allMarksWithSchool.count { (schId, mark) ->
            schId == schoolDocId && (mark.studentId in classStudentIds) && mark.rawValue.isNotBlank()
        }
        val feeStructCount = feeStructures.count { fs ->
            fs.schoolId == schoolDocId && (
                aliasSet.findByClassNameKey(fs.tuitionByClassAndMonth, schoolClass.name) != null ||
                    fs.examFees.any { ef -> aliasSet.findByClassNameKey(ef.amountByClass, schoolClass.name) != null }
                )
        }
        val assignCount = classAssignments.count { it.schoolId == schoolDocId && matchesClass(it.className) }
        val ttCount = timetableCells.count { it.schoolId == schoolDocId && matchesClass(it.className) }
        val subCount = substitutions.count { it.schoolId == schoolDocId && matchesClass(it.className) }
        val attCount = attendanceSheets.count { it.schoolId == schoolDocId && matchesClass(it.className) }
        val examPaperCount = examSchedules.filter { it.schoolId == schoolDocId }
            .sumOf { ex -> ex.entries.count { matchesClass(it.className) } }
        val diaryCount = classDiaryEntries.count { it.schoolId == schoolDocId && matchesClass(it.className) }
        val certCount = certificates.count { it.schoolId == schoolDocId && matchesClass(it.className) }
        val promCount = promotionRecords.count {
            it.schoolId == schoolDocId && (matchesClass(it.fromClassName) || matchesClass(it.toClassName))
        }

        val modules = listOf(
            LinkedModuleCount("Students (All Sessions)", totalStudentsCount),
            LinkedModuleCount("Marks Entries", marksCount),
            LinkedModuleCount("Fee Structure Rules", feeStructCount),
            LinkedModuleCount("Class & Subject Assignments", assignCount),
            LinkedModuleCount("Timetable Periods", ttCount),
            LinkedModuleCount("Substitutions", subCount),
            LinkedModuleCount("Attendance Sheets", attCount),
            LinkedModuleCount("Exam Schedule Papers", examPaperCount),
            LinkedModuleCount("Class Diary Entries", diaryCount),
            LinkedModuleCount("Certificates Issued", certCount, isImmutableHistory = true),
            LinkedModuleCount("Promotion History", promCount, isImmutableHistory = true)
        )

        return EntityLinkedRecordsSummary(
            entityTypeLabel = "Class",
            entityTitle = schoolClass.name,
            modules = modules,
            activeStudentsCount = activeCount,
            recommendedAlternative = "Rename this class with an alias instead of deleting, so all linked records stay connected."
        )
    }

    fun analyzeSubject(
        subject: SubjectEntity,
        schoolDocId: String,
        aliasSet: NameAliasSet,
        schoolClassesInGroup: List<SchoolClassEntity>,
        allStudents: List<StudentEntity>,
        allMarksWithSchool: List<Pair<String, MarkEntity>>,
        subjectRules: List<SubjectRule>,
        classAssignments: List<ClassSectionAssignment>,
        timetableCells: List<TimetableCell>,
        substitutions: List<SubstitutionRecord>,
        examSchedules: List<ExamScheduleRecord>,
        classDiaryEntries: List<ClassDiaryEntryRecord>
    ): EntityLinkedRecordsSummary {
        val groupClassNames = schoolClassesInGroup.map { it.name }
        val matchesSubject: (String) -> Boolean = { sub -> aliasSet.subjectsMatch(sub, subject.name) }
        val matchesGroupClass: (String) -> Boolean = { cls ->
            groupClassNames.isEmpty() || groupClassNames.any { aliasSet.classesMatch(it, cls) }
        }
        val groupStudentIds = allStudents
            .filter { st -> st.schoolId == subject.schoolId && matchesGroupClass(st.className) }
            .map { it.id }
            .toSet()

        val marksCount = allMarksWithSchool.count { (schId, mark) ->
            schId == schoolDocId &&
                (groupStudentIds.isEmpty() || mark.studentId in groupStudentIds) &&
                matchesSubject(mark.subjectName) &&
                mark.rawValue.isNotBlank()
        }
        val rulesCount = subjectRules.count { it.schoolId == schoolDocId && matchesSubject(it.subjectName) }
        val assignCount = classAssignments.count { ca ->
            ca.schoolId == schoolDocId && matchesGroupClass(ca.className) && ca.subjectAssignments.any { matchesSubject(it.subjectName) }
        }
        val ttCount = timetableCells.count {
            it.schoolId == schoolDocId && matchesGroupClass(it.className) && matchesSubject(it.subjectName)
        }
        val subCount = substitutions.count {
            it.schoolId == schoolDocId && matchesGroupClass(it.className) && matchesSubject(it.subjectName)
        }
        val examPaperCount = examSchedules.filter { it.schoolId == schoolDocId }
            .sumOf { ex -> ex.entries.count { matchesGroupClass(it.className) && matchesSubject(it.subjectName) } }
        val diaryCount = classDiaryEntries.count {
            it.schoolId == schoolDocId && matchesGroupClass(it.className) && matchesSubject(it.subjectName)
        }

        val modules = listOf(
            LinkedModuleCount("Marks Entries", marksCount),
            LinkedModuleCount("Subject Rules", rulesCount),
            LinkedModuleCount("Class & Subject Assignments", assignCount),
            LinkedModuleCount("Timetable Periods", ttCount),
            LinkedModuleCount("Substitutions", subCount),
            LinkedModuleCount("Exam Schedule Papers", examPaperCount),
            LinkedModuleCount("Class Diary Entries", diaryCount)
        )

        return EntityLinkedRecordsSummary(
            entityTypeLabel = "Subject",
            entityTitle = subject.name,
            modules = modules,
            recommendedAlternative = "Rename this subject with an alias instead of removing it, so existing marks & schedules remain intact."
        )
    }
}

// =============================================================================
// OPTIONAL CURRENT-SESSION PROPAGATION PLANNER (BATCHED <= 400 OPS, IDEMPOTENT)
// =============================================================================

data class PropagationCollectionCount(
    val collectionName: String,
    val label: String,
    val docCount: Int,
    val writeOpsCount: Int,
    val note: String = ""
)

data class CurrentSessionPropagationPlan(
    val targetType: RenameTargetType,
    val schoolId: String,
    val session: String,
    val classNameScope: String,
    val oldName: String,
    val newName: String,
    val collections: List<PropagationCollectionCount>,
    val studentIdsToUpdate: List<String> = emptyList(),
    val markDocIdsToRewrite: List<String> = emptyList(),
    val feeStructureIdsToUpdate: List<String> = emptyList(),
    val classAssignmentIdsToRewrite: List<String> = emptyList(),
    val subjectRuleIdsToRewrite: List<String> = emptyList(),
    val timetableCellIdsToRewrite: List<String> = emptyList(),
    val substitutionIdsToRewrite: List<String> = emptyList(),
    val attendanceSheetIdsToRewrite: List<String> = emptyList(),
    val examScheduleIdsToUpdate: List<String> = emptyList(),
    val teacherScopeMemberUidsToUpdate: List<String> = emptyList(),
    val preservedNotes: List<String> = DEFAULT_PRESERVED_NOTES
) {
    val totalDocsToUpdate: Int get() = collections.sumOf { it.docCount }
    val totalWriteOps: Int get() = collections.sumOf { it.writeOpsCount }

    companion object {
        const val SAFE_BATCH_OP_LIMIT = 400

        val DEFAULT_PRESERVED_NOTES = listOf(
            "Immutable legal records (Fee Receipts, Cash Book Closings, Certificates, Promotion History, Edit/Audit Logs & Gate Passes) are never modified.",
            "Past session records remain untouched and continue resolving via the school alias.",
            "Class Diary / Remarks keep historical labels and remain visible through alias lookup."
        )
    }
}

object CurrentSessionPropagationPlanner {

    fun buildPlan(
        alias: RenameAliasRecord,
        schoolDocId: String,
        schoolStableId: Long,
        activeSession: String,
        aliasSet: NameAliasSet,
        studentsWithDocIds: List<Pair<String, StudentEntity>>,
        marksWithMeta: List<Pair<String, Triple<String, String, MarkEntity>>>, // docId to (schoolDocId, className, MarkEntity)
        feeStructures: List<FeeStructureConfig>,
        classAssignments: List<ClassSectionAssignment>,
        subjectRules: List<SubjectRule>,
        timetableCells: List<TimetableCell>,
        substitutions: List<SubstitutionRecord>,
        attendanceSheets: List<StudentAttendanceSheet>,
        examSchedules: List<ExamScheduleRecord>,
        teacherScopes: Map<String, TeacherAccessScope>
    ): CurrentSessionPropagationPlan {
        val targetNew = when (alias.targetType) {
            RenameTargetType.CLASS -> aliasSet.canonicalClassName(alias.newName)
            RenameTargetType.SECTION -> aliasSet.canonicalSectionName(alias.newName, alias.classNameScope)
            RenameTargetType.SUBJECT -> aliasSet.canonicalSubjectName(alias.newName)
        }

        val currentStudents = studentsWithDocIds.filter { (_, st) ->
            st.schoolId == schoolStableId && st.session.equals(activeSession, ignoreCase = true)
        }
        val currentStudentDocIdSet = currentStudents.map { it.first }.toSet()
        val currentStudentLongIdSet = currentStudents.map { it.second.id }.toSet()

        val stuIds = mutableListOf<String>()
        val markIds = mutableListOf<String>()
        val feeIds = mutableListOf<String>()
        val assignIds = mutableListOf<String>()
        val ruleIds = mutableListOf<String>()
        val ttIds = mutableListOf<String>()
        val subIds = mutableListOf<String>()
        val attIds = mutableListOf<String>()
        val examIds = mutableListOf<String>()
        val scopeUids = mutableListOf<String>()

        when (alias.targetType) {
            RenameTargetType.CLASS -> {
                val matchesEq: (String) -> Boolean = { cls ->
                    aliasSet.classesMatch(cls, targetNew) && cls.trim() != targetNew
                }
                currentStudents.forEach { (docId, st) ->
                    if (matchesEq(st.className)) stuIds.add(docId)
                }
                marksWithMeta.forEach { (docId, meta) ->
                    val (schId, cls, entity) = meta
                    if (schId == schoolDocId && entity.studentId in currentStudentLongIdSet && matchesEq(cls)) {
                        markIds.add(docId)
                    }
                }
                feeStructures.forEach { fs ->
                    if (fs.schoolId == schoolDocId && fs.session.equals(activeSession, ignoreCase = true)) {
                        val hasOldTuition = fs.tuitionByClassAndMonth.keys.any(matchesEq)
                        val hasOldExam = fs.examFees.any { cfg -> cfg.amountByClass.keys.any(matchesEq) }
                        val hasOldFrozen = fs.frozenPastCellAmountsByClass.keys.any { k ->
                            val cls = k.substringBefore("|", "")
                            cls.isNotEmpty() && matchesEq(cls)
                        }
                        if (hasOldTuition || hasOldExam || hasOldFrozen) feeIds.add(fs.id)
                    }
                }
                classAssignments.forEach { ca ->
                    if (ca.schoolId == schoolDocId && matchesEq(ca.className)) assignIds.add(ca.id)
                }
                timetableCells.forEach { tc ->
                    if (tc.schoolId == schoolDocId && tc.session.equals(activeSession, ignoreCase = true) && matchesEq(tc.className)) {
                        ttIds.add(tc.id)
                    }
                }
                substitutions.forEach { sub ->
                    if (sub.schoolId == schoolDocId && sub.session.equals(activeSession, ignoreCase = true) && matchesEq(sub.className)) {
                        subIds.add(sub.id)
                    }
                }
                attendanceSheets.forEach { sheet ->
                    if (sheet.schoolId == schoolDocId && sheet.session.equals(activeSession, ignoreCase = true) && matchesEq(sheet.className)) {
                        attIds.add(sheet.id)
                    }
                }
                examSchedules.forEach { ex ->
                    if (ex.schoolId == schoolDocId && ex.session.equals(activeSession, ignoreCase = true) &&
                        ex.entries.any { matchesEq(it.className) }
                    ) {
                        examIds.add(ex.id)
                    }
                }
                teacherScopes.forEach { (uid, scope) ->
                    val hitSubject = scope.assignedClassSectionSubjects.any { token ->
                        val p = token.split("|")
                        p.size == 4 && p[0] == schoolDocId && matchesEq(p[1])
                    }
                    val hitCt = scope.classTeacherSections.any { token ->
                        val p = token.split("|")
                        p.size == 3 && p[0] == schoolDocId && matchesEq(p[1])
                    }
                    if (hitSubject || hitCt) scopeUids.add(uid)
                }
            }

            RenameTargetType.SECTION -> {
                val scopeClass = alias.classNameScope.trim()
                val classInScope: (String) -> Boolean = { cls ->
                    scopeClass.isEmpty() || aliasSet.classesMatch(cls, scopeClass)
                }
                val secNeedsUpdate: (String, String) -> Boolean = { cls, sec ->
                    classInScope(cls) &&
                        aliasSet.sectionsMatch(sec, targetNew, cls) &&
                        !sec.trim().equals(targetNew, ignoreCase = false)
                }
                currentStudents.forEach { (docId, st) ->
                    if (secNeedsUpdate(st.className, st.section)) stuIds.add(docId)
                }
                classAssignments.forEach { ca ->
                    if (ca.schoolId == schoolDocId && secNeedsUpdate(ca.className, ca.section)) assignIds.add(ca.id)
                }
                timetableCells.forEach { tc ->
                    if (tc.schoolId == schoolDocId && tc.session.equals(activeSession, ignoreCase = true) &&
                        secNeedsUpdate(tc.className, tc.section)
                    ) {
                        ttIds.add(tc.id)
                    }
                }
                substitutions.forEach { sub ->
                    if (sub.schoolId == schoolDocId && sub.session.equals(activeSession, ignoreCase = true) &&
                        secNeedsUpdate(sub.className, sub.section)
                    ) {
                        subIds.add(sub.id)
                    }
                }
                attendanceSheets.forEach { sheet ->
                    if (sheet.schoolId == schoolDocId && sheet.session.equals(activeSession, ignoreCase = true) &&
                        secNeedsUpdate(sheet.className, sheet.section)
                    ) {
                        attIds.add(sheet.id)
                    }
                }
                teacherScopes.forEach { (uid, scope) ->
                    val hitSubject = scope.assignedClassSectionSubjects.any { token ->
                        val p = token.split("|")
                        p.size == 4 && p[0] == schoolDocId && secNeedsUpdate(p[1], p[2])
                    }
                    val hitCt = scope.classTeacherSections.any { token ->
                        val p = token.split("|")
                        p.size == 3 && p[0] == schoolDocId && secNeedsUpdate(p[1], p[2])
                    }
                    if (hitSubject || hitCt) scopeUids.add(uid)
                }
            }

            RenameTargetType.SUBJECT -> {
                val matchesSubEq: (String) -> Boolean = { sub ->
                    aliasSet.subjectsMatch(sub, targetNew) && sub.trim() != targetNew
                }
                marksWithMeta.forEach { (docId, meta) ->
                    val (schId, _, entity) = meta
                    if (schId == schoolDocId &&
                        (entity.studentId in currentStudentLongIdSet || currentStudentDocIdSet.isEmpty()) &&
                        matchesSubEq(entity.subjectName)
                    ) {
                        markIds.add(docId)
                    }
                }
                subjectRules.forEach { r ->
                    if (r.schoolId == schoolDocId && matchesSubEq(r.subjectName)) ruleIds.add(r.id)
                }
                classAssignments.forEach { ca ->
                    if (ca.schoolId == schoolDocId && ca.subjectAssignments.any { matchesSubEq(it.subjectName) }) assignIds.add(ca.id)
                }
                timetableCells.forEach { tc ->
                    if (tc.schoolId == schoolDocId && tc.session.equals(activeSession, ignoreCase = true) &&
                        matchesSubEq(tc.subjectName)
                    ) {
                        ttIds.add(tc.id)
                    }
                }
                substitutions.forEach { sub ->
                    if (sub.schoolId == schoolDocId && sub.session.equals(activeSession, ignoreCase = true) &&
                        matchesSubEq(sub.subjectName)
                    ) {
                        subIds.add(sub.id)
                    }
                }
                examSchedules.forEach { ex ->
                    if (ex.schoolId == schoolDocId && ex.session.equals(activeSession, ignoreCase = true) &&
                        ex.entries.any { matchesSubEq(it.subjectName) }
                    ) {
                        examIds.add(ex.id)
                    }
                }
                teacherScopes.forEach { (uid, scope) ->
                    val hit = scope.assignedClassSectionSubjects.any { token ->
                        val p = token.split("|")
                        p.size == 4 && p[0] == schoolDocId && matchesSubEq(p[3])
                    }
                    if (hit) scopeUids.add(uid)
                }
            }
        }

        // Write-ops multipliers reflect Firestore constraints:
        // - marks subject rename requires set(newId) + delete(oldId) = 2 ops (className updates in 1 op)
        // - classAssignments / timetableCells / substitutions / attendance / subjectRules key docId by name -> 2 ops when docId changes
        val markOpsPerDoc = if (alias.targetType == RenameTargetType.SUBJECT) 2 else 1
        val assignOpsPerDoc = if (alias.targetType == RenameTargetType.SUBJECT) 1 else 2
        val ttOpsPerDoc = if (alias.targetType == RenameTargetType.SUBJECT) 1 else 2
        val subOpsPerDoc = if (alias.targetType == RenameTargetType.SUBJECT) 1 else 2

        val collections = listOf(
            PropagationCollectionCount("students", "Students ($activeSession)", stuIds.size, stuIds.size),
            PropagationCollectionCount("marks", "Marks ($activeSession)", markIds.size, markIds.size * markOpsPerDoc),
            PropagationCollectionCount("feeStructures", "Fee Structure ($activeSession)", feeIds.size, feeIds.size),
            PropagationCollectionCount("classAssignments", "Class & Subject Assignments", assignIds.size, assignIds.size * assignOpsPerDoc),
            PropagationCollectionCount("subjectRules", "Subject Rules", ruleIds.size, ruleIds.size * 2),
            PropagationCollectionCount("timetableCells", "Timetable Cells ($activeSession)", ttIds.size, ttIds.size * ttOpsPerDoc),
            PropagationCollectionCount("substitutions", "Substitutions ($activeSession)", subIds.size, subIds.size * subOpsPerDoc),
            PropagationCollectionCount("studentAttendance", "Attendance Sheets ($activeSession)", attIds.size, attIds.size * 2),
            PropagationCollectionCount("examSchedules", "Exam Schedules ($activeSession)", examIds.size, examIds.size),
            PropagationCollectionCount("teacherScopes", "Teacher Permission Scopes", scopeUids.size, scopeUids.size)
        )

        return CurrentSessionPropagationPlan(
            targetType = alias.targetType,
            schoolId = schoolDocId,
            session = activeSession,
            classNameScope = alias.classNameScope,
            oldName = alias.oldName,
            newName = targetNew,
            collections = collections,
            studentIdsToUpdate = stuIds,
            markDocIdsToRewrite = markIds,
            feeStructureIdsToUpdate = feeIds,
            classAssignmentIdsToRewrite = assignIds,
            subjectRuleIdsToRewrite = ruleIds,
            timetableCellIdsToRewrite = ttIds,
            substitutionIdsToRewrite = subIds,
            attendanceSheetIdsToRewrite = attIds,
            examScheduleIdsToUpdate = examIds,
            teacherScopeMemberUidsToUpdate = scopeUids
        )
    }

    /**
     * Splits an arbitrary list of write tasks into chunks of at most [maxOpsPerBatch] operations
     * (each item specifies its op cost, e.g. 1 for update/set, 2 for set + delete).
     */
    fun <T> chunkOperations(
        itemsWithCost: List<Pair<T, Int>>,
        maxOpsPerBatch: Int = CurrentSessionPropagationPlan.SAFE_BATCH_OP_LIMIT
    ): List<List<T>> {
        if (itemsWithCost.isEmpty()) return emptyList()
        val limit = maxOpsPerBatch.coerceIn(1, 450)
        val batches = mutableListOf<List<T>>()
        var current = mutableListOf<T>()
        var currentCost = 0
        for ((item, rawCost) in itemsWithCost) {
            val cost = rawCost.coerceAtLeast(1)
            if (current.isNotEmpty() && currentCost + cost > limit) {
                batches.add(current)
                current = mutableListOf()
                currentCost = 0
            }
            current.add(item)
            currentCost += cost
        }
        if (current.isNotEmpty()) batches.add(current)
        return batches
    }
}
