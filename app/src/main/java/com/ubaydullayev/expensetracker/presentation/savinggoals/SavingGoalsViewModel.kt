package com.ubaydullayev.expensetracker.presentation.savinggoals

import javax.inject.Inject

import dagger.hilt.android.lifecycle.HiltViewModel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ubaydullayev.expensetracker.domain.model.GoalStatus
import com.ubaydullayev.expensetracker.domain.model.SavingGoal
import com.ubaydullayev.expensetracker.domain.repository.ContributionRepository
import com.ubaydullayev.expensetracker.domain.repository.SavingGoalRepository
import com.ubaydullayev.expensetracker.utils.ContributionGrouper
import com.ubaydullayev.expensetracker.utils.MonthlyContribution
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.util.Calendar

data class SavingGoalsUiState(
    val activeCount: Int = 0,
    val completedCount: Int = 0,
    val totalSaved: Double = 0.0,
    val totalTarget: Double = 0.0,
    val overallPercent: Int = 0,
    val activeGoals: List<SavingGoal> = emptyList(),
    val completedGoals: List<SavingGoal> = emptyList()
) {
    val isEmpty: Boolean get() = activeGoals.isEmpty() && completedGoals.isEmpty()
}

@HiltViewModel
class SavingGoalsViewModel @Inject constructor(
    private val savingGoalRepository: SavingGoalRepository,
    private val contributionRepository: ContributionRepository
) : ViewModel() {

    val uiState: StateFlow<SavingGoalsUiState> =
        savingGoalRepository.getAllGoals()
            .map { allGoals -> buildUiState(allGoals) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SavingGoalsUiState())

    /** Oxirgi 6 oy; oxirgi element - joriy oy. */
    val monthlyContributions: StateFlow<List<MonthlyContribution>> =
        contributionRepository.getContributionsSince(getSixMonthsAgoTimestamp())
            .map { contributions -> ContributionGrouper.groupByLastSixMonths(contributions) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val averageMonthlyContribution: StateFlow<Double> =
        monthlyContributions
            .map { ContributionGrouper.calculateAverage(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    private fun buildUiState(allGoals: List<SavingGoal>): SavingGoalsUiState {
        // PLANNED holatini yaratib bo'lmaydi; eski ma'lumotda bo'lsa, faol maqsad sifatida ko'rsatiladi
        val active = allGoals.filter { it.status != GoalStatus.COMPLETED }
        val completed = allGoals.filter { it.status == GoalStatus.COMPLETED }

        val totalSaved = active.sumOf { it.currentAmount }
        val totalTarget = active.sumOf { it.targetAmount }
        val percent = if (totalTarget > 0) ((totalSaved / totalTarget) * 100).toInt().coerceIn(0, 100) else 0

        return SavingGoalsUiState(
            activeCount = active.size,
            completedCount = completed.size,
            totalSaved = totalSaved,
            totalTarget = totalTarget,
            overallPercent = percent,
            activeGoals = active,
            completedGoals = completed
        )
    }

    private fun getSixMonthsAgoTimestamp(): Long {
        val calendar = Calendar.getInstance()
        calendar.add(Calendar.MONTH, -5)
        calendar.set(Calendar.DAY_OF_MONTH, 1)
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        return calendar.timeInMillis
    }
}
