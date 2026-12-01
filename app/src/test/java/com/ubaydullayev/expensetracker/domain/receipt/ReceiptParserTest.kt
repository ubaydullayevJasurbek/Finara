package com.ubaydullayev.expensetracker.domain.receipt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class ReceiptParserTest {

    private val tz = TimeZone.getTimeZone("Asia/Tashkent")
    private val now = day(2026, Calendar.DECEMBER, 1)

    private fun day(y: Int, m: Int, d: Int): Long =
        Calendar.getInstance(tz).apply { clear(); set(y, m, d) }.timeInMillis

    @Test
    fun `uzbek supermarket receipt`() {
        val text = """
            "KORZINKA" MChJ
            Toshkent sh., Chilonzor 9
            STIR: 302345678
            Sana: 28.11.2026 18:42
            Non 2 x 4 000,00   8 000,00
            Sut 1 x 13 500,00  13 500,00
            QQS 12%            2 310,00
            JAMI:            21 500,00
            Naqd             50 000,00
            Qaytim           28 500,00
            Chek № 000123
        """.trimIndent()
        val r = ReceiptParser.parse(text, now, tz)
        assertEquals(21500.0, r.amount!!, 0.001)
        assertEquals("Korzinka", r.merchant)
        assertEquals(day(2026, Calendar.NOVEMBER, 28), r.date)
    }

    @Test
    fun `total on the next line after the keyword`() {
        val text = "Makro\nJami to'lov:\n145 900.00 so'm\nRahmat!"
        assertEquals(145900.0, ReceiptParser.parse(text, now, tz).amount!!, 0.001)
    }

    @Test
    fun `english receipt with dot decimals and comma grouping`() {
        val text = """
            Starbucks Coffee
            2026-11-30 09:12
            Latte            5.40
            Muffin           3.25
            Subtotal         8.65
            Tax              0.78
            TOTAL            9.43
            VISA **** 4412   9.43
        """.trimIndent()
        val r = ReceiptParser.parse(text, now, tz)
        assertEquals(9.43, r.amount!!, 0.0001)
        assertEquals("Starbucks Coffee", r.merchant)
        assertEquals(day(2026, Calendar.NOVEMBER, 30), r.date)
    }

    @Test
    fun `russian keywords`() {
        val text = "ООО «Ташкент Маркет»\nИТОГО К ОПЛАТЕ =1 250 000,50\nДата 05.11.26"
        val r = ReceiptParser.parse(text, now, tz)
        assertEquals(1_250_000.5, r.amount!!, 0.001)
        assertEquals("Ташкент Маркет", r.merchant)
        assertEquals(day(2026, Calendar.NOVEMBER, 5), r.date)
    }

    @Test
    fun `falls back to the biggest money amount and ignores ids and phones`() {
        val text = """
            Evos
            Tel: +998 71 200 00 00
            INN 305678123
            Lavash      28 000
            Cola        12 000
            Card **** 1234
            40 000
        """.trimIndent()
        assertEquals(40000.0, ReceiptParser.parse(text, now, tz).amount!!, 0.001)
    }

    @Test
    fun `subtotal and change are not the total`() {
        val text = "Subtotal 100.00\nTotal 112.00\nChange 8.00"
        assertEquals(112.0, ReceiptParser.findTotal(text.lines())!!, 0.001)
    }

    @Test
    fun `number formats`() {
        assertEquals(125000.0, ReceiptParser.parseNumber("125 000")!!, 0.0)
        assertEquals(125000.0, ReceiptParser.parseNumber("125.000")!!, 0.0)
        assertEquals(125000.5, ReceiptParser.parseNumber("125,000.50")!!, 0.0)
        assertEquals(125000.5, ReceiptParser.parseNumber("125.000,50")!!, 0.0)
        assertEquals(12.5, ReceiptParser.parseNumber("12,5")!!, 0.0)
        assertEquals(1250000.0, ReceiptParser.parseNumber("1,250,000")!!, 0.0)
        assertNull(ReceiptParser.parseNumber("302345678901"))
    }

    @Test
    fun `time of day is not read as money`() {
        assertTrue(ReceiptParser.amountsIn("18:42", requireMoneyShape = true).isEmpty())
    }

    @Test
    fun `future and very old dates are ignored`() {
        assertNull(ReceiptParser.findDate(listOf("Muddati: 01.01.2030"), now, tz))
        assertNull(ReceiptParser.findDate(listOf("12.03.2019"), now, tz))
        assertNull(ReceiptParser.findDate(listOf("31.02.2026"), now, tz))
    }

    @Test
    fun `merchant skips header noise`() {
        val text = "XUSH KELIBSIZ!\nSAVDO CHEKI\nCAFE \"BON\"\nJami 30 000,00"
        assertEquals("Cafe Bon", ReceiptParser.parse(text, now, tz).merchant)
    }

    @Test
    fun `nothing readable gives empty result`() {
        assertTrue(ReceiptParser.parse("~~ ## ..", now, tz).isEmpty)
    }
}
