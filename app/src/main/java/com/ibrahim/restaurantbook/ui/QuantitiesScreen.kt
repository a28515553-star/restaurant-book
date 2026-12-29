package com.ibrahim.restaurantbook.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun QuantitiesScreen(vm: MainViewModel) {
    val rows by vm.quantities.collectAsStateWithLifecycle()
    var expanded by remember { mutableStateOf<String?>(null) }

    LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text(
                "كل مصروف تكتب له كمية يُجمع هنا حسب الصنف. مثلاً 50 كيس فول أول الشهر و20 في نصه = 70 كيس.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (rows.isEmpty()) {
            item { EmptyState("لا توجد كميات في هذا الشهر.\nعند إضافة مصروف اكتب الصنف والكمية والوحدة.") }
        }
        items(rows, key = { it.name + "|" + it.unit }) { r ->
            val key = r.name + "|" + r.unit
            AppCard(onClick = { expanded = if (expanded == key) null else key }) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(Icons.Filled.ShoppingCart, Brass)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            r.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            formatQuantity(r.quantity, r.unit),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = Terracotta,
                        )
                    }
                    Row {
                        Text("التكلفة: ${formatAmount(r.cost)}", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        if (r.unit.isNotBlank()) {
                            Text("سعر ال${r.unit}: ${formatAmount(r.unitPrice)}", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    ComparisonLine(r)
                    if (expanded == key) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        r.entries.sortedBy { it.date }.forEach { e ->
                            Row {
                                Text(formatDay(e.date), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                                Text(
                                    "${formatQuantity(e.quantity ?: 0.0, e.unit)} · ${formatAmount(e.amount)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    } else if (r.entries.size > 1) {
                        Text(
                            "${r.entries.size} مرات شراء · اضغط للتفاصيل",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ComparisonLine(r: QuantityRow) {
    if (r.previousQuantity <= 0) return
    val diff = r.quantity - r.previousQuantity
    val text = when {
        diff > 0 -> "أكثر من الشهر الماضي بـ ${formatQuantity(diff, r.unit)}"
        diff < 0 -> "أقل من الشهر الماضي بـ ${formatQuantity(-diff, r.unit)}"
        else -> "نفس كمية الشهر الماضي"
    }
    StatusPill(text, if (diff > 0) WarnAmber else ProfitGreen)
}
