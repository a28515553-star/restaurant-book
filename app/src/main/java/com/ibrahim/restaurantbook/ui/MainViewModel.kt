package com.ibrahim.restaurantbook.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ibrahim.restaurantbook.data.AppDatabase
import com.ibrahim.restaurantbook.data.Category
import com.ibrahim.restaurantbook.data.CategoryTotal
import com.ibrahim.restaurantbook.data.Employee
import com.ibrahim.restaurantbook.data.Expense
import com.ibrahim.restaurantbook.data.ExpenseWithCategory
import com.ibrahim.restaurantbook.data.HealthCard
import com.ibrahim.restaurantbook.data.Income
import com.ibrahim.restaurantbook.data.Note
import com.ibrahim.restaurantbook.data.Salary
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

/** An employee's position for the selected month. Negative [remaining] is an advance (سلفة). */
data class EmployeeStatus(
    val employee: Employee,
    val withdrawals: List<Salary>,
    val withdrawn: Double,
    val carriedAdvance: Double,
    val remaining: Double,
)

/** Quantity bought of one item in the selected month, e.g. فول / كيس: 50 + 20 = 70. */
data class QuantityRow(
    val name: String,
    val unit: String,
    val quantity: Double,
    val cost: Double,
    val previousQuantity: Double,
    val entries: List<ExpenseWithCategory>,
) {
    val unitPrice: Double get() = if (quantity > 0) cost / quantity else 0.0
}

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val db = AppDatabase.get(app)
    private val categoryDao = db.categoryDao()
    private val expenseDao = db.expenseDao()
    private val salaryDao = db.salaryDao()
    private val incomeDao = db.incomeDao()
    private val employeeDao = db.employeeDao()
    private val noteDao = db.noteDao()
    private val healthCardDao = db.healthCardDao()
    private val prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _month = MutableStateFlow(YearMonth.now())
    val month: StateFlow<YearMonth> = _month.asStateFlow()

    private val _salariesHidden = MutableStateFlow(prefs.getBoolean(KEY_HIDE_SALARIES, false))
    val salariesHidden: StateFlow<Boolean> = _salariesHidden.asStateFlow()

    private fun <T> Flow<T>.state(initial: T): StateFlow<T> =
        stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)

    private fun <T> perMonth(initial: T, query: (start: Long, end: Long) -> Flow<T>): StateFlow<T> =
        _month.flatMapLatest { m -> query(m.atDay(1).toEpochDay(), m.atEndOfMonth().toEpochDay()) }
            .state(initial)

    val categories: StateFlow<List<Category>> = categoryDao.observeAll().state(emptyList())
    val units: StateFlow<List<String>> = expenseDao.observeUnits().state(emptyList())
    val items: StateFlow<List<String>> = expenseDao.observeItems().state(emptyList())

    val expenses: StateFlow<List<ExpenseWithCategory>> = perMonth(emptyList(), expenseDao::observeRange)
    val categoryTotals: StateFlow<List<CategoryTotal>> = perMonth(emptyList(), expenseDao::observeTotalsByCategory)
    val withdrawals: StateFlow<List<Salary>> = perMonth(emptyList(), salaryDao::observeRange)
    val incomes: StateFlow<List<Income>> = perMonth(emptyList(), incomeDao::observeRange)
    val notes: StateFlow<List<Note>> = noteDao.observeAll().state(emptyList())
    val healthCards: StateFlow<List<HealthCard>> = healthCardDao.observeAll().state(emptyList())
    val employees: StateFlow<List<Employee>> = employeeDao.observeAll().state(emptyList())

    val employeeStatuses: StateFlow<List<EmployeeStatus>> =
        _month.flatMapLatest { m ->
            combine(employeeDao.observeAll(), salaryDao.observeUntil(m.atEndOfMonth().toEpochDay())) { emps, ws ->
                emps.map { statusFor(it, ws.filter { w -> w.employeeName == it.name }, m) }
            }
        }.state(emptyList())

    val quantities: StateFlow<List<QuantityRow>> =
        _month.flatMapLatest { m ->
            val prev = m.minusMonths(1)
            expenseDao.observeWithQuantity(prev.atDay(1).toEpochDay(), m.atEndOfMonth().toEpochDay())
                .map { rows -> quantityRows(rows, m) }
        }.state(emptyList())

    fun previousMonth() { _month.value = _month.value.minusMonths(1) }
    fun nextMonth() { _month.value = _month.value.plusMonths(1) }

    fun setSalariesHidden(hidden: Boolean) {
        _salariesHidden.value = hidden
        prefs.edit().putBoolean(KEY_HIDE_SALARIES, hidden).apply()
    }

    // --- Expenses ---

    fun saveExpense(e: Expense) = viewModelScope.launch {
        if (e.id == 0L) expenseDao.insert(e) else expenseDao.update(e)
    }

    fun deleteExpense(id: Long) = viewModelScope.launch { expenseDao.deleteById(id) }

    /** Returns the id of the category with this name, creating it if needed. */
    fun addCategory(name: String, onDone: (Long) -> Unit) = viewModelScope.launch {
        val clean = name.trim()
        if (clean.isEmpty()) return@launch
        val existing = categoryDao.findByName(clean)
        onDone(existing?.id ?: categoryDao.insert(Category(name = clean)))
    }

    /** Only unused categories can be deleted, so old expenses keep their category. */
    fun deleteCategory(category: Category, onResult: (deleted: Boolean) -> Unit) = viewModelScope.launch {
        if (categoryDao.usageCount(category.id) > 0) {
            onResult(false)
        } else {
            categoryDao.delete(category)
            onResult(true)
        }
    }

    // --- Employees and withdrawals ---

    /** [onResult] gets false when another employee already has this name. */
    fun saveEmployee(before: Employee?, after: Employee, onResult: (Boolean) -> Unit) = viewModelScope.launch {
        val clash = employeeDao.findByName(after.name)
        if (clash != null && clash.id != after.id) {
            onResult(false)
            return@launch
        }
        if (before == null) employeeDao.insert(after) else employeeDao.updateWithRename(before, after)
        onResult(true)
    }

    fun deleteEmployee(employee: Employee) = viewModelScope.launch { employeeDao.deleteWithWithdrawals(employee) }

    fun saveWithdrawal(w: Salary) = viewModelScope.launch {
        if (w.id == 0L) salaryDao.insert(w) else salaryDao.update(w)
    }

    fun deleteWithdrawal(w: Salary) = viewModelScope.launch { salaryDao.delete(w) }

    // --- Income ---

    fun saveIncome(id: Long, amount: Double, date: LocalDate, note: String) =
        viewModelScope.launch {
            val i = Income(id, amount, date.toEpochDay(), note.trim())
            if (id == 0L) incomeDao.insert(i) else incomeDao.update(i)
        }

    fun deleteIncome(income: Income) = viewModelScope.launch { incomeDao.delete(income) }

    // --- Notes ---

    fun saveNote(note: Note) = viewModelScope.launch {
        if (note.id == 0L) noteDao.insert(note) else noteDao.update(note)
    }

    fun deleteNote(note: Note) = viewModelScope.launch { noteDao.delete(note) }

    // --- Health cards ---

    fun saveHealthCard(card: HealthCard) = viewModelScope.launch {
        if (card.id == 0L) healthCardDao.insert(card) else healthCardDao.update(card)
    }

    fun deleteHealthCard(card: HealthCard) = viewModelScope.launch { healthCardDao.delete(card) }

    companion object {
        private const val KEY_HIDE_SALARIES = "hide_salaries"

        /**
         * Walks month by month from the employee's start: each month's salary minus that
         * month's withdrawals. An overdraw becomes an advance carried into the next month;
         * an unspent balance is assumed paid out at month end and is not carried.
         */
        fun statusFor(e: Employee, ws: List<Salary>, month: YearMonth): EmployeeStatus {
            val startMonth = YearMonth.from(LocalDate.ofEpochDay(e.startDate))
            val byMonth = ws.groupBy { YearMonth.from(LocalDate.ofEpochDay(it.date)) }
            val firstMonth = (byMonth.keys + startMonth).min()
            fun salaryIn(m: YearMonth) = if (m < startMonth) 0.0 else e.monthlySalary
            fun withdrawnIn(m: YearMonth) = byMonth[m].orEmpty().sumOf { it.amount }

            var advance = 0.0
            var m = firstMonth
            while (m < month) {
                val rem = salaryIn(m) - withdrawnIn(m) - advance
                advance = if (rem < 0) -rem else 0.0
                m = m.plusMonths(1)
            }
            val thisMonth = byMonth[month].orEmpty().sortedByDescending { it.date }
            val withdrawn = withdrawnIn(month)
            return EmployeeStatus(
                employee = e,
                withdrawals = thisMonth,
                withdrawn = withdrawn,
                carriedAdvance = advance,
                remaining = salaryIn(month) - withdrawn - advance,
            )
        }

        fun quantityRows(rows: List<ExpenseWithCategory>, month: YearMonth): List<QuantityRow> {
            val start = month.atDay(1).toEpochDay()
            return rows.groupBy { (it.item.ifBlank { it.categoryName }) to it.unit }
                .mapNotNull { (key, list) ->
                    val current = list.filter { it.date >= start }
                    if (current.isEmpty()) return@mapNotNull null
                    QuantityRow(
                        name = key.first,
                        unit = key.second,
                        quantity = current.sumOf { it.quantity ?: 0.0 },
                        cost = current.sumOf { it.amount },
                        previousQuantity = list.filter { it.date < start }.sumOf { it.quantity ?: 0.0 },
                        entries = current,
                    )
                }
                .sortedByDescending { it.cost }
        }
    }
}
