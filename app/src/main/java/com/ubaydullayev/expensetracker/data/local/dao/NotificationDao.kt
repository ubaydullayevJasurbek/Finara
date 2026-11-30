package com.ubaydullayev.expensetracker.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.ubaydullayev.expensetracker.data.local.entity.NotificationEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface NotificationDao {

    @Query("SELECT * FROM notifications ORDER BY timestamp DESC")
    fun getAllNotifications(): Flow<List<NotificationEntity>>

    @Query("SELECT COUNT(*) FROM notifications WHERE isRead = 0")
    fun getUnreadCount(): Flow<Int>

    @Insert
    suspend fun insert(notification: NotificationEntity)

    /**
     * Shu [NotificationEntity.dedupKey] bilan yozuv bo'lsa, hech narsa qilmaydi.
     * Qaytaradi: yangi qator id'si yoki -1 (allaqachon bor edi).
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfNew(notification: NotificationEntity): Long

    @Query("UPDATE notifications SET isRead = 1 WHERE id = :id")
    suspend fun markAsRead(id: Long)

    @Query("UPDATE notifications SET isRead = 1 WHERE isRead = 0")
    suspend fun markAllAsRead()

    // ---- Backup / Restore (BackupManager) ----

    @Query("SELECT * FROM notifications")
    suspend fun getAllForBackup(): List<NotificationEntity>

    @Query("DELETE FROM notifications")
    suspend fun deleteAll()

    @Insert
    suspend fun insertAll(items: List<NotificationEntity>)
}
