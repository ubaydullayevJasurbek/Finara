package com.ubaydullayev.expensetracker.app

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import com.ubaydullayev.expensetracker.core.notify.FinaraNotifier
import com.ubaydullayev.expensetracker.core.notify.ReminderScheduler
import androidx.appcompat.app.AppCompatDelegate
import com.ubaydullayev.expensetracker.data.local.prefs.UserPreferences
import com.ubaydullayev.expensetracker.core.locale.AppText
import com.ubaydullayev.expensetracker.data.repository.ExchangeRateRepository

/**
 * Application entry point.
 *
 * The whole UI is designed for a light surface only (no dark palette exists yet). We pin the app to
 * [androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO] so that neither the system Dark Mode setting nor an OEM
 * "auto dark" feature (e.g. Samsung) swaps in night resources or inverts our colors on device.
 * This is the runtime counterpart to the Light-only theme and `android:forceDarkAllowed=false`.
 */
@HiltAndroidApp
class App : Application() {

    /** Hilt super.onCreate() ichida to'ldiradi. */
    @Inject
    lateinit var exchangeRates: ExchangeRateRepository

    override fun onCreate() {
        super.onCreate()
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
        // Ekrandan tashqaridagi matnlar va sanalar uchun ilova tili (AppText)
        AppText.init(this)
        // Saqlangan valyutani CurrencyFormatter.current ga yuklaydi (UserPreferences init ichida)
        UserPreferences.getInstance(this)
        // Oxirgi saqlangan Markaziy bank kurslari (internetsiz ham darhol)
        exchangeRates.loadCached()
        // Bildirishnoma kanallari va kechki tekshiruv signali (sozlamalarga qarab)
        FinaraNotifier.createChannels(this)
        ReminderScheduler.sync(this)
    }
}