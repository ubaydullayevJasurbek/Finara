package com.ubaydullayev.expensetracker.core.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.ubaydullayev.expensetracker.data.local.prefs.UserPreferences
import com.ubaydullayev.expensetracker.domain.model.NotificationRules
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Har kuni kechqurun (20:00 atrofida) bitta signal. Aniq vaqt shart emas, shuning uchun
 * "inexact" signal: maxsus ruxsat kerak emas va batareyani tejaydi (tizim bir necha daqiqa
 * surishi mumkin).
 *
 * Signal ikki ish uchun: kunlik eslatma va ilova yopiq paytdagi to'lov eslatmalari.
 * Ikkala sozlama ham o'chiq bo'lsa, signal bekor qilinadi.
 */
object ReminderScheduler {

    const val ACTION_DAILY = "com.ubaydullayev.expensetracker.action.DAILY_CHECK"
    private const val REQUEST_CODE = 2001

    fun sync(context: Context) {
        val prefs = UserPreferences.getInstance(context)
        if (prefs.dailyReminder.value || prefs.spendingAlerts.value) schedule(context) else cancel(context)
    }

    private fun schedule(context: Context) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        alarmManager.setInexactRepeating(
            AlarmManager.RTC_WAKEUP,
            NotificationRules.nextReminderTime(System.currentTimeMillis()),
            AlarmManager.INTERVAL_DAY,
            pendingIntent(context),
        )
    }

    private fun cancel(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(pendingIntent(context))
        FinaraNotifier.cancel(context, FinaraNotifier.DAILY_REMINDER_ID)
    }

    private fun pendingIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            Intent(context, ReminderReceiver::class.java).setAction(ACTION_DAILY),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
}

/**
 * - Kechki signal: ogohlantirishlarni tekshiradi va kerak bo'lsa kunlik eslatmani chiqaradi.
 * - Telefon qayta yonganda yoki ilova yangilanganda: signal qayta o'rnatiladi
 *   (Android qayta yonishda barcha signallarni o'chiradi).
 */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ReminderScheduler.ACTION_DAILY -> {
                val pending = goAsync()
                scope.launch {
                    try {
                        AlertSync.run(context)
                        AlertSync.postDailyReminderIfNeeded(context)
                    } finally {
                        pending.finish()
                    }
                }
            }
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_TIME_CHANGED -> ReminderScheduler.sync(context)
        }
    }

    private companion object {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
