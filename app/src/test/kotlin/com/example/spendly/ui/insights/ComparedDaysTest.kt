package com.example.spendly.ui.insights

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class ComparedDaysTest {
    private fun day(text: String) = LocalDate.parse(text)

    @Test
    fun runningMonth_isComparedUpToTheSameDay() {
        assertEquals(day("2026-11-01") to day("2026-11-22"), comparedDays(YearMonth.of(2026, 12), day("2026-12-22")))
        // February is shorter than the day reached in March
        assertEquals(day("2026-02-01") to day("2026-02-28"), comparedDays(YearMonth.of(2026, 3), day("2026-03-30")))
    }

    @Test
    fun finishedMonth_isComparedWithAllOfTheOneBefore() {
        assertEquals(day("2026-10-01") to day("2026-10-31"), comparedDays(YearMonth.of(2026, 11), day("2026-12-22")))
        assertEquals(day("2026-10-01") to day("2026-10-31"), comparedDays(YearMonth.of(2026, 11), day("2026-11-30")))
    }
}
