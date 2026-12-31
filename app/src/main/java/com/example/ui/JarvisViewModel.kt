package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ActionStatus
import com.example.data.AssistantLanguage
import com.example.data.ChatMessage
import com.example.data.ChatSession
import com.example.data.JarvisAiService
import com.example.data.JarvisRepository
import com.example.data.MessageRole
import com.example.data.ReminderItem
import com.example.data.ToolActionLog
import com.example.data.ToolCommand
import com.example.data.ToolExecutionResult
import com.example.data.UiState
import com.example.data.UserPreferences
import com.example.tools.JarvisToolExecutor
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

private const val TAG = "JarvisViewModel"
private const val STOP_TIMEOUT_MS = 5000L

@OptIn(ExperimentalCoroutinesApi::class)
class JarvisViewModel(
    private val repository: JarvisRepository,
    private val aiService: JarvisAiService,
    private val currentUserId: String
) : ViewModel() {

    private val _activeSessionId = MutableStateFlow("")
    val activeSessionId: StateFlow<String> = _activeSessionId.asStateFlow()

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private val _streamingText = MutableStateFlow("")
    val streamingText: StateFlow<String> = _streamingText.asStateFlow()

    private val _aiError = MutableStateFlow<String?>(null)
    val aiError: StateFlow<String?> = _aiError.asStateFlow()

    private val _pendingToolResult = MutableStateFlow<ToolExecutionResult?>(null)
    val pendingToolResult: StateFlow<ToolExecutionResult?> = _pendingToolResult.asStateFlow()

    private val _toastBanner = MutableStateFlow<String?>(null)
    val toastBanner: StateFlow<String?> = _toastBanner.asStateFlow()

    val preferencesState: StateFlow<UiState<UserPreferences>> = repository.observePreferences(currentUserId)
        .map<UserPreferences, UiState<UserPreferences>> { UiState.Success(it) }
        .catch { error ->
            val fsError = unwrapFirestoreException(error)
            if (fsError == null && error is CancellationException) throw error
            Log.w(TAG, "Failed to observe preferences", fsError ?: error)
            emit(UiState.Error((fsError ?: error).localizedMessage ?: "Failed to load preferences."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    val currentPreferences: UserPreferences
        get() = (preferencesState.value as? UiState.Success)?.data
            ?: UserPreferences(userId = currentUserId)

    val sessionsState: StateFlow<UiState<List<ChatSession>>> = repository.observeSessions(currentUserId)
        .map<List<ChatSession>, UiState<List<ChatSession>>> { sessions ->
            // Automatically select most recent session on first load if none active
            if (_activeSessionId.value.isBlank() && sessions.isNotEmpty()) {
                _activeSessionId.value = sessions.first().id
            }
            UiState.Success(sessions)
        }
        .catch { error ->
            val fsError = unwrapFirestoreException(error)
            if (fsError == null && error is CancellationException) throw error
            Log.w(TAG, "Failed to observe sessions", fsError ?: error)
            emit(UiState.Error((fsError ?: error).localizedMessage ?: "Failed to load conversation history."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    val messagesState: StateFlow<UiState<List<ChatMessage>>> = _activeSessionId
        .flatMapLatest { sessionId ->
            if (sessionId.isBlank()) {
                flowOf<UiState<List<ChatMessage>>>(UiState.Success(emptyList()))
            } else {
                repository.observeMessages(currentUserId, sessionId)
                    .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
                    .catch { error ->
                        val fsError = unwrapFirestoreException(error)
                        if (fsError == null && error is CancellationException) throw error
                        Log.w(TAG, "Failed to observe messages", fsError ?: error)
                        emit(UiState.Error((fsError ?: error).localizedMessage ?: "Failed to load messages."))
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Success(emptyList())
        )

    val remindersState: StateFlow<UiState<List<ReminderItem>>> = repository.observeReminders(currentUserId)
        .map<List<ReminderItem>, UiState<List<ReminderItem>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = unwrapFirestoreException(error)
            if (fsError == null && error is CancellationException) throw error
            Log.w(TAG, "Failed to observe reminders", fsError ?: error)
            emit(UiState.Error((fsError ?: error).localizedMessage ?: "Failed to load reminders."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    val toolLogsState: StateFlow<UiState<List<ToolActionLog>>> = repository.observeToolLogs(currentUserId)
        .map<List<ToolActionLog>, UiState<List<ToolActionLog>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = unwrapFirestoreException(error)
            if (fsError == null && error is CancellationException) throw error
            Log.w(TAG, "Failed to observe tool logs", fsError ?: error)
            emit(UiState.Error((fsError ?: error).localizedMessage ?: "Failed to load tool activity logs."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    private fun unwrapFirestoreException(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    fun startNewSession() {
        _activeSessionId.value = ""
        _streamingText.value = ""
        _aiError.value = null
        _pendingToolResult.value = null
    }

    fun selectSession(sessionId: String) {
        _activeSessionId.value = sessionId
        _streamingText.value = ""
        _aiError.value = null
        _pendingToolResult.value = null
    }

    fun clearAiError() {
        _aiError.value = null
    }

    fun clearToastBanner() {
        _toastBanner.value = null
    }

    fun dismissPendingTool() {
        val pending = _pendingToolResult.value ?: return
        _pendingToolResult.value = null
        viewModelScope.launch {
            repository.addToolLog(
                userId = currentUserId,
                toolName = pending.toolName,
                summary = "Cancelled: ${pending.summary}",
                status = ActionStatus.CANCELLED
            )
        }
    }

    fun sendUserMessage(
        rawText: String,
        toolExecutor: JarvisToolExecutor,
        onSpeakReply: (String, AssistantLanguage) -> Unit
    ) {
        val prompt = rawText.trim()
        if (prompt.isEmpty() || _isGenerating.value) return

        val prefs = currentPreferences
        val language = prefs.parsedLanguage()
        val priorMessages = (messagesState.value as? UiState.Success)?.data.orEmpty()

        viewModelScope.launch {
            _isGenerating.value = true
            _aiError.value = null
            _streamingText.value = ""
            _pendingToolResult.value = null

            try {
                // 1. Ensure session exists in Firestore
                var sessionId = _activeSessionId.value
                val isFirstMessage = sessionId.isBlank()
                if (isFirstMessage) {
                    val title = prompt.take(44).ifBlank { "New Conversation" }
                    val createRes = repository.createSession(currentUserId, title, language)
                    sessionId = createRes.getOrElse { err ->
                        _aiError.value = err.localizedMessage ?: "Could not create conversation."
                        return@launch
                    }
                    _activeSessionId.value = sessionId
                }

                // 2. Persist user message
                val userMsgRes = repository.addMessage(
                    userId = currentUserId,
                    sessionId = sessionId,
                    role = MessageRole.USER,
                    content = prompt,
                    language = language
                )
                if (userMsgRes.isFailure) {
                    _aiError.value = userMsgRes.exceptionOrNull()?.localizedMessage
                        ?: "Could not save message."
                    return@launch
                }
                repository.updateSessionSummary(
                    userId = currentUserId,
                    sessionId = sessionId,
                    title = if (isFirstMessage || priorMessages.isEmpty()) prompt.take(44) else null,
                    language = language,
                    previewText = prompt,
                    incrementBy = 1L
                )

                // 3. Stream Gemini reply via Firebase AI Logic with automatic failover
                val rawReply = aiService.streamReply(
                    historyMessages = priorMessages,
                    userPrompt = prompt,
                    language = language,
                    honorific = prefs.honorific.ifBlank { "Boss" },
                    conciseVoiceMode = prefs.conciseVoiceMode,
                    onPartialText = { partial ->
                        _streamingText.value = partial
                    }
                )

                val parsed = aiService.parseAiOutput(rawReply)
                var finalActionSummary: String? = null
                var finalActionStatus = ActionStatus.NONE
                var replyText = parsed.spokenText

                // 4. Execute any requested modular Android tool truthfully
                val cmd = parsed.toolCommand
                if (cmd != null) {
                    val execResult = executeToolInternal(cmd, toolExecutor, prefs, language)
                    finalActionSummary = execResult.summary
                    finalActionStatus = execResult.status

                    if (execResult.status == ActionStatus.PENDING_PERMISSION) {
                        _pendingToolResult.value = execResult
                    } else if (cmd.tool == "device_status" && execResult.status == ActionStatus.COMPLETED) {
                        // Append real device telemetry directly into the verified assistant message
                        replyText = "$replyText\n${execResult.summary}"
                    }

                    repository.addToolLog(
                        userId = currentUserId,
                        toolName = execResult.toolName,
                        summary = execResult.summary,
                        status = execResult.status,
                        details = execResult.details
                    )
                }

                // 5. Persist verified assistant message
                _streamingText.value = ""
                if (replyText.isNotBlank()) {
                    repository.addMessage(
                        userId = currentUserId,
                        sessionId = sessionId,
                        role = MessageRole.ASSISTANT,
                        content = replyText,
                        language = language,
                        actionSummary = finalActionSummary,
                        actionStatus = finalActionStatus
                    )
                    repository.updateSessionSummary(
                        userId = currentUserId,
                        sessionId = sessionId,
                        language = language,
                        previewText = replyText,
                        incrementBy = 1L
                    )
                    if (prefs.voiceEnabled) {
                        onSpeakReply(replyText, language)
                    }
                } else {
                    _aiError.value = "Jarvis received an empty response. Please try again."
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI generation timed out", e)
                _streamingText.value = ""
                _aiError.value = "Response timed out after fallback attempt. Please try again, Boss."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI generation failed", e)
                _streamingText.value = ""
                _aiError.value = e.localizedMessage ?: "Failed to reach Gemini AI via Firebase AI Logic."
            } finally {
                _isGenerating.value = false
            }
        }
    }

    private suspend fun executeToolInternal(
        command: ToolCommand,
        toolExecutor: JarvisToolExecutor,
        prefs: UserPreferences,
        language: AssistantLanguage
    ): ToolExecutionResult {
        if (command.tool.lowercase() in listOf("create_reminder", "reminder", "remind")) {
            val dueInfo = buildDueLabel(command.hour, command.minute)
            var systemAlarmSet = false
            if (command.hour in 0..23 && command.minute in 0..59) {
                val alarmRes = toolExecutor.execute(
                    command.copy(tool = "set_alarm"),
                    directCallEnabled = prefs.directCallEnabled
                )
                systemAlarmSet = alarmRes.status == ActionStatus.COMPLETED
            }
            val saveRes = repository.addReminder(
                userId = currentUserId,
                title = command.label.ifBlank { "Reminder from Jarvis" },
                notes = command.notes.ifBlank { null },
                dueAtMillis = dueInfo.first,
                dueLabel = dueInfo.second,
                systemAlarmSet = systemAlarmSet,
                language = language
            )
            return if (saveRes.isSuccess) {
                val alarmNote = if (systemAlarmSet) " • Clock alarm dispatched" else ""
                ToolExecutionResult(
                    toolName = "create_reminder",
                    status = ActionStatus.COMPLETED,
                    summary = "Saved reminder: ${command.label}${if (dueInfo.second.isNotBlank()) " (${dueInfo.second})" else ""}$alarmNote",
                    details = command.notes.ifBlank { null }
                )
            } else {
                ToolExecutionResult(
                    toolName = "create_reminder",
                    status = ActionStatus.FAILED,
                    summary = "Could not save reminder: ${saveRes.exceptionOrNull()?.localizedMessage ?: "error"}"
                )
            }
        }

        return toolExecutor.execute(
            command = command,
            directCallEnabled = prefs.directCallEnabled
        )
    }

    fun executePendingTool(
        toolExecutor: JarvisToolExecutor,
        forceDialer: Boolean
    ) {
        val pending = _pendingToolResult.value?.pendingCommand ?: return
        _pendingToolResult.value = null
        viewModelScope.launch {
            val res = toolExecutor.execute(
                command = pending,
                directCallEnabled = currentPreferences.directCallEnabled,
                forceDialer = forceDialer
            )
            repository.addToolLog(
                userId = currentUserId,
                toolName = res.toolName,
                summary = res.summary,
                status = res.status,
                details = res.details
            )
            _toastBanner.value = res.summary
        }
    }

    fun runQuickTelemetryCheck(toolExecutor: JarvisToolExecutor) {
        val res = toolExecutor.handleDeviceStatus()
        _toastBanner.value = res.summary
        viewModelScope.launch {
            repository.addToolLog(
                userId = currentUserId,
                toolName = res.toolName,
                summary = res.summary,
                status = res.status,
                details = res.details
            )
        }
    }

    fun deleteSession(sessionId: String) {
        viewModelScope.launch {
            val res = repository.deleteSession(currentUserId, sessionId)
            if (res.isSuccess) {
                if (_activeSessionId.value == sessionId) {
                    _activeSessionId.value = ""
                }
                _toastBanner.value = "Conversation deleted."
            } else {
                _toastBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Could not delete conversation."
            }
        }
    }

    fun addManualReminder(
        title: String,
        notes: String,
        hour: Int,
        minute: Int,
        dispatchAlarm: Boolean,
        toolExecutor: JarvisToolExecutor
    ) {
        if (title.isBlank()) return
        val lang = currentPreferences.parsedLanguage()
        val dueInfo = buildDueLabel(hour, minute)
        viewModelScope.launch {
            var alarmSet = false
            if (dispatchAlarm && hour in 0..23 && minute in 0..59) {
                val alarmRes = toolExecutor.execute(
                    ToolCommand(
                        tool = "set_alarm",
                        label = title.trim(),
                        hour = hour,
                        minute = minute
                    ),
                    directCallEnabled = currentPreferences.directCallEnabled
                )
                alarmSet = alarmRes.status == ActionStatus.COMPLETED
                repository.addToolLog(
                    userId = currentUserId,
                    toolName = alarmRes.toolName,
                    summary = alarmRes.summary,
                    status = alarmRes.status,
                    details = alarmRes.details
                )
            }
            val res = repository.addReminder(
                userId = currentUserId,
                title = title.trim(),
                notes = notes.trim().ifBlank { null },
                dueAtMillis = dueInfo.first,
                dueLabel = dueInfo.second,
                systemAlarmSet = alarmSet,
                language = lang
            )
            _toastBanner.value = if (res.isSuccess) {
                if (alarmSet) "Reminder saved & Clock alarm dispatched." else "Reminder saved to your cloud hub."
            } else {
                res.exceptionOrNull()?.localizedMessage ?: "Failed to save reminder."
            }
        }
    }

    fun toggleReminder(reminder: ReminderItem) {
        viewModelScope.launch {
            val res = repository.toggleReminderCompleted(
                userId = currentUserId,
                reminderId = reminder.id,
                completed = !reminder.completed
            )
            if (res.isFailure) {
                _toastBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to update reminder."
            }
        }
    }

    fun deleteReminder(reminderId: String) {
        viewModelScope.launch {
            val res = repository.deleteReminder(currentUserId, reminderId)
            if (res.isFailure) {
                _toastBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to delete reminder."
            }
        }
    }

    fun dispatchAlarmForReminder(reminder: ReminderItem, toolExecutor: JarvisToolExecutor) {
        val cal = Calendar.getInstance()
        val (hour, minute) = if (reminder.dueAtMillis > 0L) {
            cal.timeInMillis = reminder.dueAtMillis
            cal.get(Calendar.HOUR_OF_DAY) to cal.get(Calendar.MINUTE)
        } else {
            cal.add(Calendar.MINUTE, 10)
            cal.get(Calendar.HOUR_OF_DAY) to cal.get(Calendar.MINUTE)
        }
        viewModelScope.launch {
            val res = toolExecutor.execute(
                ToolCommand(tool = "set_alarm", label = reminder.title, hour = hour, minute = minute),
                directCallEnabled = currentPreferences.directCallEnabled
            )
            if (res.status == ActionStatus.COMPLETED) {
                repository.markReminderAlarmSet(currentUserId, reminder.id, true)
            }
            repository.addToolLog(
                userId = currentUserId,
                toolName = res.toolName,
                summary = res.summary,
                status = res.status,
                details = res.details
            )
            _toastBanner.value = res.summary
        }
    }

    fun deleteToolLog(logId: String) {
        viewModelScope.launch {
            repository.deleteToolLog(currentUserId, logId)
        }
    }

    fun updatePreferences(transform: (UserPreferences) -> UserPreferences) {
        val updated = transform(currentPreferences).copy(userId = currentUserId)
        viewModelScope.launch {
            val res = repository.savePreferences(currentUserId, updated)
            if (res.isFailure) {
                _toastBanner.value = res.exceptionOrNull()?.localizedMessage
                    ?: "Could not sync preferences."
            }
        }
    }

    private fun buildDueLabel(hour: Int, minute: Int): Pair<Long, String> {
        if (hour !in 0..23 || minute !in 0..59) return 0L to "Anytime"
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis < System.currentTimeMillis()) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        val amPm = if (hour >= 12) "PM" else "AM"
        val h12 = when (val h = hour % 12) {
            0 -> 12
            else -> h
        }
        val isTomorrow = cal.get(Calendar.DAY_OF_YEAR) != Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
        val dayPrefix = if (isTomorrow) "Tomorrow" else "Today"
        return cal.timeInMillis to String.format(Locale.US, "%s, %d:%02d %s", dayPrefix, h12, minute, amPm)
    }
}
