package com.snkb.chieftimer.os

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.snkb.chieftimer.R
import com.snkb.chieftimer.core.AccountSettings
import com.snkb.chieftimer.core.AppSettings
import com.snkb.chieftimer.core.Finish
import com.snkb.chieftimer.core.TimerEngine
import com.snkb.chieftimer.data.StateRepository
import com.snkb.chieftimer.data.WidgetTexts
import com.snkb.chieftimer.locale.LanguageManager
import com.snkb.chieftimer.widget.WidgetRenderer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Quick Settings tile showing live builder availability for the active synced village:
 * either free builder count, countdown to the soonest builder finish, or an empty prompt.
 */
class StatusTileService : TileService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var updateJob: Job? = null

    override fun onTileAdded() {
        super.onTileAdded()
        refreshTile()
    }

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onStopListening() {
        updateJob?.cancel()
        updateJob = null
        super.onStopListening()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onClick() {
        super.onClick()
        val intent = WidgetRenderer.openAppActivityIntent(this)
        if (Build.VERSION.SDK_INT >= 34) {
            val pi = PendingIntent.getActivity(
                this,
                REQUEST_CODE_OPEN_APP,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            runCatching { startActivityAndCollapse(pi) }
        } else {
            @Suppress("DEPRECATION")
            runCatching { startActivityAndCollapse(intent) }
        }
    }

    private fun refreshTile() {
        updateJob?.cancel()
        updateJob = scope.launch {
            val snapshot = try {
                loadSnapshot()
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                val lctx = LanguageManager.wrap(this@StatusTileService)
                TileSnapshot(
                    state = Tile.STATE_INACTIVE,
                    label = lctx.getString(R.string.status_tile_empty),
                    subtitle = lctx.getString(R.string.status_tile_label),
                )
            }
            withContext(Dispatchers.Main) {
                val tile = qsTile ?: return@withContext
                tile.state = snapshot.state
                tile.label = snapshot.label
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = snapshot.subtitle
                }
                tile.updateTile()
            }
        }
    }

    private suspend fun loadSnapshot(): TileSnapshot {
        val app = applicationContext
        val lctx = LanguageManager.wrap(this)
        val repo = StateRepository(app)
        val accounts = repo.accounts.first()
        val selectedTag = repo.selectedAccountTag.first() ?: accounts.firstOrNull()?.tag
        val appState = if (selectedTag != null) repo.getAccountState(selectedTag) else repo.currentState()
        val export = appState.export
            ?: return TileSnapshot(
                state = Tile.STATE_INACTIVE,
                label = lctx.getString(R.string.status_tile_empty),
                subtitle = lctx.getString(R.string.status_tile_label),
            )

        val acctSettings = if (selectedTag != null) repo.getAccountSettings(selectedTag) else AccountSettings()
        val global = repo.currentSettings()
        val settings = AppSettings(
            totalBuildersOverride = acctSettings.totalBuildersOverride,
            boosts = acctSettings.boosts,
            notificationsEnabled = global.notificationsEnabled,
            liveCountdown = global.liveCountdown,
            playerName = acctSettings.playerName,
        )
        val now = System.currentTimeMillis() / 1000L
        val engine = TimerEngine(settings.boosts)
        val runningRegularRemaining = export.regularBuilderJobs.mapNotNull { job ->
            val finishAt = engine.finishTime(
                job,
                export,
                appState.links,
                appState.boosts,
                appState.activeBoosts.modifiers,
                appState.eventSettings.events,
            )
            if (Finish.isDone(finishAt, now)) null else (finishAt - now).coerceAtLeast(1L)
        }
        val totalBuilders = settings.totalBuilders(export)
        val freeBuilders = (totalBuilders - runningRegularRemaining.size).coerceAtLeast(0)
        val label = if (freeBuilders > 0) {
            lctx.getString(R.string.status_tile_free, freeBuilders)
        } else {
            val nextRemainingSec = runningRegularRemaining.minOrNull()
            if (nextRemainingSec != null) {
                val formatted = WidgetTexts.get(lctx).formatRemaining(nextRemainingSec)
                lctx.getString(R.string.status_tile_in, formatted)
            } else {
                lctx.getString(R.string.status_tile_free, 0)
            }
        }
        return TileSnapshot(
            state = Tile.STATE_ACTIVE,
            label = label,
            subtitle = settings.displayName,
        )
    }

    private data class TileSnapshot(
        val state: Int,
        val label: CharSequence,
        val subtitle: CharSequence,
    )

    companion object {
        private const val REQUEST_CODE_OPEN_APP = 10

        /** Requests the system to refresh the Quick Settings tile when village state changes. */
        fun requestUpdate(context: Context) {
            runCatching {
                requestListeningState(
                    context.applicationContext,
                    ComponentName(context.applicationContext, StatusTileService::class.java),
                )
            }
        }
    }
}
