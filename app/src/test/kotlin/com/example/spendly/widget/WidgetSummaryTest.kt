package com.example.spendly.widget

import com.example.spendly.data.model.Category
import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetSummaryTest {

    private val style = WidgetStyle(light = false, transparency = 0, colour = WidgetColour.DATA, hideAmounts = false, symbol = "₹")
    private val hidden = WidgetStyle(light = false, transparency = 0, colour = WidgetColour.DATA, hideAmounts = true, symbol = "₹")

    private fun data(
        homeTotal: Double = 4200.0,
        abroad: List<Pair<String, Double>> = emptyList(),
        abroadConverted: Double = 0.0,
        split: List<Pair<Category, Double>> = listOf(Category.FOOD to 1344.0, Category.GROCERIES to 1000.0),
        week: List<Double> = listOf(0.0, 1200.0, 0.0, 300.0, 0.0, 0.0, 450.0),
        lastWeekTotal: Double = 1950.0,
        monthCount: Int = 9,
        dailyAverage: Double = 600.0,
        reviewCount: Int = 0
    ) = WidgetData(
        monthName = "December",
        monthTotal = homeTotal + abroadConverted,
        homeTotal = homeTotal,
        homeCount = monthCount,
        homeDaily = homeTotal / 7,
        abroad = abroad,
        abroadConverted = abroadConverted,
        monthCount = monthCount,
        dailyAverage = dailyAverage,
        split = split,
        week = week,
        weekLabels = listOf("W", "T", "F", "S", "S", "M", "T"),
        weekDays = listOf("Wednesday", "Thursday", "Friday", "Saturday", "Sunday", "yesterday", "today"),
        recent = emptyList(),
        reviewCount = reviewCount,
        lastWeekTotal = lastWeekTotal,
        todayList = emptyList(),
        payees = emptyList()
    )

    @Test
    fun overview_readsTheTotalAndTheLeadingCategory() {
        assertEquals("Spendly, December. ₹4,200 spent. Food & Dining leads at 32%.", overviewSummary(data(), style))
    }

    @Test
    fun overview_namesOtherCurrenciesWithWhatTheyComeTo() {
        val abroad = data(abroad = listOf("AED" to 150.0), abroadConverted = 3844.0)
        assertEquals(
            "Spendly, December. ₹4,200 spent plus AED 150, about ₹3,844. Food & Dining leads at 17%.",
            overviewSummary(abroad, style)
        )
    }

    @Test
    fun overview_leavesAmountsOutWhenTheyAreHidden() {
        assertEquals("Spendly, December. Food & Dining leads at 32%.", overviewSummary(data(), hidden))
    }

    @Test
    fun overview_saysWhenThereIsNothingYet() {
        assertEquals("Spendly, December. No expenses yet.", overviewSummary(data(homeTotal = 0.0, split = emptyList()), style))
    }

    @Test
    fun week_comparesWithLastWeekAndNamesTheBiggestDay() {
        assertEquals(
            "This week, ₹1,950, the same as last week. Most on Thursday, ₹1,200. Today ₹450.",
            weekSummary(data(), style)
        )
        assertEquals(
            "This week, 50% more than last week. Most on Thursday.",
            weekSummary(data(lastWeekTotal = 1300.0), hidden)
        )
    }

    @Test
    fun week_doesNotRepeatTodayWhenItWasTheBiggestDay() {
        assertEquals(
            "This week, ₹450. Most today, ₹450.",
            weekSummary(data(week = listOf(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 450.0), lastWeekTotal = 0.0), style)
        )
    }

    @Test
    fun today_readsTheSpendAgainstTheDailyAverage() {
        assertEquals("Today, ₹450 spent. ₹150 left of your ₹600 daily average.", todaySummary(data(), style))
        assertEquals("Today, ₹450 spent. ₹150 over your ₹300 daily average.", todaySummary(data(dailyAverage = 300.0), style))
        assertEquals("Today. Within your daily average.", todaySummary(data(), hidden))
    }

    @Test
    fun recent_countsWhatIsWaitingForReview() {
        assertEquals("Recent expenses, 2 to review", recentSummary(data(reviewCount = 2)))
        assertEquals("Recent expenses", recentSummary(data()))
    }

    @Test
    fun bigAmount_splitsOnThePhonesOwnDecimalMark() {
        val before = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale.US)
            assertEquals("₹1,234" to ".50", style.bigAmount(1234.5))
            java.util.Locale.setDefault(java.util.Locale.GERMANY)
            assertEquals("₹1.234" to ",50", style.bigAmount(1234.5))
        } finally {
            java.util.Locale.setDefault(before)
        }
    }

    @Test
    fun everyStyle_keepsAWashAtFullTransparency() {
        listOf(WidgetColour.TINTED, WidgetColour.DATA, WidgetColour.FIGURES).forEach { colour ->
            val clear = WidgetStyle(light = false, transparency = 100, colour = colour, hideAmounts = false, symbol = "₹")
            assertEquals(colour, 0.45f, clear.tileFill(clear.money).alpha, 0.001f)
        }
    }
}
