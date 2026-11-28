package com.ibrahim.restaurantbook.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ibrahim.restaurantbook.data.Note
import java.time.LocalDate

@Composable
fun NotesScreen(vm: MainViewModel) {
    val notes by vm.notes.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Note?>(null) }
    var deleting by remember { mutableStateOf<Note?>(null) }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (notes.isEmpty()) {
                item { EmptyState("اكتب ملاحظاتك هنا: طلبيات، مواعيد، أشياء تحتاج متابعة.\nالملاحظة المثبّتة ⭐ تظهر في الشاشة الرئيسية.") }
            }
            items(notes, key = { it.id }) { n ->
                AppCard(onClick = { editing = n }, container = if (n.pinned && !n.done) SaffronSoft else Color.White) {
                    Row(Modifier.padding(start = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.Top) {
                        Checkbox(checked = n.done, onCheckedChange = { vm.saveNote(n.copy(done = it)) })
                        Column(Modifier.weight(1f).padding(top = 12.dp)) {
                            Text(
                                n.text,
                                style = MaterialTheme.typography.bodyLarge,
                                textDecoration = if (n.done) TextDecoration.LineThrough else null,
                                color = if (n.done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                formatDateShort(n.createdAt),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                        IconButton(onClick = { vm.saveNote(n.copy(pinned = !n.pinned)) }) {
                            Icon(
                                if (n.pinned) Icons.Filled.Star else Icons.Outlined.Star,
                                contentDescription = if (n.pinned) "إلغاء التثبيت" else "تثبيت",
                                tint = if (n.pinned) Saffron else MaterialTheme.colorScheme.outline,
                            )
                        }
                        IconButton(onClick = { deleting = n }) {
                            Icon(Icons.Outlined.Delete, contentDescription = "حذف", tint = MaterialTheme.colorScheme.outline)
                        }
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { editing = Note(text = "", createdAt = LocalDate.now().toEpochDay()) },
            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            text = { Text("ملاحظة جديدة") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }

    editing?.let { n ->
        var text by remember(n.id) { mutableStateOf(n.text) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (n.id == 0L) "ملاحظة جديدة" else "تعديل ملاحظة") },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text("اكتب الملاحظة…") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (text.isNotBlank()) vm.saveNote(n.copy(text = text.trim()))
                    editing = null
                }) { Text("حفظ") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("إلغاء") } },
        )
    }
    deleting?.let { n ->
        ConfirmDeleteDialog("حذف هذه الملاحظة؟", onConfirm = { vm.deleteNote(n) }, onDismiss = { deleting = null })
    }
}
