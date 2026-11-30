package com.ubaydullayev.expensetracker.domain.model

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * Ilova o'zi yaratadigan bildirishnoma hodisasi. [key] - takrorlanmaslik uchun: bir xil kalitli
 * hodisa bazaga ikkinchi marta yozilmaydi va telefonga qayta chiqmaydi.
 * Matnlar Android qatlamida (resurslardan, valyuta formatida) tuziladi.
 */
sealed class NotificationEvent {
    abstract val key: String
    abstract val type: NotificationType

    /** Budjetning [level] foizi (80 yoki 100) shu oyda sarflandi. */
    data class BudgetThreshold(
        val budgetId: Long,
        val category: String,
        val spent: Double,
        val limit: Double,
        val level: Int,
        val monthKey: String,
        val daysLeft: Int,
    ) : NotificationEvent() {
        override val key get() = "budget:$budgetId:$monthKey:$level"
        override val type get() = NotificationType.BUDGET
        val percent: Int get() = if (limit <= 0.0) 0 else ((spent / limit) * 100).toInt()
    }

    /** Takroriy to'lov muddati yaqin: [daysUntil] = 0 bugun, 1 ertaga, 2 indinga. */
    data class PaymentDue(
        val title: String,
        val category: String,
        val amount: Double,
        val dueDayKey: String,
        val daysUntil: Int,
    ) : NotificationEvent() {
        override val key get() = "bill:${title.lowercase(Locale.ROOT)}|$category:$dueDayKey"
        override val type get() = NotificationType.BILL
    }

    /** Maqsadga yig'ilgan summa maqsad summasiga yetdi. */
    data class GoalReached(
        val goalId: Long,
        val title: String,
        val target: Double,
    ) : NotificationEvent() {
        override val key get() = "goal:$goalId:reached"
        override val type get() = NotificationType.GOAL
    }
}

/**
 * Qachon bildirishnoma kerakligini hal qiladi. Android'ga bog'liq emas - unit test qilinadi.
 */
object NotificationRules {

    const val BUDGET_WARNING_LEVEL = 80
    const val BUDGET_LIMIT_LEVEL = 100

    /** To'lovdan necha kun oldin eslatiladi (0 = to'lov kuni). */
    const val PAYMENT_REMIND_DAYS = 2

    /** Kunlik eslatma soati (20:00). */
    const val DAILY_REMINDER_HOUR = 20

    /**
     * @param budgets joriy oydagi haqiqiy sarf bilan (BudgetDao.getBudgetsWithSpending)
     * @param transactions barcha tranzaksiyalar (takroriy to'lovlar shulardan hisoblanadi)
     */
    fun evaluate(
        budgets: List<Budget>,
        transactions: List<Transaction>,
        goals: List<SavingGoal>,
        now: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): List<NotificationEvent> =
        budgetEvents(budgets, now, timeZone) +
            paymentEvents(transactions, now, timeZone) +
            goalEvents(goals)

    /** Har budjet uchun eng yuqori yetilgan daraja: 100% bo'lsa 80% alohida chiqmaydi. */
    fun budgetEvents(budgets: List<Budget>, now: Long, timeZone: TimeZone): List<NotificationEvent> {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = now }
        val monthKey = String.format(Locale.ROOT, "%04d-%02d", cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
        val daysLeft = cal.getActualMaximum(Calendar.DAY_OF_MONTH) - cal.get(Calendar.DAY_OF_MONTH) + 1
        return budgets.mapNotNull { budget ->
            if (budget.limitAmount <= 0.0) return@mapNotNull null
            val ratio = budget.spentAmount / budget.limitAmount
            val level = when {
                ratio >= 1.0 -> BUDGET_LIMIT_LEVEL
                ratio >= BUDGET_WARNING_LEVEL / 100.0 -> BUDGET_WARNING_LEVEL
                else -> return@mapNotNull null
            }
            NotificationEvent.BudgetThreshold(
                budgetId = budget.id,
                category = budget.category,
                spent = budget.spentAmount,
                limit = budget.limitAmount,
                level = level,
                monthKey = monthKey,
                daysLeft = daysLeft,
            )
        }
    }

    /** To'lov kuni va undan [PAYMENT_REMIND_DAYS] kun oldin; har to'lov sanasi uchun bir marta. */
    fun paymentEvents(transactions: List<Transaction>, now: Long, timeZone: TimeZone): List<NotificationEvent> =
        RecurringPayment.fromTransactions(transactions, now, timeZone)
            .filter { it.daysUntil in 0..PAYMENT_REMIND_DAYS }
            .map { payment ->
                val due = Calendar.getInstance(timeZone).apply { timeInMillis = payment.nextDue }
                NotificationEvent.PaymentDue(
                    title = payment.title,
                    category = payment.category,
                    amount = payment.amount,
                    dueDayKey = String.format(
                        Locale.ROOT, "%04d-%02d-%02d",
                        due.get(Calendar.YEAR), due.get(Calendar.MONTH) + 1, due.get(Calendar.DAY_OF_MONTH)
                    ),
                    daysUntil = payment.daysUntil,
                )
            }

    fun goalEvents(goals: List<SavingGoal>): List<NotificationEvent> =
        goals
            .filter { it.targetAmount > 0.0 && it.currentAmount >= it.targetAmount }
            .map { NotificationEvent.GoalReached(it.id, it.title, it.targetAmount) }

    /**
     * Kunlik eslatma kerakmi: bugun hali bitta ham tranzaksiya kiritilmagan bo'lsa.
     */
    fun needsDailyReminder(transactions: List<Transaction>, now: Long, timeZone: TimeZone = TimeZone.getDefault()): Boolean {
        val start = Calendar.getInstance(timeZone).apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        return transactions.none { it.timestamp >= start && it.timestamp <= now }
    }

    /** Keyingi eslatma vaqti: bugun 20:00, u o'tgan bo'lsa ertaga 20:00. */
    fun nextReminderTime(now: Long, timeZone: TimeZone = TimeZone.getDefault(), hour: Int = DAILY_REMINDER_HOUR): Long {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= now) cal.add(Calendar.DAY_OF_MONTH, 1)
        return cal.timeInMillis
    }
}
