package com.whytshadow.rootine.data

import kotlinx.serialization.Serializable

/** Minutes since midnight, 0..1439. */
typealias MinuteOfDay = Int

@Serializable
data class ScheduleItem(
    val id: String,
    val title: String,
    val start: MinuteOfDay,
    /** May be less than [start] when the block crosses midnight (e.g. sleep 23:00–06:00). */
    val end: MinuteOfDay,
    val notify: Boolean = false,
    /** Minutes before [start] to notify; 0 = at start time. */
    val notifyBefore: Int = 0,
)

@Serializable
data class WeeklyTask(
    val id: String,
    val title: String,
    /** ISO day-of-week numbers, 1 = Monday … 7 = Sunday. */
    val days: Set<Int>,
)

@Serializable
data class Reminder(
    val id: String,
    val title: String,
    /** Epoch day the reminder was created on. */
    val createdDay: Long,
    /** Optional epoch millis to fire a notification. */
    val remindAt: Long? = null,
    val doneDay: Long? = null,
)

/** A weekly task occurrence that was moved from its original day to [toDay]. */
@Serializable
data class Deferral(val taskId: String, val originDay: Long, val toDay: Long)

enum class Prayer(val label: String) {
    FAJR("Fajr"), DHUHR("Dhuhr"), ASR("Asr"), MAGHRIB("Maghrib"), ISHA("Isha"), JUMUAH("Jumu'ah")
}

@Serializable
data class NamazSettings(
    val enabled: Boolean = true,
    val leadMinutes: Int = 15,
    /** How long a namaz block occupies the timeline. */
    val durationMinutes: Int = 20,
    val jamat: Map<String, MinuteOfDay> = mapOf(
        Prayer.FAJR.name to 5 * 60 + 30,
        Prayer.DHUHR.name to 13 * 60 + 30,
        Prayer.ASR.name to 16 * 60 + 30,
        Prayer.MAGHRIB.name to 18 * 60,
        Prayer.ISHA.name to 20 * 60 + 30,
    ),
    /** On Fridays, Jumu'ah replaces Dhuhr. */
    val jumuahEnabled: Boolean = true,
    val jumuah: MinuteOfDay = 13 * 60 + 30,
)

@Serializable
data class ReviewSettings(
    val enabled: Boolean = true,
    val time: MinuteOfDay = 21 * 60,
)

/**
 * A background span (work, offline, sleep): shown as a band and start/end markers for context,
 * never a timeline entry and never "now". Only sleep and offline can alert, at [notifyBefore] minutes before start.
 */
@Serializable
data class SpanSettings(
    val enabled: Boolean = false,
    val start: MinuteOfDay = 9 * 60 + 30,
    /** Unused for offline, which always ends at wake-up time. */
    val end: MinuteOfDay = 18 * 60,
    /** ISO day-of-week numbers the span starts on, 1 = Monday … 7 = Sunday. */
    val days: Set<Int> = (1..5).toSet(),
    val showOnWidget: Boolean = true,
    val notify: Boolean = false,
    val notifyBefore: Int = 0,
)

enum class SpanKind(val label: String, val startWord: String, val endWord: String) {
    WORK("Work", "WORK", "END WORK"),
    OFFLINE("Offline", "OFFLINE", "BACK ONLINE"),
    SLEEP("Sleep", "SLEEP", "WAKE UP"),
}

enum class DayView(val label: String) { LIST("LIST"), WATERFALL("WATERFALL"), NOW_NEXT("NOW·NEXT"), LOG("LOG") }

@Serializable
data class AppState(
    val schedule: List<ScheduleItem> = emptyList(),
    val weekly: List<WeeklyTask> = emptyList(),
    val reminders: List<Reminder> = emptyList(),
    /** Completed weekly occurrences, keyed by [occurrenceKey]. */
    val weeklyDone: Set<String> = emptySet(),
    /** Occurrences the user cancelled in the end-of-day review. */
    val weeklyCancelled: Set<String> = emptySet(),
    val deferrals: List<Deferral> = emptyList(),
    val namaz: NamazSettings = NamazSettings(),
    val review: ReviewSettings = ReviewSettings(),
    val work: SpanSettings = SpanSettings(start = 9 * 60, end = 17 * 60),
    val offline: SpanSettings = SpanSettings(start = 21 * 60 + 30, days = (1..7).toSet()),
    val sleep: SpanSettings = SpanSettings(start = 23 * 60, end = 6 * 60, days = (1..7).toSet()),
    val dayView: DayView = DayView.LIST,
    /** Check GitHub once a day for a newer release and notify. */
    val autoCheckUpdates: Boolean = true,
    /** Epoch millis up to which alarm events have been delivered. */
    val lastAlarmAt: Long = 0,
) {
    fun span(kind: SpanKind) = when (kind) {
        SpanKind.WORK -> work
        SpanKind.OFFLINE -> offline
        SpanKind.SLEEP -> sleep
    }

    fun withSpan(kind: SpanKind, s: SpanSettings) = when (kind) {
        SpanKind.WORK -> copy(work = s)
        SpanKind.OFFLINE -> copy(offline = s)
        SpanKind.SLEEP -> copy(sleep = s)
    }
}

fun occurrenceKey(taskId: String, originDay: Long) = "$taskId@$originDay"
