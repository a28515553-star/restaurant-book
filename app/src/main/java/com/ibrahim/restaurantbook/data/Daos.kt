package com.ibrahim.restaurantbook.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY id")
    fun observeAll(): Flow<List<Category>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(category: Category): Long

    @Query("SELECT * FROM categories WHERE name = :name LIMIT 1")
    suspend fun findByName(name: String): Category?

    @Query("SELECT COUNT(*) FROM expenses WHERE categoryId = :categoryId")
    suspend fun usageCount(categoryId: Long): Int

    @Delete
    suspend fun delete(category: Category)
}

private const val EXPENSE_COLUMNS =
    "e.id, e.categoryId, c.name AS categoryName, e.amount, e.date, e.note, e.item, e.quantity, e.unit"

@Dao
interface ExpenseDao {
    @Query(
        """
        SELECT $EXPENSE_COLUMNS
        FROM expenses e JOIN categories c ON c.id = e.categoryId
        WHERE e.date BETWEEN :start AND :end
        ORDER BY e.date DESC, e.id DESC
        """
    )
    fun observeRange(start: Long, end: Long): Flow<List<ExpenseWithCategory>>

    @Query(
        """
        SELECT c.name AS name, SUM(e.amount) AS total
        FROM expenses e JOIN categories c ON c.id = e.categoryId
        WHERE e.date BETWEEN :start AND :end
        GROUP BY c.id
        ORDER BY total DESC
        """
    )
    fun observeTotalsByCategory(start: Long, end: Long): Flow<List<CategoryTotal>>

    /** Purchases with a quantity, for the quantities screen (this month and the one before). */
    @Query(
        """
        SELECT $EXPENSE_COLUMNS
        FROM expenses e JOIN categories c ON c.id = e.categoryId
        WHERE e.quantity IS NOT NULL AND e.date BETWEEN :start AND :end
        ORDER BY e.date DESC, e.id DESC
        """
    )
    fun observeWithQuantity(start: Long, end: Long): Flow<List<ExpenseWithCategory>>

    @Query("SELECT DISTINCT unit FROM expenses WHERE unit != '' ORDER BY unit")
    fun observeUnits(): Flow<List<String>>

    @Query("SELECT DISTINCT item FROM expenses WHERE item != '' ORDER BY item")
    fun observeItems(): Flow<List<String>>

    @Insert
    suspend fun insert(expense: Expense)

    @Update
    suspend fun update(expense: Expense)

    @Query("DELETE FROM expenses WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface EmployeeDao {
    @Query("SELECT * FROM employees ORDER BY archived, name")
    fun observeAll(): Flow<List<Employee>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(employee: Employee): Long

    @Update
    suspend fun update(employee: Employee)

    @Query("SELECT * FROM employees WHERE name = :name LIMIT 1")
    suspend fun findByName(name: String): Employee?

    @Query("UPDATE salaries SET employeeName = :newName WHERE employeeName = :oldName")
    suspend fun renameWithdrawals(oldName: String, newName: String)

    @Query("DELETE FROM salaries WHERE employeeName = :name")
    suspend fun deleteWithdrawals(name: String)

    @Delete
    suspend fun delete(employee: Employee)

    @Transaction
    suspend fun updateWithRename(before: Employee, after: Employee) {
        if (before.name != after.name) renameWithdrawals(before.name, after.name)
        update(after)
    }

    @Transaction
    suspend fun deleteWithWithdrawals(employee: Employee) {
        deleteWithdrawals(employee.name)
        delete(employee)
    }
}

@Dao
interface SalaryDao {
    @Query("SELECT * FROM salaries WHERE date BETWEEN :start AND :end ORDER BY date DESC, id DESC")
    fun observeRange(start: Long, end: Long): Flow<List<Salary>>

    /** All withdrawals up to [end]; needed to carry advances from month to month. */
    @Query("SELECT * FROM salaries WHERE date <= :end ORDER BY date")
    fun observeUntil(end: Long): Flow<List<Salary>>

    @Insert
    suspend fun insert(salary: Salary)

    @Update
    suspend fun update(salary: Salary)

    @Delete
    suspend fun delete(salary: Salary)
}

@Dao
interface IncomeDao {
    @Query("SELECT * FROM incomes WHERE date BETWEEN :start AND :end ORDER BY date DESC, id DESC")
    fun observeRange(start: Long, end: Long): Flow<List<Income>>

    @Insert
    suspend fun insert(income: Income)

    @Update
    suspend fun update(income: Income)

    @Delete
    suspend fun delete(income: Income)
}

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes ORDER BY done, pinned DESC, createdAt DESC")
    fun observeAll(): Flow<List<Note>>

    @Insert
    suspend fun insert(note: Note)

    @Update
    suspend fun update(note: Note)

    @Delete
    suspend fun delete(note: Note)
}

@Dao
interface HealthCardDao {
    @Query("SELECT * FROM health_cards ORDER BY name")
    fun observeAll(): Flow<List<HealthCard>>

    @Insert
    suspend fun insert(card: HealthCard)

    @Update
    suspend fun update(card: HealthCard)

    @Delete
    suspend fun delete(card: HealthCard)
}
