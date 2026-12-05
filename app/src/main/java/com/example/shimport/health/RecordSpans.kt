package com.example.shimport.health

import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.MenstruationFlowRecord
import androidx.health.connect.client.records.MenstruationPeriodRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

typealias Span = Pair<Instant, Instant>

/** Time spans of records, used to find the same data written twice. */
object RecordSpans {

    /**
     * Time span of a record. Weight (a single moment) counts as +-5 minutes,
     * menstruation flow as its whole local day.
     */
    fun span(r: Record, zone: ZoneId = ZoneId.systemDefault()): Span = when (r) {
        is StepsRecord -> r.startTime to r.endTime
        is ExerciseSessionRecord -> r.startTime to r.endTime
        is SleepSessionRecord -> r.startTime to r.endTime
        is WeightRecord -> r.time.minus(Duration.ofMinutes(5)) to r.time.plus(Duration.ofMinutes(5))
        is MenstruationPeriodRecord -> r.startTime to r.endTime
        is MenstruationFlowRecord -> {
            val day = r.time.atZone(zone).toLocalDate()
            day.atStartOfDay(zone).toInstant() to day.plusDays(1).atStartOfDay(zone).toInstant()
        }
        else -> error("Unsupported record ${r::class.simpleName}")
    }

    fun overlaps(a: Span, b: Span) = a.first < b.second && b.first < a.second

    /**
     * Exports often hold the same session twice (phone + watch, or merged sleep plus its
     * parts). Keeps the longest of any overlapping records. Steps (one record per day)
     * are returned unchanged. Returns the kept records, sorted by start, and how many were dropped.
     */
    fun mergeOverlapping(records: List<Record>, zone: ZoneId = ZoneId.systemDefault()): Pair<List<Record>, Int> {
        if (records.all { it is StepsRecord }) return records.sortedBy { span(it, zone).first } to 0
        val kept = ArrayList<Pair<Record, Span>>()
        for (r in records.sortedByDescending { Duration.between(span(it, zone).first, span(it, zone).second) }) {
            val s = span(r, zone)
            if (kept.none { overlaps(it.second, s) }) kept += r to s
        }
        return kept.sortedBy { it.second.first }.map { it.first } to (records.size - kept.size)
    }

    /** Splits [records] into (overlapping one of [others], not overlapping). */
    fun splitOverlapping(records: List<Record>, others: List<Span>, zone: ZoneId = ZoneId.systemDefault()) =
        records.partition { r -> val s = span(r, zone); others.any { overlaps(s, it) } }
}
