package com.example.ui.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.actions.AndroidActionExecutor
import com.example.ai.GudduAiService
import com.example.ai.ParsedAssistantAction
import com.example.data.local.AssistantLanguage
import com.example.data.local.ChatHistoryRepository
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatSessionEntity
import com.example.data.local.SettingsRepository
import com.example.data.local.UserSettings
import com.example.data.local.VoiceGender
import com.example.data.remote.FirestoreRepository
import com.example.data.remote.MemoryCategory
import com.example.data.remote.NoteItem
import com.example.data.remote.TaskItem
import com.example.data.remote.TaskPriority
import com.example.data.remote.UserMemory
import com.example.data.remote.UserProfile
import com.example.service.CapturedNotification
import com.example.service.GudduNotificationListenerService
import com.example.service.ReminderWorker
import com.example.voice.VoiceAssistantManager
import com.example.voice.VoiceState
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONObject

private const val TAG = "GudduViewModel"
private const val STOP_TIMEOUT_MILLIS = 5000L

enum class OrbVisualState {
    IDLE,
    WAKE_STANDBY,
    LISTENING,
    PROCESSING,
    SPEAKING,
    PAUSED,
    ERROR
}

sealed interface CloudUiState<out T> {
    data object Loading : CloudUiState<Nothing>
    data class Success<T>(val data: T) : CloudUiState<T>
    data class Error(val message: String) : CloudUiState<Nothing>
}

@OptIn(ExperimentalCoroutinesApi::class)
class GudduViewModel(
    private val appContext: Context,
    private val currentUserId: String,
    private val firestoreRepo: FirestoreRepository,
    private val chatHistoryRepo: ChatHistoryRepository,
    private val settingsRepo: SettingsRepository,
    private val aiService: GudduAiService,
    val voiceManager: VoiceAssistantManager
) : ViewModel() {

    val settings: StateFlow<UserSettings> = settingsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UserSettings())

    private val _historySearchQuery = MutableStateFlow("")
    val historySearchQuery: StateFlow<String> = _historySearchQuery.asStateFlow()

    val chatSessions: StateFlow<List<ChatSessionEntity>> = _historySearchQuery
        .flatMapLatest { query ->
            chatHistoryRepo.searchSessions(currentUserId, query)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    private val _activeSessionId = MutableStateFlow<String?>(null)
    val activeSessionId: StateFlow<String?> = _activeSessionId.asStateFlow()

    val activeMessages: StateFlow<List<ChatMessageEntity>> = _activeSessionId
        .flatMapLatest { sessionId ->
            if (sessionId == null) flowOf(emptyList())
            else chatHistoryRepo.observeMessages(sessionId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val profileState: StateFlow<CloudUiState<UserProfile?>> =
        firestoreRepo.observeProfile(currentUserId)
            .toCloudUiState("Failed to load profile")

    val memoriesState: StateFlow<CloudUiState<List<UserMemory>>> =
        firestoreRepo.observeMemories(currentUserId)
            .toCloudUiState("Failed to load memories")

    val notesState: StateFlow<CloudUiState<List<NoteItem>>> =
        firestoreRepo.observeNotes(currentUserId)
            .toCloudUiState("Failed to load notes")

    val tasksState: StateFlow<CloudUiState<List<TaskItem>>> =
        firestoreRepo.observeTasks(currentUserId)
            .toCloudUiState("Failed to load tasks")

    val capturedNotifications: StateFlow<List<CapturedNotification>> =
        GudduNotificationListenerService.recentNotifications

    private val _isProcessingAi = MutableStateFlow(false)
    val isProcessingAi: StateFlow<Boolean> = _isProcessingAi.asStateFlow()

    private val _streamingReply = MutableStateFlow("")
    val streamingReply: StateFlow<String> = _streamingReply.asStateFlow()

    private val _aiError = MutableStateFlow<String?>(null)
    val aiError: StateFlow<String?> = _aiError.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _attachedBitmap = MutableStateFlow<Bitmap?>(null)
    val attachedBitmap: StateFlow<Bitmap?> = _attachedBitmap.asStateFlow()

    val orbVisualState: StateFlow<OrbVisualState> = combine(
        _isProcessingAi,
        _aiError,
        voiceManager.voiceState,
        voiceManager.voiceError
    ) { processing, aiErr, voiceState, voiceErr ->
        when {
            processing -> OrbVisualState.PROCESSING
            voiceState == VoiceState.LISTENING -> OrbVisualState.LISTENING
            voiceState == VoiceState.WAKE_STANDBY -> OrbVisualState.WAKE_STANDBY
            voiceState == VoiceState.SPEAKING -> OrbVisualState.SPEAKING
            voiceState == VoiceState.PAUSED -> OrbVisualState.PAUSED
            aiErr != null || voiceErr != null -> OrbVisualState.ERROR
            else -> OrbVisualState.IDLE
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), OrbVisualState.IDLE)

    init {
        viewModelScope.launch {
            settings.collect { current ->
                voiceManager.updateSettings(current)
            }
        }
        viewModelScope.launch {
            val user = Firebase.auth.currentUser
            firestoreRepo.ensureUserProfile(
                displayName = user?.displayName ?: "Guddu User",
                email = user?.email,
                preferredLanguage = settings.value.language.code
            )
        }
        viewModelScope.launch {
            chatSessions.collect { sessions ->
                if (_activeSessionId.value == null && sessions.isNotEmpty()) {
                    _activeSessionId.value = sessions.first().id
                }
            }
        }
    }

    private fun <T> Flow<T>.toCloudUiState(fallbackError: String): StateFlow<CloudUiState<T>> =
        this.map<T, CloudUiState<T>> { CloudUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, fallbackError, rootError)
                emit(CloudUiState.Error(rootError.localizedMessage ?: fallbackError))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = CloudUiState.Loading
            )

    fun startNewChat() {
        viewModelScope.launch {
            val lang = settings.value.language
            val defaultTitle = if (lang == AssistantLanguage.HINDI) "नई बातचीत" else "New Conversation"
            val created = chatHistoryRepo.createSession(
                userId = currentUserId,
                title = defaultTitle,
                languageCode = lang.code
            )
            _activeSessionId.value = created.id
            _aiError.value = null
            _streamingReply.value = ""
        }
    }

    fun selectSession(sessionId: String) {
        _activeSessionId.value = sessionId
        _aiError.value = null
        _streamingReply.value = ""
    }

    fun renameSession(sessionId: String, newTitle: String) {
        viewModelScope.launch {
            chatHistoryRepo.renameSession(sessionId, newTitle)
        }
    }

    fun deleteSession(sessionId: String) {
        viewModelScope.launch {
            val wasActive = _activeSessionId.value == sessionId
            chatHistoryRepo.deleteSession(sessionId)
            if (wasActive) {
                val remaining = chatSessions.value.filterNot { it.id == sessionId }
                _activeSessionId.value = remaining.firstOrNull()?.id
            }
            _statusBanner.value = "Conversation deleted locally."
        }
    }

    fun clearAllLocalChats() {
        viewModelScope.launch {
            chatHistoryRepo.deleteAllSessions(currentUserId)
            _activeSessionId.value = null
            _statusBanner.value = "All local conversation history cleared."
        }
    }

    fun updateHistorySearchQuery(query: String) {
        _historySearchQuery.value = query
    }

    fun attachImageFromUri(uri: Uri) {
        viewModelScope.launch {
            try {
                val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val source = ImageDecoder.createSource(appContext.contentResolver, uri)
                    ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                        decoder.isMutableRequired = false
                    }
                } else {
                    @Suppress("DEPRECATION")
                    MediaStore.Images.Media.getBitmap(appContext.contentResolver, uri)
                }
                _attachedBitmap.value = bitmap
            } catch (e: Exception) {
                _aiError.value = "Could not load selected image: ${e.localizedMessage}"
            }
        }
    }

    fun clearAttachedImage() {
        _attachedBitmap.value = null
    }

    fun sendPrompt(rawPrompt: String) {
        val prompt = rawPrompt.trim()
        val image = _attachedBitmap.value
        if (prompt.isBlank() && image == null) return
        val effectivePrompt = prompt.ifBlank { "Please analyze this image and explain what you see." }

        _aiError.value = null
        voiceManager.clearError()
        voiceManager.stopSpeaking()

        viewModelScope.launch {
            val currentSettings = settings.value
            val sessionId = _activeSessionId.value ?: run {
                val created = chatHistoryRepo.createSession(
                    userId = currentUserId,
                    title = effectivePrompt.take(42),
                    languageCode = currentSettings.language.code
                )
                _activeSessionId.value = created.id
                created.id
            }

            val priorMessages = chatHistoryRepo.getMessagesOnce(sessionId)
            val displayPrompt = if (image != null) "[Image Attached]\n$effectivePrompt" else effectivePrompt

            chatHistoryRepo.appendMessage(
                sessionId = sessionId,
                userId = currentUserId,
                role = "USER",
                content = displayPrompt,
                languageCode = currentSettings.language.code
            )
            _attachedBitmap.value = null
            _isProcessingAi.value = true
            _streamingReply.value = ""

            try {
                val memories = (memoriesState.value as? CloudUiState.Success)?.data.orEmpty()
                val replyResult = aiService.streamReply(
                    history = priorMessages,
                    userPrompt = effectivePrompt,
                    attachedImage = image,
                    language = currentSettings.language,
                    autoDetectLanguage = currentSettings.autoDetectLanguage,
                    memories = memories,
                    onPartialText = { partial ->
                        _streamingReply.value = partial
                    }
                )

                val finalText = replyResult.displayText.ifBlank {
                    "I received your request, but the model returned an empty response."
                }

                chatHistoryRepo.appendMessage(
                    sessionId = sessionId,
                    userId = currentUserId,
                    role = "MODEL",
                    content = finalText,
                    languageCode = currentSettings.language.code,
                    actionType = replyResult.action?.type,
                    actionPayloadJson = replyResult.action?.rawJson
                )

                firestoreRepo.incrementAiPromptCount()
                _streamingReply.value = ""
                _isProcessingAi.value = false

                if (currentSettings.voiceResponsesEnabled) {
                    voiceManager.speak(finalText)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI request timed out", e)
                _isProcessingAi.value = false
                _streamingReply.value = ""
                _aiError.value = "Guddu AI timed out. Please check your internet connection and try again."
            } catch (e: CancellationException) {
                _isProcessingAi.value = false
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI request failed", e)
                _isProcessingAi.value = false
                _streamingReply.value = ""
                _aiError.value = e.localizedMessage ?: "Unable to reach Guddu AI right now."
            }
        }
    }

    fun startVoiceListening(wakeStandby: Boolean = false) {
        _aiError.value = null
        voiceManager.clearError()
        voiceManager.startListening(
            language = settings.value.language,
            wakeStandby = wakeStandby,
            onQueryReady = { spokenText ->
                sendPrompt(spokenText)
            }
        )
    }

    fun stopVoiceListening() {
        voiceManager.stopListening()
    }

    fun executeMessageAction(message: ChatMessageEntity) {
        val actionType = message.actionType ?: return
        val payloadJson = message.actionPayloadJson ?: return
        val params = try {
            JSONObject(payloadJson)
        } catch (_: Exception) {
            _statusBanner.value = "Invalid action payload."
            return
        }

        viewModelScope.launch {
            var markDone = true
            when (actionType) {
                "SET_ALARM" -> {
                    val hour = params.optInt("hour", 7)
                    val minute = params.optInt("minute", 0)
                    val label = params.optString("label", "Guddu AI Alarm")
                    val res = AndroidActionExecutor.setAlarm(appContext, hour, minute, label)
                    _statusBanner.value = res.message
                    markDone = res.success
                }
                "DIAL_CALL" -> {
                    val phone = params.optString("phone", "")
                    val res = AndroidActionExecutor.dialPhone(appContext, phone)
                    _statusBanner.value = res.message
                    markDone = res.success
                }
                "DRAFT_SMS" -> {
                    val phone = params.optString("phone", "")
                    val msg = params.optString("message", "")
                    val res = AndroidActionExecutor.draftSms(appContext, phone, msg)
                    _statusBanner.value = res.message
                    markDone = res.success
                }
                "CREATE_CALENDAR" -> {
                    val title = params.optString("title", "Guddu AI Event")
                    val desc = params.optString("description", "")
                    val res = AndroidActionExecutor.createCalendarEvent(appContext, title, desc)
                    _statusBanner.value = res.message
                    markDone = res.success
                }
                "WEB_SEARCH" -> {
                    val query = params.optString("query", "")
                    val res = AndroidActionExecutor.searchWeb(appContext, query)
                    _statusBanner.value = res.message
                    markDone = res.success
                }
                "OPEN_URL" -> {
                    val url = params.optString("url", "")
                    val res = AndroidActionExecutor.openUrl(appContext, url)
                    _statusBanner.value = res.message
                    markDone = res.success
                }
                "OPEN_SETTINGS" -> {
                    val target = params.optString("target", "main")
                    val res = AndroidActionExecutor.openSettings(appContext, target)
                    _statusBanner.value = res.message
                    markDone = res.success
                }
                "OPEN_APP" -> {
                    val appName = params.optString("appName", "")
                    val res = AndroidActionExecutor.openInstalledApp(appContext, appName)
                    _statusBanner.value = res.message
                    markDone = res.success
                }
                "SHARE_TEXT" -> {
                    val text = params.optString("text", message.content)
                    val res = AndroidActionExecutor.shareText(appContext, text)
                    _statusBanner.value = res.message
                    markDone = res.success
                }
                "CREATE_NOTE" -> {
                    val title = params.optString("title", "Guddu Note")
                    val content = params.optString("content", message.content)
                    val res = firestoreRepo.addNote(
                        title = title,
                        content = content,
                        languageTag = settings.value.language.code
                    )
                    _statusBanner.value = if (res.isSuccess) "Saved to Personal Notes." else res.exceptionOrNull()?.localizedMessage
                    markDone = res.isSuccess
                }
                "CREATE_REMINDER" -> {
                    val title = params.optString("title", "Reminder")
                    val delayMinutes = params.optLong("delayMinutes", 15L).coerceAtLeast(1L)
                    val priority = TaskPriority.fromRaw(params.optString("priority", "MEDIUM"))
                    val dueAtMillis = System.currentTimeMillis() + delayMinutes * 60_000L
                    val res = firestoreRepo.addTask(
                        title = title,
                        details = "Scheduled via Guddu AI ($delayMinutes min)",
                        dueAtMillis = dueAtMillis,
                        priority = priority
                    )
                    res.onSuccess { taskId ->
                        ReminderWorker.scheduleReminder(
                            context = appContext,
                            taskId = taskId,
                            title = title,
                            details = "Reminder from Guddu AI",
                            delayMillis = delayMinutes * 60_000L
                        )
                    }
                    _statusBanner.value = if (res.isSuccess) "Reminder scheduled for $delayMinutes min from now." else res.exceptionOrNull()?.localizedMessage
                    markDone = res.isSuccess
                }
                "SAVE_MEMORY" -> {
                    val fact = params.optString("fact", "")
                    val cat = MemoryCategory.fromRaw(params.optString("category", "PREFERENCE"))
                    val res = firestoreRepo.addMemory(fact, cat)
                    _statusBanner.value = if (res.isSuccess) "Saved to Guddu Memory." else res.exceptionOrNull()?.localizedMessage
                    markDone = res.isSuccess
                }
                "READ_NOTIFICATIONS" -> {
                    if (!GudduNotificationListenerService.isPermissionGranted(appContext)) {
                        AndroidActionExecutor.openSettings(appContext, "notifications")
                        _statusBanner.value = "Grant Notification Access in Android Settings to read notifications."
                        markDone = false
                    } else {
                        val notifs = capturedNotifications.value
                        if (notifs.isEmpty()) {
                            _statusBanner.value = "No recent notifications captured yet."
                        } else {
                            val summary = notifs.take(5).joinToString("; ") { "${it.title}: ${it.text}" }
                            sendPrompt("Summarize these notifications concisely for me: $summary")
                        }
                    }
                }
            }
            if (markDone) {
                chatHistoryRepo.markActionExecuted(message.id)
            }
        }
    }

    // Productivity Actions
    fun addNote(title: String, content: String) {
        viewModelScope.launch {
            val res = firestoreRepo.addNote(title, content, settings.value.language.code)
            _statusBanner.value = if (res.isSuccess) "Note saved." else res.exceptionOrNull()?.localizedMessage
        }
    }

    fun toggleNotePinned(note: NoteItem) {
        viewModelScope.launch {
            firestoreRepo.updateNote(note.id, note.title, note.content, !note.pinned)
        }
    }

    fun deleteNote(noteId: String) {
        viewModelScope.launch {
            firestoreRepo.deleteNote(noteId)
        }
    }

    fun addTask(title: String, details: String, delayMinutes: Long?, priority: TaskPriority) {
        viewModelScope.launch {
            val dueMillis = delayMinutes?.let { System.currentTimeMillis() + it * 60_000L }
            val res = firestoreRepo.addTask(title, details, dueMillis, priority)
            res.onSuccess { taskId ->
                if (delayMinutes != null && delayMinutes > 0L) {
                    ReminderWorker.scheduleReminder(
                        context = appContext,
                        taskId = taskId,
                        title = title,
                        details = details,
                        delayMillis = delayMinutes * 60_000L
                    )
                }
            }
            _statusBanner.value = if (res.isSuccess) {
                if (delayMinutes != null) "Reminder scheduled." else "Task added."
            } else {
                res.exceptionOrNull()?.localizedMessage
            }
        }
    }

    fun toggleTaskCompleted(task: TaskItem) {
        viewModelScope.launch {
            val newState = !task.completed
            firestoreRepo.toggleTaskCompleted(task.id, newState)
            if (newState) {
                ReminderWorker.cancelReminder(appContext, task.id)
            }
        }
    }

    fun deleteTask(taskId: String) {
        viewModelScope.launch {
            ReminderWorker.cancelReminder(appContext, taskId)
            firestoreRepo.deleteTask(taskId)
        }
    }

    // Memory & Profile Actions
    fun addMemory(fact: String, category: MemoryCategory) {
        viewModelScope.launch {
            val res = firestoreRepo.addMemory(fact, category)
            _statusBanner.value = if (res.isSuccess) "Memory saved." else res.exceptionOrNull()?.localizedMessage
        }
    }

    fun deleteMemory(memoryId: String) {
        viewModelScope.launch {
            firestoreRepo.deleteMemory(memoryId)
        }
    }

    fun updateDisplayName(name: String) {
        viewModelScope.launch {
            val res = firestoreRepo.updateDisplayName(name)
            _statusBanner.value = if (res.isSuccess) "Profile updated." else res.exceptionOrNull()?.localizedMessage
        }
    }

    // Settings
    fun setLanguage(language: AssistantLanguage) {
        viewModelScope.launch {
            settingsRepo.setLanguage(language)
            firestoreRepo.updatePreferredLanguage(language.code)
        }
    }

    fun setVoiceGender(gender: VoiceGender) {
        viewModelScope.launch { settingsRepo.setVoiceGender(gender) }
    }

    fun setVoiceResponsesEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepo.setVoiceResponsesEnabled(enabled)
            if (!enabled) voiceManager.stopSpeaking()
        }
    }

    fun setSpeechRate(rate: Float) {
        viewModelScope.launch { settingsRepo.setSpeechRate(rate) }
    }

    fun setSpeechPitch(pitch: Float) {
        viewModelScope.launch { settingsRepo.setSpeechPitch(pitch) }
    }

    fun setWakeWordEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setWakeWordEnabled(enabled) }
    }

    fun setHandsFreeMode(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setHandsFreeMode(enabled) }
    }

    fun setDarkTheme(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setDarkTheme(enabled) }
    }

    fun setAutoDetectLanguage(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setAutoDetectLanguage(enabled) }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun clearAiError() {
        _aiError.value = null
        voiceManager.clearError()
    }

    fun deleteAccountAndAllData(onComplete: () -> Unit) {
        viewModelScope.launch {
            voiceManager.stopListening()
            voiceManager.stopSpeaking()
            chatHistoryRepo.deleteAllSessions(currentUserId)
            firestoreRepo.deleteAllUserCloudData()
            try {
                Firebase.auth.currentUser?.delete()
            } catch (_: Exception) {
                // Re-auth may be required for auth deletion; local + cloud data already removed.
            }
            onComplete()
        }
    }

    override fun onCleared() {
        super.onCleared()
        voiceManager.destroy()
    }
}
