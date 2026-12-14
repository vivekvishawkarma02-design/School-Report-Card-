package com.example

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Architecture safety nets introduced in Task A1-1 and tightened in Task A1-2:
 * 1) Prevent any single non-test Kotlin source file from growing beyond 2,000 lines.
 * 2) Prevent any Kotlin file or declared type in `app/src` from using `Phase[0-9]*` or `PhaseS1*` naming.
 * 3) Verify `scripts/check-kotlin-imports.mjs` exists on disk for the CI import check step.
 * 4) Verify every non-wildcard `import com.example.*` across main & test sources points
 *    to a real declared symbol (or generated R / BuildConfig).
 */
class ArchitectureSafetyNetsTest {

    companion object {
        private const val MAX_MAIN_KOTLIN_FILE_LINES = 2000
        private val FORBIDDEN_PHASE_NAME_REGEX = Regex("Phase([0-9]|S1)")
    }

    private fun resolveRepoRoot(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").canonicalFile
        repeat(5) {
            val current = dir
            if (current != null && File(current, "app/src/main/java").isDirectory) {
                return current
            }
            dir = current?.parentFile
        }
        error("Could not locate repository root containing app/src/main/java from user.dir=${System.getProperty("user.dir")}")
    }

    @Test
    fun noMainKotlinFileExceeds2000Lines() {
        val repoRoot = resolveRepoRoot()
        val mainJavaDir = File(repoRoot, "app/src/main/java")
        val offenders = mainJavaDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .mapNotNull { file ->
                val lineCount = file.useLines { it.count() }
                if (lineCount > MAX_MAIN_KOTLIN_FILE_LINES) {
                    val rel = file.relativeTo(repoRoot).path
                    "$rel ($lineCount lines)"
                } else {
                    null
                }
            }
            .sorted()
            .toList()

        assertTrue(
            "Found non-test Kotlin file(s) exceeding $MAX_MAIN_KOTLIN_FILE_LINES lines:\n" +
                offenders.joinToString("\n"),
            offenders.isEmpty()
        )
    }

    @Test
    fun noPhaseNumberedKotlinFilesOrTypesInAppSrc() {
        val repoRoot = resolveRepoRoot()
        val appSrcDir = File(repoRoot, "app/src")
        val ktFiles = appSrcDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .sortedBy { it.path }
            .toList()

        val offendingFiles = ktFiles.mapNotNull { file ->
            if (FORBIDDEN_PHASE_NAME_REGEX.containsMatchIn(file.name)) {
                file.relativeTo(repoRoot).path
            } else {
                null
            }
        }

        assertTrue(
            "Found Kotlin file(s) in app/src with forbidden PhaseN/PhaseS1 naming:\n" +
                offendingFiles.joinToString("\n"),
            offendingFiles.isEmpty()
        )

        val modifiers = "(?:(?:public|private|internal|protected|final|open|abstract|sealed|data|value|inline|noinline|crossinline|inner|enum|annotation|expect|actual|override|lateinit|const|suspend|tailrec|operator|infix|external|companion|vararg)\\s+)*"
        val typeDeclRe = Regex("^\\s*(?:@[A-Za-z0-9_.:]+(?:\\([^)]*\\))?\\s*)*${modifiers}(class|interface|object|typealias)\\s+([A-Za-z_][A-Za-z0-9_]*)")
        val offendingTypes = mutableListOf<String>()

        for (file in ktFiles) {
            val cleanLines = stripCommentsAndStrings(file.readText()).split('\n')
            cleanLines.forEachIndexed { idx, line ->
                val m = typeDeclRe.find(line.trim())
                if (m != null) {
                    val kind = m.groupValues[1]
                    val typeName = m.groupValues[2]
                    if (FORBIDDEN_PHASE_NAME_REGEX.containsMatchIn(typeName)) {
                        offendingTypes += "${file.relativeTo(repoRoot).path}:${idx + 1} -> $kind $typeName"
                    }
                }
            }
        }

        assertTrue(
            "Found Kotlin type declaration(s) in app/src with forbidden PhaseN/PhaseS1 naming:\n" +
                offendingTypes.joinToString("\n"),
            offendingTypes.isEmpty()
        )
    }

    @Test
    fun checkKotlinImportsScriptExistsOnDisk() {
        val repoRoot = resolveRepoRoot()
        val script = File(repoRoot, "scripts/check-kotlin-imports.mjs")
        assertTrue(
            "Expected CI import-check script to exist at ${script.path}",
            script.isFile && script.length() > 0L
        )
    }

    @Test
    fun allComExampleKotlinImportsResolve() {
        val repoRoot = resolveRepoRoot()
        val sourceRoots = listOf(
            File(repoRoot, "app/src/main/java"),
            File(repoRoot, "app/src/test/java")
        ).filter { it.isDirectory }

        val ktFiles = sourceRoots.flatMap { root ->
            root.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        }.sortedBy { it.path }

        val packages = mutableSetOf<String>()
        val symbols = mutableSetOf<String>()
        val importsToCheck = mutableListOf<Triple<String, Int, String>>()

        val modifiers = "(?:(?:public|private|internal|protected|final|open|abstract|sealed|data|value|inline|noinline|crossinline|inner|enum|annotation|expect|actual|override|lateinit|const|suspend|tailrec|operator|infix|external|companion|vararg)\\s+)*"
        val typeDeclRe = Regex("^\\s*(?:@[A-Za-z0-9_.:]+(?:\\([^)]*\\))?\\s*)*${modifiers}(class|interface|object|typealias)\\s+([A-Za-z_][A-Za-z0-9_]*|`[^`]+`)")
        val companionRe = Regex("^\\s*(?:@[A-Za-z0-9_.:]+(?:\\([^)]*\\))?\\s*)*${modifiers}companion\\s+object(?:\\s+([A-Za-z_][A-Za-z0-9_]*))?")
        val funDeclRe = Regex("^\\s*(?:@[A-Za-z0-9_.:]+(?:\\([^)]*\\))?\\s*)*${modifiers}fun\\s+(?:<[^>]+>\\s+)?(?:[A-Za-z0-9_.,<>?*\\s]+\\.)?([A-Za-z_][A-Za-z0-9_]*|`[^`]+`)\\s*(?:<[^>]+>)?\\s*\\(")
        val propDeclRe = Regex("^\\s*(?:@[A-Za-z0-9_.:]+(?:\\([^)]*\\))?\\s*)*${modifiers}(?:val|var)\\s+(?:<[^>]+>\\s+)?(?:[A-Za-z0-9_.,<>?*\\s]+\\.)?([A-Za-z_][A-Za-z0-9_]*|`[^`]+`)\\b")
        val pkgRe = Regex("^\\s*package\\s+([A-Za-z0-9_.]+)")
        val impRe = Regex("^\\s*import\\s+(com\\.example\\.[A-Za-z0-9_.*]+)(?:\\s+as\\s+[A-Za-z0-9_`]+)?\\s*;?\\s*$")
        val enumConstRe = Regex("^([A-Z][A-Za-z0-9_]*)\\b")

        data class ContainerFrame(
            val name: String,
            val depth: Int,
            val isEnum: Boolean,
            val isCompanion: Boolean,
            var enumBodyActive: Boolean
        )

        for (file in ktFiles) {
            val clean = stripCommentsAndStrings(file.readText())
            val lines = clean.split('\n')
            var pkg = ""

            lines.forEachIndexed { idx, line ->
                pkgRe.find(line)?.let { m ->
                    pkg = m.groupValues[1]
                    packages += pkg
                    val parts = pkg.split('.')
                    for (p in 1 until parts.size) {
                        packages += parts.subList(0, p).joinToString(".")
                    }
                }
                impRe.find(line)?.let { m ->
                    importsToCheck += Triple(file.relativeTo(repoRoot).path, idx + 1, m.groupValues[1])
                }
            }
            if (pkg.isEmpty()) continue

            val stack = ArrayDeque<ContainerFrame>()
            var braceDepth = 0
            var pending: ContainerFrame? = null

            fun qualifier(): String {
                val names = stack.filter { !it.isCompanion }.map { it.name }
                return if (names.isEmpty()) pkg else "$pkg.${names.joinToString(".")}"
            }

            fun companionQualifier(): String {
                val names = stack.map { it.name }
                return if (names.isEmpty()) pkg else "$pkg.${names.joinToString(".")}"
            }

            for (idx in lines.indices) {
                val line = lines[idx]
                val trimmed = line.trim()

                while (stack.isNotEmpty() && braceDepth < stack.last().depth) {
                    stack.removeLast()
                }

                val current = stack.lastOrNull()
                val isTopLevel = stack.isEmpty() && braceDepth == 0
                val isDirectMember = current != null && braceDepth == current.depth

                if (isTopLevel || isDirectMember) {
                    val compMatch = companionRe.find(trimmed)
                    val typeMatch = if (compMatch == null) typeDeclRe.find(trimmed) else null

                    when {
                        compMatch != null -> {
                            val compName = compMatch.groupValues[1].ifEmpty { "Companion" }
                            symbols += "${qualifier()}.$compName"
                            pending = ContainerFrame(compName, 0, isEnum = false, isCompanion = true, enumBodyActive = false)
                        }
                        typeMatch != null -> {
                            val kind = typeMatch.groupValues[1]
                            val name = typeMatch.groupValues[2].removeSurrounding("`")
                            symbols += "${qualifier()}.$name"
                            val isEnum = Regex("\\benum\\s+class\\b").containsMatchIn(trimmed)
                            if (kind != "typealias") {
                                pending = ContainerFrame(name, 0, isEnum = isEnum, isCompanion = false, enumBodyActive = isEnum)
                            }
                        }
                        else -> {
                            val funMatch = funDeclRe.find(trimmed)
                            if (funMatch != null) {
                                val name = funMatch.groupValues[1].removeSurrounding("`")
                                symbols += "${qualifier()}.$name"
                                if (current?.isCompanion == true) {
                                    symbols += "${companionQualifier()}.$name"
                                }
                            } else {
                                val propMatch = propDeclRe.find(trimmed)
                                if (propMatch != null) {
                                    val name = propMatch.groupValues[1].removeSurrounding("`")
                                    symbols += "${qualifier()}.$name"
                                    if (current?.isCompanion == true) {
                                        symbols += "${companionQualifier()}.$name"
                                    }
                                } else if (
                                    current?.isEnum == true &&
                                    current.enumBodyActive &&
                                    trimmed.isNotEmpty() &&
                                    !trimmed.startsWith("@") &&
                                    !trimmed.startsWith("}")
                                ) {
                                    val beforeSemi = trimmed.substringBefore(';')
                                    enumConstRe.find(beforeSemi)?.let { em ->
                                        symbols += "${qualifier()}.${em.groupValues[1]}"
                                    }
                                    if (';' in trimmed) {
                                        current.enumBodyActive = false
                                    }
                                }
                            }
                        }
                    }
                }

                for (ch in line) {
                    if (ch == '{') {
                        braceDepth++
                        pending?.let { p ->
                            stack.addLast(p.copy(depth = braceDepth))
                            pending = null
                        }
                    } else if (ch == '}') {
                        braceDepth = (braceDepth - 1).coerceAtLeast(0)
                        while (stack.isNotEmpty() && braceDepth < stack.last().depth) {
                            stack.removeLast()
                        }
                    }
                }

                if (
                    pending != null &&
                    !trimmed.endsWith(",") &&
                    !trimmed.endsWith("(") &&
                    !trimmed.endsWith(":") &&
                    '{' !in trimmed &&
                    (trimmed.endsWith(")") || trimmed.isEmpty())
                ) {
                    val nextTrimmed = if (idx + 1 < lines.size) lines[idx + 1].trim() else ""
                    if (!nextTrimmed.startsWith("{") && !nextTrimmed.startsWith(":") && !nextTrimmed.startsWith("where ")) {
                        pending = null
                    }
                }
            }
        }

        val generated = setOf("com.example.R", "com.example.BuildConfig")
        val broken = importsToCheck.filter { (_, _, target) ->
            val ok = when {
                target in generated || target.startsWith("com.example.R.") -> true
                target.endsWith(".*") -> {
                    val prefix = target.removeSuffix(".*")
                    prefix in packages || prefix in symbols || prefix in generated
                }
                target in symbols -> true
                target.endsWith("_Impl") -> {
                    val base = target.removeSuffix("_Impl")
                    base in symbols
                }
                else -> false
            }
            !ok
        }

        assertTrue(
            "Found ${broken.size} unresolved com.example.* import(s):\n" +
                broken.joinToString("\n") { (f, line, target) -> "  $f:$line -> import $target" },
            broken.isEmpty()
        )
    }

    @Test
    fun firestoreSnapshotListenersUseSharedCollectionListenersLayer() {
        val repoRoot = resolveRepoRoot()
        val mainJavaDir = File(repoRoot, "app/src/main/java")
        val ktFiles = mainJavaDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .sortedBy { it.path }
            .toList()

        // Files in app/src/main allowed to invoke Firestore `.snapshots(` or `.addSnapshotListener(` directly:
        // - SharedCollectionListeners.kt: the shared listener layer itself.
        // - Repositories that contain ONLY single-listener collections, single-document metadata listeners
        //   (e.g. `members/{uid}`, `teacherScopes/{uid}`, `users/{uid}`, `organisations/{orgId}`, `appConfig/adsConfig`),
        //   or role-exclusive `.whereEqualTo(...)` queries that never duplicate another listener.
        val allowlistedDirectSnapshotFiles = setOf(
            "app/src/main/java/com/example/data/cloud/SharedCollectionListeners.kt",
            "app/src/main/java/com/example/data/cloud/CertificatesCashBookEnquiryRepository.kt",
            "app/src/main/java/com/example/data/cloud/DiaryAndBirthdaysRepository.kt",
            "app/src/main/java/com/example/data/cloud/ExamsStockTransportRepository.kt",
            "app/src/main/java/com/example/data/cloud/FeesRepository.kt",
            "app/src/main/java/com/example/data/cloud/LeavesAndSubstitutionsRepository.kt",
            "app/src/main/java/com/example/data/cloud/OrgAuthAndMembershipRepository.kt",
            "app/src/main/java/com/example/data/cloud/OrgMembersAndRolesRepository.kt",
            "app/src/main/java/com/example/data/cloud/RemarksPtmGateRepository.kt",
            "app/src/main/java/com/example/data/cloud/SalaryRepository.kt",
            "app/src/main/java/com/example/data/cloud/SchoolsCloudRepository.kt",
            "app/src/main/java/com/example/data/cloud/SessionPromotionAndBackupRepository.kt",
            "app/src/main/java/com/example/data/cloud/SignatureRepository.kt",
            "app/src/main/java/com/example/data/cloud/StudentAttendanceRepository.kt",
            "app/src/main/java/com/example/data/cloud/StudentsAndMarksCloudRepository.kt",
            "app/src/main/java/com/example/data/cloud/TeacherAttendanceAndScopeRepository.kt",
            "app/src/main/java/com/example/data/cloud/TeachersAndSetupRepository.kt",
            "app/src/main/java/com/example/data/cloud/TimetableRepository.kt",
            "app/src/main/java/com/example/data/cloud/TransportPlanRepository.kt"
        )

        // Collections that were shared in Task N9-a must NEVER use direct `.collection("<name>")...snapshots(`
        // outside SharedCollectionListeners.kt.
        val sharedCollectionNames = setOf(
            "feeReceipts",
            "feeStructures",
            "studentFeeOverrides",
            "teachers",
            "teacherLeaves",
            "teacherAttendance",
            "cashBookEntries",
            "cashBookAuditLogs",
            "schoolCalendars",
            "students",
            "marks"
        )

        val unexpectedDirectListenerFiles = mutableListOf<String>()
        val unsharedDuplicateCollectionCalls = mutableListOf<String>()

        for (file in ktFiles) {
            val relPath = file.relativeTo(repoRoot).path.replace('\\', '/')
            val lines = file.readLines()
            lines.forEachIndexed { idx, line ->
                if (line.contains(".snapshots(") || line.contains(".addSnapshotListener(")) {
                    if (relPath !in allowlistedDirectSnapshotFiles) {
                        unexpectedDirectListenerFiles += "$relPath:${idx + 1} -> ${line.trim()}"
                    }
                    if (relPath != "app/src/main/java/com/example/data/cloud/SharedCollectionListeners.kt") {
                        val windowStart = (idx - 3).coerceAtLeast(0)
                        val contextWindow = lines.subList(windowStart, idx + 1).joinToString(" ")
                        for (col in sharedCollectionNames) {
                            val directColCall = contextWindow.contains(".collection(\"$col\")") &&
                                !contextWindow.contains(".document(")
                            if (directColCall) {
                                unsharedDuplicateCollectionCalls += "$relPath:${idx + 1} ($col) -> ${line.trim()}"
                            }
                        }
                    }
                }
            }
        }

        assertTrue(
            "Found Firestore snapshot listener(s) outside allowlisted cloud listener files:\n" +
                unexpectedDirectListenerFiles.joinToString("\n"),
            unexpectedDirectListenerFiles.isEmpty()
        )

        assertTrue(
            "Found direct .snapshots() / .addSnapshotListener() call(s) on shared collections bypassing SharedCollectionListeners:\n" +
                unsharedDuplicateCollectionCalls.joinToString("\n"),
            unsharedDuplicateCollectionCalls.isEmpty()
        )
    }

    @Test
    fun batch1LazyObserversUseModuleDemandRegistry() {
        val repoRoot = resolveRepoRoot()
        val registryFile = File(repoRoot, "app/src/main/java/com/example/ui/ModuleDemandRegistry.kt")
        val observersFile = File(repoRoot, "app/src/main/java/com/example/ui/SchoolViewModelObservers.kt")
        val viewModelFile = File(repoRoot, "app/src/main/java/com/example/ui/SchoolViewModel.kt")

        assertTrue("ModuleDemandRegistry.kt must exist", registryFile.isFile)
        assertTrue("SchoolViewModelObservers.kt must exist", observersFile.isFile)
        assertTrue("SchoolViewModel.kt must exist", viewModelFile.isFile)

        val observersSrc = observersFile.readText()
        val viewModelSrc = viewModelFile.readText()

        val requiredModuleKeys = listOf(
            "ModuleKey.AUDIT_LOG",
            "ModuleKey.FEES_DETAIL",
            "ModuleKey.CERTIFICATES",
            "ModuleKey.CASH_BOOK_AUDIT",
            "ModuleKey.EXAMS_DETAIL",
            "ModuleKey.STOCK",
            "ModuleKey.TRANSPORT_DETAIL",
            "ModuleKey.SALARY",
            "ModuleKey.SESSION_BACKUP",
            "ModuleKey.DIARY",
            "ModuleKey.REMARKS_PTM",
            "ModuleKey.GATE_VISITOR",
            "ModuleKey.SIGNATURE"
        )
        val missingKeys = requiredModuleKeys.filterNot { observersSrc.contains(it) }
        assertTrue(
            "SchoolViewModelObservers.kt must gate all batch-1 lazy modules via ModuleDemandRegistry; missing: $missingKeys",
            missingKeys.isEmpty()
        )
        assertTrue(
            "SchoolViewModelObservers.kt must combine with moduleDemandRegistry.activeModules",
            observersSrc.contains("moduleDemandRegistry.activeModules")
        )
        assertTrue(
            "SchoolViewModelObservers.kt must clear moduleDemandRegistry on access revocation / reduction",
            observersSrc.contains("moduleDemandRegistry.clear()")
        )
        assertTrue(
            "SchoolViewModel.kt must clear moduleDemandRegistry in onCleared()",
            viewModelSrc.contains("moduleDemandRegistry.clear()")
        )
    }

    @Test
    fun batch2LazyObserversAndBoundedQueriesSafetyNet() {
        val repoRoot = resolveRepoRoot()
        val observersFile = File(repoRoot, "app/src/main/java/com/example/ui/SchoolViewModelObservers.kt")
        val limitsFile = File(repoRoot, "app/src/main/java/com/example/data/cloud/CollectionQueryLimits.kt")
        val paginationFile = File(repoRoot, "app/src/main/java/com/example/ui/SchoolViewModelPaginationAndHistory.kt")
        val indexesFile = File(repoRoot, "firestore.indexes.json")
        val rulesFile = File(repoRoot, "firestore.rules")

        assertTrue("CollectionQueryLimits.kt must exist", limitsFile.isFile)
        assertTrue("SchoolViewModelPaginationAndHistory.kt must exist", paginationFile.isFile)
        assertTrue("firestore.indexes.json must exist", indexesFile.isFile)
        assertTrue("firestore.rules must exist", rulesFile.isFile)

        val observersSrc = observersFile.readText()
        val batch2Keys = listOf(
            "ModuleKey.MEMBERS_ADMIN",
            "ModuleKey.DELETED_USERS",
            "ModuleKey.CO_SCHOLASTIC_TERM",
            "ModuleKey.MARK_EDIT_LOGS",
            "ModuleKey.TIMETABLE_ADMIN",
            "ModuleKey.TEACHER_ATTENDANCE",
            "ModuleKey.STUDENT_ATTENDANCE_LOGS"
        )
        val missingBatch2Keys = batch2Keys.filterNot { observersSrc.contains(it) }
        assertTrue(
            "SchoolViewModelObservers.kt must gate all batch-2 lazy modules via ModuleDemandRegistry; missing: $missingBatch2Keys",
            missingBatch2Keys.isEmpty()
        )

        val repoLimitChecks = listOf(
            "app/src/main/java/com/example/data/cloud/OrgMembersAndRolesRepository.kt" to "AUDIT_LOG_PAGE_SIZE",
            "app/src/main/java/com/example/data/cloud/FeesRepository.kt" to "FEE_AUDIT_LOG_PAGE_SIZE",
            "app/src/main/java/com/example/data/cloud/FeesRepository.kt" to "FEE_MESSAGE_SENT_LOG_PAGE_SIZE",
            "app/src/main/java/com/example/data/cloud/StudentsAndMarksCloudRepository.kt" to "MARK_EDIT_LOG_PAGE_SIZE",
            "app/src/main/java/com/example/data/cloud/StudentAttendanceRepository.kt" to "STUDENT_ATTENDANCE_EDIT_LOG_PAGE_SIZE",
            "app/src/main/java/com/example/data/cloud/StudentAttendanceRepository.kt" to "monthDateRangeFor",
            "app/src/main/java/com/example/data/cloud/TeacherAttendanceAndScopeRepository.kt" to "monthDateRangeFor",
            "app/src/main/java/com/example/data/cloud/SalaryRepository.kt" to "monthDateRangeFor"
        )
        val missingRepoBounds = repoLimitChecks.filterNot { (path, symbol) ->
            File(repoRoot, path).readText().contains(symbol)
        }
        assertTrue(
            "All bounded heavy-collection repositories must reference CollectionQueryLimits; missing: $missingRepoBounds",
            missingRepoBounds.isEmpty()
        )

        val indexesContent = indexesFile.readText().replace(Regex("\\s+"), "")
        assertTrue(
            "firestore.indexes.json must remain empty (zero composite indexes required by N9-b2 queries)",
            indexesContent.contains("\"indexes\":[]")
        )
        assertTrue(
            "firestore.rules must exist and contain marksheetRegisters rules, actual=${rulesFile.length()}",
            rulesFile.length() > 0L && rulesFile.readText().contains("match /marksheetRegisters/{")
        )
    }

    @Test
    fun noToastMakeTextOrShowSnackbarOrViewModelContextInMainSources() {
        val repoRoot = resolveRepoRoot()
        val mainJavaDir = File(repoRoot, "app/src/main/java")
        val ktFiles = mainJavaDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .sortedBy { it.path }
            .toList()

        val toastOrSnackbarOffenders = mutableListOf<String>()
        val viewModelAndroidUiOffenders = mutableListOf<String>()

        for (file in ktFiles) {
            val relPath = file.relativeTo(repoRoot).path.replace('\\', '/')
            val lines = file.readLines()
            val isViewModelFile = file.name.contains("ViewModel")

            lines.forEachIndexed { idx, line ->
                val trimmed = line.trim()
                if (
                    !trimmed.startsWith("//") &&
                    !trimmed.startsWith("*") &&
                    (trimmed.contains("Toast.makeText") || trimmed.contains("showSnackbar"))
                ) {
                    toastOrSnackbarOffenders += "$relPath:${idx + 1} -> $trimmed"
                }
                if (
                    isViewModelFile &&
                    (trimmed.startsWith("import android.widget.Toast") ||
                        trimmed.startsWith("import android.content.Context"))
                ) {
                    viewModelAndroidUiOffenders += "$relPath:${idx + 1} -> $trimmed"
                }
            }
        }

        assertTrue(
            "Found direct Toast.makeText or showSnackbar usage in app/src/main (must use FeedbackController / AppFeedbackHost):\n" +
                toastOrSnackbarOffenders.joinToString("\n"),
            toastOrSnackbarOffenders.isEmpty()
        )

        assertTrue(
            "Found android.widget.Toast or android.content.Context import in ViewModel file(s) under app/src/main:\n" +
                viewModelAndroidUiOffenders.joinToString("\n"),
            viewModelAndroidUiOffenders.isEmpty()
        )
    }


    private fun stripCommentsAndStrings(src: String): String {
        val sb = StringBuilder(src.length)
        var i = 0
        val n = src.length
        while (i < n) {
            val ch = src[i]
            val next = if (i + 1 < n) src[i + 1] else '\u0000'
            when {
                ch == '/' && next == '/' -> {
                    i += 2
                    while (i < n && src[i] != '\n') i++
                }
                ch == '/' && next == '*' -> {
                    var depth = 1
                    i += 2
                    while (i < n && depth > 0) {
                        if (src[i] == '/' && i + 1 < n && src[i + 1] == '*') {
                            depth++
                            i += 2
                        } else if (src[i] == '*' && i + 1 < n && src[i + 1] == '/') {
                            depth--
                            i += 2
                        } else {
                            if (src[i] == '\n') sb.append('\n')
                            i++
                        }
                    }
                    sb.append(' ')
                }
                ch == '"' && i + 2 < n && src[i + 1] == '"' && src[i + 2] == '"' -> {
                    i += 3
                    sb.append("\"\"")
                    while (i < n) {
                        if (src[i] == '"' && i + 2 < n && src[i + 1] == '"' && src[i + 2] == '"') {
                            i += 3
                            break
                        }
                        if (src[i] == '\n') sb.append('\n')
                        i++
                    }
                }
                ch == '"' -> {
                    i++
                    sb.append("\"\"")
                    while (i < n && src[i] != '"') {
                        if (src[i] == '\\') {
                            i += 2
                            continue
                        }
                        if (src[i] == '\n') sb.append('\n')
                        i++
                    }
                    if (i < n) i++
                }
                ch == '\'' -> {
                    i++
                    sb.append("''")
                    while (i < n && src[i] != '\'') {
                        if (src[i] == '\\') {
                            i += 2
                            continue
                        }
                        i++
                    }
                    if (i < n) i++
                }
                else -> {
                    sb.append(ch)
                    i++
                }
            }
        }
        return sb.toString()
    }
}
