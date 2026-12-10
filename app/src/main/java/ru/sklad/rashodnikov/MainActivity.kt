package ru.sklad.rashodnikov

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import coil.compose.AsyncImage
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
 override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); setContent { MaterialTheme { StockApp() } } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun StockApp() {
 val repo= remember { SupabaseRepo() }; val scope= rememberCoroutineScope()
 var tab by remember { mutableIntStateOf(0) }; var query by remember { mutableStateOf("") }
 var products by remember { mutableStateOf<List<Product>>(emptyList()) }; var ops by remember { mutableStateOf<List<Operation>>(emptyList()) }
 var selected by remember { mutableStateOf<Product?>(null) }; var deleteConfirm by remember { mutableStateOf<Product?>(null) }; var addOpen by remember { mutableStateOf(false) }; var moveOpen by remember { mutableStateOf<Product?>(null) }
 var duplicate by remember { mutableStateOf<Product?>(null) }; var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
 var error by remember { mutableStateOf<String?>(null) }; var busy by remember { mutableStateOf(false) }
 fun reload() { scope.launch { busy=true; try { products=repo.products(query); if(tab==1) ops=repo.operations(); selected?.let { chosen -> selected=products.firstOrNull { it.id==chosen.id } } } catch(e:Exception) { error=e.message ?: "Ошибка соединения" } finally { busy=false } } }
 LaunchedEffect(query,tab) { while(true) { try { products=repo.products(query); if(tab==1) ops=repo.operations(); selected?.let { chosen -> selected=products.firstOrNull { it.id==chosen.id } } } catch(e:Exception) { error=e.message ?: "Ошибка соединения" }; delay(15000) } }
 Scaffold(topBar={ TopAppBar(title={ Column { Text("Склад расходников",fontWeight=FontWeight.Bold); Text("Общая облачная база",style=MaterialTheme.typography.labelSmall) } },actions={ IconButton(onClick={addOpen=true}) { Icon(Icons.Default.Add,"Добавить товар") } }) },bottomBar={ NavigationBar { NavigationBarItem(tab==0,{tab=0;selected=null},icon={Icon(Icons.Default.Inventory2,null)},label={Text("Каталог")}); NavigationBarItem(tab==1,{tab=1;selected=null},icon={Icon(Icons.Default.History,null)},label={Text("Операции")}) } }) { padding ->
 Column(Modifier.fillMaxSize().padding(padding).padding(horizontal=16.dp)) {
 if(tab==0 && selected==null) {
 OutlinedTextField(query,{query=it},Modifier.fillMaxWidth().padding(top=8.dp,bottom=10.dp),placeholder={Text("Название, модель, артикул, штрихкод")},leadingIcon={Icon(Icons.Default.Search,null)},singleLine=true,shape=RoundedCornerShape(14.dp))
 Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text("Товары",style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold);Text("${products.size} позиций")}
 if(busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical=8.dp))
 if(products.isEmpty()&&!busy) Box(Modifier.fillMaxWidth().padding(40.dp),contentAlignment=Alignment.Center){Column(horizontalAlignment=Alignment.CenterHorizontally){Text("Каталог пуст");Button(onClick={addOpen=true}){Text("Добавить первый товар")}}}
 LazyColumn(verticalArrangement=Arrangement.spacedBy(8.dp)){items(products,key={it.id}) { p -> Card(Modifier.fillMaxWidth().clickable{selected=p},shape=RoundedCornerShape(14.dp)) { Row(Modifier.padding(14.dp),verticalAlignment=Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(p.name,fontWeight=FontWeight.SemiBold); Text("${p.model} · ${p.article.ifBlank{"без артикула"}}",style=MaterialTheme.typography.bodySmall); Text(p.boxes.joinToString("  •  ") { "${it.first}: ${it.second}" },style=MaterialTheme.typography.labelSmall) }; Text("${p.total} шт.",style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold) } } } }
 } else if(tab==0) { selected?.let { p -> TextButton(onClick={selected=null}){Text("← Назад")}; if (p.labelPhotoPath.isNotBlank()) { Text("Этикетка",fontWeight=FontWeight.SemiBold); AsyncImage(model=p.labelPhotoPath, contentDescription="Фото этикетки", modifier=Modifier.fillMaxWidth().height(180.dp)) }; if (p.productPhotoPath.isNotBlank()) { Text("Товар",fontWeight=FontWeight.SemiBold); AsyncImage(model=p.productPhotoPath, contentDescription="Фото товара", modifier=Modifier.fillMaxWidth().height(220.dp)) }; Text(p.name,style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold); Text("Всего: ${p.total} шт.",style=MaterialTheme.typography.titleLarge,color=MaterialTheme.colorScheme.primary); Spacer(Modifier.height(12.dp)); listOf("Модель" to p.model,"Производитель" to p.maker,"Артикул" to p.article,"Штрихкод" to p.barcode,"Описание" to p.description).filter{it.second.isNotBlank()}.forEach{Text("${it.first}: ${it.second}",Modifier.padding(vertical=3.dp))}; Spacer(Modifier.height(12.dp)); Text("Остатки по коробам",fontWeight=FontWeight.SemiBold); p.boxes.forEach{Row(Modifier.fillMaxWidth().padding(5.dp),horizontalArrangement=Arrangement.SpaceBetween){Text(it.first);Text("${it.second} шт.")}}; Spacer(Modifier.height(12.dp)); Button(onClick={moveOpen=p},modifier=Modifier.fillMaxWidth()){Text("Приход / расход")}; Spacer(Modifier.height(8.dp)); OutlinedButton(onClick={deleteConfirm=p},modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.outlinedButtonColors(contentColor=MaterialTheme.colorScheme.error)){Text("Удалить товар") } } } else { Text("Журнал операций",Modifier.padding(top=12.dp),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold); LazyColumn(verticalArrangement=Arrangement.spacedBy(7.dp)){items(ops,key={it.id}) { o -> Card(Modifier.fillMaxWidth()) { Row(Modifier.padding(12.dp),verticalAlignment=Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(o.name,fontWeight=FontWeight.Medium); Text("${o.type} · ${o.box} · ${o.createdAt.replace("T"," ").take(16)}",style=MaterialTheme.typography.bodySmall) }; Text("${if(o.type=="Приход")"+" else "−"}${o.qty}",fontWeight=FontWeight.Bold) } } } } }
 }
 }
 if(addOpen) AddDialog(onDismiss={addOpen=false},onSave={name,model,maker,article,barcode,desc,labelPhoto,productPhoto,box,qty,onSaved-> scope.launch { try { val dup=repo.findDuplicate(article,barcode); if(dup!=null){duplicate=dup;pending={scope.launch{try{repo.move(dup.id,box,1,true);onSaved();reload()}catch(e:Exception){error=e.message}}}} else {repo.addProduct(name,model,maker,article,barcode,desc,labelPhoto,productPhoto,box);onSaved();reload()} } catch(e:Exception){error=e.message} } })
 duplicate?.let { d -> AlertDialog(onDismissRequest={duplicate=null;pending=null},title={Text("Товар уже есть")},text={Text("«${d.name}» совпадает по артикулу или штрихкоду. Добавить количество в существующую карточку?")},confirmButton={TextButton(onClick={pending?.invoke();duplicate=null;pending=null}){Text("Объединить")}},dismissButton={TextButton(onClick={duplicate=null;pending=null}){Text("Отмена")}}) }
 deleteConfirm?.let { p -> AlertDialog(onDismissRequest={deleteConfirm=null},title={Text("Удалить товар?")},text={Text("«" + p.name + "» и все его остатки и записи операций будут удалены для всех пользователей.")},confirmButton={TextButton(onClick={scope.launch{try{repo.deleteProduct(p.id);selected=null;deleteConfirm=null;reload()}catch(e:Exception){error=e.message;deleteConfirm=null}}}){Text("Удалить")}},dismissButton={TextButton(onClick={deleteConfirm=null}){Text("Отмена")}}) }
 moveOpen?.let { p -> MoveDialog(p,onDismiss={moveOpen=null},onApply={box,qty,incoming->scope.launch{try{repo.move(p.id,box,qty,incoming);moveOpen=null;reload()}catch(e:Exception){error=e.message}}}) }
 error?.let { AlertDialog(onDismissRequest={error=null},title={Text("Ошибка")},text={Text(it)},confirmButton={TextButton(onClick={error=null}){Text("ОК")}}) }
}
