package com.ibrahim.restaurantbook.platform

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.ibrahim.restaurantbook.data.ExpenseWithCategory
import com.ibrahim.restaurantbook.data.Xlsx
import com.ibrahim.restaurantbook.ui.MonthReport
import com.ibrahim.restaurantbook.ui.QuantityRow
import com.ibrahim.restaurantbook.ui.formatAmount
import com.ibrahim.restaurantbook.ui.formatMonth
import com.ibrahim.restaurantbook.ui.formatQuantity
import com.ibrahim.restaurantbook.ui.formatSigned
import java.io.File
import java.time.LocalDate

/** The monthly report as a shareable PDF, and the month's entries as an Excel workbook. */
object Reports {
    fun excel(r: MonthReport, expenses: List<ExpenseWithCategory>, quantities: List<QuantityRow>): Xlsx {
        fun date(epochDay: Long) = LocalDate.ofEpochDay(epochDay).toString()
        val summary = buildList<List<Any?>> {
            add(listOf("البند", "المبلغ"))
            add(listOf("إجمالي المبيعات", r.grossIncome))
            r.byMethod.forEach { (m, v) -> add(listOf("  $m", v)) }
            add(listOf("عمولات تطبيقات التوصيل", r.commissions))
            add(listOf("المصروفات", r.expenses))
            add(listOf("الرواتب (المسحوبات)", r.salaries))
            add(listOf(if (r.net >= 0) "صافي الربح" else "صافي الخسارة", r.net))
            r.foodCostPercent?.let { add(listOf("نسبة تكلفة الأكل %", Math.round(it * 10) / 10.0)) }
            add(listOf("قيمة الهدر", r.wasteValue))
            add(emptyList())
            add(listOf("نوع المصروف", "المجموع"))
            r.categoryTotals.forEach { add(listOf(it.name, it.total)) }
        }
        return Xlsx()
            .sheet("الملخص", summary)
            .sheet(
                "المصروفات",
                listOf(listOf("التاريخ", "النوع", "الصنف", "الكمية", "الوحدة", "المبلغ", "آجل", "ملاحظة")) +
                    expenses.sortedBy { it.date }.map {
                        listOf(date(it.date), it.categoryName, it.item, it.quantity, it.unit, it.amount, if (it.credit) "نعم" else "", it.note)
                    },
            )
            .sheet(
                "الدخل",
                listOf(listOf("التاريخ", "الطريقة", "التطبيق", "المبلغ", "العمولة", "الصافي", "ملاحظة")) +
                    r.incomes.sortedBy { it.date }.map {
                        listOf(date(it.date), it.method, it.source, it.amount, it.commission, it.amount - it.commission, it.note)
                    },
            )
            .sheet(
                "الرواتب",
                listOf(listOf("التاريخ", "الموظف", "المبلغ", "ملاحظة")) +
                    r.withdrawals.sortedBy { it.date }.map { listOf(date(it.date), it.employeeName, it.amount, it.note) },
            )
            .sheet(
                "الكميات",
                listOf(listOf("الصنف", "الكمية", "الوحدة", "التكلفة", "سعر الوحدة")) +
                    quantities.map { listOf(it.name, it.quantity, it.unit, it.cost, Math.round(it.unitPrice * 100) / 100.0) },
            )
            .sheet(
                "الهدر",
                listOf(listOf("التاريخ", "الصنف", "الكمية", "الوحدة", "القيمة", "السبب")) +
                    r.waste.sortedBy { it.date }.map { listOf(date(it.date), it.item, it.quantity, it.unit, it.value, it.reason) },
            )
    }

    fun pdf(context: Context, r: MonthReport, quantities: List<QuantityRow>, hideSalaries: Boolean): Uri {
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 40f
        val right = pageWidth - margin
        var pageNumber = 0
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, ++pageNumber).create())
        var y = margin

        val title = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 22f; typeface = Typeface.DEFAULT_BOLD; color = Color.rgb(14, 110, 98); textAlign = Paint.Align.RIGHT
        }
        val heading = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 15f; typeface = Typeface.DEFAULT_BOLD; color = Color.rgb(15, 37, 35); textAlign = Paint.Align.RIGHT
        }
        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 12.5f; color = Color.rgb(15, 37, 35); textAlign = Paint.Align.RIGHT }
        val value = Paint(label).apply { textAlign = Paint.Align.LEFT; typeface = Typeface.DEFAULT_BOLD }
        val rule = Paint().apply { color = Color.rgb(220, 227, 223); strokeWidth = 1f }

        fun ensure(space: Float) {
            if (y + space > pageHeight - margin) {
                doc.finishPage(page)
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, ++pageNumber).create())
                y = margin
            }
        }
        fun line(text: String, amount: String, color: Int = Color.rgb(15, 37, 35)) {
            ensure(20f)
            y += 18f
            page.canvas.drawText(text, right, y, label)
            page.canvas.drawText(amount, margin, y, Paint(value).apply { this.color = color })
            page.canvas.drawLine(margin, y + 5f, right, y + 5f, rule)
        }
        fun section(text: String) {
            ensure(40f)
            y += 30f
            page.canvas.drawText(text, right, y, heading)
            y += 4f
        }

        val green = Color.rgb(27, 127, 59)
        val red = Color.rgb(198, 40, 40)
        y += 22f
        page.canvas.drawText("دفتر المطعم: تقرير ${formatMonth(r.month)}", right, y, title)

        section("النتيجة")
        line("إجمالي المبيعات", formatAmount(r.grossIncome), green)
        r.byMethod.forEach { (m, v) -> line("   $m", formatAmount(v)) }
        if (r.commissions > 0) line("عمولات تطبيقات التوصيل", formatAmount(r.commissions), red)
        line("المصروفات", formatAmount(r.expenses), red)
        line("الرواتب (المسحوبات)", if (hideSalaries) "مخفي" else formatAmount(r.salaries), red)
        line(if (r.net >= 0) "صافي الربح" else "صافي الخسارة", formatSigned(r.net), if (r.net >= 0) green else red)
        r.foodCostPercent?.let { line("نسبة تكلفة الأكل من المبيعات", "${"%.1f".format(it)}%") }
        if (r.wasteValue > 0) line("قيمة الهدر", formatAmount(r.wasteValue), red)

        if (r.categoryTotals.isNotEmpty()) {
            section("المصروفات حسب النوع")
            r.categoryTotals.forEach { line(it.name, formatAmount(it.total)) }
        }
        if (r.byDeliveryApp.isNotEmpty()) {
            section("تطبيقات التوصيل")
            r.byDeliveryApp.forEach { (app, sales, fee) -> line(app, "${formatAmount(sales)}  (عمولة ${formatAmount(fee)})") }
        }
        if (!hideSalaries && r.byEmployee.isNotEmpty()) {
            section("مسحوبات الموظفين")
            r.byEmployee.forEach { (name, v) -> line(name, formatAmount(v)) }
        }
        if (quantities.isNotEmpty()) {
            section("الكميات")
            quantities.forEach { line(it.name, "${formatQuantity(it.quantity, it.unit)} · ${formatAmount(it.cost)}") }
        }

        doc.finishPage(page)
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, "report-${r.month}.pdf")
        file.outputStream().use { doc.writeTo(it) }
        doc.close()
        return FileProvider.getUriForFile(context, context.packageName + ".files", file)
    }
}
