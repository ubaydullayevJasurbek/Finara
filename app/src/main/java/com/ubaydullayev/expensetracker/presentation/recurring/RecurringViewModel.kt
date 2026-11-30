package com.ubaydullayev.expensetracker.presentation.recurring

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.ubaydullayev.expensetracker.domain.model.RecurringSchedule
import com.ubaydullayev.expensetracker.domain.model.UpcomingBill
import com.ubaydullayev.expensetracker.domain.repository.RecurringBillRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class RecurringUiState(
    val active: List<UpcomingBill> = emptyList(),
    val paused: List<UpcomingBill> = emptyList(),
    val monthlyTotal: Double = 0.0,
    /** 7 kun ichida (muddati o'tganlar ham) to'lanishi kerak bo'lgan summa. */
    val dueThisWeek: Double = 0.0,
    val loaded: Boolean = false,
) {
    val next: UpcomingBill? get() = active.firstOrNull()
    val isEmpty: Boolean get() = active.isEmpty() && paused.isEmpty()
}

class RecurringViewModel(repository: RecurringBillRepository) : ViewModel() {

    val uiState: StateFlow<RecurringUiState> = repository.getAll()
        .map { bills ->
            val now = System.currentTimeMillis()
            val active = RecurringSchedule.upcoming(bills, now)
            RecurringUiState(
                active = active,
                paused = bills.filter { it.isPaused }
                    .sortedBy { it.title.lowercase() }
                    .map { UpcomingBill(it, RecurringSchedule.daysUntil(it.nextDue, now)) },
                monthlyTotal = RecurringSchedule.monthlyTotal(bills),
                dueThisWeek = active.filter { it.daysUntil <= DUE_SOON_DAYS }.sumOf { it.bill.amount },
                loaded = true,
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), RecurringUiState())

    private companion object {
        const val DUE_SOON_DAYS = 7
    }
}

class RecurringViewModelFactory(
    private val repository: RecurringBillRepository,
) : ViewModelProvider.Factory {

    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(RecurringViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return RecurringViewModel(repository) as T
        }
        throw IllegalArgumentException("Noma'lum ViewModel klassi")
    }
}
