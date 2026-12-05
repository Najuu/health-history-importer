package com.example.shimport.parser

import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.units.Mass
import com.example.shimport.model.DataKind
import com.example.shimport.model.ParsedData
import java.io.BufferedReader
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Reads the CSV files of a Samsung Health "Download personal data" export.
 *
 * Samsung puts a title line above the header row, e.g.
 * `com.samsung.shealth.tracker.pedometer_day_summary,6315006,8`; the part before the
 * first comma tells which kind of data the file holds.
 */
object SamsungHealthParser {

    const val STEPS_TITLE = "com.samsung.shealth.tracker.pedometer_day_summary"
    const val EXERCISE_TITLE = "com.samsung.shealth.exercise"
    const val SLEEP_TITLE = "com.samsung.shealth.sleep"
    const val WEIGHT_TITLE = "com.samsung.health.weight"

    private val titles = mapOf(
        STEPS_TITLE to DataKind.STEPS,
        EXERCISE_TITLE to DataKind.WORKOUTS,
        SLEEP_TITLE to DataKind.SLEEP,
        WEIGHT_TITLE to DataKind.WEIGHT,
    )

    /** Matches export file names like com.samsung.shealth.sleep.20261205123456.csv */
    private val fileName = Regex(
        "^(" + titles.keys.joinToString("|") { Regex.escape(it) } + """)\.\d+\.csv$"""
    )

    fun isExportFileName(name: String) = fileName.matches(name)

    /**
     * Raise this if the parsing ever changes: Health Connect only replaces an existing
     * record (same clientRecordId) when the version is higher.
     */
    private const val RECORD_VERSION = 1L

    private val device = Device(
        manufacturer = "Samsung",
        model = "Samsung Health import",
        type = Device.TYPE_PHONE
    )

    private fun meta(kind: String, id: String) = Metadata.autoRecorded(
        device = device,
        clientRecordId = "samsung-$kind-$id",
        clientRecordVersion = RECORD_VERSION
    )

    /**
     * Parses a Samsung Health CSV (BOM already removed). Returns null if the title line
     * is not one of the supported Samsung files.
     * [zone] is used for steps (which Samsung stores per local day) and as a fallback
     * when a row has no time offset.
     */
    fun parse(reader: BufferedReader, zone: ZoneId): ParsedData? {
        val titleLine = reader.readLine() ?: return null
        val kind = titles[titleLine.removePrefix("﻿").substringBefore(',').trim()] ?: return null
        val rows = CsvReader(reader)
        val header = if (rows.hasNext()) rows.next().map { it.trim() } else return ParsedData(kind, emptyList())
        return when (kind) {
            DataKind.STEPS -> parseSteps(header, rows, zone)
            DataKind.WORKOUTS -> parseExercise(header, rows, zone)
            DataKind.SLEEP -> parseSleep(header, rows, zone)
            DataKind.WEIGHT -> parseWeight(header, rows, zone)
            else -> null
        }
    }

    // ------------------------------------------------------------ helpers

    /** Finds a column by exact name, or by suffix (exercise/sleep use "com.samsung.health.x.start_time"). */
    private fun List<String>.col(name: String): Int =
        indexOf(name).takeIf { it >= 0 } ?: indexOfFirst { it.endsWith(".$name") }

    private fun List<String>.at(i: Int): String = if (i in indices) this[i].trim() else ""

    private val samsungTime = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss[.SSS]")

    /** Samsung stores these times in UTC, either as text or as epoch milliseconds. */
    internal fun parseUtc(v: String): Instant? = when {
        v.isEmpty() -> null
        v.all { it.isDigit() } -> Instant.ofEpochMilli(v.toLong())
        else -> runCatching { LocalDateTime.parse(v, samsungTime).toInstant(ZoneOffset.UTC) }.getOrNull()
    }

    /** "UTC+0100" -> +01:00. Falls back to [zone]'s offset at that moment. */
    internal fun parseOffset(v: String, at: Instant, zone: ZoneId): ZoneOffset {
        val m = Regex("""UTC([+-])(\d{2}):?(\d{2})""").find(v)
        if (m != null) {
            val sign = if (m.groupValues[1] == "-") -1 else 1
            return ZoneOffset.ofHoursMinutes(sign * m.groupValues[2].toInt(), sign * m.groupValues[3].toInt())
        }
        return zone.rules.getOffset(at)
    }

    // ------------------------------------------------------------ steps

    /** Steps per local day. The export has 2 rows per day (phone + all devices); keep the max. */
    private fun parseSteps(header: List<String>, rows: CsvReader, zone: ZoneId): ParsedData {
        val stepsIdx = header.indexOf("step_count")
        val dayIdx = header.indexOf("day_time")
        require(stepsIdx >= 0 && dayIdx >= 0) { "Not the pedometer_day_summary file" }
        val perDay = HashMap<LocalDate, Long>()
        var unreadable = 0
        for (f in rows) {
            val steps = f.at(stepsIdx).toLongOrNull() ?: continue
            val dayText = f.at(dayIdx)
            val day = runCatching {
                if (dayText.all { it.isDigit() } && dayText.isNotEmpty())
                    Instant.ofEpochMilli(dayText.toLong()).atZone(ZoneOffset.UTC).toLocalDate()
                else LocalDate.parse(dayText.take(10))
            }.getOrNull()
            if (day == null) { unreadable++; continue }
            if (steps > 0) perDay.merge(day, steps) { a, b -> maxOf(a, b) }
        }
        val records = perDay.map { (day, count) ->
            val start = day.atStartOfDay(zone).toInstant()
            val end = day.plusDays(1).atStartOfDay(zone).toInstant()
            StepsRecord(
                count = count,
                startTime = start,
                startZoneOffset = zone.rules.getOffset(start),
                endTime = end,
                endZoneOffset = zone.rules.getOffset(end),
                metadata = meta("steps", day.toString())
            )
        }.sortedBy { it.startTime }
        return ParsedData(DataKind.STEPS, records, unreadable = unreadable)
    }

    // ------------------------------------------------------------ sessions (sleep, exercise)

    private class Session(val id: String, val start: Instant, val end: Instant, val offset: ZoneOffset, val row: List<String>)

    private fun sessions(header: List<String>, rows: CsvReader, zone: ZoneId): Pair<List<Session>, Int> {
        val startIdx = header.col("start_time")
        val endIdx = header.col("end_time")
        val offsetIdx = header.col("time_offset")
        val uuidIdx = header.col("datauuid")
        require(startIdx >= 0 && endIdx >= 0) { "start_time/end_time columns not found" }
        val result = ArrayList<Session>()
        var unreadable = 0
        for (f in rows) {
            val start = parseUtc(f.at(startIdx))
            val end = parseUtc(f.at(endIdx))
            if (start == null || end == null) { unreadable++; continue }
            if (!end.isAfter(start)) continue
            val id = f.at(uuidIdx).ifEmpty { start.toEpochMilli().toString() }
            result += Session(id, start, end, parseOffset(f.at(offsetIdx), start, zone), f)
        }
        return result.distinctBy { it.id } to unreadable
    }

    private fun parseSleep(header: List<String>, rows: CsvReader, zone: ZoneId): ParsedData {
        val (sessions, unreadable) = sessions(header, rows, zone)
        val records = sessions.map { s ->
            SleepSessionRecord(
                startTime = s.start,
                startZoneOffset = s.offset,
                endTime = s.end,
                endZoneOffset = s.offset,
                metadata = meta("sleep", s.id)
            )
        }
        return ParsedData(DataKind.SLEEP, records, unreadable = unreadable)
    }

    private fun parseExercise(header: List<String>, rows: CsvReader, zone: ZoneId): ParsedData {
        val typeIdx = header.col("exercise_type")
        val titleIdx = header.indexOf("title")
        val unknown = HashMap<String, Int>()
        val (sessions, unreadable) = sessions(header, rows, zone)
        val records = sessions.map { s ->
            val code = s.row.at(typeIdx)
            val type = exerciseType(code) ?: run {
                unknown.merge(code.ifEmpty { "(empty)" }, 1, Int::plus)
                ExerciseSessionRecord.EXERCISE_TYPE_OTHER_WORKOUT
            }
            ExerciseSessionRecord(
                startTime = s.start,
                startZoneOffset = s.offset,
                endTime = s.end,
                endZoneOffset = s.offset,
                metadata = meta("exercise", s.id),
                exerciseType = type,
                title = s.row.at(titleIdx).ifEmpty { null }
            )
        }
        return ParsedData(DataKind.WORKOUTS, records, unreadable = unreadable, unknownExerciseCodes = unknown)
    }

    /** Samsung Health exercise_type code -> Health Connect exercise type, null if unknown. */
    internal fun exerciseType(code: String): Int? = when (code) {
        "1001" -> ExerciseSessionRecord.EXERCISE_TYPE_WALKING
        "1002" -> ExerciseSessionRecord.EXERCISE_TYPE_RUNNING
        "11007" -> ExerciseSessionRecord.EXERCISE_TYPE_BIKING
        "13001" -> ExerciseSessionRecord.EXERCISE_TYPE_HIKING
        "14001" -> ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL
        "9002" -> ExerciseSessionRecord.EXERCISE_TYPE_YOGA
        else -> null
    }

    // ------------------------------------------------------------ weight

    private fun parseWeight(header: List<String>, rows: CsvReader, zone: ZoneId): ParsedData {
        val timeIdx = header.col("start_time")
        val weightIdx = header.indexOf("weight")
        val offsetIdx = header.col("time_offset")
        val uuidIdx = header.col("datauuid")
        require(timeIdx >= 0 && weightIdx >= 0) { "start_time/weight columns not found" }
        val result = ArrayList<Record>()
        var unreadable = 0
        for (f in rows) {
            val time = parseUtc(f.at(timeIdx))
            if (time == null) { unreadable++; continue }
            val kg = f.at(weightIdx).toDoubleOrNull() ?: continue
            if (kg <= 0) continue
            val id = f.at(uuidIdx).ifEmpty { time.toEpochMilli().toString() }
            result += WeightRecord(
                time = time,
                zoneOffset = parseOffset(f.at(offsetIdx), time, zone),
                weight = Mass.kilograms(kg),
                metadata = meta("weight", id)
            )
        }
        return ParsedData(DataKind.WEIGHT, result.distinctBy { it.metadata.clientRecordId }, unreadable = unreadable)
    }
}
