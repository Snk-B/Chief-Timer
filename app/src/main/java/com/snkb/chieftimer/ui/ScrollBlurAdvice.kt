package com.snkb.chieftimer.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Notices when scrolling with Scroll Blur on is choppy and suggests turning it off once.
 */
object ScrollBlurAdvice {
    private const val PREFS = "scroll_blur"
    private const val KEY = "advice_done"

    var suggest by mutableStateOf(false)
        private set

    private var done = false
    private val meter = JankMeter()

    fun init(context: Context) {
        done = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false)
    }

    internal val measuring: Boolean get() = !done && !suggest

    internal fun onFrame(dtMs: Float, refreshMs: Float) {
        if (measuring) meter.frame(dtMs, refreshMs)
    }

    internal fun onScrollEnd() {
        if (!measuring) return
        meter.endSession()
        if (meter.shouldSuggest()) suggest = true
    }

    fun answered(context: Context) {
        done = true
        suggest = false
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, true).apply()
    }

    internal fun reset() = meter.reset()
}

internal class JankMeter {
    private class Session(val frames: Int, val slow: Int)

    private val sessions = ArrayDeque<Session>()
    private var frames = 0
    private var slow = 0

    fun frame(dtMs: Float, refreshMs: Float) {
        if (dtMs <= 0f || dtMs > 250f) return
        frames++
        if (dtMs > refreshMs * SLOW_FACTOR) slow++
    }

    fun endSession() {
        if (frames >= MIN_FRAMES) {
            sessions.addLast(Session(frames, slow))
            while (sessions.size > MAX_SESSIONS) sessions.removeFirst()
        }
        frames = 0
        slow = 0
    }

    fun shouldSuggest(): Boolean {
        if (sessions.size < MIN_SESSIONS) return false
        val total = sessions.sumOf { it.frames }
        val slowTotal = sessions.sumOf { it.slow }
        return total > 0 && slowTotal.toFloat() / total >= SLOW_SHARE
    }

    fun reset() {
        sessions.clear()
        frames = 0
        slow = 0
    }

    companion object {
        const val SLOW_FACTOR = 1.75f
        const val MIN_FRAMES = 20
        const val MIN_SESSIONS = 3
        const val MAX_SESSIONS = 5
        const val SLOW_SHARE = 0.2f
    }
}
