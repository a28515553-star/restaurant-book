package com.ibrahim.restaurantbook.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ibrahim.restaurantbook.data.AppDatabase
import com.ibrahim.restaurantbook.data.Category
import com.ibrahim.restaurantbook.data.CategoryTotal
import com.ibrahim.restaurantbook.data.Employee
import com.ibrahim.restaurantbook.data.Expense
import com.ibrahim.restaurantbook.data.ExpenseWithCategory
import com.ibrahim.restaurantbook.data.HealthCard
import com.ibrahim.restaurantbook.data.CleaningDuty
import com.ibrahim.restaurantbook.data.WorkerPhone
import com.ibrahim.restaurantbook.data.Income
import com.ibrahim.restaurantbook.data.Backup
import com.ibrahim.restaurantbook.data.Note
import com.ibrahim.restaurantbook.data.RecurringExpense
import com.ibrahim.restaurantbook.data.Salary
import com.ibrahim.restaurantbook.data.Supplier
import com.ibrahim.restaurantbook.data.SupplierBalance
import com.ibrahim.restaurantbook.data.SupplierPayment
import com.ibrahim.restaurantbook.data.Waste
import com.ibrahim.restaurantbook.platform.Recurring
import com.ibrahim.restaurantbook.platform.Reports
import com.ibrahim.restaurantbook.platform.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

/** Net result of one day (income after commission, minus expenses and withdrawals). */
data class DayNet(val date: LocalDate, val income: Double, val costs: Double) {
    val net: Double get() = income - costs
}

/** An employee's position for the selected month. Negative [remaining] is an advance (سلفة). */
data class EmployeeStatus(
    val employee: Employee,
    val withdrawals: List<Salary>,
    val withdrawn: Double,
    val carriedAdvance: Double,
    val remaining: Double,
)

/** Everything the monthly report, the PDF and the Excel export show. */
data class MonthReport(
    val month: YearMonth,
    val incomes: List<Income>,
    val categoryTotals: List<CategoryTotal>,
    val withdrawals: List<Salary>,
    val waste: List<Waste>,
) {
    val grossIncome = incomes.sumOf { it.amount }
    val commissions = incomes.sumOf { it.commission }
    val netIncome = grossIncome - commissions
    val byMethod: List<Pair<String, Double>> =
        incomes.groupBy { it.method }.map { (k, v) -> k to v.sumOf { it.amount } }.sortedByDescending { it.second }
    val byDeliveryApp: List<Triple<String, Double, Double>> =
        incomes.filter { it.method == com.ibrahim.restaurantbook.data.INCOME_DELIVERY }
            .groupBy { it.source.ifBlank { "توصيل" } }
            .map { (k, v) -> Triple(k, v.sumOf { it.amount }, v.sumOf { it.commission }) }
    val expenses = categoryTotals.sumOf { it.total }
    val foodCost = categoryTotals.filter { it.isFoodCost }.sumOf { it.total }
    /** Raw materials as a share of sales; null when there are no sales yet. */
    val foodCostPercent: Double? = if (grossIncome > 0) foodCost / grossIncome * 100 else null
    val salaries = withdrawals.sumOf { it.amount }
    val byEmployee: List<Pair<String, Double>> =
        withdrawals.groupBy { it.employeeName }.map { (k, v) -> k to v.sumOf { it.amount } }.sortedByDescending { it.second }
    val wasteValue = waste.sumOf { it.value }
    val costs = commissions + expenses + salaries
    val net = grossIncome - costs
}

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
    private val cleaningDao = db.cleaningDao()
    private val workerPhoneDao = db.workerPhoneDao()
    private val recurringDao = db.recurringDao()
    private val supplierDao = db.supplierDao()
    private val wasteDao = db.wasteDao()
    val settings = SettingsStore(app)

    private val _month = MutableStateFlow(YearMonth.now())
    val month: StateFlow<YearMonth> = _month.asStateFlow()

    private val _salariesHidden = MutableStateFlow(settings.salariesHidden)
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
    val cleaning: StateFlow<List<CleaningDuty>> = cleaningDao.observeAll().state(emptyList())
    val workerPhones: StateFlow<Map<String, String>> =
        workerPhoneDao.observeAll().map { list -> list.associate { it.name to it.phone } }.state(emptyMap())
    val employees: StateFlow<List<Employee>> = employeeDao.observeAll().state(emptyList())
    val waste: StateFlow<List<Waste>> = perMonth(emptyList(), wasteDao::observeRange)
    val recurring: StateFlow<List<RecurringExpense>> = recurringDao.observeAll().state(emptyList())
    val suppliers: StateFlow<List<Supplier>> = supplierDao.observeAll().state(emptyList())
    val supplierPayments: StateFlow<List<SupplierPayment>> = supplierDao.observePayments().state(emptyList())
    val supplierPurchases: StateFlow<List<ExpenseWithCategory>> = expenseDao.observeSupplierPurchases().state(emptyList())

    val supplierBalances: StateFlow<List<SupplierBalance>> =
        combine(supplierDao.observeAll(), expenseDao.observeSupplierPurchases(), supplierDao.observePayments()) { ss, buys, pays ->
            ss.map { sup ->
                SupplierBalance(
                    supplier = sup,
                    creditPurchases = buys.filter { it.supplierId == sup.id && it.credit }.sumOf { it.amount },
                    payments = pays.filter { it.supplierId == sup.id }.sumOf { it.amount },
                )
            }.sortedByDescending { it.owed }
        }.state(emptyList())

    val report: StateFlow<MonthReport> =
        combine(_month, incomes, categoryTotals, withdrawals, waste) { m, i, c, w, ws -> MonthReport(m, i, c, w, ws) }
            .state(MonthReport(YearMonth.now(), emptyList(), emptyList(), emptyList(), emptyList()))

    /** The month before the selected one, for the "compared with last month" trend. */
    val previousReport: StateFlow<MonthReport?> =
        _month.flatMapLatest { m ->
            val p = m.minusMonths(1)
            val start = p.atDay(1).toEpochDay()
            val end = p.atEndOfMonth().toEpochDay()
            combine(
                incomeDao.observeRange(start, end),
                expenseDao.observeTotalsByCategory(start, end),
                salaryDao.observeRange(start, end),
                wasteDao.observeRange(start, end),
            ) { i, c, w, ws -> MonthReport(p, i, c, w, ws) }
        }.state(null)

    /** This week, Saturday to Friday, day by day, for the home chart. */
    val week: StateFlow<List<DayNet>> = run {
        val first = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.SATURDAY))
        val start = first.toEpochDay()
        val end = start + 6
        combine(
            incomeDao.observeRange(start, end),
            expenseDao.observeRange(start, end),
            salaryDao.observeRange(start, end),
        ) { incs, exps, wds ->
            (0L..6L).map { offset ->
                val day = start + offset
                DayNet(
                    date = LocalDate.ofEpochDay(day),
                    income = incs.filter { it.date == day }.sumOf { it.amount - it.commission },
                    costs = exps.filter { it.date == day }.sumOf { it.amount } +
                        wds.filter { it.date == day }.sumOf { it.amount },
                )
            }
        }.state(emptyList())
    }

    init {
        viewModelScope.launch { Recurring.apply(db) }
    }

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
        settings.salariesHidden = hidden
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

    /**
     * Saves what the owner approved on the photo review screen. Expenses come with the name of a
     * new category when their categoryId is NEW_CATEGORY_ID; each new name is created once.
     */
    fun saveScanned(
        expenses: List<Pair<String, Expense>>,
        incomes: List<Income>,
        withdrawals: List<Salary>,
        onDone: () -> Unit,
    ) = viewModelScope.launch {
        val newIds = mutableMapOf<String, Long>()
        for ((newName, e) in expenses) {
            var categoryId = e.categoryId
            if (categoryId < 0) {
                val clean = newName.trim().ifEmpty { "متفرقات" }
                categoryId = newIds.getOrPut(clean) { categoryDao.findByName(clean)?.id ?: categoryDao.insert(Category(name = clean)) }
            }
            expenseDao.insert(e.copy(id = 0, categoryId = categoryId))
        }
        for (i in incomes) incomeDao.insert(i.copy(id = 0))
        for (w in withdrawals) salaryDao.insert(w.copy(id = 0))
        onDone()
    }

    // --- Income ---

    fun saveIncome(income: Income) = viewModelScope.launch {
        if (income.method == com.ibrahim.restaurantbook.data.INCOME_DELIVERY && income.source.isNotBlank() && income.amount > 0) {
            settings.setCommission(income.source, income.commission / income.amount * 100)
        }
        if (income.id == 0L) incomeDao.insert(income) else incomeDao.update(income)
    }

    fun deleteIncome(income: Income) = viewModelScope.launch { incomeDao.delete(income) }

    // --- Categories (food cost flag) ---

    fun setFoodCost(category: Category, isFoodCost: Boolean) =
        viewModelScope.launch { categoryDao.update(category.copy(isFoodCost = isFoodCost)) }

    // --- Fixed monthly expenses ---

    fun saveRecurring(r: RecurringExpense) = viewModelScope.launch {
        if (r.id == 0L) recurringDao.insert(r) else recurringDao.update(r)
        Recurring.apply(db)
    }

    fun deleteRecurring(r: RecurringExpense) = viewModelScope.launch { recurringDao.delete(r) }

    // --- Suppliers ---

    fun saveSupplier(s: Supplier, onResult: (Boolean) -> Unit) = viewModelScope.launch {
        val clash = supplierDao.findByName(s.name)
        if (clash != null && clash.id != s.id) {
            onResult(false)
            return@launch
        }
        if (s.id == 0L) supplierDao.insert(s) else supplierDao.update(s)
        onResult(true)
    }

    fun deleteSupplier(s: Supplier) = viewModelScope.launch { supplierDao.deleteSupplier(s) }

    fun savePayment(p: SupplierPayment) = viewModelScope.launch {
        if (p.id == 0L) supplierDao.insertPayment(p) else supplierDao.updatePayment(p)
    }

    fun deletePayment(p: SupplierPayment) = viewModelScope.launch { supplierDao.deletePayment(p) }

    // --- Waste ---

    fun saveWaste(w: Waste) = viewModelScope.launch {
        if (w.id == 0L) wasteDao.insert(w) else wasteDao.update(w)
    }

    fun deleteWaste(w: Waste) = viewModelScope.launch { wasteDao.delete(w) }

    // --- Backup, Excel and PDF ---

    fun exportBackup(uri: Uri, onDone: (String) -> Unit) = viewModelScope.launch {
        val message = runCatching {
            withContext(Dispatchers.IO) {
                val json = Backup.export(db)
                getApplication<Application>().contentResolver.openOutputStream(uri)!!.use { it.write(json.toByteArray()) }
            }
        }.fold({ "تم حفظ النسخة الاحتياطية" }, { "تعذّر الحفظ: ${it.message}" })
        onDone(message)
    }

    fun restoreBackup(uri: Uri, onDone: (String) -> Unit) = viewModelScope.launch {
        val message = runCatching {
            withContext(Dispatchers.IO) {
                val json = getApplication<Application>().contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
                Backup.restore(db, json)
            }
        }.fold({ "تمت استعادة البيانات" }, { "تعذّرت الاستعادة: ${it.message}" })
        onDone(message)
    }

    fun exportExcel(uri: Uri, onDone: (String) -> Unit) = viewModelScope.launch {
        val r = report.value
        val ex = expenses.value
        val message = runCatching {
            withContext(Dispatchers.IO) {
                getApplication<Application>().contentResolver.openOutputStream(uri)!!.use {
                    Reports.excel(r, ex, quantities.value).write(it)
                }
            }
        }.fold({ "تم تصدير ملف Excel" }, { "تعذّر التصدير: ${it.message}" })
        onDone(message)
    }

    /** Builds the month's PDF and returns a shareable content Uri. */
    suspend fun buildPdf(): Uri = withContext(Dispatchers.IO) {
        Reports.pdf(getApplication(), report.value, quantities.value, salariesHidden.value)
    }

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

    // --- Cleaning schedule ---

    fun saveCleaning(duty: CleaningDuty) = viewModelScope.launch {
        if (duty.id == 0L) cleaningDao.insert(duty) else cleaningDao.update(duty)
    }

    fun deleteCleaning(duty: CleaningDuty) = viewModelScope.launch { cleaningDao.delete(duty) }

    fun savePhone(name: String, phone: String) = viewModelScope.launch {
        if (phone.isBlank()) workerPhoneDao.delete(name) else workerPhoneDao.upsert(WorkerPhone(name, phone.trim()))
    }

    companion object {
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
