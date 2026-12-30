package com.ibrahim.restaurantbook.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ibrahim.restaurantbook.platform.UpdateStatus
import com.ibrahim.restaurantbook.platform.Updater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun statusText(s: UpdateStatus): String? = when (s) {
    UpdateStatus.Idle -> null
    UpdateStatus.Checking -> "أتحقق من التحديث…"
    is UpdateStatus.UpToDate -> "عندك آخر نسخة ✓"
    is UpdateStatus.Downloading -> "أنزّل التحديث… ${(s.fraction * 100).toInt()}٪"
    UpdateStatus.Installing -> "اضغط «تحديث» في النافذة اللي طلعت. بياناتك تبقى زي ما هي."
    UpdateStatus.NeedsPermission -> "فعّل «السماح من هذا المصدر» لحِسبة، وارجع واضغط تحديث مرة ثانية."
    is UpdateStatus.Failed -> "ما كمل التحديث: ${s.message}"
}

/** Home screen card, shown only when GitHub has a newer version than this one. */
@Composable
fun UpdateBanner() {
    val context = LocalContext.current
    var latest by remember { mutableStateOf<Long?>(null) }
    val status by Updater.status.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        Updater.init(context)
        latest = withContext(Dispatchers.IO) { Updater.latestVersion() }
    }
    val newer = latest?.let { it > Updater.installedVersion } == true
    if (!newer) return
    AppCard(container = OliveSoft) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("فيه تحديث جديد لحِسبة 🎉", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = OliveDeep)
            Text(
                statusText(status) ?: "تحدّث من هنا مباشرة بدون ما تنزّل الملف بنفسك.",
                style = MaterialTheme.typography.bodyMedium,
            )
            (status as? UpdateStatus.Downloading)?.let {
                LinearProgressIndicator(progress = { it.fraction }, modifier = Modifier.fillMaxWidth(), color = Olive)
            }
            UpdateButton(status, "حدّث الحين") { Updater.start(context) }
        }
    }
}

/** Settings card content: current version and a check-and-update button. */
@Composable
fun UpdateSection() {
    val context = LocalContext.current
    val status by Updater.status.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { Updater.init(context) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("النسخة الحالية: ${Updater.installedName}", style = MaterialTheme.typography.bodyMedium)
        statusText(status)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        (status as? UpdateStatus.Downloading)?.let {
            LinearProgressIndicator(progress = { it.fraction }, modifier = Modifier.fillMaxWidth(), color = Olive)
        }
        UpdateButton(status, "تحقق من التحديث وحدّث") { Updater.start(context) }
    }
}

@Composable
private fun UpdateButton(status: UpdateStatus, label: String, onClick: () -> Unit) {
    val busy = status == UpdateStatus.Checking || status is UpdateStatus.Downloading
    Row(verticalAlignment = Alignment.CenterVertically) {
        Button(
            onClick = onClick,
            enabled = !busy,
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(containerColor = Olive),
            modifier = Modifier.fillMaxWidth(),
        ) { Text(label, fontWeight = FontWeight.Bold) }
    }
}
