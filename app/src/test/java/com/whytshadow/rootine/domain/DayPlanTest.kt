package com.whytshadow.rootine.domain

import com.whytshadow.rootine.data.AppState
import com.whytshadow.rootine.data.NamazSettings
import com.whytshadow.rootine.data.Prayer
import com.whytshadow.rootine.data.ScheduleItem
import com.whytshadow.rootine.data.WeeklyTask
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class DayPlanTest {
    private val thu = LocalDate.of(2026, 12, 31)
    private val noNamaz = AppState(namaz = NamazSettings(enabled = false))

    @Test
    fun blockCrossingMidnightAppearsInEarlyMorningWindow() {
        val s = noNamaz.copy(schedule = listOf(ScheduleItem("s", "Sleep", 23 * 60, 6 * 60)))
        val from = thu.at(1 * 60)
        val entries = timeline(s, from, from.plusHours(4))
        assertEquals(1, entries.size)
        assertEquals(thu.minusDays(1).at(23 * 60), entries[0].start)
        assertEquals(thu.at(6 * 60), entries[0].end)
    }

    @Test
    fun jumuahReplacesDhuhrOnlyOnFriday() {
        val s = AppState(namaz = NamazSettings(jumuah = 13 * 60 + 15))
        assertEquals(Prayer.JUMUAH to 13 * 60 + 15, prayersFor(s, thu.plusDays(1))[1])
        assertEquals(Prayer.DHUHR, prayersFor(s, thu)[1].first)
        assertTrue(prayersFor(noNamaz, thu).isEmpty())
    }

    @Test
    fun deferredOccurrenceMovesToTargetDay() {
        val wed = thu.minusDays(1)
        var s = noNamaz.copy(weekly = listOf(WeeklyTask("w", "Weekly", setOf(3))))
        val occ = tasksFor(s, wed).single()
        s = s.defer(occ, thu)
        assertTrue(tasksFor(s, wed).isEmpty())
        val moved = tasksFor(s, thu).single()
        assertEquals(wed, moved.movedFrom)
        // Re-deferring updates the same record rather than duplicating it.
        s = s.defer(moved, thu.plusDays(1))
        assertTrue(tasksFor(s, thu).isEmpty())
        assertEquals(1, s.deferrals.size)
    }

    @Test
    fun twelveHourFormatting() {
        assertEquals("12:00 AM", fmt(0))
        assertEquals("12:05 PM", fmt(12 * 60 + 5))
        assertEquals("2:30–4:15 PM", fmtRange(14 * 60 + 30, 16 * 60 + 15))
        assertEquals("11:30 PM–6:00 AM", fmtRange(23 * 60 + 30, 6 * 60))
    }

    @Test
    fun namazEventFiresLeadMinutesBeforeJamat() {
        val s = AppState(namaz = NamazSettings(leadMinutes = 15))
        val zone = ZoneOffset.UTC
        val start = thu.at(16 * 60).toInstant(zone).toEpochMilli()
        val evs = events(s, start, start + 3_600_000, zone).filter { it.kind == EventKind.NAMAZ }
        assertEquals(listOf(thu.at(16 * 60 + 15).toInstant(zone).toEpochMilli()), evs.map { it.at })
    }
}
