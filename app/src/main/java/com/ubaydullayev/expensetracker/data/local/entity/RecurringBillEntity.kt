package com.ubaydullayev.expensetracker.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Takroriy to'lov. frequency - RecurringFrequency nomi ("MONTHLY"),
 * nextDue - keyingi to'lov kuni (kun boshi, millisekund), anchorDay - oyning to'lov kuni.
 * Sxema AppDatabase.MIGRATION_3_4 dagi CREATE TABLE bilan aynan mos bo'lishi kerak.
 */
@Entity(tableName = "recurring_bills")
data class RecurringBillEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val category: String,
    val amount: Double,
    val frequency: String,
    val nextDue: Long,
    val anchorDay: Int,
    val isPaused: Boolean = false,
    val createdAt: Long = 0,
)
