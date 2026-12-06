package com.ubaydullayev.expensetracker.adapter.transactionadapter

import com.ubaydullayev.expensetracker.utils.CategoryLabels

import android.annotation.SuppressLint
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.recyclerview.widget.RecyclerView
import com.ubaydullayev.expensetracker.domain.model.Transaction
import com.ubaydullayev.expensetracker.databinding.ItemTransactionBinding
import com.ubaydullayev.expensetracker.utils.CategoryStyleProvider
import androidx.core.graphics.toColorInt
import com.ubaydullayev.expensetracker.R
import com.ubaydullayev.expensetracker.utils.DateFormatter
import com.ubaydullayev.expensetracker.utils.formatAmount

class TransactionsAdapter(
    private var items: List<Transaction>,
    /** null - qatorlar bosilmaydi (Home). Analytics'da Detail ekraniga o'tadi. */
    private val onItemClick: ((transaction: Transaction, row: View) -> Unit)? = null
) : RecyclerView.Adapter<TransactionsAdapter.ViewHolder>() {

    inner class ViewHolder(val binding: ItemTransactionBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemTransactionBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewHolder(binding)
    }

    @SuppressLint("DefaultLocale", "SetTextI18n")
    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        val b = holder.binding

        b.title.text = item.title
        b.dateTime.text = DateFormatter.formatTransactionDate(item.timestamp)

        val style = CategoryStyleProvider.getStyle(item.category)
        b.icon.setImageResource(style.iconRes)
        b.iconBackground.setCardBackgroundColor(style.iconBgColor)

        b.categoryBadge.text = CategoryLabels.of(b.root.context, item.category)
        b.categoryBadge.setTextColor(style.textColor)
        val badgeBg = b.categoryBadge.background.mutate() as GradientDrawable
        badgeBg.setColor(style.iconBgColor)

        val sign = if (item.isIncome) "+" else "−"
        b.amount.text = "$sign${formatAmount(item.amount)}"
        b.amount.setTextColor(
            if (item.isIncome) "#2E7D32".toColorInt() else "#1A1A1A".toColorInt()
        )

        // YANGI — status icon (recurring yoki attachment, ikkalasi bir vaqtda bo'lmaydi)
        when {
            item.isRecurring -> {
                b.statusIcon.visibility = View.VISIBLE
                b.statusIcon.setImageResource(R.drawable.ic_refresh)
            }
            item.hasAttachment -> {
                b.statusIcon.visibility = View.VISIBLE
                b.statusIcon.setImageResource(R.drawable.ic_attachment)
            }
            else -> {
                b.statusIcon.visibility = View.GONE
            }
        }

        b.divider.visibility = if (position == items.size - 1) View.GONE else View.VISIBLE

        if (onItemClick != null) {
            // Detail'ga container transform uchun har qatorning nomi noyob bo'lishi kerak
            ViewCompat.setTransitionName(b.root, "top_expense_${item.id}")
            b.root.setOnClickListener { onItemClick.invoke(item, b.root) }
            if (b.root.foreground == null) {
                val ripple = TypedValue()
                b.root.context.theme.resolveAttribute(android.R.attr.selectableItemBackground, ripple, true)
                b.root.foreground = ContextCompat.getDrawable(b.root.context, ripple.resourceId)
            }
        }
    }

    @SuppressLint("NotifyDataSetChanged")
    fun updateData(newItems: List<Transaction>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun getItemCount() = items.size
}