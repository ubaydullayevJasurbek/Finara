package com.ubaydullayev.expensetracker.adapter.savinggoaladapter

import com.ubaydullayev.expensetracker.domain.model.GoalPlan
import com.ubaydullayev.expensetracker.utils.CategoryLabels

import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.ubaydullayev.expensetracker.R
import com.ubaydullayev.expensetracker.databinding.ItemSavingGoalBinding
import com.ubaydullayev.expensetracker.domain.model.SavingGoal
import com.ubaydullayev.expensetracker.presentation.savinggoals.GoalStyle
import com.ubaydullayev.expensetracker.presentation.savinggoals.goalPlanText
import com.ubaydullayev.expensetracker.utils.formatAmount

/** Faol maqsadlar: karta bosilsa - amallar, "+ Add" - shu maqsadga pul qo'shish. */
class ActiveGoalsAdapter(
    private var items: List<SavingGoal> = emptyList(),
    private val onGoalClick: (SavingGoal) -> Unit,
    private val onAddClick: (SavingGoal) -> Unit
) : RecyclerView.Adapter<ActiveGoalsAdapter.ViewHolder>() {

    class ViewHolder(val binding: ItemSavingGoalBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = ViewHolder(
        ItemSavingGoalBinding.inflate(LayoutInflater.from(parent.context), parent, false)
    )

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val goal = items[position]
        val b = holder.binding
        val ctx = b.root.context
        val style = GoalStyle.of(goal.category)
        val color = ContextCompat.getColor(ctx, style.color)
        val tint = ContextCompat.getColor(ctx, style.tint)

        b.ivGoalIcon.setImageResource(style.icon)
        b.ivGoalIcon.imageTintList = ColorStateList.valueOf(color)
        b.iconTile.background = GradientDrawable().apply {
            cornerRadius = 13f * ctx.resources.displayMetrics.density
            setColor(tint)
        }

        b.tvGoalName.text = goal.title
        val category = CategoryLabels.of(ctx, goal.category)
        b.tvGoalMeta.text = if (goal.targetDate.isBlank()) category
        else ctx.getString(R.string.goals_card_meta, category, GoalPlan.displayMonth(goal.targetDate))

        val percent = if (goal.targetAmount > 0) {
            ((goal.currentAmount / goal.targetAmount) * 100).toInt().coerceIn(0, 100)
        } else 0
        b.tvPercent.text = "$percent%"
        b.goalProgress.setIndicatorColor(color)
        b.goalProgress.trackColor = tint
        b.goalProgress.setProgressCompat(percent, true)

        b.tvAmount.text = ctx.getString(
            R.string.goals_card_amount, formatAmount(goal.currentAmount), formatAmount(goal.targetAmount)
        )

        val (planText, planColor) = ctx.goalPlanText(goal)
        b.tvPlan.text = planText
        b.tvPlan.setTextColor(ContextCompat.getColor(ctx, planColor))

        b.btnAddMoney.contentDescription = ctx.getString(R.string.goals_add_cd, goal.title)
        b.btnAddMoney.setOnClickListener { onAddClick(goal) }
        b.root.setOnClickListener { onGoalClick(goal) }
    }

    override fun getItemCount() = items.size

    fun updateData(newItems: List<SavingGoal>) {
        items = newItems
        notifyDataSetChanged()
    }
}
