package ru.sklad.rashodnikov

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning

@Composable
fun AddDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String, String, String, String, Int) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var model by remember { mutableStateOf("") }
    var maker by remember { mutableStateOf("") }
    var article by remember { mutableStateOf("") }
    var barcode by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var photo by remember { mutableStateOf("") }
    var box by remember { mutableStateOf("Короб 1") }
    var quantity by remember { mutableStateOf("1") }

    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {
            }
            photo = uri.toString()
        }
    }
    val scanner = remember { GmsBarcodeScanning.getClient(context) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новый товар") },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 550.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item { Field("Название *", name) { name = it } }
                item { Field("Модель", model) { model = it } }
                item { Field("Производитель", maker) { maker = it } }
                item { Field("Артикул", article) { article = it } }
                item {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            Field("Штрихкод", barcode) { barcode = it }
                        }
                        TextButton(onClick = {
                            scanner.startScan().addOnSuccessListener { result ->
                                barcode = result.rawValue ?: barcode
                            }
                        }) {
                            Text("Сканировать")
                        }
                    }
                }
                item { Field("Описание", description) { description = it } }
                item { Field("Короб", box) { box = it } }
                item { Field("Количество", quantity) { quantity = it.filter(Char::isDigit) } }
                item {
                    OutlinedButton(
                        onClick = { picker.launch(arrayOf("image/*")) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (photo.isBlank()) "Выбрать фото" else "Фото выбрано")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && (quantity.toIntOrNull() ?: 0) > 0,
                onClick = {
                    onSave(name, model, maker, article, barcode, description, photo, box, quantity.toInt())
                }
            ) { Text("Сохранить") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

@Composable
fun MoveDialog(
    product: Product,
    onDismiss: () -> Unit,
    onApply: (String, Int, Boolean) -> Unit
) {
    var incoming by remember { mutableStateOf(true) }
    var box by remember { mutableStateOf(product.boxes.firstOrNull()?.first ?: "Короб 1") }
    var quantity by remember { mutableStateOf("1") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (incoming) "Приход" else "Расход") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(product.name)
                Row {
                    FilterChip(
                        selected = incoming,
                        onClick = { incoming = true },
                        label = { Text("Приход") }
                    )
                    Spacer(Modifier.width(8.dp))
                    FilterChip(
                        selected = !incoming,
                        onClick = { incoming = false },
                        label = { Text("Расход") }
                    )
                }
                Field("Короб", box) { box = it }
                Field("Количество", quantity) { quantity = it.filter(Char::isDigit) }
                if (!incoming) {
                    Text("Остаток в коробе: ${product.boxes.firstOrNull { it.first == box }?.second ?: 0}")
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = box.isNotBlank() && (quantity.toIntOrNull() ?: 0) > 0,
                onClick = { onApply(box, quantity.toInt(), incoming) }
            ) { Text("Провести") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

@Composable
fun Field(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        singleLine = true
    )
}
