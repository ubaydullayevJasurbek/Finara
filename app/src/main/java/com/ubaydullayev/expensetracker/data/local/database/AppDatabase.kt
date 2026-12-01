package com.ubaydullayev.expensetracker.data.local.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.ubaydullayev.expensetracker.data.local.dao.BudgetDao
import com.ubaydullayev.expensetracker.data.local.dao.ContributionDao
import com.ubaydullayev.expensetracker.data.local.dao.CustomCategoryDao
import com.ubaydullayev.expensetracker.data.local.dao.NotificationDao
import com.ubaydullayev.expensetracker.data.local.dao.RecurringBillDao
import com.ubaydullayev.expensetracker.data.local.dao.SavingGoalDao
import com.ubaydullayev.expensetracker.data.local.dao.TransactionDao
import com.ubaydullayev.expensetracker.data.local.entity.BudgetEntity
import com.ubaydullayev.expensetracker.data.local.entity.ContributionEntity
import com.ubaydullayev.expensetracker.data.local.entity.CustomCategoryEntity
import com.ubaydullayev.expensetracker.data.local.entity.NotificationEntity
import com.ubaydullayev.expensetracker.data.local.entity.RecurringBillEntity
import com.ubaydullayev.expensetracker.data.local.entity.SavingGoalEntity
import com.ubaydullayev.expensetracker.data.local.entity.TransactionEntity
import com.ubaydullayev.expensetracker.domain.model.RecurringSchedule
import com.ubaydullayev.expensetracker.domain.model.Transaction

/**
 * Ilovaning lokal bazasi. Yangi foydalanuvchi bo'sh baza bilan boshlaydi:
 * namuna (seed) ma'lumotlar endi yozilmaydi.
 *
 * Versiyalar:
 * 1 - dastlabki sxema (upcoming_bills jadvali bilan).
 * 2 - upcoming_bills olib tashlandi: takrorlanuvchi to'lovlar "Recurring" belgili
 *     tranzaksiyalardan hisoblanadi (RecurringPayment).
 * 3 - notifications.dedupKey (unique): ilova yaratgan ogohlantirishlar takrorlanmaydi.
 * 4 - recurring_bills: takroriy to'lovlar alohida saqlanadi (davriylik, to'xtatish).
 *     Mavjud "Recurring" xarajatlar migratsiyada oylik to'lovlarga aylantiriladi.
 */
@Database(
    entities = [
        TransactionEntity::class,
        SavingGoalEntity::class,
        BudgetEntity::class,
        CustomCategoryEntity::class,
        ContributionEntity::class,
        NotificationEntity::class,
        RecurringBillEntity::class
    ],
    version = 4,
    // Har versiyaning sxemasi app/schemas/ ga yoziladi (commit qilinadi): keyingi migratsiyalarni
    // Room'ning MigrationTestHelper bilan tekshirish uchun. v1-v3 uchun fayl yo'q (MigrationTest).
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun transactionDao(): TransactionDao
    abstract fun savingGoalDao(): SavingGoalDao
    abstract fun budgetDao(): BudgetDao
    abstract fun contributionDao(): ContributionDao
    abstract fun notificationDao(): NotificationDao
    abstract fun customCategoryDao(): CustomCategoryDao
    abstract fun recurringBillDao(): RecurringBillDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        /** Foydalanuvchining boshqa ma'lumotlari saqlanadi, faqat eski jadval o'chiriladi. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS upcoming_bills")
            }
        }

        /** Bildirishnomalarga takrorlanmaslik kaliti qo'shiladi; mavjud yozuvlar saqlanadi. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notifications ADD COLUMN dedupKey TEXT")
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_notifications_dedupKey ON notifications (dedupKey)"
                )
            }
        }

        /**
         * Takroriy to'lovlar jadvali. Avval to'lovlar "Recurring" belgili xarajatlardan hisoblanardi:
         * foydalanuvchi hech narsani yo'qotmasligi uchun ular shu yerda bir marta jadvalga ko'chiriladi.
         */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `recurring_bills` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`title` TEXT NOT NULL, `category` TEXT NOT NULL, `amount` REAL NOT NULL, " +
                        "`frequency` TEXT NOT NULL, `nextDue` INTEGER NOT NULL, `anchorDay` INTEGER NOT NULL, " +
                        "`isPaused` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)"
                )
                val recurring = mutableListOf<Transaction>()
                db.query(
                    "SELECT id, title, category, amount, isIncome, timestamp FROM transactions " +
                        "WHERE isRecurring = 1 AND isIncome = 0"
                ).use { c ->
                    while (c.moveToNext()) {
                        recurring += Transaction(
                            id = c.getLong(0),
                            title = c.getString(1),
                            category = c.getString(2),
                            amount = c.getDouble(3),
                            isIncome = c.getInt(4) == 1,
                            timestamp = c.getLong(5),
                            isRecurring = true,
                        )
                    }
                }
                RecurringSchedule.importFromTransactions(recurring, System.currentTimeMillis()).forEach { b ->
                    db.execSQL(
                        "INSERT INTO recurring_bills (title, category, amount, frequency, nextDue, anchorDay, isPaused, createdAt) " +
                            "VALUES (?, ?, ?, ?, ?, ?, 0, ?)",
                        arrayOf<Any>(b.title, b.category, b.amount, b.frequency.name, b.nextDue, b.anchorDay, b.createdAt)
                    )
                }
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "expense_tracker_db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
