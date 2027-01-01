package com.whytshadow.rootine.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.whytshadow.rootine.data.AppState
import com.whytshadow.rootine.data.Repo
import com.whytshadow.rootine.data.ScheduleItem
import com.whytshadow.rootine.data.WeeklyTask
import com.whytshadow.rootine.domain.fmtRange
import com.whytshadow.rootine.ui.AddButton
import com.whytshadow.rootine.ui.DayChips
import com.whytshadow.rootine.ui.Mini
import com.whytshadow.rootine.ui.Panel
import com.whytshadow.rootine.ui.PdaDialog
import com.whytshadow.rootine.ui.PdaField
import com.whytshadow.rootine.ui.SectionGap
import com.whytshadow.rootine.ui.Stepper
import com.whytshadow.rootine.ui.SwitchRow
import com.whytshadow.rootine.ui.TimeRow
import com.whytshadow.rootine.ui.daysLabel
import com.whytshadow.rootine.ui.theme.Pda

@Composable
fun BlueprintScreen(state: AppState) {
    var editSchedule by remember { mutableStateOf<ScheduleItem?>(null) }
    var editWeekly by remember { mutableStateOf<WeeklyTask?>(null) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp)) {
        Text("./blueprint", style = MaterialTheme.typography.titleLarge, color = Pda.Blue)
        Mini("// the template every day is built from")
        SectionGap()

        Panel("DAILY SCHEDULE", action = {
            AddButton { editSchedule = ScheduleItem(Repo.newId(), "", 9 * 60, 10 * 60) }
        }) {
            if (state.namaz.enabled) Mini("// namaz blocks are added automatically · configurable in settings", Pda.Teal)
            if (state.schedule.isEmpty()) Mini("// tap + to add a fixed daily time block")
            state.schedule.sortedBy { it.start }.forEach { s ->
                Row(
                    Modifier.fillMaxWidth().clickable { editSchedule = s }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Spacer(Modifier.width(2.dp).height(28.dp).background(Pda.Blue))
                    Spacer(Modifier.width(8.dp))
                    Text(fmtRange(s.start, s.end), color = Pda.Blue, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.width(10.dp))
                    Text(s.title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    if (s.notify) Mini(if (s.notifyBefore == 0) "🔔 on time" else "🔔 -${s.notifyBefore}m", Pda.Blue)
                }
            }
        }
        SectionGap()

        Panel("WEEKLY TASKS", action = {
            AddButton { editWeekly = WeeklyTask(Repo.newId(), "", setOf(java.time.LocalDate.now().dayOfWeek.value)) }
        }) {
            if (state.weekly.isEmpty()) Mini("// tap + to add a task that repeats on chosen days")
            state.weekly.sortedBy { it.days.minOrNull() ?: 8 }.forEach { w ->
                Column(Modifier.fillMaxWidth().clickable { editWeekly = w }.padding(vertical = 8.dp)) {
                    Text(w.title, style = MaterialTheme.typography.bodyLarge)
                    Mini(daysLabel(w.days), Pda.Blue)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    editSchedule?.let { item -> ScheduleDialog(item, state.schedule.any { it.id == item.id }) { editSchedule = null } }
    editWeekly?.let { item -> WeeklyDialog(item, state.weekly.any { it.id == item.id }) { editWeekly = null } }
}

@Composable
private fun ScheduleDialog(initial: ScheduleItem, exists: Boolean, close: () -> Unit) {
    var item by remember { mutableStateOf(initial) }
    PdaDialog(
        if (exists) "EDIT BLOCK" else "NEW BLOCK",
        onDismiss = close,
        onConfirm = {
            if (item.title.isBlank()) return@PdaDialog
            val saved = item.copy(title = item.title.trim())
            Repo.launchUpdate { s -> s.copy(schedule = s.schedule.filterNot { it.id == saved.id } + saved) }
            close()
        },
        extra = if (exists) ({
            TextButton({ Repo.launchUpdate { s -> s.copy(schedule = s.schedule.filterNot { it.id == initial.id }) }; close() }) {
                Text("DELETE", color = Pda.Red)
            }
        }) else null,
    ) {
        PdaField(item.title, { item = item.copy(title = it) }, "Title")
        TimeRow("Start", item.start) { item = item.copy(start = it) }
        TimeRow("End", item.end) { item = item.copy(end = it) }
        if (item.end < item.start) Mini("// crosses midnight", Pda.Dim)
        SwitchRow("Notify", item.notify) { item = item.copy(notify = it) }
        if (item.notify) {
            Stepper("Before", item.notifyBefore, "m", 5, 0..180) { item = item.copy(notifyBefore = it) }
            Mini(if (item.notifyBefore == 0) "// alerts at start time" else "// alerts ${item.notifyBefore} min before start")
        }
    }
}

@Composable
private fun WeeklyDialog(initial: WeeklyTask, exists: Boolean, close: () -> Unit) {
    var item by remember { mutableStateOf(initial) }
    PdaDialog(
        if (exists) "EDIT TASK" else "NEW TASK",
        onDismiss = close,
        onConfirm = {
            if (item.title.isBlank() || item.days.isEmpty()) return@PdaDialog
            val saved = item.copy(title = item.title.trim())
            Repo.launchUpdate { s -> s.copy(weekly = s.weekly.filterNot { it.id == saved.id } + saved) }
            close()
        },
        extra = if (exists) ({
            TextButton({ Repo.launchUpdate { s -> s.copy(weekly = s.weekly.filterNot { it.id == initial.id }) }; close() }) {
                Text("DELETE", color = Pda.Red)
            }
        }) else null,
    ) {
        PdaField(item.title, { item = item.copy(title = it) }, "Task")
        Spacer(Modifier.height(6.dp))
        DayChips(item.days) { item = item.copy(days = it) }
        SwitchRow("Every day", item.days.size == 7) { item = item.copy(days = if (it) (1..7).toSet() else emptySet()) }
    }
}
