package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ActionStatus
import com.example.data.AssistantLanguage
import com.example.data.ChatMessage
import com.example.data.MessageRole
import com.example.data.OrbMode
import com.example.data.ToolExecutionResult
import com.example.data.UiState
import com.example.data.UserPreferences
import com.example.ui.components.ActionStatusBadge
import com.example.ui.components.HudCard
import com.example.ui.components.JarvisOrb
import com.example.ui.components.LanguageSelectorRow
import com.example.ui.components.StatusTelemetryPill
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.HudOutline
import com.example.ui.theme.NavySurface
import com.example.ui.theme.NavySurfaceElevated
import com.example.ui.theme.NavySurfaceHigh

@Composable
fun AssistantScreen(
    preferences: UserPreferences,
    messagesState: UiState<List<ChatMessage>>,
    isGenerating: Boolean,
    streamingText: String,
    aiError: String?,
    voiceError: String?,
    isListening: Boolean,
    isSpeaking: Boolean,
    partialTranscript: String,
    rmsLevel: Float,
    pendingToolResult: ToolExecutionResult?,
    onSelectLanguage: (AssistantLanguage) -> Unit,
    onSendMessage: (String) -> Unit,
    onMicClick: () -> Unit,
    onStopSpeaking: () -> Unit,
    onSpeakText: (String, AssistantLanguage) -> Unit,
    onNewChat: () -> Unit,
    onClearAiError: () -> Unit,
    onClearVoiceError: () -> Unit,
    onGrantPendingPermission: (String) -> Unit,
    onExecutePendingDialer: () -> Unit,
    onDismissPendingTool: () -> Unit,
    onQuickTelemetry: () -> Unit
) {
    val context = LocalContext.current
    var inputText by remember { mutableStateOf("") }
    val messages = (messagesState as? UiState.Success)?.data.orEmpty()
    val hasConversation = messages.isNotEmpty() || streamingText.isNotBlank() || isGenerating
    val listState = rememberLazyListState()

    val orbMode = when {
        isListening -> OrbMode.LISTENING
        isGenerating -> OrbMode.THINKING
        isSpeaking -> OrbMode.SPEAKING
        !aiError.isNullOrBlank() || !voiceError.isNullOrBlank() -> OrbMode.ERROR
        else -> OrbMode.IDLE
    }

    val orbSize by animateDpAsState(
        targetValue = if (hasConversation) 92.dp else 178.dp,
        animationSpec = spring(stiffness = 280f),
        label = "orb_size"
    )

    LaunchedEffect(messages.size, streamingText.length) {
        val total = messages.size + if (streamingText.isNotBlank() || isGenerating) 1 else 0
        if (total > 0) {
            listState.animateScrollToItem(total - 1)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .padding(horizontal = 16.dp)
            .widthIn(max = 760.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(8.dp))

        // Top HUD Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.brand_wordmark),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Welcome back, ${preferences.honorific.ifBlank { "Boss" }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            StatusTelemetryPill(orbMode = orbMode)
            IconButton(
                onClick = onNewChat,
                modifier = Modifier.testTag("new_chat_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.AddComment,
                    contentDescription = stringResource(R.string.cd_new_chat),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Multilingual Selector
        LanguageSelectorRow(
            selected = preferences.parsedLanguage(),
            onSelect = onSelectLanguage
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Animated AI Orb Core Header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(spring(stiffness = 300f)),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            JarvisOrb(
                mode = orbMode,
                rmsLevel = rmsLevel,
                size = orbSize,
                onClick = onMicClick
            )
            Spacer(modifier = Modifier.height(6.dp))
            val orbStatusCopy = when {
                isListening && partialTranscript.isNotBlank() -> "\"$partialTranscript\""
                isListening -> when (preferences.parsedLanguage()) {
                    AssistantLanguage.HINDI -> "सुन रहा हूँ, ${preferences.honorific}…"
                    AssistantLanguage.ASSAMESE -> "শুনি আছোঁ, ${preferences.honorific}…"
                    else -> "Listening, ${preferences.honorific}… tap orb to stop"
                }
                isGenerating -> "Processing neural response…"
                isSpeaking -> "Speaking reply…"
                !hasConversation -> when (preferences.parsedLanguage()) {
                    AssistantLanguage.HINDI -> "नमस्ते ${preferences.honorific}, आज क्या सेवा करूँ?"
                    AssistantLanguage.ASSAMESE -> "নমস্কাৰ ${preferences.honorific}, মই আপোনাক কেনেকৈ সহায় কৰোঁ?"
                    else -> "All systems ready, ${preferences.honorific}. Tap the orb or type below."
                }
                else -> "Tap orb for voice • ${preferences.parsedLanguage().displayName}"
            }
            Text(
                text = orbStatusCopy,
                style = if (isListening) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
                color = if (isListening) EmeraldVerified else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Error banners (transparent, never swallowed)
        AnimatedVisibility(visible = !aiError.isNullOrBlank()) {
            ErrorBanner(
                message = aiError.orEmpty(),
                onDismiss = onClearAiError,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            )
        }
        AnimatedVisibility(visible = !voiceError.isNullOrBlank()) {
            ErrorBanner(
                message = voiceError.orEmpty(),
                onDismiss = onClearVoiceError,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            )
        }

        // Permission-aware Pending Action Card
        AnimatedVisibility(visible = pendingToolResult != null) {
            pendingToolResult?.let { pending ->
                PendingPermissionCard(
                    result = pending,
                    onGrantPermission = {
                        pending.requiredPermission?.let(onGrantPendingPermission)
                    },
                    onOpenDialer = onExecutePendingDialer,
                    onCancel = onDismissPendingTool,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                )
            }
        }

        // Main Conversation Area
        if (!hasConversation) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                QuickPromptGrid(
                    language = preferences.parsedLanguage(),
                    onPromptSelected = onSendMessage,
                    onTelemetryClick = onQuickTelemetry
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                items(messages, key = { it.id.ifBlank { it.createdAt?.toString() ?: it.hashCode().toString() } }) { message ->
                    ChatMessageBubble(
                        message = message,
                        onSpeak = { onSpeakText(message.content, message.parsedLanguage()) },
                        onCopy = {
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cb?.setPrimaryClip(ClipData.newPlainText("Jarvis Bhai", message.content))
                        }
                    )
                }

                if (isGenerating || streamingText.isNotBlank()) {
                    item(key = "streaming_assistant") {
                        StreamingAssistantBubble(
                            text = streamingText.ifBlank { "Thinking…" }
                        )
                    }
                }
            }
        }

        // Quick compact strip while chatting
        if (hasConversation) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MiniQuickChip("Device Status", Icons.Rounded.BatteryChargingFull) {
                    onQuickTelemetry()
                }
                MiniQuickChip("Set 7 AM Alarm", Icons.Rounded.Alarm) {
                    onSendMessage("Set an alarm for 7:00 AM labeled Morning Brief")
                }
                MiniQuickChip("Open Camera", Icons.Rounded.CameraAlt) {
                    onSendMessage("Open camera")
                }
            }
        }

        // Stop Speaking pill if TTS active
        AnimatedVisibility(visible = isSpeaking) {
            Surface(
                modifier = Modifier
                    .padding(bottom = 6.dp)
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onStopSpeaking)
                    .testTag("stop_speaking_button"),
                shape = RoundedCornerShape(50),
                color = CyanContainer,
                border = BorderStroke(1.dp, ElectricCyan)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Stop,
                        contentDescription = stringResource(R.string.cd_stop_speaking),
                        tint = ElectricCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Stop speaking",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }

        // Bottom Holographic Input Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = {
                    Text(
                        text = stringResource(R.string.hint_ask_jarvis),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                },
                singleLine = false,
                maxLines = 3,
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = NavySurfaceElevated.copy(alpha = 0.92f),
                    unfocusedContainerColor = NavySurface.copy(alpha = 0.88f),
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = HudOutline,
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                    cursorColor = MaterialTheme.colorScheme.primary
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (inputText.isNotBlank()) {
                            onSendMessage(inputText)
                            inputText = ""
                        }
                    }
                ),
                trailingIcon = {
                    if (inputText.isNotBlank()) {
                        IconButton(
                            onClick = {
                                onSendMessage(inputText)
                                inputText = ""
                            },
                            modifier = Modifier.testTag("send_message_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = stringResource(R.string.cd_send_message),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("command_input_field")
            )

            // Prominent 52.dp Circular Mic Button
            Surface(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onMicClick)
                    .testTag("mic_button"),
                shape = CircleShape,
                color = if (isListening) EmeraldVerified else MaterialTheme.colorScheme.primary,
                border = BorderStroke(
                    width = 2.dp,
                    color = if (isListening) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primaryContainer
                )
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                        contentDescription = stringResource(
                            if (isListening) R.string.cd_mic_stop else R.string.cd_mic_start
                        ),
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatMessageBubble(
    message: ChatMessage,
    onSpeak: () -> Unit,
    onCopy: () -> Unit
) {
    val isUser = message.parsedRole() == MessageRole.USER
    val alignment = if (isUser) Alignment.End else Alignment.Start

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = alignment
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 310.dp),
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 18.dp
            ),
            color = if (isUser) {
                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.92f)
            } else {
                NavySurfaceElevated.copy(alpha = 0.92f)
            },
            border = BorderStroke(
                width = 1.dp,
                color = if (isUser) {
                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.65f)
                } else {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                }
            )
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (isUser) "YOU" else "JARVIS BHAI",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isUser) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "• ${message.parsedLanguage().shortBadge}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )

                val summary = message.actionSummary
                if (!summary.isNullOrBlank() && message.parsedActionStatus() != ActionStatus.NONE) {
                    ActionStatusBadge(
                        status = message.parsedActionStatus(),
                        summary = summary,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (!isUser) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        IconButton(onClick = onSpeak) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = stringResource(R.string.cd_speak_message),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(onClick = onCopy) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = stringResource(R.string.cd_copy_message),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StreamingAssistantBubble(text: String) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.Start
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 310.dp),
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = 4.dp,
                bottomEnd = 18.dp
            ),
            color = NavySurfaceElevated.copy(alpha = 0.88f),
            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.7f))
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = "JARVIS BHAI • LIVE",
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricCyan,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "$text▍",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun QuickPromptGrid(
    language: AssistantLanguage,
    onPromptSelected: (String) -> Unit,
    onTelemetryClick: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "QUICK COMMANDS",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            QuickActionTile(
                icon = Icons.Rounded.BatteryChargingFull,
                title = "System Status",
                subtitle = "Live battery & net",
                modifier = Modifier.weight(1f),
                onClick = onTelemetryClick
            )
            QuickActionTile(
                icon = Icons.Rounded.TaskAlt,
                title = "Add Reminder",
                subtitle = "Sync & Clock alert",
                modifier = Modifier.weight(1f),
                onClick = { onPromptSelected("Remind me to drink water at 10:30 AM") }
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            QuickActionTile(
                icon = Icons.Rounded.CameraAlt,
                title = "Open Camera",
                subtitle = "Launch phone tool",
                modifier = Modifier.weight(1f),
                onClick = { onPromptSelected("Open camera") }
            )
            QuickActionTile(
                icon = Icons.Rounded.Translate,
                title = when (language) {
                    AssistantLanguage.HINDI -> "हिंदी ब्रीफिंग"
                    AssistantLanguage.ASSAMESE -> "অসমীয়া বাৰ্তা"
                    else -> "Multilingual Test"
                },
                subtitle = when (language) {
                    AssistantLanguage.HINDI -> "बॉस के लिए सलाह"
                    AssistantLanguage.ASSAMESE -> "বচৰ বাবে সহায়"
                    else -> "Greet me naturally"
                },
                modifier = Modifier.weight(1f),
                onClick = {
                    val sample = when (language) {
                        AssistantLanguage.HINDI -> "नमस्ते जार्विस, आज का दिन उत्पादक बनाने के लिए 3 छोटे सुझाव दो।"
                        AssistantLanguage.ASSAMESE -> "নমস্কাৰ জাৰ্ভিছ, আজিৰ দিনটো ভাল কৰিবলৈ ৩টা চুটি পৰামৰ্শ দিয়া।"
                        else -> "Jarvis, greet me as Boss and give me 3 concise tips for a focused day."
                    }
                    onPromptSelected(sample)
                }
            )
        }
    }
}

@Composable
private fun QuickActionTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .heightIn(min = 74.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = NavySurface.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, HudOutline.copy(alpha = 0.8f))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun MiniQuickChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(50),
        color = NavySurfaceHigh.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, HudOutline.copy(alpha = 0.75f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun ErrorBanner(
    message: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = CrimsonContainer.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, CrimsonError.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = CrimsonError,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Dismiss error",
                    tint = CrimsonError,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun PendingPermissionCard(
    result: ToolExecutionResult,
    onGrantPermission: () -> Unit,
    onOpenDialer: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    HudCard(
        modifier = modifier,
        borderColor = AmberWarning.copy(alpha = 0.7f),
        containerColor = AmberContainer.copy(alpha = 0.88f)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = AmberWarning,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Permission Required",
                    style = MaterialTheme.typography.titleSmall,
                    color = AmberWarning
                )
            }
            Text(
                text = result.summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onGrantPermission,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AmberWarning,
                        contentColor = MaterialTheme.colorScheme.background
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Grant")
                }
                OutlinedButton(
                    onClick = onOpenDialer,
                    border = BorderStroke(1.dp, AmberWarning),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Phone,
                        contentDescription = null,
                        tint = AmberWarning,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Dialer", color = AmberWarning)
                }
                TextButton(onClick = onCancel) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
