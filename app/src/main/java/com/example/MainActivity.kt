package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.room.Room
import com.example.ai.GudduAiService
import com.example.core.configureAppCheck
import com.example.data.local.ChatHistoryRepository
import com.example.data.local.GudduDatabase
import com.example.data.local.SettingsRepository
import com.example.data.remote.FirestoreRepository
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.ProductivityScreen
import com.example.ui.screens.ProfileSettingsScreen
import com.example.ui.screens.AssistantScreen
import com.example.ui.theme.GudduAiTheme
import com.example.ui.viewmodel.GudduViewModel
import com.example.voice.VoiceAssistantManager
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI, ViewModels, or Firebase calls
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            GudduRootApp()
        }
    }
}

@Composable
private fun GudduRootApp() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        GudduAiTheme(darkTheme = true) {
            AuthScreen(
                onAuthSuccess = { currentUser = Firebase.auth.currentUser }
            )
        }
    } else {
        val uid = user.uid
        key(uid) {
            val viewModel: GudduViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val firestore = FirebaseFirestore.getInstance(databaseId)
                        val roomDb = Room.databaseBuilder(
                            app,
                            GudduDatabase::class.java,
                            "guddu_local.db"
                        ).build()

                        GudduViewModel(
                            appContext = app,
                            currentUserId = uid,
                            firestoreRepo = FirestoreRepository(firestore),
                            chatHistoryRepo = ChatHistoryRepository(roomDb.chatDao()),
                            settingsRepo = SettingsRepository(app),
                            aiService = GudduAiService(),
                            voiceManager = VoiceAssistantManager(app)
                        )
                    }
                }
            )

            val settings by viewModel.settings.collectAsStateWithLifecycle()
            GudduAiTheme(darkTheme = settings.darkTheme) {
                GudduMainScaffold(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun GudduMainScaffold(viewModel: GudduViewModel) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val snackbarHostState = remember { SnackbarHostState() }
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()

    LaunchedEffect(statusBanner) {
        statusBanner?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    BackHandler(enabled = selectedTab != 0) {
        selectedTab = 0
    }

    val navItems = listOf(
        Triple("Assistant", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
        Triple("History", Icons.Filled.History, Icons.Outlined.History),
        Triple("Workspace", Icons.Filled.TaskAlt, Icons.Outlined.TaskAlt),
        Triple("Profile", Icons.Filled.Person, Icons.Outlined.Person)
    )

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                windowInsets = WindowInsets.navigationBars
            ) {
                navItems.forEachIndexed { index, (label, filledIcon, outlinedIcon) ->
                    val selected = selectedTab == index
                    NavigationBarItem(
                        selected = selected,
                        onClick = { selectedTab = index },
                        icon = {
                            Icon(
                                imageVector = if (selected) filledIcon else outlinedIcon,
                                contentDescription = label
                            )
                        },
                        label = { Text(label) },
                        modifier = Modifier.testTag("nav_tab_${label.lowercase()}")
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (selectedTab) {
                0 -> AssistantScreen(
                    viewModel = viewModel,
                    onOpenHistoryTab = { selectedTab = 1 }
                )
                1 -> HistoryScreen(
                    viewModel = viewModel,
                    onSwitchToAssistant = { selectedTab = 0 }
                )
                2 -> ProductivityScreen(
                    viewModel = viewModel,
                    onAskGuddu = { prompt ->
                        selectedTab = 0
                        viewModel.sendPrompt(prompt)
                    }
                )
                else -> ProfileSettingsScreen(viewModel = viewModel)
            }
        }
    }
}
