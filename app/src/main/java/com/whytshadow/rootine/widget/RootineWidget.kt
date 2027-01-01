package com.whytshadow.rootine.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontFamily
import androidx.glance.text.Text
import androidx.glance.text.TextDecoration
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.whytshadow.rootine.R
import com.whytshadow.rootine.data.AppState
import com.whytshadow.rootine.data.Repo
import com.whytshadow.rootine.data.toggleOccurrence
import com.whytshadow.rootine.data.toggleReminder
import com.whytshadow.rootine.domain.fmt
import com.whytshadow.rootine.domain.fmtRange
import com.whytshadow.rootine.domain.remindersFor
import com.whytshadow.rootine.domain.tasksFor
import com.whytshadow.rootine.notify.AlarmScheduler
import com.whytshadow.rootine.ui.MainActivity
import com.whytshadow.rootine.ui.QuickAddActivity
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as JTextStyle
import java.util.Locale

private val BLUE = Color(0xFF3794FF)
private val TEXT = Color(0xFFE4E8EE)
private val DIM = Color(0xFF94A3B5)
private val CHECK_W = 36.dp

/**
 * A struck-off row drawn as one image (widgets can't measure text): a small √ in the check column whose bar
 * carries on as the strike through the title. Long titles wrap (up to 3 lines) and every line is struck.
 */
private fun struckRow(context: Context, text: String, rowWidthPx: Int): android.graphics.Bitmap {
    val d = context.resources.displayMetrics.density
    val checkW = CHECK_W.value * d
    val paint = android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 15 * d * context.resources.configuration.fontScale
        typeface = android.graphics.Typeface.MONOSPACE
        color = 0xFF66768A.toInt()
    }
    // Leave slack so the image never has to be shrunk to fit the row.
    val textW = (rowWidthPx - checkW - 12 * d).toInt().coerceAtLeast(1)
    val layout = android.text.StaticLayout.Builder.obtain(text, 0, text.length, paint, textW)
        .setMaxLines(3).setEllipsize(android.text.TextUtils.TruncateAt.END).setIncludePad(false).build()
    val padY = 4 * d
    val strikeY = { line: Int -> padY + layout.getLineBaseline(line) - paint.textSize * 0.3f }
    val h = maxOf(padY * 2 + layout.height, strikeY(0) + 12 * d).toInt()
    val contentW = (checkW + (0 until layout.lineCount).maxOf { layout.getLineRight(it) } + 4 * d).toInt()
    val bmp = android.graphics.Bitmap.createBitmap(contentW.coerceAtLeast(1), h, android.graphics.Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(bmp)
    c.save(); c.translate(checkW, padY); layout.draw(c); c.restore()

    val stroke = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF3794FF.toInt(); style = android.graphics.Paint.Style.STROKE; strokeWidth = 2.2f * d
        strokeCap = android.graphics.Paint.Cap.ROUND; strokeJoin = android.graphics.Paint.Join.ROUND
    }
    val mid = strikeY(0)
    val root = android.graphics.Path().apply {
        moveTo(3 * d, mid + 5 * d); lineTo(7.5f * d, mid + 3 * d); lineTo(11.5f * d, mid + 11 * d); lineTo(17 * d, mid)
        lineTo(checkW + layout.getLineRight(0) + 2 * d, mid)
    }
    c.drawPath(root, stroke)
    for (line in 1 until layout.lineCount) {
        val y = strikeY(line)
        c.drawLine(checkW + layout.getLineLeft(line), y, checkW + layout.getLineRight(line) + 2 * d, y, stroke)
    }
    return bmp
}
private val WARN = Color(0xFFCE9178)
private val GAP = 6.dp

class RootineWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    companion object {
        /** Bumped on every refresh so running sessions recompose with the current time. */
        private val tick = MutableStateFlow(0L)

        /** Hours the schedule window is shifted from "now" by the ▲/▼ buttons; resets after [IDLE_RESET_MS]. */
        private val shift = MutableStateFlow(0)
        @Volatile private var lastShiftAt = 0L
        const val SHIFT_STEP = 2
        const val IDLE_RESET_MS = 60_000L

        suspend fun refresh(context: Context) {
            tick.value = System.currentTimeMillis()
            RootineWidget().updateAll(context)
        }

        suspend fun shiftBy(context: Context, hours: Int) {
            shift.value = (shift.value + hours).coerceIn(-24, 24)
            lastShiftAt = System.currentTimeMillis()
            AlarmScheduler.scheduleWidgetReset(context, IDLE_RESET_MS)
            refresh(context)
        }

        suspend fun resetShift(context: Context, onlyIfIdle: Boolean) {
            if (shift.value == 0) return
            if (onlyIfIdle && System.currentTimeMillis() - lastShiftAt < IDLE_RESET_MS - 2_000) return
            shift.value = 0
            refresh(context)
        }
    }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        Repo.init(context)
        provideContent {
            val state by Repo.state.collectAsState()
            val t by tick.collectAsState()
            val offset by shift.collectAsState()
            val now = if (t == 0L) LocalDateTime.now()
            else LocalDateTime.ofInstant(Instant.ofEpochMilli(maxOf(t, System.currentTimeMillis())), ZoneId.systemDefault())
            WidgetContent(state, now, offset)
        }
    }
}

class RootineWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = RootineWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        Repo.init(context)
        AlarmScheduler.scheduleTick(context)
    }
}

private fun mono(size: Int, color: Color, strike: Boolean = false) = TextStyle(
    color = ColorProvider(color), fontSize = size.sp, fontFamily = FontFamily.Monospace,
    textDecoration = if (strike) TextDecoration.LineThrough else null,
)

@Composable
private fun WidgetContent(state: AppState, now: LocalDateTime, offset: Int) {
    val size = LocalSize.current
    // Schedule gets the full width on top; tasks and reminders share the bottom, each scrolling on its own.
    val topH = (size.height - GAP) * 0.58f
    val bottomH = size.height - GAP - topH
    val halfW = (size.width - GAP) / 2
    val today = now.toLocalDate()
    Column(
        GlanceModifier.fillMaxSize().appWidgetBackground()
            .cornerRadius(android.R.dimen.system_app_widget_background_radius)
    ) {
        SchedulePanel(state, now, offset, size.width, topH)
        Spacer(GlanceModifier.height(GAP))
        Row(GlanceModifier.fillMaxWidth().height(bottomH)) {
            TasksPanel(state, today, halfW, bottomH)
            Spacer(GlanceModifier.width(GAP))
            RemindersPanel(state, today, size.width - GAP - halfW, bottomH)
        }
    }
}

private val PAD_H = 12.dp
private val PAD_V = 10.dp
private val HEADER_H = 28.dp

@Composable
private fun Panel(bg: Int, width: Dp, height: Dp, content: @Composable () -> Unit) {
    Box(
        GlanceModifier.width(width).height(height).background(ImageProvider(bg))
            .padding(horizontal = PAD_H, vertical = PAD_V)
    ) { content() }
}

@Composable
private fun Header(title: String, right: String, rightColor: Color = Color.White, onRight: androidx.glance.action.Action? = null) {
    Column(GlanceModifier.fillMaxWidth().height(HEADER_H)) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("> $title", style = mono(12, BLUE))
            Spacer(GlanceModifier.defaultWeight())
            Text(right, style = mono(12, rightColor), modifier = if (onRight != null) GlanceModifier.clickable(onRight) else GlanceModifier)
        }
        Spacer(GlanceModifier.height(4.dp))
        Box(GlanceModifier.fillMaxWidth().height(1.dp).background(Color(0x660E5A96))) {}
    }
}

@Composable
private fun SchedulePanel(state: AppState, now: LocalDateTime, offset: Int, width: Dp, height: Dp) {
    val context = LocalContext.current
    val from = TimelineRenderer.windowStart(now).plusHours(offset.toLong())
    Panel(R.drawable.widget_panel_top, width, height) {
        Column(GlanceModifier.fillMaxSize()) {
            val range = fmtRange(from, from.plusHours(TimelineRenderer.HOURS))
            if (offset == 0) Header("SCHEDULE", range)
            else Header("SCHEDULE", "↺ $range", rightColor = WARN, onRight = actionRunCallback<ResetScheduleAction>())
            val density = context.resources.displayMetrics.density
            val imgW = width - PAD_H * 2
            val imgH = height - PAD_V * 2 - HEADER_H
            val bmp = TimelineRenderer.render(
                context, state, now, (imgW.value * density).toInt(), (imgH.value * density).toInt(), offset,
            )
            Box(GlanceModifier.fillMaxWidth().defaultWeight()) {
                Image(
                    provider = ImageProvider(bmp),
                    contentDescription = "Schedule",
                    contentScale = ContentScale.FillBounds,
                    modifier = GlanceModifier.fillMaxSize().clickable(actionStartActivity<MainActivity>()),
                )
                Column(GlanceModifier.fillMaxSize(), horizontalAlignment = Alignment.End) {
                    ShiftButton("▲", "Earlier", -RootineWidget.SHIFT_STEP)
                    Spacer(GlanceModifier.defaultWeight())
                    ShiftButton("▼", "Later", RootineWidget.SHIFT_STEP)
                }
            }
        }
    }
}

private val SHIFT_KEY = ActionParameters.Key<Int>("shift")

@Composable
private fun ShiftButton(symbol: String, description: String, hours: Int) {
    Box(
        GlanceModifier.size(32.dp).background(ImageProvider(R.drawable.widget_add_bg))
            .clickable(actionRunCallback<ShiftScheduleAction>(actionParametersOf(SHIFT_KEY to hours))),
        contentAlignment = Alignment.Center,
    ) { Text(symbol, style = mono(13, BLUE)) }
}

class ShiftScheduleAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        RootineWidget.shiftBy(context, parameters[SHIFT_KEY] ?: return)
    }
}

class ResetScheduleAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        RootineWidget.resetShift(context, onlyIfIdle = false)
    }
}

private val KEY = ActionParameters.Key<String>("key")

@Composable
private fun CheckRow(done: Boolean, text: String, tag: String?, rowWidth: Dp, action: androidx.glance.action.Action) {
    // The whole row strikes the item off, not just the √ box.
    if (done) {
        val context = LocalContext.current
        val density = context.resources.displayMetrics.density
        val bmp = struckRow(context, text, (rowWidth.value * density).toInt())
        Box(GlanceModifier.fillMaxWidth().padding(vertical = 2.dp).clickable(action)) {
            Image(
                provider = ImageProvider(bmp),
                contentDescription = "$text (done). Tap to undo",
                modifier = GlanceModifier.width((bmp.width / density).dp).height((bmp.height / density).dp),
            )
        }
        return
    }
    Row(GlanceModifier.fillMaxWidth().padding(vertical = 2.dp).clickable(action), verticalAlignment = Alignment.Top) {
        Box(GlanceModifier.width(CHECK_W).height(24.dp), contentAlignment = Alignment.CenterStart) {
            Image(
                provider = ImageProvider(R.drawable.ic_root_box),
                contentDescription = "Mark done",
                colorFilter = ColorFilter.tint(ColorProvider(BLUE)),
                modifier = GlanceModifier.size(21.dp),
            )
        }
        Column(GlanceModifier.defaultWeight()) {
            // Long titles wrap onto further lines rather than being cut off.
            Text(text, style = mono(15, TEXT), maxLines = 3)
            if (tag != null) Text(tag, style = mono(11, WARN))
        }
    }
}

@Composable
private fun TasksPanel(state: AppState, today: LocalDate, width: Dp, height: Dp) {
    val tasks = tasksFor(state, today).sortedBy { it.done }
    Panel(R.drawable.widget_panel_bl, width, height) {
        Column(GlanceModifier.fillMaxSize()) {
            Header("TASKS", "${tasks.count { it.done }}/${tasks.size}")
            if (tasks.isEmpty()) Text("// all clear", style = mono(12, DIM))
            LazyColumn(GlanceModifier.fillMaxSize()) {
                items(tasks, itemId = { it.key.hashCode().toLong() }) { o ->
                    val tag = o.movedFrom?.let { "◂" + it.dayOfWeek.getDisplayName(JTextStyle.SHORT, Locale.ENGLISH).uppercase() }
                    CheckRow(o.done, o.task.title, tag, width - PAD_H * 2, actionRunCallback<ToggleTaskAction>(actionParametersOf(KEY to o.key)))
                }
            }
        }
    }
}

@Composable
private fun RemindersPanel(state: AppState, today: LocalDate, width: Dp, height: Dp) {
    val items = remindersFor(state, today)
    val zone = ZoneId.systemDefault()
    Panel(R.drawable.widget_panel_br, width, height) {
        Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.BottomEnd) {
            Column(GlanceModifier.fillMaxSize()) {
                Header("REMINDERS", "${items.count { it.doneDay == null }}")
                if (items.isEmpty()) Text("// tap + to add", style = mono(12, DIM))
                LazyColumn(GlanceModifier.fillMaxSize()) {
                    items(items, itemId = { it.id.hashCode().toLong() }) { r ->
                        val tag = r.remindAt?.let {
                            val t = LocalDateTime.ofInstant(Instant.ofEpochMilli(it), zone)
                            val day = if (t.toLocalDate() == today) "" else t.format(DateTimeFormatter.ofPattern("dd MMM ", Locale.ENGLISH))
                            "⏰ $day${fmt(t)}"
                        }
                        CheckRow(r.doneDay != null, r.title, tag, width - PAD_H * 2, actionRunCallback<ToggleReminderAction>(actionParametersOf(KEY to r.id)))
                    }
                }
            }
            Box(GlanceModifier.padding(end = 4.dp, bottom = 4.dp)) {
                Box(
                    GlanceModifier.size(44.dp).background(ImageProvider(R.drawable.widget_add_bg))
                        .clickable(actionStartActivity<QuickAddActivity>()),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("+", style = mono(26, BLUE))
                }
            }
        }
    }
}
class ToggleTaskAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        Repo.init(context)
        val key = parameters[KEY] ?: return
        Repo.update { it.toggleOccurrence(key) }
    }
}

class ToggleReminderAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        Repo.init(context)
        val id = parameters[KEY] ?: return
        Repo.update { it.toggleReminder(id, LocalDate.now()) }
    }
}
