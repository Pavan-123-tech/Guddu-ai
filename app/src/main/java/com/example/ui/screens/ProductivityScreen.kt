package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.actions.AndroidActionExecutor
import com.example.data.remote.NoteItem
import com.example.data.remote.TaskItem
import com.example.data.remote.TaskPriority
import com.example.service.GudduNotificationListenerService
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.LuminousPurple
import com.example.ui.viewmodel.CloudUiState
import com.example.ui.viewmodel.GudduViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ProductivityScreen(
    viewModel: GudduViewModel,
    onAskGuddu: (String) -> Unit
) {
    val context = LocalContext.current
    val tasksState by viewModel.tasksState.collectAsStateWithLifecycle()
    val notesState by viewModel.notesState.collectAsStateWithLifecycle()
    val capturedNotifications by viewModel.capturedNotifications.collectAsStateWithLifecycle()

    var selectedSegment by remember { mutableIntStateOf(0) } // 0 = Tasks, 1 = Notes, 2 = Actions & Alerts
    var showAddTaskDialog by remember { mutableStateOf(false) }
    var showAddNoteDialog by remember { mutableStateOf(false) }
    var actionFeedback by remember { mutableStateOf<String?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }

    if (showAddTaskDialog) {
        AddTaskDialog(
            onDismiss = { showAddTaskDialog = false },
            onSave = { title, details, delayMins, priority ->
                if (delayMins != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val granted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                    if (!granted) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
                viewModel.addTask(title, details, delayMins, priority)
                showAddTaskDialog = false
            }
        )
    }

    if (showAddNoteDialog) {
        AddNoteDialog(
            onDismiss = { showAddNoteDialog = false },
            onSave = { title, content ->
                viewModel.addNote(title, content)
                showAddNoteDialog = false
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .align(Alignment.Center)
                .padding(horizontal = 16.dp)
        ) {
            Text(
                text = "Workspace & Phone Actions",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 14.dp, bottom = 10.dp)
            )

            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
            ) {
                listOf("Tasks", "Notes", "Actions").forEachIndexed { index, label ->
                    SegmentedButton(
                        selected = selectedSegment == index,
                        onClick = { selectedSegment = index },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = 3),
                        modifier = Modifier.testTag("workspace_tab_$index")
                    ) {
                        Text(label, maxLines = 1)
                    }
                }
            }

            if (actionFeedback != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ElectricBlue.copy(alpha = 0.14f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                ) {
                    Text(
                        text = actionFeedback.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = ElectricBlue,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            when (selectedSegment) {
                0 -> TasksTabContent(
                    state = tasksState,
                    onToggle = { viewModel.toggleTaskCompleted(it) },
                    onDelete = { viewModel.deleteTask(it.id) }
                )
                1 -> NotesTabContent(
                    state = notesState,
                    onTogglePin = { viewModel.toggleNotePinned(it) },
                    onDelete = { viewModel.deleteNote(it.id) }
                )
                else -> DeviceActionsTabContent(
                    capturedNotifications = capturedNotifications,
                    onExecuteShortcut = { result -> actionFeedback = result },
                    onSummarizeNotifications = { summaryPrompt -> onAskGuddu(summaryPrompt) }
                )
            }
        }

        if (selectedSegment == 0 || selectedSegment == 1) {
            FloatingActionButton(
                onClick = {
                    if (selectedSegment == 0) showAddTaskDialog = true else showAddNoteDialog = true
                },
                containerColor = ElectricBlue,
                contentColor = Color(0xFF06070D),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(18.dp)
                    .testTag("workspace_add_fab")
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = if (selectedSegment == 0) "Add task or reminder" else "Add personal note"
                )
            }
        }
    }
}

@Composable
private fun TasksTabContent(
    state: CloudUiState<List<TaskItem>>,
    onToggle: (TaskItem) -> Unit,
    onDelete: (TaskItem) -> Unit
) {
    when (state) {
        is CloudUiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = ElectricBlue)
        }
        is CloudUiState.Error -> Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = state.message,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(16.dp)
            )
        }
        is CloudUiState.Success -> {
            val tasks = state.data
            if (tasks.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "No tasks or reminders yet. Tap + or ask Guddu to remind you.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                val timeFmt = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(tasks, key = { it.id }) { task ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                IconButton(
                                    onClick = { onToggle(task) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = if (task.completed) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                                        contentDescription = if (task.completed) "Completed" else "Mark completed",
                                        tint = if (task.completed) EmeraldSuccess else ElectricBlue
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = task.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        textDecoration = if (task.completed) TextDecoration.LineThrough else TextDecoration.None
                                    )
                                    if (!task.details.isNullOrBlank()) {
                                        Text(
                                            text = task.details,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    val dueLabel = task.dueAtMillis?.let { "Due: ${timeFmt.format(Date(it))}" }
                                    Text(
                                        text = listOfNotNull("Priority: ${task.priority}", dueLabel).joinToString(" • "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ElectricBlue
                                    )
                                }
                                IconButton(
                                    onClick = { onDelete(task) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = "Delete task",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NotesTabContent(
    state: CloudUiState<List<NoteItem>>,
    onTogglePin: (NoteItem) -> Unit,
    onDelete: (NoteItem) -> Unit
) {
    when (state) {
        is CloudUiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = ElectricBlue)
        }
        is CloudUiState.Error -> Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = state.message,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(16.dp)
            )
        }
        is CloudUiState.Success -> {
            val notes = state.data
            if (notes.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "No personal notes yet. Tap + or dictate a note to Guddu.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(notes, key = { it.id }) { note ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    width = if (note.pinned) 1.5.dp else 1.dp,
                                    color = if (note.pinned) LuminousPurple else MaterialTheme.colorScheme.outline,
                                    shape = RoundedCornerShape(16.dp)
                                )
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = note.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Row {
                                        IconButton(onClick = { onTogglePin(note) }) {
                                            Icon(
                                                imageVector = if (note.pinned) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                                                contentDescription = if (note.pinned) "Unpin note" else "Pin note",
                                                tint = if (note.pinned) LuminousPurple else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(onClick = { onDelete(note) }) {
                                            Icon(
                                                imageVector = Icons.Filled.DeleteOutline,
                                                contentDescription = "Delete note",
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                }
                                if (note.content.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = note.content,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceActionsTabContent(
    capturedNotifications: List<com.example.service.CapturedNotification>,
    onExecuteShortcut: (String) -> Unit,
    onSummarizeNotifications: (String) -> Unit
) {
    val context = LocalContext.current
    val notifAccessGranted = GudduNotificationListenerService.isPermissionGranted(context)

    LazyColumn(
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "Official Android Quick Actions",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    AssistChip(
                        onClick = {
                            onExecuteShortcut(AndroidActionExecutor.setAlarm(context, 7, 0, "Guddu Alarm").message)
                        },
                        label = { Text("7:00 AM Alarm") },
                        leadingIcon = { Icon(Icons.Filled.Alarm, null, Modifier.size(18.dp)) }
                    )
                }
                item {
                    AssistChip(
                        onClick = {
                            onExecuteShortcut(AndroidActionExecutor.createCalendarEvent(context, "Guddu Planning", "").message)
                        },
                        label = { Text("Calendar Event") },
                        leadingIcon = { Icon(Icons.Filled.Event, null, Modifier.size(18.dp)) }
                    )
                }
                item {
                    AssistChip(
                        onClick = {
                            onExecuteShortcut(AndroidActionExecutor.openContacts(context).message)
                        },
                        label = { Text("Contacts") },
                        leadingIcon = { Icon(Icons.Filled.Contacts, null, Modifier.size(18.dp)) }
                    )
                }
                item {
                    AssistChip(
                        onClick = {
                            onExecuteShortcut(AndroidActionExecutor.openSettings(context, "main").message)
                        },
                        label = { Text("Device Settings") },
                        leadingIcon = { Icon(Icons.Filled.Settings, null, Modifier.size(18.dp)) }
                    )
                }
                item {
                    AssistChip(
                        onClick = {
                            onExecuteShortcut(AndroidActionExecutor.searchWeb(context, "Weather today").message)
                        },
                        label = { Text("Web Search") },
                        leadingIcon = { Icon(Icons.Filled.Search, null, Modifier.size(18.dp)) }
                    )
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (notifAccessGranted) Icons.Filled.Notifications else Icons.Filled.NotificationsOff,
                            contentDescription = null,
                            tint = if (notifAccessGranted) EmeraldSuccess else LuminousPurple
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Notification Reader",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (notifAccessGranted) {
                                    "Enabled by you • ${capturedNotifications.size} recent notifications in memory"
                                } else {
                                    "Disabled • Guddu only reads notifications if you explicitly grant Android Notification Access."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                AndroidActionExecutor.openSettings(context, "notifications")
                            }
                        ) {
                            Text(if (notifAccessGranted) "Manage Access" else "Grant Notification Access")
                        }
                        if (notifAccessGranted && capturedNotifications.isNotEmpty()) {
                            Button(
                                onClick = {
                                    val summary = capturedNotifications.take(5).joinToString("; ") { "${it.title}: ${it.text}" }
                                    onSummarizeNotifications("Summarize these notifications for me: $summary")
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ElectricBlue,
                                    contentColor = Color(0xFF06070D)
                                )
                            ) {
                                Text("Summarize with AI", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        if (notifAccessGranted && capturedNotifications.isNotEmpty()) {
            items(capturedNotifications, key = { it.key }) { notif ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = notif.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (notif.text.isNotBlank()) {
                            Text(
                                text = notif.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddTaskDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, Long?, TaskPriority) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var details by remember { mutableStateOf("") }
    var delayChoice by remember { mutableStateOf<Long?>(15L) }
    var priority by remember { mutableStateOf(TaskPriority.MEDIUM) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Task / Reminder") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = details,
                    onValueChange = { details = it },
                    label = { Text("Details (optional)") },
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Reminder Notification", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val options = listOf(null to "None", 5L to "5m", 15L to "15m", 60L to "1h")
                    items(options) { (mins, label) ->
                        AssistChip(
                            onClick = { delayChoice = mins },
                            label = {
                                Text(
                                    text = label,
                                    fontWeight = if (delayChoice == mins) FontWeight.Bold else FontWeight.Normal,
                                    color = if (delayChoice == mins) ElectricBlue else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        )
                    }
                }
                Text("Priority", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TaskPriority.entries.forEach { p ->
                        AssistChip(
                            onClick = { priority = p },
                            label = {
                                Text(
                                    text = p.label,
                                    color = if (priority == p) ElectricBlue else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (title.isNotBlank()) onSave(title, details, delayChoice, priority) },
                enabled = title.isNotBlank()
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun AddNoteDialog(
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Personal Note") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("Note Content") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { if (title.isNotBlank()) onSave(title, content) },
                enabled = title.isNotBlank()
            ) {
                Text("Save Note")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
