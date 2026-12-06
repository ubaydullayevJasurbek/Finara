package com.ubaydullayev.expensetracker.presentation.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.ubaydullayev.expensetracker.data.local.prefs.RecentSearch
import com.ubaydullayev.expensetracker.data.local.prefs.RecentSearches
import com.ubaydullayev.expensetracker.domain.model.Transaction
import com.ubaydullayev.expensetracker.domain.repository.TransactionRepository
import com.ubaydullayev.expensetracker.domain.search.SearchFilters
import com.ubaydullayev.expensetracker.domain.search.TopMerchant
import com.ubaydullayev.expensetracker.domain.search.TransactionSearch
import com.ubaydullayev.expensetracker.presentation.transaction.TransactionListItem
import com.ubaydullayev.expensetracker.utils.CategoryLabels
import com.ubaydullayev.expensetracker.utils.CurrencyFormatter
import com.ubaydullayev.expensetracker.utils.TransactionGrouper
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn

/** Search ekrani holati. [results] null - so'rov va filtr yo'q: tavsiyalar ko'rsatiladi. */
data class SearchUiState(
    val loaded: Boolean = false,
    val hasTransactions: Boolean = false,
    val results: List<TransactionListItem>? = null,
    val resultCount: Int = 0,
    val recent: List<RecentSearch> = emptyList(),
    val popularCategories: List<String> = emptyList(),
    val topMerchants: List<TopMerchant> = emptyList(),
)

@OptIn(FlowPreview::class)
class SearchViewModel(
    repository: TransactionRepository,
    private val recentSearches: RecentSearches,
) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _filters = MutableStateFlow(SearchFilters())
    val filters: StateFlow<SearchFilters> = _filters.asStateFlow()

    /** Har harfda emas: yozish to'xtagach 150 ms dan keyin qidiriladi. */
    private val debouncedQuery = _query
        .debounce(QUERY_DEBOUNCE_MS)
        .onStart { emit(_query.value) }
        .distinctUntilChanged()

    val state: StateFlow<SearchUiState> = combine(
        repository.getAllTransactions(),
        debouncedQuery,
        _filters,
        recentSearches.items,
    ) { all, query, filters, recent ->
        val searching = query.isNotBlank() || filters.isActive
        val found = if (searching) search(all, query, filters) else emptyList()
        SearchUiState(
            loaded = true,
            hasTransactions = all.isNotEmpty(),
            results = if (searching) TransactionGrouper.groupByDay(found) else null,
            resultCount = found.size,
            recent = recent,
            popularCategories = TransactionSearch.popularCategories(all),
            topMerchants = TransactionSearch.topMerchants(all),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SearchUiState())

    private fun search(all: List<Transaction>, query: String, filters: SearchFilters) =
        TransactionSearch.filter(
            transactions = all,
            query = query,
            filters = filters,
            now = System.currentTimeMillis(),
            labelOf = CategoryLabels::of,
            amountText = { CurrencyFormatter.format(it.amount) },
        )

    fun setQuery(text: String) {
        _query.value = text
    }

    fun setFilters(filters: SearchFilters) {
        _filters.value = filters
    }

    fun resetFilters() {
        _filters.value = SearchFilters()
    }

    /** Foydalanuvchi qidiruvni tugatdi (klaviatura "Qidirish" yoki natijani ochdi). */
    fun rememberQuery() {
        val text = _query.value
        if (text.isBlank()) return
        recentSearches.add(text, state.value.resultCount)
    }

    fun removeRecent(query: String) = recentSearches.remove(query)

    fun clearRecent() = recentSearches.clear()

    class Factory(
        private val repository: TransactionRepository,
        private val recentSearches: RecentSearches,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            SearchViewModel(repository, recentSearches) as T
    }

    private companion object {
        const val QUERY_DEBOUNCE_MS = 150L
    }
}
