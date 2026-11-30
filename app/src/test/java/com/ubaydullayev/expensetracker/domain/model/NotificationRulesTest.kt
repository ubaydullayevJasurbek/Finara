package com.ubaydullayev.expensetracker.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class NotificationRulesTest {

    private val tz = TimeZone.getTimeZone("Asia/Tashkent")

    /** 2026-11-24 12:00 */
    private val now = at(2026, Calendar.NOVEMBER, 24, 12)

    private fun at(year: Int, month: Int, day: Int, hour: Int = 12, minute: Int = 0): Long =
        Calendar.getInstance(tz).apply { clear(); set(year, month, day, hour, minute) }.timeInMillis

    private fun budget(id: Long, spent: Double, limit: Double) =
        Budget(id, "Groceries", "Groceries", spent, limit)

    private fun goal(id: Long, current: Double, target: Double) = SavingGoal(
        id = id, title = "Trip", category = "Travel", estimatedDate = "", priority = "HIGH",
        targetDate = "Jan 2027", currentAmount = current, targetAmount = target
    )

    private fun recurring(title: String, time: Long) =
        Transaction(1, title, "Software", 12.99, isIncome = false, timestamp = time, isRecurring = true)

    @Test
    fun `budget below 80 percent is quiet`() {
        assertTrue(NotificationRules.budgetEvents(listOf(budget(1, 79.0, 100.0)), now, tz).isEmpty())
    }

    @Test
    fun `budget at 80 percent warns once per month`() {
        val e = NotificationRules.budgetEvents(listOf(budget(1, 80.0, 100.0)), now, tz).single()
            as NotificationEvent.BudgetThreshold
        assertEquals(80, e.level)
        assertEquals(80, e.percent)
        assertEquals("budget:1:2026-11:80", e.key)
        assertEquals(7, e.daysLeft) // 24..30
    }

    @Test
    fun `budget over the limit reports only 100 level`() {
        val events = NotificationRules.budgetEvents(listOf(budget(2, 130.0, 100.0)), now, tz)
        assertEquals(1, events.size)
        assertEquals("budget:2:2026-11:100", events.single().key)
    }

    @Test
    fun `budget key changes every month`() {
        val dec = at(2026, Calendar.DECEMBER, 2)
        assertEquals("budget:1:2026-12:100", NotificationRules.budgetEvents(listOf(budget(1, 100.0, 100.0)), dec, tz).single().key)
    }

    @Test
    fun `zero limit budget is ignored`() {
        assertTrue(NotificationRules.budgetEvents(listOf(budget(1, 50.0, 0.0)), now, tz).isEmpty())
    }

    @Test
    fun `payment due within two days is reminded with a per-date key`() {
        // oxirgi to'lov 26-oktyabr -> keyingisi 26-noyabr (2 kun qoldi)
        val events = NotificationRules.paymentEvents(listOf(recurring("Netflix", at(2026, Calendar.OCTOBER, 26))), now, tz)
        val e = events.single() as NotificationEvent.PaymentDue
        assertEquals(2, e.daysUntil)
        assertEquals("bill:netflix|Software:2026-11-26", e.key)
    }

    @Test
    fun `payment due today is reminded but far or overdue ones are not`() {
        val today = recurring("Internet", at(2026, Calendar.OCTOBER, 24))
        val far = recurring("Spotify", at(2026, Calendar.NOVEMBER, 10))
        val overdue = recurring("Gym", at(2026, Calendar.OCTOBER, 20))
        val events = NotificationRules.paymentEvents(listOf(today, far, overdue), now, tz)
        assertEquals(listOf("Internet"), events.map { (it as NotificationEvent.PaymentDue).title })
        assertEquals(0, (events.single() as NotificationEvent.PaymentDue).daysUntil)
    }

    @Test
    fun `goal reached only when target is met`() {
        val events = NotificationRules.goalEvents(listOf(goal(1, 999.0, 1000.0), goal(2, 1000.0, 1000.0), goal(3, 5.0, 0.0)))
        assertEquals(listOf("goal:2:reached"), events.map { it.key })
    }

    @Test
    fun `evaluate combines all sources`() {
        val events = NotificationRules.evaluate(
            budgets = listOf(budget(1, 90.0, 100.0)),
            transactions = listOf(recurring("Netflix", at(2026, Calendar.OCTOBER, 25))),
            goals = listOf(goal(7, 50.0, 50.0)),
            now = now,
            timeZone = tz,
        )
        assertEquals(
            listOf(NotificationType.BUDGET, NotificationType.BILL, NotificationType.GOAL),
            events.map { it.type }
        )
    }

    @Test
    fun `daily reminder only when nothing was logged today`() {
        val evening = at(2026, Calendar.NOVEMBER, 24, 20)
        val yesterday = recurring("Coffee", at(2026, Calendar.NOVEMBER, 23, 22))
        assertTrue(NotificationRules.needsDailyReminder(listOf(yesterday), evening, tz))
        val morning = recurring("Coffee", at(2026, Calendar.NOVEMBER, 24, 9))
        assertEquals(false, NotificationRules.needsDailyReminder(listOf(yesterday, morning), evening, tz))
    }

    @Test
    fun `next reminder is today at 20 or tomorrow if passed`() {
        assertEquals(at(2026, Calendar.NOVEMBER, 24, 20), NotificationRules.nextReminderTime(now, tz))
        val late = at(2026, Calendar.NOVEMBER, 24, 20, 30)
        assertEquals(at(2026, Calendar.NOVEMBER, 25, 20), NotificationRules.nextReminderTime(late, tz))
        val endOfMonth = at(2026, Calendar.NOVEMBER, 30, 21)
        assertEquals(at(2026, Calendar.DECEMBER, 1, 20), NotificationRules.nextReminderTime(endOfMonth, tz))
    }
}
