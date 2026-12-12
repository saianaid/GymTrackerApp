package com.gymtracker.app.data.repository

import android.util.Base64
import com.gymtracker.app.domain.model.ExecutionVariant
import com.gymtracker.app.domain.model.RoundTarget

/** Versioned, delimiter-safe storage for optional per-round configuration. */
internal object RoundTargetCodec {
    fun encode(targets: Map<Int, RoundTarget>): String? = targets.takeIf { it.isNotEmpty() }?.entries
        ?.sortedBy { it.key }
        ?.joinToString(";") { (round, target) ->
            listOf(
                round.toString(), target.reps?.toString().orEmpty(),
                target.durationSeconds?.toString().orEmpty(), target.externalWeightKg?.toString().orEmpty(),
                target.executionVariant?.name.orEmpty(),
                target.tempo?.let { Base64.encodeToString(it.toByteArray(), Base64.NO_WRAP) }.orEmpty(),
            ).joinToString(",")
        }

    fun decode(value: String?): Map<Int, RoundTarget> = value.orEmpty().split(';').mapNotNull { row ->
        val parts = row.split(',')
        if (parts.size < 6) return@mapNotNull null
        val round = parts[0].toIntOrNull() ?: return@mapNotNull null
        round to RoundTarget(
            reps = parts[1].toIntOrNull(), durationSeconds = parts[2].toIntOrNull(),
            externalWeightKg = parts[3].toDoubleOrNull(),
            executionVariant = parts[4].takeIf(String::isNotBlank)?.let { runCatching { ExecutionVariant.valueOf(it) }.getOrNull() },
            tempo = parts[5].takeIf(String::isNotBlank)?.let { runCatching { String(Base64.decode(it, Base64.NO_WRAP)) }.getOrNull() },
        )
    }.toMap()
}
