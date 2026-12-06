package com.ubaydullayev.expensetracker.di

import com.ubaydullayev.expensetracker.data.repository.BudgetRepositoryImpl
import com.ubaydullayev.expensetracker.data.repository.ContributionRepositoryImpl
import com.ubaydullayev.expensetracker.data.repository.NotificationRepositoryImpl
import com.ubaydullayev.expensetracker.data.repository.RecurringBillRepositoryImpl
import com.ubaydullayev.expensetracker.data.repository.SavingGoalRepositoryImpl
import com.ubaydullayev.expensetracker.data.repository.TransactionRepositoryImpl
import com.ubaydullayev.expensetracker.domain.repository.BudgetRepository
import com.ubaydullayev.expensetracker.domain.repository.ContributionRepository
import com.ubaydullayev.expensetracker.domain.repository.NotificationRepository
import com.ubaydullayev.expensetracker.domain.repository.RecurringBillRepository
import com.ubaydullayev.expensetracker.domain.repository.SavingGoalRepository
import com.ubaydullayev.expensetracker.domain.repository.TransactionRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Domain interfeysi -> data qatlamidagi Room asosidagi amalga oshirish. */
@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindTransactionRepository(impl: TransactionRepositoryImpl): TransactionRepository

    @Binds
    @Singleton
    abstract fun bindBudgetRepository(impl: BudgetRepositoryImpl): BudgetRepository

    @Binds
    @Singleton
    abstract fun bindSavingGoalRepository(impl: SavingGoalRepositoryImpl): SavingGoalRepository

    @Binds
    @Singleton
    abstract fun bindContributionRepository(impl: ContributionRepositoryImpl): ContributionRepository

    @Binds
    @Singleton
    abstract fun bindNotificationRepository(impl: NotificationRepositoryImpl): NotificationRepository

    @Binds
    @Singleton
    abstract fun bindRecurringBillRepository(impl: RecurringBillRepositoryImpl): RecurringBillRepository
}
