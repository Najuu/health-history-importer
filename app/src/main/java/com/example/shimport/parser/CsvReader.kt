package com.example.shimport.parser

import java.io.Reader

/** Minimal CSV reader: handles quoted fields with commas, quotes and line breaks. */
class CsvReader(private val reader: Reader) : Iterator<List<String>> {
    private var nextRow: List<String>? = readRow()

    override fun hasNext() = nextRow != null
    override fun next(): List<String> {
        val row = nextRow ?: throw NoSuchElementException()
        nextRow = readRow()
        return row
    }

    private fun readRow(): List<String>? {
        while (true) {
            val fields = ArrayList<String>()
            val sb = StringBuilder()
            var inQuotes = false
            var c = reader.read()
            if (c == -1) return null
            while (c != -1) {
                val ch = c.toChar()
                if (inQuotes) {
                    if (ch == '"') {
                        reader.mark(1)
                        val n = reader.read()
                        if (n == '"'.code) sb.append('"') else { inQuotes = false; if (n != -1) reader.reset() }
                    } else sb.append(ch)
                } else when (ch) {
                    '"' -> inQuotes = true
                    ',' -> { fields += sb.toString(); sb.clear() }
                    '\n' -> break
                    '\r' -> {}
                    else -> sb.append(ch)
                }
                c = reader.read()
            }
            fields += sb.toString()
            if (fields.size == 1 && fields[0].isBlank()) {
                if (c == -1) return null else continue
            }
            return fields
        }
    }
}
