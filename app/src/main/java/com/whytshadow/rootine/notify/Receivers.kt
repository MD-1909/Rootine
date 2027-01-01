package com.whytshadow.rootine.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.whytshadow.rootine.data.Repo
import com.whytshadow.rootine.data.resolveReview
import com.whytshadow.rootine.data.toggleReminder
import com.whytshadow.rootine.domain.EventKind
import com.whytshadow.rootine.domain.events
import com.whytshadow.rootine.domain.undoneTasks
import com.whytshadow.rootine.update.Updater
import com.whytshadow.rootine.widget.RootineWidget
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

private fun BroadcastReceiver.async(block: suspend () -> Unit) {
    val pending = goAsync()
    Repo.scope.launch {
        try { block() } finally { pending.finish() }
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Repo.init(context)
        async {
            when (intent.action) {
                AlarmScheduler.ACTION_FIRE -> fire(context)
                AlarmScheduler.ACTION_WIDGET_RESET -> RootineWidget.resetShift(context, onlyIfIdle = true)
                AlarmScheduler.ACTION_TICK -> {
                    Repo.prune()
                    RootineWidget.refresh(context)
                    AlarmScheduler.scheduleTick(context)
                    // Runs outside this broadcast so a slow network can't hold it up; it checks at most daily.
                    Repo.scope.launch { Updater.dailyCheck(context.applicationContext) }
                }
            }
        }
    }

    private suspend fun fire(context: Context) {
        val now = System.currentTimeMillis() + 2_000
        val state = Repo.state.value
        val from = maxOf(state.lastAlarmAt, now - 15 * 60_000L)
        for (ev in events(state, from, now, ZoneId.systemDefault())) {
            if (ev.kind == EventKind.REVIEW) {
                val day = LocalDate.ofEpochDay(ev.refId!!.toLong())
                val undone = undoneTasks(state, day)
                if (undone.isNotEmpty()) Notifier.postReview(context, undone.map { it.task.title }, day.toEpochDay().toString())
            } else {
                Notifier.post(context, ev)
            }
        }
        Repo.update { it.copy(lastAlarmAt = now) }
    }
}

class SystemReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Repo.init(context)
        async { Repo.refresh() }
    }
}

class ActionReceiver : BroadcastReceiver() {
    companion object {
        const val EXTRA_ID = "id"
        const val REMINDER_DONE = "com.whytshadow.rootine.REMINDER_DONE"
        const val REVIEW_MOVE = "com.whytshadow.rootine.REVIEW_MOVE"
        const val REVIEW_CANCEL = "com.whytshadow.rootine.REVIEW_CANCEL"
    }

    override fun onReceive(context: Context, intent: Intent) {
        Repo.init(context)
        val extra = intent.getStringExtra(EXTRA_ID) ?: return
        async {
            when (intent.action) {
                REMINDER_DONE -> {
                    val (id, notifId) = extra.split('|')
                    Repo.update { s ->
                        if (s.reminders.any { it.id == id && it.doneDay == null }) s.toggleReminder(id, LocalDate.now()) else s
                    }
                    Notifier.cancel(context, notifId.toInt())
                }
                REVIEW_MOVE, REVIEW_CANCEL -> {
                    extra.toLongOrNull()?.let { LocalDate.ofEpochDay(it) }?.let { day ->
                        Repo.update { s -> s.resolveReview(undoneTasks(s, day), intent.action == REVIEW_MOVE, day) }
                    }
                    Notifier.cancel(context, Notifier.REVIEW_ID)
                }
            }
        }
    }
}
