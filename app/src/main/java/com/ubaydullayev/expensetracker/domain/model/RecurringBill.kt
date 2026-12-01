package com.ubaydullayev.expensetracker.domain.model

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.roundToInt

/** Takroriy to'lov qanchalik tez-tez. */
enum class RecurringFrequency {
    WEEKLY, MONTHLY, YEARLY;

    /** Oylik ekvivalentga o'tkazish koeffitsienti (yilda 52.18 hafta / 12 oy). */
    val perMonth: Double
        get() = when (this) {
            WEEKLY -> 52.1775 / 12.0
            MONTHLY -> 1.0
            YEARLY -> 1.0 / 12.0
        }

    companion object {
        fun from(name: String?): RecurringFrequency =
            entries.firstOrNull { it.name == name } ?: MONTHLY
    }
}

/**
 * Saqlangan takroriy to'lov (obuna, ijara, internet...).
 *
 * [anchorDay] - oyning qaysi kuni to'lanadi (1..31). Oy qisqa bo'lsa oxirgi kuniga tushadi,
 * keyingi oyda esa yana asl kuniga qaytadi (31-yan -> 28-fev -> 31-mar).
 */
data class RecurringBill(
    val id: Long = 0,
    val title: String,
    val category: String,
    val amount: Double,
    val frequency: RecurringFrequency,
    val nextDue: Long,
    val anchorDay: Int,
    val isPaused: Boolean = false,
    val createdAt: Long = 0,
) {
    val monthlyAmount: Double get() = amount * frequency.perMonth
}

/** Ro'yxat va Home uchun: to'lov + bugundan necha kun qolgani. */
data class UpcomingBill(val bill: RecurringBill, val daysUntil: Int) {
    /** Yaqin (3 kun ichida) yoki muddati o'tgan. */
    val isUrgent: Boolean get() = daysUntil <= RecurringPayment.URGENT_DAYS
}

/** Takroriy to'lov sanalari bo'yicha hisob-kitoblar. Android'ga bog'liq emas. */
object RecurringSchedule {

    private const val DAY_MS = 24 * 60 * 60 * 1000L

    /** [from] sanadan bitta davr keyingi to'lov sanasi (kun boshi). */
    fun advance(
        from: Long,
        frequency: RecurringFrequency,
        anchorDay: Int,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): Long {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = startOfDay(from, timeZone) }
        when (frequency) {
            RecurringFrequency.WEEKLY -> cal.add(Calendar.DAY_OF_MONTH, 7)
            RecurringFrequency.MONTHLY -> {
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.add(Calendar.MONTH, 1)
                cal.set(Calendar.DAY_OF_MONTH, anchorDay.coerceIn(1, cal.getActualMaximum(Calendar.DAY_OF_MONTH)))
            }
            RecurringFrequency.YEARLY -> {
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.add(Calendar.YEAR, 1)
                cal.set(Calendar.DAY_OF_MONTH, anchorDay.coerceIn(1, cal.getActualMaximum(Calendar.DAY_OF_MONTH)))
            }
        }
        return cal.timeInMillis
    }

    /** "To'landi": keyingi sana bir davrga suriladi. */
    fun markPaid(bill: RecurringBill, timeZone: TimeZone = TimeZone.getDefault()): RecurringBill =
        bill.copy(nextDue = advance(bill.nextDue, bill.frequency, bill.anchorDay, timeZone))

    fun dayOfMonth(time: Long, timeZone: TimeZone = TimeZone.getDefault()): Int =
        Calendar.getInstance(timeZone).apply { timeInMillis = time }.get(Calendar.DAY_OF_MONTH)

    /** Bugundan [due] gacha kunlar. Manfiy - muddati o'tgan. */
    fun daysUntil(due: Long, now: Long, timeZone: TimeZone = TimeZone.getDefault()): Int =
        ((startOfDay(due, timeZone) - startOfDay(now, timeZone)).toDouble() / DAY_MS).roundToInt()

    /** Faol to'lovlar, eng yaqini birinchi. */
    fun upcoming(bills: List<RecurringBill>, now: Long, timeZone: TimeZone = TimeZone.getDefault()): List<UpcomingBill> =
        bills.filter { !it.isPaused }
            .map { UpcomingBill(it, daysUntil(it.nextDue, now, timeZone)) }
            .sortedWith(compareBy<UpcomingBill> { it.daysUntil }.thenBy { it.bill.title.lowercase() })

    /** Faol to'lovlarning oyiga jami (haftalik x4.35, yillik /12). */
    fun monthlyTotal(bills: List<RecurringBill>): Double =
        bills.filter { !it.isPaused }.sumOf { it.monthlyAmount }

    /**
     * Eski versiyadan o'tish: "Recurring" belgili xarajatlardan oylik to'lovlar yaratiladi
     * (avval ilova shu tarzda hisoblardi). Bir marta - baza yangilanganda yoki eski zaxiradan tiklanganda.
     */
    fun importFromTransactions(
        transactions: List<Transaction>,
        now: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): List<RecurringBill> =
        RecurringPayment.fromTransactions(transactions, now, timeZone).map { p ->
            RecurringBill(
                title = p.title,
                category = p.category,
                amount = p.amount,
                frequency = RecurringFrequency.MONTHLY,
                nextDue = p.nextDue,
                anchorDay = dayOfMonth(p.lastPaid, timeZone),
                createdAt = now,
            )
        }

    fun startOfDay(time: Long, timeZone: TimeZone = TimeZone.getDefault()): Long =
        Calendar.getInstance(timeZone).apply {
            timeInMillis = time
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
}
