package com.ubaydullayev.expensetracker.presentation.analytics

import androidx.lifecycle.SavedStateHandle

import javax.inject.Inject

import dagger.hilt.android.lifecycle.HiltViewModel

import androidx.lifecycle.ViewModel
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
@HiltViewModel
class AnalyticsViewModel @Inject constructor(
    transactionRepository: TransactionRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    /**
     * 0 = joriy oy, -1 = o'tgan oy... Kelajak oylarga o'tilmaydi.
     * Boshlang'ich oy navigatsiya argumentidan ("monthOffset"): Hilt fragment argumentlarini
     * SavedStateHandle'ga o'zi qo'yadi.
     */
    private val _monthOffset = MutableStateFlow((savedStateHandle.get<Int>(ARG_MONTH_OFFSET) ?: 0).coerceAtMost(0))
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

    private companion object {
        const val ARG_MONTH_OFFSET = "monthOffset"
    }
}
