package com.example.shimport.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.metadata.DataOrigin
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.example.shimport.model.DataKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant

data class InsertResult(val written: Int, val rejected: Int, val firstError: String?)

/** Everything that talks to Health Connect. All calls run on the IO dispatcher. */
class HealthConnectWriter(private val context: Context) {

    private val client by lazy { HealthConnectClient.getOrCreate(context) }

    companion object {
        /** How far back to look for data that other apps already wrote. */
        const val RECENT_DAYS = 30L

        fun readPermission(kind: DataKind) = HealthPermission.getReadPermission(kind.recordType)
        fun writePermission(kind: DataKind) = HealthPermission.getWritePermission(kind.recordType)

        val allPermissions: Set<String> =
            DataKind.entries.flatMap { listOf(readPermission(it), writePermission(it)) }.toSet()

        fun hasAccess(kind: DataKind, granted: Set<String>) =
            readPermission(kind) in granted && writePermission(kind) in granted
    }

    suspend fun grantedPermissions(): Set<String> = withContext(Dispatchers.IO) {
        client.permissionController.getGrantedPermissions()
    }

    private suspend fun readAll(kind: DataKind, filter: TimeRangeFilter, origins: Set<DataOrigin> = emptySet()): List<Record> {
        val all = ArrayList<Record>()
        var token: String? = null
        do {
            val response = client.readRecords(
                ReadRecordsRequest(recordType = kind.recordType, timeRangeFilter = filter, dataOriginFilter = origins, pageToken = token)
            )
            all += response.records
            token = response.pageToken
        } while (token != null)
        return all
    }

    /** Records of [kind] in the last [RECENT_DAYS] days, split into (ours, from other apps). */
    private suspend fun recentRecords(kind: DataKind): Pair<List<Record>, List<Record>> {
        val now = Instant.now()
        val filter = TimeRangeFilter.between(now.minus(Duration.ofDays(RECENT_DAYS + 1)), now.plus(Duration.ofDays(1)))
        return readAll(kind, filter).partition { it.metadata.dataOrigin.packageName == context.packageName }
    }

    /** Spans of recent [kind] data written by other apps (the phone itself, Health Sync, ...). */
    suspend fun otherAppSpans(kind: DataKind): List<Span> = withContext(Dispatchers.IO) {
        recentRecords(kind).second.map { RecordSpans.span(it) }
    }

    /** Inserts in chunks; a chunk that fails is retried one record at a time. */
    suspend fun insert(records: List<Record>, onProgress: (Int) -> Unit): InsertResult = withContext(Dispatchers.IO) {
        var written = 0
        var rejected = 0
        var firstError: String? = null
        records.chunked(200).forEach { chunk ->
            try {
                client.insertRecords(chunk)
                written += chunk.size
            } catch (e: Exception) {
                if (e is SecurityException) throw e
                for (r in chunk) {
                    try {
                        client.insertRecords(listOf(r))
                        written++
                    } catch (e2: Exception) {
                        if (firstError == null) firstError = e2.message
                        rejected++
                    }
                }
            }
            onProgress(written + rejected)
        }
        InsertResult(written, rejected, firstError)
    }

    /** Deletes our own recent records that overlap data from another app. Returns counts per kind. */
    suspend fun removeDuplicates(granted: Set<String>): Map<DataKind, Int> = withContext(Dispatchers.IO) {
        val removed = LinkedHashMap<DataKind, Int>()
        for (kind in DataKind.entries) {
            if (!hasAccess(kind, granted)) continue
            val (ours, others) = recentRecords(kind)
            val otherSpans = others.map { RecordSpans.span(it) }
            val doubles = RecordSpans.splitOverlapping(ours, otherSpans).first
            if (doubles.isEmpty()) continue
            client.deleteRecords(kind.recordType, doubles.map { it.metadata.id }, emptyList())
            removed[kind] = doubles.size
        }
        removed
    }

    /** True if this app has written at least one record (cheap: reads one record per kind). */
    suspend fun hasImportedData(granted: Set<String>): Boolean = withContext(Dispatchers.IO) {
        val everything = TimeRangeFilter.between(Instant.parse("1900-01-01T00:00:00Z"), Instant.now().plus(Duration.ofDays(400)))
        val ours = setOf(DataOrigin(context.packageName))
        DataKind.entries.any { kind ->
            readPermission(kind) in granted && client.readRecords(
                ReadRecordsRequest(recordType = kind.recordType, timeRangeFilter = everything, dataOriginFilter = ours, pageSize = 1)
            ).records.isNotEmpty()
        }
    }

    /** Deletes every record this app ever wrote. Returns counts per kind. */
    suspend fun removeAllImported(granted: Set<String>): Map<DataKind, Int> = withContext(Dispatchers.IO) {
        val everything = TimeRangeFilter.between(Instant.parse("1900-01-01T00:00:00Z"), Instant.now().plus(Duration.ofDays(400)))
        val ours = setOf(DataOrigin(context.packageName))
        val removed = LinkedHashMap<DataKind, Int>()
        for (kind in DataKind.entries) {
            if (writePermission(kind) !in granted) continue
            val ids = if (readPermission(kind) in granted) readAll(kind, everything, ours).map { it.metadata.id } else emptyList()
            if (ids.isNotEmpty()) ids.chunked(500).forEach { client.deleteRecords(kind.recordType, it, emptyList()) }
            // Also delete by time range: Health Connect limits this to records of the calling app.
            client.deleteRecords(kind.recordType, everything)
            if (ids.isNotEmpty()) removed[kind] = ids.size
        }
        removed
    }
}
