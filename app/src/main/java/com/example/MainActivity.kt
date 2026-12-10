package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.AppPreferences
import com.example.core.PreferencesManager
import com.example.core.ThemeMode
import com.example.core.configureAppCheck
import com.example.data.repository.AiStudyRepository
import com.example.data.repository.StudyRepository
import com.example.ui.screens.AdminScreen
import com.example.ui.screens.AiAssistantScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.FilesScreen
import com.example.ui.screens.GamificationScreen
import com.example.ui.screens.NotesScreen
import com.example.ui.screens.PlannerScreen
import com.example.ui.screens.PomodoroScreen
import com.example.ui.screens.QuizScreen
import com.example.ui.screens.StudyDestination
import com.example.ui.screens.signOutUser
import com.example.ui.theme.StudyVerseTheme
import com.example.ui.viewmodel.AiAndQuizViewModel
import com.example.ui.viewmodel.PomodoroViewModel
import com.example.ui.viewmodel.StudyViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before setContent or ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            val prefsManager = remember(context) { PreferencesManager(context.applicationContext) }
            val appPrefs by prefsManager.preferences.collectAsStateWithLifecycle(initialValue = AppPreferences())
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (appPrefs.themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM -> systemDark
            }

            StudyVerseTheme(darkTheme = darkTheme) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    StudyVerseRoot(
                        preferences = appPrefs,
                        prefsManager = prefsManager
                    )
                }
            }
        }
    }
}

@Composable
private fun StudyVerseRoot(
    preferences: AppPreferences,
    prefsManager: PreferencesManager
) {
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
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            AuthenticatedStudyVerseApp(
                currentUser = user,
                preferences = preferences,
                prefsManager = prefsManager
            )
        }
    }
}

private fun iconForDestination(dest: StudyDestination): ImageVector = when (dest) {
    StudyDestination.DASHBOARD -> Icons.Default.Home
    StudyDestination.AI_TUTOR -> Icons.Default.AutoAwesome
    StudyDestination.NOTES -> Icons.AutoMirrored.Filled.NoteAdd
    StudyDestination.PLANNER -> Icons.Default.CalendarMonth
    StudyDestination.POMODORO -> Icons.Default.Timer
    StudyDestination.QUIZ -> Icons.Default.Quiz
    StudyDestination.FILES -> Icons.Default.Description
    StudyDestination.GAMIFICATION -> Icons.Default.EmojiEvents
    StudyDestination.ADMIN -> Icons.Default.AdminPanelSettings
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedStudyVerseApp(
    currentUser: FirebaseUser,
    preferences: AppPreferences,
    prefsManager: PreferencesManager
) {
    val uid = currentUser.uid
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val studyViewModel: StudyViewModel = viewModel(
        key = "study_$uid",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                StudyViewModel(StudyRepository(db), uid, currentUser)
            }
        }
    )

    val aiQuizViewModel: AiAndQuizViewModel = viewModel(
        key = "ai_quiz_$uid",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                AiAndQuizViewModel(AiStudyRepository(), StudyRepository(db), uid)
            }
        }
    )

    val pomodoroViewModel: PomodoroViewModel = viewModel(
        key = "pomodoro_$uid",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                PomodoroViewModel(StudyRepository(db), uid)
            }
        }
    )

    val profileState by studyViewModel.userProfile.collectAsStateWithLifecycle()
    val notesState by studyViewModel.notes.collectAsStateWithLifecycle()
    val subjectsState by studyViewModel.subjects.collectAsStateWithLifecycle()
    val tasksState by studyViewModel.studyTasks.collectAsStateWithLifecycle()
    val sessionsState by studyViewModel.studySessions.collectAsStateWithLifecycle()
    val quizResultsState by studyViewModel.quizResults.collectAsStateWithLifecycle()
    val documentsState by studyViewModel.documents.collectAsStateWithLifecycle()
    val leaderboardState by studyViewModel.leaderboard.collectAsStateWithLifecycle()
    val platformConfigState by studyViewModel.platformConfig.collectAsStateWithLifecycle()
    val adminUsersState by studyViewModel.adminUsers.collectAsStateWithLifecycle()
    val isAdmin by studyViewModel.isAdmin.collectAsStateWithLifecycle()
    val statusMessage by studyViewModel.statusMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusMessage) {
        statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            studyViewModel.clearStatusMessage()
        }
    }

    var currentDest by rememberSaveable { mutableStateOf(StudyDestination.DASHBOARD) }
    var showMoreSheet by remember { mutableStateOf(false) }

    if (currentDest != StudyDestination.DASHBOARD) {
        BackHandler { currentDest = StudyDestination.DASHBOARD }
    }

    val allDestinations = remember(isAdmin) {
        StudyDestination.entries.filter { it != StudyDestination.ADMIN || isAdmin }
    }

    val primaryBottomDestinations = listOf(
        StudyDestination.DASHBOARD,
        StudyDestination.AI_TUTOR,
        StudyDestination.NOTES,
        StudyDestination.PLANNER
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 720.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!isWideScreen) {
                    NavigationBar {
                        primaryBottomDestinations.forEach { dest ->
                            NavigationBarItem(
                                selected = currentDest == dest,
                                onClick = { currentDest = dest },
                                icon = {
                                    Icon(iconForDestination(dest), contentDescription = dest.label)
                                },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag("nav_${dest.route}")
                            )
                        }
                        NavigationBarItem(
                            selected = currentDest !in primaryBottomDestinations,
                            onClick = { showMoreSheet = true },
                            icon = { Icon(Icons.Default.Apps, contentDescription = "More tools") },
                            label = { Text("More") },
                            modifier = Modifier.testTag("nav_more")
                        )
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isWideScreen) {
                    NavigationRail(
                        modifier = Modifier
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                    ) {
                        allDestinations.forEach { dest ->
                            NavigationRailItem(
                                selected = currentDest == dest,
                                onClick = { currentDest = dest },
                                icon = { Icon(iconForDestination(dest), contentDescription = dest.label) },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag("rail_${dest.route}")
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 900.dp)
                    ) {
                        when (currentDest) {
                            StudyDestination.DASHBOARD -> DashboardScreen(
                                profileState = profileState,
                                tasksState = tasksState,
                                sessionsState = sessionsState,
                                notesState = notesState,
                                quizzesState = quizResultsState,
                                platformConfigState = platformConfigState,
                                isAdmin = isAdmin,
                                themeMode = preferences.themeMode,
                                onToggleTheme = {
                                    scope.launch {
                                        val next = if (preferences.themeMode == ThemeMode.DARK) {
                                            ThemeMode.LIGHT
                                        } else {
                                            ThemeMode.DARK
                                        }
                                        prefsManager.setThemeMode(next)
                                    }
                                },
                                onNavigate = { currentDest = it },
                                onSignOut = {
                                    signOutUser(credentialManager, scope)
                                }
                            )

                            StudyDestination.AI_TUTOR -> AiAssistantScreen(
                                viewModel = aiQuizViewModel,
                                onSaveAnswerAsNote = { title, content ->
                                    studyViewModel.saveNote(
                                        noteId = null,
                                        title = title,
                                        content = content,
                                        subjectName = "AI Notes",
                                        pinned = false,
                                        tags = listOf("ai-tutor")
                                    )
                                }
                            )

                            StudyDestination.NOTES -> NotesScreen(
                                notesState = notesState,
                                subjectsState = subjectsState,
                                viewModel = studyViewModel
                            )

                            StudyDestination.PLANNER -> PlannerScreen(
                                subjectsState = subjectsState,
                                tasksState = tasksState,
                                profileState = profileState,
                                dailyReminderEnabled = preferences.dailyReminderEnabled,
                                onToggleDailyReminder = { enabled ->
                                    scope.launch { prefsManager.setDailyReminderEnabled(enabled) }
                                },
                                viewModel = studyViewModel
                            )

                            StudyDestination.POMODORO -> PomodoroScreen(
                                pomodoroViewModel = pomodoroViewModel,
                                subjectsState = subjectsState,
                                sessionsState = sessionsState,
                                preferences = preferences,
                                onToggleSound = { enabled ->
                                    scope.launch { prefsManager.setSoundEnabled(enabled) }
                                },
                                onSaveDurations = { f, s, l ->
                                    scope.launch { prefsManager.setPomodoroDurations(f, s, l) }
                                }
                            )

                            StudyDestination.QUIZ -> QuizScreen(
                                aiQuizViewModel = aiQuizViewModel,
                                subjectsState = subjectsState,
                                quizResultsState = quizResultsState
                            )

                            StudyDestination.FILES -> FilesScreen(
                                documentsState = documentsState,
                                subjectsState = subjectsState,
                                studyViewModel = studyViewModel,
                                aiQuizViewModel = aiQuizViewModel
                            )

                            StudyDestination.GAMIFICATION -> GamificationScreen(
                                profileState = profileState,
                                leaderboardState = leaderboardState,
                                currentUserId = uid,
                                viewModel = studyViewModel
                            )

                            StudyDestination.ADMIN -> AdminScreen(
                                isAdmin = isAdmin,
                                adminUsersState = adminUsersState,
                                platformConfigState = platformConfigState,
                                viewModel = studyViewModel
                            )
                        }
                    }
                }
            }
        }
    }

    if (showMoreSheet) {
        ModalBottomSheet(onDismissRequest = { showMoreSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Text("StudyVerse Suite", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(12.dp))
                val secondaryDests = allDestinations.filter { it !in primaryBottomDestinations }
                secondaryDests.forEach { dest ->
                    Surface(
                        onClick = {
                            currentDest = dest
                            showMoreSheet = false
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = if (currentDest == dest) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .testTag("sheet_nav_${dest.route}")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = iconForDestination(dest),
                                contentDescription = dest.label,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.padding(horizontal = 8.dp))
                            Text(dest.label, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}
