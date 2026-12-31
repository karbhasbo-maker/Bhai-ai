package com.example.ui

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.auth.authStateFlow
import com.example.auth.signOut
import com.example.data.AssistantLanguage
import com.example.data.JarvisAiService
import com.example.data.JarvisRepository
import com.example.data.UiState
import com.example.data.UserPreferences
import com.example.tools.JarvisToolExecutor
import com.example.ui.components.HudBackdrop
import com.example.ui.screens.AssistantScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.RemindersScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.NavyDeep
import com.example.voice.VoiceController
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class JarvisDestination(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector,
    val testTag: String
) {
    HUB("hub", R.string.nav_hub, Icons.Rounded.AutoAwesome, "nav_hub"),
    HISTORY("history", R.string.nav_history, Icons.Rounded.History, "nav_history"),
    TASKS("tasks", R.string.nav_actions, Icons.Rounded.TaskAlt, "nav_tasks"),
    SETTINGS("settings", R.string.nav_settings, Icons.Rounded.Settings, "nav_settings")
}

@Composable
fun JarvisApp(auth: FirebaseAuth = Firebase.auth) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            JarvisAuthenticatedShell(user = user)
        }
    }
}

@Composable
private fun JarvisAuthenticatedShell(user: FirebaseUser) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val credentialManager = remember { CredentialManager.create(context) }
    val toolExecutor = remember(context) { JarvisToolExecutor(context.applicationContext) }

    val viewModel: JarvisViewModel = viewModel(
        key = user.uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                JarvisViewModel(
                    repository = JarvisRepository(db),
                    aiService = JarvisAiService(),
                    currentUserId = user.uid
                )
            }
        }
    )

    val preferencesState by viewModel.preferencesState.collectAsStateWithLifecycle()
    val preferences = (preferencesState as? UiState.Success)?.data
        ?: UserPreferences(userId = user.uid)
    val sessionsState by viewModel.sessionsState.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val remindersState by viewModel.remindersState.collectAsStateWithLifecycle()
    val toolLogsState by viewModel.toolLogsState.collectAsStateWithLifecycle()
    val activeSessionId by viewModel.activeSessionId.collectAsStateWithLifecycle()
    val isGenerating by viewModel.isGenerating.collectAsStateWithLifecycle()
    val streamingText by viewModel.streamingText.collectAsStateWithLifecycle()
    val aiError by viewModel.aiError.collectAsStateWithLifecycle()
    val pendingToolResult by viewModel.pendingToolResult.collectAsStateWithLifecycle()
    val toastBanner by viewModel.toastBanner.collectAsStateWithLifecycle()

    var currentDestination by remember { mutableStateOf(JarvisDestination.HUB) }
    var hasMicPermission by remember { mutableStateOf(toolExecutor.hasMicrophonePermission()) }
    var hasCallPermission by remember { mutableStateOf(toolExecutor.hasCallPhonePermission()) }

    var controllerHolder by remember { mutableStateOf<VoiceController?>(null) }
    val managedVoice = remember(user.uid) {
        val vc = VoiceController(context = context.applicationContext) { finalTranscript ->
            viewModel.sendUserMessage(
                rawText = finalTranscript,
                toolExecutor = toolExecutor,
                onSpeakReply = { reply, lang ->
                    val p = viewModel.currentPreferences
                    controllerHolder?.speak(
                        text = reply,
                        language = lang,
                        rate = p.speechRate.toFloat(),
                        pitch = p.speechPitch.toFloat()
                    )
                }
            )
        }
        controllerHolder = vc
        vc
    }

    DisposableEffect(managedVoice) {
        onDispose {
            managedVoice.release()
            controllerHolder = null
        }
    }

    val isListening by managedVoice.isListening.collectAsStateWithLifecycle()
    val isSpeaking by managedVoice.isSpeaking.collectAsStateWithLifecycle()
    val partialTranscript by managedVoice.partialTranscript.collectAsStateWithLifecycle()
    val rmsLevel by managedVoice.rmsLevel.collectAsStateWithLifecycle()
    val voiceError by managedVoice.voiceError.collectAsStateWithLifecycle()

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        if (granted) {
            managedVoice.startListening(viewModel.currentPreferences.parsedLanguage())
        } else {
            viewModel.clearToastBanner()
        }
    }

    val callPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCallPermission = granted
        if (granted && pendingToolResult?.requiredPermission == Manifest.permission.CALL_PHONE) {
            viewModel.executePendingTool(toolExecutor, forceDialer = false)
        }
    }

    LaunchedEffect(toastBanner) {
        val msg = toastBanner ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearToastBanner()
    }

    // Back gesture returns to Hub before exiting app
    BackHandler(enabled = currentDestination != JarvisDestination.HUB) {
        currentDestination = JarvisDestination.HUB
    }

    val onMicPressed: () -> Unit = {
        if (preferences.hapticsEnabled) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        if (isListening) {
            managedVoice.stopListening()
        } else if (toolExecutor.hasMicrophonePermission()) {
            hasMicPermission = true
            managedVoice.startListening(preferences.parsedLanguage())
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val navItemColors = NavigationBarItemDefaults.colors(
        selectedIconColor = MaterialTheme.colorScheme.primary,
        selectedTextColor = MaterialTheme.colorScheme.primary,
        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
        indicatorColor = MaterialTheme.colorScheme.primaryContainer
    )

    val railItemColors = NavigationRailItemDefaults.colors(
        selectedIconColor = MaterialTheme.colorScheme.primary,
        selectedTextColor = MaterialTheme.colorScheme.primary,
        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
        indicatorColor = MaterialTheme.colorScheme.primaryContainer
    )

    HudBackdrop {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(
                            containerColor = NavyDeep.copy(alpha = 0.94f),
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            JarvisDestination.entries.forEach { dest ->
                                val selected = currentDestination == dest
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { currentDestination = dest },
                                    icon = {
                                        Icon(
                                            imageVector = dest.icon,
                                            contentDescription = stringResource(dest.labelRes)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(dest.labelRes),
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    },
                                    colors = navItemColors,
                                    modifier = Modifier.testTag(dest.testTag)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail(
                            containerColor = NavyDeep.copy(alpha = 0.92f),
                            modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                        ) {
                            JarvisDestination.entries.forEach { dest ->
                                val selected = currentDestination == dest
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { currentDestination = dest },
                                    icon = {
                                        Icon(
                                            imageVector = dest.icon,
                                            contentDescription = stringResource(dest.labelRes)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(dest.labelRes),
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    },
                                    colors = railItemColors,
                                    modifier = Modifier.testTag(dest.testTag)
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        when (currentDestination) {
                            JarvisDestination.HUB -> AssistantScreen(
                                preferences = preferences,
                                messagesState = messagesState,
                                isGenerating = isGenerating,
                                streamingText = streamingText,
                                aiError = aiError,
                                voiceError = voiceError,
                                isListening = isListening,
                                isSpeaking = isSpeaking,
                                partialTranscript = partialTranscript,
                                rmsLevel = rmsLevel,
                                pendingToolResult = pendingToolResult,
                                onSelectLanguage = { lang ->
                                    viewModel.updatePreferences { it.copy(language = lang.name) }
                                },
                                onSendMessage = { text ->
                                    viewModel.sendUserMessage(
                                        rawText = text,
                                        toolExecutor = toolExecutor,
                                        onSpeakReply = { reply, lang ->
                                            val p = viewModel.currentPreferences
                                            managedVoice.speak(
                                                text = reply,
                                                language = lang,
                                                rate = p.speechRate.toFloat(),
                                                pitch = p.speechPitch.toFloat()
                                            )
                                        }
                                    )
                                },
                                onMicClick = onMicPressed,
                                onStopSpeaking = { managedVoice.stopSpeaking() },
                                onSpeakText = { text, lang ->
                                    managedVoice.speak(
                                        text = text,
                                        language = lang,
                                        rate = preferences.speechRate.toFloat(),
                                        pitch = preferences.speechPitch.toFloat()
                                    )
                                },
                                onNewChat = {
                                    managedVoice.stopSpeaking()
                                    viewModel.startNewSession()
                                },
                                onClearAiError = { viewModel.clearAiError() },
                                onClearVoiceError = { managedVoice.clearError() },
                                onGrantPendingPermission = { perm ->
                                    if (perm == Manifest.permission.CALL_PHONE) {
                                        callPermissionLauncher.launch(Manifest.permission.CALL_PHONE)
                                    } else if (perm == Manifest.permission.RECORD_AUDIO) {
                                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                },
                                onExecutePendingDialer = {
                                    viewModel.executePendingTool(toolExecutor, forceDialer = true)
                                },
                                onDismissPendingTool = { viewModel.dismissPendingTool() },
                                onQuickTelemetry = { viewModel.runQuickTelemetryCheck(toolExecutor) }
                            )

                            JarvisDestination.HISTORY -> HistoryScreen(
                                sessionsState = sessionsState,
                                activeSessionId = activeSessionId,
                                onSelectSession = { sessionId ->
                                    viewModel.selectSession(sessionId)
                                    currentDestination = JarvisDestination.HUB
                                },
                                onNewSession = {
                                    viewModel.startNewSession()
                                    currentDestination = JarvisDestination.HUB
                                },
                                onDeleteSession = { sessionId ->
                                    viewModel.deleteSession(sessionId)
                                }
                            )

                            JarvisDestination.TASKS -> RemindersScreen(
                                remindersState = remindersState,
                                toolLogsState = toolLogsState,
                                onAddReminder = { title, notes, hour, minute, dispatchAlarm ->
                                    viewModel.addManualReminder(
                                        title = title,
                                        notes = notes,
                                        hour = hour,
                                        minute = minute,
                                        dispatchAlarm = dispatchAlarm,
                                        toolExecutor = toolExecutor
                                    )
                                },
                                onToggleReminder = { viewModel.toggleReminder(it) },
                                onDeleteReminder = { viewModel.deleteReminder(it) },
                                onDispatchAlarm = { viewModel.dispatchAlarmForReminder(it, toolExecutor) },
                                onDeleteToolLog = { viewModel.deleteToolLog(it) }
                            )

                            JarvisDestination.SETTINGS -> SettingsScreen(
                                userEmail = user.email.orEmpty(),
                                userDisplayName = user.displayName.orEmpty(),
                                preferences = preferences,
                                hasMicPermission = hasMicPermission,
                                hasCallPermission = hasCallPermission,
                                onUpdatePreferences = { transform ->
                                    viewModel.updatePreferences(transform)
                                },
                                onTestVoice = { lang ->
                                    val sample = when (lang) {
                                        AssistantLanguage.HINDI -> "नमस्ते ${preferences.honorific}, मैं जार्विस भाई हूँ। सभी सिस्टम ऑनलाइन हैं।"
                                        AssistantLanguage.ASSAMESE -> "নমস্কাৰ ${preferences.honorific}, মই জাৰ্ভিছ ভাই। সকলো ব্যৱস্থা সাজু আছে।"
                                        else -> "At your service, ${preferences.honorific}. All Jarvis Bhai systems are online."
                                    }
                                    managedVoice.speak(
                                        text = sample,
                                        language = lang,
                                        rate = preferences.speechRate.toFloat(),
                                        pitch = preferences.speechPitch.toFloat()
                                    )
                                },
                                onRequestMicPermission = {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                },
                                onRequestCallPermission = {
                                    callPermissionLauncher.launch(Manifest.permission.CALL_PHONE)
                                },
                                onOpenAppSettings = { toolExecutor.openAppPermissionSettings() },
                                onRunTelemetryCheck = { viewModel.runQuickTelemetryCheck(toolExecutor) },
                                onSignOut = {
                                    managedVoice.stopSpeaking()
                                    managedVoice.stopListening()
                                    signOut(credentialManager = credentialManager, scope = scope)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
