package com.ubaydullayev.expensetracker.utils

import android.content.Context
import com.ubaydullayev.expensetracker.R
import com.ubaydullayev.expensetracker.core.locale.AppText

/**
 * Kategoriya nomini foydalanuvchi tilida ko'rsatish.
 *
 * Bazada standart kategoriyalar inglizcha kalit bilan saqlanadi ([TransactionCategory],
 * maqsad kategoriyalari) - ular o'zgarmaydi, shuning uchun til almashganda ma'lumot
 * buzilmaydi. Ekranda esa shu kalit tarjima qilinadi. Foydalanuvchi o'zi qo'shgan
 * kategoriya qanday yozilgan bo'lsa, shunday ko'rinadi.
 */
object CategoryLabels {

    private val LABELS: Map<String, Int> = mapOf(
        TransactionCategory.INCOME to R.string.cat_income,
        TransactionCategory.GROCERIES to R.string.cat_groceries,
        TransactionCategory.TRANSPORT to R.string.cat_transport,
        TransactionCategory.SHOPPING to R.string.cat_shopping,
        TransactionCategory.ENTERTAINMENT to R.string.cat_entertainment,
        TransactionCategory.MUSIC to R.string.cat_music,
        TransactionCategory.TRAVEL to R.string.cat_travel,
        TransactionCategory.HOUSING to R.string.cat_housing,
        TransactionCategory.INSURANCE to R.string.cat_insurance,
        TransactionCategory.SOFTWARE to R.string.cat_software,
        // Jamg'arma maqsadlari (CreateGoalSheet)
        "Safety" to R.string.cat_safety,
        "Tech" to R.string.cat_tech,
        "Home" to R.string.cat_home,
        "Education" to R.string.cat_education,
        "Other" to R.string.cat_other,
    )

    fun of(context: Context, key: String): String =
        LABELS.entries.firstOrNull { it.key.equals(key, ignoreCase = true) }
            ?.let { context.getString(it.value) }
            ?: key

    /** ViewModel kabi context'siz joylar uchun (ilova tilida). */
    fun of(key: String): String = of(AppText.context(), key)
}
