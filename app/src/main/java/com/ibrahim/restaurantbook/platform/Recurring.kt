package com.ibrahim.restaurantbook.platform

import com.ibrahim.restaurantbook.data.AppDatabase
import com.ibrahim.restaurantbook.data.Expense
import java.time.LocalDate
import java.time.YearMonth

/** Adds each active fixed monthly expense once its day of the month has come. */
object Recurring {
    fun monthIndex(m: YearMonth) = m.year * 12 + m.monthValue - 1
    private fun monthOf(index: Int): YearMonth = YearMonth.of(index / 12, index % 12 + 1)

    suspend fun apply(db: AppDatabase, today: LocalDate = LocalDate.now()) {
        val dao = db.recurringDao()
        val expenses = db.expenseDao()
        val current = monthIndex(YearMonth.from(today))
        for (r in dao.active()) {
            // A new rule starts with the current month; an old one catches up on missed months.
            var m = if (r.lastApplied == 0) current else r.lastApplied + 1
            var last = r.lastApplied
            while (m <= current) {
                val ym = monthOf(m)
                val day = r.dayOfMonth.coerceIn(1, ym.lengthOfMonth())
                if (m == current && today.dayOfMonth < day) break
                expenses.insert(
                    Expense(
                        categoryId = r.categoryId,
                        amount = r.amount,
                        date = ym.atDay(day).toEpochDay(),
                        note = r.note.ifBlank { "مصروف ثابت" },
                    ),
                )
                last = m
                m++
            }
            if (last != r.lastApplied) dao.update(r.copy(lastApplied = last))
        }
    }
}
