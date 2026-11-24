package com.ubaydullayev.expensetracker.presentation.savinggoals

import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.ubaydullayev.expensetracker.R
import com.ubaydullayev.expensetracker.data.local.database.AppDatabase
import com.ubaydullayev.expensetracker.data.repository.ContributionRepositoryImpl
import com.ubaydullayev.expensetracker.data.repository.SavingGoalRepositoryImpl
import com.ubaydullayev.expensetracker.databinding.ItemProfileRowBinding
import com.ubaydullayev.expensetracker.databinding.SheetGoalActionsBinding
import com.ubaydullayev.expensetracker.domain.model.GoalStatus
import com.ubaydullayev.expensetracker.domain.model.SavingGoal
import com.ubaydullayev.expensetracker.presentation.common.DialogTone
import com.ubaydullayev.expensetracker.presentation.common.setFinaraTitle
import com.ubaydullayev.expensetracker.presentation.common.showFinara
import com.ubaydullayev.expensetracker.presentation.common.tintPositiveDanger
import com.ubaydullayev.expensetracker.utils.formatAmount
import kotlinx.coroutines.launch

/** Maqsadni bosganda: Add money, Edit, Mark as completed, Delete. */
class GoalActionsSheet : BottomSheetDialogFragment() {

    private var _binding: SheetGoalActionsBinding? = null
    private val binding get() = _binding!!

    private val goalId: Long by lazy { requireArguments().getLong(ARG_GOAL_ID) }
    private var goal: SavingGoal? = null

    private val repository by lazy {
        SavingGoalRepositoryImpl(AppDatabase.getInstance(requireContext()).savingGoalDao())
    }

    override fun getTheme(): Int = R.style.AppBottomSheetDialogTheme

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = SheetGoalActionsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        with(binding) {
            rowAddMoney.setup(R.drawable.ic_plus, R.string.goal_action_add)
            rowEdit.setup(R.drawable.ic_edit, R.string.goal_action_edit)
            rowComplete.setup(R.drawable.ic_check, R.string.goal_action_complete,
                R.color.fin_success_tint, R.color.fin_success)
            rowDelete.setup(R.drawable.ic_delete, R.string.goal_action_delete,
                R.color.fin_error_tint, R.color.fin_error, R.color.fin_error)

            rowAddMoney.root.setOnClickListener {
                navigate(R.id.action_goalActionsSheet_to_addMoneyToGoalScreen)
            }
            rowEdit.root.setOnClickListener {
                navigate(R.id.action_goalActionsSheet_to_createGoalSheet)
            }
            rowComplete.root.setOnClickListener { markCompleted() }
            rowDelete.root.setOnClickListener { confirmDelete() }
        }
        loadGoal()
    }

    private fun loadGoal() {
        viewLifecycleOwner.lifecycleScope.launch {
            val loaded = repository.getGoalById(goalId)
            if (loaded == null) {
                dismiss()
                return@launch
            }
            goal = loaded
            render(loaded)
        }
    }

    private fun render(goal: SavingGoal) = with(binding) {
        val ctx = requireContext()
        val style = GoalStyle.of(goal.category)
        ivGoalIcon.setImageResource(style.icon)
        ivGoalIcon.imageTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, style.color))
        iconTile.background = GradientDrawable().apply {
            cornerRadius = 14f * resources.displayMetrics.density
            setColor(ContextCompat.getColor(ctx, style.tint))
        }
        tvGoalName.text = goal.title
        val percent = if (goal.targetAmount > 0) {
            ((goal.currentAmount / goal.targetAmount) * 100).toInt().coerceIn(0, 100)
        } else 0
        tvGoalSummary.text = getString(
            R.string.goal_actions_summary,
            formatAmount(goal.currentAmount), formatAmount(goal.targetAmount), percent
        )

        // Bajarilgan maqsadga pul qo'shish va uni yana "bajarish" ma'nosiz
        val isActive = goal.status != GoalStatus.COMPLETED
        rowAddMoney.root.visibility = if (isActive) View.VISIBLE else View.GONE
        dividerAddMoney.visibility = if (isActive) View.VISIBLE else View.GONE
        rowComplete.root.visibility = if (isActive) View.VISIBLE else View.GONE
        dividerComplete.visibility = if (isActive) View.VISIBLE else View.GONE
    }

    /** Sheet yopilib, o'rniga boshqa oyna ochiladi (nav_graph'da popUpTo). */
    private fun navigate(actionId: Int) {
        findNavController().navigate(actionId, bundleOf(ARG_GOAL_ID to goalId))
    }

    private fun markCompleted() {
        val current = goal ?: return
        val appContext = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            repository.updateStatus(current.id, GoalStatus.COMPLETED)
            Toast.makeText(appContext, appContext.getString(R.string.goal_completed_toast, current.title), Toast.LENGTH_SHORT).show()
            dismiss()
        }
    }

    private fun confirmDelete() {
        val current = goal ?: return
        MaterialAlertDialogBuilder(requireContext())
            .setFinaraTitle(R.string.goal_delete_title, R.drawable.ic_delete, DialogTone.DANGER)
            .setMessage(getString(R.string.goal_delete_message, current.title))
            .setNegativeButton(R.string.goal_cancel, null)
            .setPositiveButton(R.string.goal_delete) { _, _ -> delete(current) }
            .showFinara()
            .tintPositiveDanger()
    }

    private fun delete(goal: SavingGoal) {
        val appContext = requireContext().applicationContext
        val db = AppDatabase.getInstance(appContext)
        viewLifecycleOwner.lifecycleScope.launch {
            ContributionRepositoryImpl(db.contributionDao()).deleteForGoal(goal.id)
            repository.deleteGoal(goal)
            Toast.makeText(appContext, R.string.goal_deleted, Toast.LENGTH_SHORT).show()
            dismiss()
        }
    }

    private fun ItemProfileRowBinding.setup(
        @DrawableRes icon: Int,
        @StringRes title: Int,
        @ColorRes tileColor: Int = R.color.fin_blue_tint,
        @ColorRes iconColor: Int = R.color.fin_blue,
        @ColorRes titleColor: Int = R.color.fin_navy
    ) {
        val ctx = root.context
        ivRowIcon.setImageResource(icon)
        ivRowIcon.imageTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, iconColor))
        cardRowIcon.setCardBackgroundColor(ContextCompat.getColor(ctx, tileColor))
        tvRowTitle.setText(title)
        tvRowTitle.setTextColor(ContextCompat.getColor(ctx, titleColor))
        tvRowSubtitle.visibility = View.GONE
        tvRowValue.visibility = View.GONE
        switchRow.visibility = View.GONE
        ivChevron.visibility = View.GONE
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val ARG_GOAL_ID = "goalId"
    }
}
