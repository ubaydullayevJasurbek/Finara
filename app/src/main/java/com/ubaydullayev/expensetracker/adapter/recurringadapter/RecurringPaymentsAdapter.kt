package com.ubaydullayev.expensetracker.adapter.recurringadapter

import android.annotation.SuppressLint
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.ubaydullayev.expensetracker.R
import com.ubaydullayev.expensetracker.databinding.ItemRecurringPaymentBinding
import com.ubaydullayev.expensetracker.domain.model.RecurringBill
import com.ubaydullayev.expensetracker.domain.model.UpcomingBill
import com.ubaydullayev.expensetracker.presentation.recurring.RecurringUi
import com.ubaydullayev.expensetracker.utils.CategoryStyleProvider
import com.ubaydullayev.expensetracker.utils.formatAmount

/**
 * Takroriy to'lov qatori: Home'dagi "Upcoming payments" va Recurring payments ekrani.
 * To'xtatilgan to'lov xira va "Paused" belgisi bilan ko'rinadi.
 */
class RecurringPaymentsAdapter(
    private var items: List<UpcomingBill> = emptyList(),
    private val onClick: ((RecurringBill) -> Unit)? = null,
) : RecyclerView.Adapter<RecurringPaymentsAdapter.ViewHolder>() {

    class ViewHolder(val binding: ItemRecurringPaymentBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = ViewHolder(
        ItemRecurringPaymentBinding.inflate(LayoutInflater.from(parent.context), parent, false)
    )

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        val bill = item.bill
        val b = holder.binding
        val ctx = b.root.context
        val res = ctx.resources

        b.tvTitle.text = bill.title
        b.tvSubtitle.text = ctx.getString(
            R.string.recurring_subtitle,
            ctx.getString(RecurringUi.frequencyLabel(bill.frequency)),
            RecurringUi.shortDate(bill.nextDue)
        )
        b.tvAmount.text = formatAmount(bill.amount)

        val style = CategoryStyleProvider.getStyle(bill.category)
        b.iconImage.setImageResource(style.iconRes)
        b.iconImage.imageTintList = ColorStateList.valueOf(style.textColor)
        b.iconTile.background = GradientDrawable().apply {
            cornerRadius = 13f * res.displayMetrics.density
            setColor(style.iconBgColor)
        }

        // Yaqin yoki muddati o'tgan - qizil, qolganlari ko'k, to'xtatilgan - kulrang
        val (pillColor, textColor) = when {
            bill.isPaused -> R.color.fin_surface_muted to R.color.fin_text_secondary
            item.isUrgent -> R.color.fin_error_tint to R.color.fin_error
            else -> R.color.fin_blue_tint to R.color.fin_blue
        }
        b.tvDue.text = if (bill.isPaused) {
            ctx.getString(R.string.recurring_paused_pill)
        } else {
            RecurringUi.dueText(ctx, item.daysUntil)
        }
        b.tvDue.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, pillColor))
        b.tvDue.setTextColor(ContextCompat.getColor(ctx, textColor))
        b.root.alpha = if (bill.isPaused) 0.7f else 1f

        if (onClick != null) {
            b.root.isClickable = true
            b.root.isFocusable = true
            b.root.setOnClickListener { onClick.invoke(bill) }
        }
    }

    override fun getItemCount() = items.size

    @SuppressLint("NotifyDataSetChanged")
    fun updateData(newItems: List<UpcomingBill>) {
        items = newItems
        notifyDataSetChanged()
    }
}
