package com.whytshadow.rootine.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.whytshadow.rootine.R
import com.whytshadow.rootine.domain.fmt
import com.whytshadow.rootine.ui.theme.Mono
import com.whytshadow.rootine.ui.theme.Pda

private val PanelShape = RoundedCornerShape(4.dp)

fun Modifier.scanlines(): Modifier = drawWithContent {
    drawContent()
    val step = 3.dp.toPx()
    var y = 0f
    while (y < size.height) {
        drawRect(Color.White.copy(alpha = 0.03f), Offset(0f, y), Size(size.width, 1f))
        y += step
    }
}

@Composable
fun Panel(
    title: String,
    modifier: Modifier = Modifier,
    right: String? = null,
    action: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .border(BorderStroke(3.dp, Pda.Blue.copy(alpha = 0.12f)), PanelShape)
            .padding(1.dp)
            .border(BorderStroke(1.dp, Pda.Border), PanelShape)
            .background(Pda.Panel, PanelShape)
            .scanlines()
            .padding(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("> $title", color = Pda.Blue, style = MaterialTheme.typography.labelMedium, letterSpacing = 1.sp)
            Spacer(Modifier.weight(1f))
            if (right != null) Text(right, color = Color.White, style = MaterialTheme.typography.labelMedium)
            action?.invoke()
        }
        DashedRule()
        content()
    }
}

@Composable
fun DashedRule(modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxWidth().padding(vertical = 5.dp).height(1.dp)) {
        var x = 0f
        while (x < size.width) {
            drawRect(Pda.Border, Offset(x, 0f), Size(4.dp.toPx(), 1.dp.toPx()))
            x += 7.dp.toPx()
        }
    }
}

@Composable
fun RootCheck(done: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(40.dp).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(
            painterResource(if (done) R.drawable.ic_root_check else R.drawable.ic_root_box),
            contentDescription = if (done) "Mark not done" else "Mark done",
            tint = Pda.Blue,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
fun CheckItem(done: Boolean, title: String, tag: String?, onToggle: () -> Unit, onClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().let { if (onClick != null) it.clickable(onClick = onClick) else it },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RootCheck(done, onToggle)
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            Text(
                title,
                color = if (done) Pda.Dim else Pda.Text,
                textDecoration = if (done) TextDecoration.LineThrough else null,
                style = MaterialTheme.typography.bodyLarge,
            )
            if (tag != null) Text(tag, color = Pda.Warn, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
fun PdaButton(text: String, modifier: Modifier = Modifier, primary: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier
            .border(1.dp, if (primary) Pda.Blue else Pda.Border, RoundedCornerShape(3.dp))
            .background(if (primary) Color(0xFF0B2A47) else Color.Transparent, RoundedCornerShape(3.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text.uppercase(), color = Pda.Blue, style = MaterialTheme.typography.labelLarge, letterSpacing = 1.sp)
    }
}

@Composable
fun AddButton(onClick: () -> Unit) {
    Box(
        Modifier.size(30.dp).border(1.dp, Pda.Blue, RoundedCornerShape(3.dp)).background(Color(0xFF06121F))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text("+", color = Pda.Blue, fontSize = 20.sp) }
}

@Composable
fun Logo(height: Dp = 28.dp) {
    val h = height
    Row(verticalAlignment = Alignment.Bottom) {
        Box(Modifier.height(h).width(h * 2.2f)) {
            Canvas(Modifier.matchParentSize()) {
                val s = size.height / 44f
                val p = Path().apply {
                    moveTo(2 * s, 25 * s); lineTo(8 * s, 22 * s); lineTo(15 * s, 40 * s)
                    lineTo(24 * s, 3 * s); lineTo(size.width - 1 * s, 3 * s)
                }
                drawPath(p, Pda.Blue, style = Stroke(3.4f * s, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            Text(
                "ine", color = Color.White, fontFamily = Mono, fontWeight = FontWeight.Bold,
                fontSize = (h.value * 0.62f).sp,
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = h * 0.12f),
            )
        }
    }
}

@Composable
fun SwitchRow(label: String, checked: Boolean, sub: String? = null, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (sub != null) Text(sub, color = Pda.Dim, style = MaterialTheme.typography.labelSmall)
        }
        Switch(
            checked, onChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = Color(0xFF0B2A47), checkedThumbColor = Pda.Blue, checkedBorderColor = Pda.Blue,
                uncheckedTrackColor = Color.Transparent, uncheckedBorderColor = Pda.Border, uncheckedThumbColor = Pda.Dim,
            ),
        )
    }
}

@Composable
fun ValueRow(label: String, value: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(value, color = Pda.Blue, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
fun TimeRow(label: String, minute: Int, onChange: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    ValueRow(label, fmt(minute)) { open = true }
    if (open) TimeDialog(minute, onDismiss = { open = false }) { onChange(it); open = false }
}

@Composable
fun Stepper(label: String, value: Int, suffix: String, step: Int, range: IntRange, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        StepBtn("−") { onChange((value - step).coerceIn(range)) }
        Text("$value$suffix", color = Pda.Blue, modifier = Modifier.width(72.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        StepBtn("+") { onChange((value + step).coerceIn(range)) }
    }
}

@Composable
private fun StepBtn(t: String, onClick: () -> Unit) {
    Box(Modifier.size(34.dp).border(1.dp, Pda.Border, RoundedCornerShape(3.dp)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(t, color = Pda.Blue, fontSize = 18.sp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeDialog(minute: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val state = rememberTimePickerState(minute / 60, minute % 60, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF0A1220),
        shape = PanelShape,
        modifier = Modifier.border(1.dp, Pda.Border, PanelShape),
        confirmButton = { TextButton({ onPick(state.hour * 60 + state.minute) }) { Text("SET") } },
        dismissButton = { TextButton(onDismiss) { Text("CANCEL") } },
        text = {
            TimePicker(
                state,
                colors = TimePickerDefaults.colors(
                    clockDialColor = Color(0xFF0E1622),
                    timeSelectorSelectedContainerColor = Color(0xFF0B2A47),
                    timeSelectorUnselectedContainerColor = Color(0xFF0E1622),
                    timeSelectorSelectedContentColor = Pda.Blue,
                ),
            )
        },
    )
}

@Composable
fun PdaDialog(
    title: String,
    onDismiss: () -> Unit,
    confirm: String = "SAVE",
    onConfirm: () -> Unit,
    extra: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF0A1220),
        shape = PanelShape,
        modifier = Modifier.border(1.dp, Pda.Border, PanelShape),
        title = { Text("> $title", color = Pda.Blue, style = MaterialTheme.typography.titleMedium) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(4.dp), content = content) },
        confirmButton = { TextButton(onConfirm) { Text(confirm) } },
        dismissButton = {
            Row {
                extra?.invoke()
                TextButton(onDismiss) { Text("CANCEL") }
            }
        },
    )
}

@Composable
fun PdaField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value, onChange,
        label = { Text(label) },
        singleLine = true,
        shape = RoundedCornerShape(3.dp),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Pda.Blue, unfocusedBorderColor = Pda.Border, cursorColor = Pda.Blue,
            focusedLabelColor = Pda.Blue,
        ),
        modifier = modifier.fillMaxWidth(),
    )
}

private val DAY_LETTERS = listOf("M", "T", "W", "T", "F", "S", "S")

@Composable
fun DayChips(days: Set<Int>, onChange: (Set<Int>) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for (i in 1..7) {
            val on = i in days
            Box(
                Modifier.size(32.dp)
                    .border(1.dp, if (on) Pda.Blue else Pda.Border, RoundedCornerShape(3.dp))
                    .background(if (on) Color(0xFF0B2A47) else Color.Transparent)
                    .clickable { onChange(if (on) days - i else days + i) },
                contentAlignment = Alignment.Center,
            ) { Text(DAY_LETTERS[i - 1], color = if (on) Pda.Blue else Pda.Dim) }
        }
    }
}

fun daysLabel(days: Set<Int>): String = when {
    days.size == 7 -> "EVERY DAY"
    days.isEmpty() -> "NEVER"
    else -> days.sorted().joinToString(" ") { listOf("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN")[it - 1] }
}

@Composable
fun Mini(text: String, color: Color = Pda.Dim) =
    Text(text, color = color, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
