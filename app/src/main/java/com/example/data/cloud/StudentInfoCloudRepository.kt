package com.example.data.cloud

import com.example.domain.StudentInfoGroup
import com.example.domain.StudentInfoRecord
import com.example.domain.StudentInfoValidator
import com.example.util.OperationType
import com.example.util.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.WriteBatch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

data class StudentInfoPage(
    val records: List<StudentInfoRecord>,
    val lastSnapshot: DocumentSnapshot?,
    val hasMore: Boolean
)

/**
 * On-demand cloud repository for extended student records (`organisations/{orgId}/studentInfo/{studentId}`).
 *
 * - Strictly 0 persistent listeners (`snapshots()` is NEVER used here; Home launch cost = 0 reads).
 * - Uses bounded `.whereEqualTo("schoolId", schoolDocId).limit(50)` + cursor pagination with zero composite indexes.
 * - Groups fields into 5 strictly-allowlisted maps (`identityIds`, `categoryFacilities`, `familyBank`,
 *   `addressLocation`, `previousAcademic`) so full 54-field writes evaluate well within Firestore's 1,000-expression cap.
 * - Enforces `aadhaarLast4` only (4 digits max) and never forwards anything to Parent `childSummaries`.
 */
class StudentInfoCloudRepository(
    private val orgRepo: OrgCloudRepository,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val db: FirebaseFirestore get() = orgRepo.db

    private fun requireUid(): String =
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Please sign in before accessing student records.")

    suspend fun getStudentInfo(orgId: String, studentId: String): Result<StudentInfoRecord?> {
        if (orgId.isBlank() || studentId.isBlank()) return Result.success(null)
        val colPath = "organisations/$orgId/studentInfo"
        return try {
            requireUid()
            val snap = db.collection("organisations").document(orgId)
                .collection("studentInfo").document(studentId)
                .get()
                .await()
            ReadMeter.recordOneShotGet(colPath, if (snap.exists()) 1 else 0)
            Result.success(if (snap.exists()) parseDoc(snap) else null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "$colPath/$studentId")
            Result.failure(e)
        }
    }

    suspend fun fetchStudentInfoPage(
        orgId: String,
        schoolDocId: String,
        cursor: DocumentSnapshot? = null,
        limit: Int = CollectionQueryLimits.DEFAULT_PAGE_SIZE
    ): Result<StudentInfoPage> {
        if (orgId.isBlank() || schoolDocId.isBlank()) {
            return Result.success(StudentInfoPage(emptyList(), null, hasMore = false))
        }
        val colPath = "organisations/$orgId/studentInfo"
        val boundedLimit = limit.coerceIn(1, CollectionQueryLimits.DEFAULT_PAGE_SIZE)
        return try {
            requireUid()
            var query = db.collection("organisations").document(orgId)
                .collection("studentInfo")
                .whereEqualTo("schoolId", schoolDocId)
                .limit(boundedLimit.toLong())
            if (cursor != null) {
                query = query.startAfter(cursor)
            }
            val snap = query.get().await()
            ReadMeter.recordOneShotGet(colPath, snap.size())
            val docs = snap.documents
            val parsed = docs.mapNotNull { parseDoc(it) }
            Result.success(
                StudentInfoPage(
                    records = parsed,
                    lastSnapshot = docs.lastOrNull(),
                    hasMore = docs.size >= boundedLimit
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, colPath)
            Result.failure(e)
        }
    }

    suspend fun saveStudentInfoGroup(
        orgId: String,
        schoolDocId: String,
        record: StudentInfoRecord,
        group: StudentInfoGroup
    ): Result<StudentInfoRecord> {
        if (orgId.isBlank() || schoolDocId.isBlank() || record.studentId.isBlank()) {
            return Result.failure(IllegalArgumentException("Missing student or school identifier."))
        }
        val colPath = "organisations/$orgId/studentInfo"
        return try {
            val uid = requireUid()
            val nowMs = System.currentTimeMillis()
            val clean = StudentInfoValidator.normalizedCopy(
                record.copy(
                    schoolId = schoolDocId,
                    updatedByUid = uid,
                    updatedAtMs = nowMs
                )
            )
            val docRef = db.collection("organisations").document(orgId)
                .collection("studentInfo").document(clean.studentId)
            val existing = docRef.get().await()
            ReadMeter.recordOneShotGet(colPath, if (existing.exists()) 1 else 0)
            val groupField = groupFirestoreKey(group)
            val groupPayload = buildGroupPayloadMap(clean, group)

            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        groupField to groupPayload,
                        "updatedByUid" to uid,
                        "updatedAtMs" to nowMs,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val fullMap = buildFullCreatePayload(
                    record = clean,
                    uid = uid,
                    nowMs = nowMs,
                    createdAtValue = FieldValue.serverTimestamp(),
                    updatedAtValue = FieldValue.serverTimestamp()
                )
                docRef.set(fullMap).await()
            }
            Result.success(clean)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "$colPath/${record.studentId}")
            Result.failure(e)
        }
    }

    suspend fun saveStudentInfoFull(
        orgId: String,
        schoolDocId: String,
        record: StudentInfoRecord
    ): Result<StudentInfoRecord> {
        if (orgId.isBlank() || schoolDocId.isBlank() || record.studentId.isBlank()) {
            return Result.failure(IllegalArgumentException("Missing student or school identifier."))
        }
        val colPath = "organisations/$orgId/studentInfo"
        return try {
            val uid = requireUid()
            val nowMs = System.currentTimeMillis()
            val clean = StudentInfoValidator.normalizedCopy(
                record.copy(
                    schoolId = schoolDocId,
                    updatedByUid = uid,
                    updatedAtMs = nowMs
                )
            )
            val docRef = db.collection("organisations").document(orgId)
                .collection("studentInfo").document(clean.studentId)
            val existing = docRef.get().await()
            ReadMeter.recordOneShotGet(colPath, if (existing.exists()) 1 else 0)
            if (existing.exists()) {
                docRef.update(buildFullUpdatePayload(clean, uid, nowMs, FieldValue.serverTimestamp())).await()
            } else {
                docRef.set(
                    buildFullCreatePayload(
                        record = clean,
                        uid = uid,
                        nowMs = nowMs,
                        createdAtValue = FieldValue.serverTimestamp(),
                        updatedAtValue = FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(clean)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "$colPath/${record.studentId}")
            Result.failure(e)
        }
    }

    companion object {
        const val GROUP_IDENTITY_IDS = "identityIds"
        const val GROUP_CATEGORY_FACILITIES = "categoryFacilities"
        const val GROUP_FAMILY_BANK = "familyBank"
        const val GROUP_ADDRESS_LOCATION = "addressLocation"
        const val GROUP_PREVIOUS_ACADEMIC = "previousAcademic"

        fun groupFirestoreKey(group: StudentInfoGroup): String = when (group) {
            StudentInfoGroup.IDENTITY_IDS -> GROUP_IDENTITY_IDS
            StudentInfoGroup.CATEGORY_FACILITIES -> GROUP_CATEGORY_FACILITIES
            StudentInfoGroup.FAMILY_BANK -> GROUP_FAMILY_BANK
            StudentInfoGroup.ADDRESS_LOCATION -> GROUP_ADDRESS_LOCATION
            StudentInfoGroup.PREVIOUS_ACADEMIC -> GROUP_PREVIOUS_ACADEMIC
        }

        fun buildGroupPayloadMap(record: StudentInfoRecord, group: StudentInfoGroup): Map<String, Any> =
            when (group) {
                StudentInfoGroup.IDENTITY_IDS -> mapOf(
                    "pen" to record.pen.trim().take(32),
                    "apaarId" to record.apaarId.trim().take(32),
                    "aadhaarLast4" to StudentInfoValidator.sanitizeAadhaarLast4(record.aadhaarLast4),
                    "aadhaarOnFile" to record.aadhaarOnFile,
                    "birthRegNo" to record.birthRegNo.trim().take(64),
                    "gender" to record.gender.trim().take(20),
                    "bloodGroup" to record.bloodGroup.trim().take(12),
                    "nationality" to record.nationality.trim().take(60),
                    "motherTongue" to record.motherTongue.trim().take(60)
                )
                StudentInfoGroup.CATEGORY_FACILITIES -> mapOf(
                    "socialCategory" to record.socialCategory.trim().take(24),
                    "minorityGroup" to record.minorityGroup.trim().take(24),
                    "religion" to record.religion.trim().take(60),
                    "bplCard" to record.bplCard,
                    "bplNumber" to record.bplNumber.trim().take(64),
                    "ewsEligible" to record.ewsEligible,
                    "cwsn" to record.cwsn,
                    "disabilityType" to record.disabilityType.trim().take(80),
                    "freeTextbook" to record.freeTextbook,
                    "freeUniform" to record.freeUniform,
                    "freeTransportFacility" to record.freeTransportFacility,
                    "scholarshipType" to record.scholarshipType.trim().take(80)
                )
                StudentInfoGroup.FAMILY_BANK -> mapOf(
                    "guardianName" to record.guardianName.trim().take(120),
                    "guardianRelation" to record.guardianRelation.trim().take(60),
                    "parentEmail" to record.parentEmail.trim().take(120),
                    "fatherQualification" to record.fatherQualification.trim().take(80),
                    "fatherOccupation" to record.fatherOccupation.trim().take(80),
                    "motherQualification" to record.motherQualification.trim().take(80),
                    "motherOccupation" to record.motherOccupation.trim().take(80),
                    "annualFamilyIncome" to record.annualFamilyIncome.coerceIn(0L, 1_000_000_000L),
                    "bankAccountHolder" to record.bankAccountHolder.trim().take(120),
                    "bankName" to record.bankName.trim().take(100),
                    "bankAccountNumber" to record.bankAccountNumber.trim().take(40),
                    "bankIfsc" to record.bankIfsc.trim().take(16)
                )
                StudentInfoGroup.ADDRESS_LOCATION -> mapOf(
                    "villageOrWard" to record.villageOrWard.trim().take(100),
                    "blockOrTaluka" to record.blockOrTaluka.trim().take(100),
                    "district" to record.district.trim().take(100),
                    "stateName" to record.stateName.trim().take(80),
                    "pincode" to record.pincode.trim().take(12),
                    "habitation" to record.habitation.trim().take(100),
                    "permanentAddress" to record.permanentAddress.trim().take(300)
                )
                StudentInfoGroup.PREVIOUS_ACADEMIC -> mapOf(
                    "previousClass" to record.previousClass.trim().take(40),
                    "previousResult" to record.previousResult.trim().take(40),
                    "previousPercentage" to record.previousPercentage.trim().take(20),
                    "previousAttendanceDays" to record.previousAttendanceDays.coerceIn(0, 366).toLong(),
                    "tcNumber" to record.tcNumber.trim().take(60),
                    "tcDate" to record.tcDate.trim().take(24),
                    "mediumOfInstruction" to record.mediumOfInstruction.trim().take(60),
                    "streamName" to record.streamName.trim().take(60)
                )
            }

        fun buildFullCreatePayload(
            record: StudentInfoRecord,
            uid: String,
            nowMs: Long,
            createdAtValue: Any,
            updatedAtValue: Any
        ): Map<String, Any> {
            val clean = StudentInfoValidator.normalizedCopy(record)
            return mapOf(
                "studentId" to clean.studentId,
                "schoolId" to clean.schoolId,
                "updatedByUid" to uid,
                "updatedAtMs" to nowMs.coerceAtLeast(0L),
                "createdAt" to createdAtValue,
                "updatedAt" to updatedAtValue,
                GROUP_IDENTITY_IDS to buildGroupPayloadMap(clean, StudentInfoGroup.IDENTITY_IDS),
                GROUP_CATEGORY_FACILITIES to buildGroupPayloadMap(clean, StudentInfoGroup.CATEGORY_FACILITIES),
                GROUP_FAMILY_BANK to buildGroupPayloadMap(clean, StudentInfoGroup.FAMILY_BANK),
                GROUP_ADDRESS_LOCATION to buildGroupPayloadMap(clean, StudentInfoGroup.ADDRESS_LOCATION),
                GROUP_PREVIOUS_ACADEMIC to buildGroupPayloadMap(clean, StudentInfoGroup.PREVIOUS_ACADEMIC)
            )
        }

        fun buildFullUpdatePayload(
            record: StudentInfoRecord,
            uid: String,
            nowMs: Long,
            updatedAtValue: Any
        ): Map<String, Any> {
            val clean = StudentInfoValidator.normalizedCopy(record)
            return mapOf(
                "updatedByUid" to uid,
                "updatedAtMs" to nowMs.coerceAtLeast(0L),
                "updatedAt" to updatedAtValue,
                GROUP_IDENTITY_IDS to buildGroupPayloadMap(clean, StudentInfoGroup.IDENTITY_IDS),
                GROUP_CATEGORY_FACILITIES to buildGroupPayloadMap(clean, StudentInfoGroup.CATEGORY_FACILITIES),
                GROUP_FAMILY_BANK to buildGroupPayloadMap(clean, StudentInfoGroup.FAMILY_BANK),
                GROUP_ADDRESS_LOCATION to buildGroupPayloadMap(clean, StudentInfoGroup.ADDRESS_LOCATION),
                GROUP_PREVIOUS_ACADEMIC to buildGroupPayloadMap(clean, StudentInfoGroup.PREVIOUS_ACADEMIC)
            )
        }

        fun writeUpsertInBatch(
            batch: WriteBatch,
            db: FirebaseFirestore,
            orgId: String,
            record: StudentInfoRecord,
            uid: String,
            nowMs: Long,
            existsInFirestore: Boolean
        ) {
            val ref = db.collection("organisations").document(orgId)
                .collection("studentInfo").document(record.studentId)
            if (existsInFirestore) {
                batch.update(ref, buildFullUpdatePayload(record, uid, nowMs, FieldValue.serverTimestamp()))
            } else {
                batch.set(
                    ref,
                    buildFullCreatePayload(
                        record = record,
                        uid = uid,
                        nowMs = nowMs,
                        createdAtValue = FieldValue.serverTimestamp(),
                        updatedAtValue = FieldValue.serverTimestamp()
                    )
                )
            }
        }

        fun parseDoc(snap: DocumentSnapshot): StudentInfoRecord? = fromMap(snap.id, snap.data)

        fun fromMap(docId: String, data: Map<String, Any>?): StudentInfoRecord? {
            if (data == null) return null
            val studentId = (data["studentId"] as? String)?.trim().orEmpty().ifBlank { docId }
            val schoolId = (data["schoolId"] as? String)?.trim().orEmpty()
            if (studentId.isBlank() || schoolId.isBlank()) return null

            val idMap = data[GROUP_IDENTITY_IDS] as? Map<*, *> ?: emptyMap<String, Any>()
            val catMap = data[GROUP_CATEGORY_FACILITIES] as? Map<*, *> ?: emptyMap<String, Any>()
            val famMap = data[GROUP_FAMILY_BANK] as? Map<*, *> ?: emptyMap<String, Any>()
            val locMap = data[GROUP_ADDRESS_LOCATION] as? Map<*, *> ?: emptyMap<String, Any>()
            val acadMap = data[GROUP_PREVIOUS_ACADEMIC] as? Map<*, *> ?: emptyMap<String, Any>()

            return StudentInfoRecord(
                studentId = studentId,
                schoolId = schoolId,
                pen = (idMap["pen"] as? String).orEmpty(),
                apaarId = (idMap["apaarId"] as? String).orEmpty(),
                aadhaarLast4 = StudentInfoValidator.sanitizeAadhaarLast4((idMap["aadhaarLast4"] as? String).orEmpty()),
                aadhaarOnFile = (idMap["aadhaarOnFile"] as? Boolean) ?: false,
                birthRegNo = (idMap["birthRegNo"] as? String).orEmpty(),
                gender = (idMap["gender"] as? String).orEmpty(),
                bloodGroup = (idMap["bloodGroup"] as? String).orEmpty(),
                nationality = (idMap["nationality"] as? String).orEmpty().ifBlank { "Indian" },
                motherTongue = (idMap["motherTongue"] as? String).orEmpty(),
                socialCategory = (catMap["socialCategory"] as? String).orEmpty(),
                minorityGroup = (catMap["minorityGroup"] as? String).orEmpty(),
                religion = (catMap["religion"] as? String).orEmpty(),
                bplCard = (catMap["bplCard"] as? Boolean) ?: false,
                bplNumber = (catMap["bplNumber"] as? String).orEmpty(),
                ewsEligible = (catMap["ewsEligible"] as? Boolean) ?: false,
                cwsn = (catMap["cwsn"] as? Boolean) ?: false,
                disabilityType = (catMap["disabilityType"] as? String).orEmpty(),
                freeTextbook = (catMap["freeTextbook"] as? Boolean) ?: false,
                freeUniform = (catMap["freeUniform"] as? Boolean) ?: false,
                freeTransportFacility = (catMap["freeTransportFacility"] as? Boolean) ?: false,
                scholarshipType = (catMap["scholarshipType"] as? String).orEmpty(),
                guardianName = (famMap["guardianName"] as? String).orEmpty(),
                guardianRelation = (famMap["guardianRelation"] as? String).orEmpty(),
                parentEmail = (famMap["parentEmail"] as? String).orEmpty(),
                fatherQualification = (famMap["fatherQualification"] as? String).orEmpty(),
                fatherOccupation = (famMap["fatherOccupation"] as? String).orEmpty(),
                motherQualification = (famMap["motherQualification"] as? String).orEmpty(),
                motherOccupation = (famMap["motherOccupation"] as? String).orEmpty(),
                annualFamilyIncome = (famMap["annualFamilyIncome"] as? Number)?.toLong() ?: 0L,
                bankAccountHolder = (famMap["bankAccountHolder"] as? String).orEmpty(),
                bankName = (famMap["bankName"] as? String).orEmpty(),
                bankAccountNumber = (famMap["bankAccountNumber"] as? String).orEmpty(),
                bankIfsc = (famMap["bankIfsc"] as? String).orEmpty(),
                villageOrWard = (locMap["villageOrWard"] as? String).orEmpty(),
                blockOrTaluka = (locMap["blockOrTaluka"] as? String).orEmpty(),
                district = (locMap["district"] as? String).orEmpty(),
                stateName = (locMap["stateName"] as? String).orEmpty(),
                pincode = (locMap["pincode"] as? String).orEmpty(),
                habitation = (locMap["habitation"] as? String).orEmpty(),
                permanentAddress = (locMap["permanentAddress"] as? String).orEmpty(),
                previousClass = (acadMap["previousClass"] as? String).orEmpty(),
                previousResult = (acadMap["previousResult"] as? String).orEmpty(),
                previousPercentage = (acadMap["previousPercentage"] as? String).orEmpty(),
                previousAttendanceDays = (acadMap["previousAttendanceDays"] as? Number)?.toInt() ?: 0,
                tcNumber = (acadMap["tcNumber"] as? String).orEmpty(),
                tcDate = (acadMap["tcDate"] as? String).orEmpty(),
                mediumOfInstruction = (acadMap["mediumOfInstruction"] as? String).orEmpty(),
                streamName = (acadMap["streamName"] as? String).orEmpty(),
                updatedByUid = (data["updatedByUid"] as? String).orEmpty(),
                updatedAtMs = (data["updatedAtMs"] as? Number)?.toLong() ?: 0L
            )
        }
    }
}
