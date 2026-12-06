package com.example.shimport.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.shimport.R
import com.example.shimport.health.HealthConnectWriter
import com.example.shimport.model.DataKind

private const val HC_PACKAGE = "com.google.android.apps.healthdata"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(vm: ImportViewModel, onExit: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshHealthConnect() }
    BackHandler { if (!vm.back()) onExit() }

    var confirmRemoveAll by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(titleFor(state.screen))) },
                navigationIcon = {
                    if (state.screen != Screen.WELCOME && state.screen != Screen.IMPORTING) {
                        IconButton(onClick = { vm.back() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                        }
                    }
                },
                actions = {
                    if (state.screen != Screen.IMPORTING) {
                        OverflowMenu(
                            hasImported = state.hasImported,
                            onDuplicates = vm::removeDuplicates,
                            onRemoveAll = { confirmRemoveAll = true },
                            onPrivacy = { vm.go(Screen.PRIVACY) },
                        )
                    }
                }
            )
        }
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (state.screen) {
                Screen.WELCOME -> WelcomeScreen(state.hasImported, onStart = vm::finishWelcome, onRemoveAll = { confirmRemoveAll = true }, onFixDoubles = vm::removeDuplicates, onPrivacy = { vm.go(Screen.PRIVACY) })
                Screen.CONNECT -> ConnectScreen(state, vm)
                Screen.CHOOSE -> ChooseScreen(state, vm)
                Screen.PREVIEW -> PreviewScreen(state, vm)
                Screen.IMPORTING -> ImportingScreen(state)
                Screen.DONE -> DoneScreen(state, onMore = { vm.go(Screen.CHOOSE) }, onOpenHc = { openHealthConnect(context) },
                    onFixDoubles = vm::removeDuplicates)
                Screen.PRIVACY -> PrivacyPolicy(Modifier.fillMaxSize())
            }
            state.busy?.let { BusyOverlay(it) }
        }
    }

    if (confirmRemoveAll) {
        AlertDialog(
            onDismissRequest = { confirmRemoveAll = false },
            icon = { Icon(Icons.Default.Warning, null) },
            title = { Text(stringResource(R.string.remove_all_title)) },
            text = { Text(stringResource(R.string.remove_all_text)) },
            confirmButton = {
                TextButton(onClick = { confirmRemoveAll = false; vm.removeAllImported() }) {
                    Text(stringResource(R.string.remove_all_confirm))
                }
            },
            dismissButton = { TextButton(onClick = { confirmRemoveAll = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }
    state.dialog?.let { text ->
        AlertDialog(
            onDismissRequest = vm::dismissDialog,
            text = { Text(text) },
            confirmButton = { TextButton(onClick = vm::dismissDialog) { Text(stringResource(R.string.ok)) } }
        )
    }
}

private fun titleFor(screen: Screen) = when (screen) {
    Screen.WELCOME -> R.string.app_name
    Screen.CONNECT -> R.string.title_connect
    Screen.CHOOSE -> R.string.title_choose
    Screen.PREVIEW -> R.string.title_preview
    Screen.IMPORTING -> R.string.title_importing
    Screen.DONE -> R.string.title_done
    Screen.PRIVACY -> R.string.title_privacy
}

@Composable
private fun OverflowMenu(hasImported: Boolean, onDuplicates: () -> Unit, onRemoveAll: () -> Unit, onPrivacy: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.more)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text(stringResource(R.string.menu_duplicates)) }, enabled = hasImported, onClick = { open = false; onDuplicates() })
            DropdownMenuItem(text = { Text(stringResource(R.string.menu_remove_all)) }, enabled = hasImported, onClick = { open = false; onRemoveAll() })
            DropdownMenuItem(text = { Text(stringResource(R.string.menu_privacy)) }, onClick = { open = false; onPrivacy() })
        }
    }
}

@Composable
private fun BusyOverlay(text: String) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            CircularProgressIndicator()
            Spacer(Modifier.height(16.dp))
            Text(text, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

/** Scrollable column with the standard page padding and a bottom action area. */
@Composable
private fun Page(
    modifier: Modifier = Modifier,
    actions: @Composable ColumnScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) { content() }
        Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { actions() }
    }
}

@Composable
private fun InfoRow(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

// ------------------------------------------------------------------ welcome

@Composable
private fun WelcomeScreen(hasImported: Boolean, onStart: () -> Unit, onRemoveAll: () -> Unit, onFixDoubles: () -> Unit, onPrivacy: () -> Unit) {
    Page(actions = {
        Button(onClick = onStart, modifier = Modifier.fillMaxWidth()) { Text(stringResource(if (hasImported) R.string.done_more else R.string.welcome_start)) }
        TextButton(onClick = onPrivacy, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.menu_privacy)) }
    }) {
        Text(stringResource(R.string.welcome_headline), style = MaterialTheme.typography.headlineMedium)
        Text(stringResource(R.string.welcome_body), style = MaterialTheme.typography.bodyLarge)
        if (hasImported) ManageCard(onFixDoubles, onRemoveAll)
        ElevatedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.welcome_supported), style = MaterialTheme.typography.titleMedium)
                InfoRow(Icons.Default.CheckCircle, stringResource(R.string.welcome_samsung))
                InfoRow(Icons.Default.CheckCircle, stringResource(R.string.welcome_period))
            }
        }
        Card(
            Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        ) {
            Column(Modifier.padding(16.dp)) {
                InfoRow(Icons.Default.Lock, stringResource(R.string.welcome_privacy))
            }
        }
        Text(stringResource(R.string.welcome_backup_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ------------------------------------------------------------------ connect

@Composable
private fun ConnectScreen(state: UiState, vm: ImportViewModel) {
    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) { vm.onPermissionsResult(it) }

    when (state.sdkStatus) {
        HealthConnectClient.SDK_AVAILABLE -> Page(actions = {
            if (!state.allGranted) {
                Button(onClick = { permissionLauncher.launch(HealthConnectWriter.allPermissions) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.connect_allow))
                }
            }
            if (state.anyGranted) {
                val next = @Composable { Text(stringResource(R.string.next)) }
                if (state.allGranted) Button(onClick = { vm.go(Screen.CHOOSE) }, modifier = Modifier.fillMaxWidth()) { next() }
                else OutlinedButton(onClick = { vm.go(Screen.CHOOSE) }, modifier = Modifier.fillMaxWidth()) { next() }
            }
            if (!state.allGranted) {
                TextButton(onClick = { openHealthConnect(context) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.connect_open_settings))
                }
            }
        }) {
            Text(stringResource(R.string.connect_body), style = MaterialTheme.typography.bodyLarge)
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Periods and flow share one permission, so show them once.
                    for (kind in DataKind.entries.filter { it != DataKind.FLOW }) {
                        val ok = HealthConnectWriter.hasAccess(kind, state.granted)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                if (ok) Icons.Default.CheckCircle else Icons.Default.Lock, null,
                                tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(stringResource(kindName(kind)), Modifier.weight(1f))
                            Text(
                                stringResource(if (ok) R.string.connect_granted else R.string.connect_not_granted),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                            )
                        }
                    }
                }
            }
            if (state.anyGranted && !state.allGranted) {
                Text(stringResource(R.string.connect_partial), style = MaterialTheme.typography.bodyMedium)
            }
        }
        HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> Page(actions = {
            Button(onClick = { openPlayStore(context) }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.hc_update_button))
            }
        }) {
            Text(stringResource(R.string.hc_update_title), style = MaterialTheme.typography.headlineSmall)
            Text(stringResource(R.string.hc_update_body), style = MaterialTheme.typography.bodyLarge)
        }
        else -> Page {
            Text(stringResource(R.string.hc_unavailable_title), style = MaterialTheme.typography.headlineSmall)
            Text(stringResource(R.string.hc_unavailable_body), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

// ------------------------------------------------------------------ choose

@Composable
private fun ChooseScreen(state: UiState, vm: ImportViewModel) {
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) vm.loadFolder(uri)
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) vm.loadFiles(uris)
    }
    val samsungStart = remember {
        DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Download/Samsung Health")
    }
    Page {
        Text(stringResource(R.string.choose_body), style = MaterialTheme.typography.bodyLarge)
        SourceCard(
            title = stringResource(R.string.choose_samsung_title),
            steps = listOf(stringResource(R.string.choose_samsung_step1), stringResource(R.string.choose_samsung_step2)),
            pickHint = stringResource(R.string.choose_samsung_pick),
            button = stringResource(R.string.choose_files),
            onClick = { filePicker.launch(arrayOf("*/*")) },
            secondaryHint = stringResource(R.string.choose_samsung_folder_hint),
            secondaryButton = stringResource(R.string.choose_files_instead),
            onSecondary = { folderPicker.launch(samsungStart) },
        )
        SourceCard(
            title = stringResource(R.string.choose_period_title),
            steps = listOf(stringResource(R.string.choose_period_step1), stringResource(R.string.choose_period_step2)),
            pickHint = stringResource(R.string.choose_period_supported),
            button = stringResource(R.string.choose_files),
            onClick = { filePicker.launch(arrayOf("*/*")) },
        )
        state.chooseError?.let {
            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
            ) {
                Text(it, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onErrorContainer)
            }
        }
    }
}

@Composable
private fun ManageCard(onFixDoubles: (() -> Unit)?, onRemoveAll: () -> Unit) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.manage_title), style = MaterialTheme.typography.titleMedium)
            if (onFixDoubles != null) OutlinedButton(onClick = onFixDoubles, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.manage_fix_doubles))
            }
            OutlinedButton(onClick = onRemoveAll, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.manage_remove_all))
            }
        }
    }
}

@Composable
private fun SourceCard(
    title: String,
    steps: List<String>,
    pickHint: String,
    button: String,
    onClick: () -> Unit,
    secondaryHint: String? = null,
    secondaryButton: String? = null,
    onSecondary: () -> Unit = {},
) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.choose_step1_title), style = MaterialTheme.typography.labelLarge)
            Text(steps[0], style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.choose_step2_title), style = MaterialTheme.typography.labelLarge)
            Text(steps[1], style = MaterialTheme.typography.bodyMedium)
            Text(pickHint, style = MaterialTheme.typography.bodyMedium)
            FilledTonalButton(onClick = onClick, modifier = Modifier.align(Alignment.End)) { Text(button) }
            if (secondaryHint != null && secondaryButton != null) {
                Text(secondaryHint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedButton(onClick = onSecondary, modifier = Modifier.align(Alignment.End)) { Text(secondaryButton) }
            }
        }
    }
}

// ------------------------------------------------------------------ preview

@Composable
private fun PreviewScreen(state: UiState, vm: ImportViewModel) {
    val total = state.previews.filter { it.included }.sumOf { it.records.size }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { Text(stringResource(R.string.preview_body), style = MaterialTheme.typography.bodyLarge) }
            items(state.previews, key = { it.kind }) { item -> PreviewCard(item) { vm.setIncluded(item.kind, it) } }
            if (state.recognised.isNotEmpty()) item {
                Text(
                    stringResource(R.string.preview_recognised, state.recognised.joinToString()),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (state.unsupportedJson) item {
                Text(stringResource(R.string.period_format_unsupported), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error)
            }
            if (state.unrecognised.isNotEmpty()) item {
                Text(
                    stringResource(R.string.preview_unrecognised, state.unrecognised.joinToString()),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Button(
            onClick = vm::startImport,
            enabled = total > 0,
            modifier = Modifier.fillMaxWidth().padding(24.dp)
        ) { Text(stringResource(R.string.preview_import, total)) }
    }
}

@Composable
private fun PreviewCard(item: PreviewItem, onToggle: (Boolean) -> Unit) {
    val context = LocalContext.current
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(kindName(item.kind)), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.preview_count, item.records.size) +
                            (Format.range(item.records)?.let { " · $it" } ?: ""),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Checkbox(
                    checked = item.included,
                    onCheckedChange = onToggle,
                    enabled = item.hasPermission && item.records.isNotEmpty()
                )
            }
            val notes = buildList {
                if (!item.hasPermission) add(stringResource(R.string.preview_no_permission))
                if (item.skippedOtherApps > 0) add(stringResource(R.string.preview_skipped_others, item.skippedOtherApps, HealthConnectWriter.RECENT_DAYS))
                if (item.mergedCopies > 0) add(stringResource(R.string.preview_merged, item.mergedCopies))
                if (item.unconfirmed > 0) add(stringResource(R.string.preview_unconfirmed, item.unconfirmed))
                if (item.unreadable > 0) add(stringResource(R.string.preview_unreadable, item.unreadable))
                if (item.unknownExerciseCodes.isNotEmpty()) add(stringResource(
                    R.string.preview_unknown_workouts,
                    item.unknownExerciseCodes.entries.joinToString { "${it.key} ×${it.value}" }
                ))
            }
            notes.forEach {
                Text("• $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (item.records.isNotEmpty()) {
                Text(stringResource(R.string.preview_first_entries), style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(top = 4.dp))
                item.records.take(3).forEach {
                    Text(Format.describe(context, it), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

// ------------------------------------------------------------------ importing / done

@Composable
private fun ImportingScreen(state: UiState) {
    Page {
        Text(stringResource(R.string.importing_body), style = MaterialTheme.typography.bodyLarge)
        for ((kind, p) in state.progress) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row {
                    Text(stringResource(kindName(kind)), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    Text("${p.done} / ${p.total}", style = MaterialTheme.typography.bodyMedium)
                }
                LinearProgressIndicator(
                    progress = { if (p.total == 0) 1f else p.done.toFloat() / p.total },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun DoneScreen(state: UiState, onMore: () -> Unit, onOpenHc: () -> Unit, onFixDoubles: () -> Unit) {
    val failed = state.results.any { it.written == 0 && it.rejected > 0 }
    Page(actions = {
        Button(onClick = onOpenHc, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.done_open_hc)) }
        OutlinedButton(onClick = onMore, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.done_more)) }
    }) {
        Icon(
            if (failed) Icons.Default.Warning else Icons.Default.CheckCircle, null,
            tint = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(56.dp).align(Alignment.CenterHorizontally)
        )
        Text(
            stringResource(if (failed) R.string.done_headline_problems else R.string.done_headline),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        ElevatedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (r in state.results) {
                    Row {
                        Text(stringResource(kindName(r.kind)), Modifier.weight(1f), fontWeight = FontWeight.Medium)
                        Text(stringResource(R.string.done_written, r.written))
                    }
                    if (r.rejected > 0) Text(
                        stringResource(R.string.done_rejected, r.rejected) + (r.error?.let { "\n$it" } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
        Text(stringResource(R.string.done_note), style = MaterialTheme.typography.bodyMedium)
        if (state.recentOverlap) OutlinedButton(onClick = onFixDoubles, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.manage_fix_doubles))
        }
    }
}

// ------------------------------------------------------------------ intents

fun openHealthConnect(context: Context) {
    try {
        context.startActivity(Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS))
    } catch (e: ActivityNotFoundException) {
        openPlayStore(context)
    }
}

private fun openPlayStore(context: Context) {
    val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$HC_PACKAGE&url=healthconnect%3A%2F%2Fonboarding"))
        .setPackage("com.android.vending")
    try {
        context.startActivity(market)
    } catch (e: ActivityNotFoundException) {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$HC_PACKAGE")))
    }
}
