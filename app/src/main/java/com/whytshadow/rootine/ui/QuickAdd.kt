package com.whytshadow.rootine.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.whytshadow.rootine.data.Reminder
import com.whytshadow.rootine.data.Repo
import com.whytshadow.rootine.data.addReminder
import com.whytshadow.rootine.domain.fmt
import com.whytshadow.rootine.ui.theme.Pda
import com.whytshadow.rootine.ui.theme.RootineTheme
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** Translucent pop-up launched from the widget's "+" button. */
class QuickAddActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RootineTheme {
                Box(
                    Modifier.fillMaxSize().background(Color(0xB3000000))
                        .clickable(remember { MutableInteractionSource() }, null) { finish() }
                        .safeDrawingPadding().imePadding().padding(16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    ReminderForm(
                        initial = null,
                        onSave = { title, at ->
                            Repo.launchUpdate { it.addReminder(title, at, LocalDate.now()) }
                            finish()
                        },
                        onCancel = { finish() },
                    )
                }
            }
        }
    }
}

@Composable
fun ReminderDialog(
    initial: Reminder?, onDismiss: () -> Unit, onSave: (String, Long?) -> Unit, onDelete: (() -> Unit)?,
    defaultDate: LocalDate? = null,
) {
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxWidth().padding(16.dp).imePadding()) {
            ReminderForm(initial, onSave, onDismiss, onDelete, defaultDate)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderForm(
    initial: Reminder?,
    onSave: (String, Long?) -> Unit,
    onCancel: () -> Unit,
    onDelete: (() -> Unit)? = null,
    /** Pre-selects a timed alert on this date (used when adding from a future day). */
    defaultDate: LocalDate? = null,
) {
    val zone = ZoneId.systemDefault()
    val initialAt = initial?.remindAt?.let { LocalDateTime.ofInstant(Instant.ofEpochMilli(it), zone) }
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var timed by remember { mutableStateOf(initialAt != null || defaultDate != null) }
    val defaultAt = LocalDateTime.now().plusHours(1).withMinute(0)
    var date by remember { mutableStateOf(initialAt?.toLocalDate() ?: defaultDate ?: defaultAt.toLocalDate()) }
    var minute by remember { mutableStateOf(initialAt?.let { it.hour * 60 + it.minute } ?: (defaultAt.hour * 60)) }
    var pickDate by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (initial == null) focus.requestFocus() }

    fun save() {
        if (title.isBlank()) return
        val at = if (timed) date.atTime(minute / 60, minute % 60).atZone(zone).toInstant().toEpochMilli() else null
        onSave(title.trim(), at)
    }

    Panel(
        if (initial == null) "NEW REMINDER" else "EDIT REMINDER",
        Modifier.fillMaxWidth().clickable(remember { MutableInteractionSource() }, null) {},
    ) {
        OutlinedTextField(
            title, { title = it },
            placeholder = { Text("What needs doing?", color = Pda.Dim) },
            singleLine = true,
            shape = RoundedCornerShape(3.dp),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { save() }),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Pda.Blue, unfocusedBorderColor = Pda.Border, cursorColor = Pda.Blue),
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
        )
        Spacer(Modifier.padding(4.dp))
        SwitchRow("Notify me", timed, sub = if (timed) null else "Optional time-based alert") { timed = it }
        if (timed) {
            val today = LocalDate.now()
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Chip("TODAY", date == today) { date = today }
                Chip("TMRW", date == today.plusDays(1)) { date = today.plusDays(1) }
                Chip(
                    if (date != today && date != today.plusDays(1)) date.format(DateTimeFormatter.ofPattern("dd MMM")) else "DATE…",
                    date != today && date != today.plusDays(1),
                ) { pickDate = true }
                Spacer(Modifier.weight(1f))
                Chip(fmt(minute), true) { pickTime = true }
            }
        }
        Spacer(Modifier.padding(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onDelete != null) PdaButton("Delete") { onDelete() }
            Spacer(Modifier.weight(1f))
            PdaButton("Cancel") { onCancel() }
            PdaButton(if (initial == null) "Add" else "Save", primary = true) { save() }
        }
    }

    if (pickTime) TimeDialog(minute, onDismiss = { pickTime = false }) { minute = it; pickTime = false }
    if (pickDate) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton({
                    state.selectedDateMillis?.let { date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    pickDate = false
                }) { Text("SET") }
            },
            dismissButton = { TextButton({ pickDate = false }) { Text("CANCEL") } },
        ) { DatePicker(state) }
    }
}

@Composable
private fun Chip(text: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.border(1.dp, if (on) Pda.Blue else Pda.Border, RoundedCornerShape(3.dp))
            .background(if (on) Color(0xFF0B2A47) else Color.Transparent)
            .clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 7.dp),
    ) { Text(text, color = if (on) Pda.Blue else Pda.Dim, style = MaterialTheme.typography.labelLarge) }
}
