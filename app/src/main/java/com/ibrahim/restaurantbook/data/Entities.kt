package com.ibrahim.restaurantbook.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Dates are stored as LocalDate.toEpochDay() so month ranges are simple BETWEEN queries. */

@Entity(tableName = "categories", indices = [Index(value = ["name"], unique = true)])
data class Category(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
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

@Entity(tableName = "incomes", indices = [Index("date")])
data class Income(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val amount: Double,
    val date: Long,
    val note: String = "",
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
)

data class CategoryTotal(
    val name: String,
    val total: Double,
)
