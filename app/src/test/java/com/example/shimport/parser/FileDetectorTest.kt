package com.example.shimport.parser

import com.example.shimport.model.DataKind
import com.example.shimport.parser.Fixtures.berlin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FileDetectorTest {

    private fun detect(text: String) = FileDetector.parse(text.byteInputStream(), berlin)

    @Test fun `Samsung CSV with byte order mark is detected by its title line`() {
        assertEquals(DataKind.STEPS, detect("﻿" + Fixtures.steps)!!.kind)
        assertEquals(DataKind.SLEEP, detect(Fixtures.sleep)!!.kind)
        assertEquals(DataKind.WORKOUTS, detect(Fixtures.exercise)!!.kind)
        assertEquals(DataKind.WEIGHT, detect(Fixtures.weight)!!.kind)
    }

    @Test fun `period JSON is detected by its top-level key`() {
        assertEquals(DataKind.PERIODS, detect("﻿\n  " + Fixtures.cycles)!!.kind)
        assertEquals(DataKind.FLOW, detect(Fixtures.days)!!.kind)
    }

    @Test fun `unsupported files return null`() {
        assertNull(detect(""))
        assertNull(detect("""{"userData":1}"""))
        assertNull(detect("{ broken json"))
        assertNull(detect("hello,world\n1,2\n"))
    }

    @Test fun `folder scan picks Samsung CSVs and the period device files only`() {
        assertTrue(FileDetector.isExportFileName("com.samsung.shealth.exercise.20261205123456.csv"))
        assertTrue(FileDetector.isExportFileName("cyclesData_device.json"))
        assertTrue(FileDetector.isExportFileName("dayEntries_device.json"))
        assertFalse(FileDetector.isExportFileName("cyclesData_backup.json"))
        assertFalse(FileDetector.isExportFileName("settings_device.json"))
    }
}
