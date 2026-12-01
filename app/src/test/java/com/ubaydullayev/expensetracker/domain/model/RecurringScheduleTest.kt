package com.ubaydullayev.expensetracker.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class RecurringScheduleTest {

    private val tz = TimeZone.getTimeZone("Asia/Tashkent")

    private fun day(year: Int, month: Int, d: Int, hour: Int = 0): Long =
        Calendar.getInstance(tz).apply { clear(); set(year, month, d, hour, 0) }.timeInMillis

    private fun bill(
        due: Long,
        frequency: RecurringFrequency = RecurringFrequency.MONTHLY,
        anchor: Int = RecurringSchedule.dayOfMonth(due, tz),
        amount: Double = 10.0,
        paused: Boolean = false,
        title: String = "Netflix",
    ) = RecurringBill(1, title, "Software", amount, frequency, due, anchor, paused)

    @Test
    fun `weekly adds seven days`() {
        assertEquals(day(2026, Calendar.DECEMBER, 3),
            RecurringSchedule.advance(day(2026, Calendar.NOVEMBER, 26, 15), RecurringFrequency.WEEKLY, 26, tz))
    }

    @Test
    fun `monthly keeps the day and clamps short months`() {
        val jan31 = day(2027, Calendar.JANUARY, 31)
        val feb = RecurringSchedule.advance(jan31, RecurringFrequency.MONTHLY, 31, tz)
        assertEquals(day(2027, Calendar.FEBRUARY, 28), feb)
        // fevraldan keyin yana 31-kunga qaytadi (28 ga "yopishib" qolmaydi)
        assertEquals(day(2027, Calendar.MARCH, 31), RecurringSchedule.advance(feb, RecurringFrequency.MONTHLY, 31, tz))
        assertEquals(day(2027, Calendar.APRIL, 30),
            RecurringSchedule.advance(day(2027, Calendar.MARCH, 31), RecurringFrequency.MONTHLY, 31, tz))
    }

    @Test
    fun `monthly crosses the year`() {
        assertEquals(day(2027, Calendar.JANUARY, 15),
            RecurringSchedule.advance(day(2026, Calendar.DECEMBER, 15), RecurringFrequency.MONTHLY, 15, tz))
    }

    @Test
    fun `yearly handles leap day`() {
        val leap = day(2028, Calendar.FEBRUARY, 29)
        val next = RecurringSchedule.advance(leap, RecurringFrequency.YEARLY, 29, tz)
        assertEquals(day(2029, Calendar.FEBRUARY, 28), next)
        assertEquals(day(2032, Calendar.FEBRUARY, 29),
            RecurringSchedule.advance(day(2031, Calendar.FEBRUARY, 28), RecurringFrequency.YEARLY, 29, tz))
    }

    @Test
    fun `mark paid moves the due date one period`() {
        val paid = RecurringSchedule.markPaid(bill(day(2026, Calendar.NOVEMBER, 5)), tz)
        assertEquals(day(2026, Calendar.DECEMBER, 5), paid.nextDue)
    }

    @Test
    fun `days until counts calendar days and overdue is negative`() {
        val now = day(2026, Calendar.NOVEMBER, 24, 23)
        assertEquals(1, RecurringSchedule.daysUntil(day(2026, Calendar.NOVEMBER, 25), now, tz))
        assertEquals(0, RecurringSchedule.daysUntil(day(2026, Calendar.NOVEMBER, 24), now, tz))
        assertEquals(-3, RecurringSchedule.daysUntil(day(2026, Calendar.NOVEMBER, 21), now, tz))
    }

    @Test
    fun `upcoming hides paused and sorts by date`() {
        val now = day(2026, Calendar.NOVEMBER, 24, 12)
        val list = RecurringSchedule.upcoming(
            listOf(
                bill(day(2026, Calendar.DECEMBER, 10), title = "Gym"),
                bill(day(2026, Calendar.NOVEMBER, 20), title = "Rent"),
                bill(day(2026, Calendar.NOVEMBER, 25), title = "Cloud", paused = true),
            ),
            now, tz
        )
        assertEquals(listOf("Rent", "Gym"), list.map { it.bill.title })
        assertTrue(list.first().isUrgent)
        assertEquals(-4, list.first().daysUntil)
    }

    @Test
    fun `monthly total normalises frequencies and skips paused`() {
        val total = RecurringSchedule.monthlyTotal(
            listOf(
                bill(0, RecurringFrequency.MONTHLY, 1, amount = 10.0),
                bill(0, RecurringFrequency.YEARLY, 1, amount = 120.0),
                bill(0, RecurringFrequency.WEEKLY, 1, amount = 12.0),
                bill(0, RecurringFrequency.MONTHLY, 1, amount = 500.0, paused = true),
            )
        )
        assertEquals(10.0 + 10.0 + 12.0 * 52.1775 / 12.0, total, 0.0001)
    }

    @Test
    fun `import creates monthly bills from recurring expenses`() {
        val now = day(2026, Calendar.NOVEMBER, 24, 12)
        val tx = listOf(
            Transaction(1, "Netflix", "Software", 12.99, false, day(2026, Calendar.NOVEMBER, 5, 10), isRecurring = true),
            Transaction(2, "Salary", "Income", 3000.0, true, day(2026, Calendar.NOVEMBER, 1), isRecurring = true),
            Transaction(3, "Coffee", "Groceries", 3.0, false, day(2026, Calendar.NOVEMBER, 6)),
        )
        val bills = RecurringSchedule.importFromTransactions(tx, now, tz)
        assertEquals(1, bills.size)
        val b = bills.single()
        assertEquals("Netflix", b.title)
        assertEquals(RecurringFrequency.MONTHLY, b.frequency)
        assertEquals(5, b.anchorDay)
        assertEquals(day(2026, Calendar.DECEMBER, 5), b.nextDue)
    }

    @Test
    fun `unknown frequency name falls back to monthly`() {
        assertEquals(RecurringFrequency.MONTHLY, RecurringFrequency.from("DAILY"))
        assertEquals(RecurringFrequency.YEARLY, RecurringFrequency.from("YEARLY"))
    }
}
