package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.AssistantLanguage
import com.example.data.local.ChatMessageEntity
import com.example.ui.components.AiOrbVisualizer
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.LuminousPurple
import com.example.ui.viewmodel.GudduViewModel
import com.example.ui.viewmodel.OrbVisualState
import com.example.voice.VoiceState
import org.json.JSONObject

@Composable
fun AssistantScreen(
    viewModel: GudduViewModel,
    onOpenHistoryTab: () -> Unit
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val messages by viewModel.activeMessages.collectAsStateWithLifecycle()
    val sessions by viewModel.chatSessions.collectAsStateWithLifecycle()
    val activeSessionId by viewModel.activeSessionId.collectAsStateWithLifecycle()
    val orbState by viewModel.orbVisualState.collectAsStateWithLifecycle()
    val rmsDb by viewModel.voiceManager.rmsDb.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceManager.voiceState.collectAsStateWithLifecycle()
    val partialTranscript by viewModel.voiceManager.partialTranscript.collectAsStateWithLifecycle()
    val voiceError by viewModel.voiceManager.voiceError.collectAsStateWithLifecycle()
    val isProcessingAi by viewModel.isProcessingAi.collectAsStateWithLifecycle()
    val streamingReply by viewModel.streamingReply.collectAsStateWithLifecycle()
    val aiError by viewModel.aiError.collectAsStateWithLifecycle()
    val attachedBitmap by viewModel.attachedBitmap.collectAsStateWithLifecycle()

    var inputText by remember { mutableStateOf("") }
    var showLanguageMenu by remember { mutableStateOf(false) }
    var showMicRationale by remember { mutableStateOf(false) }
    var pendingWakeStart by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()

    LaunchedEffect(messages.size, streamingReply) {
        if (messages.isNotEmpty() || streamingReply.isNotEmpty()) {
            val targetIndex = (messages.size + if (streamingReply.isNotEmpty()) 1 else 0 - 1).coerceAtLeast(0)
            listState.animateScrollToItem(targetIndex)
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startVoiceListening(wakeStandby = pendingWakeStart)
        } else {
            viewModel.voiceManager.clearError()
        }
        pendingWakeStart = false
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { viewModel.attachImageFromUri(it) }
    }

    fun triggerVoiceWithPermission(wakeStandby: Boolean = false) {
        if (voiceState == VoiceState.LISTENING || voiceState == VoiceState.WAKE_STANDBY) {
            viewModel.stopVoiceListening()
            return
        }
        if (voiceState == VoiceState.SPEAKING || voiceState == VoiceState.PAUSED) {
            viewModel.voiceManager.stopSpeaking()
        }
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            viewModel.startVoiceListening(wakeStandby = wakeStandby)
        } else {
            pendingWakeStart = wakeStandby
            showMicRationale = true
        }
    }

    // Foreground-only wake-word standby loop when user explicitly enables Wake Word
    LaunchedEffect(settings.wakeWordEnabled, orbState) {
        if (settings.wakeWordEnabled && orbState == OrbVisualState.IDLE) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                kotlinx.coroutines.delay(500)
                if (settings.wakeWordEnabled && viewModel.orbVisualState.value == OrbVisualState.IDLE) {
                    viewModel.startVoiceListening(wakeStandby = true)
                }
            }
        }
    }

    if (showMicRationale) {
        AlertDialog(
            onDismissRequest = { showMicRationale = false },
            title = { Text("Microphone Access") },
            text = {
                Text(
                    stringResource(R.string.mic_permission_rationale) +
                        "\n\nNote: Because Android restricts background mic access for battery & privacy, \"Hey Guddu\" wake-word detection only works while Guddu AI is open on screen."
                )
            },
            confirmButton = {
                Button(onClick = {
                    showMicRationale = false
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }) {
                    Text("Allow Microphone")
                }
            },
            dismissButton = {
                TextButton(onClick = { showMicRationale = false }) {
                    Text("Not Now")
                }
            }
        )
    }

    val activeTitle = sessions.firstOrNull { it.id == activeSessionId }?.title

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                        MaterialTheme.colorScheme.background
                    )
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .align(Alignment.Center)
                .padding(horizontal = 16.dp)
        ) {
            // Top Futuristic Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = activeTitle ?: "New Conversation",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box {
                        AssistChip(
                            onClick = { showLanguageMenu = true },
                            label = {
                                Text(
                                    text = settings.language.nativeLabel,
                                    maxLines = 1
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Language,
                                    contentDescription = "Select language",
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            modifier = Modifier.testTag("language_selector_chip")
                        )
                        DropdownMenu(
                            expanded = showLanguageMenu,
                            onDismissRequest = { showLanguageMenu = false }
                        ) {
                            AssistantLanguage.entries.forEach { lang ->
                                DropdownMenuItem(
                                    text = { Text("${lang.displayName} (${lang.nativeLabel})") },
                                    onClick = {
                                        viewModel.setLanguage(lang)
                                        showLanguageMenu = false
                                    }
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = onOpenHistoryTab,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("history_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.History,
                            contentDescription = "Conversation history",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }

                    IconButton(
                        onClick = { viewModel.startNewChat() },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("new_chat_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AddComment,
                            contentDescription = "Start new conversation",
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }

            // Animated Central AI Orb
            val isConversationEmpty = messages.isEmpty() && streamingReply.isEmpty() && !isProcessingAi
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = if (isConversationEmpty) 14.dp else 4.dp),
                contentAlignment = Alignment.Center
            ) {
                AiOrbVisualizer(
                    orbState = orbState,
                    rmsDb = rmsDb,
                    orbSize = if (isConversationEmpty) 168.dp else 94.dp,
                    onClick = { triggerVoiceWithPermission(wakeStandby = false) }
                )
            }

            // Live Speech Transcript or Wake-Word Status
            AnimatedVisibility(visible = partialTranscript.isNotBlank() || settings.wakeWordEnabled) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.GraphicEq,
                            contentDescription = null,
                            tint = ElectricBlue,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (partialTranscript.isNotBlank()) {
                                "\"$partialTranscript\""
                            } else {
                                "Foreground wake mode active — say \"Hey Guddu\" anytime"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // TTS Playback Controls (Pause / Resume / Stop)
            AnimatedVisibility(
                visible = voiceState == VoiceState.SPEAKING || voiceState == VoiceState.PAUSED
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.VolumeUp,
                                contentDescription = null,
                                tint = ElectricBlue
                            )
                            Text(
                                text = if (voiceState == VoiceState.PAUSED) "Voice Paused" else "Guddu Speaking...",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Row {
                            IconButton(
                                onClick = {
                                    if (voiceState == VoiceState.PAUSED) viewModel.voiceManager.resumeSpeaking()
                                    else viewModel.voiceManager.pauseSpeaking()
                                },
                                modifier = Modifier.testTag("tts_pause_resume_button")
                            ) {
                                Icon(
                                    imageVector = if (voiceState == VoiceState.PAUSED) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                                    contentDescription = if (voiceState == VoiceState.PAUSED) "Resume speech" else "Pause speech",
                                    tint = ElectricBlue
                                )
                            }
                            IconButton(
                                onClick = { viewModel.voiceManager.stopSpeaking() },
                                modifier = Modifier.testTag("tts_stop_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Stop,
                                    contentDescription = "Stop speaking",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }

            // Error Banner (AI or Voice)
            val combinedError = aiError ?: voiceError
            AnimatedVisibility(visible = combinedError != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.16f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = combinedError.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { viewModel.clearAiError() }) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Dismiss error",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            // Chat Thread or Multilingual Quick-Start Prompts
            Box(modifier = Modifier.weight(1f)) {
                if (isConversationEmpty) {
                    EmptyAssistantStarters(
                        selectedLanguage = settings.language,
                        onSelectPrompt = { prompt -> viewModel.sendPrompt(prompt) }
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(messages, key = { it.id }) { msg ->
                            ChatMessageBubble(
                                message = msg,
                                onSpeak = { viewModel.voiceManager.speak(msg.content) },
                                onCopy = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText("Guddu AI", msg.content))
                                },
                                onExecuteAction = { viewModel.executeMessageAction(msg) }
                            )
                        }

                        if (isProcessingAi) {
                            item(key = "streaming_item") {
                                StreamingAiBubble(
                                    text = streamingReply.ifBlank { "Thinking..." },
                                    isWaitingFirstToken = streamingReply.isBlank()
                                )
                            }
                        }
                    }
                }
            }

            // Attached Image Preview Chip
            AnimatedVisibility(visible = attachedBitmap != null) {
                attachedBitmap?.let { bmp ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .padding(vertical = 6.dp)
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Attached photo preview",
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(10.dp)),
                                contentScale = ContentScale.Crop
                            )
                            Text(
                                text = "Image attached for Guddu Vision",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            IconButton(onClick = { viewModel.clearAttachedImage() }) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Remove attached image",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Bottom Futuristic Input Bar
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 10.dp)
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(24.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("attach_image_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Image,
                            contentDescription = "Attach image",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        placeholder = {
                            Text(
                                text = "Ask Guddu in ${settings.language.nativeLabel}...",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_input"),
                        maxLines = 4,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (inputText.isNotBlank() || attachedBitmap != null) {
                                    val query = inputText
                                    inputText = ""
                                    viewModel.sendPrompt(query)
                                }
                            }
                        )
                    )

                    FilledIconButton(
                        onClick = { triggerVoiceWithPermission(wakeStandby = false) },
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = if (voiceState == VoiceState.LISTENING) LuminousPurple else MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = if (voiceState == VoiceState.LISTENING) Color.White else ElectricBlue
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("mic_button")
                    ) {
                        Icon(
                            imageVector = if (voiceState == VoiceState.LISTENING) Icons.Filled.Stop else Icons.Filled.Mic,
                            contentDescription = if (voiceState == VoiceState.LISTENING) "Stop listening" else "Speak to Guddu"
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    FilledIconButton(
                        onClick = {
                            if (inputText.isNotBlank() || attachedBitmap != null) {
                                val query = inputText
                                inputText = ""
                                viewModel.sendPrompt(query)
                            }
                        },
                        enabled = (inputText.isNotBlank() || attachedBitmap != null) && !isProcessingAi,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = ElectricBlue,
                            contentColor = Color(0xFF06070D)
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("send_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send message"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyAssistantStarters(
    selectedLanguage: AssistantLanguage,
    onSelectPrompt: (String) -> Unit
) {
    val starters = remember(selectedLanguage) {
        listOf(
            selectedLanguage.samplePrompt,
            "Guddu, मुझे कल सुबह 7 बजे जगाना।",
            "Guddu, उद्या मला आठ वाजता आठवण करून दे.",
            "Draft a professional leave email to my manager.",
            "Explain quantum computing in simple Hindi."
        ).distinct()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Try asking Guddu AI",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(10.dp))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(horizontal = 4.dp)
        ) {
            items(starters) { prompt ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .widthIn(max = 240.dp)
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
                        .clickable { onSelectPrompt(prompt) }
                ) {
                    Text(
                        text = prompt,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(14.dp),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatMessageBubble(
    message: ChatMessageEntity,
    onSpeak: () -> Unit,
    onCopy: () -> Unit,
    onExecuteAction: () -> Unit
) {
    val isUser = message.role == "USER"
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 20.dp,
                topEnd = 20.dp,
                bottomStart = if (isUser) 20.dp else 6.dp,
                bottomEnd = if (isUser) 6.dp else 20.dp
            ),
            color = if (isUser) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
            } else {
                MaterialTheme.colorScheme.surface
            },
            modifier = Modifier
                .widthIn(max = 520.dp)
                .border(
                    width = 1.dp,
                    color = if (isUser) ElectricBlue.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outline,
                    shape = RoundedCornerShape(
                        topStart = 20.dp,
                        topEnd = 20.dp,
                        bottomStart = if (isUser) 20.dp else 6.dp,
                        bottomEnd = if (isUser) 6.dp else 20.dp
                    )
                )
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )

                if (!isUser) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onSpeak,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.VolumeUp,
                                contentDescription = "Read aloud",
                                tint = ElectricBlue,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = onCopy,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentCopy,
                                contentDescription = "Copy response",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        if (!isUser && !message.actionType.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            ActionConfirmationCard(
                actionType = message.actionType,
                payloadJson = message.actionPayloadJson,
                executed = message.actionExecuted,
                onConfirm = onExecuteAction
            )
        }
    }
}

@Composable
private fun ActionConfirmationCard(
    actionType: String,
    payloadJson: String?,
    executed: Boolean,
    onConfirm: () -> Unit
) {
    val params = remember(payloadJson) {
        try {
            if (payloadJson != null) JSONObject(payloadJson) else JSONObject()
        } catch (_: Exception) {
            JSONObject()
        }
    }

    val (icon, title, buttonLabel) = when (actionType) {
        "SET_ALARM" -> Triple(
            Icons.Filled.Alarm,
            "Alarm at %02d:%02d • %s".format(
                params.optInt("hour", 7),
                params.optInt("minute", 0),
                params.optString("label", "Alarm")
            ),
            "Confirm Alarm"
        )
        "CREATE_REMINDER" -> Triple(
            Icons.Filled.NotificationsActive,
            "Reminder: ${params.optString("title", "Task")}",
            "Schedule Reminder"
        )
        "CREATE_NOTE" -> Triple(
            Icons.Filled.BookmarkAdded,
            "Note: ${params.optString("title", "Personal Note")}",
            "Save Note"
        )
        "DRAFT_SMS" -> Triple(
            Icons.Filled.Sms,
            "SMS Draft: ${params.optString("message").take(48)}",
            "Review & Open SMS"
        )
        "DIAL_CALL" -> Triple(
            Icons.Filled.Call,
            "Call ${params.optString("contactName").ifBlank { params.optString("phone", "Contact") }}",
            "Confirm & Open Dialer"
        )
        "CREATE_CALENDAR" -> Triple(
            Icons.Filled.Event,
            "Calendar: ${params.optString("title", "Event")}",
            "Open Calendar"
        )
        "WEB_SEARCH" -> Triple(
            Icons.Filled.Search,
            "Search: ${params.optString("query")}",
            "Open Search"
        )
        "OPEN_URL" -> Triple(
            Icons.Filled.Language,
            "Website: ${params.optString("url")}",
            "Open Website"
        )
        "OPEN_SETTINGS" -> Triple(
            Icons.Filled.Settings,
            "Device Settings (${params.optString("target", "main")})",
            "Open Settings"
        )
        "OPEN_APP" -> Triple(
            Icons.Filled.PlayArrow,
            "Launch ${params.optString("appName")}",
            "Open App"
        )
        "SHARE_TEXT" -> Triple(
            Icons.Filled.Share,
            "Share message",
            "Share"
        )
        "SAVE_MEMORY" -> Triple(
            Icons.Filled.Psychology,
            "Remember: ${params.optString("fact")}",
            "Approve & Save"
        )
        "READ_NOTIFICATIONS" -> Triple(
            Icons.Filled.NotificationsActive,
            "Read Recent Notifications",
            "Check Notifications"
        )
        else -> Triple(Icons.Filled.PlayArrow, actionType, "Confirm")
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
        modifier = Modifier
            .widthIn(max = 400.dp)
            .border(1.dp, ElectricBlue.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (executed) EmeraldSuccess else ElectricBlue
            )
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (executed) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = "Action confirmed",
                        tint = EmeraldSuccess,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Done",
                        style = MaterialTheme.typography.labelMedium,
                        color = EmeraldSuccess
                    )
                }
            } else {
                FilledTonalButton(
                    onClick = onConfirm,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = ElectricBlue,
                        contentColor = Color(0xFF06070D)
                    ),
                    modifier = Modifier.testTag("confirm_action_button")
                ) {
                    Text(buttonLabel, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun StreamingAiBubble(
    text: String,
    isWaitingFirstToken: Boolean
) {
    Surface(
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 6.dp, bottomEnd = 20.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .widthIn(max = 520.dp)
            .border(1.dp, LuminousPurple.copy(alpha = 0.6f), RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 6.dp, bottomEnd = 20.dp))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = if (isWaitingFirstToken) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
        )
    }
}
