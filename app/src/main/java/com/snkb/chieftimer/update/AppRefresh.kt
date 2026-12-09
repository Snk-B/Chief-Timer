package com.snkb.chieftimer.update

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.snkb.chieftimer.notify.EventAlerts
import com.snkb.chieftimer.online.OnlinePrefsStore
import com.snkb.chieftimer.online.OnlineRefresher
import com.snkb.chieftimer.widget.NextFreeWidgetUpdater
import com.snkb.chieftimer.widget.RankedWidgetUpdater
import com.snkb.chieftimer.widget.RoadWidgetUpdater
import com.snkb.chieftimer.widget.RoadmapWidgetUpdater
import com.snkb.chieftimer.widget.WarWidgetUpdater
import com.snkb.chieftimer.widget.WidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Global pull-to-refresh coordinator: refreshes game data, Clash events, optional Clash API data,
 * placed widgets, event alerts, and triggers [UpdatePrompt] via [updateTick].
 */
object AppRefresh {
    var updateTick by mutableIntStateOf(0)
        private set

    suspend fun run(context: Context, selectedTag: String? = null) = withContext(Dispatchers.Default) {
        val c = context.applicationContext
        updateTick++
        runCatching { DataUpdater.refreshIfDue(c) }
        runCatching { EventsStore.refresh(c) }
        runCatching { ClashKingDatesStore.refresh(c) }
        if (OnlinePrefsStore.hasApiKey(c)) {
            runCatching { OnlineRefresher.run(c, "pull") }
        } else {
            runCatching { WarWidgetUpdater.updateAll(c, force = true) }
            runCatching { RankedWidgetUpdater.updateAll(c, force = true) }
        }
        runCatching { WidgetUpdater.updateAll(c, "pull") }
        runCatching { RoadWidgetUpdater.updateAll(c, force = true) }
        runCatching { RoadmapWidgetUpdater.updateAll(c, force = true) }
        runCatching { NextFreeWidgetUpdater.updateAll(c, force = true) }
        runCatching { EventAlerts.schedule(c) }
    }
}
