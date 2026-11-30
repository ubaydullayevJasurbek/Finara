package com.ubaydullayev.expensetracker.domain.repository

import com.ubaydullayev.expensetracker.domain.model.RecurringBill
import kotlinx.coroutines.flow.Flow

interface RecurringBillRepository {
    fun getAll(): Flow<List<RecurringBill>>
    suspend fun getById(id: Long): RecurringBill?
    suspend fun add(bill: RecurringBill): Long
    suspend fun update(bill: RecurringBill)
    suspend fun delete(bill: RecurringBill)

    /**
     * Add Transaction'da "Recurring" yoqilgan xarajat saqlanganda: shu nom va kategoriyali to'lov
     * bo'lsa yangilanadi (summa, davriylik, keyingi sana - faqat oldinga, to'xtatilgan bo'lsa qayta faollashadi),
     * bo'lmasa yangisi qo'shiladi.
     */
    suspend fun upsertFromTransaction(bill: RecurringBill)

    /**
     * "To'landi": bugungi sana bilan xarajat yoziladi va keyingi sana bir davrga suriladi.
     * Ikkalasi bitta baza tranzaksiyasida bajariladi.
     */
    suspend fun markPaid(bill: RecurringBill, now: Long = System.currentTimeMillis())
}
