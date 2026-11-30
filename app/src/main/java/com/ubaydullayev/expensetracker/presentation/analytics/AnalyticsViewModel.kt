package com.ubaydullayev.expensetracker.presentation.analytics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.ubaydullayev.expensetracker.domain.model.AnalyticsCalculator
import com.ubaydullayev.expensetracker.domain.model.MonthAnalytics
import com.ubaydullayev.expensetracker.domain.repository.TransactionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

/**
 * Analytics: tanlangan oy bo'yicha hisobot. Hisob-kitob [AnalyticsCalculator]da,
 * bu yerda faqat oy tanlovi va ma'lumot oqimi.
 */
class AnalyticsViewModel(
    transactionRepository: TransactionRepository,
    initialMonthOffset: Int,
) : ViewModel() {

    /** 0 = joriy oy, -1 = o'tgan oy... Kelajak oylarga o'tilmaydi. */
    private val _monthOffset = MutableStateFlow(initialMonthOffset.coerceAtMost(0))
    val monthOffset: StateFlow<Int> = _monthOffset.asStateFlow()

    /** null - ma'lumot hali yuklanmagan. */
    val analytics: StateFlow<MonthAnalytics?> =
        combine(transactionRepository.getAllTransactions(), _monthOffset) { transactions, offset ->
            AnalyticsCalculator.calculate(transactions, offset)
        }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun previousMonth() {
        _monthOffset.value -= 1
    }

    fun nextMonth() {
        if (_monthOffset.value < 0) _monthOffset.value += 1
    }

    fun selectMonth(offset: Int) {
        _monthOffset.value = offset.coerceAtMost(0)
    }
}

class AnalyticsViewModelFactory(
    private val transactionRepository: TransactionRepository,
    private val initialMonthOffset: Int,
) : ViewModelProvider.Factory {

    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(AnalyticsViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return AnalyticsViewModel(transactionRepository, initialMonthOffset) as T
        }
        throw IllegalArgumentException("Noma'lum ViewModel klassi")
    }
}
