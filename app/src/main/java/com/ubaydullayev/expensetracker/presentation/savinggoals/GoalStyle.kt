package com.ubaydullayev.expensetracker.presentation.savinggoals

import android.content.Context
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import com.ubaydullayev.expensetracker.R
import com.ubaydullayev.expensetracker.domain.model.GoalPlan
import com.ubaydullayev.expensetracker.domain.model.SavingGoal
import com.ubaydullayev.expensetracker.utils.formatAmount

/** Maqsad kategoriyasining ikonka va ranglari (Finara palitrasidan). */
data class GoalStyle(
    @DrawableRes val icon: Int,
    @ColorRes val color: Int,
    @ColorRes val tint: Int
) {
    companion object {
        fun of(category: String): GoalStyle = when (category.trim().lowercase()) {
            "travel" -> GoalStyle(R.drawable.ic_plane, R.color.fin_blue, R.color.fin_blue_tint)
            "safety", "emergency" -> GoalStyle(R.drawable.ic_shield, R.color.fin_success, R.color.fin_success_tint)
            "tech" -> GoalStyle(R.drawable.ic_laptop, R.color.fin_orange_text, R.color.fin_orange_tint)
            "home" -> GoalStyle(R.drawable.ic_home, R.color.fin_warning, R.color.fin_warning_tint)
            "education" -> GoalStyle(R.drawable.ic_lightbulb, R.color.fin_blue, R.color.fin_blue_tint)
            else -> GoalStyle(R.drawable.ic_target, R.color.fin_navy, R.color.fin_surface_muted)
        }
    }
}

/** Maqsad rejasi matni va rangi: "$640 / month to finish on time", "Target date passed"... */
fun Context.goalPlanText(goal: SavingGoal, now: Long = System.currentTimeMillis()): Pair<String, Int> =
    when (val plan = GoalPlan.of(goal, now)) {
        is GoalPlan.OnTrack -> getString(R.string.goals_plan_per_month, formatAmount(plan.perMonth)) to R.color.fin_text_secondary
        GoalPlan.Overdue -> getString(R.string.goals_plan_overdue) to R.color.fin_error
        GoalPlan.Reached -> getString(R.string.goals_plan_reached) to R.color.fin_success
        GoalPlan.NoDeadline -> getString(R.string.goals_plan_no_deadline) to R.color.fin_text_secondary
    }
