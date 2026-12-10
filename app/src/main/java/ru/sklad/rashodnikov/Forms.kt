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
fun AddDialog(onDismiss:()->Unit,onSave:(String,String,String,String,String,String,String,String,Int)->Unit) {
    var name by remember { mutableStateOf("") }; var model by remember { mutableStateOf("") }
    var maker by remember { mutableStateOf("") }; var article by remember { mutableStateOf("") }
    var barcode by remember { mutableStateOf("") }; var desc by remember { mutableStateOf("") }
    var photo by remember { mutableStateOf("") }; var box by remember { mutableStateOf("Короб 1") }
    var qty by remember { mutableStateOf("1") }
    val ctx= LocalContext.current
    val picker= rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u: Uri? ->
        if (u!=null) { try { ctx.contentResolver.takePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_:Exception) {}; photo=u.toString() }
    }
    val scanner= remember { GmsBarcodeScanning.getClient(ctx) }
    AlertDialog(onDismissRequest=onDismiss,title={Text("Новый товар")},text={
        Column(Modifier.heightIn(max=550.dp)) { LazyColumn(verticalArrangement=Arrangement.spacedBy(5.dp)) {
            item { Field("Название *",name) { name=it } }; item { Field("Модель",model) { model=it } }
            item { Field("Производитель",maker) { maker=it } }; item { Field("Артикул",article) { article=it } }
            item { Row { Box(Modifier.weight(1f)) { Field("Штрихкод",barcode) { barcode=it } }; TextButton(onClick={scanner.startScan().addOnSuccessListener { barcode=it.rawValue ?: barcode } ) { Text("Сканировать") } } }
            item { Field("Описание",desc) { desc=it } }; item { Field("Короб",box) { box=it } }
            item { Field("Количество",qty) { qty=it.filter(Char::isDigit) } }
            item { OutlinedButton(onClick={picker.launch(arrayOf("image/*"))},modifier=Modifier.fillMaxWidth()) { Text(if(photo.isBlank()) "Выбрать фото" else "Фото выбрано") } }
        } }
    },confirmButton={TextButton(enabled=name.isNotBlank()&&(qty.toIntOrNull()?:0)>0,onClick={onSave(name,model,maker,article,barcode,desc,photo,box,qty.toInt())}) { Text("Сохранить") }},dismissButton={TextButton(onClick=onDismiss){Text("Отмена")}})
}

@Composable
fun MoveDialog(p:Product,onDismiss:()->Unit,onApply:(String,Int,Boolean)->Unit) {
    var incoming by remember { mutableStateOf(true) }; var box by remember { mutableStateOf(p.boxes.firstOrNull()?.first ?: "Короб 1") }; var qty by remember { mutableStateOf("1") }
    AlertDialog(onDismissRequest=onDismiss,title={Text(if(incoming) "Приход" else "Расход")},text={
        Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text(p.name)
            Row { FilterChip(incoming,{incoming=true},label={Text("Приход")}); Spacer(Modifier.width(8.dp)); FilterChip(!incoming,{incoming=false},label={Text("Расход")}) }
            Field("Короб",box) { box=it }; Field("Количество",qty) { qty=it.filter(Char::isDigit) }
            if(!incoming) Text("Остаток в коробе: ${p.boxes.firstOrNull { it.first==box }?.second ?: 0}")
        }
    },confirmButton={TextButton(enabled=box.isNotBlank()&&(qty.toIntOrNull()?:0)>0,onClick={onApply(box,qty.toInt(),incoming)}) { Text("Провести") }},dismissButton={TextButton(onClick=onDismiss){Text("Отмена")}})
}

@Composable
fun Field(label:String,value:String,onChange:(String)->Unit) { OutlinedTextField(value,onChange,Modifier.fillMaxWidth(),label={Text(label)},singleLine=true) }
