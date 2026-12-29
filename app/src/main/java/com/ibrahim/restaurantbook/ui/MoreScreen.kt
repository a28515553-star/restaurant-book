package com.ibrahim.restaurantbook.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun MoreScreen(vm: MainViewModel, onOpen: (Screen) -> Unit) {
    val cards by vm.healthCards.collectAsStateWithLifecycle()
    val notes by vm.notes.collectAsStateWithLifecycle()
    val expiring = cards.count { it.needsAttention() }
    val openNotes = notes.count { !it.done }
    val balances by vm.supplierBalances.collectAsStateWithLifecycle()
    val owed = balances.sumOf { it.owed.coerceAtLeast(0.0) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        MoreItem(Screen.REPORT, "الدخل والمصروفات والرواتب، والربح أو الخسارة", Terracotta, null, onOpen)
        MoreItem(Screen.QUANTITIES, "كم كيس وكرتون اشتريت هذا الشهر من كل صنف", Brass, null, onOpen)
        MoreItem(
            Screen.HEALTH_CARDS,
            "انتهاء الكرت الصحي والدراسة لكل عامل",
            if (expiring > 0) LossRed else ProfitGreen,
            if (expiring > 0) "$expiring تحتاج تجديد" else null,
            onOpen,
        )
        MoreItem(Screen.NOTES, "طلبيات ومواعيد وأشياء للمتابعة", SalaryBlue, if (openNotes > 0) "$openNotes" else null, onOpen)
        MoreItem(
            Screen.SUPPLIERS,
            "المشتريات الآجلة والدفعات، وكم عليك لكل مورد",
            if (owed > 0) LossRed else Terracotta,
            if (owed > 0) "عليك ${formatAmount(owed)}" else null,
            onOpen,
        )
        MoreItem(Screen.RECURRING, "الإيجار والكهرباء وغيرها تنضاف تلقائياً كل شهر", ExpenseRed, null, onOpen)
        MoreItem(Screen.WASTE, "الأكل اللي انرمى أو خرب وقيمته", LossRed, null, onOpen)
        MoreItem(Screen.CLEANING, "دور نظافة السكن كل سبت وثلاثاء، ويرسل للواتساب", Terracotta, null, onOpen)
        MoreItem(Screen.SETTINGS, "قفل التطبيق، النسخة الاحتياطية، التنبيهات", Ink, null, onOpen)
    }
}

@Composable
private fun MoreItem(screen: Screen, description: String, color: Color, badge: String?, onOpen: (Screen) -> Unit) {
    AppCard(onClick = { onOpen(screen) }) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBadge(screen.icon, color, size = 44)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(screen.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (badge != null) StatusPill(badge, color)
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outline,
            )
        }
    }
}
