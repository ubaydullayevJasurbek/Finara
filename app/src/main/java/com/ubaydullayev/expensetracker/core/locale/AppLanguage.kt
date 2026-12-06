package com.ubaydullayev.expensetracker.core.locale

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import java.util.Locale

/**
 * Ilova tili: o'zbek (lotin), rus yoki ingliz.
 *
 * AppCompat'ning per-app til API'si ishlatiladi: tanlov tizim tomonidan saqlanadi
 * (Android 13+ da telefon sozlamalaridagi "Ilova tili" bilan bir xil, eskilarida AndroidX
 * AppLocalesMetadataHolderService orqali) va Activity o'zi qayta yaratiladi.
 * Foydalanuvchi hali tanlamagan bo'lsa, telefon tili ishlatiladi: o'zbek yoki rus tilidagi
 * telefonda ilova birinchi ekrandanoq shu tilda ochiladi.
 */
enum class AppLanguage(val tag: String, val nativeName: String) {
    UZBEK("uz", "Oʻzbekcha"),
    RUSSIAN("ru", "Русский"),
    ENGLISH("en", "English");

    companion object {
        /** Hozir ko'rinayotgan til (tanlangan yoki telefon tili). */
        fun current(): AppLanguage {
            val chosen = AppCompatDelegate.getApplicationLocales()
            val language = if (!chosen.isEmpty) chosen[0]?.language else Locale.getDefault().language
            return fromTag(language)
        }

        /** Foydalanuvchi tilni o'zi tanlaganmi (aks holda telefon tili ishlayapti). */
        fun isChosen(): Boolean = !AppCompatDelegate.getApplicationLocales().isEmpty

        fun fromTag(tag: String?): AppLanguage = entries.firstOrNull { it.tag == tag } ?: ENGLISH

        /** Tilni o'rnatadi. Til o'zgarsa, ochiq Activity'lar yangi tilda qayta yaratiladi. */
        fun apply(language: AppLanguage) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(language.tag))
        }
    }
}
