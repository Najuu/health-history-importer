package com.example.shimport.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.records.Record
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.shimport.R
import com.example.shimport.health.HealthConnectWriter
import com.example.shimport.health.RecordSpans
import com.example.shimport.model.DataKind
import com.example.shimport.model.ParsedData
import com.example.shimport.parser.FileDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZoneId

enum class Screen { WELCOME, CONNECT, CHOOSE, PREVIEW, IMPORTING, DONE, PRIVACY }

/** One data type found in the picked files, ready to import. */
data class PreviewItem(
    val kind: DataKind,
    /** Records that will be written, sorted by time. */
    val records: List<Record>,
    val skippedOtherApps: Int,
    val mergedCopies: Int,
    val unreadable: Int,
    val unconfirmed: Int,
    val unknownExerciseCodes: Map<String, Int>,
    val hasPermission: Boolean,
    val included: Boolean,
)

data class Progress(val done: Int, val total: Int)

data class ResultItem(val kind: DataKind, val written: Int, val rejected: Int, val error: String?)

data class UiState(
    val screen: Screen,
    val sdkStatus: Int = HealthConnectClient.SDK_UNAVAILABLE,
    val granted: Set<String> = emptySet(),
    /** Non-null while something runs in the background; the text says what. */
    val busy: String? = null,
    val previews: List<PreviewItem> = emptyList(),
    val unrecognised: List<String> = emptyList(),
    val chooseError: String? = null,
    /** Names of picked files that were recognised in the last load. */
    val recognised: List<String> = emptyList(),
    /** A picked JSON file was not in the supported period backup format. */
    val unsupportedJson: Boolean = false,
    /** True once this app has written something to Health Connect. */
    val hasImported: Boolean = false,
    /** The last import skipped or merged entries overlapping recent days. */
    val recentOverlap: Boolean = false,
    val progress: Map<DataKind, Progress> = emptyMap(),
    val results: List<ResultItem> = emptyList(),
    /** Text of an info dialog to show, e.g. the result of a clean-up. */
    val dialog: String? = null,
    /** Screen to go back to from the privacy policy. */
    val privacyReturn: Screen = Screen.WELCOME,
) {
    val allGranted get() = granted.containsAll(HealthConnectWriter.allPermissions)
    val anyGranted get() = DataKind.entries.any { HealthConnectWriter.hasAccess(it, granted) }
}

class ImportViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = app.getSharedPreferences("app", Context.MODE_PRIVATE)
    private val writer = HealthConnectWriter(app)
    private val zone get() = ZoneId.systemDefault()

    private val _state = MutableStateFlow(
        UiState(screen = if (prefs.getBoolean("welcomed", false)) Screen.CONNECT else Screen.WELCOME)
    )
    val state: StateFlow<UiState> = _state.asStateFlow()

    private fun str(id: Int, vararg args: Any) = getApplication<Application>().getString(id, *args)

    // ------------------------------------------------------------ navigation

    fun go(screen: Screen) = _state.update {
        if (screen == Screen.PRIVACY) it.copy(screen = screen, privacyReturn = it.screen) else it.copy(screen = screen)
    }

    /** Returns false if there is nowhere to go back to (the activity should close). */
    fun back(): Boolean {
        val s = _state.value
        val target = when (s.screen) {
            Screen.WELCOME -> return false
            Screen.CONNECT -> Screen.WELCOME
            Screen.CHOOSE -> Screen.CONNECT
            Screen.PREVIEW, Screen.DONE -> Screen.CHOOSE
            Screen.IMPORTING -> return true
            Screen.PRIVACY -> s.privacyReturn
        }
        go(target)
        return true
    }

    fun finishWelcome() {
        prefs.edit().putBoolean("welcomed", true).apply()
        go(Screen.CONNECT)
    }

    fun dismissDialog() = _state.update { it.copy(dialog = null) }

    // ------------------------------------------------------------ Health Connect

    fun refreshHealthConnect() {
        val status = HealthConnectClient.getSdkStatus(getApplication())
        _state.update { it.copy(sdkStatus = status) }
        if (status != HealthConnectClient.SDK_AVAILABLE) return
        viewModelScope.launch {
            val granted = runCatching { writer.grantedPermissions() }.getOrDefault(emptySet())
            _state.update { it.copy(granted = granted) }
            val has = runCatching { writer.hasImportedData(granted) }.getOrDefault(false)
            _state.update { it.copy(hasImported = has) }
        }
    }

    fun onPermissionsResult(granted: Set<String>) {
        _state.update { it.copy(granted = it.granted + granted) }
        refreshHealthConnect()
    }

    // ------------------------------------------------------------ choosing files

    fun loadFolder(uri: Uri) = load {
        val tree = DocumentFile.fromTreeUri(getApplication(), uri) ?: return@load emptyList()
        fun candidates(dir: DocumentFile) =
            dir.listFiles().filter { it.isFile && FileDetector.isExportFileName(it.name ?: "") }
        // The user may pick the export folder itself or the folder above it.
        val found = candidates(tree).ifEmpty {
            tree.listFiles().filter { it.isDirectory }.flatMap { candidates(it) }
        }
        found.map { (it.name ?: "?") to it.uri }
    }

    fun loadFiles(uris: List<Uri>) = load {
        uris.map { (DocumentFile.fromSingleUri(getApplication(), it)?.name ?: it.lastPathSegment ?: "?") to it }
    }

    private fun load(findSources: suspend () -> List<Pair<String, Uri>>) {
        if (_state.value.busy != null) return
        _state.update { it.copy(busy = str(R.string.busy_reading), chooseError = null) }
        viewModelScope.launch {
            try {
                val sources = withContext(Dispatchers.IO) { findSources() }
                if (sources.isEmpty()) {
                    _state.update { it.copy(busy = null, chooseError = str(R.string.choose_nothing_found)) }
                    return@launch
                }
                val zone = zone
                val parsed = withContext(Dispatchers.IO) {
                    sources.map { (name, uri) ->
                        name to runCatching {
                            getApplication<Application>().contentResolver.openInputStream(uri)!!.use { FileDetector.parse(it, zone) }
                        }.getOrNull()
                    }
                }
                val unrecognised = parsed.filter { it.second == null }.map { it.first }
                val unsupportedJson = unrecognised.any { it.endsWith(".json", ignoreCase = true) }
                val recognisedNames = parsed.filter { it.second != null }.map { it.first }
                val data = parsed.mapNotNull { it.second }
                if (data.isEmpty()) {
                    _state.update {
                        it.copy(busy = null, chooseError = str(R.string.choose_not_supported, unrecognised.joinToString()) +
                            if (unsupportedJson) "\n" + str(R.string.period_format_unsupported) else "")
                    }
                    return@launch
                }
                _state.update { it.copy(busy = str(R.string.busy_checking)) }
                val previews = buildPreviews(data)
                _state.update {
                    it.copy(busy = null, previews = previews, unrecognised = unrecognised,
                        recognised = recognisedNames, unsupportedJson = unsupportedJson, screen = Screen.PREVIEW)
                }
            } catch (e: Exception) {
                _state.update { it.copy(busy = null, chooseError = str(R.string.error_generic, e.message ?: e::class.simpleName ?: "")) }
            }
        }
    }

    private suspend fun buildPreviews(data: List<ParsedData>): List<PreviewItem> {
        val granted = _state.value.granted
        val zone = zone
        return data.groupBy { it.kind }.toSortedMap().map { (kind, list) ->
            val all = list.flatMap { it.records }.distinctBy { it.metadata.clientRecordId }
            val (unique, merged) = withContext(Dispatchers.Default) { RecordSpans.mergeOverlapping(all, zone) }
            val access = HealthConnectWriter.hasAccess(kind, granted)
            val others = if (access) runCatching { writer.otherAppSpans(kind) }.getOrDefault(emptyList()) else emptyList()
            val (skipped, keep) = RecordSpans.splitOverlapping(unique, others, zone)
            PreviewItem(
                kind = kind,
                records = keep,
                skippedOtherApps = skipped.size,
                mergedCopies = merged,
                unreadable = list.sumOf { it.unreadable },
                unconfirmed = list.sumOf { it.unconfirmed },
                unknownExerciseCodes = list.flatMap { it.unknownExerciseCodes.entries }
                    .groupBy({ it.key }, { it.value }).mapValues { it.value.sum() },
                hasPermission = access,
                included = access && keep.isNotEmpty(),
            )
        }
    }

    fun setIncluded(kind: DataKind, included: Boolean) = _state.update { s ->
        s.copy(previews = s.previews.map { if (it.kind == kind) it.copy(included = included) else it })
    }

    // ------------------------------------------------------------ importing

    fun startImport() {
        val items = _state.value.previews.filter { it.included && it.records.isNotEmpty() }
        if (items.isEmpty()) return
        val overlap = _state.value.previews.any { it.skippedOtherApps > 0 || it.mergedCopies > 0 }
        _state.update { s ->
            s.copy(screen = Screen.IMPORTING, recentOverlap = overlap, results = emptyList(),
                progress = items.associate { it.kind to Progress(0, it.records.size) })
        }
        viewModelScope.launch {
            val results = ArrayList<ResultItem>()
            for (item in items) {
                val total = item.records.size
                results += try {
                    val r = writer.insert(item.records) { done ->
                        _state.update { it.copy(progress = it.progress + (item.kind to Progress(done, total))) }
                    }
                    ResultItem(item.kind, r.written, r.rejected, r.firstError)
                } catch (e: Exception) {
                    ResultItem(item.kind, 0, total, e.message ?: e::class.simpleName)
                }
                _state.update { it.copy(progress = it.progress + (item.kind to Progress(total, total))) }
            }
            _state.update { it.copy(screen = Screen.DONE, results = results, previews = emptyList(), hasImported = true) }
        }
    }

    // ------------------------------------------------------------ clean-up

    fun removeDuplicates() = cleanUp(R.string.busy_removing_duplicates, R.string.duplicates_none) { writer.removeDuplicates(it) }

    fun removeAllImported() = cleanUp(R.string.busy_removing_all, R.string.remove_all_none) { writer.removeAllImported(it) }

    private fun cleanUp(busyText: Int, noneText: Int, action: suspend (Set<String>) -> Map<DataKind, Int>) {
        if (_state.value.busy != null) return
        if (_state.value.sdkStatus != HealthConnectClient.SDK_AVAILABLE) {
            _state.update { it.copy(dialog = str(R.string.hc_unavailable_title)) }
            return
        }
        _state.update { it.copy(busy = str(busyText)) }
        viewModelScope.launch {
            val text = try {
                val granted = writer.grantedPermissions()
                val removed = action(granted)
                if (removed.isEmpty()) str(noneText)
                else str(R.string.removed_summary) + "\n" + removed.entries.joinToString("\n") { (kind, n) ->
                    "• " + str(kindName(kind)) + ": " + n
                }
            } catch (e: Exception) {
                str(R.string.error_generic, e.message ?: e::class.simpleName ?: "")
            }
            val has = runCatching { writer.hasImportedData(writer.grantedPermissions()) }.getOrDefault(false)
            _state.update { it.copy(busy = null, dialog = text, hasImported = has) }
        }
    }
}

fun kindName(kind: DataKind): Int = when (kind) {
    DataKind.STEPS -> R.string.kind_steps
    DataKind.WORKOUTS -> R.string.kind_workouts
    DataKind.SLEEP -> R.string.kind_sleep
    DataKind.WEIGHT -> R.string.kind_weight
    DataKind.PERIODS -> R.string.kind_periods
    DataKind.FLOW -> R.string.kind_flow
}
