package com.ubaydullayev.expensetracker.domain.search

import com.ubaydullayev.expensetracker.domain.model.Transaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class TransactionSearchTest {

    private val now = at(2026, Calendar.DECEMBER, 6)

    private fun at(year: Int, month: Int, day: Int, hour: Int = 12): Long =
        Calendar.getInstance().apply { clear(); set(year, month, day, hour, 0) }.timeInMillis

    private fun tx(
        id: Long, title: String, amount: Double, category: String = "Groceries",
        income: Boolean = false, time: Long = now, note: String = "",
    ) = Transaction(id, title, category, amount, income, time, note = note)

    private val data = listOf(
        tx(1, "Korzinka", 125_000.0, time = at(2026, Calendar.DECEMBER, 5)),
        tx(2, "korzinka ", 80_000.0, time = at(2026, Calendar.NOVEMBER, 20)),
        tx(3, "Salary", 6_000_000.0, "Income", income = true, time = at(2026, Calendar.DECEMBER, 1)),
        tx(4, "Yandex Go", 25_000.0, "Transport", time = at(2026, Calendar.DECEMBER, 4), note = "airport"),
        tx(5, "Netflix", 140_000.0, "Entertainment", time = at(2025, Calendar.DECEMBER, 10)),
    )

    @Test
    fun `query matches title case-insensitively, newest first`() {
        val result = TransactionSearch.filter(data, "KORZ", SearchFilters(), now)
        assertEquals(listOf(1L, 2L), result.map { it.id })
    }

    @Test
    fun `query matches note, translated category and amount digits`() {
        assertEquals(listOf(4L), TransactionSearch.filter(data, "airport", SearchFilters(), now).map { it.id })
        val uz = TransactionSearch.filter(data, "oziq", SearchFilters(), now, labelOf = { if (it == "Groceries") "Oziq-ovqat" else it })
        assertEquals(listOf(1L, 2L), uz.map { it.id })
        val byAmount = TransactionSearch.filter(data, "125", SearchFilters(), now, amountText = { "%,.0f".format(it.amount) })
        assertEquals(listOf(1L), byAmount.map { it.id })
    }

    @Test
    fun `every word must match`() {
        assertEquals(listOf(4L), TransactionSearch.filter(data, "yandex 25", SearchFilters(), now).map { it.id })
        assertTrue(TransactionSearch.filter(data, "yandex netflix", SearchFilters(), now).isEmpty())
    }

    @Test
    fun `filters by type, period, amount and category`() {
        assertEquals(listOf(3L), TransactionSearch.filter(data, "", SearchFilters(type = SearchType.INCOME), now).map { it.id })
        assertEquals(
            listOf(1L, 4L, 3L),
            TransactionSearch.filter(data, "", SearchFilters(period = SearchPeriod.THIS_MONTH), now).map { it.id }
        )
        assertEquals(listOf(2L), TransactionSearch.filter(data, "", SearchFilters(period = SearchPeriod.LAST_MONTH), now).map { it.id })
        assertEquals(
            listOf(1L, 5L),
            TransactionSearch.filter(data, "", SearchFilters(minAmount = 100_000.0, maxAmount = 200_000.0), now).map { it.id }
        )
        assertEquals(listOf(4L), TransactionSearch.filter(data, "", SearchFilters(category = "transport"), now).map { it.id })
    }

    @Test
    fun `this year excludes last year`() {
        val ids = TransactionSearch.filter(data, "", SearchFilters(period = SearchPeriod.THIS_YEAR), now).map { it.id }
        assertTrue(5L !in ids)
        assertEquals(4, ids.size)
    }

    @Test
    fun `top merchants merge spelling variants and skip income`() {
        val top = TransactionSearch.topMerchants(data)
        assertEquals("Korzinka", top.first().name)
        assertEquals(2, top.first().count)
        assertEquals(205_000.0, top.first().total, 0.01)
        assertTrue(top.none { it.name == "Salary" })
    }

    @Test
    fun `popular categories by count`() {
        assertEquals("Groceries", TransactionSearch.popularCategories(data).first())
    }

    @Test
    fun `all time has no range and filters are inactive by default`() {
        assertNull(TransactionSearch.periodRange(SearchPeriod.ALL_TIME, now))
        assertTrue(!SearchFilters().isActive)
    }
}
