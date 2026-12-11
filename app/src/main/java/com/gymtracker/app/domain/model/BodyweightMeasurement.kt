package com.gymtracker.app.domain.model

import java.time.Instant
import java.util.UUID

data class BodyweightMeasurement(
    val id: UUID,
    val measuredAt: Instant,
    val weightKg: Double,
)
