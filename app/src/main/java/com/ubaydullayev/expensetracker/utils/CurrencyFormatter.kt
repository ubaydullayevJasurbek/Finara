package com.ubaydullayev.expensetracker.utils

import com.ubaydullayev.expensetracker.domain.model.AppCurrency
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

object CurrencyFormatter {

    /** Profile'da tanlangan, ekranda ko'rinadigan valyuta */
    @Volatile var current: AppCurrency = AppCurrency.USD

    /** So'm belgisi foydalanuvchi tilida: "so'm" / "soʻm" / "сум" (AppText.init o'rnatadi). */
    @Volatile var uzsSymbol: String = "so'm"

    /** Valyuta belgisi ekranda (so'm tilga qarab yoziladi). */
    fun symbolOf(currency: AppCurrency): String = if (currency.code == "UZS") uzsSymbol else currency.symbol

    /** Bazadagi raqamlar saqlangan valyuta */
    @Volatile var home: AppCurrency = AppCurrency.USD

    /** Bazadagi (home) summani ko'rinish valyutasida chiroyli matnga aylantiradi */
    fun format(amountInHome: Double): String {
        val converted = ExchangeRates.convert(amountInHome, home, current)
        val rounded = BigDecimal(converted).setScale(current.decimals, RoundingMode.HALF_UP).toDouble()

        // Bo'shliq bilan ajratiladigan valyutalarda bo'linmaydigan bo'shliq (U+00A0): summa
        // hech qachon ikki qatorga bo'linmaydi ("12 450" / "000 soʻm" bo'lib qolmaydi).
        val symbols = DecimalFormatSymbols(Locale.US).apply {
            groupingSeparator = if (current.groupingSeparator == ' ') NBSP else current.groupingSeparator
        }
        val pattern = if (current.decimals == 0 || rounded % 1.0 == 0.0) "#,##0" else "#,##0.00"
        // Minus belgisi valyuta belgisidan oldin turadi: "-$100", "-1 250 so'm" ("$-100" emas)
        val minus = if (rounded < 0) "-" else ""
        val number = DecimalFormat(pattern, symbols).format(kotlin.math.abs(rounded))

        val symbol = symbolOf(current)
        return if (current.symbolAfter) "$minus$number$NBSP$symbol" else "$minus$symbol$number"
    }

    private const val NBSP = '\u00A0'

    /** Foydalanuvchi ko'rinish valyutasida kiritgan summani bazaga (home) o'giradi */
    fun toHome(inputInCurrent: Double): Double =
        ExchangeRates.convert(inputInCurrent, current, home)

    /** Bazadagi summani ko'rinish valyutasidagi raqamga o'giradi (matnsiz) */
    fun fromHome(amountInHome: Double): Double =
        ExchangeRates.convert(amountInHome, home, current)
}

/** Ilova bo'ylab yagona pul formatlash nuqtasi — valyuta belgisini o'zi qo'shadi, tashqarida "$" yozilmasin. */
fun formatAmount(amount: Double): String = CurrencyFormatter.format(amount)
