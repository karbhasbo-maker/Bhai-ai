package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AssistantLanguage(
    val shortBadge: String,
    val displayName: String,
    val nativeName: String,
    val bcp47Tag: String,
    val instructionLabel: String
) {
    ENGLISH("EN", "English", "English", "en-IN", "English"),
    HINDI("हिं", "Hindi", "हिंदी", "hi-IN", "Hindi (Devanagari script, natural conversational Hinglish/Hindi)"),
    ASSAMESE("অস", "Assamese", "অসমীয়া", "as-IN", "Assamese (Assamese script, natural respectful tone)"),
    AUTO("AUTO", "Auto", "Auto-detect", "en-IN", "Match the exact language the user writes or speaks (English, Hindi, or Assamese)");

    companion object {
        fun safeParse(raw: String?): AssistantLanguage =
            entries.firstOrNull { it.name == raw } ?: ENGLISH
    }
}

enum class MessageRole {
    USER,
    ASSISTANT;

    companion object {
        fun safeParse(raw: String?): MessageRole =
            entries.firstOrNull { it.name == raw } ?: USER
    }
}

enum class ActionStatus(val label: String) {
    NONE(""),
    COMPLETED("COMPLETED"),
    PENDING_PERMISSION("PERMISSION NEEDED"),
    CANCELLED("CANCELLED"),
    FAILED("FAILED");

    companion object {
        fun safeParse(raw: String?): ActionStatus =
            entries.firstOrNull { it.name == raw } ?: NONE
    }
}

enum class OrbMode {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    ERROR
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserPreferences(
    @DocumentId val id: String = "main",
    val userId: String = "",
    val language: String = AssistantLanguage.ENGLISH.name,
    val voiceEnabled: Boolean = true,
    val speechRate: Double = 1.0,
    val speechPitch: Double = 1.0,
    val honorific: String = "Boss",
    val directCallEnabled: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val conciseVoiceMode: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedLanguage(): AssistantLanguage = AssistantLanguage.safeParse(language)
}

@Keep
@IgnoreExtraProperties
data class ChatSession(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "New Conversation",
    val language: String = AssistantLanguage.ENGLISH.name,
    val previewText: String = "",
    val messageCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedLanguage(): AssistantLanguage = AssistantLanguage.safeParse(language)
}

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sessionId: String = "",
    val role: String = MessageRole.USER.name,
    val content: String = "",
    val language: String = AssistantLanguage.ENGLISH.name,
    val actionSummary: String? = null,
    val actionStatus: String = ActionStatus.NONE.name,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun parsedRole(): MessageRole = MessageRole.safeParse(role)
    fun parsedLanguage(): AssistantLanguage = AssistantLanguage.safeParse(language)
    fun parsedActionStatus(): ActionStatus = ActionStatus.safeParse(actionStatus)
}

@Keep
@IgnoreExtraProperties
data class ReminderItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val notes: String? = null,
    val dueAtMillis: Long = 0L,
    val dueLabel: String = "",
    val completed: Boolean = false,
    val systemAlarmSet: Boolean = false,
    val language: String = AssistantLanguage.ENGLISH.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedLanguage(): AssistantLanguage = AssistantLanguage.safeParse(language)
}

@Keep
@IgnoreExtraProperties
data class ToolActionLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val toolName: String = "",
    val summary: String = "",
    val status: String = ActionStatus.COMPLETED.name,
    val details: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun parsedStatus(): ActionStatus = ActionStatus.safeParse(status)
}

data class ToolCommand(
    val tool: String,
    val label: String,
    val target: String = "",
    val notes: String = "",
    val hour: Int = -1,
    val minute: Int = -1,
    val durationSeconds: Int = 0
)

data class ToolExecutionResult(
    val toolName: String,
    val status: ActionStatus,
    val summary: String,
    val details: String? = null,
    val requiredPermission: String? = null,
    val pendingCommand: ToolCommand? = null
)
