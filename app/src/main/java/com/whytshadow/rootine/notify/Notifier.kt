package com.whytshadow.rootine.notify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.whytshadow.rootine.R
import com.whytshadow.rootine.domain.AlarmEvent
import com.whytshadow.rootine.domain.EventKind
import com.whytshadow.rootine.ui.MainActivity

object Notifier {
    private const val CH_NAMAZ = "namaz"
    private const val CH_SCHEDULE = "schedule"
    private const val CH_REMINDER = "reminder"
    private const val CH_REVIEW = "review"
    const val REVIEW_ID = 4242
    private const val ACCENT = 0xFF3794FF.toInt()

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannels(
            listOf(
                NotificationChannel(CH_NAMAZ, "Namaz", NotificationManager.IMPORTANCE_HIGH),
                NotificationChannel(CH_SCHEDULE, "Daily schedule", NotificationManager.IMPORTANCE_HIGH),
                NotificationChannel(CH_REMINDER, "Reminders", NotificationManager.IMPORTANCE_HIGH),
                NotificationChannel(CH_REVIEW, "End-of-day review", NotificationManager.IMPORTANCE_DEFAULT),
            )
        )
    }

    private fun openApp(context: Context, review: Boolean = false) = PendingIntent.getActivity(
        context, if (review) 1 else 0,
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(MainActivity.EXTRA_REVIEW, review),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun action(context: Context, action: String, extra: String, code: Int) = PendingIntent.getBroadcast(
        context, code,
        Intent(context, ActionReceiver::class.java).setAction(action).putExtra(ActionReceiver.EXTRA_ID, extra),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun post(context: Context, ev: AlarmEvent) {
        val channel = when (ev.kind) {
            EventKind.NAMAZ -> CH_NAMAZ
            EventKind.SCHEDULE -> CH_SCHEDULE
            EventKind.REMINDER -> CH_REMINDER
            EventKind.REVIEW -> CH_REVIEW
        }
        val b = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_root)
            .setColor(ACCENT)
            .setContentTitle(ev.title)
            .setContentText(ev.text)
            .setContentIntent(openApp(context))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(if (ev.kind == EventKind.REMINDER) NotificationCompat.CATEGORY_REMINDER else NotificationCompat.CATEGORY_EVENT)
        val id = ev.id.hashCode()
        if (ev.kind == EventKind.REMINDER && ev.refId != null) {
            b.addAction(0, "√ Done", action(context, ActionReceiver.REMINDER_DONE, "${ev.refId}|$id", id))
        }
        notify(context, id, b)
    }

    /** [dayKey] is the epoch day the review covers; non-numeric keys (e.g. "test") make the actions no-ops. */
    fun postReview(context: Context, undone: List<String>, dayKey: String) {
        val inbox = NotificationCompat.InboxStyle()
        undone.forEach { inbox.addLine("▢ $it") }
        val b = NotificationCompat.Builder(context, CH_REVIEW)
            .setSmallIcon(R.drawable.ic_stat_root)
            .setColor(ACCENT)
            .setContentTitle("${undone.size} task${if (undone.size == 1) "" else "s"} not done today")
            .setContentText("Move to tomorrow or cancel? Tap to decide individually.")
            .setStyle(inbox)
            .setContentIntent(openApp(context, review = true))
            .setAutoCancel(true)
            .addAction(0, "All → tomorrow", action(context, ActionReceiver.REVIEW_MOVE, dayKey, 11))
            .addAction(0, "Cancel all", action(context, ActionReceiver.REVIEW_CANCEL, dayKey, 12))
        notify(context, REVIEW_ID, b)
    }

    fun postSamples(context: Context) {
        val now = System.currentTimeMillis()
        post(context, AlarmEvent("test:namaz", now, EventKind.NAMAZ, "Asr", "Jamat in 15 min at 4:30 PM"))
        post(context, AlarmEvent("test:sched", now, EventKind.SCHEDULE, "Gym", "In 10 min · 5:00–5:50 PM"))
        post(context, AlarmEvent("test:rem", now, EventKind.REMINDER, "Package delivery", "Reminder", "test"))
        postReview(context, listOf("Clean desk", "Laundry"), "test")
    }

    private fun notify(context: Context, id: Int, b: NotificationCompat.Builder) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.areNotificationsEnabled()) nm.notify(id, b.build())
    }

    fun cancel(context: Context, id: Int) = context.getSystemService(NotificationManager::class.java).cancel(id)
}
