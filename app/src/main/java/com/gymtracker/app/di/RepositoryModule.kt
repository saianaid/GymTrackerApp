package com.gymtracker.app.di

import com.gymtracker.app.data.repository.RoomExerciseRepository
import com.gymtracker.app.data.repository.RoomBodyweightRepository
import com.gymtracker.app.data.repository.RoomAnalyticsRepository
import com.gymtracker.app.data.repository.RoomWorkoutSessionRepository
import com.gymtracker.app.data.repository.RoomWorkoutTemplateRepository
import com.gymtracker.app.domain.repository.ExerciseRepository
import com.gymtracker.app.domain.repository.BodyweightRepository
import com.gymtracker.app.domain.repository.AnalyticsRepository
import com.gymtracker.app.domain.repository.WorkoutSessionRepository
import com.gymtracker.app.domain.repository.WorkoutTemplateRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds
    @Singleton
    abstract fun bindAnalyticsRepository(repository: RoomAnalyticsRepository): AnalyticsRepository

    @Binds
    @Singleton
    abstract fun bindBodyweightRepository(repository: RoomBodyweightRepository): BodyweightRepository

    @Binds
    @Singleton
    abstract fun bindExerciseRepository(repository: RoomExerciseRepository): ExerciseRepository

    @Binds
    @Singleton
    abstract fun bindWorkoutSessionRepository(repository: RoomWorkoutSessionRepository): WorkoutSessionRepository

    @Binds
    @Singleton
    abstract fun bindWorkoutTemplateRepository(repository: RoomWorkoutTemplateRepository): WorkoutTemplateRepository
}
