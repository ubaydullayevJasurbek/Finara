package com.ubaydullayev.expensetracker.core.locale

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.ConfigurationCompat
import com.ubaydullayev.expensetracker.R
import com.ubaydullayev.expensetracker.utils.CurrencyFormatter
import java.util.Locale

/**
 * Ekrandan tashqaridagi kod (ViewModel, sana formatlash, bildirishnomalar) uchun ilova
 * tilidagi matnlar.
 *
 * Android 12 va eskilarida AppCompat tanlangan tilni faqat Activity'larga qo'llaydi,
 * Application context esa telefon tilida qoladi. Shuning uchun bu yerda tanlangan til
 * bilan alohida context yaratamiz va Locale.getDefault() ni ham shu tilga qo'yamiz
 * (sana va oy nomlari to'g'ri tilda chiqishi uchun).
 *
 * App.onCreate va har bir MainActivity.onCreate da [init] chaqiriladi.
 */
object AppText {

    @Volatile
    private var context: Context? = null

    fun init(context: Context) {
        val localized = wrap(context.applicationContext)
        this.context = localized
        ConfigurationCompat.getLocales(localized.resources.configuration)[0]?.let { Locale.setDefault(it) }
        CurrencyFormatter.uzsSymbol = localized.getString(R.string.currency_uzs_symbol)
    }

    /** Tanlangan til bilan context (tanlanmagan bo'lsa - o'zi). */
    fun wrap(context: Context): Context {
        val locales = AppCompatDelegate.getApplicationLocales()
        if (locales.isEmpty) return context
        val config = Configuration(context.resources.configuration)
        ConfigurationCompat.setLocales(config, locales)
        return context.createConfigurationContext(config)
    }

    fun get(@StringRes id: Int, vararg args: Any): String = requireContext().getString(id, *args)

    fun plural(@PluralsRes id: Int, count: Int, vararg args: Any): String =
        requireContext().resources.getQuantityString(id, count, *args)

    /** Ilova tilidagi context (ViewModel va utils uchun). */
    fun context(): Context = requireContext()

    private fun requireContext(): Context =
        context ?: error("AppText.init() must be called in Application.onCreate")
}
