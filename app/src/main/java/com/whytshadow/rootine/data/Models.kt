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

/** Background context only: never a timeline entry, never "now", never alerts. */
@Serializable
data class WorkSettings(
    val enabled: Boolean = false,
    val start: MinuteOfDay = 9 * 60 + 30,
    val end: MinuteOfDay = 18 * 60,
    /** ISO day-of-week numbers, 1 = Monday … 7 = Sunday. */
    val days: Set<Int> = (1..5).toSet(),
    val showOnWidget: Boolean = true,
)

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
    val work: WorkSettings = WorkSettings(),
    val dayView: DayView = DayView.LIST,
    /** Epoch millis up to which alarm events have been delivered. */
    val lastAlarmAt: Long = 0,
)

fun occurrenceKey(taskId: String, originDay: Long) = "$taskId@$originDay"
