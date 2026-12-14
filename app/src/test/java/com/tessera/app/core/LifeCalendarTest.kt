package com.tessera.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime

class LifeCalendarTest {

    private val dob = LocalDate.of(2000, 1, 3) // a Monday

    private fun statusOn(date: LocalDate, weekStart: DayOfWeek = DayOfWeek.MONDAY, lifespan: Int = 90) =
        LifeCalendar.status(dob, date, lifespan, weekStart)

    @Test
    fun `birth day is week one square one`() {
        val s = statusOn(dob)
        assertEquals(4680, s.totalWeeks)
        assertEquals(0L, s.completedWeeks)
        assertEquals(1L, s.currentWeekNumber)
        assertEquals(0L, s.currentIndex0)
        assertEquals(0, s.currentRow)
        assertEquals(0, s.currentCol)
        assertEquals(4679L, s.weeksLeftAfterThis)
        assertFalse(s.isBeyondAssumption)
    }

    @Test
    fun `six days in is still the first square on a monday start`() {
        val s = statusOn(dob.plusDays(6))
        assertEquals(0L, s.completedWeeks)
        assertEquals(1L, s.currentWeekNumber)
    }

    @Test
    fun `seven days in starts the second square on a monday start`() {
        val s = statusOn(dob.plusDays(7))
        assertEquals(1L, s.completedWeeks)
        assertEquals(2L, s.currentWeekNumber)
        assertEquals(1, s.currentCol)
        assertEquals(4678L, s.weeksLeftAfterThis)
    }

    @Test
    fun `fifty two weeks wraps to row two`() {
        val s = statusOn(dob.plusWeeks(52))
        assertEquals(1, s.currentRow)
        assertEquals(0, s.currentCol)
        assertEquals(53L, s.currentWeekNumber)
    }

    @Test
    fun `total weeks scales with assumed lifespan`() {
        assertEquals(4160, LifeCalendar.totalWeeks(80))
        assertEquals(4680, LifeCalendar.totalWeeks(90))
        assertEquals(5200, LifeCalendar.totalWeeks(100))
    }

    @Test
    fun `week dates are calendar weeks from the aligned birth week`() {
        assertEquals(dob, LifeCalendar.alignedWeekStart(dob, DayOfWeek.MONDAY))
        assertEquals(dob, LifeCalendar.weekStart(dob, 0, DayOfWeek.MONDAY))
        assertEquals(dob.plusDays(6), LifeCalendar.weekEnd(dob, 0, DayOfWeek.MONDAY))
        assertEquals(dob.plusWeeks(10), LifeCalendar.weekStart(dob, 10, DayOfWeek.MONDAY))
    }

    @Test
    fun `sunday start aligns weeks to sundays`() {
        val wednesdayDob = LocalDate.of(2000, 1, 5) // Wednesday
        // Birth week starts the Sunday before, 2 Jan 2000.
        assertEquals(LocalDate.of(2000, 1, 2), LifeCalendar.alignedWeekStart(wednesdayDob, DayOfWeek.SUNDAY))
        assertEquals(LocalDate.of(2000, 1, 2), LifeCalendar.weekStart(wednesdayDob, 0, DayOfWeek.SUNDAY))
        assertEquals(LocalDate.of(2000, 1, 8), LifeCalendar.weekEnd(wednesdayDob, 0, DayOfWeek.SUNDAY))

        val onSaturday = LifeCalendar.status(wednesdayDob, LocalDate.of(2000, 1, 8), 90, DayOfWeek.SUNDAY)
        assertEquals(0L, onSaturday.completedWeeks)
        val onSunday = LifeCalendar.status(wednesdayDob, LocalDate.of(2000, 1, 9), 90, DayOfWeek.SUNDAY)
        assertEquals(1L, onSunday.completedWeeks)
        assertEquals(1, onSunday.currentCol)
    }

    @Test
    fun `monday start aligns weeks to mondays`() {
        val wednesdayDob = LocalDate.of(2000, 1, 5) // Wednesday, birth week starts Mon 3 Jan
        assertEquals(LocalDate.of(2000, 1, 3), LifeCalendar.alignedWeekStart(wednesdayDob, DayOfWeek.MONDAY))

        val onSunday = LifeCalendar.status(wednesdayDob, LocalDate.of(2000, 1, 9), 90, DayOfWeek.MONDAY)
        assertEquals(0L, onSunday.completedWeeks)
        val onMonday = LifeCalendar.status(wednesdayDob, LocalDate.of(2000, 1, 10), 90, DayOfWeek.MONDAY)
        assertEquals(1L, onMonday.completedWeeks)
    }

    @Test
    fun `sunday and monday starts disagree midweek`() {
        val wednesdayDob = LocalDate.of(2000, 1, 5)
        val sundayStart = LifeCalendar.status(wednesdayDob, LocalDate.of(2000, 1, 9), 90, DayOfWeek.SUNDAY)
        val mondayStart = LifeCalendar.status(wednesdayDob, LocalDate.of(2000, 1, 9), 90, DayOfWeek.MONDAY)
        assertEquals(1L, sundayStart.completedWeeks)
        assertEquals(0L, mondayStart.completedWeeks)
    }

    @Test
    fun `default week start is sunday`() {
        val s = LifeCalendar.status(dob, dob, 90)
        assertEquals(DayOfWeek.SUNDAY, s.weekStartDay)
    }

    @Test
    fun `last completed index is the week just ended`() {
        assertEquals(0L, LifeCalendar.lastCompletedIndex(statusOn(dob)))
        assertEquals(0L, LifeCalendar.lastCompletedIndex(statusOn(dob.plusDays(7))))
        assertEquals(1L, LifeCalendar.lastCompletedIndex(statusOn(dob.plusDays(14))))
    }

    @Test
    fun `date before birth clamps to the first square`() {
        val s = statusOn(dob.minusYears(1))
        assertEquals(0L, s.completedWeeks)
        assertEquals(1L, s.currentWeekNumber)
        assertEquals(0, s.currentCol)
    }

    @Test
    fun `beyond the assumed lifespan clamps to the last square`() {
        val old = LocalDate.of(1900, 1, 1)
        val s = LifeCalendar.status(old, LocalDate.of(2026, 12, 11), 90, DayOfWeek.MONDAY)
        assertTrue(s.isBeyondAssumption)
        assertEquals(4679L, s.currentIndex0)
        assertEquals(89, s.currentRow)
        assertEquals(51, s.currentCol)
        assertEquals(0L, s.weeksLeftAfterThis)
        assertTrue(s.percentLived > 1.0)
    }

    @Test
    fun `percent lived is completed over total`() {
        val halfway = dob.plusWeeks(2340)
        val s = statusOn(halfway)
        assertEquals(0.5, s.percentLived, 1e-9)
    }

    @Test
    fun `completed years uses real birthdays not grid rows`() {
        assertEquals(25, LifeCalendar.completedYears(dob, LocalDate.of(2026, 1, 2)))
        assertEquals(26, LifeCalendar.completedYears(dob, LocalDate.of(2026, 1, 3)))
    }

    @Test
    fun `next sunday reminder from a friday is that sunday evening`() {
        val friday = LocalDateTime.of(2026, 12, 11, 10, 0) // Friday
        assertEquals(
            LocalDateTime.of(2026, 12, 13, 19, 0),
            LifeCalendar.nextSundayReminder(friday)
        )
    }

    @Test
    fun `next sunday reminder on sunday before the hour is same day`() {
        val sundayMorning = LocalDateTime.of(2026, 12, 13, 9, 0)
        assertEquals(
            LocalDateTime.of(2026, 12, 13, 19, 0),
            LifeCalendar.nextSundayReminder(sundayMorning)
        )
    }

    @Test
    fun `next sunday reminder after the hour rolls to next week`() {
        val sundayNight = LocalDateTime.of(2026, 12, 13, 19, 0)
        assertEquals(
            LocalDateTime.of(2026, 12, 20, 19, 0),
            LifeCalendar.nextSundayReminder(sundayNight)
        )
    }
}
