package com.example.shimport.health

import androidx.health.connect.client.records.MenstruationFlowRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.metadata.Metadata
import com.example.shimport.parser.Fixtures.berlin
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class RecordSpansTest {
    private fun sleep(id: String, start: String, end: String) = SleepSessionRecord(
        startTime = Instant.parse(start), startZoneOffset = ZoneOffset.UTC,
        endTime = Instant.parse(end), endZoneOffset = ZoneOffset.UTC,
        metadata = Metadata.manualEntry(clientRecordId = id)
    )

    @Test fun `overlapping copies keep the longest`() {
        val whole = sleep("whole", "2026-03-01T22:00:00Z", "2026-03-02T06:00:00Z")
        val part = sleep("part", "2026-03-02T01:00:00Z", "2026-03-02T03:00:00Z")
        val other = sleep("other", "2026-03-02T22:00:00Z", "2026-03-03T06:00:00Z")
        val (kept, merged) = RecordSpans.mergeOverlapping(listOf(part, other, whole), berlin)
        assertEquals(listOf("whole", "other"), kept.map { it.metadata.clientRecordId })
        assertEquals(1, merged)
    }

    @Test fun `flow counts as its whole local day for duplicate checks`() {
        val flow = MenstruationFlowRecord(
            time = LocalDate.of(2026, 3, 27).atTime(12, 0).atZone(berlin).toInstant(),
            zoneOffset = ZoneOffset.ofHours(1),
            flow = MenstruationFlowRecord.FLOW_LIGHT,
            metadata = Metadata.manualEntry(clientRecordId = "flow-20260327")
        )
        val (start, end) = RecordSpans.span(flow, berlin)
        assertEquals(LocalDate.of(2026, 3, 27).atStartOfDay(berlin).toInstant(), start)
        assertEquals(LocalDate.of(2026, 3, 28).atStartOfDay(berlin).toInstant(), end)

        // Another app logged flow the same morning: ours is skipped.
        val morning = LocalDate.of(2026, 3, 27).atTime(8, 0).atZone(berlin).toInstant()
        val (skip, keep) = RecordSpans.splitOverlapping(listOf(flow), listOf(morning to morning.plusSeconds(1)), berlin)
        assertEquals(1, skip.size)
        assertEquals(0, keep.size)
    }
}
