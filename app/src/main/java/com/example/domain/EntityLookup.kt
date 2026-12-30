package com.example.domain

import com.example.data.SchoolClassEntity
import com.example.data.StudentEntity
import java.util.Locale

data class ResolvedStudentInfo(
    val student: StudentEntity?,
    val studentId: String,
    val name: String,
    val displayNameWithStatus: String,
    val className: String,
    val section: String,
    val classSectionLabel: String,
    val rollNo: Int,
    val admNo: String,
    val guardianName: String,
    val mobile: String,
    val isRemoved: Boolean
) {
    val found: Boolean get() = student != null

    val fullLabel: String
        get() = buildString {
            append(displayNameWithStatus)
            if (classSectionLabel.isNotBlank()) {
                append(" (")
                append(classSectionLabel)
                append(")")
            }
        }
}

data class ResolvedTeacherInfo(
    val teacher: TeacherProfile?,
    val teacherId: String,
    val name: String,
    val displayNameWithStatus: String,
    val shortName: String,
    val shortNameWithStatus: String,
    val isActive: Boolean,
    val isRemoved: Boolean
) {
    val found: Boolean get() = !isRemoved && teacherId.isNotBlank()
}

data class ResolvedRouteStopInfo(
    val route: TransportRouteRecord?,
    val stop: TransportStop?,
    val routeId: String,
    val routeName: String,
    val routeNameWithStatus: String,
    val stopId: String,
    val stopName: String,
    val stopNameWithStatus: String,
    val isRouteRemoved: Boolean,
    val isStopRemoved: Boolean
) {
    val routeFound: Boolean get() = route != null
    val stopFound: Boolean get() = stop != null

    val combinedRouteStopLabel: String
        get() = buildString {
            append(routeNameWithStatus.ifBlank { "No Route" })
            if (stopNameWithStatus.isNotBlank()) {
                append(" • ")
                append(stopNameWithStatus)
            }
        }
}

data class ResolvedClassInfo(
    val schoolClass: SchoolClassEntity?,
    val classId: Long,
    val className: String,
    val section: String,
    val classSectionLabel: String,
    val isRemoved: Boolean
) {
    val found: Boolean get() = schoolClass != null

    val classSectionCompact: String
        get() = when {
            className.isBlank() -> section.ifBlank { "A" }
            section.isBlank() -> className
            else -> "$className-$section"
        }
}

data class ResolvedPickupInfo(
    val pickupPerson: AuthorizedPickupPerson?,
    val pickupPersonId: String,
    val personName: String,
    val displayNameWithStatus: String,
    val relation: String,
    val mobile: String,
    val isRemoved: Boolean
) {
    val found: Boolean get() = pickupPerson != null
}

/**
 * Shared read-time in-memory resolver for Task N4.
 *
 * Resolves live display names/class/section/roll/admNo/teacher/route/stop/pickup from already-loaded
 * state without any database writes, migrations, or extra network calls.
 * When a referenced entity ID (or admission number key) no longer exists in the loaded collection,
 * falls back to the stored text and marks `isRemoved = true` with a `"(removed)"` suffix.
 */
class EntityLookup(
    students: List<StudentEntity> = emptyList(),
    studentDocIdByLongId: Map<Long, String> = emptyMap(),
    schoolDocIdByLongId: Map<Long, String> = emptyMap(),
    teachers: List<TeacherProfile> = emptyList(),
    staffSalaryProfiles: List<StaffSalaryProfileRecord> = emptyList(),
    transportRoutes: List<TransportRouteRecord> = emptyList(),
    schoolClasses: List<SchoolClassEntity> = emptyList(),
    authorizedPickups: List<AuthorizedPickupPerson> = emptyList(),
    private val defaultSchoolDocId: String = "",
    private val defaultSession: String = "",
    val aliasSet: NameAliasSet = NameAliasSet.EMPTY
) {
    companion object {
        const val REMOVED_SUFFIX = " (removed)"
        val EMPTY = EntityLookup()

        fun formatRemovedLabel(base: String): String {
            val trimmed = base.trim()
            if (trimmed.isEmpty()) return "Unknown$REMOVED_SUFFIX"
            return if (trimmed.endsWith(REMOVED_SUFFIX, ignoreCase = true)) {
                trimmed
            } else {
                "$trimmed$REMOVED_SUFFIX"
            }
        }

        fun buildShortTeacherName(name: String): String {
            val clean = name.removeSuffix(REMOVED_SUFFIX).trim()
            if (clean.isBlank()) return ""
            val parts = clean.split(Regex("\\s+")).filter { it.isNotBlank() }
            return when {
                parts.size == 1 -> parts[0].take(10)
                else -> {
                    val firstCluster = extractGraphemeClusters(parts.first(), 1).firstOrNull().orEmpty().uppercase(java.util.Locale.ROOT)
                    "$firstCluster. ${parts.last().take(9)}"
                }
            }
        }
    }

    private val schoolClassById: Map<Long, SchoolClassEntity> =
        schoolClasses.associateBy { it.id }

    private val schoolClassBySchoolAndName: Map<String, SchoolClassEntity> =
        buildMap {
            for (sc in schoolClasses) {
                val docId = schoolDocIdByLongId[sc.schoolId].orEmpty()
                val eqNames = aliasSet.equivalentClassNames(sc.name).ifEmpty { listOf(sc.name) }
                for (nameVariant in eqNames) {
                    val norm = nameVariant.trim().uppercase(Locale.ROOT)
                    if (norm.isEmpty()) continue
                    val keyWithDoc = "${docId.lowercase(Locale.ROOT)}|$norm"
                    putIfAbsent(keyWithDoc, sc)
                    val keyWithLong = "${sc.schoolId}|$norm"
                    putIfAbsent(keyWithLong, sc)
                    val keyNameOnly = "|$norm"
                    putIfAbsent(keyNameOnly, sc)
                }
            }
        }

    private val studentByDocId: Map<String, StudentEntity> =
        buildMap {
            for (s in students) {
                val explicitDocId = studentDocIdByLongId[s.id]?.trim().orEmpty()
                if (explicitDocId.isNotEmpty()) {
                    put(explicitDocId, s)
                    put(explicitDocId.lowercase(Locale.ROOT), s)
                }
                val syntheticDocId = "stu_${s.id}"
                putIfAbsent(syntheticDocId, s)
                putIfAbsent(syntheticDocId.lowercase(Locale.ROOT), s)
                val numericId = s.id.toString()
                putIfAbsent(numericId, s)
            }
        }

    private val docIdByStudentLongId: Map<Long, String> =
        buildMap {
            for (s in students) {
                val explicitDocId = studentDocIdByLongId[s.id]?.trim().orEmpty()
                put(s.id, explicitDocId.ifEmpty { "stu_${s.id}" })
            }
        }

    private val studentBySchoolSessionAdmNo: Map<String, StudentEntity> =
        buildMap {
            for (s in students) {
                val adm = s.admNo.trim().lowercase(Locale.ROOT)
                if (adm.isEmpty()) continue
                val schDoc = schoolDocIdByLongId[s.schoolId]?.trim().orEmpty().lowercase(Locale.ROOT)
                val sess = s.session.trim().lowercase(Locale.ROOT)
                if (schDoc.isNotEmpty() && sess.isNotEmpty()) {
                    put("$schDoc|$sess|$adm", s)
                }
                if (schDoc.isNotEmpty()) {
                    putIfAbsent("$schDoc||$adm", s)
                }
                if (sess.isNotEmpty()) {
                    putIfAbsent("|$sess|$adm", s)
                }
                putIfAbsent("${s.schoolId}|$sess|$adm", s)
                putIfAbsent("${s.schoolId}||$adm", s)
                putIfAbsent("||$adm", s)
            }
        }

    private val hasLoadedTeachers: Boolean = teachers.isNotEmpty()

    private val teacherById: Map<String, TeacherProfile> =
        buildMap {
            for (t in teachers) {
                val id = t.id.trim()
                if (id.isNotEmpty()) {
                    put(id, t)
                    put(id.lowercase(Locale.ROOT), t)
                }
            }
        }

    private val teacherByUid: Map<String, TeacherProfile> =
        buildMap {
            for (t in teachers) {
                val uid = t.linkedMemberUid.trim()
                if (uid.isNotEmpty()) {
                    put(uid, t)
                    put(uid.lowercase(Locale.ROOT), t)
                }
            }
        }

    private val salaryProfileByStaffId: Map<String, StaffSalaryProfileRecord> =
        buildMap {
            for (p in staffSalaryProfiles) {
                val staffId = p.staffId.trim()
                if (staffId.isNotEmpty()) {
                    put(staffId, p)
                    put(staffId.lowercase(Locale.ROOT), p)
                }
                val id = p.id.trim()
                if (id.isNotEmpty()) {
                    putIfAbsent(id, p)
                    putIfAbsent(id.lowercase(Locale.ROOT), p)
                }
                val uid = p.linkedMemberUid.trim()
                if (uid.isNotEmpty()) {
                    putIfAbsent(uid, p)
                    putIfAbsent(uid.lowercase(Locale.ROOT), p)
                }
            }
        }

    private val routeById: Map<String, TransportRouteRecord> =
        buildMap {
            for (r in transportRoutes) {
                val id = r.id.trim()
                if (id.isNotEmpty()) {
                    put(id, r)
                    put(id.lowercase(Locale.ROOT), r)
                }
            }
        }

    private val routeByNameFallback: Map<String, TransportRouteRecord> =
        buildMap {
            for (r in transportRoutes) {
                val name = r.routeName.trim().lowercase(Locale.ROOT)
                if (name.isNotEmpty()) {
                    putIfAbsent(name, r)
                }
            }
        }

    private val pickupById: Map<String, AuthorizedPickupPerson> =
        buildMap {
            for (p in authorizedPickups) {
                val docId = p.id.trim()
                if (docId.isNotEmpty()) {
                    put(docId, p)
                    put(docId.lowercase(Locale.ROOT), p)
                }
            }
        }

    /**
     * Resolves current class & section for a live [StudentEntity], checking `schoolClasses` by `classId`
     * first so a renamed class updates dynamically, and falling back to `student.className`.
     */
    fun resolveClassForStudent(student: StudentEntity): ResolvedClassInfo {
        val matchedClass = if (student.classId > 0L) schoolClassById[student.classId] else null
        val canonClass = aliasSet.canonicalClassName(
            matchedClass?.name?.trim()?.ifBlank { student.className.trim() } ?: student.className.trim()
        )
        val liveSection = aliasSet.canonicalSectionName(
            student.section.trim().ifBlank { "A" },
            canonClass
        ).ifBlank { "A" }
        val label = if (canonClass.isBlank()) {
            ""
        } else if (liveSection.isBlank()) {
            canonClass
        } else {
            "$canonClass - $liveSection"
        }
        return ResolvedClassInfo(
            schoolClass = matchedClass,
            classId = student.classId,
            className = canonClass,
            section = liveSection,
            classSectionLabel = label,
            isRemoved = false
        )
    }

    /**
     * Resolves a class/section by `classId` or key (`className` + `section`), including alias chains.
     */
    fun resolveClassAndSection(
        classId: Long = 0L,
        storedClassName: String = "",
        storedSection: String = "",
        schoolDocId: String = defaultSchoolDocId
    ): ResolvedClassInfo {
        val byId = if (classId > 0L) schoolClassById[classId] else null
        val normSchool = schoolDocId.trim().lowercase(Locale.ROOT)
        val normClass = storedClassName.trim().uppercase(Locale.ROOT)
        val canonQueryClass = aliasSet.canonicalClassName(storedClassName).trim().uppercase(Locale.ROOT)
        val byKey = if (byId == null && normClass.isNotEmpty()) {
            schoolClassBySchoolAndName["$normSchool|$canonQueryClass"]
                ?: schoolClassBySchoolAndName["$normSchool|$normClass"]
                ?: schoolClassBySchoolAndName["|$canonQueryClass"]
                ?: schoolClassBySchoolAndName["|$normClass"]
        } else {
            null
        }
        val resolvedEntity = byId ?: byKey
        val isRemoved = classId > 0L && schoolClassById.isNotEmpty() && byId == null
        val baseClassName = aliasSet.canonicalClassName(
            resolvedEntity?.name?.trim()?.ifBlank { storedClassName.trim() } ?: storedClassName.trim()
        )
        val finalClassName = if (isRemoved && baseClassName.isNotEmpty()) {
            formatRemovedLabel(baseClassName)
        } else {
            baseClassName
        }
        val section = if (storedSection.isBlank()) "" else aliasSet.canonicalSectionName(storedSection, baseClassName)
        val label = when {
            finalClassName.isBlank() -> section
            section.isBlank() -> finalClassName
            else -> "$finalClassName - $section"
        }
        return ResolvedClassInfo(
            schoolClass = resolvedEntity,
            classId = resolvedEntity?.id ?: classId,
            className = finalClassName,
            section = section,
            classSectionLabel = label,
            isRemoved = isRemoved
        )
    }

    fun resolveSubjectName(rawSubject: String): String =
        aliasSet.canonicalSubjectName(rawSubject)

    /**
     * Resolves a student by `studentId` (Firestore doc ID, `"stu_<id>"`, numeric ID, or `"adm:<admNo>"`)
     * and/or by `storedAdmNo` within the same school and session.
     *
     * If the student was deleted from the live roster, returns the stored fallback values with
     * `isRemoved = true` and `displayNameWithStatus = "<storedName> (removed)"`.
     */
    fun resolveStudent(
        studentIdOrKey: String?,
        storedName: String = "",
        storedClassName: String = "",
        storedSection: String = "",
        storedRollNo: Int = 0,
        storedAdmNo: String = "",
        storedGuardianName: String = "",
        storedMobile: String = "",
        schoolDocId: String = defaultSchoolDocId,
        session: String = defaultSession
    ): ResolvedStudentInfo {
        val rawKey = studentIdOrKey?.trim().orEmpty()
        val isAdmPrefix = rawKey.startsWith("adm:", ignoreCase = true)
        val admFromKey = if (isAdmPrefix) rawKey.substringAfter(":").trim() else ""
        val effectiveAdmNo = storedAdmNo.trim().ifEmpty { admFromKey }

        // 1. Direct lookup by studentId
        val byDocId = if (rawKey.isNotEmpty() && !isAdmPrefix) {
            studentByDocId[rawKey] ?: studentByDocId[rawKey.lowercase(Locale.ROOT)]
        } else {
            null
        }

        // 2. Fallback lookup by admNo within same school & session
        val byAdmNo = if (byDocId == null && effectiveAdmNo.isNotEmpty()) {
            findStudentByAdmNoInternal(
                admNo = effectiveAdmNo,
                schoolDocId = schoolDocId.ifBlank { defaultSchoolDocId },
                session = session.ifBlank { defaultSession }
            )
        } else {
            null
        }

        // 3. Also check if rawKey itself was stored as an admission number
        val byRawKeyAsAdm = if (byDocId == null && byAdmNo == null && rawKey.isNotEmpty() && !isAdmPrefix) {
            findStudentByAdmNoInternal(
                admNo = rawKey,
                schoolDocId = schoolDocId.ifBlank { defaultSchoolDocId },
                session = session.ifBlank { defaultSession }
            )
        } else {
            null
        }

        val matched = byDocId ?: byAdmNo ?: byRawKeyAsAdm
        if (matched != null) {
            val resolvedClass = resolveClassForStudent(matched)
            val resolvedDocId = docIdByStudentLongId[matched.id] ?: rawKey.ifEmpty { "stu_${matched.id}" }
            val liveName = matched.name.trim().ifBlank { storedName.trim().ifBlank { "Student" } }
            val liveGuardian = matched.fatherName.trim()
                .ifBlank { matched.motherName.trim() }
                .ifBlank { storedGuardianName.trim() }
            val liveMobile = matched.mobile.trim()
                .ifBlank { matched.secondMobile.trim() }
                .ifBlank { storedMobile.trim() }
            return ResolvedStudentInfo(
                student = matched,
                studentId = resolvedDocId,
                name = liveName,
                displayNameWithStatus = liveName,
                className = resolvedClass.className,
                section = resolvedClass.section,
                classSectionLabel = resolvedClass.classSectionLabel,
                rollNo = matched.rollNo,
                admNo = matched.admNo.trim().ifBlank { effectiveAdmNo },
                guardianName = liveGuardian,
                mobile = liveMobile,
                isRemoved = false
            )
        }

        // Not found in live roster
        val hasIdentifier = rawKey.isNotEmpty() || effectiveAdmNo.isNotEmpty()
        val fallbackBaseName = storedName.trim()
            .ifBlank { if (effectiveAdmNo.isNotEmpty()) "Adm $effectiveAdmNo" else rawKey }
            .ifBlank { "Unknown Student" }
        val displayWithStatus = if (hasIdentifier) {
            formatRemovedLabel(fallbackBaseName)
        } else {
            fallbackBaseName
        }

        // Split storedClassName if it already contains " - " (e.g. "10 - A") and storedSection is blank
        val cleanClass: String
        val cleanSec: String
        if (storedSection.isBlank() && storedClassName.contains(" - ")) {
            cleanClass = storedClassName.substringBefore(" - ").trim()
            cleanSec = storedClassName.substringAfter(" - ").trim()
        } else {
            cleanClass = storedClassName.trim()
            cleanSec = storedSection.trim()
        }
        val classSectionLabel = when {
            cleanClass.isBlank() -> cleanSec
            cleanSec.isBlank() -> cleanClass
            else -> "$cleanClass - $cleanSec"
        }

        return ResolvedStudentInfo(
            student = null,
            studentId = rawKey,
            name = fallbackBaseName,
            displayNameWithStatus = displayWithStatus,
            className = cleanClass,
            section = cleanSec,
            classSectionLabel = classSectionLabel,
            rollNo = storedRollNo,
            admNo = effectiveAdmNo,
            guardianName = storedGuardianName.trim(),
            mobile = storedMobile.trim(),
            isRemoved = hasIdentifier
        )
    }

    /**
     * Resolves a student strictly by admission number within the given (or default) school and session.
     */
    fun resolveStudentByAdmNo(
        admNo: String,
        storedName: String = "",
        storedClassName: String = "",
        storedSection: String = "",
        storedRollNo: Int = 0,
        schoolDocId: String = defaultSchoolDocId,
        session: String = defaultSession
    ): ResolvedStudentInfo {
        val cleanAdm = admNo.removePrefix("adm:").removePrefix("ADM:").trim()
        return resolveStudent(
            studentIdOrKey = if (cleanAdm.isNotEmpty()) "adm:$cleanAdm" else "",
            storedName = storedName,
            storedClassName = storedClassName,
            storedSection = storedSection,
            storedRollNo = storedRollNo,
            storedAdmNo = cleanAdm,
            schoolDocId = schoolDocId,
            session = session
        )
    }

    private fun findStudentByAdmNoInternal(
        admNo: String,
        schoolDocId: String,
        session: String
    ): StudentEntity? {
        val adm = admNo.trim().lowercase(Locale.ROOT)
        if (adm.isEmpty()) return null
        val sch = schoolDocId.trim().lowercase(Locale.ROOT)
        val sess = session.trim().lowercase(Locale.ROOT)
        if (sch.isNotEmpty() && sess.isNotEmpty()) {
            studentBySchoolSessionAdmNo["$sch|$sess|$adm"]?.let { return it }
        }
        if (sch.isNotEmpty()) {
            studentBySchoolSessionAdmNo["$sch||$adm"]?.let { return it }
        }
        if (sess.isNotEmpty()) {
            studentBySchoolSessionAdmNo["|$sess|$adm"]?.let { return it }
        }
        return studentBySchoolSessionAdmNo["||$adm"]
    }

    /**
     * Resolves a teacher by `teacherId` (or `linkedMemberUid`).
     * Falls back to `storedName` with `"(removed)"` when `teacherId` is non-blank and the teacher no longer exists.
     */
    fun resolveTeacher(
        teacherId: String?,
        storedName: String = "",
        teacherUid: String = ""
    ): ResolvedTeacherInfo {
        val cleanId = teacherId?.trim().orEmpty()
        val cleanUid = teacherUid.trim()

        val matched = when {
            cleanId.isNotEmpty() -> teacherById[cleanId]
                ?: teacherById[cleanId.lowercase(Locale.ROOT)]
                ?: teacherByUid[cleanId]
                ?: teacherByUid[cleanId.lowercase(Locale.ROOT)]
            cleanUid.isNotEmpty() -> teacherByUid[cleanUid]
                ?: teacherByUid[cleanUid.lowercase(Locale.ROOT)]
            else -> null
        }

        if (matched != null) {
            val liveName = matched.name.trim().ifBlank { storedName.trim().ifBlank { cleanId } }
            val short = buildShortTeacherName(liveName)
            return ResolvedTeacherInfo(
                teacher = matched,
                teacherId = matched.id,
                name = liveName,
                displayNameWithStatus = liveName,
                shortName = short,
                shortNameWithStatus = short,
                isActive = matched.active,
                isRemoved = false
            )
        }

        val hasIdentifier = cleanId.isNotEmpty() || cleanUid.isNotEmpty()
        val fallbackBase = storedName.trim()
            .ifBlank { cleanId.ifBlank { cleanUid } }
            .ifBlank { "Unassigned" }
        val displayWithStatus = if (hasIdentifier) {
            formatRemovedLabel(fallbackBase)
        } else {
            fallbackBase
        }
        val shortBase = buildShortTeacherName(fallbackBase)
        val shortWithStatus = if (hasIdentifier) {
            formatRemovedLabel(shortBase.ifBlank { fallbackBase })
        } else {
            shortBase
        }
        return ResolvedTeacherInfo(
            teacher = null,
            teacherId = cleanId.ifBlank { cleanUid },
            name = fallbackBase,
            displayNameWithStatus = displayWithStatus,
            shortName = shortBase,
            shortNameWithStatus = shortWithStatus,
            isActive = false,
            isRemoved = hasIdentifier
        )
    }

    /**
     * Resolves a staff member for Salary screens (`StaffSalaryProfileRecord`, `SalaryMonthlyRecord`,
     * `StaffSalaryAdvanceRecord`).
     *
     * Priority:
     * 1. Live `TeacherProfile` by `staffId` or `staffUid` (so renaming a teacher updates all salary records).
     * 2. If `isTeachingStaff == true` and teachers are loaded, a missing teacher is marked `isRemoved = true`
     *    (`"<storedName> (removed)"`).
     * 3. Live `StaffSalaryProfileRecord` by `staffId` or `staffUid` for non-teaching staff.
     * 4. If not found in either master list and `staffId` is non-blank, returns `storedName` with `"(removed)"`.
     */
    fun resolveStaff(
        staffId: String?,
        staffUid: String = "",
        storedName: String = "",
        isTeachingStaff: Boolean? = null
    ): ResolvedTeacherInfo {
        val cleanId = staffId?.trim().orEmpty()
        val cleanUid = staffUid.trim()

        val matchedTeacher = when {
            cleanId.isNotEmpty() -> teacherById[cleanId]
                ?: teacherById[cleanId.lowercase(Locale.ROOT)]
                ?: teacherByUid[cleanId]
                ?: teacherByUid[cleanId.lowercase(Locale.ROOT)]
            cleanUid.isNotEmpty() -> teacherByUid[cleanUid]
                ?: teacherByUid[cleanUid.lowercase(Locale.ROOT)]
            else -> null
        }

        if (matchedTeacher != null) {
            val liveName = matchedTeacher.name.trim().ifBlank { storedName.trim().ifBlank { cleanId } }
            val short = buildShortTeacherName(liveName)
            return ResolvedTeacherInfo(
                teacher = matchedTeacher,
                teacherId = matchedTeacher.id,
                name = liveName,
                displayNameWithStatus = liveName,
                shortName = short,
                shortNameWithStatus = short,
                isActive = matchedTeacher.active,
                isRemoved = false
            )
        }

        val matchedProfile = when {
            cleanId.isNotEmpty() -> salaryProfileByStaffId[cleanId]
                ?: salaryProfileByStaffId[cleanId.lowercase(Locale.ROOT)]
            cleanUid.isNotEmpty() -> salaryProfileByStaffId[cleanUid]
                ?: salaryProfileByStaffId[cleanUid.lowercase(Locale.ROOT)]
            else -> null
        }

        val effectiveIsTeaching = isTeachingStaff ?: matchedProfile?.isTeachingStaff ?: false

        // If this record is for teaching staff and we have loaded teachers, but the teacher was deleted from teachers:
        if (effectiveIsTeaching && hasLoadedTeachers && (cleanId.isNotEmpty() || cleanUid.isNotEmpty())) {
            val fallbackBase = storedName.trim()
                .ifBlank { matchedProfile?.staffName?.trim().orEmpty() }
                .ifBlank { cleanId.ifBlank { cleanUid } }
            val displayWithStatus = formatRemovedLabel(fallbackBase)
            val shortBase = buildShortTeacherName(fallbackBase)
            return ResolvedTeacherInfo(
                teacher = null,
                teacherId = cleanId.ifBlank { cleanUid },
                name = fallbackBase,
                displayNameWithStatus = displayWithStatus,
                shortName = shortBase,
                shortNameWithStatus = formatRemovedLabel(shortBase),
                isActive = false,
                isRemoved = true
            )
        }

        if (matchedProfile != null) {
            val liveName = matchedProfile.staffName.trim().ifBlank { storedName.trim().ifBlank { cleanId } }
            val short = buildShortTeacherName(liveName)
            return ResolvedTeacherInfo(
                teacher = null,
                teacherId = matchedProfile.staffId.ifBlank { matchedProfile.id },
                name = liveName,
                displayNameWithStatus = liveName,
                shortName = short,
                shortNameWithStatus = short,
                isActive = matchedProfile.active,
                isRemoved = false
            )
        }

        val hasIdentifier = cleanId.isNotEmpty() || cleanUid.isNotEmpty()
        val fallbackBase = storedName.trim()
            .ifBlank { cleanId.ifBlank { cleanUid } }
            .ifBlank { "Unknown Staff" }
        val displayWithStatus = if (hasIdentifier) {
            formatRemovedLabel(fallbackBase)
        } else {
            fallbackBase
        }
        val shortBase = buildShortTeacherName(fallbackBase)
        return ResolvedTeacherInfo(
            teacher = null,
            teacherId = cleanId.ifBlank { cleanUid },
            name = fallbackBase,
            displayNameWithStatus = displayWithStatus,
            shortName = shortBase,
            shortNameWithStatus = if (hasIdentifier) formatRemovedLabel(shortBase) else shortBase,
            isActive = false,
            isRemoved = hasIdentifier
        )
    }

    /**
     * Resolves a transport route and stop by ID, falling back to stored names with `"(removed)"`
     * when a referenced route or stop no longer exists.
     */
    fun resolveRouteAndStop(
        routeId: String?,
        stopId: String? = "",
        storedRouteName: String = "",
        storedStopName: String = ""
    ): ResolvedRouteStopInfo {
        val cleanRouteId = routeId?.trim().orEmpty()
        val cleanStopId = stopId?.trim().orEmpty()
        val cleanStoredRoute = storedRouteName.substringBefore(" -").trim()
        val cleanStoredStop = storedStopName.trim()

        val matchedRoute = when {
            cleanRouteId.isNotEmpty() -> routeById[cleanRouteId]
                ?: routeById[cleanRouteId.lowercase(Locale.ROOT)]
            cleanStoredRoute.isNotEmpty() -> routeByNameFallback[cleanStoredRoute.lowercase(Locale.ROOT)]
            else -> null
        }

        val hasRouteRef = cleanRouteId.isNotEmpty() || cleanStoredRoute.isNotEmpty()
        val isRouteRemoved = matchedRoute == null && hasRouteRef

        val baseRouteName = matchedRoute?.routeName?.trim()
            ?.ifBlank { cleanStoredRoute.ifBlank { cleanRouteId } }
            ?: cleanStoredRoute.ifBlank { cleanRouteId }

        val routeNameWithStatus = when {
            !hasRouteRef -> "No Route"
            isRouteRemoved -> formatRemovedLabel(baseRouteName.ifBlank { "Route" })
            else -> baseRouteName
        }

        val matchedStop = if (matchedRoute != null) {
            when {
                cleanStopId.isNotEmpty() -> matchedRoute.stops.firstOrNull {
                    it.stopId.equals(cleanStopId, ignoreCase = true)
                }
                cleanStoredStop.isNotEmpty() -> matchedRoute.stops.firstOrNull {
                    it.stopName.equals(cleanStoredStop, ignoreCase = true)
                }
                else -> null
            }
        } else {
            null
        }

        val hasStopRef = cleanStopId.isNotEmpty() || cleanStoredStop.isNotEmpty()
        val isStopRemoved = matchedStop == null && hasStopRef

        val baseStopName = matchedStop?.stopName?.trim()
            ?.ifBlank { cleanStoredStop.ifBlank { cleanStopId } }
            ?: cleanStoredStop.ifBlank { cleanStopId }

        val stopNameWithStatus = when {
            !hasStopRef -> ""
            isStopRemoved -> formatRemovedLabel(baseStopName.ifBlank { "Stop" })
            else -> baseStopName
        }

        return ResolvedRouteStopInfo(
            route = matchedRoute,
            stop = matchedStop,
            routeId = matchedRoute?.id ?: cleanRouteId,
            routeName = baseRouteName.ifBlank { "No Route" },
            routeNameWithStatus = routeNameWithStatus,
            stopId = matchedStop?.stopId ?: cleanStopId,
            stopName = baseStopName,
            stopNameWithStatus = stopNameWithStatus,
            isRouteRemoved = isRouteRemoved,
            isStopRemoved = isStopRemoved
        )
    }

    /**
     * Convenience helper to resolve a student's assigned transport route and stop.
     */
    fun resolveStudentTransport(student: StudentEntity): ResolvedRouteStopInfo {
        return resolveRouteAndStop(
            routeId = student.transportRouteId,
            stopId = student.transportStopId,
            storedRouteName = student.transportRouteName,
            storedStopName = student.transportStopName
        )
    }

    /**
     * Resolves an authorised pickup person by `pickupPersonId`.
     * When `pickupPersonId` is non-blank and the person was deleted, returns `storedName` with `"(removed)"`.
     */
    fun resolveAuthorizedPickup(
        pickupPersonId: String?,
        storedName: String = "",
        storedRelation: String = "",
        storedMobile: String = ""
    ): ResolvedPickupInfo {
        val cleanId = pickupPersonId?.trim().orEmpty()
        val matched = if (cleanId.isNotEmpty()) {
            pickupById[cleanId] ?: pickupById[cleanId.lowercase(Locale.ROOT)]
        } else {
            null
        }

        if (matched != null) {
            val liveName = matched.personName.trim().ifBlank { storedName.trim().ifBlank { cleanId } }
            return ResolvedPickupInfo(
                pickupPerson = matched,
                pickupPersonId = matched.id.ifBlank { cleanId },
                personName = liveName,
                displayNameWithStatus = liveName,
                relation = matched.relation.trim().ifBlank { storedRelation.trim() },
                mobile = matched.mobile.trim().ifBlank { storedMobile.trim() },
                isRemoved = false
            )
        }

        val hasId = cleanId.isNotEmpty()
        val fallbackBase = storedName.trim().ifBlank { cleanId }.ifBlank { "Unknown Pickup Person" }
        val displayWithStatus = if (hasId) {
            formatRemovedLabel(fallbackBase)
        } else {
            fallbackBase
        }
        return ResolvedPickupInfo(
            pickupPerson = null,
            pickupPersonId = cleanId,
            personName = fallbackBase,
            displayNameWithStatus = displayWithStatus,
            relation = storedRelation.trim(),
            mobile = storedMobile.trim(),
            isRemoved = hasId
        )
    }
}
