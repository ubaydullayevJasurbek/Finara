package com.ubaydullayev.expensetracker.presentation.analytics

import androidx.core.graphics.toColorInt
import com.ubaydullayev.expensetracker.domain.model.AnalyticsCalculator
import com.ubaydullayev.expensetracker.utils.TransactionCategory

/**
 * Grafiklar uchun kategoriya ranglari. CategoryStyleProvider'dagi ranglar ikonka uchun va
 * ba'zilari takrorlanadi (Housing va Travel bir xil ko'k), donutda esa har bo'lak ajralib turishi kerak.
 */
object CategoryChartColors {

    private val known = mapOf(
        TransactionCategory.GROCERIES to "#F79009",
        TransactionCategory.TRANSPORT to "#7A5AF8",
        TransactionCategory.SHOPPING to "#F04438",
        TransactionCategory.ENTERTAINMENT to "#EE46BC",
        TransactionCategory.MUSIC to "#16B364",
        TransactionCategory.TRAVEL to "#0BA5EC",
        TransactionCategory.HOUSING to "#004E72",
        TransactionCategory.INSURANCE to "#15B79E",
        TransactionCategory.SOFTWARE to "#6172F3",
        AnalyticsCalculator.OTHER to "#98A2B3",
    ).mapValues { it.value.toColorInt() }

    /** Foydalanuvchi qo'shgan kategoriyalar uchun: nomiga qarab doim bir xil rang. */
    private val fallback = listOf("#2E90FA", "#D444F1", "#66C61C", "#FB6514", "#875BF7", "#06AED4")
        .map { it.toColorInt() }

    fun colorOf(category: String): Int =
        known[category] ?: fallback[Math.floorMod(category.hashCode(), fallback.size)]
}
