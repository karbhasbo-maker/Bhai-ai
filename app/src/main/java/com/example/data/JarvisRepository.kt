package com.example.data

import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class JarvisRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(expectedUserId: String? = null): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to access Jarvis Bhai data.")
        if (expectedUserId != null) {
            check(uid == expectedUserId) { "Signed-in account changed; aborting cross-user operation." }
        }
        return uid
    }

    private fun userRoot(uid: String) = db.collection("users").document(uid)

    fun observePreferences(userId: String): Flow<UserPreferences> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/preferences/main"
        emitAll(
            userRoot(uid).collection("preferences").document("main")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        UserPreferences::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: UserPreferences(userId = uid)
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun savePreferences(userId: String, prefs: UserPreferences): Result<Unit> {
        val path = "users/$userId/preferences/main"
        return try {
            val uid = requireUserId(userId)
            val docRef = userRoot(uid).collection("preferences").document("main")
            val existingSnap = docRef.get().await()
            val safeHonorific = prefs.honorific.trim().ifBlank { "Boss" }.take(30)
            val safeRate = prefs.speechRate.coerceIn(0.5, 2.0)
            val safePitch = prefs.speechPitch.coerceIn(0.5, 2.0)
            val safeLang = AssistantLanguage.safeParse(prefs.language).name

            if (existingSnap.exists()) {
                docRef.update(
                    mapOf(
                        "language" to safeLang,
                        "voiceEnabled" to prefs.voiceEnabled,
                        "speechRate" to safeRate,
                        "speechPitch" to safePitch,
                        "honorific" to safeHonorific,
                        "directCallEnabled" to prefs.directCallEnabled,
                        "hapticsEnabled" to prefs.hapticsEnabled,
                        "conciseVoiceMode" to prefs.conciseVoiceMode,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "language" to safeLang,
                        "voiceEnabled" to prefs.voiceEnabled,
                        "speechRate" to safeRate,
                        "speechPitch" to safePitch,
                        "honorific" to safeHonorific,
                        "directCallEnabled" to prefs.directCallEnabled,
                        "hapticsEnabled" to prefs.hapticsEnabled,
                        "conciseVoiceMode" to prefs.conciseVoiceMode,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeSessions(userId: String): Flow<List<ChatSession>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/sessions"
        emitAll(
            userRoot(uid).collection("sessions")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ChatSession::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createSession(
        userId: String,
        title: String,
        language: AssistantLanguage
    ): Result<String> {
        val path = "users/$userId/sessions"
        return try {
            val uid = requireUserId(userId)
            val docRef = userRoot(uid).collection("sessions").document()
            val safeTitle = title.trim().ifBlank { "New Conversation" }.take(120)
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "title" to safeTitle,
                    "language" to language.name,
                    "previewText" to "",
                    "messageCount" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateSessionSummary(
        userId: String,
        sessionId: String,
        title: String? = null,
        language: AssistantLanguage,
        previewText: String,
        incrementBy: Long = 1L
    ): Result<Unit> {
        val path = "users/$userId/sessions/$sessionId"
        return try {
            val uid = requireUserId(userId)
            require(sessionId.isNotBlank()) { "Session ID cannot be blank" }
            val updates = mutableMapOf<String, Any>(
                "language" to language.name,
                "previewText" to previewText.trim().take(300),
                "messageCount" to FieldValue.increment(incrementBy),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!title.isNullOrBlank()) {
                updates["title"] = title.trim().take(120)
            }
            userRoot(uid).collection("sessions").document(sessionId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSession(userId: String, sessionId: String): Result<Unit> {
        val path = "users/$userId/sessions/$sessionId"
        return try {
            val uid = requireUserId(userId)
            require(sessionId.isNotBlank()) { "Session ID cannot be blank" }
            // Delete associated messages first
            val messagesSnap = userRoot(uid).collection("messages")
                .whereEqualTo("sessionId", sessionId)
                .get()
                .await()
            val batch = db.batch()
            for (doc in messagesSnap.documents) {
                batch.delete(doc.reference)
            }
            batch.delete(userRoot(uid).collection("sessions").document(sessionId))
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeMessages(userId: String, sessionId: String): Flow<List<ChatMessage>> = flow {
        val uid = requireUserId(userId)
        if (sessionId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$uid/messages"
        emitAll(
            userRoot(uid).collection("messages")
                .whereEqualTo("sessionId", sessionId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ChatMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun addMessage(
        userId: String,
        sessionId: String,
        role: MessageRole,
        content: String,
        language: AssistantLanguage,
        actionSummary: String? = null,
        actionStatus: ActionStatus = ActionStatus.NONE
    ): Result<String> {
        val path = "users/$userId/messages"
        return try {
            val uid = requireUserId(userId)
            require(sessionId.isNotBlank()) { "Session ID cannot be blank" }
            val safeContent = content.trim().take(12000)
            require(safeContent.isNotEmpty()) { "Message content cannot be blank" }
            val docRef = userRoot(uid).collection("messages").document()
            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "sessionId" to sessionId,
                "role" to role.name,
                "content" to safeContent,
                "language" to language.name,
                "actionSummary" to actionSummary?.trim()?.take(400)?.takeIf { it.isNotEmpty() },
                "actionStatus" to actionStatus.name,
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observeReminders(userId: String): Flow<List<ReminderItem>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/reminders"
        emitAll(
            userRoot(uid).collection("reminders")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ReminderItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareBy<ReminderItem> { it.completed }
                            .thenByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                    )
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun addReminder(
        userId: String,
        title: String,
        notes: String?,
        dueAtMillis: Long,
        dueLabel: String,
        systemAlarmSet: Boolean,
        language: AssistantLanguage
    ): Result<String> {
        val path = "users/$userId/reminders"
        return try {
            val uid = requireUserId(userId)
            val safeTitle = title.trim().take(200)
            require(safeTitle.isNotEmpty()) { "Reminder title cannot be empty" }
            val docRef = userRoot(uid).collection("reminders").document()
            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "title" to safeTitle,
                "notes" to notes?.trim()?.take(500)?.takeIf { it.isNotEmpty() },
                "dueAtMillis" to dueAtMillis.coerceAtLeast(0L),
                "dueLabel" to dueLabel.trim().take(80),
                "completed" to false,
                "systemAlarmSet" to systemAlarmSet,
                "language" to language.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleReminderCompleted(
        userId: String,
        reminderId: String,
        completed: Boolean
    ): Result<Unit> {
        val path = "users/$userId/reminders/$reminderId"
        return try {
            val uid = requireUserId(userId)
            require(reminderId.isNotBlank()) { "Reminder ID cannot be blank" }
            userRoot(uid).collection("reminders").document(reminderId).update(
                mapOf(
                    "completed" to completed,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markReminderAlarmSet(
        userId: String,
        reminderId: String,
        alarmSet: Boolean
    ): Result<Unit> {
        val path = "users/$userId/reminders/$reminderId"
        return try {
            val uid = requireUserId(userId)
            require(reminderId.isNotBlank()) { "Reminder ID cannot be blank" }
            userRoot(uid).collection("reminders").document(reminderId).update(
                mapOf(
                    "systemAlarmSet" to alarmSet,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteReminder(userId: String, reminderId: String): Result<Unit> {
        val path = "users/$userId/reminders/$reminderId"
        return try {
            val uid = requireUserId(userId)
            require(reminderId.isNotBlank()) { "Reminder ID cannot be blank" }
            userRoot(uid).collection("reminders").document(reminderId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeToolLogs(userId: String): Flow<List<ToolActionLog>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/tool_logs"
        emitAll(
            userRoot(uid).collection("tool_logs")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ToolActionLog::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                        .take(100)
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun addToolLog(
        userId: String,
        toolName: String,
        summary: String,
        status: ActionStatus,
        details: String? = null
    ): Result<Unit> {
        val path = "users/$userId/tool_logs"
        return try {
            val uid = requireUserId(userId)
            val safeStatus = if (status == ActionStatus.NONE) ActionStatus.FAILED else status
            val docRef = userRoot(uid).collection("tool_logs").document()
            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "toolName" to toolName.trim().ifBlank { "action" }.take(60),
                "summary" to summary.trim().ifBlank { "Action processed" }.take(300),
                "status" to safeStatus.name,
                "details" to details?.trim()?.take(500)?.takeIf { it.isNotEmpty() },
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteToolLog(userId: String, logId: String): Result<Unit> {
        val path = "users/$userId/tool_logs/$logId"
        return try {
            val uid = requireUserId(userId)
            require(logId.isNotBlank()) { "Log ID cannot be blank" }
            userRoot(uid).collection("tool_logs").document(logId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
