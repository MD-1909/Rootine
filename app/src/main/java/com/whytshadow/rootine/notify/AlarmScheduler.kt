package com.whytshadow.rootine.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.whytshadow.rootine.data.Repo
import com.whytshadow.rootine.domain.events
import java.time.ZoneId

object AlarmScheduler {
    const val ACTION_FIRE = "com.whytshadow.rootine.FIRE"
    const val ACTION_TICK = "com.whytshadow.rootine.TICK"
    const val ACTION_WIDGET_RESET = "com.whytshadow.rootine.WIDGET_RESET"
    private const val TICK_MS = 5 * 60_000L

    fun reschedule(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java)
        val now = System.currentTimeMillis()
        val next = events(Repo.state.value, now, now + 3 * 86_400_000L, ZoneId.systemDefault()).firstOrNull()
        val fire = pending(context, ACTION_FIRE)
        if (next == null) {
            am.cancel(fire)
        } else if (am.canScheduleExactAlarms()) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.at, fire)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.at, fire)
        }
        scheduleTick(context)
    }

    /** Non-waking tick on each 5-minute boundary so the widget's timeline and "now" line stay current. */
    fun scheduleTick(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java)
        val now = System.currentTimeMillis()
        val next = (now / TICK_MS + 1) * TICK_MS
        am.setWindow(AlarmManager.RTC, next, 30_000L, pending(context, ACTION_TICK))
    }

    /** Returns the widget's shifted schedule window to "now" once the user stops tapping ▲/▼. */
    fun scheduleWidgetReset(context: Context, delayMs: Long) {
        val am = context.getSystemService(AlarmManager::class.java)
        val at = System.currentTimeMillis() + delayMs
        val reset = pending(context, ACTION_WIDGET_RESET)
        if (am.canScheduleExactAlarms()) am.setExact(AlarmManager.RTC, at, reset) else am.set(AlarmManager.RTC, at, reset)
    }

    private fun pending(context: Context, action: String) = PendingIntent.getBroadcast(
        context, action.hashCode(),
        Intent(context, AlarmReceiver::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
