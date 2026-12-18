package com.snkb.chieftimer.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.snkb.chieftimer.core.RoadmapStyle
import com.snkb.chieftimer.core.normalizeTag

/** Per-account Roadmap preferences (playstyle & dedicated hero builders) persisted in SharedPreferences. */
object RoadmapPrefs {
    private const val PREFS = "roadmap_prefs"

    var version by mutableIntStateOf(0)
        private set

    private fun p(c: Context) = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun styleKey(tag: String) = "style_${normalizeTag(tag)}"
    private fun heroKey(tag: String) = "heroes_${normalizeTag(tag)}"

    fun style(context: Context, tag: String): RoadmapStyle? {
        if (tag.isBlank()) return null
        val raw = p(context).getString(styleKey(tag), null) ?: return null
        return RoadmapStyle.entries.firstOrNull { it.name == raw }
    }

    fun setStyle(context: Context, tag: String, style: RoadmapStyle?) {
        if (tag.isBlank()) return
        val editor = p(context).edit()
        if (style == null) editor.remove(styleKey(tag)) else editor.putString(styleKey(tag), style.name)
        editor.apply()
        version++
    }

    fun heroBuilders(context: Context, tag: String): Int? {
        if (tag.isBlank()) return null
        val v = p(context).getInt(heroKey(tag), -1)
        return if (v in 0..3) v else null
    }

    fun setHeroBuilders(context: Context, tag: String, count: Int?) {
        if (tag.isBlank()) return
        val editor = p(context).edit()
        if (count == null) editor.remove(heroKey(tag)) else editor.putInt(heroKey(tag), count.coerceIn(0, 3))
        editor.apply()
        version++
    }

    fun clear(context: Context, tag: String) {
        if (tag.isBlank()) return
        p(context).edit().remove(styleKey(tag)).remove(heroKey(tag)).apply()
        version++
    }
}
