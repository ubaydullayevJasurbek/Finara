package com.ubaydullayev.expensetracker.core.notify

import android.content.Context
import com.ubaydullayev.expensetracker.R
import com.ubaydullayev.expensetracker.domain.model.NotificationEvent
import com.ubaydullayev.expensetracker.domain.model.NotificationRules
import com.ubaydullayev.expensetracker.utils.formatAmount

/** Hodisadan foydalanuvchiga ko'rinadigan sarlavha va matn (tanlangan valyutada). */
object AlertTexts {

    data class Texts(val title: String, val message: String)

    fun of(context: Context, event: NotificationEvent): Texts = when (event) {
        is NotificationEvent.BudgetThreshold -> budget(context, event)
        is NotificationEvent.PaymentDue -> payment(context, event)
        is NotificationEvent.GoalReached -> Texts(
            context.getString(R.string.notif_goal_title, event.title),
            context.getString(R.string.notif_goal_text, formatAmount(event.target)),
        )
    }

    private fun budget(context: Context, e: NotificationEvent.BudgetThreshold): Texts =
        if (e.level >= NotificationRules.BUDGET_LIMIT_LEVEL) {
            Texts(
                context.getString(R.string.notif_budget_over_title, e.category),
                context.getString(
                    R.string.notif_budget_over_text,
                    formatAmount(e.spent), formatAmount(e.limit), formatAmount(e.spent - e.limit)
                ),
            )
        } else {
            Texts(
                context.getString(R.string.notif_budget_warning_title, e.category, e.percent),
                context.getString(
                    R.string.notif_budget_warning_text,
                    formatAmount(e.spent), formatAmount(e.limit), formatAmount(e.limit - e.spent),
                    context.resources.getQuantityString(R.plurals.notif_days, e.daysLeft, e.daysLeft)
                ),
            )
        }

    private fun payment(context: Context, e: NotificationEvent.PaymentDue): Texts {
        val whenText = when (e.daysUntil) {
            0 -> context.getString(R.string.notif_payment_today)
            1 -> context.getString(R.string.notif_payment_tomorrow)
            else -> context.getString(R.string.notif_payment_in_days, e.daysUntil)
        }
        return Texts(
            context.getString(R.string.notif_payment_title, e.title, whenText),
            context.getString(R.string.notif_payment_text, formatAmount(e.amount), e.category),
        )
    }
}
