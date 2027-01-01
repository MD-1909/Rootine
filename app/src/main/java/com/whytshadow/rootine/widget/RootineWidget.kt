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

/** Single-line done title with a 2dp blue strike that spans exactly the (possibly ellipsized) text. */
private fun struckText(context: Context, text: String, maxWidthPx: Int): android.graphics.Bitmap {
    val d = context.resources.displayMetrics.density
    val paint = android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 15 * d * context.resources.configuration.fontScale
        typeface = android.graphics.Typeface.MONOSPACE
        color = 0xFF66768A.toInt()
    }
    val shown = android.text.TextUtils.ellipsize(text, paint, maxWidthPx.coerceAtLeast(1).toFloat(), android.text.TextUtils.TruncateAt.END).toString()
    val fm = paint.fontMetrics
    val w = (paint.measureText(shown) + 2 * d).toInt().coerceAtLeast(1)
    val h = (fm.descent - fm.ascent + 4 * d).toInt()
    val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(bmp)
    val baseline = 2 * d - fm.ascent
    c.drawText(shown, 0f, baseline, paint)
    val strikeY = baseline - paint.textSize * 0.3f
    c.drawRect(0f, strikeY - 1 * d, w.toFloat(), strikeY + 1 * d, android.graphics.Paint().apply { color = 0xCC3794FF.toInt() })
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
    val topH = (size.height - GAP) * 0.6f
    val bottomH = size.height - GAP - topH
    val leftW = (size.width - GAP) * 0.57f
    val rightW = size.width - GAP - leftW
    val today = now.toLocalDate()
    Column(
        GlanceModifier.fillMaxSize().appWidgetBackground()
            .cornerRadius(android.R.dimen.system_app_widget_background_radius)
    ) {
        Row(GlanceModifier.fillMaxWidth().height(topH)) {
            SchedulePanel(state, now, offset, leftW, topH)
            Spacer(GlanceModifier.width(GAP))
            TasksPanel(state, today, rightW, topH)
        }
        Spacer(GlanceModifier.height(GAP))
        RemindersPanel(state, today, size.width, bottomH)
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
    Panel(R.drawable.widget_panel_tl, width, height) {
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
    Row(GlanceModifier.fillMaxWidth().padding(vertical = 2.dp).clickable(action), verticalAlignment = Alignment.CenterVertically) {
        Box(GlanceModifier.size(CHECK_W), contentAlignment = Alignment.CenterStart) {
            Image(
                provider = ImageProvider(if (done) R.drawable.ic_root_check else R.drawable.ic_root_box),
                contentDescription = if (done) "Mark not done" else "Mark done",
                colorFilter = ColorFilter.tint(ColorProvider(BLUE)),
                modifier = GlanceModifier.size(21.dp),
            )
        }
        Column(GlanceModifier.defaultWeight()) {
            if (done) {
                // Widgets can't measure text, so struck-off titles are drawn as an image whose bar ends with the text.
                val context = LocalContext.current
                val bmp = struckText(context, text, ((rowWidth - CHECK_W).value * context.resources.displayMetrics.density).toInt())
                val density = context.resources.displayMetrics.density
                Image(
                    provider = ImageProvider(bmp),
                    contentDescription = "$text (done)",
                    modifier = GlanceModifier.width((bmp.width / density).dp).height((bmp.height / density).dp),
                )
            } else {
                Text(text, style = mono(15, TEXT), maxLines = 2)
                if (tag != null) Text(tag, style = mono(11, WARN))
            }
        }
    }
}

@Composable
private fun TasksPanel(state: AppState, today: LocalDate, width: Dp, height: Dp) {
    val tasks = tasksFor(state, today).sortedBy { it.done }
    Panel(R.drawable.widget_panel_tr, width, height) {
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
    Panel(R.drawable.widget_panel_bottom, width, height) {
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
