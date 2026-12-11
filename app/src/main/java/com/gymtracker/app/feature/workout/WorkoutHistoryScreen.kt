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
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
    onSaveForLater: (WorkoutSession) -> Unit = {},
    onDiscard: (WorkoutSession) -> Unit = {},
) {
    var discardSession by remember { mutableStateOf<WorkoutSession?>(null) }
    discardSession?.let { session ->
        AlertDialog(
            onDismissRequest = { discardSession = null },
            title = { Text("Discard unfinished workout?") },
            text = { Text("${session.name ?: "Blank workout"} and its recorded results will be permanently deleted.") },
            confirmButton = { TextButton(onClick = { onDiscard(session); discardSession = null }) { Text("Discard workout") } },
            dismissButton = { TextButton(onClick = { discardSession = null }) { Text("Cancel") } },
        )
    }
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
                val completed = sessions.filter { it.status == SessionStatus.COMPLETED }
                val unfinished = sessions.filter { it.status == SessionStatus.IN_PROGRESS || it.status == SessionStatus.SAVED_INCOMPLETE }
                val other = sessions.filter { it.status == SessionStatus.ABANDONED }
                if (completed.isNotEmpty()) item { Text("COMPLETED", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary) }
                items(completed, key = { it.id.toString() }) { session ->
                    HistorySessionCard(session, dateFormatter, onResume, onSaveForLater, { discardSession = session })
                }
                if (unfinished.isNotEmpty()) item { Text("UNFINISHED", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.tertiary) }
                items(unfinished, key = { it.id.toString() }) { session ->
                    HistorySessionCard(session, dateFormatter, onResume, onSaveForLater, { discardSession = session })
                }
                if (other.isNotEmpty()) item { Text("OTHER", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                items(other, key = { it.id.toString() }) { session ->
                    HistorySessionCard(session, dateFormatter, onResume, onSaveForLater, { discardSession = session })
                }
                /*items(sessions, key = { it.id.toString() }) { session ->
                    val statusColor = when (session.status) {
                        SessionStatus.COMPLETED -> GymTrackerColors.success
                        SessionStatus.IN_PROGRESS -> MaterialTheme.colorScheme.primary
                        SessionStatus.SAVED_INCOMPLETE -> MaterialTheme.colorScheme.tertiary
                        SessionStatus.ABANDONED -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = if (session.status == SessionStatus.IN_PROGRESS ||
                                session.status == SessionStatus.SAVED_INCOMPLETE) {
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
                            if (session.status == SessionStatus.IN_PROGRESS || session.status == SessionStatus.SAVED_INCOMPLETE) {
                                Button(onClick = { onResume(session) }) { Text("Resume workout") }
                                androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(
                                        enabled = session.status != SessionStatus.SAVED_INCOMPLETE,
                                        onClick = { onSaveForLater(session) },
                                    ) { Text("Save for later") }
                                    TextButton(onClick = { discardSession = session }) { Text("Discard") }
                                }
                            }
                        }
                    }
                }*/
            }
        }
    }
}

@Composable
private fun HistorySessionCard(
    session: WorkoutSession,
    dateFormatter: DateTimeFormatter,
    onOpen: (WorkoutSession) -> Unit,
    onSaveForLater: (WorkoutSession) -> Unit,
    onDiscard: () -> Unit,
) {
    val statusColor = when (session.status) {
        SessionStatus.COMPLETED -> GymTrackerColors.success
        SessionStatus.IN_PROGRESS -> MaterialTheme.colorScheme.primary
        SessionStatus.SAVED_INCOMPLETE -> MaterialTheme.colorScheme.tertiary
        SessionStatus.ABANDONED -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = if (session.status == SessionStatus.IN_PROGRESS || session.status == SessionStatus.SAVED_INCOMPLETE) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(session.name ?: "Blank workout", style = MaterialTheme.typography.titleMedium)
            Text(dateFormatter.format(session.startedAt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(session.status.toDisplayName(), style = MaterialTheme.typography.labelLarge, color = statusColor)
            if (session.status == SessionStatus.COMPLETED) {
                val durationMinutes = ((session.completedAt?.toEpochMilli() ?: session.startedAt.toEpochMilli()) - session.startedAt.toEpochMilli()).coerceAtLeast(0) / 60_000
                Text("${durationMinutes} min · completed workout", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = { onOpen(session) }) { Text("View summary") }
            } else if (session.status == SessionStatus.IN_PROGRESS || session.status == SessionStatus.SAVED_INCOMPLETE) {
                Button(onClick = { onOpen(session) }) { Text("Resume workout") }
                androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(enabled = session.status != SessionStatus.SAVED_INCOMPLETE, onClick = { onSaveForLater(session) }) { Text("Save for later") }
                    TextButton(onClick = onDiscard) { Text("Discard") }
                }
            }
        }
    }
}

private fun SessionStatus.toDisplayName(): String = when (this) {
    SessionStatus.IN_PROGRESS -> "Active workout"
    SessionStatus.SAVED_INCOMPLETE -> "Saved for later"
    SessionStatus.COMPLETED -> "Completed"
    SessionStatus.ABANDONED -> "Abandoned"
}
