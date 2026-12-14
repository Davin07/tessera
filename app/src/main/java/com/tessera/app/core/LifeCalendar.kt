package com.tessera.app.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/**
 * The whole app is one idea: a life laid out as a grid of week-sized squares.
 *
 * A square is one calendar week of a real life. Weeks start on the day the
 * person chooses (Sunday or Monday — a setting, because the Sunday-marking
 * ritual from the reel only lands if the squares line up with real weeks).
 * The week containing the birth date is square one, even though it may be
 * partial. Rows hold 52 squares, like the printed "90-Year Human Life in
 * Weeks" chart this app came from. That deliberately simplifies: 52 weeks
 * is 364 days, so rows drift slowly against birthdays. It is a
 * visualization, not an actuarial prediction.
 *
 * The assumed lifespan is shown in the UI as an assumption ("if you live to
 * 90"), never as a fact about the user.
 */
object LifeCalendar {

    const val WEEKS_PER_ROW = 52
    const val DEFAULT_LIFESPAN_YEARS = 90
    val DEFAULT_WEEK_START: DayOfWeek = DayOfWeek.SUNDAY

    /** First day of the calendar week containing [date], given [weekStart]. */
    fun alignedWeekStart(date: LocalDate, weekStart: DayOfWeek): LocalDate =
        date.with(TemporalAdjusters.previousOrSame(weekStart))

    /** 0-based index of the calendar week containing [date]. Birth week is 0. */
    fun weekIndex0(dob: LocalDate, date: LocalDate, weekStart: DayOfWeek): Long {
        if (date.isBefore(dob)) return 0L
        return ChronoUnit.WEEKS.between(alignedWeekStart(dob, weekStart), alignedWeekStart(date, weekStart))
    }

    fun totalWeeks(lifespanYears: Int): Int = lifespanYears * WEEKS_PER_ROW

    fun weekStart(dob: LocalDate, index0: Long, weekStart: DayOfWeek): LocalDate =
        alignedWeekStart(dob, weekStart).plusWeeks(index0)

    /** Inclusive end of a week square. */
    fun weekEnd(dob: LocalDate, index0: Long, weekStart: DayOfWeek): LocalDate =
        weekStart(dob, index0, weekStart).plusDays(6)

    /**
     * The most recent week that has ended — the one there is to look back on.
     * Before any week has completed, that is the birth week itself.
     */
    fun lastCompletedIndex(status: LifeStatus): Long =
        if (status.completedWeeks > 0) status.completedWeeks - 1 else status.currentIndex0

    /**
     * Calendar age in completed years. Displayed alongside the row number;
     * they differ by a few weeks over a lifetime because rows are 364 days.
     */
    fun completedYears(dob: LocalDate, date: LocalDate): Int {
        if (date.isBefore(dob)) return 0
        var years = date.year - dob.year
        val birthdayThisYear = dob.withYear(date.year)
        if (date.isBefore(birthdayThisYear)) years--
        return years.coerceAtLeast(0)
    }

    fun status(
        dob: LocalDate,
        today: LocalDate,
        lifespanYears: Int,
        weekStart: DayOfWeek = DEFAULT_WEEK_START,
    ): LifeStatus {
        val total = totalWeeks(lifespanYears)
        val completed = weekIndex0(dob, today, weekStart) // weeks fully lived before this one
        val currentRaw = completed // 0-based index of the week we are inside
        val clamped = currentRaw.coerceIn(0L, (total - 1).toLong())
        val beyond = currentRaw >= total
        val row = (clamped / WEEKS_PER_ROW).toInt()
        val col = (clamped % WEEKS_PER_ROW).toInt()
        return LifeStatus(
            dob = dob,
            today = today,
            lifespanYears = lifespanYears,
            weekStartDay = weekStart,
            totalWeeks = total,
            completedWeeks = completed,
            currentIndex0 = clamped,
            currentWeekNumber = completed + 1, // 1-based count of the week we are in
            currentRow = row,
            currentCol = col,
            weeksLeftAfterThis = (total - (completed + 1)).coerceAtLeast(0L),
            isBeyondAssumption = beyond,
            percentLived = if (total == 0) 0.0 else completed.toDouble() / total,
        )
    }

    /**
     * Next Sunday reminder moment strictly after [after]. A reminder set for
     * Sunday evening goes off that same Sunday if it is still in the future.
     * Sunday evening works for either week-start choice: it is the end of a
     * Monday-start week, and the morning-after look-back for a Sunday-start
     * one.
     */
    fun nextSundayReminder(after: LocalDateTime, hour: Int = 19): LocalDateTime {
        val sunday = after.toLocalDate().with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
        val candidate = sunday.atTime(hour, 0)
        return if (candidate.isAfter(after)) candidate else candidate.plusWeeks(1)
    }
}

data class LifeStatus(
    val dob: LocalDate,
    val today: LocalDate,
    val lifespanYears: Int,
    val weekStartDay: DayOfWeek,
    val totalWeeks: Int,
    /** Whole weeks lived before the current one. */
    val completedWeeks: Long,
    /** 0-based square we are currently inside, clamped to the grid. */
    val currentIndex0: Long,
    /** 1-based number of the current square (not clamped). */
    val currentWeekNumber: Long,
    /** 0-based row ("age year") of the current square. */
    val currentRow: Int,
    /** 0-based column within the row, 0..51. */
    val currentCol: Int,
    /** Squares after this one, under the assumption. 0 once beyond it. */
    val weeksLeftAfterThis: Long,
    val isBeyondAssumption: Boolean,
    val percentLived: Double,
) {
    val ageYears: Int get() = currentRow
    val currentWeekOfYear: Int get() = currentCol + 1
}
