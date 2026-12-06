package com.ubaydullayev.expensetracker.data.repository

import javax.inject.Inject

import com.ubaydullayev.expensetracker.data.local.dao.TransactionDao
import com.ubaydullayev.expensetracker.data.local.mapper.toDomainModel
import com.ubaydullayev.expensetracker.data.local.mapper.toEntity
import com.ubaydullayev.expensetracker.domain.model.Transaction
import com.ubaydullayev.expensetracker.domain.repository.TransactionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class TransactionRepositoryImpl @Inject constructor(private val dao: TransactionDao) : TransactionRepository {


    override fun getAllTransactions(): Flow<List<Transaction>> {

        return dao.getAllTransactions().map { entityList ->
            entityList.map { it.toDomainModel() }
        }
    }

    override fun getRecentTransactions(limit: Int): Flow<List<Transaction>> {

        return dao.getRecentTransactions(limit).map { entityList ->
            entityList.map { it.toDomainModel() }
        }
    }

    override suspend fun addTransaction(transaction: Transaction) {

        dao.insert(transaction.toEntity())
    }

    override suspend fun deleteTransaction(transaction: Transaction) {
        dao.delete(transaction.toEntity())
    }

    override fun getTotalBalance(): Flow<Double> = dao.getTotalBalance()

    override fun getMonthlyIncome(monthStart: Long): Flow<Double> =
        dao.getMonthlyIncome(monthStart)

    override fun getMonthlyExpense(monthStart: Long): Flow<Double> =
        dao.getMonthlyExpense(monthStart)

    override fun getIncomeBetween(start: Long, end: Long): Flow<Double> =
        dao.getIncomeBetween(start, end)

    override fun getExpenseBetween(start: Long, end: Long): Flow<Double> =
        dao.getExpenseBetween(start, end)
}