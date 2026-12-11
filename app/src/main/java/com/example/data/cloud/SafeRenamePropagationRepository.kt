package com.example.data.cloud

import com.example.data.FullBackupData
import com.example.data.StudentEntity
import com.example.domain.ClassSectionAssignment
import com.example.domain.CurrentSessionPropagationPlan
import com.example.domain.CurrentSessionPropagationPlanner
import com.example.domain.DefaultSubjects
import com.example.domain.ExamScheduleRecord
import com.example.domain.FeeStructureConfig
import com.example.domain.MarkComponent
import com.example.domain.NameAliasSet
import com.example.domain.OfflineSyncEngine
import com.example.domain.RenameTargetType
import com.example.domain.StudentAttendanceSheet
import com.example.domain.SubjectRule
import com.example.domain.SubstitutionRecord
import com.example.domain.TeacherAccessScope
import com.example.domain.TimetableCell
import com.example.domain.TimetableEngine
import com.example.util.OperationType
import com.example.util.friendlyFirestoreErrorMessage
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.WriteBatch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

internal class SafeRenamePropagationRepository(
    private val sync: AcademicSyncContext
) {
    /**
     * Task N5: Executes optional current-session propagation sequentially in batches of <= 400 ops.
     * - Strictly idempotent and resumable: running twice skips already-canonical docs (0 ops).
     * - Stops immediately on first failure with a clear error message.
     * - Never touches past sessions or immutable/legal collections.
     */
    suspend fun executeCurrentSessionPropagationChunked(
        orgId: String,
        plan: CurrentSessionPropagationPlan,
        aliasSet: NameAliasSet,
        schoolRecord: CloudSchoolRecord?,
        marksByDocId: Map<String, CloudMarkRecord>,
        feeStructuresById: Map<String, FeeStructureConfig>,
        classAssignmentsById: Map<String, ClassSectionAssignment>,
        subjectRulesById: Map<String, SubjectRule>,
        timetableCellsById: Map<String, TimetableCell>,
        substitutionsById: Map<String, SubstitutionRecord>,
        attendanceSheetsById: Map<String, StudentAttendanceSheet>,
        examSchedulesById: Map<String, ExamScheduleRecord>,
        teacherScopesByUid: Map<String, TeacherAccessScope>,
        onProgress: (doneOps: Int, totalOps: Int, stepLabel: String) -> Unit
    ): Result<Int> {
        val uid = sync.currentUidOrNull() ?: return Result.failure(IllegalStateException("User must be signed in."))
        val editorName = sync.orgRepo.currentEditorName().take(120).ifBlank { "Owner" }
        val nowMs = System.currentTimeMillis()
        val orgRef = sync.db.collection("organisations").document(orgId)
        val schoolRef = orgRef.collection("schools").document(plan.schoolId)
        val targetNew = plan.newName.trim()
        if (targetNew.isEmpty()) return Result.failure(IllegalArgumentException("Target name is blank."))

        val opsWithCost = mutableListOf<Pair<Pair<String, (WriteBatch) -> Unit>, Int>>()
        fun addStep(label: String, cost: Int = 1, op: (WriteBatch) -> Unit) {
            opsWithCost.add((label to op) to cost)
        }

        // 1. Students (current session only)
        for (stuDocId in plan.studentIdsToUpdate) {
            val ref = schoolRef.collection("students").document(stuDocId)
            val fields = when (plan.targetType) {
                RenameTargetType.CLASS -> mapOf(
                    "className" to targetNew.take(40),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                RenameTargetType.SECTION -> mapOf(
                    "section" to targetNew.uppercase().take(10),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                RenameTargetType.SUBJECT -> continue
            }
            addStep("Updating students", 1) { batch -> batch.update(ref, fields) }
        }

        // 2. Marks (current session only)
        val claimedMarkIds = marksByDocId.keys.toMutableSet()
        for (markDocId in plan.markDocIdsToRewrite) {
            val rec = marksByDocId[markDocId] ?: continue
            val oldRef = schoolRef.collection("marks").document(markDocId)
            if (plan.targetType == RenameTargetType.CLASS) {
                val updates = mapOf<String, Any>(
                    "className" to targetNew.take(40),
                    "updatedByUid" to uid,
                    "updatedByName" to editorName,
                    "clientEditedAtMs" to nowMs,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                addStep("Updating marks class label", 1) { batch -> batch.update(oldRef, updates) }
            } else if (plan.targetType == RenameTargetType.SUBJECT) {
                val newMarkDocId = OrgAcademicRepository.makeMarkDocId(rec.studentDocId, targetNew, rec.entity.componentKey)
                if (newMarkDocId == markDocId) continue
                val targetExists = !claimedMarkIds.add(newMarkDocId)
                if (targetExists) {
                    addStep("Cleaning legacy subject marks", 1) { batch -> batch.delete(oldRef) }
                } else {
                    val newRef = schoolRef.collection("marks").document(newMarkDocId)
                    val payload = mapOf<String, Any>(
                        "studentId" to rec.studentDocId,
                        "schoolId" to plan.schoolId,
                        "className" to rec.className.take(40),
                        "subjectName" to targetNew.take(80),
                        "componentKey" to rec.entity.componentKey,
                        "rawValue" to rec.entity.rawValue.take(16),
                        "updatedByUid" to uid,
                        "updatedByName" to editorName,
                        "clientEditedAtMs" to nowMs,
                        "createdAt" to (rec.createdAt ?: FieldValue.serverTimestamp()),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    addStep("Migrating marks to new subject", 2) { batch ->
                        batch.set(newRef, payload)
                        batch.delete(oldRef)
                    }
                }
            }
        }

        // 3. Fee Structures (current session only, class rename only)
        if (plan.targetType == RenameTargetType.CLASS) {
            val matchesOldClass: (String) -> Boolean = { cls ->
                aliasSet.classesMatch(cls, targetNew) && cls.trim() != targetNew
            }
            for (fsId in plan.feeStructureIdsToUpdate) {
                val fs = feeStructuresById[fsId] ?: continue
                val updatedTuition = linkedMapOf<String, Map<String, Int>>()
                fs.tuitionByClassAndMonth.forEach { (clsKey, months) ->
                    if (!matchesOldClass(clsKey)) updatedTuition[clsKey] = months
                }
                fs.tuitionByClassAndMonth.forEach { (clsKey, months) ->
                    if (matchesOldClass(clsKey) && !updatedTuition.containsKey(targetNew)) {
                        updatedTuition[targetNew] = months
                    }
                }
                val updatedExamFees = fs.examFees.map { cfg ->
                    val updatedAmounts = linkedMapOf<String, Int>()
                    cfg.amountByClass.forEach { (clsKey, amt) ->
                        if (!matchesOldClass(clsKey)) updatedAmounts[clsKey] = amt
                    }
                    cfg.amountByClass.forEach { (clsKey, amt) ->
                        if (matchesOldClass(clsKey) && !updatedAmounts.containsKey(targetNew)) {
                            updatedAmounts[targetNew] = amt
                        }
                    }
                    cfg.copy(amountByClass = updatedAmounts)
                }
                val updatedFrozen = linkedMapOf<String, Int>()
                fs.frozenPastCellAmountsByClass.forEach { (compositeKey, amt) ->
                    val cls = compositeKey.substringBefore("|", "")
                    if (cls.isEmpty() || !matchesOldClass(cls)) updatedFrozen[compositeKey] = amt
                }
                fs.frozenPastCellAmountsByClass.forEach { (compositeKey, amt) ->
                    val cls = compositeKey.substringBefore("|", "")
                    val rest = compositeKey.substringAfter("|", "")
                    if (cls.isNotEmpty() && matchesOldClass(cls) && rest.isNotEmpty()) {
                        val nextKey = "$targetNew|$rest"
                        if (!updatedFrozen.containsKey(nextKey)) updatedFrozen[nextKey] = amt
                    }
                }
                val updatedCfg = fs.copy(
                    tuitionByClassAndMonth = updatedTuition,
                    examFees = updatedExamFees,
                    frozenPastCellAmountsByClass = updatedFrozen
                )
                val ref = orgRef.collection("feeStructures").document(fsId)
                val payload = updatedCfg.toFirestoreMap(uid, editorName, nowMs) + ("updatedAt" to FieldValue.serverTimestamp())
                addStep("Updating fee structure", 1) { batch -> batch.update(ref, payload) }
            }
        }

        // 4. Class & Subject Assignments
        val claimedAssignIds = classAssignmentsById.keys.toMutableSet()
        for (assignId in plan.classAssignmentIdsToRewrite) {
            val ca = classAssignmentsById[assignId] ?: continue
            val newCls = if (plan.targetType == RenameTargetType.CLASS) targetNew else ca.className
            val newSec = if (plan.targetType == RenameTargetType.SECTION) targetNew.uppercase() else ca.section
            val newSubs = if (plan.targetType == RenameTargetType.SUBJECT) {
                val merged = linkedMapOf<String, com.example.domain.SubjectTeacherAssignment>()
                ca.subjectAssignments.forEach { sa ->
                    val mappedName = if (aliasSet.subjectsMatch(sa.subjectName, targetNew)) targetNew else sa.subjectName
                    val key = mappedName.trim().lowercase()
                    val prev = merged[key]
                    if (prev == null || (prev.teacherId.isBlank() && sa.teacherId.isNotBlank())) {
                        merged[key] = sa.copy(subjectName = mappedName)
                    }
                }
                merged.values.toList()
            } else ca.subjectAssignments
            val newDocId = TeachersAndSetupRepository.makeAssignmentDocId(ca.schoolId, newCls, newSec)
            val subjectsPayload = newSubs.take(40).map { sa ->
                mapOf(
                    "subjectName" to sa.subjectName.trim().take(80),
                    "teacherId" to sa.teacherId.trim().take(128),
                    "periodsPerWeek" to sa.periodsPerWeek.coerceIn(0, 60).toLong()
                )
            }
            val baseFields = mapOf<String, Any>(
                "schoolId" to ca.schoolId,
                "className" to newCls.trim().take(40),
                "section" to newSec.trim().uppercase().take(10),
                "classTeacherId" to ca.classTeacherId.trim().take(128),
                "subjectAssignments" to subjectsPayload,
                "updatedByUid" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val oldRef = orgRef.collection("classAssignments").document(assignId)
            if (newDocId == assignId) {
                addStep("Updating class assignments", 1) { batch -> batch.update(oldRef, baseFields) }
            } else {
                val targetExists = !claimedAssignIds.add(newDocId)
                if (targetExists) {
                    addStep("Cleaning duplicate class assignment", 1) { batch -> batch.delete(oldRef) }
                } else {
                    val newRef = orgRef.collection("classAssignments").document(newDocId)
                    val createPayload = baseFields + ("createdAt" to FieldValue.serverTimestamp())
                    addStep("Migrating class assignments", 2) { batch ->
                        batch.set(newRef, createPayload)
                        batch.delete(oldRef)
                    }
                }
            }
        }

        // 5. Subject Rules (subject rename only; subjectName is locked on update)
        if (plan.targetType == RenameTargetType.SUBJECT) {
            val claimedRuleIds = subjectRulesById.keys.toMutableSet()
            for (ruleId in plan.subjectRuleIdsToRewrite) {
                val rule = subjectRulesById[ruleId] ?: continue
                val newDocId = TeachersAndSetupRepository.makeSubjectRuleDocId(rule.schoolId, targetNew)
                if (newDocId == ruleId) continue
                val oldRef = orgRef.collection("subjectRules").document(ruleId)
                val targetExists = !claimedRuleIds.add(newDocId)
                if (targetExists) {
                    addStep("Cleaning duplicate subject rule", 1) { batch -> batch.delete(oldRef) }
                } else {
                    val newRef = orgRef.collection("subjectRules").document(newDocId)
                    val fullPayload = mapOf<String, Any>(
                        "schoolId" to rule.schoolId,
                        "subjectName" to targetNew.take(80),
                        "preferredTimeOfDay" to rule.preferredTimeOfDay.wireValue,
                        "allowDoublePeriod" to rule.allowDoublePeriod,
                        "maxOncePerDay" to rule.maxOncePerDay,
                        "updatedByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    addStep("Migrating subject rules", 2) { batch ->
                        batch.set(newRef, fullPayload)
                        batch.delete(oldRef)
                    }
                }
            }
        }

        // 6. Timetable Cells (current session only)
        val claimedTtIds = timetableCellsById.keys.toMutableSet()
        for (cellId in plan.timetableCellIdsToRewrite) {
            val tc = timetableCellsById[cellId] ?: continue
            val oldRef = orgRef.collection("timetableCells").document(cellId)
            if (plan.targetType == RenameTargetType.SUBJECT) {
                val updates = mapOf<String, Any>(
                    "subjectName" to targetNew.take(80),
                    "updatedByUid" to uid,
                    "updatedByName" to editorName,
                    "clientEditedAtMs" to nowMs,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                addStep("Updating timetable subject", 1) { batch -> batch.update(oldRef, updates) }
            } else {
                val newCls = if (plan.targetType == RenameTargetType.CLASS) targetNew else tc.className
                val newSec = if (plan.targetType == RenameTargetType.SECTION) targetNew.uppercase() else tc.section
                val newDocId = TimetableEngine.makeCellDocId(
                    schoolId = tc.schoolId,
                    session = tc.session,
                    className = newCls,
                    section = newSec,
                    day = tc.day,
                    slotId = tc.slotId
                )
                if (newDocId == cellId) continue
                val targetExists = !claimedTtIds.add(newDocId)
                if (targetExists) {
                    addStep("Cleaning duplicate timetable cell", 1) { batch -> batch.delete(oldRef) }
                } else {
                    val newRef = orgRef.collection("timetableCells").document(newDocId)
                    val fullPayload = mapOf<String, Any>(
                        "schoolId" to tc.schoolId,
                        "session" to tc.session.trim().take(30),
                        "className" to newCls.trim().take(40),
                        "section" to newSec.trim().take(10),
                        "day" to tc.day.wireValue,
                        "slotId" to tc.slotId.trim().take(64),
                        "subjectName" to tc.subjectName.trim().take(80),
                        "teacherId" to tc.teacherId.trim().take(128),
                        "teacherName" to tc.teacherName.trim().take(120),
                        "locked" to tc.locked,
                        "updatedByUid" to uid,
                        "updatedByName" to editorName,
                        "clientEditedAtMs" to nowMs,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    addStep("Migrating timetable cells", 2) { batch ->
                        batch.set(newRef, fullPayload)
                        batch.delete(oldRef)
                    }
                }
            }
        }

        // 7. Substitutions (current session only)
        val claimedSubIds = substitutionsById.keys.toMutableSet()
        for (subId in plan.substitutionIdsToRewrite) {
            val sub = substitutionsById[subId] ?: continue
            val oldRef = orgRef.collection("substitutions").document(subId)
            if (plan.targetType == RenameTargetType.SUBJECT) {
                val updates = mapOf<String, Any>(
                    "subjectName" to targetNew.take(80),
                    "updatedByUid" to uid,
                    "updatedByName" to editorName,
                    "clientEditedAtMs" to nowMs,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                addStep("Updating substitutions", 1) { batch -> batch.update(oldRef, updates) }
            } else {
                val newCls = if (plan.targetType == RenameTargetType.CLASS) targetNew else sub.className
                val newSec = if (plan.targetType == RenameTargetType.SECTION) targetNew.uppercase() else sub.section
                val newDocId = SubstitutionRecord.makeSubstitutionDocId(sub.date, sub.schoolId, newCls, newSec, sub.slotId)
                if (newDocId == subId) continue
                val targetExists = !claimedSubIds.add(newDocId)
                if (targetExists) {
                    addStep("Cleaning duplicate substitution", 1) { batch -> batch.delete(oldRef) }
                } else {
                    val newRef = orgRef.collection("substitutions").document(newDocId)
                    val updatedSub = sub.copy(className = newCls, section = newSec)
                    val fullPayload = updatedSub.toFirestoreMap(
                        actorUid = uid,
                        actorName = editorName,
                        editedAtMs = nowMs,
                        createdAtValue = FieldValue.serverTimestamp(),
                        updatedAtValue = FieldValue.serverTimestamp()
                    )
                    addStep("Migrating substitutions", 2) { batch ->
                        batch.set(newRef, fullPayload)
                        batch.delete(oldRef)
                    }
                }
            }
        }

        // 8. Attendance Sheets (current session only; className/section locked on update -> set + delete)
        val claimedAttIds = attendanceSheetsById.keys.toMutableSet()
        for (attId in plan.attendanceSheetIdsToRewrite) {
            val sheet = attendanceSheetsById[attId] ?: continue
            val newCls = if (plan.targetType == RenameTargetType.CLASS) targetNew else sheet.className
            val newSec = if (plan.targetType == RenameTargetType.SECTION) targetNew.uppercase() else sheet.section
            val newDocId = StudentAttendanceSheet.makeDocId(sheet.schoolId, sheet.session, newCls, newSec, sheet.date)
            if (newDocId == attId) continue
            val oldRef = orgRef.collection("studentAttendance").document(attId)
            val targetExists = !claimedAttIds.add(newDocId)
            if (targetExists) {
                addStep("Cleaning duplicate attendance sheet", 1) { batch -> batch.delete(oldRef) }
            } else {
                val newRef = orgRef.collection("studentAttendance").document(newDocId)
                val updatedSheet = sheet.copy(className = newCls, section = newSec)
                val fullPayload = updatedSheet.toFirestoreMap(
                    actorUid = uid,
                    actorName = editorName,
                    editedAtMs = nowMs,
                    createdAtValue = FieldValue.serverTimestamp(),
                    updatedAtValue = FieldValue.serverTimestamp()
                )
                addStep("Migrating attendance sheets", 2) { batch ->
                    batch.set(newRef, fullPayload)
                    batch.delete(oldRef)
                }
            }
        }

        // 9. Exam Schedules (current session only)
        for (examId in plan.examScheduleIdsToUpdate) {
            val ex = examSchedulesById[examId] ?: continue
            val updatedEntries = ex.entries.map { entry ->
                when (plan.targetType) {
                    RenameTargetType.CLASS ->
                        if (aliasSet.classesMatch(entry.className, targetNew)) entry.copy(className = targetNew) else entry
                    RenameTargetType.SUBJECT ->
                        if (aliasSet.subjectsMatch(entry.subjectName, targetNew)) entry.copy(subjectName = targetNew) else entry
                    RenameTargetType.SECTION -> entry
                }
            }
            val updatedExam = ex.copy(entries = updatedEntries)
            val ref = orgRef.collection("examSchedules").document(examId)
            val payload = updatedExam.toFirestoreMap(uid, editorName, nowMs) + ("updatedAt" to FieldValue.serverTimestamp())
            addStep("Updating exam schedules", 1) { batch -> batch.update(ref, payload) }
        }

        // 10. Teacher Permission Scopes
        for (memberUid in plan.teacherScopeMemberUidsToUpdate) {
            val scope = teacherScopesByUid[memberUid] ?: continue
            val updatedSubjectKeys = scope.assignedClassSectionSubjects.map { token ->
                val p = token.split("|")
                if (p.size != 4 || p[0] != plan.schoolId) {
                    token
                } else {
                    val cls = p[1]
                    val sec = p[2]
                    val subj = p[3]
                    when (plan.targetType) {
                        RenameTargetType.CLASS -> if (aliasSet.classesMatch(cls, targetNew)) {
                            TeacherAccessScope.makeSubjectScopeKey(p[0], targetNew, sec, subj)
                        } else token
                        RenameTargetType.SECTION -> {
                            val inScope = plan.classNameScope.isBlank() || aliasSet.classesMatch(cls, plan.classNameScope)
                            if (inScope && aliasSet.sectionsMatch(sec, targetNew, cls)) {
                                TeacherAccessScope.makeSubjectScopeKey(p[0], cls, targetNew, subj)
                            } else token
                        }
                        RenameTargetType.SUBJECT -> if (aliasSet.subjectsMatch(subj, targetNew)) {
                            TeacherAccessScope.makeSubjectScopeKey(p[0], cls, sec, targetNew)
                        } else token
                    }
                }
            }.distinct()
            val updatedCtKeys = scope.classTeacherSections.map { token ->
                val p = token.split("|")
                if (p.size != 3 || p[0] != plan.schoolId) {
                    token
                } else {
                    val cls = p[1]
                    val sec = p[2]
                    when (plan.targetType) {
                        RenameTargetType.CLASS -> if (aliasSet.classesMatch(cls, targetNew)) {
                            TeacherAccessScope.makeClassTeacherSectionKey(p[0], targetNew, sec)
                        } else token
                        RenameTargetType.SECTION -> {
                            val inScope = plan.classNameScope.isBlank() || aliasSet.classesMatch(cls, plan.classNameScope)
                            if (inScope && aliasSet.sectionsMatch(sec, targetNew, cls)) {
                                TeacherAccessScope.makeClassTeacherSectionKey(p[0], cls, targetNew)
                            } else token
                        }
                        RenameTargetType.SUBJECT -> token
                    }
                }
            }.distinct()
            val updatedScope = scope.copy(
                assignedClassSectionSubjects = updatedSubjectKeys,
                classTeacherSections = updatedCtKeys,
                assignedClassSubjects = TeacherAccessScope.deriveClassSubjects(updatedSubjectKeys),
                updatedByUid = uid
            )
            val scopeRef = orgRef.collection("teacherScopes").document(memberUid)
            val payload = updatedScope.toFirestoreMap(uid, FieldValue.serverTimestamp())
            addStep("Updating teacher permission scopes", 1) { batch -> batch.set(scopeRef, payload) }
        }

        // 11. School classTeacherNamesBySection keys (when Class or Section renamed)
        if (schoolRecord != null && plan.targetType != RenameTargetType.SUBJECT && schoolRecord.classTeacherNamesBySection.isNotEmpty()) {
            val nextCtMap = linkedMapOf<String, String>()
            var ctChanged = false
            schoolRecord.classTeacherNamesBySection.forEach { (k, v) ->
                val cls = k.substringBefore("|", "")
                val sec = k.substringAfter("|", "")
                val nextKey = when (plan.targetType) {
                    RenameTargetType.CLASS ->
                        if (cls.isNotEmpty() && aliasSet.classesMatch(cls, targetNew) && cls != targetNew) "$targetNew|$sec" else k
                    RenameTargetType.SECTION -> {
                        val inScope = plan.classNameScope.isBlank() || aliasSet.classesMatch(cls, plan.classNameScope)
                        if (inScope && sec.isNotEmpty() && aliasSet.sectionsMatch(sec, targetNew, cls) && !sec.equals(targetNew, false)) {
                            "$cls|${targetNew.uppercase()}"
                        } else k
                    }
                    RenameTargetType.SUBJECT -> k
                }
                if (nextKey != k) ctChanged = true
                if (!nextCtMap.containsKey(nextKey)) nextCtMap[nextKey] = v
            }
            if (ctChanged) {
                val cleanCtMap = nextCtMap.entries.take(120).associate { (k, v) -> k.take(60) to v.trim().take(120) }
                addStep("Updating class teacher index", 1) { batch ->
                    batch.update(
                        schoolRef,
                        mapOf(
                            "classTeacherNamesBySection" to cleanCtMap,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
        }

        val totalOps = opsWithCost.sumOf { it.second }
        if (totalOps == 0) {
            onProgress(0, 0, "All current-session records already match '$targetNew'.")
            return Result.success(0)
        }

        val chunks = CurrentSessionPropagationPlanner.chunkOperations(
            itemsWithCost = opsWithCost,
            maxOpsPerBatch = CurrentSessionPropagationPlan.SAFE_BATCH_OP_LIMIT
        )
        val costByStep = opsWithCost.toMap()

        var doneOps = 0
        return try {
            for ((batchIdx, chunk) in chunks.withIndex()) {
                val stepLabel = "${chunk.first().first} (batch ${batchIdx + 1} of ${chunks.size})"
                onProgress(doneOps, totalOps, stepLabel)
                val batch = sync.db.batch()
                var chunkOps = 0
                for (op in chunk) {
                    op.second(batch)
                    chunkOps += costByStep[op] ?: 1
                }
                batch.commit().await()
                doneOps += chunkOps
                onProgress(doneOps, totalOps, stepLabel)
            }
            sync.markSyncedNow()
            sync.orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = "RENAME_PROPAGATED",
                targetType = plan.targetType.wireValue.lowercase(),
                targetId = plan.schoolId,
                summary = "Propagated ${plan.targetType.label} '${plan.oldName}' -> '$targetNew' in session ${plan.session}: ${plan.totalDocsToUpdate} doc(s), $doneOps write op(s)",
                schoolId = plan.schoolId
            )
            onProgress(totalOps, totalOps, "Updated ${plan.totalDocsToUpdate} record(s) to '$targetNew'.")
            Result.success(doneOps)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            com.example.util.handleFirestoreError(e, OperationType.WRITE, "organisations/$orgId/schools/${plan.schoolId}")
            val msg = friendlyFirestoreErrorMessage(
                e,
                "Propagation stopped at $doneOps / $totalOps ops: ${e.message ?: "Write error"}. Re-run to resume safely."
            )
            Result.failure(IllegalStateException(msg, e))
        }
    }

    /**
     * Enqueues all backup records directly against Firestore's local cache with deterministic document IDs.
     */
    fun uploadLocalBackupToOrganisation(
        orgId: String,
        snapshot: FullBackupData,
        existingSchoolDocIds: Set<String> = emptySet(),
        existingStudentDocIds: Set<String> = emptySet(),
        existingMarkDocIds: Set<String> = emptySet(),
        existingCoDocIds: Set<String> = emptySet(),
        existingTermInfoDocIds: Set<String> = emptySet(),
        onProgress: (completed: Int, total: Int, statusText: String) -> Unit
    ): Result<String> {
        val uid = sync.currentUidOrNull() ?: return Result.failure(IllegalStateException("Not signed in"))
        val editorName = sync.orgRepo.currentEditorName().take(120)
        val orgRef = sync.db.collection("organisations").document(orgId)
        val validMarks = snapshot.marks.filter { it.componentKey in MarkComponent.validKeys && it.rawValue.isNotBlank() }
        val totalOps = (1 + snapshot.schools.size + snapshot.students.size +
            validMarks.size + snapshot.coScholastic.size + snapshot.termInfos.size).coerceAtLeast(1)
        var done = 0
        val nowMs = System.currentTimeMillis()

        return try {
            onProgress(0, totalOps, "Queuing global settings…")
            sync.attachSyncListeners(
                orgRef.update(
                    mapOf(
                        "settings" to CloudOrgSettings.fromEntity(snapshot.settings).toMap(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ),
                OperationType.UPDATE,
                "organisations/$orgId"
            )
            done++
            onProgress(done, totalOps, "Restoring ${snapshot.schools.size} school(s)…")

            val schoolDocIdByLocalId = mutableMapOf<Long, String>()
            val studentDocIdByLocalId = mutableMapOf<Long, Triple<String, String, StudentEntity>>()

            for (school in snapshot.schools) {
                val schDocId = OfflineSyncEngine.deterministicBackupSchoolDocId(school.name, school.id)
                schoolDocIdByLocalId[school.id] = schDocId
                val groups = snapshot.classGroups
                    .filter { it.schoolId == school.id }
                    .sortedBy { it.sortOrder }
                    .map { grp ->
                        val subs = snapshot.subjects
                            .filter { it.classGroupId == grp.id }
                            .sortedBy { it.sortOrder }
                            .map { it.name }
                            .ifEmpty { DefaultSubjects.forTemplateKey(grp.templateKey) }
                        CloudClassGroupItem(
                            id = "grp_${grp.id}",
                            name = grp.name,
                            shortLabel = grp.shortLabel,
                            sortOrder = grp.sortOrder,
                            templateKey = grp.templateKey,
                            subjects = subs
                        )
                    }
                val classes = snapshot.schoolClasses
                    .filter { it.schoolId == school.id }
                    .sortedBy { it.sortOrder }
                    .map { cls ->
                        CloudSchoolClassItem(
                            id = "cls_${cls.id}",
                            classGroupId = "grp_${cls.classGroupId}",
                            name = cls.name,
                            sortOrder = cls.sortOrder
                        )
                    }
                val schoolRef = orgRef.collection("schools").document(schDocId)
                val schTask = if (schDocId in existingSchoolDocIds) {
                    schoolRef.update(
                        mapOf(
                            "name" to school.name.take(120),
                            "address" to school.address.take(300),
                            "mobile" to school.mobile.take(40),
                            "email" to school.email.take(160),
                            "logoBase64" to school.logoBase64.take(215_000),
                            "active" to school.active,
                            "classGroups" to groups.map { it.toMap() },
                            "classes" to classes.map { it.toMap() },
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    schoolRef.set(
                        mapOf(
                            "schoolKey" to schDocId,
                            "name" to school.name.take(120),
                            "address" to school.address.take(300),
                            "mobile" to school.mobile.take(40),
                            "email" to school.email.take(160),
                            "logoBase64" to school.logoBase64.take(215_000),
                            "active" to school.active,
                            "classGroups" to groups.map { it.toMap() },
                            "classes" to classes.map { it.toMap() },
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                sync.attachSyncListeners(schTask, OperationType.WRITE, "organisations/$orgId/schools/$schDocId")
                done++
                onProgress(done, totalOps, "Restored school '${school.name}'")
            }

            val studentsBySchool = snapshot.students.groupBy { it.schoolId }
            for ((localSchId, schStudents) in studentsBySchool) {
                val schDocId = schoolDocIdByLocalId[localSchId] ?: continue
                val col = orgRef.collection("schools").document(schDocId).collection("students")

                schStudents.chunked(200).forEach { chunk ->
                    val batch = sync.db.batch()
                    chunk.forEach { st ->
                        val stuDocId = OfflineSyncEngine.deterministicBackupStudentDocId(
                            session = st.session,
                            admNo = st.admNo,
                            fallbackLocalId = st.id
                        )
                        studentDocIdByLocalId[st.id] = Triple(schDocId, stuDocId, st)
                        val ref = col.document(stuDocId)
                        if (stuDocId in existingStudentDocIds) {
                            batch.update(
                                ref,
                                mapOf(
                                    "classId" to "cls_${st.classId}",
                                    "session" to st.session.take(30),
                                    "admNo" to st.admNo.take(60),
                                    "name" to st.name.take(120),
                                    "fatherName" to st.fatherName.take(120),
                                    "motherName" to st.motherName.take(120),
                                    "dob" to st.dob.take(40),
                                    "mobile" to st.mobile.take(40),
                                    "address" to st.address.take(300),
                                    "photoBase64" to st.photoBase64.take(215_000),
                                    "className" to st.className.take(40),
                                    "section" to st.section.uppercase().ifBlank { "A" }.take(10),
                                    "rollNo" to st.rollNo.coerceIn(1, 9999).toLong(),
                                    "sample" to st.isSample,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        } else {
                            batch.set(
                                ref,
                                mapOf(
                                    "schoolId" to schDocId,
                                    "classId" to "cls_${st.classId}",
                                    "session" to st.session.take(30),
                                    "admNo" to st.admNo.take(60),
                                    "name" to st.name.take(120),
                                    "fatherName" to st.fatherName.take(120),
                                    "motherName" to st.motherName.take(120),
                                    "dob" to st.dob.take(40),
                                    "mobile" to st.mobile.take(40),
                                    "address" to st.address.take(300),
                                    "photoBase64" to st.photoBase64.take(215_000),
                                    "className" to st.className.take(40),
                                    "section" to st.section.uppercase().ifBlank { "A" }.take(10),
                                    "rollNo" to st.rollNo.coerceIn(1, 9999).toLong(),
                                    "sample" to st.isSample,
                                    "createdAt" to FieldValue.serverTimestamp(),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                    }
                    sync.attachSyncListeners(batch.commit(), OperationType.WRITE, "organisations/$orgId/schools/$schDocId/students")
                    done += chunk.size
                    onProgress(done, totalOps, "Restored $done / $totalOps records…")
                }
            }

            val marksBySchool = validMarks.groupBy { studentDocIdByLocalId[it.studentId]?.first }
            for ((schDocId, schMarks) in marksBySchool) {
                if (schDocId == null) continue
                val col = orgRef.collection("schools").document(schDocId).collection("marks")
                schMarks.chunked(200).forEach { chunk ->
                    val batch = sync.db.batch()
                    chunk.forEach { m ->
                        val (_, stuDocId, st) = studentDocIdByLocalId[m.studentId] ?: return@forEach
                        val markDocId = OrgAcademicRepository.makeMarkDocId(stuDocId, m.subjectName, m.componentKey)
                        val ref = col.document(markDocId)
                        if (markDocId in existingMarkDocIds) {
                            batch.update(
                                ref,
                                mapOf(
                                    "className" to st.className.take(40),
                                    "rawValue" to m.rawValue.take(16),
                                    "updatedByUid" to uid,
                                    "updatedByName" to editorName,
                                    "clientEditedAtMs" to nowMs,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        } else {
                            batch.set(
                                ref,
                                mapOf(
                                    "studentId" to stuDocId,
                                    "schoolId" to schDocId,
                                    "className" to st.className.take(40),
                                    "subjectName" to m.subjectName.take(80),
                                    "componentKey" to m.componentKey,
                                    "rawValue" to m.rawValue.take(16),
                                    "updatedByUid" to uid,
                                    "updatedByName" to editorName,
                                    "clientEditedAtMs" to nowMs,
                                    "createdAt" to FieldValue.serverTimestamp(),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                    }
                    sync.attachSyncListeners(batch.commit(), OperationType.WRITE, "organisations/$orgId/schools/$schDocId/marks")
                    done += chunk.size
                    onProgress(done, totalOps, "Restored $done / $totalOps records…")
                }
            }

            val coBySchool = snapshot.coScholastic.groupBy { studentDocIdByLocalId[it.studentId]?.first }
            for ((schDocId, schCo) in coBySchool) {
                if (schDocId == null) continue
                val col = orgRef.collection("schools").document(schDocId).collection("coScholastic")
                schCo.chunked(200).forEach { chunk ->
                    val batch = sync.db.batch()
                    chunk.forEach { c ->
                        val (_, stuDocId, _) = studentDocIdByLocalId[c.studentId] ?: return@forEach
                        val docId = OrgAcademicRepository.makeCoDocId(stuDocId, c.termNo, c.areaCode)
                        val ref = col.document(docId)
                        if (docId in existingCoDocIds) {
                            batch.update(
                                ref,
                                mapOf(
                                    "grade" to c.grade.take(10),
                                    "updatedByUid" to uid,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        } else {
                            batch.set(
                                ref,
                                mapOf(
                                    "studentId" to stuDocId,
                                    "schoolId" to schDocId,
                                    "termNo" to c.termNo.coerceIn(1, 2).toLong(),
                                    "areaCode" to c.areaCode.take(40),
                                    "grade" to c.grade.take(10),
                                    "updatedByUid" to uid,
                                    "createdAt" to FieldValue.serverTimestamp(),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                    }
                    sync.attachSyncListeners(batch.commit(), OperationType.WRITE, "organisations/$orgId/schools/$schDocId/coScholastic")
                    done += chunk.size
                    onProgress(done, totalOps, "Restored $done / $totalOps records…")
                }
            }

            val tiBySchool = snapshot.termInfos.groupBy { studentDocIdByLocalId[it.studentId]?.first }
            for ((schDocId, schTi) in tiBySchool) {
                if (schDocId == null) continue
                val col = orgRef.collection("schools").document(schDocId).collection("termInfo")
                schTi.chunked(200).forEach { chunk ->
                    val batch = sync.db.batch()
                    chunk.forEach { t ->
                        val (_, stuDocId, _) = studentDocIdByLocalId[t.studentId] ?: return@forEach
                        val docId = OrgAcademicRepository.makeTermInfoDocId(stuDocId, t.termNo)
                        val ref = col.document(docId)
                        if (docId in existingTermInfoDocIds) {
                            batch.update(
                                ref,
                                mapOf(
                                    "daysPresent" to t.daysPresent.coerceIn(0, 366).toLong(),
                                    "workingDays" to t.workingDays.coerceIn(0, 366).toLong(),
                                    "remarks" to t.remarks.take(400),
                                    "promotedTo" to t.promotedTo.take(60),
                                    "reportDate" to t.reportDate.take(40),
                                    "updatedByUid" to uid,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        } else {
                            batch.set(
                                ref,
                                mapOf(
                                    "studentId" to stuDocId,
                                    "schoolId" to schDocId,
                                    "termNo" to t.termNo.coerceIn(1, 2).toLong(),
                                    "daysPresent" to t.daysPresent.coerceIn(0, 366).toLong(),
                                    "workingDays" to t.workingDays.coerceIn(0, 366).toLong(),
                                    "remarks" to t.remarks.take(400),
                                    "promotedTo" to t.promotedTo.take(60),
                                    "reportDate" to t.reportDate.take(40),
                                    "updatedByUid" to uid,
                                    "createdAt" to FieldValue.serverTimestamp(),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                    }
                    sync.attachSyncListeners(batch.commit(), OperationType.WRITE, "organisations/$orgId/schools/$schDocId/termInfo")
                    done += chunk.size
                    onProgress(done, totalOps, "Restored $done / $totalOps records…")
                }
            }

            val suffix = if (sync.orgRepo.isCurrentlyOnline()) "synced cleanly." else "saved offline — will sync automatically when online."
            val summary = "Restored ${snapshot.schools.size} school(s), ${snapshot.students.size} student(s), and ${validMarks.size} mark(s) ($suffix)"
            sync.orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = "LOCAL_DATA_MIGRATED",
                targetType = "migration",
                targetId = orgId,
                summary = summary.take(300)
            )
            onProgress(totalOps, totalOps, summary)
            Result.success(summary)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            com.example.util.handleFirestoreError(e, OperationType.WRITE, "organisations/$orgId/schools")
            Result.failure(e)
        }
    }
}
