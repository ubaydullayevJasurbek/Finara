package com.ubaydullayev.expensetracker.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class AnalyticsCalculatorTest {

    private val tz = TimeZone.getTimeZone("Asia/Tashkent")

    /** 2026-11-24 12:00 */
    private val now = at(2026, Calendar.NOVEMBER, 24)

    private fun at(year: Int, month: Int, day: Int, hour: Int = 12): Long =
        Calendar.getInstance(tz).apply { clear(); set(year, month, day, hour, 0) }.timeInMillis

    private var nextId = 1L

    private fun expense(category: String, amount: Double, time: Long, title: String = category) =
        Transaction(nextId++, title, category, amount, isIncome = false, timestamp = time)

    private fun income(amount: Double, time: Long) =
        Transaction(nextId++, "Salary", "Income", amount, isIncome = true, timestamp = time)

    @Test
    fun `sums only the selected month`() {
        val list = listOf(
            income(3000.0, at(2026, Calendar.NOVEMBER, 1, 0)),      // oy boshi kiradi
            expense("Groceries", 200.0, at(2026, Calendar.NOVEMBER, 10)),
            expense("Groceries", 999.0, at(2026, Calendar.OCTOBER, 31, 23)), // o'tgan oy
            expense("Travel", 500.0, at(2026, Calendar.DECEMBER, 1, 0)),     // kelasi oy
        )
        val a = AnalyticsCalculator.calculate(list, 0, now, tz)
        assertEquals(2026, a.year)
        assertEquals(Calendar.NOVEMBER, a.month)
        assertEquals(3000.0, a.income, 0.001)
        assertEquals(200.0, a.expense, 0.001)
        assertEquals(2800.0, a.net, 0.001)
        assertEquals(2, a.transactionCount)
        assertEquals(999.0, a.previousExpense, 0.001)
    }

    @Test
    fun `categories are sorted with shares and change vs last month`() {
        val list = listOf(
            expense("Groceries", 300.0, at(2026, Calendar.NOVEMBER, 3)),
            expense("Groceries", 100.0, at(2026, Calendar.NOVEMBER, 5)),
            expense("Transport", 100.0, at(2026, Calendar.NOVEMBER, 6)),
            expense("Groceries", 200.0, at(2026, Calendar.OCTOBER, 6)),
        )
        val cats = AnalyticsCalculator.calculate(list, 0, now, tz).categories
        assertEquals(listOf("Groceries", "Transport"), cats.map { it.category })
        assertEquals(400.0, cats[0].amount, 0.001)
        assertEquals(80, cats[0].sharePercent)
        assertEquals(2, cats[0].transactionCount)
        assertEquals(100, cats[0].changePercent)  // 200 -> 400
        assertNull(cats[1].changePercent)          // o'tgan oyda yo'q -> "New"
    }

    @Test
    fun `income is not a spending category`() {
        val list = listOf(income(1000.0, at(2026, Calendar.NOVEMBER, 2)))
        val a = AnalyticsCalculator.calculate(list, 0, now, tz)
        assertTrue(a.categories.isEmpty())
        assertTrue(a.topExpenses.isEmpty())
        assertEquals(100, a.savingsRatePercent)
    }

    @Test
    fun `top expenses are the five biggest`() {
        val list = (1..7).map { expense("Shopping", it * 10.0, at(2026, Calendar.NOVEMBER, it)) }
        val top = AnalyticsCalculator.calculate(list, 0, now, tz).topExpenses
        assertEquals(listOf(70.0, 60.0, 50.0, 40.0, 30.0), top.map { it.amount })
    }

    @Test
    fun `average per day uses days so far in current month and whole month in the past`() {
        val list = listOf(
            expense("Groceries", 240.0, at(2026, Calendar.NOVEMBER, 2)),
            expense("Groceries", 310.0, at(2026, Calendar.OCTOBER, 2)),
        )
        val nov = AnalyticsCalculator.calculate(list, 0, now, tz)
        assertEquals(24, nov.daysCounted)
        assertEquals(10.0, nov.averagePerDay, 0.001)

        val oct = AnalyticsCalculator.calculate(list, -1, now, tz)
        assertEquals(31, oct.daysCounted)
        assertEquals(10.0, oct.averagePerDay, 0.001)
    }

    @Test
    fun `expense change and biggest increase`() {
        val list = listOf(
            expense("Groceries", 150.0, at(2026, Calendar.NOVEMBER, 3)),
            expense("Travel", 300.0, at(2026, Calendar.NOVEMBER, 4)),
            expense("Groceries", 100.0, at(2026, Calendar.OCTOBER, 3)),
            expense("Housing", 200.0, at(2026, Calendar.OCTOBER, 4)),
        )
        val a = AnalyticsCalculator.calculate(list, 0, now, tz)
        assertEquals(50, a.expenseChangePercent)              // 300 -> 450
        assertEquals("Travel", a.biggestIncrease?.category)    // +300 (Groceries +50)
    }

    @Test
    fun `no change percent without previous data`() {
        val a = AnalyticsCalculator.calculate(
            listOf(expense("Groceries", 10.0, at(2026, Calendar.NOVEMBER, 3))), 0, now, tz
        )
        assertNull(a.expenseChangePercent)
        assertNull(a.incomeChangePercent)
        assertNull(a.savingsRatePercent)
    }

    @Test
    fun `trend shows last six months ending this month`() {
        val list = listOf(
            expense("Groceries", 50.0, at(2026, Calendar.JUNE, 10)),
            income(900.0, at(2026, Calendar.SEPTEMBER, 10)),
            expense("Groceries", 70.0, at(2026, Calendar.NOVEMBER, 10)),
            expense("Groceries", 999.0, at(2026, Calendar.MAY, 10)), // oynadan tashqarida
        )
        val a = AnalyticsCalculator.calculate(list, -2, now, tz)
        assertEquals(6, a.trend.size)
        assertEquals(Calendar.JUNE, a.trend.first().month)
        assertEquals(Calendar.NOVEMBER, a.trend.last().month)
        assertEquals(50.0, a.trend[0].expense, 0.001)
        assertEquals(900.0, a.trend[3].income, 0.001)
        assertEquals(3, a.selectedTrendIndex) // sentyabr
    }

    @Test
    fun `trend window follows an older selected month and crosses the year`() {
        val a = AnalyticsCalculator.calculate(emptyList(), -10, now, tz) // 2026-01
        assertEquals(Calendar.JANUARY, a.month)
        assertEquals(2026, a.year)
        assertEquals(Calendar.AUGUST, a.trend.first().month)
        assertEquals(2025, a.trend.first().year)
        assertEquals(5, a.selectedTrendIndex)
        assertTrue(a.isEmpty)
    }

    @Test
    fun `future offset is clamped to current month`() {
        assertEquals(Calendar.NOVEMBER, AnalyticsCalculator.calculate(emptyList(), 3, now, tz).month)
    }

    @Test
    fun `chart groups small categories into Other`() {
        val list = listOf(60.0, 50.0, 40.0, 30.0, 20.0, 10.0).mapIndexed { i, amount ->
            expense("C$i", amount, at(2026, Calendar.NOVEMBER, 2))
        }
        val cats = AnalyticsCalculator.calculate(list, 0, now, tz).categories
        val slices = AnalyticsCalculator.chartSlices(cats, maxSlices = 5)
        assertEquals(listOf("C0", "C1", "C2", "C3", AnalyticsCalculator.OTHER), slices.map { it.category })
        assertEquals(30.0, slices.last().amount, 0.001)
        assertEquals(1.0, slices.sumOf { it.share }, 0.0001)

        assertEquals(cats.take(3), AnalyticsCalculator.chartSlices(cats.take(3), maxSlices = 5))
    }
}
