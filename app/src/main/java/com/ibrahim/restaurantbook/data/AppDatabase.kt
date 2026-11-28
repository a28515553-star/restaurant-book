package com.ibrahim.restaurantbook.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        Category::class, Expense::class, Salary::class, Income::class,
        Employee::class, Note::class, HealthCard::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun categoryDao(): CategoryDao
    abstract fun expenseDao(): ExpenseDao
    abstract fun salaryDao(): SalaryDao
    abstract fun incomeDao(): IncomeDao
    abstract fun employeeDao(): EmployeeDao
    abstract fun noteDao(): NoteDao
    abstract fun healthCardDao(): HealthCardDao

    companion object {
        private val DEFAULT_CATEGORIES = listOf(
            "غاز", "خضار وفواكه", "لحوم ودجاج", "مواد غذائية", "خبز",
            "كهرباء", "ماء", "إيجار", "صيانة", "نظافة", "أخرى",
        )

        /**
         * v1 → v2 keeps every existing record. People who already had salary entries become
         * employees with salary 0 (to be filled in), starting from their first entry's month.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE expenses ADD COLUMN item TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE expenses ADD COLUMN quantity REAL")
                db.execSQL("ALTER TABLE expenses ADD COLUMN unit TEXT NOT NULL DEFAULT ''")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `employees` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, `monthlySalary` REAL NOT NULL, `startDate` INTEGER NOT NULL, " +
                        "`archived` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_employees_name` ON `employees` (`name`)")
                // startDate = first day of the month of the person's earliest entry (epoch days).
                db.execSQL(
                    "INSERT INTO employees (name, monthlySalary, startDate, archived) " +
                        "SELECT employeeName, 0, " +
                        "CAST(julianday(date(MIN(date) * 86400, 'unixepoch', 'start of month')) - 2440587.5 AS INTEGER), 0 " +
                        "FROM salaries GROUP BY employeeName"
                )

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `notes` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`text` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `pinned` INTEGER NOT NULL, " +
                        "`done` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `health_cards` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, `cardExpiry` INTEGER, `courseExpiry` INTEGER, `note` TEXT NOT NULL)"
                )
            }
        }

        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "restaurant.db")
                    .addMigrations(MIGRATION_1_2)
                    .addCallback(object : Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            DEFAULT_CATEGORIES.forEach { name ->
                                db.execSQL("INSERT INTO categories (name) VALUES (?)", arrayOf(name))
                            }
                        }
                    })
                    .build()
                    .also { instance = it }
            }
    }
}
