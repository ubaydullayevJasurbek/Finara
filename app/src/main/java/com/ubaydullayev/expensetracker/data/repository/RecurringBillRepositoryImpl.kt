package com.ubaydullayev.expensetracker.data.repository

import javax.inject.Inject

import androidx.room.withTransaction
import com.ubaydullayev.expensetracker.data.local.database.AppDatabase
import com.ubaydullayev.expensetracker.data.local.mapper.toDomainModel
import com.ubaydullayev.expensetracker.data.local.mapper.toEntity
import com.ubaydullayev.expensetracker.domain.model.RecurringBill
import com.ubaydullayev.expensetracker.domain.model.RecurringSchedule
import com.ubaydullayev.expensetracker.domain.model.Transaction
import com.ubaydullayev.expensetracker.domain.repository.RecurringBillRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RecurringBillRepositoryImpl @Inject constructor(private val db: AppDatabase) : RecurringBillRepository {

    private val dao get() = db.recurringBillDao()

    override fun getAll(): Flow<List<RecurringBill>> =
        dao.getAll().map { list -> list.map { it.toDomainModel() } }

    override suspend fun getById(id: Long): RecurringBill? = dao.getById(id)?.toDomainModel()

    override suspend fun add(bill: RecurringBill): Long =
        dao.insert(bill.copy(id = 0, createdAt = System.currentTimeMillis()).toEntity())

    override suspend fun update(bill: RecurringBill) = dao.update(bill.toEntity())

    override suspend fun delete(bill: RecurringBill) = dao.delete(bill.toEntity())

    override suspend fun upsertFromTransaction(bill: RecurringBill) {
        db.withTransaction {
            val existing = dao.findByTitleAndCategory(bill.title.trim(), bill.category)
            if (existing == null) {
                add(bill)
            } else {
                val current = existing.toDomainModel()
                // Eski tranzaksiya tahrirlansa keyingi sana orqaga ketmasin
                val later = bill.nextDue >= current.nextDue
                dao.update(
                    current.copy(
                        amount = bill.amount,
                        frequency = bill.frequency,
                        nextDue = if (later) bill.nextDue else current.nextDue,
                        anchorDay = if (later) bill.anchorDay else current.anchorDay,
                        isPaused = false,
                    ).toEntity()
                )
            }
        }
    }

    override suspend fun markPaid(bill: RecurringBill, now: Long) {
        db.withTransaction {
            db.transactionDao().insert(
                Transaction(
                    id = 0,
                    title = bill.title,
                    category = bill.category,
                    amount = bill.amount,
                    isIncome = false,
                    timestamp = now,
                    isRecurring = true,
                ).toEntity()
            )
            dao.update(RecurringSchedule.markPaid(bill).toEntity())
        }
    }
}
