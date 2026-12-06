package com.ubaydullayev.expensetracker.data.repository

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import com.ubaydullayev.expensetracker.data.remote.CbuApi
import com.ubaydullayev.expensetracker.data.remote.CbuRateDto
import com.ubaydullayev.expensetracker.domain.model.AppCurrency
import com.ubaydullayev.expensetracker.utils.ExchangeRates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Markaziy bank kurslari: yuklash, telefonda saqlash va [ExchangeRates] ga berish.
 *
 * - Ilova ochilganda oxirgi saqlangan kurslar darhol ishlatiladi (internetsiz ham).
 * - Kurslar 6 soatdan eski bo'lsa, fonda yangisi yuklanadi. Internet bo'lmasa, eskisi qoladi.
 *
 * API Hilt orqali keladi (NetworkModule), testlarda soxta API berish mumkin.
 */
@Singleton
class ExchangeRateRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val api: CbuApi,
) {

    /** App.onCreate: saqlangan kurslar (bo'lsa). */
    fun loadCached() {
        val prefs = prefs()
        val rates = decode(prefs.getString(KEY_RATES, null) ?: return)
        if (rates.isNotEmpty()) ExchangeRates.update(rates, prefs.getString(KEY_DATE, null))
    }

    /** Kurslar eskirgan bo'lsa, yangisini yuklaydi. Xato bo'lsa jim qoladi (eski kurs ishlaydi). */
    suspend fun refreshIfStale() = withContext(Dispatchers.IO) {
        val prefs = prefs()
        val age = System.currentTimeMillis() - prefs.getLong(KEY_FETCHED_AT, 0L)
        if (age in 0 until MAX_AGE_MS) return@withContext
        try {
            val parsed = parse(api.latestRates())
            if (parsed.rates.isEmpty()) return@withContext
            prefs.edit {
                putString(KEY_RATES, encode(parsed.rates))
                putString(KEY_DATE, parsed.date)
                putLong(KEY_FETCHED_AT, System.currentTimeMillis())
            }
            ExchangeRates.update(parsed.rates, parsed.date)
        } catch (e: Exception) {
            // Internet yo'q, sayt ishlamayapti yoki javob o'zgargan: saqlangan kurs bilan davom etamiz
            Log.w(TAG, "Could not refresh rates", e)
        }
    }

    private fun prefs() = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    data class Parsed(val rates: Map<String, Double>, val date: String?)

    companion object {
        private const val TAG = "ExchangeRates"
        private const val PREFS = "exchange_rates"
        private const val KEY_RATES = "rates"          // "USD=12084.47;EUR=13059.69"
        private const val KEY_DATE = "date"            // Markaziy bank sanasi, "05.12.2026"
        private const val KEY_FETCHED_AT = "fetched_at"
        private const val MAX_AGE_MS = 6 * 60 * 60 * 1000L

        /** Faqat ilova qo'llaydigan valyutalar; "1 birlik = necha so'm" ko'rinishiga keltiriladi. */
        internal fun parse(items: List<CbuRateDto>): Parsed {
            val supported = AppCurrency.ALL.map { it.code }.toSet()
            val rates = items.mapNotNull { dto ->
                val code = dto.code?.trim()?.uppercase() ?: return@mapNotNull null
                if (code !in supported) return@mapNotNull null
                val rate = dto.rate?.trim()?.replace(',', '.')?.toDoubleOrNull() ?: return@mapNotNull null
                val nominal = dto.nominal?.trim()?.toDoubleOrNull()?.takeIf { it > 0 } ?: 1.0
                if (rate <= 0) return@mapNotNull null
                code to rate / nominal
            }.toMap()
            return Parsed(rates, items.firstNotNullOfOrNull { it.date?.trim()?.takeIf(String::isNotEmpty) })
        }

        internal fun encode(rates: Map<String, Double>): String =
            rates.entries.joinToString(";") { "${it.key}=${it.value}" }

        internal fun decode(text: String): Map<String, Double> =
            text.split(';').mapNotNull { part ->
                val (code, value) = part.split('=').takeIf { it.size == 2 } ?: return@mapNotNull null
                value.toDoubleOrNull()?.let { code to it }
            }.toMap()
    }
}
