package com.gymtracker.app.domain.repository

import com.gymtracker.app.domain.model.WorkoutTemplate
import java.util.UUID
import kotlinx.coroutines.flow.Flow

interface WorkoutTemplateRepository {
    fun observeTemplates(): Flow<List<WorkoutTemplate>>

    suspend fun getTemplate(templateId: UUID): WorkoutTemplate?
}
