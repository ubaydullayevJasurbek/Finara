package com.ubaydullayev.expensetracker.presentation.recurring

import android.content.Context
import androidx.annotation.StringRes
import com.ubaydullayev.expensetracker.R
import com.ubaydullayev.expensetracker.domain.model.RecurringFrequency
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Takroriy to'lovlar uchun umumiy matnlar (Home, ro'yxat, amallar oynasi). */
object RecurringUi {

    @StringRes
    fun frequencyLabel(frequency: RecurringFrequency): Int = when (frequency) {
        RecurringFrequency.WEEKLY -> R.string.recurring_weekly
        RecurringFrequency.MONTHLY -> R.string.recurring_monthly
        RecurringFrequency.YEARLY -> R.string.recurring_yearly
    }

    /** "Due today", "Tomorrow", "In 5 days", "Overdue 2 days" */
    fun dueText(context: Context, days: Int): String {
        val res = context.resources
        return when {
            days < 0 -> res.getQuantityString(R.plurals.recurring_overdue_days, -days, -days)
            days == 0 -> context.getString(R.string.recurring_due_today)
            days == 1 -> context.getString(R.string.recurring_due_tomorrow)
            else -> res.getQuantityString(R.plurals.recurring_due_in_days, days, days)
        }
    }

    /** "Dec 5" */
    fun shortDate(time: Long): String = SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(Locale.getDefault(), "MMMd"), Locale.getDefault()).format(Date(time))
}
