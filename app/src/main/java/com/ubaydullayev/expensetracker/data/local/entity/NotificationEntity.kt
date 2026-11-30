package com.ubaydullayev.expensetracker.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * [dedupKey] - ilova o'zi yaratgan bildirishnomaning kaliti (masalan "budget:3:2026-11:80").
 * Unique indeks bir xil ogohlantirish ikkinchi marta yozilishiga yo'l qo'ymaydi.
 * Qo'lda/eski yozuvlarda null (SQLite'da null'lar unique cheklovga tushmaydi).
 */
@Entity(
    tableName = "notifications",
    indices = [Index(value = ["dedupKey"], unique = true)]
)
data class NotificationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val message: String,
    val type: String,        // enum nomi "BUDGET" ko'rinishida (SavingGoal.status kabi)
    val timestamp: Long,
    val isRead: Boolean = false,
    val dedupKey: String? = null
)