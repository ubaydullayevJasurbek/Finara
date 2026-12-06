package com.ubaydullayev.expensetracker.data.local.prefs

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Oxirgi qidiruv: so'rov va o'shanda nechta natija chiqqani. */
data class RecentSearch(val query: String, val resultCount: Int)

/**
 * Search ekranidagi "So'nggi qidiruvlar": telefonda saqlanadi, ko'pi bilan [MAX_ITEMS] ta,
 * yangisi birinchi. Bir xil so'rov (katta-kichik harfdan qat'i nazar) takrorlanmaydi.
 */
class RecentSearches private constructor(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val _items = MutableStateFlow(read())
    val items: StateFlow<List<RecentSearch>> = _items.asStateFlow()

    fun add(query: String, resultCount: Int) {
        val clean = query.trim().replace(Regex("\\s+"), " ")
        if (clean.isEmpty()) return
        val next = listOf(RecentSearch(clean, resultCount)) +
            _items.value.filterNot { it.query.equals(clean, ignoreCase = true) }
        save(next.take(MAX_ITEMS))
    }

    fun remove(query: String) = save(_items.value.filterNot { it.query == query })

    fun clear() = save(emptyList())

    private fun save(list: List<RecentSearch>) {
        // Qator: "natijalar soni<TAB>so'rov"; so'rovda tab va yangi qator bo'lmaydi (add tozalaydi)
        prefs.edit { putString(KEY_ITEMS, list.joinToString("\n") { "${it.resultCount}\t${it.query}" }) }
        _items.value = list
    }

    private fun read(): List<RecentSearch> =
        prefs.getString(KEY_ITEMS, null).orEmpty().lines().mapNotNull { line ->
            val tab = line.indexOf('\t')
            if (tab <= 0) return@mapNotNull null
            val count = line.substring(0, tab).toIntOrNull() ?: return@mapNotNull null
            RecentSearch(line.substring(tab + 1), count)
        }

    companion object {
        private const val PREFS = "search"
        private const val KEY_ITEMS = "recent"
        const val MAX_ITEMS = 5

        @Volatile
        private var instance: RecentSearches? = null

        fun getInstance(context: Context): RecentSearches =
            instance ?: synchronized(this) { instance ?: RecentSearches(context).also { instance = it } }
    }
}
