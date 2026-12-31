package com.whytshadow.rootine.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.whytshadow.rootine.data.AppState
import com.whytshadow.rootine.data.SpanKind
import com.whytshadow.rootine.domain.EntryKind
import com.whytshadow.rootine.domain.TimelineEntry
import com.whytshadow.rootine.domain.fmt
import com.whytshadow.rootine.domain.fmtRange
import com.whytshadow.rootine.domain.timeline
import com.whytshadow.rootine.domain.spans
import com.whytshadow.rootine.ui.Mini
import com.whytshadow.rootine.ui.theme.Pda
import com.whytshadow.rootine.widget.TimelineRenderer
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

private fun spanColor(kind: SpanKind) = Color(TimelineRenderer.spanColor(kind))

private fun dayEntries(state: AppState, date: LocalDate): List<TimelineEntry> {
    val start = date.atStartOfDay()
    return timeline(state, start, start.plusDays(1))
}

private fun accentOf(e: TimelineEntry) = if (e.kind == EntryKind.NAMAZ) Pda.Teal else Pda.Blue
private fun isActive(e: TimelineEntry, now: LocalDateTime) = !now.isBefore(e.start) && now.isBefore(e.end)
private fun subtitle(e: TimelineEntry) = if (e.kind == EntryKind.SCHEDULE) fmtRange(e.start, e.end) else "Jamat ${fmt(e.start)}"

/** Span start/end markers (work, offline, sleep) that fall on [date], interleaved with the day's entries by time. */
private sealed interface DayItem { val at: LocalDateTime }
private data class EntryRow(val e: TimelineEntry) : DayItem { override val at get() = e.start }
private data class SpanMark(override val at: LocalDateTime, val kind: SpanKind, val start: Boolean) : DayItem {
    val text get() = if (start) kind.startWord else kind.endWord
}

private fun rows(state: AppState, date: LocalDate): List<DayItem> {
    val start = date.atStartOfDay()
    val end = start.plusDays(1)
    val marks = spans(state, start, end).flatMap { listOf(SpanMark(it.start, it.kind, true), SpanMark(it.end, it.kind, false)) }
        .filter { !it.at.isBefore(start) && it.at.isBefore(end) }
    // Markers sort ahead of entries at the same minute, entries keep their timeline order.
    return (marks + dayEntries(state, date).map { EntryRow(it) })
        .sortedWith(compareBy<DayItem> { it.at }.thenBy { if (it is SpanMark) 0 else 1 })
}

fun formatSpan(minutes: Long): String = when {
    minutes < 60 -> "${minutes}m"
    minutes % 60 == 0L -> "${minutes / 60}h"
    else -> "${minutes / 60}h %02dm".format(minutes % 60)
}

@Composable
private fun SpanRule(text: String, color: Color) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        DashLine(Modifier.weight(1f), color)
        Text("  $text  ", color = color, style = MaterialTheme.typography.labelSmall)
        DashLine(Modifier.weight(1f), color)
    }
}

@Composable
private fun DashLine(modifier: Modifier, color: Color) {
    Canvas(modifier.height(1.dp)) {
        var x = 0f
        while (x < size.width) {
            drawRect(color.copy(alpha = 0.6f), Offset(x, 0f), Size(4.dp.toPx(), size.height)); x += 7.dp.toPx()
        }
    }
}

@Composable
private fun EntryItem(e: TimelineEntry, now: LocalDateTime) {
    val active = isActive(e, now)
    val past = !e.end.isAfter(now)
    val accent = accentOf(e)
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp)
            .background(if (active) accent.copy(alpha = 0.16f) else Color.Transparent),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(2.dp).height(38.dp).background(accent.copy(alpha = if (past) 0.35f else 1f)))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f).padding(vertical = 3.dp)) {
            Text(e.title, color = if (past) Pda.Dim else Pda.Text, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle(e), color = if (past) Pda.Dim else accent, style = MaterialTheme.typography.labelMedium)
        }
        if (active) Text("◀ NOW ", color = Pda.Red, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
fun ListView(state: AppState, date: LocalDate, now: LocalDateTime) {
    val items = rows(state, date)
    if (items.none { it is EntryRow }) Mini("// add daily blocks in BLUEPRINT")
    items.forEach {
        when (it) {
            is EntryRow -> EntryItem(it.e, now)
            is SpanMark -> SpanRule("${it.text} · ${fmt(it.at)}", spanColor(it.kind))
        }
    }
}

private const val HOUR_DP = 64

@Composable
fun WaterfallView(state: AppState, date: LocalDate, now: LocalDateTime) {
    val context = LocalContext.current
    val scroll = rememberScrollState()
    val hourPx = with(LocalDensity.current) { HOUR_DP.dp.toPx() }
    LaunchedEffect(date) {
        val start = date.atStartOfDay()
        val focus = if (now.toLocalDate() == date) now.minusMinutes(90)
        else dayEntries(state, date).firstOrNull { !it.start.isBefore(start.plusHours(5)) }?.start?.minusMinutes(30)
            ?: start.plusHours(7)
        scroll.scrollTo((Duration.between(start, focus).toMinutes().coerceAtLeast(0) / 60f * hourPx).toInt())
    }
    Box(Modifier.fillMaxWidth().height(520.dp).verticalScroll(scroll)) {
        Canvas(Modifier.fillMaxWidth().height((HOUR_DP * 24).dp)) {
            drawIntoCanvas {
                TimelineRenderer.draw(
                    it.nativeCanvas, context, state, date.atStartOfDay(), 24, now,
                    size.width.toInt(), size.height.toInt(), scanlines = false,
                )
            }
        }
    }
    val dayStart = date.atStartOfDay()
    val kinds = spans(state, dayStart, dayStart.plusDays(1)).map { it.kind }.distinct()
    if (kinds.isNotEmpty()) Row {
        kinds.forEach { Text("▨ ${it.label.lowercase()}   ", color = spanColor(it), style = MaterialTheme.typography.labelSmall) }
    }
}

@Composable
fun NowNextView(state: AppState, now: LocalDateTime) {
    val entries = dayEntries(state, now.toLocalDate())
    val current = entries.filter { isActive(it, now) }.maxByOrNull { it.start }
    val upcoming = entries.filter { it.start.isAfter(now) }
    val next = upcoming.firstOrNull()
    val done = entries.filter { !it.end.isAfter(now) }
    var showDone by remember { mutableStateOf(false) }

    val accent = current?.let { accentOf(it) } ?: Pda.Dim
    Column(
        Modifier.fillMaxWidth().padding(vertical = 4.dp)
            .border(1.dp, accent, androidx.compose.foundation.shape.RoundedCornerShape(3.dp))
            .background(accent.copy(alpha = 0.12f)).padding(12.dp)
    ) {
        if (current != null) {
            Text("● NOW · until ${fmt(current.end)}", color = Pda.Red, style = MaterialTheme.typography.labelSmall)
            Text(current.title, color = Color.White, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(vertical = 4.dp))
            Text(subtitle(current), color = accent, style = MaterialTheme.typography.labelMedium)
            val total = Duration.between(current.start, current.end).toMinutes().coerceAtLeast(1)
            val elapsed = Duration.between(current.start, now).toMinutes()
            Box(Modifier.padding(top = 10.dp).fillMaxWidth().height(4.dp).background(Color(0xFF0E2235))) {
                Box(Modifier.fillMaxWidth(elapsed.toFloat() / total).height(4.dp).background(accent))
            }
            Mini("${formatSpan(total - elapsed)} left", Pda.Dim)
        } else {
            Text("● FREE", color = Pda.Dim, style = MaterialTheme.typography.labelSmall)
            Text("Nothing scheduled right now", color = Pda.Text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 4.dp))
        }
    }

    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f)) {
            if (next != null) {
                Mini("NEXT · ${next.title.uppercase()}", accentOf(next))
                Text(formatSpan(Duration.between(now, next.start).toMinutes() + 1), color = Color.White, style = MaterialTheme.typography.headlineMedium)
                Mini("at ${fmt(next.start)}")
            } else Mini("// nothing else today")
        }
        // The next span boundary: "<SPAN> ENDS IN" while inside one, otherwise the next one starting.
        val around = spans(state, now.minusDays(1), now.plusDays(1))
        val boundary = (around.filter { !now.isBefore(it.start) && now.isBefore(it.end) }.map { Triple(it.kind, it.end, true) } +
            around.filter { it.start.isAfter(now) }.map { Triple(it.kind, it.start, false) })
            .minByOrNull { it.second }
        if (boundary != null) Column(horizontalAlignment = Alignment.End) {
            val (kind, at, ending) = boundary
            Mini(if (ending) "${kind.label.uppercase()} ENDS IN" else "${kind.label.uppercase()} IN", spanColor(kind))
            Text(formatSpan(Duration.between(now, at).toMinutes() + 1), color = spanColor(kind), style = MaterialTheme.typography.titleLarge)
        }
    }

    val later = upcoming.drop(1)
    if (later.isNotEmpty()) {
        Mini("> LATER TODAY · ${later.size}", Pda.Blue)
        later.forEach { EntryItem(it, now) }
    }
    if (done.isNotEmpty()) {
        Text(
            "${if (showDone) "▾" else "▸"} ${done.size} earlier block${if (done.size == 1) "" else "s"} done",
            color = Pda.Dim, style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.fillMaxWidth().clickable { showDone = !showDone }.padding(vertical = 8.dp),
        )
        if (showDone) done.forEach { EntryItem(it, now) }
    }
}

@Composable
fun LogView(state: AppState, date: LocalDate, now: LocalDateTime) {
    val items = rows(state, date)
    if (items.none { it is EntryRow }) Mini("// add daily blocks in BLUEPRINT")
    val style = MaterialTheme.typography.bodyMedium
    items.forEach { row ->
        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            val time = fmt(row.at)
            when (row) {
                is SpanMark -> {
                    val color = spanColor(row.kind)
                    Text(time, color = color, style = style, modifier = Modifier.widthIn(min = 76.dp))
                    Text("── ${row.text.lowercase()} ", color = color, style = style)
                    Text("─".repeat(40), color = color.copy(alpha = 0.6f), style = style, maxLines = 1, overflow = TextOverflow.Clip, modifier = Modifier.weight(1f))
                }
                is EntryRow -> {
                    val e = row.e
                    val past = !e.end.isAfter(now)
                    val active = isActive(e, now)
                    val color = when { past -> Pda.Dim.copy(alpha = 0.7f); e.kind == EntryKind.NAMAZ -> Pda.Teal; else -> Pda.Blue }
                    // "‹" marks blocks carried over from the previous evening.
                    Text(if (e.start.toLocalDate().isBefore(date)) "‹$time" else time, color = color, style = style, modifier = Modifier.widthIn(min = 76.dp))
                    Text(e.title + " ", color = if (past) Pda.Dim else Pda.Text, style = style, maxLines = 1)
                    Text(".".repeat(60), color = Pda.Dim.copy(alpha = 0.5f), style = style, maxLines = 1, overflow = TextOverflow.Clip, modifier = Modifier.weight(1f))
                    Text(
                        when { active -> " [ NOW]"; past -> " [done]"; else -> "" },
                        color = if (active) Pda.Red else Pda.Dim, style = style,
                    )
                }
            }
        }
    }
    Text("> _", color = Pda.Dim, style = style, modifier = Modifier.padding(top = 8.dp))
}
