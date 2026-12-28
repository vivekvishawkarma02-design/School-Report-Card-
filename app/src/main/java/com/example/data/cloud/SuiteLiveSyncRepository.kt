package com.example.data.cloud

import com.example.domain.BillingConstants
import com.example.domain.OwnerSuiteControlPolicy
import com.example.domain.SuiteCommunityChannel
import com.example.domain.SuiteCommunityPost
import com.example.domain.SuiteStudyResource
import com.example.domain.SuiteStudyResourceKind
import com.example.domain.SuiteTargetAudience
import com.example.domain.SuiteUiPattern
import com.example.domain.SuiteVideoRoomRecord
import com.example.domain.VideoCallRoomPlanner
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.functions.FirebaseFunctions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

/**
 * Live Firestore + Cloud Functions synchronization repository for cross-app suite modules:
 * - `organisations/{orgId}/suitePolicies/default`
 * - `organisations/{orgId}/communityPosts/{postId}`
 * - `organisations/{orgId}/studyResources/{resourceId}`
 * - `organisations/{orgId}/videoRooms/{roomId}`
 * - `organisations/{orgId}/guardianLinks/{uid}`
 * - `crossSchoolPosts/{postId}`
 *
 * Strictly capped single-shot queries (`.limit(...)`) so read counts remain bounded and predictable.
 */
class SuiteLiveSyncRepository(
    private val dbProvider: () -> FirebaseFirestore = { FirebaseFirestore.getInstance() },
    private val authProvider: () -> FirebaseAuth = { FirebaseAuth.getInstance() }
) {
    private val currentUid: String get() = authProvider().currentUser?.uid.orEmpty()

    suspend fun fetchSuitePolicy(orgId: String): Result<OwnerSuiteControlPolicy> {
        if (orgId.isBlank()) return Result.success(OwnerSuiteControlPolicy())
        return try {
            val snap = dbProvider()
                .collection("organisations").document(orgId)
                .collection("suitePolicies").document("default")
                .get().await()
            if (!snap.exists()) {
                return Result.success(OwnerSuiteControlPolicy())
            }
            Result.success(
                OwnerSuiteControlPolicy(
                    allowTeachersCommunityPost = snap.getBoolean("allowTeachersCommunityPost") ?: true,
                    allowCrossSchoolNetwork = snap.getBoolean("allowCrossSchoolNetwork") ?: true,
                    allowParentCommunityAccess = snap.getBoolean("allowParentCommunityAccess") ?: true,
                    allowParentVideoPtm = snap.getBoolean("allowParentVideoPtm") ?: true,
                    allowParentOnlineFeeGateway = snap.getBoolean("allowParentOnlineFeeGateway") ?: true,
                    allowParentOfflineChess = snap.getBoolean("allowParentOfflineChess") ?: true,
                    allowParentChildWiki = snap.getBoolean("allowParentChildWiki") ?: true,
                    allowTransportCommunityChat = snap.getBoolean("allowTransportCommunityChat") ?: true,
                    allowTransportOfflineGame = snap.getBoolean("allowTransportOfflineGame") ?: false,
                    studyToolsEnabled = snap.getBoolean("studyToolsEnabled") ?: true,
                    uiPattern = SuiteUiPattern.fromWire(snap.getString("uiPattern")),
                    announcementBanner = snap.getString("announcementBanner").orEmpty()
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun saveSuitePolicy(
        orgId: String,
        policy: OwnerSuiteControlPolicy,
        actorName: String,
        nowMs: Long = System.currentTimeMillis()
    ): Result<Unit> {
        val uid = currentUid
        if (orgId.isBlank() || uid.isBlank()) {
            return Result.failure(IllegalStateException("Sign in to sync suite policies."))
        }
        return try {
            val payload = hashMapOf<String, Any>(
                "allowTeachersCommunityPost" to policy.allowTeachersCommunityPost,
                "allowCrossSchoolNetwork" to policy.allowCrossSchoolNetwork,
                "allowParentCommunityAccess" to policy.allowParentCommunityAccess,
                "allowParentVideoPtm" to policy.allowParentVideoPtm,
                "allowParentOnlineFeeGateway" to policy.allowParentOnlineFeeGateway,
                "allowParentOfflineChess" to policy.allowParentOfflineChess,
                "allowParentChildWiki" to policy.allowParentChildWiki,
                "allowTransportCommunityChat" to policy.allowTransportCommunityChat,
                "allowTransportOfflineGame" to policy.allowTransportOfflineGame,
                "studyToolsEnabled" to policy.studyToolsEnabled,
                "uiPattern" to policy.uiPattern.wireValue,
                "announcementBanner" to policy.announcementBanner.trim().take(280),
                "updatedByUid" to uid,
                "updatedByName" to actorName.trim().ifBlank { "Owner" }.take(120),
                "updatedAtMs" to nowMs.coerceAtLeast(0L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            dbProvider()
                .collection("organisations").document(orgId)
                .collection("suitePolicies").document("default")
                .set(payload).await()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun fetchCommunityPosts(
        orgId: String,
        includeCrossSchoolForum: Boolean
    ): Result<List<SuiteCommunityPost>> {
        if (orgId.isBlank()) return Result.success(emptyList())
        return try {
            val db = dbProvider()
            val orgDocs = db.collection("organisations").document(orgId)
                .collection("communityPosts")
                .orderBy("createdAtMs", Query.Direction.DESCENDING)
                .limit(20)
                .get().await()
            val orgPosts = orgDocs.documents.mapNotNull { doc ->
                val msg = doc.getString("message")?.trim().orEmpty()
                if (msg.isBlank()) return@mapNotNull null
                SuiteCommunityPost(
                    id = doc.id,
                    channel = SuiteCommunityChannel.fromWire(doc.getString("channel")),
                    groupTag = doc.getString("groupTag").orEmpty().ifBlank { "General" },
                    authorName = doc.getString("authorName").orEmpty().ifBlank { "Campus Member" },
                    authorRole = doc.getString("authorRole").orEmpty().ifBlank { "Staff" },
                    message = msg,
                    likesCount = (doc.getLong("likesCount") ?: 0L).toInt().coerceAtLeast(0),
                    isCrossSchool = doc.getBoolean("isCrossSchool") ?: false,
                    createdAtLabel = "Live",
                    createdAtMs = (doc.getLong("createdAtMs") ?: 0L).coerceAtLeast(0L)
                )
            }
            val crossPosts = if (includeCrossSchoolForum) {
                runCatching {
                    db.collection("crossSchoolPosts")
                        .orderBy("createdAtMs", Query.Direction.DESCENDING)
                        .limit(12)
                        .get().await().documents.mapNotNull { doc ->
                            val msg = doc.getString("message")?.trim().orEmpty()
                            if (msg.isBlank()) return@mapNotNull null
                            SuiteCommunityPost(
                                id = doc.id,
                                channel = SuiteCommunityChannel.CROSS_SCHOOL_NETWORK,
                                groupTag = doc.getString("schoolName").orEmpty().ifBlank { "Educators Forum" },
                                authorName = doc.getString("authorName").orEmpty().ifBlank { "Educator" },
                                authorRole = "School",
                                message = msg,
                                likesCount = (doc.getLong("likesCount") ?: 0L).toInt().coerceAtLeast(0),
                                isCrossSchool = true,
                                createdAtLabel = "Forum",
                                createdAtMs = (doc.getLong("createdAtMs") ?: 0L).coerceAtLeast(0L)
                            )
                        }
                }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
            val merged = (orgPosts + crossPosts).distinctBy { it.id }
            Result.success(merged)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun publishCommunityPost(
        orgId: String,
        schoolName: String,
        post: SuiteCommunityPost,
        nowMs: Long = System.currentTimeMillis()
    ): Result<String> {
        val uid = currentUid
        if (orgId.isBlank() || uid.isBlank()) {
            return Result.failure(IllegalStateException("Sign in to publish messages."))
        }
        val cleanMsg = post.message.trim().take(800)
        if (cleanMsg.isBlank()) return Result.failure(IllegalArgumentException("Empty message."))
        return try {
            val db = dbProvider()
            val orgCol = db.collection("organisations").document(orgId).collection("communityPosts")
            val docId = post.id.trim().takeIf { it.isNotBlank() && it.length >= 4 } ?: orgCol.document().id
            val normalizedRole = when (post.authorRole.trim()) {
                "Owner", "Admin", "Teacher", "Parent", "Driver", "Staff" -> post.authorRole.trim()
                else -> "Staff"
            }
            val orgPayload = hashMapOf<String, Any>(
                "channel" to post.channel.wireValue,
                "groupTag" to post.groupTag.trim().ifBlank { "General" }.take(60),
                "authorName" to post.authorName.trim().ifBlank { "Campus Member" }.take(80),
                "authorRole" to normalizedRole,
                "authorUid" to uid,
                "message" to cleanMsg,
                "likesCount" to 0L,
                "isCrossSchool" to post.isCrossSchool,
                "createdAtMs" to nowMs.coerceAtLeast(0L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            orgCol.document(docId).set(orgPayload).await()
            if (post.channel == SuiteCommunityChannel.CROSS_SCHOOL_NETWORK || post.isCrossSchool) {
                val crossPayload = hashMapOf<String, Any>(
                    "orgId" to orgId,
                    "schoolName" to schoolName.trim().ifBlank { "Partner Campus" }.take(120),
                    "authorUid" to uid,
                    "authorName" to post.authorName.trim().ifBlank { "Educator" }.take(80),
                    "message" to cleanMsg,
                    "likesCount" to 0L,
                    "createdAtMs" to nowMs.coerceAtLeast(0L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                db.collection("crossSchoolPosts").document(docId).set(crossPayload).await()
            }
            Result.success(docId)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun likeCommunityPost(orgId: String, postId: String, isCrossSchoolGlobal: Boolean): Result<Unit> {
        if (orgId.isBlank() || postId.isBlank() || currentUid.isBlank()) return Result.success(Unit)
        return try {
            val db = dbProvider()
            val updateMap = mapOf(
                "likesCount" to FieldValue.increment(1L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            runCatching {
                db.collection("organisations").document(orgId)
                    .collection("communityPosts").document(postId).update(updateMap).await()
            }
            if (isCrossSchoolGlobal) {
                runCatching {
                    db.collection("crossSchoolPosts").document(postId).update(updateMap).await()
                }
            }
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun deleteCommunityPost(
        orgId: String,
        postId: String,
        isCrossSchoolGlobal: Boolean
    ): Result<Unit> {
        val cleanId = postId.trim()
        if (cleanId.isBlank() || currentUid.isBlank()) return Result.success(Unit)
        return try {
            val db = dbProvider()
            if (isCrossSchoolGlobal) {
                db.collection("crossSchoolPosts").document(cleanId).delete().await()
            } else if (orgId.isNotBlank()) {
                db.collection("organisations").document(orgId)
                    .collection("communityPosts").document(cleanId)
                    .delete().await()
            }
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun fetchStudyResources(orgId: String): Result<List<SuiteStudyResource>> {
        if (orgId.isBlank()) return Result.success(emptyList())
        return try {
            val snap = dbProvider().collection("organisations").document(orgId)
                .collection("studyResources")
                .orderBy("createdAtMs", Query.Direction.DESCENDING)
                .limit(20)
                .get().await()
            val items = snap.documents.mapNotNull { doc ->
                val title = doc.getString("title")?.trim().orEmpty()
                val body = doc.getString("body")?.trim().orEmpty()
                if (title.isBlank() || body.isBlank()) return@mapNotNull null
                val rawOptions = (doc.get("quizOptions") as? List<*>)
                    ?.mapNotNull { (it as? String)?.trim()?.takeIf(String::isNotBlank) }
                    ?.take(6)
                    .orEmpty()
                SuiteStudyResource(
                    id = doc.id,
                    kind = SuiteStudyResourceKind.fromWire(doc.getString("kind")),
                    title = title,
                    subjectOrRoute = doc.getString("subjectOrRoute").orEmpty().ifBlank { "General" },
                    targetAudience = SuiteTargetAudience.fromWire(doc.getString("targetAudience")),
                    body = body,
                    quizOptions = rawOptions,
                    correctOptionIdx = (doc.getLong("correctOptionIdx") ?: -1L).toInt().coerceIn(-1, 5),
                    createdByName = doc.getString("createdByName").orEmpty().ifBlank { "Campus Team" },
                    createdAtMs = (doc.getLong("createdAtMs") ?: 0L).coerceAtLeast(0L)
                )
            }
            Result.success(items)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun publishStudyResource(
        orgId: String,
        resource: SuiteStudyResource,
        nowMs: Long = System.currentTimeMillis()
    ): Result<String> {
        val uid = currentUid
        if (orgId.isBlank() || uid.isBlank()) {
            return Result.failure(IllegalStateException("Sign in to publish study or route tools."))
        }
        return try {
            val col = dbProvider().collection("organisations").document(orgId).collection("studyResources")
            val docId = resource.id.trim().takeIf { it.isNotBlank() && it.length >= 4 } ?: col.document().id
            val payload = hashMapOf<String, Any>(
                "kind" to resource.kind.wireValue,
                "title" to resource.title.trim().take(120),
                "subjectOrRoute" to resource.subjectOrRoute.trim().ifBlank { "General" }.take(80),
                "targetAudience" to resource.targetAudience.wireValue,
                "body" to resource.body.trim().take(1000),
                "quizOptions" to resource.quizOptions.map { it.trim().take(80) }.take(6),
                "correctOptionIdx" to resource.correctOptionIdx.coerceIn(-1, 5).toLong(),
                "createdByUid" to uid,
                "createdByName" to resource.createdByName.trim().ifBlank { "Faculty" }.take(120),
                "createdAtMs" to nowMs.coerceAtLeast(0L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            col.document(docId).set(payload).await()
            Result.success(docId)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun deleteStudyResource(orgId: String, resourceId: String): Result<Unit> {
        val cleanId = resourceId.trim()
        if (orgId.isBlank() || cleanId.isBlank() || currentUid.isBlank()) return Result.success(Unit)
        return try {
            dbProvider().collection("organisations").document(orgId)
                .collection("studyResources").document(cleanId)
                .delete().await()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun fetchVideoRooms(orgId: String): Result<List<SuiteVideoRoomRecord>> {
        if (orgId.isBlank()) return Result.success(emptyList())
        return try {
            val snap = dbProvider().collection("organisations").document(orgId)
                .collection("videoRooms")
                .orderBy("createdAtMs", Query.Direction.DESCENDING)
                .limit(10)
                .get().await()
            val list = snap.documents.mapNotNull { doc ->
                val topic = doc.getString("topic")?.trim().orEmpty()
                val joinUrl = doc.getString("joinUrl")?.trim().orEmpty()
                if (topic.isBlank() || joinUrl.isBlank()) return@mapNotNull null
                SuiteVideoRoomRecord(
                    id = doc.id,
                    topic = topic,
                    roomCode = doc.getString("roomCode").orEmpty(),
                    joinUrl = joinUrl,
                    targetRole = doc.getString("targetRole").orEmpty().ifBlank { "ALL" },
                    createdByName = doc.getString("createdByName").orEmpty().ifBlank { "Host" },
                    active = doc.getBoolean("active") ?: true,
                    createdAtMs = (doc.getLong("createdAtMs") ?: 0L).coerceAtLeast(0L)
                )
            }
            Result.success(list)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun createAndPublishVideoRoom(
        orgId: String,
        orgCode: String,
        topic: String,
        targetRole: String,
        actorName: String,
        nowMs: Long = System.currentTimeMillis()
    ): Result<SuiteVideoRoomRecord> {
        val uid = currentUid
        val (roomCode, joinUrl) = VideoCallRoomPlanner.buildMeetRoomUrl(orgCode, topic)
        val cleanTopic = topic.trim().ifBlank { "Live Class / PTM" }.take(100)
        if (orgId.isBlank() || uid.isBlank()) {
            return Result.success(
                SuiteVideoRoomRecord(
                    id = roomCode,
                    topic = cleanTopic,
                    roomCode = roomCode,
                    joinUrl = joinUrl,
                    targetRole = targetRole,
                    createdByName = actorName,
                    active = true,
                    createdAtMs = nowMs
                )
            )
        }
        return try {
            val col = dbProvider().collection("organisations").document(orgId).collection("videoRooms")
            val docId = col.document().id
            val normalizedRole = when (targetRole.uppercase()) {
                "ALL", "PARENT", "TRANSPORT", "TEACHER" -> targetRole.uppercase()
                else -> "ALL"
            }
            val payload = hashMapOf<String, Any>(
                "topic" to cleanTopic,
                "roomCode" to roomCode.take(40),
                "joinUrl" to joinUrl,
                "targetRole" to normalizedRole,
                "createdByUid" to uid,
                "createdByName" to actorName.trim().ifBlank { "Principal Desk" }.take(120),
                "active" to true,
                "createdAtMs" to nowMs.coerceAtLeast(0L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            col.document(docId).set(payload).await()
            Result.success(
                SuiteVideoRoomRecord(
                    id = docId,
                    topic = cleanTopic,
                    roomCode = roomCode,
                    joinUrl = joinUrl,
                    targetRole = normalizedRole,
                    createdByName = actorName,
                    active = true,
                    createdAtMs = nowMs
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun deactivateVideoRoom(orgId: String, roomId: String): Result<Unit> {
        val cleanId = roomId.trim()
        if (orgId.isBlank() || cleanId.isBlank() || currentUid.isBlank()) return Result.success(Unit)
        return try {
            dbProvider().collection("organisations").document(orgId)
                .collection("videoRooms").document(cleanId)
                .update(
                    mapOf(
                        "active" to false,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun syncSchoolInstitutionEnvironment(
        orgId: String,
        schoolDocId: String,
        environmentWire: String
    ): Result<Unit> {
        val env = when (environmentWire.trim().lowercase()) {
            "academy", "academic", "coaching" -> "coaching"
            "school" -> "school"
            else -> ""
        }
        if (orgId.isBlank() || schoolDocId.isBlank() || (env != "school" && env != "coaching") || currentUid.isBlank()) {
            return Result.success(Unit)
        }
        return try {
            dbProvider().collection("organisations").document(orgId)
                .collection("schools").document(schoolDocId)
                .update(
                    mapOf(
                        "institutionEnvironment" to env,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun verifyOnlineFeeGatewayIntent(
        orgId: String,
        studentId: String,
        referenceId: String,
        amountPaise: Long,
        upiUri: String
    ): Result<String> {
        if (orgId.isBlank() || currentUid.isBlank()) {
            return Result.failure(IllegalStateException("Sign in to verify gateway payment."))
        }
        val cleanStudentId = studentId.trim()
        val cleanRef = referenceId.trim()
        val cleanUri = upiUri.trim()
        if (cleanStudentId.isEmpty() || cleanRef.isEmpty() || amountPaise <= 0L || !cleanUri.startsWith("upi://pay?")) {
            return Result.failure(IllegalArgumentException("Invalid gateway payment parameters."))
        }
        return try {
            val payload = hashMapOf<String, Any>(
                "orgId" to orgId.trim(),
                "studentId" to cleanStudentId,
                "referenceId" to cleanRef,
                "amountPaise" to amountPaise,
                "upiUri" to cleanUri.take(320)
            )
            val result = FirebaseFunctions.getInstance(BillingConstants.FUNCTIONS_REGION)
                .getHttpsCallable("verifyOnlineFeeGatewayIntent")
                .call(payload).await()
            val map = result.data as? Map<*, *>
            val status = (map?.get("status") as? String).orEmpty().ifBlank { "RECORDED" }
            val ref = (map?.get("referenceId") as? String).orEmpty().ifBlank { cleanRef }
            Result.success("$status:$ref")
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }
}
