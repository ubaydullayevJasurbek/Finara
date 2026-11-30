package com.ubaydullayev.expensetracker.adapter.savinggoaladapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.ubaydullayev.expensetracker.R
import com.ubaydullayev.expensetracker.databinding.ItemCompletedSavingGoalBinding
import com.ubaydullayev.expensetracker.domain.model.SavingGoal
import com.ubaydullayev.expensetracker.utils.formatAmount

/** Bajarilgan maqsadlar: ixcham qatorlar; bosilsa amallar (masalan o'chirish). */
class CompletedGoalsAdapter(
    private var items: List<SavingGoal> = emptyList(),
    private val onGoalClick: (SavingGoal) -> Unit
) : RecyclerView.Adapter<CompletedGoalsAdapter.ViewHolder>() {

    class ViewHolder(val binding: ItemCompletedSavingGoalBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = ViewHolder(
        ItemCompletedSavingGoalBinding.inflate(LayoutInflater.from(parent.context), parent, false)
    )

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val goal = items[position]
        val b = holder.binding
        b.tvGoalName.text = goal.title
        b.tvSaved.text = b.root.context.getString(R.string.goals_completed_saved, formatAmount(goal.currentAmount))
        b.root.setOnClickListener { onGoalClick(goal) }
    }

    override fun getItemCount() = items.size

    fun updateData(newItems: List<SavingGoal>) {
        items = newItems
        notifyDataSetChanged()
    }
}
