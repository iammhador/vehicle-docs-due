package io.github.iammhador.vehicledocsdue.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** Anything with a due date: a paper or a service job. [key] stays the same until the date changes. */
data class Remindable(val key: String, val due: LocalDate)

data class DueReminder(val item: Remindable, val slot: LocalDate)

/**
 * Pure date logic, with no Android code, so every edge case can be tested.
 * A "slot" is a day on which an item should be announced.
 */
object ReminderPlanner {
    val DEFAULT_OFFSETS = listOf(30, 14, 7, 3, 1, 0)
    private const val WEEK = 7L

    /** The latest slot on or before [today], or null if the first one is still ahead. */
    fun currentSlot(due: LocalDate, offsets: List<Int>, today: LocalDate): LocalDate? {
        if (today > due) {
            val weeks = (today.toEpochDay() - due.toEpochDay()) / WEEK
            if (weeks > 0) return due.plusDays(weeks * WEEK)
        }
        return offsets.map { due.minusDays(it.toLong()) }.filter { it <= today }.maxOrNull()
    }

    fun nextSlot(due: LocalDate, offsets: List<Int>, after: LocalDate): LocalDate {
        offsets.map { due.minusDays(it.toLong()) }.filter { it > after }.minOrNull()?.let { return it }
        if (after < due) return due.plusDays(WEEK)
        val weeks = (after.toEpochDay() - due.toEpochDay()) / WEEK + 1
        return due.plusDays(weeks * WEEK)
    }

    /**
     * What to announce now. [lastShown] holds the slot last announced per key, so a missed slot is
     * caught up exactly once and nothing repeats.
     */
    fun dueNow(items: List<Remindable>, offsets: List<Int>, lastShown: Map<String, LocalDate>,
               now: ZonedDateTime, time: LocalTime): List<DueReminder> {
        val day = countedDay(now, time)
        return items.mapNotNull { i ->
            val slot = currentSlot(i.due, offsets, day) ?: return@mapNotNull null
            // A slot from the future was noted while the phone's clock was wrong. It must not silence real ones.
            val shown = lastShown[i.key]?.takeIf { it <= now.toLocalDate() }
            if (shown != null && shown >= slot) null else DueReminder(i, slot)
        }.sortedBy { it.item.due }
    }

    /** Before today's chosen time, only slots up to yesterday count. */
    fun countedDay(now: ZonedDateTime, time: LocalTime): LocalDate = if (now.toLocalTime() >= time) now.toLocalDate() else now.toLocalDate().minusDays(1)

    private const val HOUR = 3_600_000L
    private const val DAY = 24 * HOUR
    /**
     * True when the phone was on for more than a day after a planned reminder, and the app was not allowed to run.
     * [booted]: when the phone was last switched on. A phone that was simply off is not to blame.
     * Many people switch the phone off every night. Then it counts that the app was not started with the phone:
     * [checked], the last check, is from before the start, although the phone has been on for a while.
     * [restarted]: the check that Android starts together with the phone. Android 15 also sends it after a force stop, and that one does count.
     */
    fun cameLate(planned: Long, booted: Long, now: Long, checked: Long, restarted: Boolean) = planned > 0 && !(restarted && checked < booted) &&
        (now - maxOf(planned, booted) > DAY || now - planned > DAY && checked < booted && now - booted > HOUR)

    /** The one alarm to set. A slot that was already announced, before the time of day was changed, is left out. */
    fun nextFire(items: List<Remindable>, offsets: List<Int>, now: ZonedDateTime, time: LocalTime, lastShown: Map<String, LocalDate> = emptyMap()): Instant? {
        val zone: ZoneId = now.zone
        val from = countedDay(now, time)
        return items.minOfOrNull { nextSlot(it.due, offsets, maxOf(from, lastShown[it.key]?.takeIf { d -> d <= now.toLocalDate() } ?: from)) }?.let {
            val at = ZonedDateTime.of(it, time, zone)
            // When summer time ends, one hour comes twice. In the second one, the first is already over.
            (if (at.isAfter(now)) at else at.withLaterOffsetAtOverlap()).toInstant()
        }
    }
}
