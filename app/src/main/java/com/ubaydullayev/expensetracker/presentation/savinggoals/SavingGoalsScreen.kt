package com.ubaydullayev.expensetracker.presentation.savinggoals

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.ubaydullayev.expensetracker.R
import com.ubaydullayev.expensetracker.adapter.savinggoaladapter.ActiveGoalsAdapter
import com.ubaydullayev.expensetracker.adapter.savinggoaladapter.CompletedGoalsAdapter
import com.ubaydullayev.expensetracker.data.local.database.AppDatabase
import com.ubaydullayev.expensetracker.data.repository.ContributionRepositoryImpl
import com.ubaydullayev.expensetracker.data.repository.SavingGoalRepositoryImpl
import com.ubaydullayev.expensetracker.databinding.ScreenSavingGoalsBinding
import com.ubaydullayev.expensetracker.domain.model.SavingGoal
import com.ubaydullayev.expensetracker.presentation.common.BaseViewModelFragment
import com.ubaydullayev.expensetracker.presentation.common.playEnterAnimationOnce
import com.ubaydullayev.expensetracker.utils.MonthlyContribution
import com.ubaydullayev.expensetracker.utils.formatAmount
import kotlinx.coroutines.launch

/**
 * Saving Goals: umumiy karta (jami, foiz, shu oy, o'rtacha), faol maqsadlar,
 * bajarilganlar va oxirgi 6 oy hissalari.
 * Kartani bosish - amallar (GoalActionsSheet), "+ Add" - shu maqsadga pul qo'shish.
 */
class SavingGoalsScreen :
    BaseViewModelFragment<ScreenSavingGoalsBinding, SavingGoalsViewModel>(SavingGoalsViewModel::class.java) {

    override val viewModelFactory: ViewModelProvider.Factory
        get() {
            val database = AppDatabase.getInstance(requireContext())
            return SavingGoalsViewModelFactory(
                savingGoalRepository = SavingGoalRepositoryImpl(database.savingGoalDao()),
                contributionRepository = ContributionRepositoryImpl(database.contributionDao())
            )
        }

    private lateinit var activeAdapter: ActiveGoalsAdapter
    private lateinit var completedAdapter: CompletedGoalsAdapter

    override fun inflateBinding(inflater: LayoutInflater, container: ViewGroup?) =
        ScreenSavingGoalsBinding.inflate(inflater, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupRecyclerViews()
        observeData()

        val openCreateGoal = View.OnClickListener {
            findNavController().navigate(R.id.action_savingGoalsScreen_to_createGoalSheet)
        }
        binding.btnAddSavingGoals.setOnClickListener(openCreateGoal)
        binding.btnCreateGoalEmpty.setOnClickListener(openCreateGoal)
    }

    private fun setupRecyclerViews() {
        activeAdapter = ActiveGoalsAdapter(
            onGoalClick = ::openActions,
            onAddClick = ::openAddMoney
        )
        binding.rvActiveGoals.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = activeAdapter
            isNestedScrollingEnabled = false
        }

        completedAdapter = CompletedGoalsAdapter(onGoalClick = ::openActions)
        binding.rvCompletedGoals.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = completedAdapter
            isNestedScrollingEnabled = false
        }
    }

    private fun openActions(goal: SavingGoal) {
        findNavController().navigate(
            R.id.action_savingGoalsScreen_to_goalActionsSheet,
            bundleOf("goalId" to goal.id)
        )
    }

    private fun openAddMoney(goal: SavingGoal) {
        findNavController().navigate(
            R.id.action_savingGoalsScreen_to_addMoneyToGoalScreen,
            bundleOf("goalId" to goal.id)
        )
    }

    private fun observeData() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.uiState.collect { state -> bindUiState(state) }
                }
                launch {
                    viewModel.monthlyContributions.collect { monthly ->
                        bindContributionChart(monthly)
                        // Oxirgi element - joriy oy
                        binding.tvThisMonth.text = "+" + formatAmount(monthly.lastOrNull()?.totalAmount ?: 0.0)
                    }
                }
                launch {
                    viewModel.averageMonthlyContribution.collect { avg ->
                        binding.tvAvgPerMonth.text = formatAmount(avg)
                    }
                }
            }
        }
    }

    private fun bindUiState(state: SavingGoalsUiState) {
        binding.tvHeaderSubtitle.text =
            getString(R.string.goals_header_subtitle, state.activeCount, state.completedCount)

        binding.tvTotalSavedAmount.text = formatAmount(state.totalSaved)
        binding.tvTargetSubtitle.text = getString(R.string.goals_target_of, formatAmount(state.totalTarget))
        binding.overallProgressIndicator.setProgressCompat(state.overallPercent, true)
        binding.tvOverallPercent.text = "${state.overallPercent}%"

        activeAdapter.updateData(state.activeGoals)
        binding.rvActiveGoals.playEnterAnimationOnce(state.activeGoals.isNotEmpty(), "goals_active")
        completedAdapter.updateData(state.completedGoals)

        // Maqsad yo'q: bo'sh holat kartasi; umumiy karta va grafik yashiriladi
        binding.emptyGoalsCard.visibility = if (state.isEmpty) View.VISIBLE else View.GONE
        binding.overallSavingsCard.visibility = if (state.isEmpty) View.GONE else View.VISIBLE
        binding.contributionHistoryCard.visibility = if (state.isEmpty) View.GONE else View.VISIBLE
        binding.tvActiveGoalsTitle.visibility = if (state.activeGoals.isEmpty()) View.GONE else View.VISIBLE
        binding.sectionCompleted.visibility =
            if (state.completedGoals.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun bindContributionChart(monthly: List<MonthlyContribution>) {
        if (monthly.size < 6) return

        val bars = listOf(
            binding.bar1 to binding.tvBarLabel1,
            binding.bar2 to binding.tvBarLabel2,
            binding.bar3 to binding.tvBarLabel3,
            binding.bar4 to binding.tvBarLabel4,
            binding.bar5 to binding.tvBarLabel5,
            binding.bar6 to binding.tvBarLabel6
        )

        val maxAmount = monthly.maxOfOrNull { it.totalAmount }?.takeIf { it > 0 } ?: 1.0
        val maxHeightDp = 90
        val density = resources.displayMetrics.density

        bars.forEachIndexed { index, (barView, labelView) ->
            val data = monthly[index]
            labelView.text = data.monthLabel

            val heightDp = ((data.totalAmount / maxAmount) * maxHeightDp).coerceAtLeast(8.0)
            val heightPx = (heightDp * density).toInt()

            val params = barView.layoutParams
            params.height = heightPx
            barView.layoutParams = params

            val isLastMonth = index == bars.lastIndex
            barView.setBackgroundResource(
                if (isLastMonth) R.drawable.bg_contribution_bar_active
                else R.drawable.bg_contribution_bar_inactive
            )
        }
    }
}