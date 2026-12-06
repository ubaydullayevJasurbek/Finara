package com.ubaydullayev.expensetracker.domain.model

import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * Maqsad bo'yicha reja: muddatga yetish uchun oyiga qancha qo'yish kerak.
 * Maqsad muddati bazada "Dec 2026" ko'rinishida saqlanadi (CreateGoalSheet).
 */
sealed interface GoalPlan {
    /** Muddatgacha har oy shuncha qo'yish kerak (joriy oy ham hisoblanadi). */
    data class OnTrack(val perMonth: Double, val monthsLeft: Int) : GoalPlan

    /** Muddat o'tib ketgan, maqsad hali to'lmagan. */
    data object Overdue : GoalPlan

    /** Summa to'lgan. */
    data object Reached : GoalPlan

    /** Muddat ko'rsatilmagan yoki o'qib bo'lmaydi. */
    data object NoDeadline : GoalPlan

    companion object {
        private const val DATE_PATTERN = "MMM yyyy"

        fun of(goal: SavingGoal, now: Long, timeZone: TimeZone = TimeZone.getDefault()): GoalPlan {
            val remaining = goal.targetAmount - goal.currentAmount
            if (remaining <= 0.0) return Reached

            val target = parseMonth(goal.targetDate, timeZone) ?: return NoDeadline
            val today = Calendar.getInstance(timeZone).apply { timeInMillis = now }

            val monthsDiff = (target.get(Calendar.YEAR) - today.get(Calendar.YEAR)) * 12 +
                (target.get(Calendar.MONTH) - today.get(Calendar.MONTH))
            if (monthsDiff < 0) return Overdue

            // Joriy oy ham to'lov oyi: Noyabrda "Dec 2026" maqsadi uchun 2 oy (Noyabr, Dekabr)
            val monthsLeft = monthsDiff + 1
            return OnTrack(perMonth = remaining / monthsLeft, monthsLeft = monthsLeft)
        }

        /** "Dec 2026" -> o'sha oy; o'qib bo'lmasa null. */
        fun parseMonth(text: String, timeZone: TimeZone = TimeZone.getDefault()): Calendar? {
            if (text.isBlank()) return null
            return try {
                val format = SimpleDateFormat(DATE_PATTERN, Locale.US).apply {
                    this.timeZone = timeZone
                    isLenient = false
                }
                val date = format.parse(text.trim()) ?: return null
                Calendar.getInstance(timeZone).apply { time = date }
            } catch (e: ParseException) {
                null
            }
        }

        /**
         * Ekranda ko'rsatish uchun: saqlangan "Dec 2026" -> foydalanuvchi tilida ("dek 2026",
         * "дек. 2026"). Bazadagi qiymat doim inglizcha qoladi (o'qib bo'lsin).
         */
        fun displayMonth(stored: String): String {
            val month = parseMonth(stored) ?: return stored
            return SimpleDateFormat("LLL yyyy", Locale.getDefault()).format(month.time)
        }

        fun formatMonth(calendar: Calendar): String =
            SimpleDateFormat(DATE_PATTERN, Locale.US).apply { timeZone = calendar.timeZone }.format(calendar.time)
    }
}
