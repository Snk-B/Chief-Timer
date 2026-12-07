package com.snkb.chieftimer.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.snkb.chieftimer.core.WinterVillage
import java.time.ZonedDateTime

/** Schedules a one-shot wakeup at 27 Dec 00:00 local so Winter Village widgets revert automatically. */
object WinterVillageWorker {
    const val ACTION_WINTER_END = "com.snkb.chieftimer.ACTION_WINTER_END"
    private const val REQ_CODE = 3270

    fun schedule(c: Context, now: ZonedDateTime = ZonedDateTime.now()) {
        val ctx = c.applicationContext
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(
            ctx,
            REQ_CODE,
            Intent(ctx, WidgetInternalReceiver::class.java).setAction(ACTION_WINTER_END),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val end = WinterVillage.closesAt(now)
        if (end == null) {
            am.cancel(pi)
            return
        }
        val atMs = end.toInstant().toEpochMilli() + 1_000L
        try {
            if (WidgetAlarm.canScheduleExact(ctx)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pi)
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pi)
        }
    }
}
