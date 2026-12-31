package com.whytshadow.rootine.data

import com.whytshadow.rootine.domain.TaskOccurrence
import com.whytshadow.rootine.domain.defer
import java.time.LocalDate

fun AppState.toggleOccurrence(key: String) =
    copy(weeklyDone = if (key in weeklyDone) weeklyDone - key else weeklyDone + key)

fun AppState.toggleReminder(id: String, today: LocalDate) = copy(
    reminders = reminders.map {
        if (it.id != id) it else it.copy(doneDay = if (it.doneDay == null) today.toEpochDay() else null)
    }
)

fun AppState.addReminder(title: String, remindAt: Long?, today: LocalDate) = copy(
    reminders = reminders + Reminder(Repo.newId(), title.trim(), today.toEpochDay(), remindAt)
)

fun AppState.resolveReview(occ: List<TaskOccurrence>, moveToTomorrow: Boolean, today: LocalDate): AppState =
    occ.fold(this) { s, o ->
        if (moveToTomorrow) s.defer(o, today.plusDays(1))
        else s.copy(weeklyCancelled = s.weeklyCancelled + o.key)
    }
