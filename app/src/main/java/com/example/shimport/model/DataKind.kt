package com.example.shimport.model

import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.MenstruationFlowRecord
import androidx.health.connect.client.records.MenstruationPeriodRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord
import kotlin.reflect.KClass

/** The kinds of data this app can import, each mapped to one Health Connect record type. */
enum class DataKind(val recordType: KClass<out Record>) {
    STEPS(StepsRecord::class),
    WORKOUTS(ExerciseSessionRecord::class),
    SLEEP(SleepSessionRecord::class),
    WEIGHT(WeightRecord::class),
    PERIODS(MenstruationPeriodRecord::class),
    FLOW(MenstruationFlowRecord::class),
}

/** What one source file produced, plus counts of what was left out and why. */
data class ParsedData(
    val kind: DataKind,
    val records: List<Record>,
    /** Rows skipped because their date or time could not be read. */
    val unreadable: Int = 0,
    /** Predicted (not confirmed) cycles that were ignored. */
    val unconfirmed: Int = 0,
    /** Samsung workout codes without a known Health Connect type, with counts. */
    val unknownExerciseCodes: Map<String, Int> = emptyMap(),
)
