package com.ibrahim.restaurantbook.ui

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.ibrahim.restaurantbook.platform.AppLock
import com.ibrahim.restaurantbook.platform.DailyWorker
import java.time.LocalDate

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val lock = remember { AppLock(context) }
    var hasPin by remember { mutableStateOf(lock.hasPin) }
    var biometric by remember { mutableStateOf(lock.biometric) }
    var reminders by remember { mutableStateOf(vm.settings.remindersEnabled) }
    var settingPin by remember { mutableStateOf(false) }
    var confirmRestore by remember { mutableStateOf(false) }
    val toast: (String) -> Unit = { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
    val canBiometric = remember {
        BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
            BiometricManager.BIOMETRIC_SUCCESS
    }

    val saveBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.exportBackup(uri, toast)
    }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.restoreBackup(uri, toast)
    }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) toast("بدون السماح بالإشعارات ما تقدر توصلك التنبيهات")
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SettingsCard("قفل التطبيق", "رقم سري يُطلب عند فتح التطبيق، حتى ما يشوف أحد حساباتك.") {
            if (hasPin) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { settingPin = true }, modifier = Modifier.weight(1f)) { Text("تغيير الرقم") }
                    OutlinedButton(onClick = {
                        lock.clear()
                        hasPin = false
                        biometric = false
                        toast("تم إلغاء القفل")
                    }, modifier = Modifier.weight(1f)) { Text("إلغاء القفل", color = LossRed) }
                }
                if (canBiometric) {
                    SwitchRow("الفتح بالبصمة", biometric) {
                        lock.biometric = it
                        biometric = it
                    }
                }
            } else {
                FilledTonalButton(onClick = { settingPin = true }, modifier = Modifier.fillMaxWidth()) { Text("تفعيل القفل برقم سري") }
            }
        }

        SettingsCard("نسخة احتياطية", "احفظ كل بياناتك في ملف (في Google Drive أو أرسله لنفسك واتساب)، واسترجعها في أي جوال.") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = { saveBackup.launch("حسبة-${LocalDate.now()}.json") },
                    modifier = Modifier.weight(1f),
                ) { Text("حفظ نسخة") }
                OutlinedButton(onClick = { confirmRestore = true }, modifier = Modifier.weight(1f)) { Text("استعادة نسخة") }
            }
        }

        SettingsCard("التحديثات", "تنزيل آخر نسخة من حِسبة وتثبيتها فوق الحالية بدون ما تضيع البيانات.") {
            UpdateSection()
        }

        SettingsCard("قراءة الفواتير بالتصوير", "الخدمة اللي تقرأ صور الفواتير وأوراق الدخل والمصروفات، ومفتاحها. المفتاح يبقى في جوالك بس.") {
            ReaderKeyField(vm)
        }

        SettingsCard("التنبيهات", "إشعار قبل انتهاء الكرت الصحي أو الدراسة بـ30 و14 و7 و3 أيام ويوم واحد.") {
            SwitchRow("تنبيهات الكروت الصحية", reminders) {
                vm.settings.remindersEnabled = it
                reminders = it
                if (it) {
                    if (Build.VERSION.SDK_INT >= 33) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    DailyWorker.schedule(context)
                }
            }
        }

        SettingsCard("المظهر", "الوضع الفاتح أو الداكن، أو حسب إعداد الجوال.") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(ThemeMode.LIGHT to "☀️ فاتح", ThemeMode.DARK to "🌙 داكن", ThemeMode.SYSTEM to "📱 حسب الجوال").forEach { (mode, label) ->
                    val selected = themeMode == mode
                    androidx.compose.material3.Surface(
                        onClick = {
                            themeMode = mode
                            vm.settings.themeMode = mode.name
                        },
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                        color = if (selected) TerracottaSoft else Cream,
                        border = androidx.compose.foundation.BorderStroke(if (selected) 2.dp else 1.dp, if (selected) Terracotta else MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            label,
                            modifier = Modifier.padding(vertical = 14.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) Terracotta else Ink,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }

        SettingsCard("شكل الأرقام", "عرض المبالغ والتواريخ بالأرقام العربية (١٢٣) أو الإنجليزية (123).") {
            SwitchRow("أرقام عربية ١٢٣", arabicDigits) {
                vm.settings.arabicDigits = it
                arabicDigits = it
            }
        }

        SettingsCard("تصدير Excel", "من شاشة التقرير الشهري: زر \"Excel\" يصدّر الشهر كاملاً، وزر \"PDF\" يشارك التقرير على الواتساب.") {}
    }

    if (settingPin) {
        PinSetupDialog(onDismiss = { settingPin = false }) { pin ->
            lock.setPin(pin)
            hasPin = true
            settingPin = false
            toast("تم تفعيل القفل")
        }
    }
    if (confirmRestore) {
        AlertDialog(
            onDismissRequest = { confirmRestore = false },
            title = { Text("استعادة نسخة احتياطية") },
            text = { Text("ستُستبدل كل البيانات الموجودة الآن ببيانات الملف. يفضّل تحفظ نسخة من الحالية أولاً.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmRestore = false
                    openBackup.launch(arrayOf("application/json", "application/octet-stream", "text/plain"))
                }) { Text("اختيار الملف", color = LossRed) }
            },
            dismissButton = { TextButton(onClick = { confirmRestore = false }) { Text("إلغاء") } },
        )
    }
}

@Composable
private fun SettingsCard(title: String, description: String, content: @Composable () -> Unit) {
    AppCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            content()
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun PinSetupDialog(onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var pin by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("الرقم السري") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PinField(pin, "الرقم السري (4 إلى 8 أرقام)") { pin = it }
                PinField(again, "أعد كتابة الرقم") { again = it }
                error?.let { Text(it, color = LossRed) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                error = when {
                    pin.length !in 4..8 -> "الرقم لازم يكون من 4 إلى 8 أرقام"
                    pin != again -> "الرقمان غير متطابقين"
                    else -> null
                }
                if (error == null) onSave(pin)
            }) { Text("حفظ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
    )
}

@Composable
fun PinField(value: String, label: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> onChange(v.toAsciiDigits().filter { it in '0'..'9' }.take(8)) },
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        modifier = Modifier.fillMaxWidth(),
    )
}
