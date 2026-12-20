package com.snkb.chieftimer.core

import kotlin.math.ceil
import kotlin.math.floor

/**
 * The clock beside a running upgrade's time has twelve pictures (`assets/icons/clock_step_01` to `12`),
 * one hand position for every twelfth (8.33%) of the upgrade's time.
 */
object ClockSteps {
    const val STEPS = 12

    /** 1..12 for an upgrade that is [progress] (0..1) of the way through. */
    fun step(progress: Float): Int = (floor(progress.coerceIn(0f, 1f) * STEPS).toInt() + 1).coerceIn(1, STEPS)

    fun assetName(progress: Float): String = "clock_step_" + step(progress).toString().padStart(2, '0')

    /**
     * Seconds until the picture changes, or null when it does not change any more (last twelfth, or no time left).
     */
    fun secondsToNext(progress: Float, remainingSec: Long): Long? {
        if (remainingSec <= 0 || progress < 0f || progress >= 1f) return null
        val boundary = (floor(progress * STEPS) + 1) / STEPS
        if (boundary >= 1.0) return null
        val total = remainingSec / (1.0 - progress)
        return ceil((boundary - progress) * total).toLong() + 1
    }
}
