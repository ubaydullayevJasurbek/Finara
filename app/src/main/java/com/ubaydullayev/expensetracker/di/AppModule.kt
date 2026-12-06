package com.ubaydullayev.expensetracker.di

import android.content.Context
import com.ubaydullayev.expensetracker.core.auth.SessionManager
import com.ubaydullayev.expensetracker.data.backup.BackupManager
import com.ubaydullayev.expensetracker.data.local.dao.BudgetDao
import com.ubaydullayev.expensetracker.data.local.dao.ContributionDao
import com.ubaydullayev.expensetracker.data.local.dao.NotificationDao
import com.ubaydullayev.expensetracker.data.local.dao.SavingGoalDao
import com.ubaydullayev.expensetracker.data.local.dao.TransactionDao
import com.ubaydullayev.expensetracker.data.local.database.AppDatabase
import com.ubaydullayev.expensetracker.data.local.prefs.RecentSearches
import com.ubaydullayev.expensetracker.data.local.prefs.UserPreferences
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Ilova bo'yicha yagona obyektlar: baza, DAO'lar, sozlamalar, sessiya, zaxira.
 *
 * Ular avvaldan getInstance() orqali yagona edi va DI bo'lmagan joylar (BroadcastReceiver,
 * App.onCreate, bildirishnomalar) hali ham shu yo'l bilan oladi. Shuning uchun Hilt yangi
 * nusxa yaratmaydi, xuddi o'sha nusxani beradi: ikki xil holat bo'lib qolmaydi.
 */
@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase = AppDatabase.getInstance(context)

    @Provides
    fun provideTransactionDao(db: AppDatabase): TransactionDao = db.transactionDao()

    @Provides
    fun provideBudgetDao(db: AppDatabase): BudgetDao = db.budgetDao()

    @Provides
    fun provideSavingGoalDao(db: AppDatabase): SavingGoalDao = db.savingGoalDao()

    @Provides
    fun provideContributionDao(db: AppDatabase): ContributionDao = db.contributionDao()

    @Provides
    fun provideNotificationDao(db: AppDatabase): NotificationDao = db.notificationDao()

    @Provides
    @Singleton
    fun provideUserPreferences(@ApplicationContext context: Context): UserPreferences =
        UserPreferences.getInstance(context)

    @Provides
    @Singleton
    fun provideSessionManager(@ApplicationContext context: Context): SessionManager =
        SessionManager.getInstance(context)

    @Provides
    @Singleton
    fun provideRecentSearches(@ApplicationContext context: Context): RecentSearches =
        RecentSearches.getInstance(context)

    @Provides
    @Singleton
    fun provideBackupManager(@ApplicationContext context: Context): BackupManager = BackupManager(context)
}
