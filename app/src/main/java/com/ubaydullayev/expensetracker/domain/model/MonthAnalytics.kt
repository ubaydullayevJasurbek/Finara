package com.ubaydullayev.expensetracker.domain.model

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.roundToInt

/** Bir oyning jami daromadi va xarajati (6 oylik grafik ustuni). */
data class MonthTotals(
    val year: Int,
    /** Calendar.MONTH: 0 = yanvar */
    val month: Int,
    /** 0 = joriy oy, -1 = o'tgan oy va h.k. */
    val offset: Int,
    val income: Double,
    val expense: Double,
) {
    val net: Double get() = income - expense
}

/** Bir kategoriyaga shu oyda va o'tgan oyda ketgan pul. */
data class CategorySpend(
    val category: String,
    val amount: Double,
    /** Oy xarajatidagi ulushi: 0..1 */
    val share: Double,
    val previousAmount: Double,
    val transactionCount: Int,
) {
    /** O'tgan oyga nisbatan o'zgarish foizi. O'tgan oyda xarajat bo'lmasa - null ("New"). */
    val changePercent: Int?
        get() = percentChange(amount, previousAmount)

    val sharePercent: Int get() = (share * 100).roundToInt()
}

/** Analytics ekranining tanlangan oy bo'yicha to'liq hisoboti. */
data class MonthAnalytics(
    val year: Int,
    val month: Int,
    val offset: Int,
    val income: Double,
    val expense: Double,
    val previousIncome: Double,
    val previousExpense: Double,
    /** Eskisidan yangisiga, odatda 6 ta oy. */
    val trend: List<MonthTotals>,
    /** Kamayish tartibida, faqat xarajatlar. */
    val categories: List<CategorySpend>,
    /** Oyning eng katta xarajatlari (ko'pi bilan 5 ta). */
    val topExpenses: List<Transaction>,
    val transactionCount: Int,
    /** O'rtacha hisoblash uchun kunlar: joriy oyda bugungacha, o'tgan oylarda butun oy. */
    val daysCounted: Int,
) {
    val net: Double get() = income - expense

    val isEmpty: Boolean get() = transactionCount == 0

    /** Daromadning qancha qismi tejaldi. Daromad bo'lmasa - null. */
    val savingsRatePercent: Int?
        get() = if (income <= 0.0) null else ((net / income) * 100).roundToInt()

    val expenseChangePercent: Int? get() = percentChange(expense, previousExpense)

    val incomeChangePercent: Int? get() = percentChange(income, previousIncome)

    val averagePerDay: Double get() = if (daysCounted <= 0) 0.0 else expense / daysCounted

    /** O'tgan oyga nisbatan eng ko'p o'sgan kategoriya (summa bo'yicha). O'sish bo'lmasa - null. */
    val biggestIncrease: CategorySpend?
        get() = categories
            .filter { it.amount - it.previousAmount > 0.0 }
            .maxByOrNull { it.amount - it.previousAmount }

    /** Trend ichida tanlangan oy qaysi indeksda. Yo'q bo'lsa -1. */
    val selectedTrendIndex: Int get() = trend.indexOfFirst { it.offset == offset }
}

/** O'zgarish foizi, butun songa yaxlitlangan. Oldingi qiymat 0 bo'lsa - null. */
internal fun percentChange(current: Double, previous: Double): Int? =
    if (previous <= 0.0) null else (((current - previous) / previous) * 100).roundToInt()

/**
 * Tranzaksiyalardan oylik tahlil tuzadi. Android'ga bog'liq emas, shuning uchun unit test qilinadi.
 */
object AnalyticsCalculator {

    const val OTHER = "Other"
    const val TREND_MONTHS = 6
    const val TOP_EXPENSES = 5

    /**
     * @param monthOffset 0 = joriy oy, -1 = o'tgan oy...
     * @param now hozirgi vaqt (testlarda qat'iy beriladi)
     */
    fun calculate(
        transactions: List<Transaction>,
        monthOffset: Int,
        now: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): MonthAnalytics {
        val offset = monthOffset.coerceAtMost(0)
        val start = monthStart(now, offset, timeZone)
        val end = monthStart(now, offset + 1, timeZone)
        val prevStart = monthStart(now, offset - 1, timeZone)

        val current = transactions.filter { it.timestamp in start until end }
        val previous = transactions.filter { it.timestamp in prevStart until start }

        val currentExpenses = current.filter { !it.isIncome }
        val expense = currentExpenses.sumOf { it.amount }
        val previousByCategory = previous.filter { !it.isIncome }
            .groupBy { it.category }
            .mapValues { (_, list) -> list.sumOf { it.amount } }

        val categories = currentExpenses
            .groupBy { it.category }
            .map { (category, list) ->
                val amount = list.sumOf { it.amount }
                CategorySpend(
                    category = category,
                    amount = amount,
                    share = if (expense > 0.0) amount / expense else 0.0,
                    previousAmount = previousByCategory[category] ?: 0.0,
                    transactionCount = list.size,
                )
            }
            .sortedWith(compareByDescending<CategorySpend> { it.amount }.thenBy { it.category })

        val calendar = Calendar.getInstance(timeZone).apply { timeInMillis = start }
        val daysInMonth = calendar.getActualMaximum(Calendar.DAY_OF_MONTH)
        val daysCounted = if (offset == 0) {
            Calendar.getInstance(timeZone).apply { timeInMillis = now }.get(Calendar.DAY_OF_MONTH)
        } else {
            daysInMonth
        }

        return MonthAnalytics(
            year = calendar.get(Calendar.YEAR),
            month = calendar.get(Calendar.MONTH),
            offset = offset,
            income = current.filter { it.isIncome }.sumOf { it.amount },
            expense = expense,
            previousIncome = previous.filter { it.isIncome }.sumOf { it.amount },
            previousExpense = previous.filter { !it.isIncome }.sumOf { it.amount },
            trend = trend(transactions, offset, now, timeZone),
            categories = categories,
            topExpenses = currentExpenses
                .sortedWith(compareByDescending<Transaction> { it.amount }.thenByDescending { it.timestamp })
                .take(TOP_EXPENSES),
            transactionCount = current.size,
            daysCounted = daysCounted,
        )
    }

    /**
     * Grafik oynasi: oxirgi 6 oy (joriy oy bilan). Tanlangan oy undan eskiroq bo'lsa,
     * oyna tanlangan oyda tugaydi. Shunda oynadagi ustunni bosganda grafik siljimaydi.
     */
    fun trend(
        transactions: List<Transaction>,
        selectedOffset: Int,
        now: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
        months: Int = TREND_MONTHS,
    ): List<MonthTotals> {
        val lastOffset = if (selectedOffset > -months) 0 else selectedOffset
        return ((lastOffset - months + 1)..lastOffset).map { offset ->
            val start = monthStart(now, offset, timeZone)
            val end = monthStart(now, offset + 1, timeZone)
            val inMonth = transactions.filter { it.timestamp in start until end }
            val cal = Calendar.getInstance(timeZone).apply { timeInMillis = start }
            MonthTotals(
                year = cal.get(Calendar.YEAR),
                month = cal.get(Calendar.MONTH),
                offset = offset,
                income = inMonth.filter { it.isIncome }.sumOf { it.amount },
                expense = inMonth.filter { !it.isIncome }.sumOf { it.amount },
            )
        }
    }

    /**
     * Donut uchun: eng katta [maxSlices]-1 ta kategoriya alohida, qolganlari bitta "Other" bo'lagiga
     * yig'iladi. Kategoriyalar [maxSlices] tadan oshmasa, o'zgarishsiz qaytadi.
     */
    fun chartSlices(categories: List<CategorySpend>, maxSlices: Int = 5): List<CategorySpend> {
        if (categories.size <= maxSlices) return categories
        val keep = categories.take(maxSlices - 1)
        val rest = categories.drop(maxSlices - 1)
        val other = CategorySpend(
            category = OTHER,
            amount = rest.sumOf { it.amount },
            share = rest.sumOf { it.share },
            previousAmount = rest.sumOf { it.previousAmount },
            transactionCount = rest.sumOf { it.transactionCount },
        )
        return keep + other
    }

    /** [offset] oyining birinchi kuni 00:00 (millisekund). */
    fun monthStart(now: Long, offset: Int, timeZone: TimeZone = TimeZone.getDefault()): Long =
        Calendar.getInstance(timeZone).apply {
            timeInMillis = now
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.MONTH, offset)
        }.timeInMillis
}
