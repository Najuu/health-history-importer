package com.example.shimport.parser

import androidx.health.connect.client.records.MenstruationFlowRecord
import androidx.health.connect.client.records.MenstruationPeriodRecord
import com.example.shimport.model.DataKind
import com.example.shimport.parser.Fixtures.berlin
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

class PeriodCalendarParserTest {

    private fun periods() = PeriodCalendarParser.parse(JSONObject(Fixtures.cycles), berlin)!!

    @Test fun `only confirmed, valid cycles become periods`() {
        val data = periods()
        assertEquals(DataKind.PERIODS, data.kind)
        assertEquals(2, data.records.size)
        assertEquals(1, data.unconfirmed)
        // end before start, and a 60-day "period" Health Connect would reject
        assertEquals(2, data.unreadable)
    }

    @Test fun `period runs from local midnight to midnight after the last day`() {
        val p = periods().records.map { it as MenstruationPeriodRecord }.last()
        assertEquals(LocalDate.of(2026, 11, 13).atStartOfDay(berlin).toInstant(), p.startTime)
        assertEquals(LocalDate.of(2026, 11, 19).atStartOfDay(berlin).toInstant(), p.endTime)
        assertEquals("period-20261113", p.metadata.clientRecordId)
        assertEquals(1L, p.metadata.clientRecordVersion)
    }

    @Test fun `period across the summer time switch keeps both offsets`() {
        val p = periods().records.map { it as MenstruationPeriodRecord }.first()
        assertEquals(ZoneOffset.ofHours(1), p.startZoneOffset)
        assertEquals(ZoneOffset.ofHours(2), p.endZoneOffset)
    }

    @Test fun `flow levels map to Health Connect at local noon`() {
        val data = PeriodCalendarParser.parse(JSONObject(Fixtures.days), berlin)!!
        assertEquals(DataKind.FLOW, data.kind)
        val flow = data.records.map { it as MenstruationFlowRecord }
        assertEquals(
            listOf(
                MenstruationFlowRecord.FLOW_LIGHT, MenstruationFlowRecord.FLOW_MEDIUM,
                MenstruationFlowRecord.FLOW_HEAVY, MenstruationFlowRecord.FLOW_HEAVY
            ),
            flow.map { it.flow }
        )
        assertEquals(LocalDate.of(2026, 3, 27).atTime(LocalTime.NOON).atZone(berlin).toInstant(), flow[0].time)
        assertEquals("flow-20260327", flow[0].metadata.clientRecordId)
        assertEquals(1, data.unreadable) // 20261399 is not a date
    }

    @Test fun `other JSON is not a period file`() {
        assertNull(PeriodCalendarParser.parse(JSONObject("""{"settings":{}}"""), berlin))
    }

    @Test fun `date keys`() {
        assertEquals(LocalDate.of(2020, 8, 23), PeriodCalendarParser.dateKey(20200823))
        assertNull(PeriodCalendarParser.dateKey(0))
        assertNull(PeriodCalendarParser.dateKey(20200230))
    }
}
