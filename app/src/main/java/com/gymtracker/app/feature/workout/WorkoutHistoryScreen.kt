package com.gymtracker.app.feature.workout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import com.gymtracker.app.ui.theme.GymTrackerColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gymtracker.app.domain.model.SessionStatus
import com.gymtracker.app.domain.model.WorkoutSession
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutHistoryScreen(
    sessions: List<WorkoutSession>,
    onResume: (WorkoutSession) -> Unit,
    onBack: () -> Unit,
) {
    val dateFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy • h:mm a")
        .withZone(ZoneId.systemDefault())
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Workout History") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Back") } },
            )
        },
    ) { contentPadding ->
        if (sessions.isEmpty()) {
            Text("No workouts yet.", modifier = Modifier.padding(contentPadding).padding(16.dp))
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(contentPadding)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(sessions, key = { it.id.toString() }) { session ->
                    val statusColor = when (session.status) {
                        SessionStatus.COMPLETED -> GymTrackerColors.success
                        SessionStatus.IN_PROGRESS -> MaterialTheme.colorScheme.primary
                        SessionStatus.ABANDONED -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = if (session.status == SessionStatus.IN_PROGRESS) {
                                MaterialTheme.colorScheme.surfaceVariant
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                        ),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(session.name ?: "Blank workout", style = MaterialTheme.typography.titleMedium)
                            Text(
                                dateFormatter.format(session.startedAt),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(session.status.toDisplayName(), style = MaterialTheme.typography.labelLarge, color = statusColor)
                            if (session.status == SessionStatus.IN_PROGRESS) {
                                Button(onClick = { onResume(session) }) {
                                    Text("Resume workout")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun SessionStatus.toDisplayName(): String = when (this) {
    SessionStatus.IN_PROGRESS -> "In progress"
    SessionStatus.COMPLETED -> "Completed"
    SessionStatus.ABANDONED -> "Abandoned"
}
