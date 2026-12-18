package com.snkb.chieftimer.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.snkb.chieftimer.core.VillageExport
import com.snkb.chieftimer.core.normalizeTag
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

@Serializable
data class QueuedUpgrade(
    val id: Int,
    val targetLevel: Int,
    val name: String,
    val cost: Long,
    val resource: Int,
    val seconds: Long,
)

/**
 * Per-account pinned "My Upgrade Queue" persisted in SharedPreferences.
 * Sync automatically checks off items once started (`jobs`) or completed (`ownedLevels`).
 */
object UpgradeQueueStore {
    private const val PREFS = "upgrade_queue"
    private val JSON = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val LIST_SER = ListSerializer(QueuedUpgrade.serializer())

    var version by mutableIntStateOf(0)
        private set

    private fun p(c: Context) = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun key(tag: String) = "q_${normalizeTag(tag)}"

    fun list(context: Context, tag: String): List<QueuedUpgrade> {
        if (tag.isBlank()) return emptyList()
        val raw = p(context).getString(key(tag), null) ?: return emptyList()
        return runCatching { JSON.decodeFromString(LIST_SER, raw) }.getOrDefault(emptyList())
    }

    private fun bumpVersion() {
        synchronized(this) {
            runCatching {
                androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot { version++ }
            }.onFailure { version++ }
        }
    }

    private fun save(context: Context, tag: String, items: List<QueuedUpgrade>) {
        val norm = normalizeTag(tag)
        p(context).edit().putString(key(norm), JSON.encodeToString(LIST_SER, items)).apply()
        bumpVersion()
    }

    fun isPinned(context: Context, tag: String, id: Int, targetLevel: Int): Boolean =
        list(context, tag).any { it.id == id && it.targetLevel == targetLevel }

    /** Adds [item] if not yet pinned or removes it if already queued. True when now pinned. */
    fun togglePin(context: Context, tag: String, item: QueuedUpgrade): Boolean {
        if (tag.isBlank()) return false
        val cur = list(context, tag).toMutableList()
        val idx = cur.indexOfFirst { it.id == item.id && it.targetLevel == item.targetLevel }
        return if (idx >= 0) {
            cur.removeAt(idx)
            save(context, tag, cur)
            false
        } else {
            cur.add(item)
            save(context, tag, cur)
            true
        }
    }

    fun moveUp(context: Context, tag: String, index: Int) {
        val cur = list(context, tag).toMutableList()
        if (index !in 1 until cur.size) return
        val item = cur.removeAt(index)
        cur.add(index - 1, item)
        save(context, tag, cur)
    }

    fun removeAt(context: Context, tag: String, index: Int) {
        val cur = list(context, tag).toMutableList()
        if (index !in cur.indices) return
        cur.removeAt(index)
        save(context, tag, cur)
    }

    fun removeItem(context: Context, tag: String, id: Int, targetLevel: Int) {
        if (tag.isBlank()) return
        val cur = list(context, tag).toMutableList()
        val idx = cur.indexOfFirst { it.id == id && it.targetLevel == targetLevel }
        if (idx < 0) return
        cur.removeAt(idx)
        save(context, tag, cur)
    }

    fun clear(context: Context, tag: String) {
        if (tag.isBlank()) return
        p(context).edit().remove(key(tag)).apply()
        bumpVersion()
    }

    /** Pure reconciliation filter: keeps only items not yet started or reached in [export]. */
    fun filterRemaining(queue: List<QueuedUpgrade>, export: VillageExport): List<QueuedUpgrade> {
        if (queue.isEmpty()) return emptyList()
        val activeJobs = export.jobs.groupBy { it.dataId }.mapValues { (_, list) -> list.toMutableList() }
        val kept = mutableListOf<QueuedUpgrade>()
        val usedMatches = HashMap<Pair<Int, Int>, Int>()
        for (q in queue) {
            val pool = activeJobs[q.id]
            val activeIdx = pool?.indexOfFirst { it.targetLevel >= q.targetLevel } ?: -1
            if (activeIdx >= 0 && pool != null) {
                pool.removeAt(activeIdx)
                continue
            }
            val owned = export.ownedLevels[q.id].orEmpty()
            val priorClaimed = usedMatches[q.id to q.targetLevel] ?: 0
            val eligibleCopies = owned.count { it >= q.targetLevel }
            if (eligibleCopies > priorClaimed) {
                usedMatches[q.id to q.targetLevel] = priorClaimed + 1
                continue
            }
            kept += q
        }
        return kept
    }

    /** Auto-checks off queued upgrades started or completed in [export]; returns count removed. */
    fun reconcileWithExport(context: Context, tag: String, export: VillageExport): Int {
        if (tag.isBlank()) return 0
        val cur = list(context, tag)
        if (cur.isEmpty()) return 0
        val remaining = filterRemaining(cur, export)
        val removed = cur.size - remaining.size
        if (removed > 0) save(context, tag, remaining)
        return removed
    }
}
