package com.snkb.chieftimer.sync

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.snkb.chieftimer.core.GoldPassReduction
import com.snkb.chieftimer.core.normalizeTag

/** The player's Gold Pass answer, per village, and whether to ask every month. */
object GoldPassStore {
    private const val PREFS = "gold_pass"
    private const val KEY_ASK = "ask_monthly"

    /** Bumped on every save so screens that read it redraw. */
    var version by mutableIntStateOf(0)
        private set

    data class Answer(
        val month: String?,
        val gold: Boolean,
        val builder: Int,
        val research: Int,
        val reEngagement: Boolean = false,
    )

    private fun key(tag: String?, name: String): String {
        val norm = tag?.takeIf { it.isNotBlank() }?.let(::normalizeTag).orEmpty()
        return "$norm:$name"
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun answer(context: Context, tag: String?): Answer {
        val p = prefs(context)
        return Answer(
            month = p.getString(key(tag, "month"), null),
            gold = p.getBoolean(key(tag, "gold"), false),
            builder = p.getInt(key(tag, "builder"), 0),
            research = p.getInt(key(tag, "research"), 0),
            reEngagement = p.getBoolean(key(tag, "re_engagement"), false),
        )
    }

    /** What the timers should use: the reductions when the answer is Gold (plus Re-engagement even if Silver). */
    fun reduction(context: Context, tag: String?): GoldPassReduction {
        val a = answer(context, tag)
        return if (a.gold) GoldPassReduction(a.builder, a.research, a.reEngagement)
        else GoldPassReduction(0, 0, a.reEngagement)
    }

    fun save(
        context: Context,
        tag: String?,
        month: String,
        gold: Boolean,
        builder: Int,
        research: Int,
        reEngagement: Boolean = false,
    ) {
        prefs(context).edit()
            .putString(key(tag, "month"), month)
            .putBoolean(key(tag, "gold"), gold)
            .putInt(key(tag, "builder"), if (gold) builder else 0)
            .putInt(key(tag, "research"), if (gold) research else 0)
            .putBoolean(key(tag, "re_engagement"), reEngagement)
            .apply()
        version++
    }

    /** The reminder target the player dismissed this [month], or 0. */
    fun dismissedTarget(context: Context, tag: String?, month: String): Int {
        val v = prefs(context).getString(key(tag, "banner"), null) ?: return 0
        val parts = v.split(":")
        return if (parts.size == 2 && parts[0] == month) parts[1].toIntOrNull() ?: 0 else 0
    }

    fun dismissBanner(context: Context, tag: String?, month: String, target: Int) {
        prefs(context).edit().putString(key(tag, "banner"), "$month:$target").apply()
        version++
    }

    fun clear(context: Context, tag: String?) {
        prefs(context).edit()
            .remove(key(tag, "month")).remove(key(tag, "gold")).remove(key(tag, "builder"))
            .remove(key(tag, "research")).remove(key(tag, "banner")).remove(key(tag, "re_engagement"))
            .apply()
        version++
    }

    /** Forget this village's answer and turn the monthly question back on, so the popup shows again (testing). */
    fun reset(context: Context, tag: String?) {
        prefs(context).edit()
            .remove(key(tag, "month")).remove(key(tag, "gold")).remove(key(tag, "builder"))
            .remove(key(tag, "research")).remove(key(tag, "banner")).remove(key(tag, "re_engagement"))
            .putBoolean(KEY_ASK, true)
            .apply()
        version++
    }

    fun askMonthly(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ASK, true)

    fun setAskMonthly(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(KEY_ASK, on).apply()
        version++
    }
}
