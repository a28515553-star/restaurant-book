package com.ibrahim.restaurantbook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Shown instead of the app until the PIN (or fingerprint) is given. */
@Composable
fun LockScreen(check: (String) -> Boolean, onBiometric: (() -> Unit)?, onUnlocked: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { onBiometric?.invoke() }

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        IconBadge(Icons.Filled.Lock, Teal, size = 72)
        Text("دفتر المطعم", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("اكتب الرقم السري", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.widthIn(max = 320.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PinField(pin, "الرقم السري") {
                pin = it
                error = false
            }
            if (error) Text("الرقم غير صحيح", color = LossRed)
            Button(
                onClick = { if (check(pin)) onUnlocked() else { error = true; pin = "" } },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("فتح") }
            if (onBiometric != null) {
                TextButton(onClick = onBiometric, modifier = Modifier.fillMaxWidth()) { Text("الفتح بالبصمة") }
            }
        }
    }
}
