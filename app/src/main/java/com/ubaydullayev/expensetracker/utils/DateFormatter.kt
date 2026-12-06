package com.ubaydullayev.expensetracker.utils

import android.text.format.DateFormat
import com.ubaydullayev.expensetracker.R
import com.ubaydullayev.expensetracker.core.locale.AppText
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

object DateFormatter {

    /**
     * Til uchun to'g'ri tartib va soat formati: "Dec 6" / "6 дек." / "6-dek", "8:24 PM" / "20:24".
     * [skeleton] - ICU skeleti ("MMMd", "jm"), tartibni tizim o'zi tanlaydi.
     */
    fun localized(skeleton: String): SimpleDateFormat =
        SimpleDateFormat(DateFormat.getBestDateTimePattern(Locale.getDefault(), skeleton), Locale.getDefault())

    fun formatTransactionDate(timestamp: Long): String {
        val now = Calendar.getInstance()
        val txDate = Calendar.getInstance().apply { timeInMillis = timestamp }

        val time = localized("jm").format(txDate.time)

        return when {
            isSameDay(now, txDate) -> AppText.get(R.string.date_with_time, AppText.get(R.string.date_today), time)
            isYesterday(now, txDate) -> AppText.get(R.string.date_with_time, AppText.get(R.string.date_yesterday), time)
            else -> localized("MMMd").format(txDate.time)
        }
    }

     fun isSameDay(cal1: Calendar, cal2: Calendar): Boolean {
        return cal1.get(Calendar.YEAR) == cal2.get(Calendar.YEAR) &&
                cal1.get(Calendar.DAY_OF_YEAR) == cal2.get(Calendar.DAY_OF_YEAR)
    }

     fun isYesterday(now: Calendar, txDate: Calendar): Boolean {
        val yesterday = now.clone() as Calendar
        yesterday.add(Calendar.DAY_OF_YEAR, -1)
        return isSameDay(yesterday, txDate)
    }

    /** Joriy oyning 1-kuni, 00:00:00 vaqtidagi timestamp — SQL filtrlash uchun */
    fun getCurrentMonthStart(): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    /** O'tgan oyning boshlanish va tugash timestamp'lari — Trend hisoblash uchun */
    fun getPreviousMonthRange(): Pair<Long, Long> {
        val cal = Calendar.getInstance()
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val monthEnd = cal.timeInMillis   // shu oyning boshi = o'tgan oy tugagan payt

        cal.add(Calendar.MONTH, -1)
        val monthStart = cal.timeInMillis

        return Pair(monthStart, monthEnd)
    }

    fun getDayLabel(timestamp: Long): String {
        val now = Calendar.getInstance()
        val txDate = Calendar.getInstance().apply { timeInMillis = timestamp }

        return when {
            isSameDay(now, txDate) -> AppText.get(R.string.date_today)
            isYesterday(now, txDate) -> AppText.get(R.string.date_yesterday)
            else -> localized("MMMd").format(txDate.time)
        }
    }

    fun isToday(timestamp: Long): Boolean {
        val now = Calendar.getInstance()
        val txDate = Calendar.getInstance().apply { timeInMillis = timestamp }
        return isSameDay(now, txDate)
    }

    fun isYesterday(timestamp: Long): Boolean {
        val now = Calendar.getInstance()
        val txDate = Calendar.getInstance().apply { timeInMillis = timestamp }
        return isYesterday(now, txDate)
    }

    fun isThisWeek(timestamp: Long): Boolean {
        val now = Calendar.getInstance()
        val weekStart = now.clone() as Calendar
        weekStart.set(Calendar.DAY_OF_WEEK, weekStart.firstDayOfWeek)
        weekStart.set(Calendar.HOUR_OF_DAY, 0)
        weekStart.set(Calendar.MINUTE, 0)
        weekStart.set(Calendar.SECOND, 0)
        weekStart.set(Calendar.MILLISECOND, 0)
        return timestamp >= weekStart.timeInMillis
    }

    fun isThisMonth(timestamp: Long): Boolean {
        return timestamp >= getCurrentMonthStart()
    }
}