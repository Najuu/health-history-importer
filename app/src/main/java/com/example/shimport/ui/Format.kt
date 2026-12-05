package com.example.shimport.ui

import android.content.Context
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.MenstruationFlowRecord
import androidx.health.connect.client.records.MenstruationPeriodRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord
import com.example.shimport.R
import com.example.shimport.health.RecordSpans
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Human-readable descriptions of records, in the phone's language. */
object Format {
    private val date: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
    private val dateTime: DateTimeFormatter = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
    private val time: DateTimeFormatter = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)

    fun date(d: LocalDate): String = d.format(date)

    private fun at(t: Instant, offset: ZoneOffset?) = t.atOffset(offset ?: ZoneId.systemDefault().rules.getOffset(t))

    /** Local date of the first and last day the records cover. */
    fun range(records: List<Record>): String? {
        if (records.isEmpty()) return null
        val zone = ZoneId.systemDefault()
        val first = RecordSpans.span(records.first(), zone).first.atZone(zone).toLocalDate()
        val last = records.maxOf { RecordSpans.span(it, zone).second }.minusNanos(1).atZone(zone).toLocalDate()
        return if (first == last) date(first) else "${date(first)} – ${date(last)}"
    }

    fun describe(context: Context, r: Record): String = when (r) {
        is StepsRecord -> context.getString(
            R.string.entry_steps, date(at(r.startTime, r.startZoneOffset).toLocalDate()), r.count
        )
        is ExerciseSessionRecord -> {
            val start = at(r.startTime, r.startZoneOffset)
            val end = at(r.endTime, r.endZoneOffset)
            "${start.format(dateTime)} – ${end.format(time)}" + (r.title?.let { " ($it)" } ?: "")
        }
        is SleepSessionRecord ->
            "${at(r.startTime, r.startZoneOffset).format(dateTime)} – ${at(r.endTime, r.endZoneOffset).format(dateTime)}"
        is WeightRecord -> context.getString(
            R.string.entry_weight, at(r.time, r.zoneOffset).format(dateTime), r.weight.inKilograms
        )
        // Periods end at midnight after the last day; show the last day itself.
        is MenstruationPeriodRecord -> {
            val first = at(r.startTime, r.startZoneOffset).toLocalDate()
            val last = at(r.endTime, r.endZoneOffset).toLocalDate().minusDays(1)
            "${date(first)} – ${date(last)}"
        }
        is MenstruationFlowRecord -> "${date(at(r.time, r.zoneOffset).toLocalDate())}: " + context.getString(
            when (r.flow) {
                MenstruationFlowRecord.FLOW_LIGHT -> R.string.flow_light
                MenstruationFlowRecord.FLOW_MEDIUM -> R.string.flow_medium
                MenstruationFlowRecord.FLOW_HEAVY -> R.string.flow_heavy
                else -> R.string.flow_unknown
            }
        )
        else -> r::class.simpleName ?: ""
    }
}
