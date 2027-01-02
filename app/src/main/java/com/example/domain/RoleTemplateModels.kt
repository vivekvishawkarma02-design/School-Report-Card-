package com.example.domain

/**
 * Task J1: Role presets, 5-section module grouping, permission change diffing,
 * saved-role validation, and join-form validation.
 * Pure Kotlin domain layer (zero Android/Firebase imports) for direct JUnit testing.
 */

/**
 * The 5 app sections grouping all 23 [AppModule] entries for clean permission review & editing.
 */
enum class PermissionSection(
    val title: String,
    val shortTitle: String,
    val modules: List<AppModule>
) {
    STUDENTS_ADMISSIONS(
        title = "Students & Admissions",
        shortTitle = "Students",
        modules = listOf(
            AppModule.STUDENTS,
            AppModule.STUDENT_REGISTER,
            AppModule.ENQUIRY,
            AppModule.CERTIFICATES,
            AppModule.SESSION_PROMOTION
        )
    ),
    ACADEMICS_EXAMS(
        title = "Academics & Exams",
        shortTitle = "Academics",
        modules = listOf(
            AppModule.MARKS,
            AppModule.CO_SCHOLASTIC,
            AppModule.EXAMS,
            AppModule.REPORTS,
            AppModule.RESULT_ANALYSIS
        )
    ),
    DAILY_CAMPUS(
        title = "Daily Campus & Teaching",
        shortTitle = "Campus",
        modules = listOf(
            AppModule.ATTENDANCE,
            AppModule.TIMETABLE,
            AppModule.CLASS_DIARY,
            AppModule.STUDENT_REMARKS,
            AppModule.GATE
        )
    ),
    FINANCE_OPERATIONS(
        title = "Fees, Cash & Operations",
        shortTitle = "Finance",
        modules = listOf(
            AppModule.FEES,
            AppModule.CASH_BOOK,
            AppModule.STOCK,
            AppModule.TRANSPORT,
            AppModule.SALARY
        )
    ),
    ADMINISTRATION(
        title = "Staff & School Setup",
        shortTitle = "Staff",
        modules = listOf(
            AppModule.TEACHERS,
            AppModule.MEMBERS,
            AppModule.SETTINGS
        )
    );

    companion object {
        val allCoveredModules: List<AppModule>
            get() = entries.flatMap { it.modules }
    }
}

/**
 * Ready-made role presets shown to the Owner when approving a join request or editing access.
 */
enum class RolePresetOption(
    val label: String,
    val subtitle: String,
    val underlyingRole: OrgRole,
    val defaultCustomRoleName: String,
    val labelHi: String = label,
    val subtitleHi: String = subtitle
) {
    TEACHER(
        label = "Teacher",
        subtitle = "Marks, co-scholastic, students (view), reports & timetable (view)",
        underlyingRole = OrgRole.TEACHER,
        defaultCustomRoleName = "",
        labelHi = "शिक्षक",
        subtitleHi = "अंक, सह-शैक्षिक, छात्र (देखें), रिपोर्ट और टाइमटेबल (देखें)"
    ),
    OFFICE_STAFF(
        label = "Office Staff",
        subtitle = "Students, admissions, fees, cash book, certificates, exams & transport",
        underlyingRole = OrgRole.OFFICE_OPERATOR,
        defaultCustomRoleName = "",
        labelHi = "ऑफिस स्टाफ",
        subtitleHi = "छात्र, प्रवेश, फीस, कैश बुक, प्रमाणपत्र, परीक्षा और ट्रांसपोर्ट"
    ),
    FEE_CLERK(
        label = "Fee Clerk",
        subtitle = "Fee collection, receipts, dues, cash book (view), students & transport (view)",
        underlyingRole = OrgRole.OTHER,
        defaultCustomRoleName = "Fee Clerk",
        labelHi = "फीस क्लर्क",
        subtitleHi = "फीस संग्रह, रसीद, बकाया, कैश बुक (देखें), छात्र और ट्रांसपोर्ट (देखें)"
    ),
    LIBRARIAN(
        label = "Librarian",
        subtitle = "Library catalog, book issue/return, reports, stock (edit) & students (view)",
        underlyingRole = OrgRole.OTHER,
        defaultCustomRoleName = "Librarian",
        labelHi = "लाइब्रेरियन",
        subtitleHi = "लाइब्रेरी कैटलॉग, पुस्तक जारी/वापसी, रिपोर्ट, स्टॉक (संपादन) और छात्र (देखें)"
    ),
    DRIVER(
        label = "Driver",
        subtitle = "Driver/Helper can only use the School Transport app (no school module access)",
        underlyingRole = OrgRole.DRIVER,
        defaultCustomRoleName = "",
        labelHi = "ड्राइवर",
        subtitleHi = "ड्राइवर/हेल्पर केवल School Transport ऐप का उपयोग कर सकते हैं (स्कूल मॉड्यूल एक्सेस नहीं)"
    ),
    HELPER(
        label = "Helper / Conductor",
        subtitle = "Driver/Helper can only use the School Transport app (no school module access)",
        underlyingRole = OrgRole.HELPER,
        defaultCustomRoleName = "",
        labelHi = "हेल्पर / कंडक्टर",
        subtitleHi = "ड्राइवर/हेल्पर केवल School Transport ऐप का उपयोग कर सकते हैं (स्कूल मॉड्यूल एक्सेस नहीं)"
    ),
    OTHER(
        label = "Other (Custom Role)",
        subtitle = "Pick a custom role name and choose None / View / Edit per module",
        underlyingRole = OrgRole.OTHER,
        defaultCustomRoleName = "",
        labelHi = "अन्य (कस्टम रोल)",
        subtitleHi = "कस्टम रोल नाम चुनें और प्रत्येक मॉड्यूल के लिए कोई नहीं / देखें / संपादन चुनें"
    );

    val isTransportOnly: Boolean
        get() = underlyingRole.isTransportOnly

    fun localizedLabel(isHindi: Boolean): String = com.example.domain.i18n.suiteUiStr(isHindi, labelHi, label)

    fun localizedSubtitle(isHindi: Boolean): String = com.example.domain.i18n.suiteUiStr(isHindi, subtitleHi, subtitle)

    fun defaultPermissions(): MemberPermissions = when (this) {
        TEACHER -> MemberPermissions.presetFor(OrgRole.TEACHER)
        OFFICE_STAFF -> MemberPermissions.presetFor(OrgRole.OFFICE_OPERATOR)
        FEE_CLERK -> FEE_CLERK_PERMISSIONS
        LIBRARIAN -> LIBRARIAN_PERMISSIONS
        DRIVER -> MemberPermissions.presetFor(OrgRole.DRIVER)
        HELPER -> MemberPermissions.presetFor(OrgRole.HELPER)
        OTHER -> MemberPermissions()
    }

    companion object {
        val FEE_CLERK_PERMISSIONS: MemberPermissions = MemberPermissions(
            students = AccessLevel.VIEW,
            studentRegister = AccessLevel.VIEW,
            reports = AccessLevel.VIEW,
            fees = AccessLevel.EDIT,
            cashBook = AccessLevel.VIEW,
            stock = AccessLevel.VIEW,
            transport = AccessLevel.VIEW
        )

        val LIBRARIAN_PERMISSIONS: MemberPermissions = MemberPermissions(
            students = AccessLevel.VIEW,
            reports = AccessLevel.VIEW,
            stock = AccessLevel.EDIT
        )

        fun visibleOptions(@Suppress("UNUSED_PARAMETER") actorIsOwner: Boolean = true): List<RolePresetOption> =
            entries

        fun inferFromMember(role: OrgRole, customRoleName: String): RolePresetOption = when {
            role == OrgRole.DRIVER -> DRIVER
            role == OrgRole.HELPER -> HELPER
            role == OrgRole.TEACHER && customRoleName.isBlank() -> TEACHER
            role == OrgRole.OFFICE_OPERATOR && customRoleName.isBlank() -> OFFICE_STAFF
            role == OrgRole.OTHER && customRoleName.equals("Fee Clerk", ignoreCase = true) -> FEE_CLERK
            role == OrgRole.OTHER && customRoleName.equals("Librarian", ignoreCase = true) -> LIBRARIAN
            else -> OTHER
        }
    }
}

/**
 * Display helpers for member role labels and permission summaries.
 */
object OrgMemberRoleDisplay {
    fun resolveBadgeLabel(
        orgRole: OrgRole,
        customRoleName: String,
        isHindi: Boolean = false
    ): String {
        if (orgRole.isTransportOnly) return orgRole.localizedShortLabel(isHindi)
        return customRoleName.trim().ifBlank { orgRole.localizedLabel(isHindi) }
    }

    fun summarizePermissions(permissions: MemberPermissions, isHindi: Boolean = false): String {
        val editCount = AppModule.entries.count { permissions.levelFor(it) == AccessLevel.EDIT }
        val viewCount = AppModule.entries.count { permissions.levelFor(it) == AccessLevel.VIEW }
        return when {
            editCount == 0 && viewCount == 0 -> com.example.domain.i18n.suiteUiStr(isHindi, "कोई मॉड्यूल अनुमति नहीं", "No module access")
            editCount > 0 && viewCount > 0 -> com.example.domain.i18n.suiteUiFmt(isHindi, "{0} संपादन • {1} देखना", "{0} Edit • {1} View", editCount, viewCount)
            editCount > 0 -> com.example.domain.i18n.suiteUiFmt(isHindi, "{0} संपादन", "{0} Edit", editCount)
            else -> com.example.domain.i18n.suiteUiFmt(isHindi, "{0} केवल देखना", "{0} View only", viewCount)
        }
    }

    fun sectionSummary(section: PermissionSection, permissions: MemberPermissions, isHindi: Boolean = false): String {
        val edits = section.modules.count { permissions.levelFor(it) == AccessLevel.EDIT }
        val views = section.modules.count { permissions.levelFor(it) == AccessLevel.VIEW }
        return when {
            edits == 0 && views == 0 -> com.example.domain.i18n.suiteUiStr(isHindi, "कोई नहीं", "None")
            edits == section.modules.size -> com.example.domain.i18n.suiteUiStr(isHindi, "सभी संपादन", "All Edit")
            edits > 0 && views > 0 -> com.example.domain.i18n.suiteUiFmt(isHindi, "{0} संपादन, {1} देखना", "{0} Edit, {1} View", edits, views)
            edits > 0 -> com.example.domain.i18n.suiteUiFmt(isHindi, "{0} संपादन", "{0} Edit", edits)
            else -> com.example.domain.i18n.suiteUiFmt(isHindi, "{0} देखना", "{0} View", views)
        }
    }
}

/**
 * Single module permission transition.
 */
data class ModulePermissionChange(
    val module: AppModule,
    val before: AccessLevel,
    val after: AccessLevel
) {
    val isReduction: Boolean
        get() = after.rank() < before.rank()

    val isIncrease: Boolean
        get() = after.rank() > before.rank()
}

private fun AccessLevel.rank(): Int = when (this) {
    AccessLevel.NONE -> 0
    AccessLevel.VIEW -> 1
    AccessLevel.EDIT -> 2
}

/**
 * Computes exact permission & scope diff when editing an existing member,
 * used to trigger a confirmation dialog whenever access is reduced and to write clear audit summaries.
 */
data class MemberAccessChangeDiff(
    val roleChanged: Boolean,
    val roleDemoted: Boolean,
    val oldRole: OrgRole,
    val newRole: OrgRole,
    val customRoleLabelChanged: Boolean,
    val schoolsNarrowed: Boolean,
    val moduleChanges: List<ModulePermissionChange>
) {
    val reducedModules: List<ModulePermissionChange>
        get() = moduleChanges.filter { it.isReduction }

    val increasedModules: List<ModulePermissionChange>
        get() = moduleChanges.filter { it.isIncrease }

    val hasAnyReduction: Boolean
        get() = roleDemoted || schoolsNarrowed || reducedModules.isNotEmpty()

    val hasAnyChange: Boolean
        get() = roleChanged || customRoleLabelChanged || schoolsNarrowed || moduleChanges.isNotEmpty()

    fun auditSummary(targetName: String, newCustomRoleName: String): String {
        val parts = mutableListOf<String>()
        val roleLabel = OrgMemberRoleDisplay.resolveBadgeLabel(newRole, newCustomRoleName)
        if (roleChanged || customRoleLabelChanged) {
            parts += "role -> $roleLabel"
        }
        if (reducedModules.isNotEmpty()) {
            val sample = reducedModules.take(4).joinToString(", ") { "${it.module.key}:${it.before.wireValue}->${it.after.wireValue}" }
            val extra = if (reducedModules.size > 4) " (+${reducedModules.size - 4})" else ""
            parts += "reduced [$sample$extra]"
        }
        if (increasedModules.isNotEmpty()) {
            val sample = increasedModules.take(4).joinToString(", ") { "${it.module.key}:${it.before.wireValue}->${it.after.wireValue}" }
            val extra = if (increasedModules.size > 4) " (+${increasedModules.size - 4})" else ""
            parts += "granted [$sample$extra]"
        }
        if (schoolsNarrowed) {
            parts += "school scope narrowed"
        }
        val detail = if (parts.isEmpty()) "access updated ($roleLabel)" else parts.joinToString("; ")
        return "Updated $targetName: $detail".take(290)
    }

    companion object {
        private fun roleRank(role: OrgRole): Int = when (role) {
            OrgRole.OWNER -> 4
            OrgRole.OFFICE_OPERATOR -> 3
            OrgRole.TEACHER -> 2
            OrgRole.OTHER -> 1
            OrgRole.DRIVER, OrgRole.HELPER -> 0
        }

        fun compute(
            oldRole: OrgRole,
            newRole: OrgRole,
            oldCustomRoleName: String,
            newCustomRoleName: String,
            oldAllSchools: Boolean,
            newAllSchools: Boolean,
            oldSchoolIds: List<String>,
            newSchoolIds: List<String>,
            oldPermissions: MemberPermissions,
            newPermissions: MemberPermissions
        ): MemberAccessChangeDiff {
            val changes = AppModule.entries.mapNotNull { mod ->
                val before = oldPermissions.levelFor(mod)
                val after = newPermissions.levelFor(mod)
                if (before != after) ModulePermissionChange(mod, before, after) else null
            }
            val schoolsNarrowed = (oldAllSchools && !newAllSchools) ||
                (!oldAllSchools && !newAllSchools && oldSchoolIds.any { it !in newSchoolIds })
            return MemberAccessChangeDiff(
                roleChanged = oldRole != newRole,
                roleDemoted = roleRank(newRole) < roleRank(oldRole),
                oldRole = oldRole,
                newRole = newRole,
                customRoleLabelChanged = oldCustomRoleName.trim() != newCustomRoleName.trim(),
                schoolsNarrowed = schoolsNarrowed,
                moduleChanges = changes
            )
        }
    }
}

/**
 * Pure validator & sanitizer for Saved Custom Roles and Join Request form inputs.
 */
object SavedRoleValidator {
    const val MIN_NAME_LEN = 2
    const val MAX_NAME_LEN = 60

    fun validateName(
        rawName: String,
        existingNames: List<String> = emptyList(),
        ignoreCurrentName: String? = null,
        isHindi: Boolean = false
    ): String? {
        val trimmed = rawName.trim()
        if (trimmed.length < MIN_NAME_LEN) {
            return if (isHindi) {
                "भूमिका का नाम कम से कम $MIN_NAME_LEN अक्षर का होना चाहिए।"
            } else {
                "Role name must be at least $MIN_NAME_LEN characters."
            }
        }
        if (trimmed.length > MAX_NAME_LEN) {
            return if (isHindi) {
                "भूमिका का नाम $MAX_NAME_LEN अक्षरों से अधिक नहीं हो सकता।"
            } else {
                "Role name must be $MAX_NAME_LEN characters or fewer."
            }
        }
        val duplicate = existingNames.any { existing ->
            existing.trim().equals(trimmed, ignoreCase = true) &&
                (ignoreCurrentName == null || !existing.trim().equals(ignoreCurrentName.trim(), ignoreCase = true))
        }
        if (duplicate) {
            return if (isHindi) {
                "'$trimmed' नाम की भूमिका पहले से मौजूद है।"
            } else {
                "A saved role named '$trimmed' already exists."
            }
        }
        return null
    }

    /**
     * Clamps permissions to respect system invariants:
     * - RESULT_ANALYSIS is strictly view-only (EDIT clamped to VIEW).
     * - SALARY can only be non-NONE when actor is OWNER.
     */
    fun sanitizePermissions(
        permissions: MemberPermissions,
        actorIsOwner: Boolean
    ): MemberPermissions {
        val safeResultAnalysis = if (permissions.resultAnalysis == AccessLevel.EDIT) {
            AccessLevel.VIEW
        } else {
            permissions.resultAnalysis
        }
        val safeSalary = if (actorIsOwner) permissions.salary else AccessLevel.NONE
        return permissions.copy(
            resultAnalysis = safeResultAnalysis,
            salary = safeSalary
        )
    }

    fun canDeleteSavedRole(activeAssignedMemberCount: Int): String? {
        if (activeAssignedMemberCount > 0) {
            val plural = if (activeAssignedMemberCount == 1) "1 active member uses" else "$activeAssignedMemberCount active members use"
            return "Cannot delete this role because $plural it. Reassign those members first."
        }
        return null
    }
}

/**
 * Pure validation helper for the applicant Join Request form (name, phone, short message).
 */
object JoinRequestFormValidator {
    fun validate(
        fullName: String,
        phone: String,
        message: String
    ): String? {
        val cleanName = fullName.trim()
        if (cleanName.length < 2) {
            return "Please enter your full name (at least 2 characters)."
        }
        if (cleanName.length > 120) {
            return "Full name must be 120 characters or fewer."
        }
        val cleanPhone = phone.trim()
        if (cleanPhone.isEmpty()) {
            return "Please enter your phone number so the school owner can verify you."
        }
        val digits = cleanPhone.filter { it.isDigit() }
        if (digits.length < 7 || digits.length > 15) {
            return "Enter a valid phone number (7 to 15 digits)."
        }
        if (message.trim().length > 400) {
            return "Message must be 400 characters or fewer."
        }
        return null
    }
}
