package com.ubaydullayev.expensetracker.domain.repository

import com.ubaydullayev.expensetracker.domain.model.Notification
import kotlinx.coroutines.flow.Flow

interface NotificationRepository {
    fun getAllNotifications(): Flow<List<Notification>>
    fun getUnreadCount(): Flow<Int>
    suspend fun addNotification(notification: Notification)

    /** [key] bilan bildirishnoma hali bo'lmasa yozadi. true - yangi yozildi. */
    suspend fun addIfNew(notification: Notification, key: String): Boolean
    suspend fun markAsRead(id: Long)
    suspend fun markAllAsRead()
}