package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.BuildConfig
import com.example.auth.signOut
import com.example.data.local.AssistantLanguage
import com.example.data.local.VoiceGender
import com.example.data.remote.MemoryCategory
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.LuminousPurple
import com.example.ui.viewmodel.CloudUiState
import com.example.ui.viewmodel.GudduViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

@Composable
fun ProfileSettingsScreen(
    viewModel: GudduViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val currentUser = Firebase.auth.currentUser

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val memoriesState by viewModel.memoriesState.collectAsStateWithLifecycle()
    val ttsAvailable by viewModel.voiceManager.ttsAvailable.collectAsStateWithLifecycle()

    var showEditNameDialog by remember { mutableStateOf(false) }
    var editedName by remember { mutableStateOf("") }
    var showAddMemoryDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showTermsDialog by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }

    val profile = (profileState as? CloudUiState.Success)?.data
    val memories = (memoriesState as? CloudUiState.Success)?.data.orEmpty()

    if (showEditNameDialog) {
        AlertDialog(
            onDismissRequest = { showEditNameDialog = false },
            title = { Text("Edit Display Name") },
            text = {
                OutlinedTextField(
                    value = editedName,
                    onValueChange = { editedName = it },
                    singleLine = true,
                    label = { Text("Display Name") }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (editedName.isNotBlank()) {
                            viewModel.updateDisplayName(editedName)
                        }
                        showEditNameDialog = false
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showEditNameDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showAddMemoryDialog) {
        var fact by remember { mutableStateOf("") }
        var category by remember { mutableStateOf(MemoryCategory.PREFERENCE) }
        AlertDialog(
            onDismissRequest = { showAddMemoryDialog = false },
            title = { Text("Add User-Approved Memory") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = fact,
                        onValueChange = { fact = it },
                        label = { Text("What should Guddu remember?") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(MemoryCategory.entries) { cat ->
                            AssistChip(
                                onClick = { category = cat },
                                label = {
                                    Text(
                                        text = cat.label,
                                        color = if (category == cat) ElectricBlue else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (fact.isNotBlank()) viewModel.addMemory(fact, category)
                        showAddMemoryDialog = false
                    },
                    enabled = fact.isNotBlank()
                ) { Text("Remember") }
            },
            dismissButton = {
                TextButton(onClick = { showAddMemoryDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("Guddu AI Privacy Policy") },
            text = {
                Text(
                    "1. Microphone Usage: Guddu AI accesses the microphone only when you tap the mic or enable foreground \"Hey Guddu\" wake-word mode. No hidden background recording occurs.\n\n" +
                        "2. Local Conversation History: Chat threads are stored locally on your device in Room SQLite and can be deleted individually or cleared at any time.\n\n" +
                        "3. Cloud Data & AI: Notes, reminders, and user-approved memories are stored securely under your Google account in Firebase Firestore. AI prompts are processed via Firebase AI Logic without exposing API keys in the app.\n\n" +
                        "4. Device Actions: Calls, SMS drafts, alarms, and notifications always require your explicit confirmation or Android system permissions."
                )
            },
            confirmButton = {
                Button(onClick = { showPrivacyDialog = false }) { Text("Close") }
            }
        )
    }

    if (showTermsDialog) {
        AlertDialog(
            onDismissRequest = { showTermsDialog = false },
            title = { Text("Terms & Conditions") },
            text = {
                Text(
                    "Guddu AI provides informational, productivity, and multilingual conversational assistance powered by Gemini via Firebase AI Logic. " +
                        "Always verify critical medical, legal, financial, or emergency information independently. " +
                        "You remain in control of your local chat history, cloud notes/tasks, and account deletion at all times."
                )
            },
            confirmButton = {
                Button(onClick = { showTermsDialog = false }) { Text("I Understand") }
            }
        )
    }

    if (showDeleteAccountDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteAccountDialog = false },
            title = { Text("Delete Account & All Data?") },
            text = {
                Text("This permanently deletes your cloud profile, notes, reminders, memories, and all local chat sessions on this device.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteAccountDialog = false
                        viewModel.deleteAccountAndAllData {
                            signOut(credentialManager, scope)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete Everything")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAccountDialog = false }) { Text("Cancel") }
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .align(Alignment.Center),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text(
                    text = "Profile & Settings",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            // Profile Card + AI Usage Stats
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        if (currentUser?.photoUrl != null) {
                            AsyncImage(
                                model = currentUser.photoUrl,
                                contentDescription = "Profile photo",
                                modifier = Modifier
                                    .size(58.dp)
                                    .clip(CircleShape),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Surface(
                                shape = CircleShape,
                                color = ElectricBlue.copy(alpha = 0.18f),
                                modifier = Modifier.size(58.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Filled.Person, null, tint = ElectricBlue)
                                }
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = profile?.displayName ?: currentUser?.displayName ?: "Guddu User",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = currentUser?.email ?: "",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "AI Prompts Used: ${profile?.aiPromptCount ?: 0}",
                                style = MaterialTheme.typography.labelMedium,
                                color = ElectricBlue
                            )
                        }

                        IconButton(onClick = {
                            editedName = profile?.displayName ?: currentUser?.displayName.orEmpty()
                            showEditNameDialog = true
                        }) {
                            Icon(Icons.Filled.Edit, "Edit profile name")
                        }
                    }
                }
            }

            // Voice & Language Section
            item {
                SettingsSectionCard(title = "Voice & Multilingual Intelligence") {
                    Text("Response Language", style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(AssistantLanguage.entries) { lang ->
                            val selected = settings.language == lang
                            AssistChip(
                                onClick = { viewModel.setLanguage(lang) },
                                label = {
                                    Text(
                                        text = "${lang.displayName} (${lang.nativeLabel})",
                                        color = if (selected) ElectricBlue else MaterialTheme.colorScheme.onSurface,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-Detect Spoken/Typed Language", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Respond in the same language you speak or type",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.autoDetectLanguage,
                            onCheckedChange = { viewModel.setAutoDetectLanguage(it) }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Voice Responses (TTS)", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = if (ttsAvailable) "Read Guddu replies aloud automatically" else "TTS engine unavailable on this device",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.voiceResponsesEnabled,
                            onCheckedChange = { viewModel.setVoiceResponsesEnabled(it) }
                        )
                    }

                    Text("Voice Style", style = MaterialTheme.typography.labelLarge)
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        VoiceGender.entries.forEachIndexed { idx, gender ->
                            SegmentedButton(
                                selected = settings.voiceGender == gender,
                                onClick = { viewModel.setVoiceGender(gender) },
                                shape = SegmentedButtonDefaults.itemShape(idx, VoiceGender.entries.size)
                            ) {
                                Text(gender.label)
                            }
                        }
                    }

                    Text(
                        text = "Speaking Speed: ${"%.2f".format(settings.speechRate)}x",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Slider(
                        value = settings.speechRate,
                        onValueChange = { viewModel.setSpeechRate(it) },
                        valueRange = 0.6f..1.8f
                    )

                    Text(
                        text = "Voice Pitch: ${"%.2f".format(settings.speechPitch)}x",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Slider(
                        value = settings.speechPitch,
                        onValueChange = { viewModel.setSpeechPitch(it) },
                        valueRange = 0.6f..1.5f
                    )

                    OutlinedButton(
                        onClick = {
                            val testText = when (settings.language) {
                                AssistantLanguage.HINDI -> "नमस्ते! मैं गुड्डू एआई हूँ, आपकी मदद के लिए तैयार हूँ।"
                                AssistantLanguage.MARATHI -> "नमस्कार! मी गुड्डू एआय आहे, तुमच्या मदतीसाठी तयार आहे."
                                else -> "Hello! I am Guddu AI, ready to help you."
                            }
                            viewModel.voiceManager.speak(testText)
                        }
                    ) {
                        Icon(Icons.Filled.RecordVoiceOver, null, Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text("Test Voice")
                    }
                }
            }

            // Wake Word & Appearance
            item {
                SettingsSectionCard(title = "Hands-Free & Appearance") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Foreground \"Hey Guddu\" Wake Mode", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Listens only while Guddu AI is open on screen (conserves battery & respects Android background mic limits).",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.wakeWordEnabled,
                            onCheckedChange = { viewModel.setWakeWordEnabled(it) }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Futuristic Dark Theme", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Toggle between deep black glowing dark mode and crisp light mode",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.darkTheme,
                            onCheckedChange = { viewModel.setDarkTheme(it) },
                            modifier = Modifier.testTag("dark_theme_switch")
                        )
                    }
                }
            }

            // User-Approved Memories
            item {
                SettingsSectionCard(title = "Approved AI Memories (${memories.size})") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Preferences & facts you approved Guddu to remember",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { showAddMemoryDialog = true }) {
                            Icon(Icons.Filled.Add, "Add memory", tint = ElectricBlue)
                        }
                    }

                    if (memories.isEmpty()) {
                        Text(
                            text = "No memories saved yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        memories.forEach { mem ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Filled.Psychology, null, tint = LuminousPurple, modifier = Modifier.size(18.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(mem.fact, style = MaterialTheme.typography.bodyMedium)
                                    Text(mem.category, style = MaterialTheme.typography.labelSmall, color = ElectricBlue)
                                }
                                IconButton(onClick = { viewModel.deleteMemory(mem.id) }) {
                                    Icon(Icons.Filled.DeleteOutline, "Delete memory", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }

            // Privacy, Legal & Account Actions
            item {
                SettingsSectionCard(title = "Privacy, Account & App Info") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showPrivacyDialog = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Security, null, Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Privacy Policy")
                        }
                        OutlinedButton(
                            onClick = { showTermsDialog = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Policy, null, Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Terms")
                        }
                    }

                    OutlinedButton(
                        onClick = { viewModel.clearAllLocalChats() },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Clear All Local Conversation History")
                    }

                    OutlinedButton(
                        onClick = { signOut(credentialManager, scope) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, null, Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text("Sign Out")
                    }

                    Button(
                        onClick = { showDeleteAccountDialog = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.16f),
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.DeleteForever, null, Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text("Delete Account & All Data")
                    }

                    Text(
                        text = "Guddu AI • Version ${BuildConfig.VERSION_NAME} (${BuildConfig.APPLICATION_ID})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = ElectricBlue
            )
            content()
        }
    }
}
