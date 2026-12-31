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
import com.whytshadow.rootine.data.SpanKind
import com.whytshadow.rootine.domain.EntryKind
import com.whytshadow.rootine.domain.TimelineEntry
import com.whytshadow.rootine.domain.fmt
import com.whytshadow.rootine.domain.fmtRange
import com.whytshadow.rootine.domain.hourLabel
import com.whytshadow.rootine.domain.timeline
import com.whytshadow.rootine.domain.spans
import java.time.Duration
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/** Draws schedule timelines: the widget's 4-hour window (current hour + next 3) and the app's full-day waterfall. */
object TimelineRenderer {
    const val HOURS = 4L
    private const val BLUE = 0xFF3794FF.toInt()
    private const val TEAL = 0xFF4EC9B0.toInt()
    private const val RED = 0xFFFF5F5F.toInt()
    /** Accent per overlap layer: VS Code blue, orange, yellow, purple (purple last, as work hours use it). */
    private val PALETTE = intArrayOf(BLUE, 0xFFCE9178.toInt(), 0xFFDCDCAA.toInt(), 0xFFC586C0.toInt())

    private fun withAlpha(color: Int, alpha: Int) = (color and 0x00FFFFFF) or (alpha shl 24)

    /** Mixes [white] (0..1) of white into the accent, keeping the hue recognisable while staying readable. */
    private fun lighten(color: Int, white: Float): Int {
        fun ch(shift: Int) = (((color shr shift) and 0xFF) * (1 - white) + 255 * white).toInt()
        return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    /**
     * Greedy colouring over a fixed span around [from] (so colours stay put as the widget window moves):
     * each block takes the first palette colour not used by a block it overlaps or touches end-to-start.
     */
    private fun assignColors(state: AppState, from: LocalDateTime): Map<String, Int> {
        val anchor = from.toLocalDate().minusDays(1).atStartOfDay()
        val all = timeline(state, anchor, anchor.plusDays(3))
            .filter { it.kind == EntryKind.SCHEDULE }
            .sortedWith(compareBy<TimelineEntry> { it.start }.thenByDescending { it.end })
        val out = HashMap<String, Int>()
        for ((i, e) in all.withIndex()) {
            val used = all.subList(0, i).filter { !it.start.isAfter(e.end) && !e.start.isAfter(it.end) }.mapNotNull { out[it.id] }.toSet()
            out[e.id] = PALETTE.firstOrNull { it !in used } ?: PALETTE[i % PALETTE.size]
        }
        return out
    }

    /** Work purple, offline green, sleep indigo. */
    fun spanColor(kind: SpanKind): Int = when (kind) {
        SpanKind.WORK -> 0xFFC586C0.toInt()
        SpanKind.OFFLINE -> 0xFF6A9955.toInt()
        SpanKind.SLEEP -> 0xFF8E8CF0.toInt()
    }

    fun windowStart(now: LocalDateTime): LocalDateTime = now.truncatedTo(ChronoUnit.HOURS)

    fun render(context: Context, state: AppState, now: LocalDateTime, w: Int, h: Int, offsetHours: Int = 0): Bitmap {
        val bmp = Bitmap.createBitmap(w.coerceAtLeast(1), h.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        draw(
            Canvas(bmp), context, state, windowStart(now).plusHours(offsetHours.toLong()), HOURS, now, w, h,
            spanKinds = SpanKind.entries.filter { state.span(it).showOnWidget },
        )
        return bmp
    }

    /** Draws [hours] hours starting at [from]. The now line and dimming only appear if [now] falls in the range. */
    fun draw(
        c: Canvas, context: Context, state: AppState, from: LocalDateTime, hours: Long, now: LocalDateTime,
        w: Int, h: Int, spanKinds: Collection<SpanKind> = SpanKind.entries, scanlines: Boolean = true,
    ) {
        val d = context.resources.displayMetrics.density
        val mono = Typeface.MONOSPACE
        val sp = d * context.resources.configuration.fontScale
        val to = from.plusHours(hours)
        val totalMin = hours * 60f
        val label = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF7F95AD.toInt(); textSize = 11 * sp; typeface = mono }
        // Gutter layout, measured so the band strips never touch the widest hour label ("12AM").
        val stripW = 3 * d
        val stripStep = 4.5f * d
        val stripsStart = 1 * d + label.measureText("12AM") + 5 * d
        val gutter = stripsStart + SpanKind.entries.size * stripStep + 3 * d
        val nowInRange = !now.isBefore(from) && now.isBefore(to)
        fun y(t: LocalDateTime) = (Duration.between(from, t).toMinutes().toFloat() / totalMin * h).coerceIn(0f, h.toFloat())

        // Background spans: a faint wash over the block area plus a hatched strip per kind in the gutter,
        // so overlapping spans (offline + sleep) stay distinguishable. Each is labelled where it starts.
        val spanLabel = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 9.5f * sp; typeface = mono; isFakeBoldText = true }
        for (s in spans(state, from, to, spanKinds)) {
            val color = spanColor(s.kind)
            val top = y(s.start); val bottom = y(s.end)
            val x0 = stripsStart + s.kind.ordinal * stripStep
            c.drawRect(x0, top, w.toFloat(), bottom, Paint().apply { this.color = withAlpha(color, 0x0E) })
            val hatch = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = withAlpha(color, 0xB0); strokeWidth = 1.2f * d }
            c.save()
            c.clipRect(x0, top, x0 + stripW, bottom)
            var k = top - 10 * d
            while (k < bottom) { c.drawLine(x0, k + 4 * d, x0 + stripW, k, hatch); k += 3.5f * d }
            c.restore()
            if (!s.start.isBefore(from)) {
                spanLabel.color = withAlpha(color, 0xDD)
                val text = s.kind.startWord
                c.drawText(text, w - 4 * d - spanLabel.measureText(text), top + 11 * sp, spanLabel)
            }
        }
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x2E3794FF; strokeWidth = 1 * d }
        val half = Paint(line).apply { color = 0x143794FF; pathEffect = DashPathEffect(floatArrayOf(3 * d, 3 * d), 0f) }
        val ny = if (nowInRange) y(now) else -1000f
        for (i in 0 until hours) {
            val yy = i * h / hours.toFloat()
            c.drawLine(0f, yy, w.toFloat(), yy, line)
            // The NOW label takes the gutter when it sits right on an hour mark.
            if (ny !in (yy - 6 * sp)..(yy + 16 * sp)) {
                c.drawText(hourLabel(from.plusHours(i).hour), 1 * d, yy + 12 * sp, label)
            }
            val yh = yy + h / hours / 2f
            c.drawLine(gutter, yh, w.toFloat(), yh, half)
        }

        // Overlapping blocks share the full column: longer blocks are drawn first and shorter ones are layered
        // on top, indented so the longer block's edge stays visible as a bracket. Blocks that overlap or touch
        // never share a colour, and every title is drawn last, in its block's colour, so none gets hidden.
        val entries = timeline(state, from, to).sortedWith(compareBy<TimelineEntry> { it.start }.thenByDescending { it.end })
        val layers = assignLanes(entries)
        val colors = assignColors(state, from)
        val title = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 14 * sp; typeface = mono }
        val sub = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11.5f * sp; typeface = mono }
        val base = Paint().apply { color = 0xFF080E16.toInt() }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        val bar = Paint(Paint.ANTI_ALIAS_FLAG)
        val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 1.5f * d; maskFilter = BlurMaskFilter(4 * d, BlurMaskFilter.Blur.NORMAL)
        }
        val minH = 20 * sp
        val lineH = 16 * sp
        val rects = entries.associate { e ->
            val left = gutter + layers.getValue(e.id).first * 9 * d
            val top = y(e.start)
            val bottom = maxOf(y(e.end), top + minH).coerceAtMost(h.toFloat())
            e.id to RectF(left, minOf(top, bottom - minH), w - 2 * d, bottom - 1 * d)
        }
        fun accentOf(e: TimelineEntry) = if (e.kind == EntryKind.NAMAZ) TEAL else colors[e.id] ?: BLUE

        for (e in entries) {
            val r = rects.getValue(e.id)
            val accent = accentOf(e)
            val active = !now.isBefore(e.start) && now.isBefore(e.end)
            val past = !e.end.isAfter(now)
            if (layers.getValue(e.id).first > 0) c.drawRect(r, base)
            fill.color = withAlpha(accent, if (active) 0x48 else if (past) 0x14 else 0x2E)
            c.drawRect(r, fill)
            bar.color = if (past) withAlpha(accent, 0x66) else accent
            c.drawRect(r.left, r.top, r.left + 3 * d, r.bottom, bar)
            if (active) {
                glow.color = accent
                c.drawRect(r, glow)
            }
        }

        // Titles: shortest blocks claim their own top first. Longer blocks then take the first free line inside
        // their own rect that isn't covered by a block drawn over them, so no title lands inside another block.
        // The time range goes on a second line when there's room, otherwise inline after the title.
        val titleH = 17 * sp
        val subH = 15 * sp
        val taken = mutableListOf<ClosedFloatingPointRange<Float>>()
        fun overlaps(a: ClosedFloatingPointRange<Float>, b: ClosedFloatingPointRange<Float>) = a.start < b.endInclusive && b.start < a.endInclusive
        for (e in entries.sortedBy { Duration.between(it.start, it.end) }) {
            val r = rects.getValue(e.id)
            val layer = layers.getValue(e.id).first
            val blocked = taken + entries.filter { o ->
                o !== e && layers.getValue(o.id).first > layer && overlaps(rects.getValue(o.id).let { it.top..it.bottom }, r.top..r.bottom)
            }.map { rects.getValue(it.id).let { rr -> rr.top..rr.bottom } }
            var top = r.top + 1 * d
            while (top + titleH <= r.bottom) {
                val hit = blocked.filter { overlaps(it, top..(top + titleH)) }.maxOfOrNull { it.endInclusive } ?: break
                top = hit + 1 * d
            }
            if (top + titleH > r.bottom) top = r.top + 1 * d

            val accent = accentOf(e)
            val past = !e.end.isAfter(now)
            val textColor = lighten(accent, 0.3f)
            title.color = if (past) withAlpha(textColor, 0x80) else textColor
            sub.color = withAlpha(textColor, 0xAA)
            val x = r.left + 8 * d
            val avail = r.right - x - 4 * d
            c.save()
            c.clipRect(r)
            val name = if (e.kind == EntryKind.NAMAZ) "${e.title} \u00B7 ${fmt(e.start)}" else e.title
            val shown = TextUtils.ellipsize(name, title, avail, TextUtils.TruncateAt.END).toString()
            c.drawText(shown, x, top + 13 * sp, title)
            taken += top..(top + titleH)
            if (e.kind == EntryKind.SCHEDULE) {
                val range = fmtRange(e.start, e.end)
                val subTop = top + titleH
                val inlineX = x + title.measureText(shown) + 8 * d
                if (subTop + subH <= r.bottom && blocked.none { overlaps(it, subTop..(subTop + subH)) }) {
                    c.drawText(TextUtils.ellipsize(range, sub, avail, TextUtils.TruncateAt.END).toString(), x, subTop + 11.5f * sp, sub)
                    taken += subTop..(subTop + subH)
                } else if (inlineX + sub.measureText(range) <= r.right - 4 * d) {
                    c.drawText(range, inlineX, top + 13 * sp, sub)
                }
            }
            c.restore()
        }
        if (entries.isEmpty()) {
            val empty = TextPaint(label).apply { textSize = 12 * sp }
            c.drawText("// nothing scheduled", gutter + 4 * d, h / 2f, empty)
        }

        // Dim the elapsed part of the window, then draw the "now" marker.
        val dimTo = if (nowInRange) ny else if (!to.isAfter(now)) h.toFloat() else 0f
        if (dimTo > 0f) c.drawRect(0f, 0f, w.toFloat(), dimTo, Paint().apply { color = 0x55000000 })
        if (nowInRange) {
            val nowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = RED; strokeWidth = 1.2f * d }
            val nowGlow = Paint(nowPaint).apply { strokeWidth = 3 * d; alpha = 110; maskFilter = BlurMaskFilter(3 * d, BlurMaskFilter.Blur.NORMAL) }
            c.drawLine(gutter - 2 * d, ny, w.toFloat(), ny, nowGlow)
            c.drawLine(gutter - 2 * d, ny, w.toFloat(), ny, nowPaint)
            val nowLabel = TextPaint(label).apply { color = 0xFFFF8080.toInt(); textSize = 10 * sp; isFakeBoldText = true }
            c.drawText("NOW", 1 * d, (ny + 4 * sp).coerceIn(11 * sp, h - 2 * d), nowLabel)
        }

        if (!scanlines) return
        val scan = Paint().apply { color = 0x09FFFFFF }
        var sy = 0f
        while (sy < h) { c.drawRect(0f, sy, w.toFloat(), sy + 1, scan); sy += 3 * d }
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
        for (e in entries.sortedWith(compareBy<TimelineEntry> { it.start }.thenByDescending { it.end })) {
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
