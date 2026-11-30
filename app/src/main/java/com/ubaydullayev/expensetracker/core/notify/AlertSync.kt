package com.ubaydullayev.expensetracker.core.notify

import android.content.Context
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.ubaydullayev.expensetracker.R
import com.ubaydullayev.expensetracker.data.local.database.AppDatabase
import com.ubaydullayev.expensetracker.data.local.mapper.toDomainModel
import com.ubaydullayev.expensetracker.data.local.prefs.UserPreferences
import com.ubaydullayev.expensetracker.data.repository.NotificationRepositoryImpl
import com.ubaydullayev.expensetracker.domain.model.Notification
import com.ubaydullayev.expensetracker.domain.model.NotificationRules
import com.ubaydullayev.expensetracker.domain.model.Transaction
import com.ubaydullayev.expensetracker.utils.BudgetCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Bazadagi holatni tekshirib, yangi ogohlantirishlarni yaratadi:
 * ilova ichidagi ro'yxatga yozadi va (birinchi marta bo'lsa) telefonga chiqaradi.
 *
 * Qachon ishlaydi: ilova ochiq paytda ma'lumot o'zgarganda (MainActivity) va har kuni
 * kechqurun (ReminderReceiver) - ilova yopiq bo'lsa ham to'lov eslatmalari kelishi uchun.
 * Takrorlanmaslikni bazadagi dedupKey ta'minlaydi, shuning uchun ko'p chaqirish xavfsiz.
 */
object AlertSync {

    private val mutex = Mutex()

    suspend fun run(context: Context) = mutex.withLock {
        withContext(Dispatchers.IO) {
            val appContext = context.applicationContext
            if (Firebase.auth.currentUser == null) return@withContext
            if (!UserPreferences.getInstance(appContext).spendingAlerts.value) return@withContext

            val db = AppDatabase.getInstance(appContext)
            val now = System.currentTimeMillis()
            val (start, end) = BudgetCalculator.monthRange(now)
            val budgets = db.budgetDao().getBudgetsWithSpending(start, end).first().map { it.toDomainModel() }
            val transactions = db.transactionDao().getAllTransactions().first().map { it.toDomainModel() }
            val goals = db.savingGoalDao().getAllGoals().first().map { it.toDomainModel() }

            val repository = NotificationRepositoryImpl(db.notificationDao())
            NotificationRules.evaluate(budgets, transactions, goals, now).forEach { event ->
                val texts = AlertTexts.of(appContext, event)
                val isNew = repository.addIfNew(
                    Notification(
                        title = texts.title,
                        message = texts.message,
                        type = event.type,
                        timestamp = now,
                    ),
                    key = event.key,
                )
                if (isNew) {
                    FinaraNotifier.post(
                        appContext, event.key.hashCode(), FinaraNotifier.CHANNEL_ALERTS, texts.title, texts.message
                    )
                }
            }
        }
    }

    /** Kunlik eslatma: bugun hech narsa kiritilmagan bo'lsa (faqat telefonga, ro'yxatga yozilmaydi). */
    suspend fun postDailyReminderIfNeeded(context: Context) = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        if (Firebase.auth.currentUser == null) return@withContext
        if (!UserPreferences.getInstance(appContext).dailyReminder.value) return@withContext
        val transactions: List<Transaction> = AppDatabase.getInstance(appContext)
            .transactionDao().getAllTransactions().first().map { it.toDomainModel() }
        if (NotificationRules.needsDailyReminder(transactions, System.currentTimeMillis())) {
            FinaraNotifier.post(
                appContext,
                FinaraNotifier.DAILY_REMINDER_ID,
                FinaraNotifier.CHANNEL_REMINDERS,
                appContext.getString(R.string.notif_daily_title),
                appContext.getString(R.string.notif_daily_text),
            )
        }
    }
}
