package com.whytshadow.rootine.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.whytshadow.rootine.data.AppState
import com.whytshadow.rootine.data.DayView
import com.whytshadow.rootine.data.Reminder
import com.whytshadow.rootine.data.Repo
import com.whytshadow.rootine.data.addReminder
import com.whytshadow.rootine.data.resolveReview
import com.whytshadow.rootine.data.toggleOccurrence
import com.whytshadow.rootine.data.toggleReminder
import com.whytshadow.rootine.domain.EntryKind
import com.whytshadow.rootine.domain.TaskOccurrence
import com.whytshadow.rootine.domain.fmt
import com.whytshadow.rootine.domain.fmtRange
import com.whytshadow.rootine.domain.remindersOn
import com.whytshadow.rootine.domain.tasksFor
import com.whytshadow.rootine.domain.timeline
import com.whytshadow.rootine.domain.undoneTasks
import com.whytshadow.rootine.ui.AddButton
import com.whytshadow.rootine.ui.CheckItem
import com.whytshadow.rootine.ui.Logo
import com.whytshadow.rootine.ui.Mini
import com.whytshadow.rootine.ui.Panel
import com.whytshadow.rootine.ui.PdaButton
import com.whytshadow.rootine.ui.PdaDialog
import com.whytshadow.rootine.ui.ReminderDialog
import com.whytshadow.rootine.ui.SectionGap
import com.whytshadow.rootine.ui.hasWidget
import com.whytshadow.rootine.ui.pinWidget
import com.whytshadow.rootine.ui.theme.Pda
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale


@Composable
fun rememberNow(): LocalDateTime {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L * (60 - LocalDateTime.now().second))
            now = LocalDateTime.now()
        }
    }
    return now
}

fun movedTag(o: TaskOccurrence) =
    o.movedFrom?.let { "◂ moved from " + it.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH).uppercase() }

@Composable
fun DayScreen(state: AppState, reviewRequested: Boolean, onReviewClosed: () -> Unit, onOpenReview: () -> Unit) {
    val now = rememberNow()
    val today = now.toLocalDate()
    val context = LocalContext.current
    var dayOffset by rememberSaveable { mutableIntStateOf(0) }
    val date = today.plusDays(dayOffset.toLong())
    var editing by remember { mutableStateOf<Reminder?>(null) }
    var adding by remember { mutableStateOf(false) }
    val undone = undoneTasks(state, today)
    val reviewDue = state.review.enabled && now.hour * 60 + now.minute >= state.review.time && undone.isNotEmpty()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Logo(34.dp)
            Spacer(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(fmt(now).substringBefore(' '), style = MaterialTheme.typography.headlineMedium, color = Color.White)
                    Text(" " + fmt(now).substringAfter(' '), style = MaterialTheme.typography.labelLarge, color = Pda.Blue,
                        modifier = Modifier.padding(bottom = 3.dp))
                }
                Mini(now.format(DateTimeFormatter.ofPattern("EEE dd MMM yyyy", Locale.ENGLISH)).uppercase(), Pda.Blue)
            }
        }
        SectionGap()

        if (!hasWidget(context)) {
            Banner("Widget not on home screen", "PIN WIDGET") { pinWidget(context) }
            SectionGap()
        }
        if (reviewDue) {
            Banner("${undone.size} weekly task(s) still open", "REVIEW") { onOpenReview() }
            SectionGap()
        }

        DayNav(date, dayOffset, onShift = { dayOffset += it }, onToday = { dayOffset = 0 })
        Spacer(Modifier.height(8.dp))
        ViewSwitch(state.dayView) { v -> Repo.launchUpdate { it.copy(dayView = v) } }
        Spacer(Modifier.height(8.dp))

        val isToday = dayOffset == 0
        val entryCount = timeline(state, date.atStartOfDay(), date.plusDays(1).atStartOfDay()).size
        val view = if (state.dayView == DayView.NOW_NEXT && !isToday) DayView.LIST else state.dayView
        // Sideways swipes on the panel step through the views; NOW·NEXT is skipped on other days.
        val swipeViews = if (isToday) DayView.entries else DayView.entries - DayView.NOW_NEXT
        val step by rememberUpdatedState { dir: Int ->
            swipeViews.getOrNull(swipeViews.indexOf(view) + dir)?.let { next -> Repo.launchUpdate { it.copy(dayView = next) } }
        }
        val swipe = Modifier.pointerInput(Unit) {
            var total = 0f
            detectHorizontalDragGestures(
                onDragStart = { total = 0f },
                onDragEnd = {
                    val threshold = 56.dp.toPx()
                    if (total < -threshold) step(1) else if (total > threshold) step(-1)
                },
            ) { change, amount -> total += amount; change.consume() }
        }
        Panel(
            if (view == DayView.NOW_NEXT) "NOW" else if (view == DayView.LOG) "LOG" else "SCHEDULE",
            modifier = swipe, right = "$entryCount blocks",
        ) {
            if (state.dayView == DayView.NOW_NEXT && !isToday) Mini("// NOW·NEXT is for today; showing the list", Pda.Dim)
            AnimatedContent(
                targetState = view,
                transitionSpec = {
                    val dir = if (targetState.ordinal > initialState.ordinal) 1 else -1
                    (slideInHorizontally { it * dir } + fadeIn()) togetherWith
                        (slideOutHorizontally { -it * dir } + fadeOut()) using SizeTransform(clip = true)
                },
                label = "dayView",
            ) { v ->
                Column {
                    when (v) {
                        DayView.LIST -> ListView(state, date, now)
                        DayView.WATERFALL -> WaterfallView(state, date, now)
                        DayView.NOW_NEXT -> NowNextView(state, now)
                        DayView.LOG -> LogView(state, date, now)
                    }
                }
            }
        }
        SectionGap()

        val tasks = tasksFor(state, date).sortedBy { it.done }
        Panel("TASKS", right = "${tasks.count { it.done }}/${tasks.size}") {
            if (tasks.isEmpty()) Mini(if (isToday) "// nothing due today" else "// nothing due this day")
            tasks.forEach { o ->
                CheckItem(o.done, o.task.title, movedTag(o), onToggle = { Repo.launchUpdate { it.toggleOccurrence(o.key) } })
            }
        }
        SectionGap()

        val reminders = remindersOn(state, date, today, ZoneId.systemDefault())
        val canAdd = !date.isBefore(today)
        Panel(
            "REMINDERS", right = "${reminders.count { it.doneDay == null }} ",
            action = if (canAdd) ({ AddButton { adding = true } }) else null,
        ) {
            if (reminders.isEmpty()) Mini(
                when {
                    isToday -> "// tap + to add something for today"
                    date.isBefore(today) -> "// nothing struck off this day"
                    else -> "// tap + to add a reminder for this day"
                }
            )
            reminders.forEach { r ->
                CheckItem(
                    r.doneDay != null, r.title, reminderTag(r, today),
                    onToggle = { Repo.launchUpdate { it.toggleReminder(r.id, LocalDate.now()) } },
                    onClick = { editing = r },
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    if (adding) ReminderDialog(null, { adding = false }, { t, at ->
        Repo.launchUpdate { it.addReminder(t, at, LocalDate.now()) }; adding = false
    }, null, defaultDate = if (dayOffset > 0) date else null)
    editing?.let { r ->
        ReminderDialog(r, { editing = null }, { t, at ->
            Repo.launchUpdate { s -> s.copy(reminders = s.reminders.map { if (it.id == r.id) it.copy(title = t, remindAt = at) else it }) }
            editing = null
        }, onDelete = {
            Repo.launchUpdate { s -> s.copy(reminders = s.reminders.filterNot { it.id == r.id }) }
            editing = null
        })
    }
    if (reviewRequested) ReviewDialog(state, today, onReviewClosed)
}

@Composable
private fun DayNav(date: LocalDate, offset: Int, onShift: (Int) -> Unit, onToday: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        NavArrow("◀") { onShift(-1) }
        Column(Modifier.weight(1f).clickable(enabled = offset != 0, onClick = onToday), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                date.format(DateTimeFormatter.ofPattern("EEE dd MMM", Locale.ENGLISH)).uppercase(),
                color = Color.White, style = MaterialTheme.typography.titleMedium,
            )
            // The day as a path under ~/root, e.g. ~/root/today or ~/root/2027-01-03.
            val leaf = when (offset) {
                0 -> "today"; -1 -> "yesterday"; 1 -> "tomorrow"
                else -> date.toString()
            }
            Mini(if (offset == 0) "~/root/$leaf" else "~/root/$leaf · tap for today", if (offset == 0) Pda.Blue else Pda.Warn)
        }
        NavArrow("▶") { onShift(1) }
    }
}

@Composable
private fun NavArrow(text: String, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).border(1.dp, Pda.Border, RoundedCornerShape(3.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = Pda.Blue) }
}

@Composable
private fun ViewSwitch(selected: DayView, onSelect: (DayView) -> Unit) {
    Row(Modifier.fillMaxWidth().border(1.dp, Pda.Border, RoundedCornerShape(3.dp))) {
        DayView.entries.forEach { v ->
            val on = v == selected
            Box(
                Modifier.weight(1f).background(if (on) Color(0xFF0B2A47) else Color.Transparent)
                    .clickable { onSelect(v) }.padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) { Text(v.label, color = if (on) Pda.Blue else Pda.Dim, style = MaterialTheme.typography.labelSmall, maxLines = 1) }
        }
    }
}
fun reminderTag(r: Reminder, today: LocalDate): String? {
    val at = r.remindAt?.let { LocalDateTime.ofInstant(Instant.ofEpochMilli(it), ZoneId.systemDefault()) }
    val since = if (r.doneDay == null && r.createdDay < today.toEpochDay()) "carried over" else null
    val time = at?.let { "⏰ " + (if (it.toLocalDate() == today) "" else it.format(DateTimeFormatter.ofPattern("dd MMM ", Locale.ENGLISH))) + fmt(it) }
    return listOfNotNull(time, since).joinToString(" · ").ifEmpty { null }
}

@Composable
private fun Banner(text: String, action: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().border(1.dp, Pda.Warn.copy(alpha = 0.6f), RoundedCornerShape(3.dp))
            .background(Pda.Warn.copy(alpha = 0.08f)).clickable(onClick = onClick).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("! $text", color = Pda.Warn, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text("[$action]", color = Pda.Blue, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun ReviewDialog(state: AppState, today: LocalDate, onClose: () -> Unit) {
    val undone = undoneTasks(state, today)
    PdaDialog(
        "END-OF-DAY REVIEW",
        onDismiss = onClose,
        confirm = if (undone.isEmpty()) "DONE" else "ALL → TMRW",
        onConfirm = {
            Repo.launchUpdate { it.resolveReview(undoneTasks(it, today), true, today) }
            onClose()
        },
    ) {
        if (undone.isEmpty()) Mini("// everything's handled for today", Pda.Teal)
        undone.forEach { o ->
            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text(o.task.title, style = MaterialTheme.typography.bodyLarge)
                movedTag(o)?.let { Mini(it, Pda.Warn) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                    PdaButton("→ Tomorrow", primary = true) { Repo.launchUpdate { it.resolveReview(listOf(o), true, today) } }
                    PdaButton("Cancel") { Repo.launchUpdate { it.resolveReview(listOf(o), false, today) } }
                    PdaButton("√ Did it") { Repo.launchUpdate { it.toggleOccurrence(o.key) } }
                }
            }
        }
    }
}
