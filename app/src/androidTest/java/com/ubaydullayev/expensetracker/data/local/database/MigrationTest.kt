package com.ubaydullayev.expensetracker.data.local.database

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Calendar

/**
 * Baza migratsiyalari foydalanuvchi ma'lumotini buzmasligini tekshiradi (audit P0 #5).
 *
 * Eski versiyalarning (v1-v3) Room sxema JSON fayllari saqlanmagan edi, shuning uchun eski baza
 * shu yerda o'sha davrdagi entity'lardan Room yaratadigan SQL bilan qo'lda quriladi (git tarixi:
 * v1 = #13, v2 = #15, v3 = #19). Keyin Room butun migratsiya zanjiri bilan ochadi: Room ochilishda
 * natijaviy sxemani joriy entity'lar bilan solishtiradi, mos kelmasa - test yiqiladi.
 *
 * Telefonda yoki emulyatorda ishlaydi: .\gradlew.bat :app:connectedDebugAndroidTest
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val dbName = "migration-test.db"

    @Before
    fun setUp() {
        context.deleteDatabase(dbName)
    }

    @After
    fun tearDown() {
        context.deleteDatabase(dbName)
    }

    // ---------------- v1 -> v4: to'liq zanjir ----------------

    @Test
    fun v1_to_v4_keeps_user_data_and_imports_recurring_expense() {
        val now = System.currentTimeMillis()
        val tenDaysAgo = now - 10L * DAY
        createDatabase(1, V1_SCHEMA) { db ->
            db.execSQL(
                "INSERT INTO transactions (title, category, amount, isIncome, timestamp, isRecurring, hasAttachment, note) " +
                    "VALUES ('Netflix', 'Entertainment', 12.99, 0, $tenDaysAgo, 1, 0, '')"
            )
            db.execSQL(
                "INSERT INTO transactions (title, category, amount, isIncome, timestamp, isRecurring, hasAttachment, note) " +
                    "VALUES ('Salary', 'Income', 3000, 1, $tenDaysAgo, 1, 0, 'monthly')"
            )
            db.execSQL(
                "INSERT INTO saving_goals (title, category, estimatedDate, priority, targetDate, currentAmount, targetAmount, status) " +
                    "VALUES ('Trip', 'Travel', '', 'HIGH', 'Jan 2027', 100, 1000, 'ACTIVE')"
            )
            db.execSQL("INSERT INTO budgets (title, category, spentAmount, limitAmount) VALUES ('Food', 'Groceries', 0, 400)")
            db.execSQL("INSERT INTO custom_category (name) VALUES ('Pets')")
            db.execSQL("INSERT INTO goal_contributions (goalId, amount, timestamp) VALUES (1, 100, $tenDaysAgo)")
            db.execSQL(
                "INSERT INTO notifications (title, message, type, timestamp, isRead) VALUES ('Hi', 'Old', 'BUDGET', $now, 1)"
            )
            db.execSQL(
                "INSERT INTO upcoming_bills (title, category, frequency, price, dueText, isUrgent) " +
                    "VALUES ('Seed bill', 'Housing', 'Monthly', 500, 'In 3 days', 0)"
            )
        }

        // Room ochilishi = migratsiyalar + sxema tekshiruvi. Mos kelmasa IllegalStateException.
        val room = openWithRoom()
        val db = room.openHelper.readableDatabase

        assertEquals(2, count(db, "transactions"))
        assertEquals(1, count(db, "saving_goals"))
        assertEquals(1, count(db, "budgets"))
        assertEquals(1, count(db, "custom_category"))
        assertEquals(1, count(db, "goal_contributions"))
        assertEquals(1, count(db, "notifications"))
        assertFalse("upcoming_bills o'chirilishi kerak edi", tableExists(db, "upcoming_bills"))

        // Faqat "Recurring" XARAJAT oylik to'lovga aylanadi (daromad emas)
        db.query("SELECT title, frequency, amount, anchorDay, isPaused FROM recurring_bills").use { c ->
            assertEquals(1, c.count)
            c.moveToFirst()
            assertEquals("Netflix", c.getString(0))
            assertEquals("MONTHLY", c.getString(1))
            assertEquals(12.99, c.getDouble(2), 0.001)
            assertEquals(dayOfMonth(tenDaysAgo), c.getInt(3))
            assertEquals(0, c.getInt(4))
        }
        // Eski bildirishnoma saqlangan, kaliti yo'q
        db.query("SELECT isRead, dedupKey FROM notifications").use { c ->
            c.moveToFirst()
            assertEquals(1, c.getInt(0))
            assertTrue(c.isNull(1))
        }
        room.close()
    }

    // ---------------- v2 -> v3: dedupKey ----------------

    @Test
    fun v2_to_v3_adds_unique_dedup_key() {
        createDatabase(2, V2_SCHEMA) { db ->
            db.execSQL("INSERT INTO notifications (title, message, type, timestamp, isRead) VALUES ('A', '', 'BILL', 1, 0)")
            db.execSQL("INSERT INTO notifications (title, message, type, timestamp, isRead) VALUES ('B', '', 'BILL', 2, 0)")
        }
        val room = openWithRoom()
        val db = room.openHelper.writableDatabase

        // Kalitsiz eski yozuvlar (NULL) unique indeksga xalaqit bermaydi
        assertEquals(2, count(db, "notifications"))

        // Bir xil kalit ikkinchi marta yozilmaydi (AlertSync shunga tayanadi)
        db.execSQL(
            "INSERT OR IGNORE INTO notifications (title, message, type, timestamp, isRead, dedupKey) " +
                "VALUES ('Budget 80%', '', 'BUDGET', 3, 0, 'budget:1:2026-12:80')"
        )
        db.execSQL(
            "INSERT OR IGNORE INTO notifications (title, message, type, timestamp, isRead, dedupKey) " +
                "VALUES ('Budget 80% again', '', 'BUDGET', 4, 0, 'budget:1:2026-12:80')"
        )
        assertEquals(3, count(db, "notifications"))
        room.close()
    }

    // ---------------- v3 -> v4: recurring_bills ----------------

    @Test
    fun v3_to_v4_merges_repeated_payments_and_skips_cancelled_ones() {
        val now = System.currentTimeMillis()
        val d5 = now - 5L * DAY
        val d35 = now - 35L * DAY
        val d100 = now - 100L * DAY
        createDatabase(3, V3_SCHEMA) { db ->
            // Bir xil to'lov ikki oy: bitta yozuvga birlashadi, oxirgisidan hisoblanadi
            insertTx(db, "Internet", "Housing", 20.0, d35, recurring = true)
            insertTx(db, "Internet", "Housing", 22.0, d5, recurring = true)
            // 62 kundan beri takrorlanmagan - bekor qilingan hisoblanadi
            insertTx(db, "Old gym", "Health", 30.0, d100, recurring = true)
            // Recurring emas
            insertTx(db, "Coffee", "Groceries", 3.0, d5, recurring = false)
        }
        val room = openWithRoom()
        val db = room.openHelper.readableDatabase

        db.query("SELECT title, amount FROM recurring_bills").use { c ->
            assertEquals(1, c.count)
            c.moveToFirst()
            assertEquals("Internet", c.getString(0))
            assertEquals(22.0, c.getDouble(1), 0.001)
        }
        assertEquals(4, count(db, "transactions"))
        room.close()
    }

    @Test
    fun fresh_v4_database_opens() {
        val room = openWithRoom()
        assertTrue(tableExists(room.openHelper.readableDatabase, "recurring_bills"))
        room.close()
    }

    // ---------------- yordamchilar ----------------

    private fun createDatabase(version: Int, schema: List<String>, seed: (SupportSQLiteDatabase) -> Unit) {
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(version) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    schema.forEach(db::execSQL)
                    seed(db)
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()
        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        helper.writableDatabase // onCreate shu yerda ishlaydi
        helper.close()
    }

    private fun openWithRoom(): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3, AppDatabase.MIGRATION_3_4)
            .allowMainThreadQueries()
            .build()
            .also { it.openHelper.writableDatabase } // ochishga majburlash: migratsiya + tekshiruv

    private fun insertTx(db: SupportSQLiteDatabase, title: String, category: String, amount: Double, time: Long, recurring: Boolean) {
        db.execSQL(
            "INSERT INTO transactions (title, category, amount, isIncome, timestamp, isRecurring, hasAttachment, note) " +
                "VALUES ('$title', '$category', $amount, 0, $time, ${if (recurring) 1 else 0}, 0, '')"
        )
    }

    private fun count(db: SupportSQLiteDatabase, table: String): Int =
        db.query("SELECT COUNT(*) FROM $table").use { it.moveToFirst(); it.getInt(0) }

    private fun tableExists(db: SupportSQLiteDatabase, table: String): Boolean =
        db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='$table'").use { it.count > 0 }

    private fun dayOfMonth(time: Long) = Calendar.getInstance().apply { timeInMillis = time }.get(Calendar.DAY_OF_MONTH)

    private companion object {
        const val DAY = 24L * 60 * 60 * 1000

        /** v1 (#13 gacha): entity'lardan Room yaratgan jadvallar. */
        val V1_SCHEMA = listOf(
            "CREATE TABLE IF NOT EXISTS `transactions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, " +
                "`category` TEXT NOT NULL, `amount` REAL NOT NULL, `isIncome` INTEGER NOT NULL, `timestamp` INTEGER NOT NULL, " +
                "`isRecurring` INTEGER NOT NULL, `hasAttachment` INTEGER NOT NULL, `note` TEXT NOT NULL)",
            "CREATE TABLE IF NOT EXISTS `upcoming_bills` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, " +
                "`category` TEXT NOT NULL, `frequency` TEXT NOT NULL, `price` REAL NOT NULL, `dueText` TEXT NOT NULL, " +
                "`isUrgent` INTEGER NOT NULL)",
            "CREATE TABLE IF NOT EXISTS `saving_goals` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, " +
                "`category` TEXT NOT NULL, `estimatedDate` TEXT NOT NULL, `priority` TEXT NOT NULL, `targetDate` TEXT NOT NULL, " +
                "`currentAmount` REAL NOT NULL, `targetAmount` REAL NOT NULL, `status` TEXT NOT NULL)",
            "CREATE TABLE IF NOT EXISTS `budgets` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, " +
                "`category` TEXT NOT NULL, `spentAmount` REAL NOT NULL, `limitAmount` REAL NOT NULL)",
            "CREATE TABLE IF NOT EXISTS `custom_category` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL)",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_custom_category_name` ON `custom_category` (`name`)",
            "CREATE TABLE IF NOT EXISTS `goal_contributions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`goalId` INTEGER NOT NULL, `amount` REAL NOT NULL, `timestamp` INTEGER NOT NULL)",
            "CREATE TABLE IF NOT EXISTS `notifications` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, " +
                "`message` TEXT NOT NULL, `type` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `isRead` INTEGER NOT NULL)",
        )

        /** v2 (#15): upcoming_bills olib tashlangan. */
        val V2_SCHEMA = V1_SCHEMA.filterNot { it.contains("`upcoming_bills`") }

        /** v3 (#19): notifications.dedupKey + unique indeks. */
        val V3_SCHEMA = V2_SCHEMA.map {
            if (it.contains("TABLE IF NOT EXISTS `notifications`")) it.replace("`isRead` INTEGER NOT NULL)", "`isRead` INTEGER NOT NULL, `dedupKey` TEXT)")
            else it
        } + "CREATE UNIQUE INDEX IF NOT EXISTS `index_notifications_dedupKey` ON `notifications` (`dedupKey`)"
    }
}
