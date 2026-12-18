package af.kabulfood.app

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

// ---------------------------------------------------------------- models

data class Restaurant(
    val id: String = "",
    val name: String = "",
    val area: String = "",
    val description: String = "",
    val deliveryFee: Int = 50,
    val open: Boolean = true
)

data class Dish(
    val id: String = "",
    val name: String = "",
    val restaurantId: String = "",
    val restaurantName: String = "",
    val area: String = "",
    val category: String = "",
    val price: Int = 0,
    val description: String = "",
    val emoji: String = "🍽️",
    val available: Boolean = true
)

data class OrderItem(val dishId: String, val name: String, val price: Int, val qty: Int)

data class FoodOrder(
    val code: String = "",
    val customerName: String = "",
    val phone: String = "",
    val area: String = "",
    val address: String = "",
    val notes: String = "",
    val items: List<OrderItem> = emptyList(),
    val itemsText: String = "",
    val subtotal: Int = 0,
    val deliveryFee: Int = 0,
    val total: Int = 0,
    val status: String = "new",
    val createdAt: String = ""
)

class ApiException(val dariMessage: String, val serverCode: String = "") :
    Exception("$dariMessage [$serverCode]")

object OrderStatus {
    val all = listOf("new", "preparing", "on_the_way", "delivered", "cancelled")
    fun dari(s: String): String = when (s) {
        "new" -> "تازه"
        "preparing" -> "در حال آماده‌سازی"
        "on_the_way" -> "ارسال شد"
        "delivered" -> "تحویل شد"
        "cancelled" -> "لغو شد"
        else -> s
    }
}

// ------------------------------------------------------------------- API

object FirebaseApi {

    private fun ensureConfigured() {
        if (!FirebaseConfig.isConfigured) throw ApiException(
            "سرور هنوز وصل نشده است. تنظیمات Firebase (کلید و شناسهٔ پروژه) در اپ وارد نشده؛ " +
                "لطفاً با مدیر Kabul Food تماس بگیرید.",
            "NOT_CONFIGURED"
        )
    }

    private val firestoreBase: String
        get() = "https://firestore.googleapis.com/v1/projects/" +
            FirebaseConfig.FIREBASE_PROJECT_ID + "/databases/(default)/documents"

    // ------------------------------------------------------------ HTTP core

    private data class HttpResult(val code: Int, val body: String)

    private fun http(
        method: String,
        url: String,
        jsonBody: String? = null,
        bearer: String? = null,
        formBody: String? = null
    ): HttpResult {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 20000
            readTimeout = 30000
            setRequestProperty("Accept", "application/json")
            if (bearer != null) setRequestProperty("Authorization", "Bearer $bearer")
            if (jsonBody != null || formBody != null) {
                doOutput = true
                setRequestProperty(
                    "Content-Type",
                    if (formBody != null) "application/x-www-form-urlencoded" else "application/json"
                )
            }
        }
        try {
            val payload = jsonBody ?: formBody
            if (payload != null) {
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let {
                BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() }
            } ?: ""
            return HttpResult(code, body)
        } catch (e: Exception) {
            throw ApiException(
                "انترنت وصل نیست یا سرور جواب نداد. وای‌فای یا دیتای موبایل را بررسی کنید و دوباره تلاش کنید.",
                "NETWORK:${e.javaClass.simpleName}"
            )
        } finally {
            conn.disconnect()
        }
    }

    private fun errorCode(body: String): String {
        return try {
            val err = JSONObject(body).optJSONObject("error")
            err?.optString("status")?.ifBlank { null }
                ?: err?.optString("message")?.substringBefore(" ") ?: ""
        } catch (e: Exception) {
            ""
        }
    }

    private fun dariFor(code: String, httpCode: Int): String = when {
        code.contains("EMAIL_NOT_FOUND") ->
            "حساب ادمین هنوز ساخته نشده است. بار اول «ساخت رمز ادمین» را بزنید و رمز خود را تعیین کنید."
        code.contains("INVALID_PASSWORD") || code.contains("INVALID_LOGIN_CREDENTIALS") ->
            "رمز عبور اشتباه است. دوباره دقیق وارد کنید."
        code.contains("EMAIL_EXISTS") ->
            "حساب ادمین قبلاً ساخته شده است؛ با همان رمز وارد شوید."
        code.contains("WEAK_PASSWORD") ->
            "رمز عبور ضعیف است؛ حداقل ۶ حرف یا عدد باشد."
        code.contains("TOO_MANY_ATTEMPTS") ->
            "تلاش‌های زیاد شده و ورود موقتاً بسته شده است؛ چند دقیقه بعد دوباره تلاش کنید."
        code.contains("PERMISSION_DENIED") || httpCode == 403 ->
            "سرور اجازه نداد. اگر ادمین هستید، یک بار خارج شوید و دوباره وارد شوید؛ " +
                "اگر باز هم نشد، قوانین سرور (Firestore Rules) درست تنظیم نشده است."
        code.contains("NOT_FOUND") || httpCode == 404 ->
            "یافت نشد. کد سفارش را دقیق بررسی کنید."
        code.contains("INVALID_ARGUMENT") || httpCode == 400 ->
            "سرور درخواست را قبول نکرد؛ اطلاعات واردشده را بررسی کنید."
        httpCode >= 500 ->
            "سرور موقتاً مشکل دارد؛ چند دقیقه بعد دوباره تلاش کنید."
        else -> "خطای سرور (کد $httpCode). دوباره تلاش کنید."
    }

    private fun checked(result: HttpResult): JSONObject {
        if (result.code in 200..299) {
            return if (result.body.isBlank()) JSONObject() else JSONObject(result.body)
        }
        val code = errorCode(result.body)
        throw ApiException(dariFor(code, result.code), code.ifBlank { "HTTP_${result.code}" })
    }

    // ------------------------------------------------- Firestore value codec

    private fun enc(value: Any?): JSONObject = when (value) {
        null -> JSONObject().put("nullValue", JSONObject.NULL)
        is String -> JSONObject().put("stringValue", value)
        is Boolean -> JSONObject().put("booleanValue", value)
        is Int -> JSONObject().put("integerValue", value.toString())
        is Long -> JSONObject().put("integerValue", value.toString())
        is Double -> JSONObject().put("doubleValue", value)
        is List<*> -> JSONObject().put(
            "arrayValue",
            JSONObject().put("values", JSONArray().apply { value.forEach { put(enc(it)) } })
        )
        is Map<*, *> -> JSONObject().put(
            "mapValue",
            JSONObject().put("fields", JSONObject().apply {
                value.forEach { (k, v) -> put(k.toString(), enc(v)) }
            })
        )
        else -> JSONObject().put("stringValue", value.toString())
    }

    private fun dec(v: JSONObject?): Any? {
        if (v == null) return null
        return when {
            v.has("stringValue") -> v.optString("stringValue")
            v.has("integerValue") -> v.optString("integerValue").toLongOrNull() ?: 0L
            v.has("doubleValue") -> v.optDouble("doubleValue")
            v.has("booleanValue") -> v.optBoolean("booleanValue")
            v.has("timestampValue") -> v.optString("timestampValue")
            v.has("arrayValue") -> {
                val arr = v.optJSONObject("arrayValue")?.optJSONArray("values") ?: JSONArray()
                (0 until arr.length()).map { dec(arr.optJSONObject(it)) }
            }
            v.has("mapValue") -> {
                val fields = v.optJSONObject("mapValue")?.optJSONObject("fields") ?: JSONObject()
                val map = mutableMapOf<String, Any?>()
                fields.keys().forEach { k -> map[k] = dec(fields.optJSONObject(k)) }
                map
            }
            else -> null
        }
    }

    private fun fieldsOf(doc: JSONObject): Map<String, Any?> {
        val fields = doc.optJSONObject("fields") ?: JSONObject()
        val map = mutableMapOf<String, Any?>()
        fields.keys().forEach { k -> map[k] = dec(fields.optJSONObject(k)) }
        return map
    }

    private fun docIdOf(doc: JSONObject): String =
        doc.optString("name").substringAfterLast("/")

    private fun str(m: Map<String, Any?>, k: String): String = (m[k] as? String) ?: ""
    private fun int(m: Map<String, Any?>, k: String): Int =
        ((m[k] as? Number)?.toInt()) ?: (m[k] as? String)?.toIntOrNull() ?: 0
    private fun bool(m: Map<String, Any?>, k: String, def: Boolean): Boolean =
        (m[k] as? Boolean) ?: def

    private fun encodeFields(fields: Map<String, Any?>): JSONObject =
        JSONObject().put("fields", JSONObject().apply {
            fields.forEach { (k, v) -> put(k, enc(v)) }
        })

    // ------------------------------------------------------------- CRUD core

    private suspend fun listCollection(
        collection: String,
        bearer: String? = null
    ): List<JSONObject> = withContext(Dispatchers.IO) {
        ensureConfigured()
        val docs = mutableListOf<JSONObject>()
        var pageToken: String? = null
        do {
            var url = "$firestoreBase/$collection?pageSize=200"
            if (pageToken != null) url += "&pageToken=" + URLEncoder.encode(pageToken, "UTF-8")
            val json = checked(http("GET", url, bearer = bearer))
            val arr = json.optJSONArray("documents") ?: JSONArray()
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { docs.add(it) }
            pageToken = json.optString("nextPageToken").ifBlank { null }
        } while (pageToken != null)
        docs
    }

    private suspend fun createDoc(
        collection: String,
        fields: Map<String, Any?>,
        bearer: String? = null,
        documentId: String? = null
    ): String = withContext(Dispatchers.IO) {
        ensureConfigured()
        var url = "$firestoreBase/$collection"
        if (documentId != null) url += "?documentId=" + URLEncoder.encode(documentId, "UTF-8")
        val json = checked(http("POST", url, encodeFields(fields).toString(), bearer))
        docIdOf(json)
    }

    private suspend fun patchDoc(
        collection: String,
        id: String,
        fields: Map<String, Any?>,
        bearer: String
    ): Unit = withContext(Dispatchers.IO) {
        ensureConfigured()
        val mask = fields.keys.joinToString("&") {
            "updateMask.fieldPaths=" + URLEncoder.encode(it, "UTF-8")
        }
        val url = "$firestoreBase/$collection/${URLEncoder.encode(id, "UTF-8")}?$mask"
        checked(http("PATCH", url, encodeFields(fields).toString(), bearer))
        Unit
    }

    private suspend fun deleteDoc(collection: String, id: String, bearer: String): Unit =
        withContext(Dispatchers.IO) {
            ensureConfigured()
            val url = "$firestoreBase/$collection/${URLEncoder.encode(id, "UTF-8")}"
            checked(http("DELETE", url, bearer = bearer))
            Unit
        }

    private suspend fun getDoc(collection: String, id: String, bearer: String? = null): JSONObject =
        withContext(Dispatchers.IO) {
            ensureConfigured()
            val url = "$firestoreBase/$collection/${URLEncoder.encode(id, "UTF-8")}"
            checked(http("GET", url, bearer = bearer))
        }

    // ------------------------------------------------------------ restaurants

    suspend fun fetchRestaurants(): List<Restaurant> =
        listCollection("restaurants").map { doc ->
            val m = fieldsOf(doc)
            Restaurant(
                id = docIdOf(doc),
                name = str(m, "name"),
                area = str(m, "area"),
                description = str(m, "description"),
                deliveryFee = int(m, "deliveryFee").let { if (it == 0 && m["deliveryFee"] == null) 50 else it },
                open = bool(m, "open", true)
            )
        }.sortedBy { it.name }

    suspend fun saveRestaurant(r: Restaurant, bearer: String): String {
        val fields = mapOf<String, Any?>(
            "name" to r.name, "area" to r.area, "description" to r.description,
            "deliveryFee" to r.deliveryFee, "open" to r.open
        )
        return if (r.id.isBlank()) createDoc("restaurants", fields, bearer)
        else { patchDoc("restaurants", r.id, fields, bearer); r.id }
    }

    suspend fun deleteRestaurant(id: String, bearer: String) = deleteDoc("restaurants", id, bearer)

    // ------------------------------------------------------------------ dishes

    suspend fun fetchDishes(): List<Dish> =
        listCollection("dishes").map { doc ->
            val m = fieldsOf(doc)
            Dish(
                id = docIdOf(doc),
                name = str(m, "name"),
                restaurantId = str(m, "restaurantId"),
                restaurantName = str(m, "restaurantName"),
                area = str(m, "area"),
                category = str(m, "category"),
                price = int(m, "price"),
                description = str(m, "description"),
                emoji = str(m, "emoji").ifBlank { "🍽️" },
                available = bool(m, "available", true)
            )
        }.sortedWith(compareBy({ it.restaurantName }, { it.name }))

    suspend fun saveDish(d: Dish, bearer: String): String {
        val fields = mapOf<String, Any?>(
            "name" to d.name, "restaurantId" to d.restaurantId,
            "restaurantName" to d.restaurantName, "area" to d.area,
            "category" to d.category, "price" to d.price,
            "description" to d.description, "emoji" to d.emoji,
            "available" to d.available
        )
        return if (d.id.isBlank()) createDoc("dishes", fields, bearer)
        else { patchDoc("dishes", d.id, fields, bearer); d.id }
    }

    suspend fun deleteDish(id: String, bearer: String) = deleteDoc("dishes", id, bearer)

    // ------------------------------------------------------------------ orders

    private fun orderFrom(doc: JSONObject): FoodOrder {
        val m = fieldsOf(doc)
        val rawItems = (m["items"] as? List<*>) ?: emptyList<Any?>()
        val items = rawItems.mapNotNull { entry ->
            val im = entry as? Map<*, *> ?: return@mapNotNull null
            @Suppress("UNCHECKED_CAST")
            val map = im as Map<String, Any?>
            OrderItem(
                dishId = str(map, "dishId"), name = str(map, "name"),
                price = int(map, "price"), qty = int(map, "qty")
            )
        }
        return FoodOrder(
            code = docIdOf(doc),
            customerName = str(m, "customerName"), phone = str(m, "phone"),
            area = str(m, "area"), address = str(m, "address"), notes = str(m, "notes"),
            items = items, itemsText = str(m, "itemsText"),
            subtotal = int(m, "subtotal"), deliveryFee = int(m, "deliveryFee"),
            total = int(m, "total"), status = str(m, "status").ifBlank { "new" },
            createdAt = str(m, "createdAt")
        )
    }

    fun newOrderCode(): String {
        val chars = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
        val rnd = java.security.SecureRandom()
        return "KF-" + (1..8).map { chars[rnd.nextInt(chars.length)] }.joinToString("")
    }

    fun nowIso(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date())
    }

    /** Creates the order with document ID = order code (unguessable). */
    suspend fun placeOrder(order: FoodOrder): FoodOrder {
        val fields = mapOf<String, Any?>(
            "customerName" to order.customerName,
            "phone" to order.phone,
            "area" to order.area,
            "address" to order.address,
            "notes" to order.notes,
            "items" to order.items.map {
                mapOf<String, Any?>(
                    "dishId" to it.dishId, "name" to it.name,
                    "price" to it.price, "qty" to it.qty
                )
            },
            "itemsText" to order.itemsText,
            "subtotal" to order.subtotal,
            "deliveryFee" to order.deliveryFee,
            "total" to order.total,
            "status" to "new",
            "createdAt" to order.createdAt
        )
        createDoc("orders", fields, bearer = null, documentId = order.code)
        return order
    }

    /** Public single-document get by code (rules allow get, not list). */
    suspend fun fetchOrderByCode(code: String): FoodOrder =
        orderFrom(getDoc("orders", code.trim().uppercase()))

    suspend fun fetchOrdersAdmin(bearer: String): List<FoodOrder> =
        listCollection("orders", bearer).map { orderFrom(it) }
            .sortedByDescending { it.createdAt }

    suspend fun updateOrderStatus(code: String, status: String, bearer: String) =
        patchDoc("orders", code, mapOf("status" to status), bearer)

    suspend fun deleteOrder(code: String, bearer: String) = deleteDoc("orders", code, bearer)

    // -------------------------------------------------------------------- auth

    data class AuthSession(
        val idToken: String,
        val refreshToken: String,
        val email: String,
        val expiresAtEpochSec: Long
    )

    private suspend fun authCall(endpoint: String, email: String, password: String): AuthSession =
        withContext(Dispatchers.IO) {
            ensureConfigured()
            val url = "https://identitytoolkit.googleapis.com/v1/accounts:$endpoint?key=" +
                FirebaseConfig.FIREBASE_API_KEY
            val body = JSONObject()
                .put("email", email).put("password", password)
                .put("returnSecureToken", true).toString()
            val json = checked(http("POST", url, body))
            val expiresIn = json.optString("expiresIn").toLongOrNull() ?: 3600L
            AuthSession(
                idToken = json.optString("idToken"),
                refreshToken = json.optString("refreshToken"),
                email = json.optString("email"),
                expiresAtEpochSec = System.currentTimeMillis() / 1000 + expiresIn - 60
            )
        }

    suspend fun signIn(email: String, password: String): AuthSession =
        authCall("signInWithPassword", email, password)

    suspend fun signUp(email: String, password: String): AuthSession =
        authCall("signUp", email, password)

    suspend fun refresh(session: AuthSession): AuthSession = withContext(Dispatchers.IO) {
        ensureConfigured()
        val url = "https://securetoken.googleapis.com/v1/token?key=" + FirebaseConfig.FIREBASE_API_KEY
        val form = "grant_type=refresh_token&refresh_token=" +
            URLEncoder.encode(session.refreshToken, "UTF-8")
        val json = checked(http("POST", url, formBody = form))
        val expiresIn = json.optString("expires_in").toLongOrNull() ?: 3600L
        AuthSession(
            idToken = json.optString("id_token"),
            refreshToken = json.optString("refresh_token").ifBlank { session.refreshToken },
            email = session.email,
            expiresAtEpochSec = System.currentTimeMillis() / 1000 + expiresIn - 60
        )
    }

    suspend fun changePassword(session: AuthSession, newPassword: String): AuthSession =
        withContext(Dispatchers.IO) {
            ensureConfigured()
            val url = "https://identitytoolkit.googleapis.com/v1/accounts:update?key=" +
                FirebaseConfig.FIREBASE_API_KEY
            val body = JSONObject()
                .put("idToken", session.idToken).put("password", newPassword)
                .put("returnSecureToken", true).toString()
            val json = checked(http("POST", url, body))
            val expiresIn = json.optString("expiresIn").toLongOrNull() ?: 3600L
            AuthSession(
                idToken = json.optString("idToken"),
                refreshToken = json.optString("refreshToken").ifBlank { session.refreshToken },
                email = session.email,
                expiresAtEpochSec = System.currentTimeMillis() / 1000 + expiresIn - 60
            )
        }
}

// ------------------------------------------------------- session persistence

object AdminSessionStore {
    private const val PREFS = "kabulfood_admin"

    fun save(ctx: Context, s: FirebaseApi.AuthSession) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("idToken", s.idToken)
            .putString("refreshToken", s.refreshToken)
            .putString("email", s.email)
            .putLong("expiresAt", s.expiresAtEpochSec)
            .apply()
    }

    fun load(ctx: Context): FirebaseApi.AuthSession? {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val id = p.getString("idToken", null) ?: return null
        val refresh = p.getString("refreshToken", null) ?: return null
        val email = p.getString("email", "") ?: ""
        if (email != FirebaseConfig.ADMIN_EMAIL) return null
        return FirebaseApi.AuthSession(id, refresh, email, p.getLong("expiresAt", 0L))
    }

    fun clear(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }

    /** Returns a session with a valid idToken, refreshing if needed. */
    suspend fun validSession(
        ctx: Context,
        current: FirebaseApi.AuthSession?
    ): FirebaseApi.AuthSession? {
        val s = current ?: load(ctx) ?: return null
        if (System.currentTimeMillis() / 1000 < s.expiresAtEpochSec) return s
        return try {
            val refreshed = FirebaseApi.refresh(s)
            save(ctx, refreshed)
            refreshed
        } catch (e: ApiException) {
            clear(ctx)
            null
        }
    }
}
