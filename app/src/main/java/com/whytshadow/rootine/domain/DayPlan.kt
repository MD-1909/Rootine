package com.whytshadow.rootine.domain

import com.whytshadow.rootine.data.AppState
import com.whytshadow.rootine.data.Deferral
import com.whytshadow.rootine.data.Prayer
import com.whytshadow.rootine.data.Reminder
import com.whytshadow.rootine.data.SpanKind
import com.whytshadow.rootine.data.WeeklyTask
import com.whytshadow.rootine.data.occurrenceKey
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

enum class EntryKind { SCHEDULE, NAMAZ }

data class TimelineEntry(
    val id: String,
    val title: String,
    val start: LocalDateTime,
    val end: LocalDateTime,
    val kind: EntryKind,
)

data class TaskOccurrence(
    val task: WeeklyTask,
    val originDay: LocalDate,
    val done: Boolean,
    /** Non-null when this occurrence was moved here from an earlier day. */
    val movedFrom: LocalDate?,
) {
    val key get() = occurrenceKey(task.id, originDay.toEpochDay())
}

enum class EventKind { NAMAZ, SCHEDULE, REMINDER, REVIEW }

data class AlarmEvent(
    val id: String,
    val at: Long,
    val kind: EventKind,
    val title: String,
    val text: String,
    val refId: String? = null,
)

fun LocalDate.at(minute: Int): LocalDateTime = atTime(LocalTime.of(minute / 60, minute % 60))

private fun h12(hour: Int) = if (hour % 12 == 0) 12 else hour % 12
private fun ampm(hour: Int) = if (hour < 12) "AM" else "PM"

/** 12-hour clock, e.g. "4:30 PM". */
fun fmt(minute: Int) = fmt(minute / 60, minute % 60)
fun fmt(hour: Int, minute: Int) = "${h12(hour)}:%02d ${ampm(hour)}".format(minute)
fun fmt(t: LocalDateTime) = fmt(t.hour, t.minute)

/** "2:30–4:15 PM", or "11:30 PM–6:00 AM" when the halves differ. */
fun fmtRange(startMin: Int, endMin: Int): String {
    val (sh, eh) = startMin / 60 to endMin / 60
    return if (ampm(sh) == ampm(eh)) "${h12(sh)}:%02d–${fmt(endMin)}".format(startMin % 60)
    else "${fmt(startMin)}–${fmt(endMin)}"
}
fun fmtRange(a: LocalDateTime, b: LocalDateTime) = fmtRange(a.hour * 60 + a.minute, b.hour * 60 + b.minute)

/** Compact hour label for the timeline gutter, e.g. "3PM". */
fun hourLabel(hour: Int) = "${h12(hour)}${ampm(hour)}"

fun prayersFor(state: AppState, day: LocalDate): List<Pair<Prayer, Int>> {
    val n = state.namaz
    if (!n.enabled) return emptyList()
    val friday = day.dayOfWeek == DayOfWeek.FRIDAY && n.jumuahEnabled
    return listOf(Prayer.FAJR, Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA).mapNotNull { p ->
        if (p == Prayer.DHUHR && friday) Prayer.JUMUAH to n.jumuah
        else n.jamat[p.name]?.let { p to it }
    }
}

/** All schedule + namaz blocks overlapping [from, to), handling blocks that cross midnight. */
fun timeline(state: AppState, from: LocalDateTime, to: LocalDateTime): List<TimelineEntry> {
    val out = mutableListOf<TimelineEntry>()
    var day = from.toLocalDate().minusDays(1)
    while (!day.isAfter(to.toLocalDate())) {
        for (s in state.schedule) {
            val start = day.at(s.start)
            var end = day.at(s.end)
            if (!end.isAfter(start)) end = end.plusDays(1)
            if (s.end == s.start) end = start.plusMinutes(1)
            out += TimelineEntry("${s.id}@$day", s.title, start, end, EntryKind.SCHEDULE)
        }
        for ((p, m) in prayersFor(state, day)) {
            val start = day.at(m)
            out += TimelineEntry(
                "${p.name}@$day", p.label, start,
                start.plusMinutes(state.namaz.durationMinutes.coerceAtLeast(5).toLong()), EntryKind.NAMAZ,
            )
        }
        day = day.plusDays(1)
    }
    return out.filter { it.end.isAfter(from) && it.start.isBefore(to) }.sortedBy { it.start }
}

/** Work-hour spans overlapping [from, to); a span crossing midnight belongs to the day it starts on. */
data class Span(val kind: SpanKind, val start: LocalDateTime, val end: LocalDateTime)

/** Offline has no end of its own: it lasts until wake-up (the end of sleep), or 6:00 AM if sleep is off. */
fun spanEndMinute(state: AppState, kind: SpanKind): Int = when (kind) {
    SpanKind.OFFLINE -> if (state.sleep.enabled) state.sleep.end else 6 * 60
    else -> state.span(kind).end
}

/** Background spans overlapping [from, to); a span belongs to the day it starts on. */
fun spans(state: AppState, from: LocalDateTime, to: LocalDateTime, kinds: Collection<SpanKind> = SpanKind.entries): List<Span> {
    val out = mutableListOf<Span>()
    for (kind in kinds) {
        val cfg = state.span(kind)
        val endMin = spanEndMinute(state, kind)
        if (!cfg.enabled || cfg.start == endMin) continue
        var day = from.toLocalDate().minusDays(1)
        while (!day.isAfter(to.toLocalDate())) {
            if (day.dayOfWeek.value in cfg.days) {
                val s = day.at(cfg.start)
                val e = day.at(endMin).let { if (!it.isAfter(s)) it.plusDays(1) else it }
                if (e.isAfter(from) && s.isBefore(to)) out += Span(kind, s, e)
            }
            day = day.plusDays(1)
        }
    }
    return out.sortedBy { it.start }
}

fun tasksFor(state: AppState, day: LocalDate): List<TaskOccurrence> {
    val epoch = day.toEpochDay()
    val movedAway = state.deferrals.filter { it.originDay == epoch }.map { it.taskId }.toSet()
    val native = state.weekly
        .filter { day.dayOfWeek.value in it.days && it.id !in movedAway }
        .map { TaskOccurrence(it, day, occurrenceKey(it.id, epoch) in state.weeklyDone, null) }
    val moved = state.deferrals.filter { it.toDay == epoch }.mapNotNull { d ->
        val task = state.weekly.find { it.id == d.taskId } ?: return@mapNotNull null
        val origin = LocalDate.ofEpochDay(d.originDay)
        TaskOccurrence(task, origin, occurrenceKey(task.id, d.originDay) in state.weeklyDone, origin)
    }
    // Open tasks first, struck-off ones after; each group A-Z.
    return (moved + native).filter { it.key !in state.weeklyCancelled }
        .sortedWith(compareBy<TaskOccurrence> { it.done }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.task.title })
}

/** Open reminders first, struck-off ones after; each group A-Z. */
private val alphabetical = compareBy<Reminder> { it.doneDay != null }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }

/** Reminders for [day]: open ones carry over, but a reminder with an alert on a later date stays hidden until that date. */
fun remindersFor(state: AppState, day: LocalDate, zone: ZoneId = ZoneId.systemDefault()): List<Reminder> {
    val epoch = day.toEpochDay()
    return state.reminders
        .filter {
            val startsLater = it.remindAt != null && Instant.ofEpochMilli(it.remindAt).atZone(zone).toLocalDate().isAfter(day)
            (it.doneDay == null && it.createdDay <= epoch && !startsLater) || it.doneDay == epoch
        }
        .sortedWith(alphabetical)
}

fun undoneTasks(state: AppState, day: LocalDate) = tasksFor(state, day).filter { !it.done }

/**
 * Reminders shown when browsing [day]: today uses the normal carry-over list, past days show what was
 * struck off that day, and future days show open reminders with an alert on that day.
 */
fun remindersOn(state: AppState, day: LocalDate, today: LocalDate, zone: ZoneId): List<Reminder> = when {
    day == today -> remindersFor(state, day, zone)
    day.isBefore(today) -> state.reminders.filter { it.doneDay == day.toEpochDay() }.sortedWith(alphabetical)
    else -> state.reminders.filter {
        it.doneDay == null && it.remindAt != null && Instant.ofEpochMilli(it.remindAt).atZone(zone).toLocalDate() == day
    }.sortedWith(alphabetical)
}

/** Moves an occurrence to the following day; re-deferring updates the existing record. */
fun AppState.defer(occ: TaskOccurrence, toDay: LocalDate): AppState {
    val origin = occ.originDay.toEpochDay()
    val rest = deferrals.filterNot { it.taskId == occ.task.id && it.originDay == origin }
    return copy(deferrals = rest + Deferral(occ.task.id, origin, toDay.toEpochDay()))
}

/** Notification events with fire time in (afterMillis, untilMillis]. */
fun events(state: AppState, afterMillis: Long, untilMillis: Long, zone: ZoneId): List<AlarmEvent> {
    val out = mutableListOf<AlarmEvent>()
    fun millis(t: LocalDateTime) = t.atZone(zone).toInstant().toEpochMilli()
    val startDay = Instant.ofEpochMilli(afterMillis).atZone(zone).toLocalDate().minusDays(1)
    val endDay = Instant.ofEpochMilli(untilMillis).atZone(zone).toLocalDate().plusDays(1)
    var day = startDay
    while (!day.isAfter(endDay)) {
        val lead = state.namaz.leadMinutes.toLong()
        for ((p, m) in prayersFor(state, day)) {
            val at = millis(day.at(m).minusMinutes(lead))
            val text = if (lead == 0L) "Jamat now (${fmt(m)})" else "Jamat in $lead min at ${fmt(m)}"
            out += AlarmEvent("namaz:${p.name}:$day", at, EventKind.NAMAZ, p.label, text)
        }
        for (s in state.schedule.filter { it.notify }) {
            val at = millis(day.at(s.start).minusMinutes(s.notifyBefore.toLong()))
            val text = if (s.notifyBefore == 0) "Starting now · ${fmtRange(s.start, s.end)}"
            else "In ${s.notifyBefore} min · ${fmtRange(s.start, s.end)}"
            out += AlarmEvent("sched:${s.id}:$day", at, EventKind.SCHEDULE, s.title, text, s.id)
        }
        if (state.review.enabled) {
            out += AlarmEvent("review:$day", millis(day.at(state.review.time)), EventKind.REVIEW,
                "End-of-day review", "", day.toEpochDay().toString())
        }
        for (kind in listOf(SpanKind.OFFLINE, SpanKind.SLEEP)) {
            val cfg = state.span(kind)
            if (!cfg.enabled || !cfg.notify || day.dayOfWeek.value !in cfg.days) continue
            val text = if (cfg.notifyBefore == 0) "Starting now · ${fmt(cfg.start)}"
            else "In ${cfg.notifyBefore} min · ${fmt(cfg.start)}"
            out += AlarmEvent("span:${kind.name}:$day", millis(day.at(cfg.start).minusMinutes(cfg.notifyBefore.toLong())),
                EventKind.SCHEDULE, kind.label, text)
        }
        day = day.plusDays(1)
    }
    for (r in state.reminders) {
        val at = r.remindAt ?: continue
        if (r.doneDay == null) out += AlarmEvent("rem:${r.id}", at, EventKind.REMINDER, r.title, "Reminder", r.id)
    }
    return out.filter { it.at in (afterMillis + 1)..untilMillis }.sortedBy { it.at }
}
