package com.snkb.chieftimer.os

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.snkb.chieftimer.MainActivity
import com.snkb.chieftimer.R
import com.snkb.chieftimer.core.normalizeTag
import com.snkb.chieftimer.data.StateRepository
import com.snkb.chieftimer.locale.LanguageManager
import kotlinx.coroutines.flow.first

/**
 * Publishes dynamic launcher app shortcuts for saved/synced villages so users can jump directly
 * to a specific account in [MainActivity].
 */
object VillageShortcuts {
    private const val MAX_DYNAMIC_SHORTCUTS = 4

    /** Updates dynamic shortcuts from persisted accounts, ignoring errors in headless/test contexts. */
    suspend fun refresh(context: Context) {
        val app = context.applicationContext
        runCatching {
            val repo = StateRepository(app)
            val accounts = repo.accounts.first()
            val maxPerActivity = ShortcutManagerCompat.getMaxShortcutCountPerActivity(app)
            val staticCount = runCatching {
                ShortcutManagerCompat.getShortcuts(app, ShortcutManagerCompat.FLAG_MATCH_MANIFEST).size
            }.getOrDefault(0)
            val cap = minOf(MAX_DYNAMIC_SHORTCUTS, (maxPerActivity - staticCount).coerceAtLeast(0))
            if (cap == 0 || accounts.isEmpty()) {
                ShortcutManagerCompat.setDynamicShortcuts(app, emptyList())
                return@runCatching
            }
            val lctx = LanguageManager.wrap(app)
            val shortcuts = accounts.take(cap).mapIndexed { rank, account ->
                val thPart = account.townHall?.let { lctx.getString(R.string.widget_th_tag, it) }
                val shortLabel = if (thPart != null) "${account.displayName} • $thPart" else account.displayName
                val longLabel = listOfNotNull(account.displayName, thPart, account.tag).joinToString(" · ")
                val intent = Intent(app, MainActivity::class.java)
                    .setAction(Intent.ACTION_VIEW)
                    .putExtra(MainActivity.EXTRA_SELECT_TAG, account.tag)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

                ShortcutInfoCompat.Builder(app, shortcutId(account.tag))
                    .setShortLabel(shortLabel)
                    .setLongLabel(longLabel)
                    .setIcon(IconCompat.createWithResource(app, R.drawable.ic_tavern_crest_hammer))
                    .setRank(rank)
                    .setIntent(intent)
                    .build()
            }
            ShortcutManagerCompat.setDynamicShortcuts(app, shortcuts)
        }
    }

    private fun shortcutId(tag: String): String =
        "village_${normalizeTag(tag).removePrefix("#")}"
}
