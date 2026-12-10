package ru.sklad.rashodnikov

import android.net.Uri
import android.content.ContentValues
import android.provider.MediaStore
import android.widget.Toast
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
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import java.io.FileOutputStream

@Composable
fun AddDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String, String, String, String, String, () -> Unit) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var model by remember { mutableStateOf("") }
    var maker by remember { mutableStateOf("") }
    var article by remember { mutableStateOf("") }
    var barcode by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var labelPhoto by remember { mutableStateOf("") }
    var productPhoto by remember { mutableStateOf("") }
    var photoTarget by remember { mutableStateOf("label") }
    var box by remember { mutableStateOf("Короб 1") }
    var saving by remember { mutableStateOf(false) }
    var scanMessage by remember { mutableStateOf("Сначала укажи коробку, затем сканируй товары по одному.") }

    val context = LocalContext.current
    var pendingPhotoFile by remember { mutableStateOf<File?>(null) }
    var labelPhotoFile by remember { mutableStateOf<File?>(null) }
    var productPhotoFile by remember { mutableStateOf<File?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val file = pendingPhotoFile
        if (success && file != null && file.exists()) {
            val uri = Uri.fromFile(file).toString()
            if (photoTarget == "label") {
                labelPhotoFile = file
                labelPhoto = uri
                scanMessage = "Фото этикетки сделано. Распознаю текст…"
                val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                recognizer.process(InputImage.fromFilePath(context, Uri.fromFile(file)))
                    .addOnSuccessListener { result ->
                        val lines = result.text.lineSequence().map { it.trim().replace(Regex("\\s+"), " ") }.filter { it.isNotBlank() }.toList()
                        val part = Regex("(?i)\\bP\\s*[-/]?\\s*\\d{5,}\\b").find(result.text)?.value?.replace(Regex("\\s+"), "")
                            ?: Regex("(?i)\\bP\\d{6,}\\b").find(result.text)?.value
                        val hasZebra = result.text.contains("ZEBRA", ignoreCase = true)
                        val descriptionLine = lines.firstOrNull { line ->
                            line.contains("KIT", true) || line.contains("SENSOR", true) || line.contains("RIBBON", true) || line.contains("ROLLER", true) || line.contains("ASSY", true)
                        }
                        if (!part.isNullOrBlank()) {
                            article = part.uppercase()
                            name = part.uppercase()
                        }
                        if (hasZebra) maker = "Zebra"
                        if (!descriptionLine.isNullOrBlank()) description = descriptionLine
                        scanMessage = if (part != null) "Партномер найден. Проверь описание и штрихкод." else "Фото сохранено, но партномер не распознан. Введи его вручную."
                        recognizer.close()
                    }
                    .addOnFailureListener {
                        scanMessage = "Фото сохранено, распознать текст не удалось: " + it.message
                        recognizer.close()
                    }
            } else {
                productPhotoFile = file
                productPhoto = uri
                scanMessage = "Фото товара сделано."
            }
        } else {
            scanMessage = "Фото не сделано."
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
            LazyColumn(
                modifier = Modifier.heightIn(max = 570.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                item {
                    Text("Номер коробки", style = MaterialTheme.typography.labelLarge)
                    Field("Например, Короб 7", box) { box = it }
                }
                item { Text(scanMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary) }
                item { Field("Название / партномер *", name) { name = it; article = it } }
                item { Field("Производитель", maker) { maker = it } }
                item { Field("Штрихкод", barcode) { barcode = it } }
                item {
                    OutlinedTextField(value = description, onValueChange = { description = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Весь текст с этикетки / описание") }, minLines = 3)
                }
                item {
                    Text("Фото этикетки", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { takePhoto("label") }, modifier = Modifier.weight(1f), enabled = !saving) { Text("Снять этикетку") }
                        OutlinedButton(onClick = { labelPhoto = ""; labelPhotoFile = null; scanMessage = "Фото этикетки пропущено." }, modifier = Modifier.weight(1f), enabled = !saving) { Text("Пропустить") }
                    }
                    if (labelPhoto.isNotBlank()) { Text("Этикетка сфотографирована", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary); OutlinedButton(onClick = { savePhotoToGallery(context, labelPhotoFile, "Этикетка") }) { Text("Сохранить фото на телефон") } }
                    Text("Фото товара", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { takePhoto("product") }, modifier = Modifier.weight(1f), enabled = !saving) { Text("Снять товар") }
                        OutlinedButton(onClick = { productPhoto = ""; productPhotoFile = null; scanMessage = "Фото товара пропущено." }, modifier = Modifier.weight(1f), enabled = !saving) { Text("Пропустить") }
                    }
                    if (productPhoto.isNotBlank()) { Text("Фото товара сделано", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary); OutlinedButton(onClick = { savePhotoToGallery(context, productPhotoFile, "Товар") }) { Text("Сохранить фото на телефон") } }
                }
                item {
                    Text("После сохранения форма очистится, номер коробки останется. Можно сразу сканировать следующий товар.", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !saving && name.isNotBlank() && box.isNotBlank(),
                onClick = {
                    saving = true
                    onSave(name, "", maker, name.ifBlank { article }, barcode, description, labelPhoto, productPhoto, box) {
                        name = ""; model = ""; maker = ""; article = ""; barcode = ""; description = ""; labelPhoto = ""; productPhoto = ""; labelPhotoFile = null; productPhotoFile = null
                        saving = false
                        scanMessage = "Товар сохранён. Можно сканировать следующий."
                    }
                }
            ) { Text(if (saving) "Сохранение…" else "Сохранить и следующий") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Завершить разбор") }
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

private fun savePhotoToGallery(context: android.content.Context, file: File?, title: String) {
 if (file == null || !file.exists()) { Toast.makeText(context, "Файл фотографии не найден", Toast.LENGTH_SHORT).show(); return }
 try {
  val values = ContentValues().apply { put(MediaStore.Images.Media.DISPLAY_NAME, "Sklad_" + title + "_" + System.currentTimeMillis() + ".jpg"); put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg"); put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Склад расходников") }
  val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: throw IllegalStateException("Не удалось создать файл в галерее")
  context.contentResolver.openOutputStream(uri)?.use { output -> file.inputStream().use { input -> input.copyTo(output) } } ?: throw IllegalStateException("Не удалось записать фотографию")
  Toast.makeText(context, "Фото сохранено в галерею телефона", Toast.LENGTH_SHORT).show()
 } catch (e: Exception) { Toast.makeText(context, "Не удалось сохранить фото: " + e.message, Toast.LENGTH_LONG).show() }
}
