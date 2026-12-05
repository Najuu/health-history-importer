package com.example.shimport.parser

import androidx.health.connect.client.records.MenstruationFlowRecord
import androidx.health.connect.client.records.MenstruationPeriodRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.metadata.Metadata
import com.example.shimport.model.DataKind
import com.example.shimport.model.ParsedData
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Reads the JSON backup of a period calendar app (cyclesData_device.json and
 * dayEntries_device.json). Dates are local dates stored as yyyyMMdd integers.
 */
object PeriodCalendarParser {

    const val CYCLES_KEY = "cycleList"
    const val DAYS_KEY = "entryList"

    private val fileNames = setOf("cyclesData_device.json", "dayEntries_device.json")

    fun isExportFileName(name: String) = name in fileNames

    private fun meta(id: String) = Metadata.manualEntry(clientRecordId = id, clientRecordVersion = 1L)

    /** 20261113 -> 2026-11-13, or null if it isn't a valid yyyyMMdd date. */
    internal fun dateKey(v: Long): LocalDate? =
        runCatching { LocalDate.parse(v.toString(), DateTimeFormatter.BASIC_ISO_DATE) }.getOrNull()

    /** Returns null if the JSON is not one of the two supported files. */
    fun parse(json: JSONObject, zone: ZoneId): ParsedData? = when {
        json.has(CYCLES_KEY) -> parsePeriods(json, zone)
        json.has(DAYS_KEY) -> parseFlow(json, zone)
        else -> null
    }

    /** One period per confirmed cycle; cycleEndDate is the last period day (inclusive). */
    private fun parsePeriods(json: JSONObject, zone: ZoneId): ParsedData {
        val list = json.getJSONArray(CYCLES_KEY)
        val result = ArrayList<Record>()
        var unconfirmed = 0
        var unreadable = 0
        for (i in 0 until list.length()) {
            val c = list.optJSONObject(i) ?: continue
            if (!c.optBoolean("isUserConfirmed", false)) { unconfirmed++; continue }
            val startKey = c.optLong("cycleStartDate", 0)
            val first = dateKey(startKey)
            val last = dateKey(c.optLong("cycleEndDate", 0))
            if (first == null || last == null || last.isBefore(first)) { unreadable++; continue }
            val start = first.atStartOfDay(zone).toInstant()
            val end = last.plusDays(1).atStartOfDay(zone).toInstant()
            // Health Connect rejects periods longer than 31 days.
            val record = runCatching {
                MenstruationPeriodRecord(
                    startTime = start,
                    startZoneOffset = zone.rules.getOffset(start),
                    endTime = end,
                    endZoneOffset = zone.rules.getOffset(end),
                    metadata = meta("period-$startKey")
                )
            }.getOrNull()
            if (record == null) unreadable++ else result += record
        }
        return ParsedData(
            DataKind.PERIODS,
            result.distinctBy { it.metadata.clientRecordId }.sortedBy { (it as MenstruationPeriodRecord).startTime },
            unreadable = unreadable,
            unconfirmed = unconfirmed
        )
    }

    /** Period app flow level -> Health Connect flow, null if there is none. */
    internal fun flow(level: Int): Int? = when (level) {
        1 -> MenstruationFlowRecord.FLOW_LIGHT
        2 -> MenstruationFlowRecord.FLOW_MEDIUM
        3, 4 -> MenstruationFlowRecord.FLOW_HEAVY
        else -> null
    }

    /** One flow entry per day that has a flow value, at local noon. Everything else is ignored. */
    private fun parseFlow(json: JSONObject, zone: ZoneId): ParsedData {
        val list = json.getJSONArray(DAYS_KEY)
        val result = ArrayList<Record>()
        var unreadable = 0
        for (i in 0 until list.length()) {
            val e = list.optJSONObject(i) ?: continue
            val flow = flow(e.optInt("flow", 0)) ?: continue
            val key = e.optLong("entrydatekey", 0)
            val day = dateKey(key)
            if (day == null) { unreadable++; continue }
            val time = day.atTime(12, 0).atZone(zone).toInstant()
            result += MenstruationFlowRecord(
                time = time,
                zoneOffset = zone.rules.getOffset(time),
                flow = flow,
                metadata = meta("flow-$key")
            )
        }
        return ParsedData(
            DataKind.FLOW,
            result.distinctBy { it.metadata.clientRecordId }.sortedBy { (it as MenstruationFlowRecord).time },
            unreadable = unreadable
        )
    }
}
