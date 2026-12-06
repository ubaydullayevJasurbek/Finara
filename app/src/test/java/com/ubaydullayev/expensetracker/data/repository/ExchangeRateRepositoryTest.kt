package com.ubaydullayev.expensetracker.data.repository

import com.ubaydullayev.expensetracker.data.remote.CbuRateDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExchangeRateRepositoryTest {

    private fun dto(code: String?, rate: String?, nominal: String? = "1", date: String? = "05.12.2026") =
        CbuRateDto(code = code, nominal = nominal, rate = rate, date = date)

    @Test
    fun `keeps only supported currencies`() {
        val parsed = ExchangeRateRepository.parse(
            listOf(dto("USD", "12084.47"), dto("EUR", "13059.69"), dto("AED", "3290.12"))
        )
        assertEquals(setOf("USD", "EUR"), parsed.rates.keys)
        assertEquals(12084.47, parsed.rates.getValue("USD"), 0.0001)
        assertEquals("05.12.2026", parsed.date)
    }

    @Test
    fun `divides the rate by the nominal`() {
        // Markaziy bank ba'zi valyutalarni 10 yoki 100 birlik uchun beradi
        val parsed = ExchangeRateRepository.parse(listOf(dto("KZT", "263.6", nominal = "10")))
        assertEquals(26.36, parsed.rates.getValue("KZT"), 0.0001)
    }

    @Test
    fun `skips broken rows instead of failing`() {
        val parsed = ExchangeRateRepository.parse(
            listOf(dto("USD", "abc"), dto(null, "1"), dto("EUR", "0"), dto("RUB", "145,55"))
        )
        assertEquals(setOf("RUB"), parsed.rates.keys)
        assertEquals(145.55, parsed.rates.getValue("RUB"), 0.0001)
    }

    @Test
    fun `empty answer gives no rates and no date`() {
        val parsed = ExchangeRateRepository.parse(emptyList())
        assertTrue(parsed.rates.isEmpty())
        assertNull(parsed.date)
    }

    @Test
    fun `cache text round trip`() {
        val rates = mapOf("USD" to 12084.47, "RUB" to 145.55)
        assertEquals(rates, ExchangeRateRepository.decode(ExchangeRateRepository.encode(rates)))
    }

    @Test
    fun `decoding ignores damaged parts`() {
        val decoded = ExchangeRateRepository.decode("USD=12084.47;garbage;EUR=x")
        assertEquals(mapOf("USD" to 12084.47), decoded)
        assertFalse(decoded.containsKey("EUR"))
    }
}
