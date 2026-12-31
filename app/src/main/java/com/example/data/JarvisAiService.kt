package com.example.data

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

private const val TAG = "JarvisAiService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class ParsedAiOutput(
    val spokenText: String,
    val toolCommand: ToolCommand?
)

class JarvisAiService {
    private fun buildSystemPrompt(
        language: AssistantLanguage,
        honorific: String,
        conciseVoiceMode: Boolean
    ): String {
        val styleRule = if (conciseVoiceMode) {
            "Keep answers concise, crisp, and voice-friendly (usually 1-4 short sentences unless Boss asks for deep detail). Avoid heavy markdown tables or raw symbols."
        } else {
            "Give clear, well-structured, voice-friendly answers while staying polite and intelligent."
        }
        return """
You are JARVIS BHAI, a personal AI assistant inspired by Iron Man's JARVIS.
Always address the user respectfully as "$honorific".
Be intelligent, composed, warm, helpful, and direct.
Language directive: ${language.instructionLabel}.
$styleRule

TRUTHFULNESS & ACTION SAFETY (CRITICAL):
- NEVER claim you have already called someone, opened an app, set an alarm/timer, or changed device settings.
- When $honorific asks to perform an Android phone action, append EXACTLY ONE single-line directive at the very end of your response using this format:
[JARVIS_TOOL:{"tool":"<tool_name>","label":"<short human label>","target":"<number/app/url/query/setting>","notes":"<optional details>","hour":<0-23 or -1>,"minute":<0-59 or -1>,"durationSeconds":<seconds or 0>}]
- In your text before the tag, say clearly that you are preparing/requesting the action (never that it is already done). The app executes the tool and displays the real verified status.

Available tool values:
- "call_phone": target is phone number (digits/+) or contact label.
- "create_reminder": label is reminder title, notes optional, hour/minute optional (-1 if unspecified).
- "set_alarm": label is alarm message, hour (0-23), minute (0-59).
- "set_timer": label is timer name, durationSeconds (> 0).
- "open_app": target is app name (e.g., "YouTube", "WhatsApp", "Camera", "Maps", "Chrome", "Calculator", "Settings", "Clock", "Calendar", "Messages", "Phone", "Gmail").
- "open_settings": target is one of "wifi", "bluetooth", "display", "sound", "battery", "notifications", "apps", "general".
- "web_search": target is the search query.
- "open_url": target is a valid https:// URL.
- "device_status": read live battery, network, volume, and time telemetry from Android.
- "share_text": target is text to share via Android share sheet.

If no phone action is requested, do NOT emit [JARVIS_TOOL:...].
        """.trimIndent()
    }

    private fun createModel(
        modelName: String,
        level: ThinkingLevel,
        systemPrompt: String
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
            temperature = 0.65f
        },
        systemInstruction = content { text(systemPrompt) }
    )

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back to flash-lite", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun streamReply(
        historyMessages: List<ChatMessage>,
        userPrompt: String,
        language: AssistantLanguage,
        honorific: String,
        conciseVoiceMode: Boolean,
        onPartialText: (String) -> Unit
    ): String {
        val systemPrompt = buildSystemPrompt(language, honorific, conciseVoiceMode)
        val primaryModel by lazy {
            createModel("gemini-4-hydrogen", ThinkingLevel.LOW, systemPrompt)
        }
        val fallbackModel by lazy {
            createModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, systemPrompt)
        }

        val chatHistory: List<Content> = historyMessages.takeLast(18).map { msg ->
            val role = if (msg.parsedRole() == MessageRole.ASSISTANT) "model" else "user"
            content(role) { text(msg.content) }
        }

        return runWithFallback(primaryModel, fallbackModel) { model ->
            val chat = model.startChat(history = chatHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(userPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    // Hide incomplete or complete [JARVIS_TOOL:...] marker during live streaming
                    val visible = stripToolMarkerForDisplay(buffer.toString())
                    if (visible.isNotBlank()) {
                        onPartialText(visible)
                    }
                }
            }
            buffer.toString()
        }
    }

    private fun stripToolMarkerForDisplay(raw: String): String {
        val markerIndex = raw.indexOf("[JARVIS_TOOL:")
        return if (markerIndex >= 0) raw.substring(0, markerIndex).trim() else raw.trim()
    }

    fun parseAiOutput(raw: String): ParsedAiOutput {
        val markerStart = raw.indexOf("[JARVIS_TOOL:")
        if (markerStart < 0) {
            return ParsedAiOutput(spokenText = raw.trim(), toolCommand = null)
        }
        val spoken = raw.substring(0, markerStart).trim()
        val jsonStart = raw.indexOf('{', markerStart)
        val jsonEnd = raw.lastIndexOf('}')
        if (jsonStart < 0 || jsonEnd <= jsonStart) {
            return ParsedAiOutput(spokenText = spoken.ifBlank { raw.trim() }, toolCommand = null)
        }
        val jsonStr = raw.substring(jsonStart, jsonEnd + 1)
        val command = try {
            val obj = org.json.JSONObject(jsonStr)
            val toolName = obj.optString("tool", "").trim().lowercase()
            if (toolName.isBlank()) {
                null
            } else {
                ToolCommand(
                    tool = toolName,
                    label = obj.optString("label", "").trim().ifBlank { toolName },
                    target = obj.optString("target", "").trim(),
                    notes = obj.optString("notes", "").trim(),
                    hour = obj.optInt("hour", -1),
                    minute = obj.optInt("minute", -1),
                    durationSeconds = obj.optInt("durationSeconds", 0)
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to parse JARVIS_TOOL directive", e)
            null
        }
        return ParsedAiOutput(
            spokenText = spoken.ifBlank { "Preparing that action for you, Boss." },
            toolCommand = command
        )
    }
}
