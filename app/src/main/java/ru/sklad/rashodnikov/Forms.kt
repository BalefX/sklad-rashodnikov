package ru.sklad.rashodnikov

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File

@Composable
fun AddDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String, String, List<String>, String, () -> Unit) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var article by remember { mutableStateOf("") }
    var maker by remember { mutableStateOf("") }
    var barcode by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    val photos = remember { mutableStateListOf<String>() }
    var photoTarget by remember { mutableStateOf("label") }
    var box by remember { mutableStateOf("Короб 1") }
    var saving by remember { mutableStateOf(false) }
    var scanning by remember { mutableStateOf(false) }
    var scanMessage by remember { mutableStateOf("Сфотографируй этикетку. Каждый новый товар начинается с пустых полей.") }
    val context = LocalContext.current
    var pendingPhotoFile by remember { mutableStateOf<File?>(null) }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val file = pendingPhotoFile
        if (!success || file == null || !file.exists()) {
            scanning = false
            scanMessage = "Фото не сделано."
        } else {
            val uri = Uri.fromFile(file).toString()
            photos.add(uri)
            if (photoTarget == "product") {
                scanMessage = "Фото добавлено в общую галерею."
            } else {
                scanning = true
                scanMessage = "Считываю штрихкод и текст этикетки…"
                val image = InputImage.fromFilePath(context, Uri.fromFile(file))
                val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                val scanner = BarcodeScanning.getClient()
                recognizer.process(image).addOnSuccessListener { result ->
                    val text = result.text
                    val lines = text.lineSequence().map { it.trim().replace(Regex("\\s+"), " ") }.filter { it.isNotBlank() }.toList()
                    val part = Regex("(?i)\\bP\\s*[-/]?\\s*\\d{5,}\\b").find(text)?.value?.replace(Regex("\\s+"), "")?.uppercase().orEmpty()
                    val makerGuess = if (text.contains("ZEBRA", true)) "Zebra" else ""
                    val descriptionGuess = lines.firstOrNull { it.contains("KIT", true) || it.contains("SENSOR", true) || it.contains("RIBBON", true) || it.contains("ROLLER", true) || it.contains("ASSY", true) }.orEmpty()
                    scanner.process(image).addOnSuccessListener { codes ->
                        val values = codes.mapNotNull { it.rawValue?.trim() }.filter { it.isNotBlank() }.distinct()
                        barcode = values.firstOrNull().orEmpty()
                        article = part
                        if (name.isBlank()) name = descriptionGuess.ifBlank { if (barcode.isNotBlank()) "Товар $barcode" else "" }
                        if (makerGuess.isNotBlank()) maker = makerGuess
                        if (descriptionGuess.isNotBlank()) description = descriptionGuess
                        scanMessage = when {
                            values.size > 1 -> "Найдено несколько кодов: ${values.joinToString()}. Проверь, что выбран нужный."
                            barcode.isNotBlank() -> "Штрихкод распознан: $barcode. Проверь его перед сохранением."
                            else -> "Штрихкод не найден. Введи его вручную. Без штрихкода товар будет создан отдельно."
                        }
                        scanning = false
                        recognizer.close(); scanner.close()
                    }.addOnFailureListener {
                        scanning = false
                        scanMessage = "Штрихкод не считан. Введи его вручную."
                        recognizer.close(); scanner.close()
                    }
                }.addOnFailureListener {
                    scanner.process(image).addOnSuccessListener { codes ->
                        barcode = codes.mapNotNull { it.rawValue?.trim() }.firstOrNull().orEmpty()
                        scanning = false
                        scanMessage = if (barcode.isNotBlank()) "Штрихкод распознан: $barcode" else "Не удалось распознать этикетку. Введи штрихкод вручную."
                        recognizer.close(); scanner.close()
                    }.addOnFailureListener {
                        scanning = false
                        scanMessage = "Не удалось распознать этикетку. Введи штрихкод вручную."
                        recognizer.close(); scanner.close()
                    }
                }
            }
        }
    }

    fun takePhoto(target: String) {
        photoTarget = target
        val file = File(context.cacheDir, "stock_photo_${System.currentTimeMillis()}.jpg")
        pendingPhotoFile = file
        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
        camera.launch(uri)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Добавление / сканирование товара") },
        text = {
            LazyColumn(modifier = Modifier.heightIn(max = 570.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                item { Text("Номер коробки", style = MaterialTheme.typography.labelLarge); Field("Например, Короб 7", box) { box = it } }
                item { Text(scanMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary) }
                item { Field("Название товара *", name) { name = it } }
                item { Field("Артикул / партномер (не для объединения)", article) { article = it } }
                item { Field("Производитель", maker) { maker = it } }
                item { Field("Штрихкод", barcode) { barcode = it } }
                item { OutlinedTextField(value = description, onValueChange = { description = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Текст этикетки / описание") }, minLines = 3) }
                item {
                    Text("Фотографии (этикетки и товара вместе)", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { takePhoto("label") }, modifier = Modifier.weight(1f), enabled = !saving && !scanning) { Text("Снять этикетку") }
                        OutlinedButton(onClick = { takePhoto("product") }, modifier = Modifier.weight(1f), enabled = !saving && !scanning) { Text("Снять товар") }
                    }
                    Text("В общей карусели будет фотографий: ${photos.size}", style = MaterialTheme.typography.bodySmall)
                    if (photos.isNotEmpty()) OutlinedButton(onClick = { photos.clear() }, enabled = !saving && !scanning) { Text("Очистить фотографии") }
                }
                item { Text("Каждый раз после сохранения поля товара очистятся, короб останется прежним.", style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(enabled = !saving && !scanning && name.isNotBlank() && box.isNotBlank(), onClick = {
                saving = true
                onSave(name, "", maker, article, barcode, description, photos.toList(), box) {
                    name = ""; article = ""; maker = ""; barcode = ""; description = ""; photos.clear()
                    saving = false
                    scanMessage = "Товар сохранён. Можно сканировать следующий."
                }
            }) { Text(when { scanning -> "Считываю код…"; saving -> "Сохранение…"; else -> "Сохранить и следующий" }) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Завершить разбор") } }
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
                    FilterChip(selected = incoming, onClick = { incoming = true }, label = { Text("Приход") })
                    Spacer(Modifier.width(8.dp))
                    FilterChip(selected = !incoming, onClick = { incoming = false }, label = { Text("Расход") })
                }
                Field("Короб", box) { box = it }
                Field("Количество", quantity) { quantity = it.filter(Char::isDigit) }
                if (!incoming) Text("Остаток в коробе: ${product.boxes.firstOrNull { it.first == box }?.second ?: 0}")
            }
        },
        confirmButton = {
            TextButton(enabled = box.isNotBlank() && (quantity.toIntOrNull() ?: 0) > 0, onClick = { onApply(box, quantity.toInt(), incoming) }) { Text("Провести") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

@Composable
fun Field(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(value = value, onValueChange = onChange, modifier = Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true)
}

