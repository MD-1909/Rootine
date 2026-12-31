package com.whytshadow.rootine.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.whytshadow.rootine.data.AppState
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
import com.whytshadow.rootine.domain.remindersFor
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
fun TodayScreen(state: AppState, reviewRequested: Boolean, onReviewClosed: () -> Unit, onOpenReview: () -> Unit) {
    val now = rememberNow()
    val today = now.toLocalDate()
    val context = LocalContext.current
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

        val start = today.atStartOfDay()
        val entries = timeline(state, start, start.plusDays(1))
        Panel("SCHEDULE", right = "${entries.size} blocks") {
            if (entries.isEmpty()) Mini("// add daily blocks in ROUTINE")
            entries.forEach { e ->
                val active = !now.isBefore(e.start) && now.isBefore(e.end)
                val past = !e.end.isAfter(now)
                val accent = if (e.kind == EntryKind.NAMAZ) Pda.Teal else Pda.Blue
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 2.dp)
                        .background(if (active) accent.copy(alpha = 0.16f) else Color.Transparent),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(2.dp).height(38.dp).background(accent.copy(alpha = if (past) 0.35f else 1f)))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f).padding(vertical = 3.dp)) {
                        Text(e.title, color = if (past) Pda.Dim else Pda.Text, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            if (e.kind == EntryKind.SCHEDULE) fmtRange(e.start, e.end) else "Jamat ${fmt(e.start)}",
                            color = if (past) Pda.Dim else accent, style = MaterialTheme.typography.labelMedium,
                        )
                    }
                    if (active) Text("◀ NOW ", color = Pda.Red, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        SectionGap()

        val tasks = tasksFor(state, today).sortedBy { it.done }
        Panel("TASKS", right = "${tasks.count { it.done }}/${tasks.size}") {
            if (tasks.isEmpty()) Mini("// nothing due today")
            tasks.forEach { o ->
                CheckItem(o.done, o.task.title, movedTag(o), onToggle = { Repo.launchUpdate { it.toggleOccurrence(o.key) } })
            }
        }
        SectionGap()

        val reminders = remindersFor(state, today)
        Panel("REMINDERS", right = "${reminders.count { it.doneDay == null }} ", action = { AddButton { adding = true } }) {
            if (reminders.isEmpty()) Mini("// tap + to add something for today")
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
    }, null)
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
