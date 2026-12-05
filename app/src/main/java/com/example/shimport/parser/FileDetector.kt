package com.example.shimport.parser

import com.example.shimport.model.ParsedData
import org.json.JSONException
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStream
import java.time.ZoneId

/** Recognises a supported export file by its content and parses it. */
object FileDetector {

    /** True for file names worth picking up when the user chooses a whole export folder. */
    fun isExportFileName(name: String) =
        SamsungHealthParser.isExportFileName(name) || PeriodCalendarParser.isExportFileName(name)

    /** Returns null if the file is not a supported export. */
    fun parse(input: InputStream, zone: ZoneId): ParsedData? =
        input.bufferedReader().use { parse(it, zone) }

    fun parse(reader: BufferedReader, zone: ZoneId): ParsedData? {
        // Look at the first real character: '{' means JSON, anything else is treated as Samsung CSV.
        reader.mark(1024)
        var c: Int
        do { c = reader.read() } while (c != -1 && (c == 0xFEFF || Character.isWhitespace(c)))
        reader.reset()
        if (c == -1) return null
        if (c == '{'.code) {
            val text = reader.readText().removePrefix("﻿")
            val json = try { JSONObject(text) } catch (e: JSONException) { return null }
            return PeriodCalendarParser.parse(json, zone)
        }
        // Skip a byte order mark so the title line is read correctly.
        reader.mark(1)
        if (reader.read() != 0xFEFF) reader.reset()
        return SamsungHealthParser.parse(reader, zone)
    }
}
