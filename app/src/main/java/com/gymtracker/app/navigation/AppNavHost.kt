package com.gymtracker.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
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
import com.gymtracker.app.ui.theme.GymTrackerTheme

@Composable
fun AppNavHost() {
    val navController = rememberNavController()
    GymTrackerTheme {
        NavHost(navController = navController, startDestination = "home") {
            composable("home") {
                val viewModel: HomeViewModel = hiltViewModel()
                val state = viewModel.uiState.collectAsStateWithLifecycle().value
                HomeScreen(
                    state = state,
                    onStartWorkout = {
                        navController.navigate("template-selection") { launchSingleTop = true }
                    },
                    onOpenHistory = { navController.navigate("workout-history") },
                    onOpenExerciseLibrary = { navController.navigate("exercise-library") },
                    onResumeSession = { session ->
                        navController.navigate("active-workout/${session.id}") { launchSingleTop = true }
                    },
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
                ActiveWorkoutScreen(
                    structure = structure,
                    exercises = exercises,
                    previousPerformance = previousPerformance,
                    errorMessage = viewModel.error.collectAsStateWithLifecycle().value,
                    pendingRoundConfirmation = viewModel.pendingRoundConfirmation.collectAsStateWithLifecycle().value,
                    onSavePosition = viewModel::savePosition,
                    onRecordResult = viewModel::record,
                    onSkipExercise = viewModel::skip,
                    onChangeRounds = viewModel::changeRounds,
                    onConfirmRoundChange = viewModel::confirmRoundChange,
                    onCancelRoundChange = viewModel::cancelRoundChange,
                    onAddExercise = viewModel::addExercise,
                    onRemoveExercise = viewModel::removeExercise,
                    onReorderExercises = viewModel::reorderExercises,
                    onUpdateTarget = viewModel::updateTarget,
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
                WorkoutHistoryScreen(
                    sessions = sessions,
                    onResume = { session ->
                        navController.navigate("active-workout/${session.id}") { launchSingleTop = true }
                    },
                    onBack = { navController.popBackStack() },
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
        }
    }
}
