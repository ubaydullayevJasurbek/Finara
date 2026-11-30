package com.ubaydullayev.expensetracker.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.ubaydullayev.expensetracker.data.local.entity.RecurringBillEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface RecurringBillDao {

    @Query("SELECT * FROM recurring_bills ORDER BY nextDue ASC, title ASC")
    fun getAll(): Flow<List<RecurringBillEntity>>

    @Query("SELECT * FROM recurring_bills WHERE id = :id")
    suspend fun getById(id: Long): RecurringBillEntity?

    /** Add Transaction'dagi "Recurring": nom (katta-kichik harfsiz) va kategoriya bo'yicha bitta to'lov. */
    @Query("SELECT * FROM recurring_bills WHERE title = :title COLLATE NOCASE AND category = :category LIMIT 1")
    suspend fun findByTitleAndCategory(title: String, category: String): RecurringBillEntity?

    @Insert
    suspend fun insert(bill: RecurringBillEntity): Long

    @Update
    suspend fun update(bill: RecurringBillEntity)

    @Delete
    suspend fun delete(bill: RecurringBillEntity)

    // ---- Backup / Restore (BackupManager) ----

    @Query("SELECT * FROM recurring_bills")
    suspend fun getAllForBackup(): List<RecurringBillEntity>

    @Query("DELETE FROM recurring_bills")
    suspend fun deleteAll()

    @Insert
    suspend fun insertAll(items: List<RecurringBillEntity>)
}
