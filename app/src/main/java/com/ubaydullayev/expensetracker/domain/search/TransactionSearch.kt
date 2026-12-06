package com.ubaydullayev.expensetracker.domain.search

import com.ubaydullayev.expensetracker.domain.model.Transaction
import java.util.Calendar

/** Turi bo'yicha filtr ("Filters" chipi). */
enum class SearchType { ALL, INCOME, EXPENSE }

/** Sana bo'yicha filtr. */
enum class SearchPeriod { ALL_TIME, THIS_MONTH, LAST_MONTH, LAST_3_MONTHS, THIS_YEAR }

/**
 * Search ekranidagi filtrlar. Summalar bazadagi (home) valyutada: ekran foydalanuvchi
 * kiritgan qiymatni oldindan aylantirib beradi.
 */
data class SearchFilters(
    val type: SearchType = SearchType.ALL,
    val period: SearchPeriod = SearchPeriod.ALL_TIME,
    val minAmount: Double? = null,
    val maxAmount: Double? = null,
    /** Kategoriya kaliti (bazadagi qiymat), null - hammasi. */
    val category: String? = null,
) {
    val isActive: Boolean
        get() = type != SearchType.ALL || period != SearchPeriod.ALL_TIME ||
            minAmount != null || maxAmount != null || category != null
}

/** Eng ko'p to'lov qilingan joy (do'kon, xizmat, odam). */
data class TopMerchant(
    val name: String,
    val count: Int,
    /** Shu joydagi xarajatlar yig'indisi (musbat). */
    val total: Double,
    /** Eng ko'p uchragan kategoriya - ikonka va izoh uchun. */
    val category: String,
)

/**
 * Tranzaksiyalar bo'yicha qidiruv. Android'ga bog'liq emas: matn, kategoriya nomi va
 * summani ekran o'zi beradi ([labelOf], [amountText]).
 */
object TransactionSearch {

    /**
     * [query] nomi, izohi, kategoriyasi (kalit yoki tarjimasi) yoki summa raqamlarida
     * uchrasa mos keladi. Bo'sh so'rov - faqat filtrlar. Natija yangisi birinchi.
     */
    fun filter(
        transactions: List<Transaction>,
        query: String,
        filters: SearchFilters,
        now: Long,
        labelOf: (String) -> String = { it },
        amountText: (Transaction) -> String = { it.amount.toString() },
    ): List<Transaction> {
        val words = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val range = periodRange(filters.period, now)
        return transactions.filter { t ->
            when (filters.type) {
                SearchType.INCOME -> t.isIncome
                SearchType.EXPENSE -> !t.isIncome
                SearchType.ALL -> true
            } &&
                (range == null || t.timestamp in range) &&
                (filters.minAmount == null || t.amount >= filters.minAmount) &&
                (filters.maxAmount == null || t.amount <= filters.maxAmount) &&
                (filters.category == null || t.category.equals(filters.category, ignoreCase = true)) &&
                (words.isEmpty() || matches(t, words, labelOf, amountText))
        }.sortedByDescending { it.timestamp }
    }

    /** Har bir so'z biror maydonda uchrashi kerak: "kofe 25" - kofe va 25 000 ham. */
    private fun matches(
        t: Transaction,
        words: List<String>,
        labelOf: (String) -> String,
        amountText: (Transaction) -> String,
    ): Boolean {
        val digits = amountText(t).filter(Char::isDigit)
        val haystack = listOf(t.title, t.note, t.category, labelOf(t.category))
            .joinToString(" ") { it.lowercase() }
        return words.all { word ->
            if (word.all(Char::isDigit)) digits.contains(word) || haystack.contains(word)
            else haystack.contains(word)
        }
    }

    /** Ko'p ishlatiladigan kategoriyalar (eng ko'p tranzaksiya), eng ko'pi birinchi. */
    fun popularCategories(transactions: List<Transaction>, limit: Int = 6): List<String> =
        transactions.groupingBy { it.category }.eachCount()
            .entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(limit)
            .map { it.key }

    /**
     * Eng ko'p xarajat qilingan joylar: nomi bo'yicha (katta-kichik harf va bo'shliqlarsiz
     * bir xil deb), tranzaksiyalar soni bo'yicha, teng bo'lsa summasi bo'yicha.
     */
    fun topMerchants(transactions: List<Transaction>, limit: Int = 3): List<TopMerchant> =
        transactions.asSequence()
            .filter { !it.isIncome && it.title.isNotBlank() }
            .groupBy { it.title.trim().lowercase().replace(Regex("\\s+"), " ") }
            .values
            .map { group ->
                TopMerchant(
                    // Eng so'nggi yozilish ko'rinishi ("whole foods" emas, "Whole Foods")
                    name = group.maxBy { it.timestamp }.title.trim(),
                    count = group.size,
                    total = group.sumOf { it.amount },
                    category = group.groupingBy { it.category }.eachCount().maxBy { it.value }.key,
                )
            }
            .sortedWith(compareByDescending<TopMerchant> { it.count }.thenByDescending { it.total })
            .take(limit)

    /** Davr chegaralari (ms, ikkala tomoni ham kiradi); ALL_TIME - null. */
    fun periodRange(period: SearchPeriod, now: Long): LongRange? {
        if (period == SearchPeriod.ALL_TIME) return null
        val start = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val end = Calendar.getInstance().apply { timeInMillis = start.timeInMillis }
        when (period) {
            SearchPeriod.THIS_MONTH -> end.add(Calendar.MONTH, 1)
            SearchPeriod.LAST_MONTH -> start.add(Calendar.MONTH, -1)
            SearchPeriod.LAST_3_MONTHS -> {
                start.add(Calendar.MONTH, -2)
                end.add(Calendar.MONTH, 1)
            }
            SearchPeriod.THIS_YEAR -> {
                start.set(Calendar.MONTH, Calendar.JANUARY)
                end.timeInMillis = start.timeInMillis
                end.add(Calendar.YEAR, 1)
            }
            SearchPeriod.ALL_TIME -> Unit
        }
        return start.timeInMillis until end.timeInMillis
    }
}
