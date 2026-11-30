package com.ubaydullayev.expensetracker.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class GoalPlanTest {

    private val tz = TimeZone.getTimeZone("Asia/Tashkent")

    /** 2026-11-24 */
    private val now = Calendar.getInstance(tz).apply { clear(); set(2026, Calendar.NOVEMBER, 24, 12, 0) }.timeInMillis

    private fun goal(current: Double, target: Double, date: String) = SavingGoal(
        id = 1, title = "Trip", category = "Travel", estimatedDate = "", priority = "HIGH",
        targetDate = date, currentAmount = current, targetAmount = target
    )

    @Test
    fun `splits the remaining amount over months left including this one`() {
        val plan = GoalPlan.of(goal(4080.0, 6000.0, "Jan 2027"), now, tz)
        assertTrue(plan is GoalPlan.OnTrack)
        plan as GoalPlan.OnTrack
        assertEquals(3, plan.monthsLeft) // Nov, Dec, Jan
        assertEquals(640.0, plan.perMonth, 0.001)
    }

    @Test
    fun `target this month needs the whole remainder now`() {
        val plan = GoalPlan.of(goal(100.0, 400.0, "Nov 2026"), now, tz) as GoalPlan.OnTrack
        assertEquals(1, plan.monthsLeft)
        assertEquals(300.0, plan.perMonth, 0.001)
    }

    @Test
    fun `past target month is overdue`() {
        assertEquals(GoalPlan.Overdue, GoalPlan.of(goal(10.0, 400.0, "Oct 2026"), now, tz))
    }

    @Test
    fun `reached goal needs nothing`() {
        assertEquals(GoalPlan.Reached, GoalPlan.of(goal(500.0, 400.0, "Oct 2026"), now, tz))
    }

    @Test
    fun `unknown date has no deadline`() {
        assertEquals(GoalPlan.NoDeadline, GoalPlan.of(goal(0.0, 400.0, ""), now, tz))
        assertEquals(GoalPlan.NoDeadline, GoalPlan.of(goal(0.0, 400.0, "someday"), now, tz))
    }

    @Test
    fun `parses and formats the stored month`() {
        val cal = GoalPlan.parseMonth("Dec 2026", tz)!!
        assertEquals(2026, cal.get(Calendar.YEAR))
        assertEquals(Calendar.DECEMBER, cal.get(Calendar.MONTH))
        assertEquals("Dec 2026", GoalPlan.formatMonth(cal))
    }
}
