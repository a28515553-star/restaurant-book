package com.ibrahim.restaurantbook.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Dates are stored as LocalDate.toEpochDay() so month ranges are simple BETWEEN queries. */

/** [isFoodCost] marks raw-material categories counted in the food cost percentage. */
@Entity(tableName = "categories", indices = [Index(value = ["name"], unique = true)])
data class Category(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val isFoodCost: Boolean = false,
)

/**
 * [item], [quantity] and [unit] are optional: when a quantity is given the purchase also
 * shows in the quantities screen (e.g. 50 كيس فول, then 20 more = 70 for the month).
 */
@Entity(
    tableName = "expenses",
    foreignKeys = [
        ForeignKey(
            entity = Category::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index("categoryId"), Index("date")],
)
data class Expense(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val categoryId: Long,
    val amount: Double,
    val date: Long,
    val note: String = "",
    val item: String = "",
    val quantity: Double? = null,
    val unit: String = "",
    /** Set when bought from a supplier; [credit] means not paid yet (آجل). */
    val supplierId: Long? = null,
    val credit: Boolean = false,
)

@Entity(tableName = "employees", indices = [Index(value = ["name"], unique = true)])
data class Employee(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val monthlySalary: Double,
    /** First day of the first month the salary counts from. */
    val startDate: Long,
    val archived: Boolean = false,
)

/** A withdrawal by an employee; linked to [Employee] by name. Table name kept from v1. */
@Entity(tableName = "salaries", indices = [Index("date")])
data class Salary(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val employeeName: String,
    val amount: Double,
    val date: Long,
    val note: String = "",
)

/**
 * [amount] is the gross sale. For delivery apps [commission] is what the app keeps,
 * so the restaurant actually receives amount − commission.
 */
@Entity(tableName = "incomes", indices = [Index("date")])
data class Income(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val amount: Double,
    val date: Long,
    val note: String = "",
    val method: String = INCOME_CASH,
    val source: String = "",
    val commission: Double = 0.0,
)

const val INCOME_CASH = "كاش"
const val INCOME_CARD = "شبكة"
const val INCOME_DELIVERY = "توصيل"

/** Added automatically as an expense once a month on [dayOfMonth] (rent, electricity…). */
@Entity(tableName = "recurring_expenses")
data class RecurringExpense(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val categoryId: Long,
    val amount: Double,
    val dayOfMonth: Int,
    val note: String = "",
    val active: Boolean = true,
    /** Last month added, as year * 12 + month − 1; 0 = never. */
    val lastApplied: Int = 0,
)

@Entity(tableName = "suppliers", indices = [Index(value = ["name"], unique = true)])
data class Supplier(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phone: String = "",
)

@Entity(tableName = "supplier_payments", indices = [Index("supplierId")])
data class SupplierPayment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val supplierId: Long,
    val amount: Double,
    val date: Long,
    val note: String = "",
)

/** Food thrown away or spoiled. [value] is its cost, for information only (already paid as an expense). */
@Entity(tableName = "waste", indices = [Index("date")])
data class Waste(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val item: String,
    val quantity: Double?,
    val unit: String = "",
    val value: Double,
    val date: Long,
    val reason: String = "",
)

@Entity(tableName = "notes")
data class Note(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val createdAt: Long,
    val pinned: Boolean = false,
    val done: Boolean = false,
)

@Entity(tableName = "health_cards")
data class HealthCard(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val cardExpiry: Long?,
    val courseExpiry: Long?,
    val note: String = "",
)

data class ExpenseWithCategory(
    val id: Long,
    val categoryId: Long,
    val categoryName: String,
    val amount: Double,
    val date: Long,
    val note: String,
    val item: String,
    val quantity: Double?,
    val unit: String,
    val supplierId: Long?,
    val credit: Boolean,
    val isFoodCost: Boolean,
)

data class CategoryTotal(
    val name: String,
    val total: Double,
    val isFoodCost: Boolean,
)

data class SupplierBalance(
    val supplier: Supplier,
    val creditPurchases: Double,
    val payments: Double,
) {
    val owed: Double get() = creditPurchases - payments
}

/** One turn cleaning the workers' housing; [date] is an epoch day (Saturday or Tuesday by default). */
@Entity(tableName = "cleaning_duties", indices = [Index("date")])
data class CleaningDuty(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val date: Long,
)

/** A worker's WhatsApp number, by name, for sending cleaning turns straight to them. */
@Entity(tableName = "worker_phones")
data class WorkerPhone(
    @PrimaryKey val name: String,
    val phone: String,
)
