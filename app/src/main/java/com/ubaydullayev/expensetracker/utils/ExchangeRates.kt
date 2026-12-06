package com.ubaydullayev.expensetracker.utils

import com.ubaydullayev.expensetracker.domain.model.AppCurrency

/** Barcha kurslar "1 birlik = necha so'm" ko'rinishida (UZS markaz, pivot). */
object ExchangeRates {

    // Faqat birinchi ochilishda, internet ham saqlangan kurs ham bo'lmaganda ishlatiladi.
    // Markaziy bank kursi, 2026-yil 5-dekabr (taxminiy), haqiqiy kurs yuklangach almashadi.
    private val fallback = mapOf(
        "UZS" to 1.0, "USD" to 12084.47, "EUR" to 13059.69, "GBP" to 15644.55,
        "RUB" to 145.55, "KZT" to 26.36, "TRY" to 237.12
    )

    @Volatile
    private var rates: Map<String, Double> = fallback

    /** Markaziy bank kursi sanasi ("05.12.2026"); null - hali yuklanmagan (taxminiy kurs). */
    @Volatile
    var date: String? = null
        private set

    fun update(newRates: Map<String, Double>, date: String? = null) {
        rates = fallback + newRates // yetishmaydigan valyutani fallback to'ldiradi
        this.date = date
    }

    /** 1 birlik necha so'm (UZS uchun 1). */
    fun rateInUzs(code: String): Double? = rates[code]

    fun convert(amount: Double, from: AppCurrency, to: AppCurrency): Double {
        if (from.code == to.code) return amount
        val fromRate = rates[from.code] ?: return amount
        val toRate = rates[to.code] ?: return amount
        return amount * fromRate / toRate
    }
}