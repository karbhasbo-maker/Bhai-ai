package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AssistantLanguage
import com.example.data.UserPreferences
import com.example.ui.components.HudCard
import com.example.ui.components.LanguageSelectorRow
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.HudOutline
import java.util.Locale

@Composable
fun SettingsScreen(
    userEmail: String,
    userDisplayName: String,
    preferences: UserPreferences,
    hasMicPermission: Boolean,
    hasCallPermission: Boolean,
    onUpdatePreferences: ((UserPreferences) -> UserPreferences) -> Unit,
    onTestVoice: (AssistantLanguage) -> Unit,
    onRequestMicPermission: () -> Unit,
    onRequestCallPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onRunTelemetryCheck: () -> Unit,
    onSignOut: () -> Unit
) {
    var honorificDraft by remember(preferences.honorific) {
        mutableStateOf(preferences.honorific.ifBlank { "Boss" })
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .widthIn(max = 760.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Spacer(modifier = Modifier.height(10.dp))

        Column {
            Text(
                text = "SYSTEM CONTROL",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Voice, language, permissions, and account security",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Language Selection Card
        HudCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "LANGUAGE MATRIX",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Choose how Jarvis Bhai listens, thinks, and speaks.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LanguageSelectorRow(
                    selected = preferences.parsedLanguage(),
                    onSelect = { lang ->
                        onUpdatePreferences { it.copy(language = lang.name) }
                    }
                )
            }
        }

        // Voice & Speech Preferences Card
        HudCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "VOICE & SPEECH SYNTHESIS",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )

                ToggleRow(
                    title = "Spoken AI Replies",
                    subtitle = "Automatically read answers aloud with TTS",
                    checked = preferences.voiceEnabled,
                    onCheckedChange = { enabled ->
                        onUpdatePreferences { it.copy(voiceEnabled = enabled) }
                    },
                    testTag = "toggle_voice_enabled"
                )

                HorizontalDivider(color = HudOutline.copy(alpha = 0.4f))

                ToggleRow(
                    title = "Concise Voice Mode",
                    subtitle = "Keep replies crisp and voice-friendly",
                    checked = preferences.conciseVoiceMode,
                    onCheckedChange = { enabled ->
                        onUpdatePreferences { it.copy(conciseVoiceMode = enabled) }
                    },
                    testTag = "toggle_concise_mode"
                )

                HorizontalDivider(color = HudOutline.copy(alpha = 0.4f))

                ToggleRow(
                    title = "Haptic Feedback",
                    subtitle = "Tactile pulse on voice activation",
                    checked = preferences.hapticsEnabled,
                    onCheckedChange = { enabled ->
                        onUpdatePreferences { it.copy(hapticsEnabled = enabled) }
                    },
                    testTag = "toggle_haptics"
                )

                HorizontalDivider(color = HudOutline.copy(alpha = 0.4f))

                Text(
                    text = "Speech Rate: ${String.format(Locale.US, "%.2fx", preferences.speechRate)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Slider(
                    value = preferences.speechRate.toFloat().coerceIn(0.6f, 1.8f),
                    onValueChange = { rate ->
                        onUpdatePreferences { it.copy(speechRate = rate.toDouble()) }
                    },
                    valueRange = 0.6f..1.8f
                )

                Text(
                    text = "Voice Pitch: ${String.format(Locale.US, "%.2fx", preferences.speechPitch)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Slider(
                    value = preferences.speechPitch.toFloat().coerceIn(0.6f, 1.6f),
                    onValueChange = { pitch ->
                        onUpdatePreferences { it.copy(speechPitch = pitch.toDouble()) }
                    },
                    valueRange = 0.6f..1.6f
                )

                OutlinedButton(
                    onClick = { onTestVoice(preferences.parsedLanguage()) },
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("test_voice_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Test Voice (${preferences.parsedLanguage().displayName})")
                }
            }
        }

        // Personalization Card
        HudCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "PERSONALIZATION",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = honorificDraft,
                        onValueChange = { honorificDraft = it.take(30) },
                        label = { Text("How should Jarvis address you?") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            onUpdatePreferences {
                                it.copy(honorific = honorificDraft.trim().ifBlank { "Boss" })
                            }
                        },
                        enabled = honorificDraft.isNotBlank(),
                        modifier = Modifier.testTag("save_honorific_button")
                    ) {
                        Text("Save")
                    }
                }
            }
        }

        // Permission-Aware Android Controls Center
        HudCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "ANDROID ACTION PERMISSIONS",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )

                PermissionStatusRow(
                    icon = Icons.Rounded.Mic,
                    title = "Microphone",
                    subtitle = stringResource(R.string.permission_mic_rationale),
                    granted = hasMicPermission,
                    onAction = onRequestMicPermission
                )

                HorizontalDivider(color = HudOutline.copy(alpha = 0.4f))

                PermissionStatusRow(
                    icon = Icons.Rounded.Phone,
                    title = "Direct Phone Calls",
                    subtitle = stringResource(R.string.permission_call_rationale),
                    granted = hasCallPermission,
                    onAction = onRequestCallPermission
                )

                ToggleRow(
                    title = "Prefer Direct Call Mode",
                    subtitle = "If off, Jarvis safely opens the Phone dialer (zero-permission)",
                    checked = preferences.directCallEnabled,
                    onCheckedChange = { enabled ->
                        onUpdatePreferences { it.copy(directCallEnabled = enabled) }
                    },
                    testTag = "toggle_direct_call"
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenAppSettings,
                        border = BorderStroke(1.dp, HudOutline),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("App Info")
                    }
                    OutlinedButton(
                        onClick = onRunTelemetryCheck,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BatteryChargingFull,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Telemetry")
                    }
                }
            }
        }

        // Security & Account Card
        HudCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "SECURITY & ACCOUNT",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = EmeraldContainer.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, EmeraldVerified.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = EmeraldVerified,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Secured via Firebase AI Logic & App Check. Zero API keys stored in the APK.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Person,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = userDisplayName.ifBlank { "Boss" },
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (userEmail.isNotBlank()) {
                            Text(
                                text = userEmail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Button(
                    onClick = onSignOut,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CrimsonError.copy(alpha = 0.16f),
                        contentColor = CrimsonError
                    ),
                    border = BorderStroke(1.dp, CrimsonError.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sign_out_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.sign_out))
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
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
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun PermissionStatusRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(20.dp)
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Icon(
                    imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                    contentDescription = if (granted) "Granted" else "Not granted",
                    tint = if (granted) EmeraldVerified else AmberWarning,
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (!granted) {
            OutlinedButton(
                onClick = onAction,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
            ) {
                Text("Allow")
            }
        }
    }
}
