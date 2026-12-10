package ru.sklad.rashodnikov

import android.os.Bundle
import android.content.ContentValues
import android.content.Context
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.net.Uri
import java.time.LocalDate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import coil.compose.AsyncImage
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
 override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); setContent { MaterialTheme { StockApp() } } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun StockApp() {
 val repo= remember { SupabaseRepo() }; val scope= rememberCoroutineScope(); val context= androidx.compose.ui.platform.LocalContext.current
 var tab by remember { mutableIntStateOf(0) }; var query by remember { mutableStateOf("") }
 val clipboard = LocalClipboardManager.current
 val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri: Uri? ->
   if (uri != null) scope.launch {
     try {
       val allProducts = repo.products("")
       val header = listOf("Название", "Партномер", "Описание", "Штрихкод", "Количество всего", "Номер короба и остаток", "Производитель")
       fun cell(value: String) = "\"" + value.replace("\"", "\"\"").replace("\\r", " ").replace("\\n", " ") + "\""
       val rows = allProducts.map { p ->
         listOf(p.name, p.article, p.description, p.barcode, p.total.toString(),
           p.boxes.joinToString(" | ") { "${it.first}: ${it.second}" }, p.maker)
       }
       val csv = buildString {
         append(header.joinToString(";") { cell(it) }).append("\\r\\n")
         rows.forEach { row -> append(row.joinToString(";") { cell(it) }).append("\\r\\n") }
       }
       context.contentResolver.openOutputStream(uri)?.use { out ->
         out.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
         out.write(csv.toByteArray(Charsets.UTF_8))
       } ?: throw IllegalStateException("Не удалось создать файл")
       Toast.makeText(context, "Экспортировано товаров: ${allProducts.size}", Toast.LENGTH_LONG).show()
     } catch (e: Exception) { error = e.message ?: "Не удалось выгрузить каталог" }
   }
 }
 var products by remember { mutableStateOf<List<Product>>(emptyList()) }; var ops by remember { mutableStateOf<List<Operation>>(emptyList()) }
 var selected by remember { mutableStateOf<Product?>(null) }; var deleteConfirm by remember { mutableStateOf<Product?>(null) }; var addOpen by remember { mutableStateOf(false) }; var moveOpen by remember { mutableStateOf<Product?>(null) }
 var duplicate by remember { mutableStateOf<Product?>(null) }; var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
 var error by remember { mutableStateOf<String?>(null) }; var busy by remember { mutableStateOf(false) }
 suspend fun reload() { busy=true; try { products=repo.products(query); if(tab==1) ops=repo.operations(); selected?.let { chosen -> selected=products.firstOrNull { it.id==chosen.id } } } catch(e:CancellationException) { throw e } catch(e:Exception) { error=e.message ?: "Ошибка соединения" } finally { busy=false } }
 LaunchedEffect(query,tab) { while(true) { try { products=repo.products(query); if(tab==1) ops=repo.operations(); selected?.let { chosen -> selected=products.firstOrNull { it.id==chosen.id } } } catch(e:CancellationException) { throw e } catch(e:Exception) { error=e.message ?: "Ошибка соединения" }; delay(15000) } }
 Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFF8F5FC),Color(0xFFEDE7F6),Color(0xFFF4F1F8))))) {
 Scaffold(containerColor=Color.Transparent,topBar={ TopAppBar(colors=TopAppBarDefaults.topAppBarColors(containerColor=Color.Transparent),title={ Column { Text("Склад",fontWeight=FontWeight.Bold) } },actions={ }) },bottomBar={ NavigationBar(containerColor=Color(0xFFF0EAF7)) { NavigationBarItem(tab==0,{tab=0;selected=null},icon={Icon(Icons.Default.Inventory2,null)},label={Text("Каталог")}); NavigationBarItem(tab==1,{tab=1;selected=null},icon={Icon(Icons.Default.History,null)},label={Text("Операции")}) } }) { padding ->
 Column(Modifier.fillMaxSize().padding(padding).padding(horizontal=16.dp)) {
 if(tab==0 && selected==null) {
 OutlinedTextField(query,{query=it},Modifier.fillMaxWidth().padding(top=8.dp,bottom=8.dp),leadingIcon={Icon(Icons.Default.Search,null)},singleLine=true,shape=RoundedCornerShape(16.dp))
 Button(onClick={addOpen=true},modifier=Modifier.fillMaxWidth().padding(bottom=12.dp),shape=RoundedCornerShape(16.dp),contentPadding=PaddingValues(vertical=14.dp)) {
   Icon(Icons.Default.Add,null); Spacer(Modifier.width(8.dp)); Text("Добавить товар",style=MaterialTheme.typography.titleMedium)
 }
 Row(Modifier.fillMaxWidth().padding(bottom=8.dp),horizontalArrangement=Arrangement.SpaceBetween){Text("Товары",style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold);Text("${products.size} позиций")}
 Row(Modifier.fillMaxWidth().padding(bottom=10.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)) { OutlinedButton(onClick={Toast.makeText(context,"Импорт Excel появится позже",Toast.LENGTH_SHORT).show()},modifier=Modifier.weight(1f),shape=RoundedCornerShape(14.dp)){Text("Импорт Excel")}; OutlinedButton(onClick={exportLauncher.launch("Sklad_${LocalDate.now()}.csv")},modifier=Modifier.weight(1f),shape=RoundedCornerShape(14.dp)){Text("Экспорт Excel")} }
 if(busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical=8.dp))
 if(products.isEmpty()&&!busy) Box(Modifier.fillMaxWidth().padding(40.dp),contentAlignment=Alignment.Center){Column(horizontalAlignment=Alignment.CenterHorizontally){Text("Каталог пуст");Button(onClick={addOpen=true}){Text("Добавить первый товар")}}}
 LazyColumn(verticalArrangement=Arrangement.spacedBy(8.dp)){items(products,key={it.id}) { p -> Card(Modifier.fillMaxWidth().animateContentSize().clickable{selected=p},shape=RoundedCornerShape(20.dp),colors=CardDefaults.cardColors(containerColor=Color(0xFFFDFBFF)),elevation=CardDefaults.cardElevation(defaultElevation=2.dp)) { Row(Modifier.padding(14.dp),verticalAlignment=Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(p.name,fontWeight=FontWeight.SemiBold); Text("${p.maker} · ${p.article.ifBlank{"без партномера"}}",style=MaterialTheme.typography.bodySmall); Text(p.boxes.joinToString("  •  ") { "${it.first}: ${it.second}" },style=MaterialTheme.typography.labelSmall) }; Text("${p.total} шт.",style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold) } } } }
 } else if(tab==0) { selected?.let { p ->
 LazyColumn(Modifier.fillMaxSize(), verticalArrangement=Arrangement.spacedBy(8.dp)) {
  item { TextButton(onClick={selected=null}){Text("← Назад")} }
  if (p.photos.isNotEmpty()) item {
   Text("Фотографии товара и этикеток · ${p.photos.size}",fontWeight=FontWeight.SemiBold)
   LazyRow(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
    items(p.photos) { photo -> AsyncImage(model=photo, contentDescription="Фото товара или этикетки", modifier=Modifier.width(300.dp).height(260.dp)) }
   }
   OutlinedButton(onClick={scope.launch{try{p.photos.forEachIndexed{index,url->val bytes=repo.downloadPhoto(url);saveDownloadedPhoto(context,bytes,"Фото_${index+1}")};Toast.makeText(context,"Фотографии сохранены в галерею",Toast.LENGTH_SHORT).show()}catch(e:Exception){error=e.message}}}){Text("Скачать все фотографии")}
  }
  item { Text(p.name,style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold); Text("Всего: ${p.total} шт.",style=MaterialTheme.typography.titleLarge,color=MaterialTheme.colorScheme.primary); OutlinedButton(onClick={clipboard.setText(AnnotatedString(buildString { appendLine(p.name); if(p.article.isNotBlank()) appendLine("Партномер: ${p.article}"); if(p.maker.isNotBlank()) appendLine("Производитель: ${p.maker}"); if(p.barcode.isNotBlank()) appendLine("Штрихкод: ${p.barcode}"); if(p.description.isNotBlank()) appendLine("Описание: ${p.description}"); appendLine("Количество: ${p.total}"); p.boxes.forEach { appendLine("${it.first}: ${it.second}") } }));Toast.makeText(context,"Данные карточки скопированы",Toast.LENGTH_SHORT).show()}) { Text("Скопировать данные") } }
  item { listOf("Партномер" to p.article,"Производитель" to p.maker,"Штрихкод" to p.barcode,"Описание" to p.description).filter{it.second.isNotBlank()}.forEach{ pair -> Row(Modifier.fillMaxWidth().padding(vertical=4.dp),verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text(pair.first,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.secondary);Text(pair.second)};TextButton(onClick={clipboard.setText(AnnotatedString(pair.second));Toast.makeText(context,"Скопировано",Toast.LENGTH_SHORT).show()}){Text("Копировать")} } } }
  item { Text("Остатки по коробам",fontWeight=FontWeight.SemiBold) }
  items(p.boxes) { b -> Row(Modifier.fillMaxWidth().padding(5.dp),horizontalArrangement=Arrangement.SpaceBetween){Text(b.first);Text("${b.second} шт.")} }
  item { Button(onClick={moveOpen=p},modifier=Modifier.fillMaxWidth()){Text("Приход / расход")} }
  item { OutlinedButton(onClick={deleteConfirm=p},modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.outlinedButtonColors(contentColor=MaterialTheme.colorScheme.error)){Text("Удалить товар")} }
 }
 } } else { Text("Журнал операций",Modifier.padding(top=12.dp),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold); LazyColumn(verticalArrangement=Arrangement.spacedBy(7.dp)){items(ops,key={it.id}) { o -> Card(Modifier.fillMaxWidth()) { Row(Modifier.padding(12.dp),verticalAlignment=Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(o.name,fontWeight=FontWeight.Medium); Text("${o.type} · ${o.box} · ${o.createdAt.replace("T"," ").take(16)}",style=MaterialTheme.typography.bodySmall) }; Text("${if(o.type=="Приход")"+" else "−"}${o.qty}",fontWeight=FontWeight.Bold) } } } } }
 }
 }
 }
 if(addOpen) AddDialog(onDismiss={addOpen=false},onSave={name,model,maker,article,barcode,desc,photos,box,onSaved-> scope.launch { try { repo.addProduct(name,model,maker,article,barcode,desc,photos,box);onSaved();reload() } catch(e:Exception){error=e.message} } })
 duplicate?.let { d -> AlertDialog(onDismissRequest={duplicate=null;pending=null},title={Text("Товар уже есть")},text={Text("«${d.name}» совпадает по артикулу или штрихкоду. Добавить количество в существующую карточку?")},confirmButton={TextButton(onClick={pending?.invoke();duplicate=null;pending=null}){Text("Объединить")}},dismissButton={TextButton(onClick={duplicate=null;pending=null}){Text("Отмена")}}) }
 deleteConfirm?.let { p -> AlertDialog(onDismissRequest={deleteConfirm=null},title={Text("Удалить товар?")},text={Text("«" + p.name + "» и все его остатки и записи операций будут удалены для всех пользователей.")},confirmButton={TextButton(onClick={scope.launch{try{repo.deleteProduct(p.id);selected=null;deleteConfirm=null;reload()}catch(e:Exception){error=e.message;deleteConfirm=null}}}){Text("Удалить")}},dismissButton={TextButton(onClick={deleteConfirm=null}){Text("Отмена")}}) }
 moveOpen?.let { p -> MoveDialog(p,onDismiss={moveOpen=null},onApply={box,qty,incoming->scope.launch{try{repo.move(p.id,box,qty,incoming);moveOpen=null;reload()}catch(e:Exception){error=e.message}}}) }
 error?.let { AlertDialog(onDismissRequest={error=null},title={Text("Ошибка")},text={Text(it)},confirmButton={TextButton(onClick={error=null}){Text("ОК")}}) }
}

private fun saveDownloadedPhoto(context: Context, bytes: ByteArray, title: String) {
 val values=ContentValues().apply {
  put(MediaStore.Images.Media.DISPLAY_NAME,"Sklad_"+title+"_"+System.currentTimeMillis()+".jpg")
  put(MediaStore.Images.Media.MIME_TYPE,"image/jpeg")
  put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/Склад расходников")
 }
 val uri=context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values) ?: throw IllegalStateException("Не удалось создать файл в галерее")
 context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: throw IllegalStateException("Не удалось сохранить фото")
}