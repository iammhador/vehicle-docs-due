package io.github.iammhador.vehicledocsdue

import io.github.iammhador.vehicledocsdue.domain.*
import org.junit.Assert.*
import org.junit.Test
import java.time.*

class ReminderPlannerTest {
    private val offsets = ReminderPlanner.DEFAULT_OFFSETS
    private val nine = LocalTime.of(9, 0)
    private val dhaka = ZoneId.of("Asia/Dhaka")
    private fun d(s: String) = LocalDate.parse(s)
    private fun at(s: String, z: ZoneId = dhaka) = LocalDateTime.parse(s).atZone(z)
    private val paper = Remindable("p1", d("2027-03-12"))

    /** Runs a day-by-day simulation and returns the days on which something was announced. */
    private fun simulate(items: List<Remindable>, from: LocalDate, to: LocalDate, off: (LocalDate) -> Boolean = { false }): List<LocalDate> {
        val shown = mutableMapOf<String, LocalDate>(); val days = mutableListOf<LocalDate>()
        var day = from
        while (day <= to) {
            if (!off(day)) {
                val due = ReminderPlanner.dueNow(items, offsets, shown, day.atTime(9, 0).atZone(dhaka), nine)
                if (due.isNotEmpty()) { days += day; due.forEach { shown[it.item.key] = it.slot } }
            }
            day = day.plusDays(1)
        }
        return days
    }

    @Test fun announcesEachOffsetThenWeekly() {
        assertEquals(
            listOf("2027-02-10", "2027-02-26", "2027-03-05", "2027-03-09", "2027-03-11", "2027-03-12", "2027-03-19", "2027-03-26").map(::d),
            simulate(listOf(paper), d("2027-01-01"), d("2027-03-30")),
        )
    }

    @Test fun phoneOffForDaysIsCaughtUpOnce() {
        val days = simulate(listOf(paper), d("2027-01-01"), d("2027-03-10")) { it in d("2027-02-20")..d("2027-03-07") }
        assertEquals(listOf("2027-02-10", "2027-03-08", "2027-03-09").map(::d), days)
    }

    @Test fun beforeTheChosenTimeNothingFiresForToday() {
        assertTrue(ReminderPlanner.dueNow(listOf(paper), offsets, emptyMap(), at("2027-02-10T08:59"), nine).isEmpty())
        assertEquals(1, ReminderPlanner.dueNow(listOf(paper), offsets, emptyMap(), at("2027-02-10T09:00"), nine).size)
    }

    @Test fun alarmIsForTheNextSlot() {
        assertEquals(at("2027-02-10T09:00").toInstant(), ReminderPlanner.nextFire(listOf(paper), offsets, at("2026-12-29T23:00"), nine))
        assertEquals(at("2027-02-10T09:00").toInstant(), ReminderPlanner.nextFire(listOf(paper), offsets, at("2027-02-10T08:00"), nine))
        assertEquals(at("2027-02-26T09:00").toInstant(), ReminderPlanner.nextFire(listOf(paper), offsets, at("2027-02-10T09:00"), nine))
        assertEquals(at("2027-03-19T09:00").toInstant(), ReminderPlanner.nextFire(listOf(paper), offsets, at("2027-03-12T10:00"), nine))
        assertEquals(at("2027-04-02T09:00").toInstant(), ReminderPlanner.nextFire(listOf(paper), offsets, at("2027-03-26T10:00"), nine))
        assertNull(ReminderPlanner.nextFire(emptyList(), offsets, at("2027-03-26T10:00"), nine))
    }

    @Test fun alarmIsAlwaysAhead() {
        var now = at("2026-12-01T00:30")
        repeat(4000) {
            assertTrue(ReminderPlanner.nextFire(listOf(paper), offsets, now, nine)!! > now.toInstant())
            now = now.plusHours(1)
        }
    }

    @Test fun alarmIsAheadInTheHourThatComesTwice() {
        // New York, 1 November 2026: 1:00 to 2:00 comes twice.
        val ny = ZoneId.of("America/New_York"); val time = LocalTime.of(1, 30); val item = Remindable("p1", d("2026-11-01"))
        var now = at("2026-10-31T20:00", ny)
        repeat(60) { assertTrue("$now", ReminderPlanner.nextFire(listOf(item), offsets, now, time)!! > now.toInstant()); now = now.plusMinutes(10) }
    }

    @Test fun timeZoneChangeKeepsThePrintedDay() {
        val ny = ZoneId.of("America/New_York")
        assertEquals(at("2027-02-10T09:00", ny).toInstant(), ReminderPlanner.nextFire(listOf(paper), offsets, at("2027-01-01T12:00", ny), nine))
    }

    @Test fun wrongClockDoesNotSilenceReminders() {
        // The phone showed a future date for a while, then the clock was corrected.
        val shown = mapOf("p1" to d("2027-03-05"))
        val due = ReminderPlanner.dueNow(listOf(paper), offsets, shown, at("2027-02-27T10:00"), nine)
        assertEquals(d("2027-02-26"), due.single().slot)
        assertTrue(ReminderPlanner.dueNow(listOf(paper), offsets, mapOf("p1" to due.single().slot), at("2027-02-27T10:05"), nine).isEmpty())
    }

    @Test fun skippedHourOnClockChangeStillFires() {
        val ny = ZoneId.of("America/New_York")
        val i = Remindable("x", d("2027-03-14"))
        val fire = ReminderPlanner.nextFire(listOf(i), listOf(0), at("2027-03-01T00:00", ny), LocalTime.of(2, 30))!!
        assertEquals(d("2027-03-14"), fire.atZone(ny).toLocalDate())
    }

    @Test fun leapDayAndMonthEnd() {
        assertEquals(d("2029-02-28"), CountryRules.due(d("2028-02-29"), 12, false))
        assertEquals(d("2027-02-28"), CountryRules.due(d("2027-01-31"), 1, false))
        assertEquals(d("2028-02-29"), CountryRules.due(d("2027-02-10"), 12, true))
        assertEquals(PaperStatus.SOON, statusOf(d("2028-02-29"), d("2028-02-29")))
        assertEquals(PaperStatus.EXPIRED, statusOf(d("2028-02-29"), d("2028-03-01")))
    }

    @Test fun manyPapersOnOneDayComeTogether() {
        val many = (1..25).map { Remindable("p$it", d("2027-03-12")) }
        assertEquals(25, ReminderPlanner.dueNow(many, offsets, emptyMap(), at("2027-03-12T09:01"), nine).size)
    }

    @Test fun noOffsetsStillRemindsAfterExpiry() {
        assertEquals(d("2027-03-19"), ReminderPlanner.nextSlot(paper.due, emptyList(), d("2027-01-01")))
        assertNull(ReminderPlanner.currentSlot(paper.due, emptyList(), d("2027-03-13")))
    }

    @Test fun optionalPaperNeverTurnsTheSceneRed() {
        val t = d("2027-01-01")
        assertEquals(PaperStatus.SOON, worstStatus(listOf(DatedPaper(d("2026-01-01"), true)), t))
        assertEquals(PaperStatus.EXPIRED, worstStatus(listOf(DatedPaper(d("2026-01-01"), false), DatedPaper(d("2028-01-01"), false)), t))
        assertEquals(PaperStatus.NONE, worstStatus(emptyList(), t))
    }

    @Test fun aPhoneThatStopsTheAppIsNoticed() {
        val h = 3_600_000L; val now = 1_000_000 * h
        fun late(planned: Long, booted: Long, checked: Long = booted + 1, restarted: Boolean = false) = ReminderPlanner.cameLate(planned, booted, now, checked, restarted)
        assertTrue("three weeks without a check", late(now - 500 * h, now - 900 * h))
        assertFalse("an hour late is normal", late(now - h, now - 900 * h))
        assertFalse("the phone was off and has just started", late(now - 500 * h, now - h / 2, now - 600 * h))
        assertFalse("the check right after the start", late(now - 500 * h, now - 48 * h, now - 600 * h, restarted = true))
        assertTrue("a force stop, which Android 15 also calls a restart", late(now - 500 * h, now - 900 * h, restarted = true))
        assertTrue("on for two days, and still no check", late(now - 500 * h, now - 48 * h))
        assertTrue("off every night, and the app is not started with the phone", late(now - 240 * h, now - 3 * h, now - 300 * h))
        assertFalse("off every night, and the app ran after the start", late(now - 240 * h, now - 3 * h))
        assertFalse("nothing planned", late(0, now - 900 * h)); assertFalse(late(now + h, now - 900 * h))
    }

    @Test fun anAnnouncedStepIsNotPromisedAgain() {
        val i = Remindable("x", LocalDate.of(2027, 3, 12)); val noon = at("2027-03-05T12:00"); val evening = LocalTime.of(18, 0)
        assertEquals(at("2027-03-05T18:00").toInstant(), ReminderPlanner.nextFire(listOf(i), offsets, noon, evening))
        assertEquals(at("2027-03-09T18:00").toInstant(), ReminderPlanner.nextFire(listOf(i), listOf(7, 3), noon, evening, mapOf("x" to LocalDate.of(2027, 3, 5))))
    }
}
