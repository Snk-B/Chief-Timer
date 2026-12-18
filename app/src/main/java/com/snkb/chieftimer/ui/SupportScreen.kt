@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.snkb.chieftimer.ui

import com.snkb.chieftimer.update.readBounded

import com.snkb.chieftimer.R
import com.snkb.chieftimer.core.formatTimestamp
import android.appwidget.AppWidgetManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import com.snkb.chieftimer.data.StateRepository
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.snkb.chieftimer.core.AppState
import com.snkb.chieftimer.core.Countdown
import com.snkb.chieftimer.core.RowButton
import com.snkb.chieftimer.core.RowKind
import com.snkb.chieftimer.core.SyncLog
import com.snkb.chieftimer.core.SyncLogEntry
import com.snkb.chieftimer.core.WidgetModel
import com.snkb.chieftimer.core.WidgetRow
import com.snkb.chieftimer.data.BackupBundle
import com.snkb.chieftimer.sync.SyncRunner
import com.snkb.chieftimer.widget.OverviewWidgetUpdater
import com.snkb.chieftimer.widget.RoadWidgetUpdater
import com.snkb.chieftimer.widget.WidgetAlarm
import com.snkb.chieftimer.widget.WidgetIcons
import com.snkb.chieftimer.widget.WidgetRenderer
import com.snkb.chieftimer.widget.WidgetUpdater
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SupportScreen(state: AppState, buildModel: (Long) -> WidgetModel, log: SyncLog, timesCount: Int) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val resumeTick = rememberResumeTick()
    var widgetCount by remember { mutableIntStateOf(-1) }
    var widgetSizes by remember { mutableStateOf("") }
    var iconCount by remember { mutableIntStateOf(0) }
    var refreshBusy by remember { mutableStateOf(false) }
    var refreshError by remember { mutableStateOf<String?>(null) }
    var showHelp by rememberSaveable { mutableStateOf(false) }
    // Format strings resolved in the composable; callbacks only fill in the argument.
    val alarmSettingsErrorText = stringResource(R.string.support_alarm_settings_failed)
    val refreshFailedText = stringResource(R.string.support_refresh_failed)
    val exactAllowed = remember(resumeTick) { WidgetAlarm.canScheduleExact(context) }

    var backupStatus by remember { mutableStateOf<String?>(null) }
    var backupError by remember { mutableStateOf(false) }
    val backupExportedText = stringResource(R.string.backup_exported)
    val backupImportedText = stringResource(R.string.backup_imported)
    val backupInvalidText = stringResource(R.string.backup_invalid)

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val json = StateRepository(context.applicationContext).exportBackup().encode()
                    context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(json) }
                        ?: error("openOutputStream failed")
                }
            }
            result.onSuccess {
                backupError = false
                backupStatus = backupExportedText
            }.onFailure {
                backupError = true
                backupStatus = it.message ?: backupInvalidText
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBounded(15 * 1024 * 1024) }
                        ?: error("openInputStream failed or file too large")
                    val json = bytes.toString(Charsets.UTF_8)
                    val bundle = BackupBundle.decode(json) ?: error("invalid backup")
                    val count = StateRepository(context.applicationContext).importBackup(bundle)
                    SyncRunner.refreshWidgets(context.applicationContext, "backup")
                    count
                }
            }
            result.onSuccess { count ->
                backupError = false
                backupStatus = backupImportedText.format(count)
            }.onFailure {
                backupError = true
                backupStatus = backupInvalidText
            }
        }
    }

    // The current state is a key: diagnostics never keep the initial, empty export captured.
    LaunchedEffect(state, resumeTick) {
        withContext(Dispatchers.IO) {
            val count = runCatching {
                WidgetUpdater.widgetIds(context).size + RoadWidgetUpdater.ids(context).size + com.snkb.chieftimer.widget.RoadmapWidgetUpdater.ids(context).size + OverviewWidgetUpdater.ids(context).size
            }.getOrDefault(-1)
            val sizes = runCatching { widgetSizeReport(context, state) }.getOrDefault("")
            val icons = runCatching { WidgetIcons.get(context).available.size }.getOrDefault(0)
            widgetCount = count
            widgetSizes = sizes
            iconCount = icons
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = listPadding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "support_help") {
            SectionCard(stringResource(R.string.help_title)) {
                Text(
                    stringResource(R.string.help_summary),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Clash3DButton(
                    onClick = { showHelp = true },
                    style = ClashButtonStyle.GOLD,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    ClashOutlinedText(stringResource(R.string.help_link), fontSize = 14.5.sp)
                }
            }
        }
        item(key = "support_diagnostics") {
          CollapsibleCard(stringResource(R.string.support_diagnostics), "diagnostics") {
            SubSection("Health") {
                val checks = remember(state, resumeTick) { DiagnosticReport.health(context, state) }
                checks.forEach {
                    Text(
                        "${if (it.ok) "✓" else "✗"}  ${it.label}${if (!it.ok && it.detail.isNotEmpty()) " (${it.detail})" else ""}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (it.ok) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Clash3DButton(
                        onClick = {
                            val ts = System.currentTimeMillis() / 1000L
                            copyReport(context, DiagnosticReport.build(context, state, buildModel(ts), log, ts))
                        },
                        style = ClashButtonStyle.STONE,
                    ) { ClashOutlinedText("Copy report", fontSize = 13.5.sp) }
                    Clash3DButton(
                        onClick = {
                            val ts = System.currentTimeMillis() / 1000L
                            shareReport(context, DiagnosticReport.build(context, state, buildModel(ts), log, ts))
                        },
                        style = ClashButtonStyle.STONE,
                    ) { ClashOutlinedText("Share report", fontSize = 13.5.sp) }
                }
                Text(
                    "Includes app and phone info, settings checks and recent activity. Never your player tag or name.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SubSection(stringResource(R.string.support_last_crash)) { CrashSection() }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SubSection(stringResource(R.string.support_widget_diagnostics)) {
                Text(
                    when (widgetCount) {
                        -1 -> stringResource(R.string.support_widgets_unknown)
                        0 -> stringResource(R.string.support_widgets_none)
                        else -> stringResource(R.string.support_widgets_count, widgetCount)
                    },
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (widgetSizes.isNotEmpty()) {
                    Text(widgetSizes, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    stringResource(R.string.support_icons_times, iconCount, timesCount),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    if (exactAllowed) stringResource(R.string.support_exact_allowed) else stringResource(R.string.support_exact_not_allowed),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (!exactAllowed && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                    Clash3DButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    android.content.Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                                        .setData(android.net.Uri.parse("package:${context.packageName}"))
                                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            }.onFailure { refreshError = alarmSettingsErrorText.format(it.message ?: "") }
                        },
                        style = ClashButtonStyle.GOLD,
                    ) { ClashOutlinedText(stringResource(R.string.support_allow_exact), fontSize = 13.5.sp) }
                }
                refreshError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Clash3DButton(
                    onClick = {
                        refreshBusy = true
                        refreshError = null
                        scope.launch {
                            try {
                                widgetCount = SyncRunner.refreshWidgets(context, "app")
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                refreshError = refreshFailedText.format(e.message ?: "")
                            } finally {
                                refreshBusy = false
                            }
                        }
                    },
                    enabled = !refreshBusy && widgetCount > 0,
                    style = ClashButtonStyle.GREEN,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    ClashOutlinedText(
                        if (refreshBusy) stringResource(R.string.support_refreshing) else stringResource(R.string.support_refresh_widget),
                        fontSize = 14.sp,
                    )
                }
                if (widgetCount == 0) {
                    Text(
                        stringResource(R.string.support_add_widget_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SubSection(stringResource(R.string.support_saved_village)) {
                state.export?.let {
                    Text(stringResource(R.string.support_village_tag, it.tag), color = MaterialTheme.colorScheme.onSurface)
                    Text(stringResource(R.string.support_export_copied, formatTimestamp(it.timestamp)), color = MaterialTheme.colorScheme.onSurfaceVariant)
                } ?: Text(stringResource(R.string.support_no_export), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SubSection(stringResource(R.string.support_widget_preview)) {
                val previewModel = remember(buildModel, resumeTick) { buildModel(System.currentTimeMillis() / 1000L) }
                SelectionContainer {
                    Text(
                        widgetPreview(previewModel),
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
          }
        }
        item(key = "support_backup") {
            SectionCard(stringResource(R.string.backup_title)) {
                Text(
                    stringResource(R.string.backup_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Clash3DButton(
                        onClick = { exportLauncher.launch("chieftimer-backup.json") },
                        style = ClashButtonStyle.GOLD,
                    ) { ClashOutlinedText(stringResource(R.string.backup_export), fontSize = 13.5.sp) }
                    Clash3DButton(
                        onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                        style = ClashButtonStyle.STONE,
                    ) { ClashOutlinedText(stringResource(R.string.backup_import), fontSize = 13.5.sp) }
                }
                backupStatus?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (backupError) MaterialTheme.colorScheme.error else com.snkb.chieftimer.ui.theme.TavernGreenLight,
                    )
                }
            }
        }
        item(key = "support_about") {
            SectionCard(stringResource(R.string.support_about)) {
                AboutSection(reportProvider = {
                    val ts = System.currentTimeMillis() / 1000L
                    DiagnosticReport.build(context, state, buildModel(ts), log, ts)
                })
            }
        }
        item(key = "support_cat") { SupportCat() }
    }
    if (showHelp) HelpDialog(onDismiss = { showHelp = false })
}

internal fun SyncLogEntry.line(): String {
    val mark = when (ok) { true -> "OK"; false -> "FAIL"; null -> "·" }
    return "${formatTimestamp(at)}  [$source] $mark  $message"
}

/** Each placed widget's size as the launcher reports it, and which row size it gets. */
internal fun widgetSizeReport(context: android.content.Context, state: AppState): String {
    val r = context.resources
    val manager = AppWidgetManager.getInstance(context)
    val rows = (state.export?.jobs?.size ?: 0) + 2
    val road = RoadWidgetUpdater.ids(context).joinToString("\n") { id ->
        val o = manager.getAppWidgetOptions(id)
        val w = WidgetRenderer.reportedWidthDp(o)
        val h = WidgetRenderer.reportedHeightDp(o)
        val size = if (w != null && h != null) r.getString(R.string.support_size_dp, w, h)
        else r.getString(R.string.support_size_not_reported)
        "Road to max #$id: $size, ${if ((w ?: 0) >= 200) "two columns" else "times only"}"
    }
    val timers = WidgetUpdater.widgetIds(context).joinToString("\n") { id ->
        val o = manager.getAppWidgetOptions(id)
        val w = WidgetRenderer.reportedWidthDp(o)
        val h = WidgetRenderer.reportedHeightDp(o)
        val size = if (w != null && h != null) r.getString(R.string.support_size_dp, w, h)
            else r.getString(R.string.support_size_not_reported)
        val rowSize = if (WidgetRenderer.useCompactRows(o, rows)) r.getString(R.string.support_rows_compact)
            else r.getString(R.string.support_rows_normal)
        val need = r.getString(R.string.support_rows_need, rowSize, WidgetRenderer.normalHeightDp(rows))
        r.getString(R.string.support_widget_size_line, id, size, need)
    }
    return listOf(timers, road).filter { it.isNotEmpty() }.joinToString("\n")
}

/** The widget model as text, so a rendering problem can be told apart from a data problem. */
internal fun widgetPreview(m: WidgetModel): String = SyncRunner.plainText(buildString {
    appendLine("${m.title}   [Sync]")
    if (!m.hasData) {
        append(if (m.syncFailed) m.text.syncFailed else m.text.noData)
        return@buildString
    }
    fun line(r: WidgetRow) {
        val time = if (r.kind == RowKind.RUNNING) Countdown.text(r.remaining, m.text.day) else r.staticStatus
        val button = when (r.button) {
            RowButton.NONE -> ""
            RowButton.LINK -> " [+]"
            RowButton.APPRENTICE -> " [${m.text.apprenticeName.substringBefore(": ")}]"
            RowButton.LAB_ASSISTANT -> " [${m.text.assistantName.substringBefore(": ")}]"
        }
        val goblin = if (r.goblin) "${m.text.goblin} " else ""
        val label = if (r.kind == RowKind.RUNNING) r.label else r.name // finished rows: name only
        appendLine("  $goblin$label | $time | ${(r.progress * 100).toInt()}%$button")
    }
    val goblinPart = if (m.goblinWorking) " ${m.text.goblinSuffix}" else ""
    appendLine("${m.buildersLabel}$goblinPart   [${m.bite.text}] [${m.builderPotion.text}]")
    m.builderRows.forEach(::line)
    appendLine("LAB   [${m.researchPotion.text}]")
    m.labRows.forEach(::line)
    appendLine("PETS   [${m.petPotion.text}]")
    line(m.petRow)
    append(m.footerLeft.joinToString("") { it.text }).append("   ").append(m.footerRight)
})

internal fun copyReport(context: android.content.Context, text: String) {
    context.getSystemService(android.content.ClipboardManager::class.java)
        ?.setPrimaryClip(android.content.ClipData.newPlainText("Chief Timer report", text))
    android.widget.Toast.makeText(context, "Report copied", android.widget.Toast.LENGTH_SHORT).show()
}

internal fun shareReport(context: android.content.Context, text: String) {
    val send = android.content.Intent(android.content.Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(android.content.Intent.EXTRA_SUBJECT, "Chief Timer diagnostic report")
        .putExtra(android.content.Intent.EXTRA_TEXT, text)
    runCatching { context.startActivity(android.content.Intent.createChooser(send, null).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
