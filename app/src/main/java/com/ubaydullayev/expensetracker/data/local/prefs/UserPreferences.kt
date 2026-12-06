package com.ubaydullayev.expensetracker.data.local.prefs

import android.content.Context
import androidx.core.content.edit
import com.ubaydullayev.expensetracker.domain.model.AppCurrency
import com.ubaydullayev.expensetracker.domain.model.UserProfile
import com.ubaydullayev.expensetracker.utils.CurrencyFormatter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class UserPreferences(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("user_prefs", Context.MODE_PRIVATE)

    private val _profile = MutableStateFlow(readProfile())
    val profile: StateFlow<UserProfile> = _profile.asStateFlow()

    private val _currencyCode = MutableStateFlow(prefs.getString(KEY_CURRENCY, DEFAULT_CURRENCY) ?: DEFAULT_CURRENCY)
    val currencyCode: StateFlow<String> = _currencyCode.asStateFlow()

    private val _hideBalanceOnStart = MutableStateFlow(prefs.getBoolean(KEY_HIDE_BALANCE, false))
    val hideBalanceOnStart: StateFlow<Boolean> = _hideBalanceOnStart.asStateFlow()

    /** Budjet, to'lov va maqsad ogohlantirishlari (ilova ichida va telefonda). */
    private val _spendingAlerts = MutableStateFlow(prefs.getBoolean(KEY_SPENDING_ALERTS, true))
    val spendingAlerts: StateFlow<Boolean> = _spendingAlerts.asStateFlow()

    /** Har kuni 20:00 da: bugun hech narsa kiritilmagan bo'lsa eslatma. */
    private val _dailyReminder = MutableStateFlow(prefs.getBoolean(KEY_DAILY_REMINDER, true))
    val dailyReminder: StateFlow<Boolean> = _dailyReminder.asStateFlow()

    /** Home'dagi "Boshlash" kartasi foydalanuvchi tomonidan yopilganmi. */
    private val _gettingStartedHidden = MutableStateFlow(prefs.getBoolean(KEY_GETTING_STARTED_HIDDEN, false))
    val gettingStartedHidden: StateFlow<Boolean> = _gettingStartedHidden.asStateFlow()

    /** Ilova qulfi (barmoq izi / telefon PIN-kodi) yoqilganmi. */
    private val _appLockEnabled = MutableStateFlow(prefs.getBoolean(KEY_APP_LOCK, false))
    val appLockEnabled: StateFlow<Boolean> = _appLockEnabled.asStateFlow()

    fun setAppLockEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_APP_LOCK, enabled) }
        _appLockEnabled.value = enabled
    }

    /** Birinchi sozlash (til va valyuta) o'tilganmi. */
    val setupDone: Boolean
        get() = prefs.getBoolean(KEY_SETUP_DONE, false)

    fun setSetupDone() = prefs.edit { putBoolean(KEY_SETUP_DONE, true) }

    /** Valyutani foydalanuvchi o'zi tanlaganmi (aks holda standart qiymat ishlayapti). */
    val hasChosenCurrency: Boolean
        get() = prefs.contains(KEY_CURRENCY)

    /** Android 13+ bildirishnoma ruxsati bir marta avtomatik so'raladi. */
    val notificationPermissionAsked: Boolean
        get() = prefs.getBoolean(KEY_NOTIF_PERMISSION_ASKED, false)

    /** Qurilmadagi ma'lumotlar egasining Firebase UID'i (null - hali belgilanmagan). */
    val ownerUid: String?
        get() = prefs.getString(KEY_OWNER_UID, null)

    /** "Remember me": false bo'lsa, keyingi ishga tushishda Login so'raladi. */
    val rememberSession: Boolean
        get() = prefs.getBoolean(KEY_REMEMBER, true)

    /**
     * Bazadagi summalar saqlanadigan valyuta. Ilk versiyalarda doim USD edi (shu sababli
     * standart qiymat USD). Yangi foydalanuvchida birinchi sozlashda tanlangan valyuta
     * bo'ladi: so'mda yuritilgan hisob kurs o'zgarganda o'zgarib ketmaydi.
     */
    val homeCurrencyCode: String
        get() = prefs.getString(KEY_HOME_CURRENCY, LEGACY_HOME_CURRENCY) ?: LEGACY_HOME_CURRENCY

    fun setHomeCurrency(code: String) {
        prefs.edit { putString(KEY_HOME_CURRENCY, code) }
        CurrencyFormatter.home = AppCurrency.fromCode(code)
    }

    init {
        CurrencyFormatter.current = AppCurrency.fromCode(_currencyCode.value)
        CurrencyFormatter.home = AppCurrency.fromCode(homeCurrencyCode)
    }

    fun updateProfile(name: String, email: String) {
        prefs.edit { putString(KEY_NAME, name).putString(KEY_EMAIL, email) }
        _profile.value = UserProfile(name, email)
    }

    fun setCurrencyCode(code: String) {
        prefs.edit { putString(KEY_CURRENCY, code) }
        CurrencyFormatter.current = AppCurrency.fromCode(code)
        _currencyCode.value = code
    }

    fun setHideBalanceOnStart(hide: Boolean) {
        prefs.edit { putBoolean(KEY_HIDE_BALANCE, hide) }
        _hideBalanceOnStart.value = hide
    }

    fun setSpendingAlerts(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_SPENDING_ALERTS, enabled) }
        _spendingAlerts.value = enabled
    }

    fun setDailyReminder(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_DAILY_REMINDER, enabled) }
        _dailyReminder.value = enabled
    }

    fun setGettingStartedHidden(hidden: Boolean) {
        prefs.edit { putBoolean(KEY_GETTING_STARTED_HIDDEN, hidden) }
        _gettingStartedHidden.value = hidden
    }

    fun setNotificationPermissionAsked() = prefs.edit { putBoolean(KEY_NOTIF_PERMISSION_ASKED, true) }

    fun setOwnerUid(uid: String) = prefs.edit { putString(KEY_OWNER_UID, uid) }

    fun setRememberSession(remember: Boolean) = prefs.edit { putBoolean(KEY_REMEMBER, remember) }

    /** Akkaunt o'zgarganda yoki o'chirilganda: barcha sozlamalar standart holatga qaytadi. */
    /**
     * "Ma'lumotlarni tozalash"dan keyin: ilova yangi foydalanuvchidek boshlanadi - til va
     * valyuta qayta so'raladi (summalar yana tanlangan valyutada saqlanadi), "Boshlash"
     * kartasi qaytadi. Akkaunt, til va boshqa sozlamalar qoladi.
     */
    fun resetForFreshStart() {
        prefs.edit {
            remove(KEY_SETUP_DONE)
            remove(KEY_GETTING_STARTED_HIDDEN)
        }
        _gettingStartedHidden.value = false
    }

    fun clearAll() {
        prefs.edit(commit = true) { clear() }
        _profile.value = readProfile()
        _hideBalanceOnStart.value = false
        _spendingAlerts.value = true
        _dailyReminder.value = true
        _gettingStartedHidden.value = false
        _appLockEnabled.value = false
        _currencyCode.value = DEFAULT_CURRENCY
        CurrencyFormatter.current = AppCurrency.fromCode(DEFAULT_CURRENCY)
        CurrencyFormatter.home = AppCurrency.fromCode(LEGACY_HOME_CURRENCY)
    }

    private fun readProfile() = UserProfile(
        name = prefs.getString(KEY_NAME, "") ?: "",
        email = prefs.getString(KEY_EMAIL, "") ?: ""
    )

    companion object {
        private const val KEY_NAME = "name"
        private const val KEY_EMAIL = "email"
        private const val KEY_CURRENCY = "currency"
        private const val KEY_HOME_CURRENCY = "home_currency"
        private const val LEGACY_HOME_CURRENCY = "USD"
        private const val KEY_HIDE_BALANCE = "hide_balance_on_start"
        private const val KEY_SPENDING_ALERTS = "notif_spending_alerts"
        private const val KEY_DAILY_REMINDER = "notif_daily_reminder"
        private const val KEY_NOTIF_PERMISSION_ASKED = "notif_permission_asked"
        private const val KEY_GETTING_STARTED_HIDDEN = "getting_started_hidden"
        private const val KEY_SETUP_DONE = "setup_done"
        private const val KEY_APP_LOCK = "app_lock"
        private const val KEY_OWNER_UID = "owner_uid"
        private const val KEY_REMEMBER = "remember_session"
        private const val DEFAULT_CURRENCY = "USD"

        @Volatile
        private var INSTANCE: UserPreferences? = null

        fun getInstance(context: Context): UserPreferences =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: UserPreferences(context.applicationContext).also { INSTANCE = it }
            }
    }
}
