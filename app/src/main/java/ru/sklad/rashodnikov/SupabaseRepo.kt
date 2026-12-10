package ru.sklad.rashodnikov

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.io.File
import android.net.Uri
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream

private const val BASE_URL = "https://fzgqqyzgoubrhwfezxpc.supabase.co"
private const val PUBLIC_KEY = "sb_publishable_0K4MqgAStWWdmPkCzH7eYw_EjDlPV-L"
private val JSON_TYPE = "application/json; charset=utf-8".toMediaType()

data class Product(val id: Long, val name: String, val model: String, val maker: String,
    val article: String, val barcode: String, val description: String, val labelPhotoPath: String, val productPhotoPath: String, val total: Int,
    val boxes: List<Pair<String,Int>>, val photos: List<String> = emptyList())
data class Operation(val id: Long, val name: String, val type: String, val box: String,
    val qty: Int, val createdAt: String)

class SupabaseRepo {
    private val client = OkHttpClient()
    private fun request(path: String, method: String = "GET", body: String? = null): String {
        val builder = Request.Builder().url("$BASE_URL/rest/v1/$path")
            .addHeader("apikey", PUBLIC_KEY)
            .addHeader("Authorization", "Bearer $PUBLIC_KEY")
            .addHeader("Accept", "application/json")
        if (method == "POST") builder.post((body ?: "{}").toRequestBody(JSON_TYPE))
        else builder.get()
        client.newCall(builder.build()).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IllegalStateException("Supabase ${response.code}: $text")
            return text
        }
    }
    suspend fun products(search: String = ""): List<Product> = withContext(Dispatchers.IO) {
        val q = "select=id,name,model,manufacturer,article,barcode,description,label_photo_path,product_photo_path,product_photos(photo_path,sort_order),boxes(box_name,stock_balances(quantity))&order=barcode.asc.nullslast,article.asc.nullslast,name.asc"
        val filter = if (search.isBlank()) "" else "&or=(name.ilike.*${enc(search)}*,model.ilike.*${enc(search)}*,article.ilike.*${enc(search)}*,barcode.ilike.*${enc(search)}*,description.ilike.*${enc(search)}*)"
        val arr = JSONArray(request("products?$q$filter"))
        buildList {
            for (i in 0 until arr.length()) {
                val p = arr.getJSONObject(i); val b = p.optJSONArray("boxes") ?: JSONArray()
                val balances = mutableListOf<Pair<String,Int>>()
                for (j in 0 until b.length()) {
                    val box = b.getJSONObject(j); val balanceValue = box.opt("stock_balances")
                    val n = when (balanceValue) {
                        is JSONObject -> balanceValue.optInt("quantity")
                        is JSONArray -> (0 until balanceValue.length()).sumOf { balanceValue.getJSONObject(it).optInt("quantity") }
                        else -> 0
                    }
                    if (n != 0) balances += box.optString("box_name") to n
                }
                add(Product(p.getLong("id"),p.optString("name"),p.optString("model"),p.optString("manufacturer"),
                    p.optString("article"),p.optString("barcode"),p.optString("description"),p.optString("label_photo_path"),p.optString("product_photo_path"),balances.sumOf { it.second },balances,readPhotos(p)))
            }
        }
    }
    private fun readPhotos(p: JSONObject): List<String> {
        val result = mutableListOf<String>()
        val rows = p.optJSONArray("product_photos") ?: JSONArray()
        for (i in 0 until rows.length()) {
            val url = rows.optJSONObject(i)?.optString("photo_path").orEmpty()
            if (url.isNotBlank()) result += url
        }
        listOf(p.optString("label_photo_path"), p.optString("product_photo_path")).filter { it.isNotBlank() }.forEach { if (it !in result) result.add(0, it) }
        return result
    }
    suspend fun operations(): List<Operation> = withContext(Dispatchers.IO) {
        val arr = JSONArray(request("stock_movements?select=id,operation,quantity,created_at,products(name),boxes(box_name)&order=created_at.desc&limit=300"))
        buildList {
            for (i in 0 until arr.length()) {
                val o=arr.getJSONObject(i); val p=o.optJSONObject("products") ?: JSONObject(); val b=o.optJSONObject("boxes") ?: JSONObject()
                add(Operation(o.getLong("id"),p.optString("name"),o.optString("operation"),b.optString("box_name"),o.optInt("quantity"),o.optString("created_at")))
            }
        }
    }
    suspend fun findDuplicate(article: String, barcode: String): Product? = withContext(Dispatchers.IO) {
        // Never merge by OCR text or article. Only an exact, non-empty barcode can identify an existing item.
        if (barcode.isBlank()) return@withContext null
        val filter = "barcode.eq.${enc(barcode)}"
        val rows = JSONArray(request("products?select=id,name,model,manufacturer,article,barcode,description,label_photo_path,product_photo_path,product_photos(photo_path,sort_order),boxes(box_name,stock_balances(quantity))&${filter}&limit=1"))
        if (rows.length()==0) null else {
            val p=rows.getJSONObject(0); val b=p.optJSONArray("boxes") ?: JSONArray(); val bs=mutableListOf<Pair<String,Int>>()
            for (i in 0 until b.length()) { val x=b.getJSONObject(i); val balanceValue=x.opt("stock_balances"); val n=when(balanceValue){ is JSONObject -> balanceValue.optInt("quantity"); is JSONArray -> (0 until balanceValue.length()).sumOf { balanceValue.getJSONObject(it).optInt("quantity") }; else -> 0 }; if(n!=0) bs+=x.optString("box_name") to n }
            Product(p.getLong("id"),p.optString("name"),p.optString("model"),p.optString("manufacturer"),p.optString("article"),p.optString("barcode"),p.optString("description"),p.optString("label_photo_path"),p.optString("product_photo_path"),bs.sumOf{it.second},bs)
        }
    }
    private fun compressPhoto(file: File): ByteArray {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        var sample = 1
        while (bounds.outWidth / sample > 1600 || bounds.outHeight / sample > 1600) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val bitmap = BitmapFactory.decodeFile(file.absolutePath, options)
            ?: throw IllegalStateException("Не удалось прочитать фотографию")
        var current = bitmap
        try {
            var quality = 82
            var bytes: ByteArray
            while (true) {
                val output = ByteArrayOutputStream()
                current.compress(Bitmap.CompressFormat.JPEG, quality, output)
                bytes = output.toByteArray()
                if (bytes.size <= 900 * 1024) return bytes
                if (quality > 55) quality -= 7
                else if (current.width > 900 || current.height > 900) {
                    val scaled = Bitmap.createScaledBitmap(current, (current.width * 0.8f).toInt().coerceAtLeast(1), (current.height * 0.8f).toInt().coerceAtLeast(1), true)
                    if (current !== bitmap) current.recycle()
                    current = scaled
                    quality = 72
                } else return bytes
            }
        } finally {
            if (current !== bitmap) current.recycle()
            bitmap.recycle()
        }
    }

    private suspend fun uploadPhoto(photoPath: String): String = withContext(Dispatchers.IO) {
        if (photoPath.isBlank()) return@withContext ""
        if (!photoPath.startsWith("file:")) return@withContext photoPath
        val localPath = Uri.parse(photoPath).path ?: throw IllegalStateException("Не найден файл фотографии")
        val file = File(localPath)
        if (!file.exists()) throw IllegalStateException("Файл фотографии не найден")
        val objectName = "item-${System.currentTimeMillis()}-${file.name.hashCode().toUInt()}.jpg"
        val upload = Request.Builder()
            .url("$BASE_URL/storage/v1/object/stock-photos/$objectName")
            .addHeader("apikey", PUBLIC_KEY)
            .addHeader("Authorization", "Bearer $PUBLIC_KEY")
            .addHeader("Content-Type", "image/jpeg")
            .addHeader("x-upsert", "true")
            .post(compressPhoto(file).toRequestBody("image/jpeg".toMediaType()))
            .build()
        client.newCall(upload).execute().use { response ->
            val responseText = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IllegalStateException("Ошибка загрузки фото ${response.code}: $responseText")
        }
        "$BASE_URL/storage/v1/object/public/stock-photos/$objectName"
    }

    suspend fun downloadPhoto(url: String): ByteArray = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IllegalStateException("Не удалось скачать фото: HTTP ${response.code}")
            response.body?.bytes() ?: throw IllegalStateException("Пустой файл фотографии")
        }
    }

    suspend fun addPhotos(productId: Long, photoPaths: List<String>) = withContext(Dispatchers.IO) {
        val cloudPhotos = photoPaths.map { uploadPhoto(it) }.filter { it.isNotBlank() }
        if (cloudPhotos.isEmpty()) return@withContext
        val rows = JSONArray()
        cloudPhotos.forEachIndexed { index, url -> rows.put(JSONObject().put("product_id", productId).put("photo_path", url).put("sort_order", System.currentTimeMillis().toInt() + index)) }
        val uploadRows = Request.Builder().url("$BASE_URL/rest/v1/product_photos")
            .addHeader("apikey", PUBLIC_KEY).addHeader("Authorization", "Bearer $PUBLIC_KEY")
            .addHeader("Content-Type", "application/json").addHeader("Prefer", "return=minimal")
            .post(rows.toString().toRequestBody(JSON_TYPE)).build()
        client.newCall(uploadRows).execute().use { response ->
            val bodyText = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IllegalStateException("Не удалось добавить фотографии: HTTP ${response.code}: $bodyText")
        }
    }

    suspend fun addProduct(name:String, model:String, maker:String, article:String, barcode:String, description:String, photoPaths:List<String>, box:String): Long = withContext(Dispatchers.IO) {
        val body=JSONObject().apply {
            put("p_name",name); put("p_model",model); put("p_manufacturer",maker)
            put("p_article",article); put("p_barcode",barcode.trim())
            put("p_description",description); put("p_box_name",box)
        }
        val result=request("rpc/add_stock_product_v5","POST",body.toString())
        val response = JSONObject(result)
        val productId = response.getLong("product_id")
        if (photoPaths.isNotEmpty()) addPhotos(productId, photoPaths)
        productId
    }
    suspend fun deleteProduct(productId:Long) = withContext(Dispatchers.IO) {
        val body=JSONObject().put("p_product_id",productId)
        request("rpc/delete_stock_product","POST",body.toString())
    }
    suspend fun move(productId:Long, box:String, qty:Int, incoming:Boolean) = withContext(Dispatchers.IO) {
        val body=JSONObject().apply { put("p_product_id",productId); put("p_box_name",box); put("p_quantity",qty); put("p_operation",if(incoming) "Приход" else "Расход") }
        request("rpc/move_stock","POST",body.toString())
    }
    private fun enc(s:String)=URLEncoder.encode(s,"UTF-8").replace("+","%20")
}
