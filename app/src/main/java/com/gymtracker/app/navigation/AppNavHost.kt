package com.gymtracker.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.widget.Toast
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import java.util.UUID
import com.gymtracker.app.domain.model.AnalyticsPeriod
import com.gymtracker.app.feature.analytics.AnalyticsViewModel
import com.gymtracker.app.feature.analytics.ProgressScreen
import com.gymtracker.app.feature.analytics.ExerciseListScreen
import com.gymtracker.app.feature.analytics.ExerciseDetailScreen
import com.gymtracker.app.feature.analytics.PersonalRecordsScreen
import com.gymtracker.app.feature.analytics.CardioScreen
import com.gymtracker.app.feature.analytics.WarmupScreen
import com.gymtracker.app.feature.analytics.BodyweightScreen
import com.gymtracker.app.feature.exercises.ExerciseLibraryScreen
import com.gymtracker.app.feature.exercises.ExerciseLibraryViewModel
import com.gymtracker.app.feature.home.HomeScreen
import com.gymtracker.app.feature.home.HomeViewModel
import com.gymtracker.app.feature.workout.ActiveWorkoutScreen
import com.gymtracker.app.feature.workout.ActiveWorkoutViewModel
import com.gymtracker.app.feature.workout.TemplateSelectionScreen
import com.gymtracker.app.feature.workout.TemplateSelectionViewModel
import com.gymtracker.app.feature.workout.WorkoutHistoryScreen
import com.gymtracker.app.feature.workout.WorkoutHistoryViewModel
import com.gymtracker.app.feature.workout.WorkoutSummaryScreen
import com.gymtracker.app.feature.workout.WorkoutSummaryViewModel
import com.gymtracker.app.domain.model.SessionStatus
import com.gymtracker.app.ui.theme.GymTrackerTheme

@Composable
fun AppNavHost() {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    GymTrackerTheme {
        Scaffold(bottomBar = {
            if (currentRoute in setOf("home", "workout-history", "progress")) {
                NavigationBar {
                    listOf("home" to "Workout", "workout-history" to "History", "progress" to "Progress").forEach { (route, label) ->
                        NavigationBarItem(selected = currentRoute == route,
                            onClick = { navController.navigate(route) { launchSingleTop = true; popUpTo("home") { saveState = true }; restoreState = true } },
                            icon = {
                                val icon = when (route) {
                                    "home" -> com.gymtracker.app.R.drawable.ic_nav_workout
                                    "workout-history" -> com.gymtracker.app.R.drawable.ic_nav_history
                                    else -> com.gymtracker.app.R.drawable.ic_nav_progress
                                }
                                Icon(painterResource(icon), contentDescription = null)
                            }, label = { Text(label) })
                    }
                }
            }
        }) { rootPadding ->
        NavHost(
            navController = navController,
            startDestination = "home",
            modifier = Modifier.padding(rootPadding).consumeWindowInsets(rootPadding),
        ) {
            composable("home") {
                val viewModel: HomeViewModel = hiltViewModel()
                val state = viewModel.uiState.collectAsStateWithLifecycle().value
                HomeScreen(
                    state = state,
                    onStartWorkout = {
                        navController.navigate("template-selection") { launchSingleTop = true }
                    },
                    onOpenExerciseLibrary = { navController.navigate("exercise-library") },
                    onResumeSession = { session ->
                        navController.navigate("active-workout/${session.id}") { launchSingleTop = true }
                    },
                    onSaveForLater = viewModel::saveForLater,
                    onDiscard = viewModel::discard,
                    onGenerateSyntheticData = viewModel::regenerateSyntheticData,
                    onRemoveSyntheticData = viewModel::removeSyntheticData,
                )
            }
            composable("template-selection") {
                val viewModel: TemplateSelectionViewModel = hiltViewModel()
                val state = viewModel.uiState.collectAsStateWithLifecycle().value
                LaunchedEffect(state.startedSessionId) {
                    state.startedSessionId?.let { sessionId ->
                        navController.navigate("active-workout/$sessionId") {
                            popUpTo("template-selection") { inclusive = true }
                        }
                    }
                }
                TemplateSelectionScreen(
                    state = state,
                    onStartTemplate = { viewModel.startTemplate(it.id) },
                    onStartBlank = viewModel::startBlank,
                    onResumeSession = { sessionId ->
                        navController.navigate("active-workout/$sessionId") { launchSingleTop = true }
                    },
                    onBack = { navController.popBackStack() },
                )
            }
            composable(
                route = "active-workout/{sessionId}",
                arguments = listOf(navArgument("sessionId") { type = NavType.StringType }),
            ) {
                val viewModel: ActiveWorkoutViewModel = hiltViewModel()
                val structure = viewModel.session.collectAsStateWithLifecycle().value
                val exercises = viewModel.exercises.collectAsStateWithLifecycle().value
                val previousPerformance = viewModel.previousPerformance.collectAsStateWithLifecycle().value
                LaunchedEffect(structure?.session?.status) {
                    if (structure?.session?.status == SessionStatus.COMPLETED) {
                        navController.navigate("workout-summary/${structure.session.id}") {
                            popUpTo("active-workout/{sessionId}") { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                }
                ActiveWorkoutScreen(
                    structure = structure,
                    exercises = exercises,
                    previousPerformance = previousPerformance,
                    errorMessage = viewModel.error.collectAsStateWithLifecycle().value,
                    pendingRoundConfirmation = viewModel.pendingRoundConfirmation.collectAsStateWithLifecycle().value,
                    onSavePosition = viewModel::savePosition,
                    onRecordResult = viewModel::record,
                    onSkipExercise = viewModel::skip,
                    onMarkComplete = viewModel::markComplete,
                    onSkipAndAdvance = viewModel::skipAndAdvance,
                    onChangeRounds = viewModel::changeRounds,
                    onConfirmRoundChange = viewModel::confirmRoundChange,
                    onCancelRoundChange = viewModel::cancelRoundChange,
                    onAddExercise = viewModel::addExercise,
                    onRemoveExercise = viewModel::removeExercise,
                    onReorderExercises = viewModel::reorderExercises,
                    onAddCardio = viewModel::addCardio,
                    onEditCardio = viewModel::editCardio,
                    onDeleteCardio = viewModel::deleteCardio,
                    onFinishWorkout = {
                        viewModel.complete {
                            navController.navigate("workout-summary/${structure?.session?.id}") {
                                popUpTo("active-workout/{sessionId}") { inclusive = true }
                            }
                        }
                    },
                    onSaveForLater = {
                        viewModel.saveForLater {
                            navController.navigate("home") {
                                popUpTo("home") { inclusive = false }
                                launchSingleTop = true
                            }
                        }
                    },
                    onDiscardWorkout = {
                        viewModel.discard {
                            navController.navigate("home") {
                                popUpTo("home") { inclusive = false }
                                launchSingleTop = true
                            }
                        }
                    },
                    onGoHome = {
                        navController.navigate("home") {
                            popUpTo("home") { inclusive = false }
                            launchSingleTop = true
                        }
                    },
                )
            }
            composable("workout-history") {
                val viewModel: WorkoutHistoryViewModel = hiltViewModel()
                val sessions = viewModel.sessions.collectAsStateWithLifecycle().value
                val structures = viewModel.structures.collectAsStateWithLifecycle().value
                val context = LocalContext.current
                var csvToSave by remember { mutableStateOf<String?>(null) }
                var importPreview by remember { mutableStateOf<com.gymtracker.app.feature.workout.WorkoutHistoryCsv.Preview?>(null) }
                val openCsv = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                    if (uri != null) runCatching {
                        val text = requireNotNull(context.contentResolver.openInputStream(uri)).bufferedReader().use { it.readText() }
                        com.gymtracker.app.feature.workout.WorkoutHistoryCsv.parse(text)
                    }.onSuccess { importPreview = it }
                        .onFailure { Toast.makeText(context, "Could not read CSV: ${it.message}", Toast.LENGTH_LONG).show() }
                }
                val saveCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
                    val content = csvToSave
                    if (uri != null && content != null) {
                        runCatching { requireNotNull(context.contentResolver.openOutputStream(uri)).bufferedWriter().use { it.write(content) } }
                            .onSuccess { Toast.makeText(context, "Workout history exported", Toast.LENGTH_SHORT).show() }
                            .onFailure { Toast.makeText(context, "Could not export workout history", Toast.LENGTH_LONG).show() }
                    }
                    csvToSave = null
                }
                WorkoutHistoryScreen(
                    sessions = sessions,
                    structures = structures,
                    onResume = { session ->
                        if (session.status == SessionStatus.COMPLETED) {
                            navController.navigate("workout-summary/${session.id}") { launchSingleTop = true }
                        } else navController.navigate("active-workout/${session.id}") { launchSingleTop = true }
                    },
                    onBack = { navController.popBackStack() },
                    onSaveForLater = viewModel::saveForLater,
                    onDiscard = viewModel::discard,
                    onDelete = viewModel::delete,
                    onClear = viewModel::clearHistory,
                    onExport = { ids ->
                        viewModel.exportCsv(ids) { csv ->
                            csvToSave = csv
                            val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"))
                            saveCsv.launch("GymTracker_History_$stamp.csv")
                        }
                    },
                    onImport = { openCsv.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel")) },
                    importPreview = importPreview,
                    onCancelImport = { importPreview = null },
                    onConfirmImport = {
                        val preview = importPreview
                        if (preview != null) viewModel.importCsv(preview) { message ->
                            importPreview = null
                            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                        }
                    },
                )
            }
            composable(
                route = "workout-summary/{sessionId}",
                arguments = listOf(navArgument("sessionId") { type = NavType.StringType }),
            ) {
                val viewModel: WorkoutSummaryViewModel = hiltViewModel()
                WorkoutSummaryScreen(
                    structure = viewModel.structure.collectAsStateWithLifecycle().value,
                    onBack = { navController.popBackStack() },
                    onRepeat = { viewModel.repeat { id -> navController.navigate("active-workout/$id") { launchSingleTop = true } } },
                    onDelete = { viewModel.delete { navController.popBackStack() } },
                    onUpdateResult = viewModel::updateResult,
                    onUpdateCardio = viewModel::updateCardio,
                )
            }
            composable("exercise-library") {
                val viewModel: ExerciseLibraryViewModel = hiltViewModel()
                val state = viewModel.uiState.collectAsStateWithLifecycle().value
                ExerciseLibraryScreen(
                    state = state,
                    onSearchQueryChanged = viewModel::onSearchQueryChanged,
                    onCategorySelected = { viewModel.openCategory(it.id) },
                    onBackToParent = viewModel::showParentCategory,
                    onExerciseSelected = null,
                    onClose = { navController.popBackStack() },
                )
            }
            composable("progress") {
                val vm: AnalyticsViewModel = hiltViewModel()
                val state = vm.state.collectAsStateWithLifecycle().value
                ProgressScreen(state, vm::selectPeriod,
                    onExercise = { navController.navigate("exercise-progress") },
                    onRecords = { navController.navigate("personal-records") },
                    onRecord = { navController.navigate("exercise-analytics/$it") },
                    onCardio = { navController.navigate("cardio-analytics") },
                    onWarmup = { navController.navigate("warmup-analytics") },
                    onBodyweight = { navController.navigate("bodyweight") },
                    onWorkout = { navController.navigate("workout-summary/$it") })
            }
            composable("exercise-progress") {
                val vm: AnalyticsViewModel = hiltViewModel(); val state=vm.state.collectAsStateWithLifecycle().value
                ExerciseListScreen(state,{navController.navigate("exercise-analytics/$it")},{navController.popBackStack()})
            }
            composable("exercise-analytics/{exerciseId}", arguments=listOf(navArgument("exerciseId"){type=NavType.StringType})) { entry ->
                val vm: AnalyticsViewModel = hiltViewModel(); val state=vm.state.collectAsStateWithLifecycle().value
                val id=runCatching{UUID.fromString(entry.arguments?.getString("exerciseId"))}.getOrNull()
                val exercise=state.exercises.firstOrNull{it.id==id}; val category=state.categories.firstOrNull{it.id==exercise?.categoryId}?.name ?: "Exercise"
                ExerciseDetailScreen(id?.let{state.histories[it]},category,state.records){navController.popBackStack()}
            }
            composable("personal-records") {
                val vm: AnalyticsViewModel = hiltViewModel(); val state=vm.state.collectAsStateWithLifecycle().value
                PersonalRecordsScreen(state.records,{navController.popBackStack()},{navController.navigate("exercise-analytics/$it")})
            }
            composable("cardio-analytics") {
                val vm: AnalyticsViewModel = hiltViewModel(); val state=vm.state.collectAsStateWithLifecycle().value
                CardioScreen(state.cardio,state.period,vm::selectPeriod){navController.popBackStack()}
            }
            composable("warmup-analytics") {
                val vm: AnalyticsViewModel = hiltViewModel(); val state=vm.state.collectAsStateWithLifecycle().value
                WarmupScreen(state.warmup,state.period,vm::selectPeriod){navController.popBackStack()}
            }
            composable("bodyweight") {
                val vm: AnalyticsViewModel = hiltViewModel(); val state=vm.state.collectAsStateWithLifecycle().value
                BodyweightScreen(state.bodyweight,{navController.popBackStack()},
                    onSave={id,kg,date-> if(id==null) vm.recordBodyweight(kg,date) else vm.updateBodyweight(id,kg,date)},
                    onDelete=vm::deleteBodyweight)
            }
        }
        }
    }
}
