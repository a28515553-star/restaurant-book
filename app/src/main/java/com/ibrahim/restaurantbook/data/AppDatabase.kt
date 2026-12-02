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
        RecurringExpense::class, Supplier::class, SupplierPayment::class, Waste::class,
        CleaningDuty::class, WorkerPhone::class,
    ],
    version = 5,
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
    abstract fun recurringDao(): RecurringDao
    abstract fun supplierDao(): SupplierDao
    abstract fun wasteDao(): WasteDao
    abstract fun cleaningDao(): CleaningDao
    abstract fun workerPhoneDao(): WorkerPhoneDao

    companion object {
        private val DEFAULT_CATEGORIES = listOf(
            "غاز", "خضار وفواكه", "لحوم ودجاج", "مواد غذائية", "خبز",
            "كهرباء", "ماء", "إيجار", "صيانة", "نظافة", "أخرى",
        )

        /** Raw materials: counted in the food cost percentage. */
        private val FOOD_COST_CATEGORIES = listOf("خضار وفواكه", "لحوم ودجاج", "مواد غذائية", "خبز")
        private val FOOD_COST_IN = FOOD_COST_CATEGORIES.joinToString(",") { "'$it'" }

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

        /** v2 → v3: income methods, food cost flag, suppliers, recurring expenses and waste. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE incomes ADD COLUMN method TEXT NOT NULL DEFAULT '$INCOME_CASH'")
                db.execSQL("ALTER TABLE incomes ADD COLUMN source TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE incomes ADD COLUMN commission REAL NOT NULL DEFAULT 0")

                db.execSQL("ALTER TABLE categories ADD COLUMN isFoodCost INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE categories SET isFoodCost = 1 WHERE name IN ($FOOD_COST_IN)")

                db.execSQL("ALTER TABLE expenses ADD COLUMN supplierId INTEGER")
                db.execSQL("ALTER TABLE expenses ADD COLUMN credit INTEGER NOT NULL DEFAULT 0")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `recurring_expenses` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`categoryId` INTEGER NOT NULL, `amount` REAL NOT NULL, `dayOfMonth` INTEGER NOT NULL, " +
                        "`note` TEXT NOT NULL, `active` INTEGER NOT NULL, `lastApplied` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `suppliers` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, `phone` TEXT NOT NULL)"
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_suppliers_name` ON `suppliers` (`name`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `supplier_payments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`supplierId` INTEGER NOT NULL, `amount` REAL NOT NULL, `date` INTEGER NOT NULL, `note` TEXT NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_supplier_payments_supplierId` ON `supplier_payments` (`supplierId`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `waste` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`item` TEXT NOT NULL, `quantity` REAL, `unit` TEXT NOT NULL, `value` REAL NOT NULL, " +
                        "`date` INTEGER NOT NULL, `reason` TEXT NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_waste_date` ON `waste` (`date`)")
            }
        }

        /** v3 → v4: workers' housing cleaning schedule. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `cleaning_duties` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, `date` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cleaning_duties_date` ON `cleaning_duties` (`date`)")
            }
        }

        /** v4 → v5: workers' WhatsApp numbers for the cleaning schedule. */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `worker_phones` (`name` TEXT NOT NULL, `phone` TEXT NOT NULL, PRIMARY KEY(`name`))"
                )
            }
        }

        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "restaurant.db")
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .addCallback(object : Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            DEFAULT_CATEGORIES.forEach { name ->
                                db.execSQL(
                                    "INSERT INTO categories (name, isFoodCost) VALUES (?, ?)",
                                    arrayOf(name, if (name in FOOD_COST_CATEGORIES) 1 else 0),
                                )
                            }
                        }
                    })
                    .build()
                    .also { instance = it }
            }
    }
}
