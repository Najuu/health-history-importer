package com.example.shimport.parser

import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord
import com.example.shimport.model.DataKind
import com.example.shimport.parser.Fixtures.berlin
import com.example.shimport.parser.Fixtures.reader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class SamsungHealthParserTest {

    @Test fun `steps keep the larger of the two rows per day and skip zero days`() {
        val data = SamsungHealthParser.parse(reader(Fixtures.steps), berlin)!!
        assertEquals(DataKind.STEPS, data.kind)
        val steps = data.records.map { it as StepsRecord }
        assertEquals(listOf(1500L, 800L), steps.map { it.count })
        assertEquals(1, data.unreadable)
    }

    @Test fun `steps cover the whole local day`() {
        val first = SamsungHealthParser.parse(reader(Fixtures.steps), berlin)!!.records.first() as StepsRecord
        assertEquals(LocalDate.of(2026, 3, 1).atStartOfDay(berlin).toInstant(), first.startTime)
        assertEquals(LocalDate.of(2026, 3, 2).atStartOfDay(berlin).toInstant(), first.endTime)
        assertEquals(ZoneOffset.ofHours(1), first.startZoneOffset)
        assertEquals("samsung-steps-2026-03-01", first.metadata.clientRecordId)
        assertEquals(1L, first.metadata.clientRecordVersion)
    }

    @Test fun `sleep times are UTC and use the row's time_offset`() {
        val data = SamsungHealthParser.parse(reader(Fixtures.sleep), berlin)!!
        val sleep = data.records.map { it as SleepSessionRecord }.sortedBy { it.startTime }
        assertEquals(3, sleep.size) // bad time and end-before-start rows dropped
        assertEquals(1, data.unreadable)
        assertEquals(Instant.parse("2026-03-01T22:30:00Z"), sleep[0].startTime)
        assertEquals(ZoneOffset.ofHours(1), sleep[0].startZoneOffset)
        assertEquals(ZoneOffset.ofHours(2), sleep[1].startZoneOffset)
        // No offset in the row: falls back to the zone's offset at that moment (summer time).
        assertEquals(ZoneOffset.ofHours(2), sleep[2].startZoneOffset)
        assertEquals("samsung-sleep-uuid-1", sleep[0].metadata.clientRecordId)
    }

    @Test fun `exercise maps known codes, keeps quoted titles and reports unknown codes`() {
        val data = SamsungHealthParser.parse(reader(Fixtures.exercise), berlin)!!
        val ex = data.records.map { it as ExerciseSessionRecord }.sortedBy { it.startTime }
        assertEquals(2, ex.size) // duplicate uuid dropped
        assertEquals(ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, ex[0].exerciseType)
        assertEquals("Morning run, \"park\"", ex[0].title)
        assertEquals(ExerciseSessionRecord.EXERCISE_TYPE_OTHER_WORKOUT, ex[1].exerciseType)
        assertNull(ex[1].title)
        assertEquals(mapOf("99999" to 1), data.unknownExerciseCodes)
    }

    @Test fun `weight reads epoch millis, skips zero and duplicates, handles negative offsets`() {
        val data = SamsungHealthParser.parse(reader(Fixtures.weight), berlin)!!
        val w = data.records.map { it as WeightRecord }.sortedBy { it.time }
        assertEquals(2, w.size)
        assertEquals(Instant.ofEpochMilli(1772352000000), w[0].time)
        assertEquals(63.5, w[0].weight.inKilograms, 0.001)
        assertEquals(ZoneOffset.ofHoursMinutes(-3, -30), w[1].zoneOffset)
    }

    @Test fun `unknown title line is not a Samsung file`() {
        assertNull(SamsungHealthParser.parse(reader("com.samsung.shealth.stress,1,1\na,b\n"), berlin))
    }

    @Test fun `export file names are recognised`() {
        assertTrue(SamsungHealthParser.isExportFileName("com.samsung.shealth.sleep.20261205123456.csv"))
        assertTrue(SamsungHealthParser.isExportFileName("com.samsung.health.weight.20261205123456.csv"))
        assertTrue(SamsungHealthParser.isExportFileName("com.samsung.shealth.tracker.pedometer_day_summary.20261205123456.csv"))
        assertFalse(SamsungHealthParser.isExportFileName("com.samsung.shealth.exercise.weather.20261205123456.csv"))
        assertFalse(SamsungHealthParser.isExportFileName("com.samsung.shealth.sleep_stage.20261205123456.csv"))
    }
}
