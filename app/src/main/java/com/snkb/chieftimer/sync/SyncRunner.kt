package com.snkb.chieftimer.sync

import android.content.ClipboardManager
import android.content.Context
import com.snkb.chieftimer.core.ExportParser
import com.snkb.chieftimer.core.ParseResult
import com.snkb.chieftimer.core.SyncLogic
import com.snkb.chieftimer.core.describe
import com.snkb.chieftimer.core.normalizeTag
import com.snkb.chieftimer.data.Names
import com.snkb.chieftimer.data.StateRepository
import com.snkb.chieftimer.os.StatusTileService
import com.snkb.chieftimer.os.VillageShortcuts
import com.snkb.chieftimer.widget.WidgetUpdater
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** One sync pipeline for both the widget's Sync button and the launcher screen's button. */
object SyncRunner {

    data class Result(val ok: Boolean, val message: String)

    /**
     * Reads the primary clip as text. Must be called while the calling activity has window focus
     * (Android 10+ only lets the focused app read the clipboard). Returns null if empty or blocked.
     */
    fun readClipboard(context: Context): String? = try {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
    } catch (e: Exception) {
        null
    }

    /** What Android reports about the clipboard right now (for the sync log only; no content is written). */
    private fun clipboardDetails(context: Context): String = runCatching {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = cm.primaryClip
        val desc = cm.primaryClipDescription
        "hasClip=${cm.hasPrimaryClip()}, items=${clip?.itemCount ?: "null"}, " +
            "types=${desc?.let { d -> (0 until d.mimeTypeCount).joinToString("|") { d.getMimeType(it) } } ?: "null"}, " +
            "android=${android.os.Build.VERSION.SDK_INT}"
    }.getOrElse { "details unavailable (${it.javaClass.simpleName})" }

    /**
     * Parses [clipboard], saves the new state to the account matching export tag, logs the result and refreshes widgets.
     */
    suspend fun sync(context: Context, clipboard: String?, source: String): Result = withContext(kotlinx.coroutines.Dispatchers.Default + NonCancellable) {
        val app = context.applicationContext
        val repo = StateRepository(app)
        val lang = com.snkb.chieftimer.locale.LanguageManager.language(context)
        val isPt = lang == "pt"
        val isRu = lang == "ru"
        val lctx = com.snkb.chieftimer.locale.LanguageManager.wrap(context)
        val result = try {
            if (clipboard.isNullOrBlank()) {
                // Log clipboard metadata (never content) to tell "nothing copied" from "Android blocked/non-text".
                repo.log(source, false, "Clipboard read gave no text. " + clipboardDetails(app))
                val msg = if (isPt) "Falha na sincronização: A área de transferência está vazia"
                          else if (isRu) "Ошибка синхронизации: Буфер обмена пуст"
                          else "Sync failed: Clipboard is empty"
                Result(false, msg)
            } else {
                val export = when (val r = ExportParser.parse(clipboard)) {
                    is ParseResult.Invalid -> {
                        val translatedReason = when {
                            r.reason.contains("Not JSON", ignoreCase = true) -> {
                                if (isPt) "O texto copiado não é um formato JSON válido"
                                else if (isRu) "Текст не является форматом JSON"
                                else r.reason
                            }
                            r.reason.contains("Not a JSON object", ignoreCase = true) -> {
                                if (isPt) "O texto copiado não é um objeto JSON válido"
                                else if (isRu) "Текст не является объектом JSON"
                                else r.reason
                            }
                            r.reason.contains("Missing buildings", ignoreCase = true) -> {
                                if (isPt) "Lista de construções ausente nos dados"
                                else if (isRu) "Список построек отсутствует"
                                else r.reason
                            }
                            r.reason.contains("Missing or invalid tag", ignoreCase = true) -> {
                                if (isPt) "Tag de jogador ausente ou inválida"
                                else if (isRu) "Тег игрока отсутствует или неверен"
                                else r.reason
                            }
                            r.reason.contains("Missing or invalid timestamp", ignoreCase = true) -> {
                                if (isPt) "Data/hora da vila ausente"
                                else if (isRu) "Временная метка отсутствует"
                                else r.reason
                            }
                            else -> r.reason
                        }
                        val prefix = if (isPt) "Falha na sincronização: Os dados não são de uma vila válida"
                                     else if (isRu) "Ошибка синхронизации: Неверные данные деревни"
                                     else "Sync failed: Not village data"
                        val msg = "$prefix: $translatedReason"
                        repo.log(source, false, msg)
                        return@withContext Result(false, plainText(msg))
                    }
                    is ParseResult.Success -> r.export
                }
                val tag = normalizeTag(export.tag)
                val outcome = repo.syncVillage(tag, export, clipboard)

                val ok = outcome is SyncLogic.Outcome.Synced
                if (ok) {
                    runCatching { com.snkb.chieftimer.data.UpgradeQueueStore.reconcileWithExport(app, tag, export) }
                    runCatching {
                        val maxData = com.snkb.chieftimer.data.MaxDataStore.get(app)
                        com.snkb.chieftimer.core.RoadToMaxCalc.compute(maxData, export)?.let { road ->
                            val overallTenths = kotlin.math.round((road.work.overall ?: 1.0) * 1000.0).toInt().coerceIn(0, 1000)
                            val wallsTenths = kotlin.math.round((road.work.walls.done ?: 1.0) * 1000.0).toInt().coerceIn(0, 1000)
                            repo.appendVillageSnapshot(
                                tag,
                                com.snkb.chieftimer.core.VillageSnapshot(
                                    at = export.timestamp,
                                    townHall = road.townHall,
                                    overallPct = overallTenths / 10,
                                    wallsPct = wallsTenths / 10,
                                    builderHoursLeft = road.builderWork.seconds / 3600L,
                                    overallTenths = overallTenths,
                                    wallsTenths = wallsTenths,
                                ),
                            )
                        }
                    }
                }
                val totalBuilders = (export.derivedTotalBuilders ?: com.snkb.chieftimer.core.AppSettings.DEFAULT_TOTAL_BUILDERS)
                    .coerceAtLeast(export.regularBuilderJobs.size)
                val freeBuilders = (totalBuilders - export.regularBuilderJobs.size).coerceAtLeast(0)
                val readyHelpers = export.helpers.count { it.level > 0 && it.cooldown <= 0L }
                com.snkb.chieftimer.companion.CompanionPrefs.setQuickStatus(app, freeBuilders, readyHelpers)
                Result(ok, plainText(outcome.describe(context, Names.get(app))))
            }
        } catch (t: Throwable) {
            val prefix = if (isPt) "Erro" else if (isRu) "Ошибка" else "Error"
            Result(false, "$prefix: ${t.javaClass.simpleName}: ${t.message}")
        }
        repo.log(source, result.ok, result.message)
        refreshWidgets(app, source)
        runCatching { VillageShortcuts.refresh(app) }
        runCatching { StatusTileService.requestUpdate(app) }
        result
    }

    /** Re-renders every placed widget; logs failures and how many widgets are placed. */
    suspend fun refreshWidgets(context: Context, source: String): Int {
        val count = WidgetUpdater.updateAll(context, source)
        if (count == 0) StateRepository(context).log(source, null, "No Chief Timer widget is placed on the home screen")
        return count
    }

    /**
     * Text shown by system UI (toasts, the launcher screen) uses the phone's font, which draws "→"
     * as "ʼn" on a HiOS (Tecno) phone (the APK's strings are correct UTF-8). Use ASCII there.
     */
    fun plainText(s: String): String = s.replace(" → ", " -> ").replace("→", "->")
}
