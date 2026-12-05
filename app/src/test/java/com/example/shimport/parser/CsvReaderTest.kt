package com.example.shimport.parser

import org.junit.Assert.assertEquals
import org.junit.Test

class CsvReaderTest {
    private fun rows(text: String) = CsvReader(Fixtures.reader(text)).asSequence().toList()

    @Test fun `quoted fields with commas, quotes and line breaks`() {
        assertEquals(
            listOf(listOf("a", "b, c", "say \"hi\"", "line\nbreak"), listOf("1", "", "3", "")),
            rows("a,\"b, c\",\"say \"\"hi\"\"\",\"line\nbreak\"\r\n1,,3,\n")
        )
    }

    @Test fun `blank lines are skipped`() {
        assertEquals(listOf(listOf("x"), listOf("y")), rows("x\n\n\ny\n"))
    }
}
