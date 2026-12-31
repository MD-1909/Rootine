package com.whytshadow.rootine.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import com.whytshadow.rootine.data.AppState
import com.whytshadow.rootine.domain.EntryKind
import com.whytshadow.rootine.domain.TimelineEntry
import com.whytshadow.rootine.domain.fmt
import com.whytshadow.rootine.domain.fmtRange
import com.whytshadow.rootine.domain.hourLabel
import com.whytshadow.rootine.domain.timeline
import java.time.Duration
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/** Draws the widget's 4-hour schedule window (current hour + next 3) as a bitmap. */
object TimelineRenderer {
    const val HOURS = 4L
    private const val BLUE = 0xFF3794FF.toInt()
    private const val TEAL = 0xFF4EC9B0.toInt()
    private const val RED = 0xFFFF5F5F.toInt()

    fun windowStart(now: LocalDateTime): LocalDateTime = now.truncatedTo(ChronoUnit.HOURS)

    fun render(context: Context, state: AppState, now: LocalDateTime, w: Int, h: Int): Bitmap {
        val d = context.resources.displayMetrics.density
        val bmp = Bitmap.createBitmap(w.coerceAtLeast(1), h.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val mono = Typeface.MONOSPACE
        val sp = d * context.resources.configuration.fontScale
        val from = windowStart(now)
        val to = from.plusHours(HOURS)
        val totalMin = HOURS * 60f
        val gutter = 36 * d
        fun y(t: LocalDateTime) = (Duration.between(from, t).toMinutes().toFloat() / totalMin * h).coerceIn(0f, h.toFloat())

        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x2E3794FF; strokeWidth = 1 * d }
        val half = Paint(line).apply { color = 0x143794FF; pathEffect = DashPathEffect(floatArrayOf(3 * d, 3 * d), 0f) }
        val label = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF7F95AD.toInt(); textSize = 11 * sp; typeface = mono }
        for (i in 0 until HOURS) {
            val yy = i * h / HOURS.toFloat()
            c.drawLine(0f, yy, w.toFloat(), yy, line)
            c.drawText(hourLabel(from.plusHours(i).hour), 1 * d, yy + 12 * sp, label)
            val yh = yy + h / HOURS / 2f
            c.drawLine(gutter, yh, w.toFloat(), yh, half)
        }

        val entries = timeline(state, from, to)
        val lanes = assignLanes(entries)
        val title = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 14 * sp; typeface = mono }
        val sub = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11.5f * sp; typeface = mono }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        val bar = Paint(Paint.ANTI_ALIAS_FLAG)
        val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 1.5f * d; maskFilter = BlurMaskFilter(4 * d, BlurMaskFilter.Blur.NORMAL)
        }
        val minH = 20 * sp
        for (e in entries) {
            val (lane, count) = lanes.getValue(e.id)
            val laneW = (w - gutter - 2 * d) / count
            val left = gutter + lane * laneW
            val top = y(e.start)
            val bottom = maxOf(y(e.end), top + minH).coerceAtMost(h.toFloat())
            val r = RectF(left, minOf(top, bottom - minH), left + laneW - 2 * d, bottom - 1 * d)
            val accent = if (e.kind == EntryKind.NAMAZ) TEAL else BLUE
            val active = !now.isBefore(e.start) && now.isBefore(e.end)
            val past = !e.end.isAfter(now)
            fill.color = (accent and 0x00FFFFFF) or ((if (active) 0x48 else if (past) 0x14 else 0x2E) shl 24)
            c.drawRect(r, fill)
            bar.color = if (past) (accent and 0x00FFFFFF) or (0x66 shl 24) else accent
            c.drawRect(r.left, r.top, r.left + 2 * d, r.bottom, bar)
            if (active) {
                glow.color = accent
                c.drawRect(r, glow)
            }
            val textColor = if (e.kind == EntryKind.NAMAZ) 0xFFC8FFF2.toInt() else 0xFFD4E9FF.toInt()
            title.color = if (past) (textColor and 0x00FFFFFF) or (0x80 shl 24) else textColor
            sub.color = (textColor and 0x00FFFFFF) or (0x99 shl 24)
            val avail = r.width() - 8 * d
            c.save()
            c.clipRect(r)
            val name = if (e.kind == EntryKind.NAMAZ) "${e.title} \u00B7 ${fmt(e.start)}" else e.title
            val t = TextUtils.ellipsize(name, title, avail, TextUtils.TruncateAt.END).toString()
            c.drawText(t, r.left + 6 * d, r.top + 15 * sp, title)
            if (r.height() > 34 * sp && e.kind == EntryKind.SCHEDULE) {
                val span = fmtRange(e.start, e.end)
                c.drawText(TextUtils.ellipsize(span, sub, avail, TextUtils.TruncateAt.END).toString(), r.left + 6 * d, r.top + 30 * sp, sub)
            }
            c.restore()
        }

        if (entries.isEmpty()) {
            val empty = TextPaint(label).apply { textSize = 12 * sp }
            c.drawText("// nothing scheduled", gutter + 4 * d, h / 2f, empty)
        }

        // Dim the elapsed part of the window, then draw the "now" marker.
        val ny = y(now)
        c.drawRect(0f, 0f, w.toFloat(), ny, Paint().apply { color = 0x55000000 })
        val nowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = RED; strokeWidth = 1.2f * d }
        val nowGlow = Paint(nowPaint).apply { strokeWidth = 3 * d; alpha = 110; maskFilter = BlurMaskFilter(3 * d, BlurMaskFilter.Blur.NORMAL) }
        c.drawLine(gutter - 2 * d, ny, w.toFloat(), ny, nowGlow)
        c.drawLine(gutter - 2 * d, ny, w.toFloat(), ny, nowPaint)
        val nowLabel = TextPaint(label).apply { color = 0xFFFF8080.toInt(); textSize = 10 * sp; isFakeBoldText = true }
        c.drawText("NOW", 1 * d, (ny + 4 * sp).coerceIn(11 * sp, h - 2 * d), nowLabel)

        val scan = Paint().apply { color = 0x09FFFFFF }
        var sy = 0f
        while (sy < h) { c.drawRect(0f, sy, w.toFloat(), sy + 1, scan); sy += 3 * d }
        return bmp
    }

    /** Greedy lane assignment so overlapping blocks sit side by side. Returns id -> (lane, laneCount). */
    private fun assignLanes(entries: List<TimelineEntry>): Map<String, Pair<Int, Int>> {
        val result = mutableMapOf<String, Pair<Int, Int>>()
        var cluster = mutableListOf<Pair<TimelineEntry, Int>>()
        val laneEnds = mutableListOf<LocalDateTime>()
        var clusterEnd: LocalDateTime? = null
        fun flush() {
            val n = (cluster.maxOfOrNull { it.second } ?: -1) + 1
            cluster.forEach { (e, lane) -> result[e.id] = lane to n }
            cluster = mutableListOf(); laneEnds.clear()
        }
        for (e in entries.sortedBy { it.start }) {
            if (clusterEnd != null && !e.start.isBefore(clusterEnd)) flush()
            var lane = laneEnds.indexOfFirst { !e.start.isBefore(it) }
            if (lane == -1) { laneEnds += e.end; lane = laneEnds.lastIndex } else laneEnds[lane] = e.end
            cluster += e to lane
            clusterEnd = if (clusterEnd == null || e.end.isAfter(clusterEnd)) e.end else clusterEnd
        }
        flush()
        return result
    }
}
