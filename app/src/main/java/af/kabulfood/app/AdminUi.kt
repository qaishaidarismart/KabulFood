package af.kabulfood.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

private enum class AdminTab(val dari: String) {
    ORDERS("سفارش‌ها"), RESTAURANTS("رستورانت‌ها"), DISHES("غذاها"), SETTINGS("تنظیمات")
}

@Composable
fun AdminScreen(notify: (String) -> Unit, onMenuChanged: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var session by remember { mutableStateOf<FirebaseApi.AuthSession?>(null) }
    var checking by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        session = AdminSessionStore.validSession(ctx, null)
        checking = false
    }

    when {
        checking -> LoadingRow("ورود ادمین بررسی می‌شود…")
        session == null -> AdminLogin(
            notify = notify,
            onLoggedIn = { s -> session = s }
        )
        else -> AdminPanel(
            session = session!!,
            onSession = { s ->
                session = s
                if (s != null) AdminSessionStore.save(ctx, s) else AdminSessionStore.clear(ctx)
            },
            notify = notify,
            onMenuChanged = onMenuChanged
        )
    }
}

// -------------------------------------------------------------------- login

@Composable
private fun AdminLogin(notify: (String) -> Unit, onLoggedIn: (FirebaseApi.AuthSession) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var setupMode by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun finish(s: FirebaseApi.AuthSession) {
        if (s.email != FirebaseConfig.ADMIN_EMAIL) {
            error = "این حساب ادمین نیست. فقط ${FirebaseConfig.ADMIN_EMAIL} اجازه دارد."
            return
        }
        AdminSessionStore.save(ctx, s)
        notify("خوش آمدید قیس جان ✅")
        onLoggedIn(s)
    }

    LazyColumn(
        Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("پنل مدیریت Kabul Food", fontSize = 23.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
            Text("دسترسی فقط برای مدیر اصلی", color = Orange, fontWeight = FontWeight.Bold)
        }
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        if (setupMode) "ساخت رمز ادمین (بار اول)" else "ورود مدیر",
                        fontWeight = FontWeight.Bold, fontSize = 18.sp
                    )
                    OutlinedTextField(
                        value = FirebaseConfig.ADMIN_EMAIL, onValueChange = {},
                        readOnly = true, singleLine = true,
                        label = { Text("ایمیل ادمین") }, modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = password, onValueChange = { password = it },
                        singleLine = true, label = { Text("رمز عبور") },
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (setupMode) {
                        OutlinedTextField(
                            value = confirm, onValueChange = { confirm = it },
                            singleLine = true, label = { Text("تکرار رمز عبور") },
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            "رمز را خودتان تعیین می‌کنید و فقط نزد سرور Firebase به‌صورت امن نگه داشته می‌شود. " +
                                "آن را به هیچ‌کس ندهید و در جایی امن یادداشت کنید.",
                            color = Color.Gray, fontSize = 12.sp
                        )
                    }
                    error?.let { ErrorCard(it) }
                    Button(
                        onClick = {
                            when {
                                password.length < 6 ->
                                    error = "رمز عبور حداقل ۶ حرف یا عدد باشد."
                                setupMode && password != confirm ->
                                    error = "رمز و تکرار آن یکسان نیست."
                                else -> {
                                    error = null; busy = true
                                    scope.launch {
                                        try {
                                            val s = if (setupMode)
                                                FirebaseApi.signUp(FirebaseConfig.ADMIN_EMAIL, password)
                                            else
                                                FirebaseApi.signIn(FirebaseConfig.ADMIN_EMAIL, password)
                                            finish(s)
                                        } catch (e: ApiException) {
                                            error = e.dariMessage
                                            if (e.serverCode.contains("EMAIL_NOT_FOUND")) setupMode = true
                                            if (e.serverCode.contains("EMAIL_EXISTS")) setupMode = false
                                        } catch (e: Exception) {
                                            error = "ورود انجام نشد؛ انترنت را بررسی کنید و دوباره تلاش کنید."
                                        } finally { busy = false }
                                    }
                                }
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Orange)
                    ) {
                        if (busy) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp)); Text("در حال بررسی…")
                        } else Text(if (setupMode) "ساخت رمز و ورود" else "ورود امن مدیر")
                    }
                    TextButton(onClick = { setupMode = !setupMode; error = null }) {
                        Text(
                            if (setupMode) "حساب دارم؛ ورود"
                            else "بار اول است؛ ساخت رمز ادمین",
                            color = DarkOrange
                        )
                    }
                }
            }
        }
        item {
            Text(
                "Kabul Food نسخهٔ $APP_VERSION • ورود ادمین با سرور واقعی Firebase بررسی می‌شود؛ " +
                    "رمز در اپ ذخیره نمی‌شود.",
                color = Color.Gray, fontSize = 11.sp
            )
        }
    }
}

// -------------------------------------------------------------------- panel

@Composable
private fun AdminPanel(
    session: FirebaseApi.AuthSession,
    onSession: (FirebaseApi.AuthSession?) -> Unit,
    notify: (String) -> Unit,
    onMenuChanged: () -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(AdminTab.ORDERS) }
    var orders by remember { mutableStateOf<List<FoodOrder>>(emptyList()) }
    var restaurants by remember { mutableStateOf<List<Restaurant>>(emptyList()) }
    var dishes by remember { mutableStateOf<List<Dish>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    suspend fun token(): String? {
        val valid = AdminSessionStore.validSession(ctx, session)
        if (valid == null) {
            onSession(null)
            notify("نشست ادمین تمام شده؛ دوباره وارد شوید.")
            return null
        }
        if (valid.idToken != session.idToken) onSession(valid)
        return valid.idToken
    }

    fun refresh() {
        scope.launch {
            loading = true
            try {
                val t = token() ?: return@launch
                orders = FirebaseApi.fetchOrdersAdmin(t)
                restaurants = FirebaseApi.fetchRestaurants()
                dishes = FirebaseApi.fetchDishes()
                error = null
            } catch (e: ApiException) {
                error = e.dariMessage
            } catch (e: Exception) {
                error = "اطلاعات از سرور گرفته نشد؛ انترنت را بررسی کنید."
            } finally { loading = false }
        }
    }
    LaunchedEffect(Unit) { refresh() }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("پنل مدیریت", fontWeight = FontWeight.ExtraBold, color = Ink, fontSize = 20.sp)
                Text(session.email, color = Color.Gray, fontSize = 12.sp)
            }
            IconButton(onClick = { refresh() }) {
                Icon(Icons.Default.Refresh, "تازه کردن", tint = Orange)
            }
        }
        ScrollableTabRow(selectedTabIndex = tab.ordinal, containerColor = Cream) {
            AdminTab.values().forEach { t ->
                Tab(
                    selected = tab == t, onClick = { tab = t },
                    text = {
                        Text(
                            if (t == AdminTab.ORDERS && orders.count { it.status == "new" } > 0)
                                "${t.dari} (${orders.count { it.status == "new" }})"
                            else t.dari
                        )
                    }
                )
            }
        }
        when {
            loading -> LoadingRow("اطلاعات از سرور گرفته می‌شود…")
            error != null -> Box(Modifier.padding(16.dp)) { ErrorCard(error!!) { refresh() } }
            else -> when (tab) {
                AdminTab.ORDERS -> AdminOrders(
                    orders = orders,
                    onStatus = { order, status ->
                        scope.launch {
                            try {
                                val t = token() ?: return@launch
                                FirebaseApi.updateOrderStatus(order.code, status, t)
                                orders = orders.map {
                                    if (it.code == order.code) it.copy(status = status) else it
                                }
                                notify("حالت سفارش ${order.code}: ${OrderStatus.dari(status)}")
                            } catch (e: ApiException) { notify(e.dariMessage) }
                        }
                    },
                    onDelete = { order ->
                        scope.launch {
                            try {
                                val t = token() ?: return@launch
                                FirebaseApi.deleteOrder(order.code, t)
                                orders = orders.filter { it.code != order.code }
                                notify("سفارش ${order.code} حذف شد.")
                            } catch (e: ApiException) { notify(e.dariMessage) }
                        }
                    }
                )
                AdminTab.RESTAURANTS -> AdminRestaurants(
                    restaurants = restaurants,
                    onSave = { r, done ->
                        scope.launch {
                            try {
                                val t = token() ?: return@launch
                                FirebaseApi.saveRestaurant(r, t)
                                notify("رستورانت ذخیره شد ✅")
                                done(true); refresh(); onMenuChanged()
                            } catch (e: ApiException) { notify(e.dariMessage); done(false) }
                        }
                    },
                    onDelete = { r ->
                        scope.launch {
                            try {
                                val t = token() ?: return@launch
                                FirebaseApi.deleteRestaurant(r.id, t)
                                notify("رستورانت «${r.name}» حذف شد.")
                                refresh(); onMenuChanged()
                            } catch (e: ApiException) { notify(e.dariMessage) }
                        }
                    }
                )
                AdminTab.DISHES -> AdminDishes(
                    dishes = dishes, restaurants = restaurants,
                    onSave = { d, done ->
                        scope.launch {
                            try {
                                val t = token() ?: return@launch
                                FirebaseApi.saveDish(d, t)
                                notify("غذا ذخیره شد ✅")
                                done(true); refresh(); onMenuChanged()
                            } catch (e: ApiException) { notify(e.dariMessage); done(false) }
                        }
                    },
                    onDelete = { d ->
                        scope.launch {
                            try {
                                val t = token() ?: return@launch
                                FirebaseApi.deleteDish(d.id, t)
                                notify("غذای «${d.name}» حذف شد.")
                                refresh(); onMenuChanged()
                            } catch (e: ApiException) { notify(e.dariMessage) }
                        }
                    }
                )
                AdminTab.SETTINGS -> AdminSettings(
                    session = session,
                    counts = Triple(orders.size, restaurants.size, dishes.size),
                    onLogout = { onSession(null); notify("از پنل مدیریت خارج شدید.") },
                    onSession = onSession,
                    notify = notify,
                    onSeed = { done ->
                        scope.launch {
                            try {
                                val t = token() ?: return@launch
                                seedSampleData(t)
                                notify("دادهٔ نمونه ثبت شد؛ حالا قیمت‌ها را واقعی کنید.")
                                done(true); refresh(); onMenuChanged()
                            } catch (e: ApiException) { notify(e.dariMessage); done(false) }
                        }
                    }
                )
            }
        }
    }
}

private suspend fun seedSampleData(bearer: String) {
    val rid = FirebaseApi.saveRestaurant(
        Restaurant(
            name = "رستورانت نمونه کابل", area = "شهرنو",
            description = "نمونه — نام و قیمت‌ها را از پنل مدیریت واقعی کنید.",
            deliveryFee = 50, open = true
        ), bearer
    )
    val sample = listOf(
        Dish(name = "قابلی پلو (نمونه)", category = "غذای اصلی", price = 280, emoji = "🍛", description = "برنج، گوشت و کشمش"),
        Dish(name = "کباب افغانی (نمونه)", category = "غذای اصلی", price = 350, emoji = "🍢", description = "کباب تازه با نان"),
        Dish(name = "منتو (نمونه)", category = "غذای اصلی", price = 220, emoji = "🥟", description = "منتوی افغانی با ماست"),
        Dish(name = "بولانی (نمونه)", category = "پیش‌غذا", price = 100, emoji = "🥙", description = "بولانی سبزی تازه"),
        Dish(name = "آشک (نمونه)", category = "غذای اصلی", price = 180, emoji = "🍜", description = "آشک با چکه")
    )
    for (d in sample) {
        FirebaseApi.saveDish(
            d.copy(restaurantId = rid, restaurantName = "رستورانت نمونه کابل", area = "شهرنو"),
            bearer
        )
    }
}

// ------------------------------------------------------------------- orders

@Composable
private fun AdminOrders(
    orders: List<FoodOrder>,
    onStatus: (FoodOrder, String) -> Unit,
    onDelete: (FoodOrder) -> Unit
) {
    var filter by remember { mutableStateOf("all") }
    var detail by remember { mutableStateOf<FoodOrder?>(null) }
    val visible = if (filter == "all") orders else orders.filter { it.status == filter }

    LazyColumn(
        Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = filter == "all", onClick = { filter = "all" },
                    label = { Text("همه", fontSize = 12.sp) })
                OrderStatus.all.forEach { s ->
                    FilterChip(selected = filter == s, onClick = { filter = s },
                        label = { Text(OrderStatus.dari(s), fontSize = 12.sp) })
                }
            }
        }
        if (visible.isEmpty()) {
            item {
                Text(
                    if (orders.isEmpty()) "هنوز سفارشی از مشتری نیامده است."
                    else "در این حالت سفارشی نیست.",
                    color = Color.Gray
                )
            }
        }
        items(visible, key = { it.code }) { order ->
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                modifier = Modifier.fillMaxWidth().clickable { detail = order }
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(order.code, fontWeight = FontWeight.ExtraBold, color = DarkOrange)
                        Text(
                            OrderStatus.dari(order.status),
                            color = when (order.status) {
                                "new" -> Red; "delivered" -> Green
                                "cancelled" -> Color.Gray; else -> Orange
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text("${order.customerName} • ${order.phone} • ${order.area}", fontSize = 13.sp)
                    Text(order.itemsText, fontSize = 13.sp, color = Color.Gray)
                    Text("مجموع: ${order.total} افغانی", fontWeight = FontWeight.Bold, color = Ink)
                }
            }
        }
    }

    detail?.let { order ->
        var confirmDelete by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { detail = null },
            title = { Text("سفارش ${order.code}", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("مشتری: ${order.customerName}")
                    Text("تماس: ${order.phone}")
                    Text("منطقه: ${order.area}")
                    Text("آدرس: ${order.address}")
                    if (order.notes.isNotBlank()) Text("یادداشت: ${order.notes}")
                    Divider()
                    Text(order.itemsText)
                    Text("مجموع غذا: ${order.subtotal} افغانی")
                    Text("هزینهٔ تحویل: ${order.deliveryFee} افغانی")
                    Text("مجموع قابل پرداخت نقدی: ${order.total} افغانی", fontWeight = FontWeight.ExtraBold)
                    Text("حالت فعلی: ${OrderStatus.dari(order.status)}", fontWeight = FontWeight.Bold, color = Orange)
                    Text("تغییر حالت:", fontWeight = FontWeight.Bold)
                    OrderStatus.all.forEach { s ->
                        if (s != order.status) {
                            OutlinedButton(
                                onClick = { onStatus(order, s); detail = order.copy(status = s) },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(OrderStatus.dari(s)) }
                        }
                    }
                    if (confirmDelete) {
                        Text("این سفارش برای همیشه حذف شود؟", color = Red, fontWeight = FontWeight.Bold)
                        Button(
                            onClick = { onDelete(order); detail = null },
                            colors = ButtonDefaults.buttonColors(containerColor = Red),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("بلی، حذف کو") }
                    } else {
                        TextButton(onClick = { confirmDelete = true }) {
                            Text("حذف سفارش", color = Red)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { detail = null }) { Text("بستن") } }
        )
    }
}

// -------------------------------------------------------------- restaurants

@Composable
private fun AdminRestaurants(
    restaurants: List<Restaurant>,
    onSave: (Restaurant, (Boolean) -> Unit) -> Unit,
    onDelete: (Restaurant) -> Unit
) {
    var editing by remember { mutableStateOf<Restaurant?>(null) }
    var adding by remember { mutableStateOf(false) }

    LazyColumn(
        Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Button(
                onClick = { adding = true },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Orange)
            ) {
                Icon(Icons.Default.Add, null); Spacer(Modifier.width(6.dp)); Text("افزودن رستورانت")
            }
        }
        if (restaurants.isEmpty()) item {
            Text("هنوز رستورانتی ثبت نشده است. از دکمهٔ بالا اضافه کنید.", color = Color.Gray)
        }
        items(restaurants, key = { it.id }) { r ->
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(r.name, fontWeight = FontWeight.Bold, color = Ink)
                        Text(
                            "${r.area} • تحویل ${r.deliveryFee} افغانی • ${if (r.open) "باز" else "بسته"}",
                            color = if (r.open) Green else Red, fontSize = 12.sp
                        )
                        if (r.description.isNotBlank())
                            Text(r.description, color = Color.Gray, fontSize = 12.sp)
                    }
                    IconButton(onClick = { editing = r }) {
                        Icon(Icons.Default.Edit, "ویرایش", tint = Orange)
                    }
                }
            }
        }
    }

    if (adding) {
        RestaurantDialog(
            initial = Restaurant(), onDismiss = { adding = false },
            onSave = { r, done -> onSave(r) { ok -> done(ok); if (ok) adding = false } },
            onDelete = null
        )
    }
    editing?.let { r ->
        RestaurantDialog(
            initial = r, onDismiss = { editing = null },
            onSave = { saved, done -> onSave(saved) { ok -> done(ok); if (ok) editing = null } },
            onDelete = { onDelete(r); editing = null }
        )
    }
}

@Composable
private fun RestaurantDialog(
    initial: Restaurant,
    onDismiss: () -> Unit,
    onSave: (Restaurant, (Boolean) -> Unit) -> Unit,
    onDelete: (() -> Unit)?
) {
    var name by remember { mutableStateOf(initial.name) }
    var area by remember { mutableStateOf(initial.area.ifBlank { AREAS.first() }) }
    var customArea by remember { mutableStateOf("") }
    var description by remember { mutableStateOf(initial.description) }
    var fee by remember { mutableStateOf(initial.deliveryFee.toString()) }
    var open by remember { mutableStateOf(initial.open) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id.isBlank()) "رستورانت تازه" else "ویرایش رستورانت", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("نام رستورانت *") },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("منطقه:", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AREAS.forEach { a ->
                        FilterChip(selected = area == a, onClick = { area = a; customArea = "" },
                            label = { Text(a, fontSize = 12.sp) })
                    }
                }
                OutlinedTextField(customArea, { customArea = it },
                    label = { Text("یا منطقهٔ دیگر (اختیاری)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(description, { description = it },
                    label = { Text("توضیحات") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(fee, { fee = it.filter { c -> c.isDigit() } },
                    label = { Text("هزینهٔ تحویل (افغانی)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("رستورانت باز است", Modifier.weight(1f))
                    Switch(checked = open, onCheckedChange = { open = it })
                }
                error?.let { Text(it, color = Red, fontSize = 13.sp) }
                if (onDelete != null) {
                    if (confirmDelete) {
                        Button(
                            onClick = onDelete,
                            colors = ButtonDefaults.buttonColors(containerColor = Red),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("بلی، رستورانت حذف شود") }
                    } else {
                        TextButton(onClick = { confirmDelete = true }) {
                            Text("حذف رستورانت", color = Red)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isBlank()) { error = "نام رستورانت را وارد کنید."; return@Button }
                    busy = true
                    onSave(
                        initial.copy(
                            name = name.trim(),
                            area = customArea.trim().ifBlank { area },
                            description = description.trim(),
                            deliveryFee = fee.toIntOrNull() ?: 50,
                            open = open
                        )
                    ) { busy = false }
                },
                enabled = !busy,
                colors = ButtonDefaults.buttonColors(containerColor = Orange)
            ) { Text(if (busy) "در حال ذخیره…" else "ذخیره") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("لغو") } }
    )
}

// -------------------------------------------------------------------- dishes

@Composable
private fun AdminDishes(
    dishes: List<Dish>, restaurants: List<Restaurant>,
    onSave: (Dish, (Boolean) -> Unit) -> Unit,
    onDelete: (Dish) -> Unit
) {
    var editing by remember { mutableStateOf<Dish?>(null) }
    var adding by remember { mutableStateOf(false) }

    LazyColumn(
        Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Button(
                onClick = { adding = true }, enabled = restaurants.isNotEmpty(),
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Orange)
            ) {
                Icon(Icons.Default.Add, null); Spacer(Modifier.width(6.dp)); Text("افزودن غذا")
            }
            if (restaurants.isEmpty())
                Text("اول یک رستورانت اضافه کنید، بعد غذا.", color = Red, fontSize = 12.sp)
        }
        if (dishes.isEmpty()) item {
            Text("هنوز غذایی ثبت نشده است.", color = Color.Gray)
        }
        items(dishes, key = { it.id }) { d ->
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(d.emoji, fontSize = 26.sp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(d.name, fontWeight = FontWeight.Bold, color = Ink)
                        Text(
                            "${d.restaurantName} • ${d.category} • ${d.price} افغانی" +
                                if (d.available) "" else " • ناموجود",
                            color = if (d.available) Color.Gray else Red, fontSize = 12.sp
                        )
                    }
                    IconButton(onClick = { editing = d }) {
                        Icon(Icons.Default.Edit, "ویرایش", tint = Orange)
                    }
                }
            }
        }
    }

    if (adding) {
        DishDialog(
            initial = Dish(), restaurants = restaurants, onDismiss = { adding = false },
            onSave = { d, done -> onSave(d) { ok -> done(ok); if (ok) adding = false } },
            onDelete = null
        )
    }
    editing?.let { d ->
        DishDialog(
            initial = d, restaurants = restaurants, onDismiss = { editing = null },
            onSave = { saved, done -> onSave(saved) { ok -> done(ok); if (ok) editing = null } },
            onDelete = { onDelete(d); editing = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DishDialog(
    initial: Dish, restaurants: List<Restaurant>,
    onDismiss: () -> Unit,
    onSave: (Dish, (Boolean) -> Unit) -> Unit,
    onDelete: (() -> Unit)?
) {
    var name by remember { mutableStateOf(initial.name) }
    var restaurant by remember {
        mutableStateOf(
            restaurants.firstOrNull { it.id == initial.restaurantId } ?: restaurants.firstOrNull()
        )
    }
    var category by remember { mutableStateOf(initial.category.ifBlank { "غذای اصلی" }) }
    var price by remember { mutableStateOf(if (initial.price == 0) "" else initial.price.toString()) }
    var description by remember { mutableStateOf(initial.description) }
    var emoji by remember { mutableStateOf(initial.emoji) }
    var available by remember { mutableStateOf(initial.available) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var restExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id.isBlank()) "غذای تازه" else "ویرایش غذا", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("نام غذا *") },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                ExposedDropdownMenuBox(
                    expanded = restExpanded, onExpandedChange = { restExpanded = it }
                ) {
                    OutlinedTextField(
                        value = restaurant?.name ?: "", onValueChange = {},
                        readOnly = true, label = { Text("رستورانت *") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = restExpanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = restExpanded, onDismissRequest = { restExpanded = false }
                    ) {
                        restaurants.forEach { r ->
                            DropdownMenuItem(
                                text = { Text("${r.name} (${r.area})") },
                                onClick = { restaurant = r; restExpanded = false }
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("غذای اصلی", "پیش‌غذا", "نوشیدنی", "شیرینی").forEach { c ->
                        FilterChip(selected = category == c, onClick = { category = c },
                            label = { Text(c, fontSize = 11.sp) })
                    }
                }
                OutlinedTextField(price, { price = it.filter { ch -> ch.isDigit() } },
                    label = { Text("قیمت (افغانی) *") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth())
                OutlinedTextField(description, { description = it },
                    label = { Text("توضیحات") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(emoji, { emoji = it },
                    label = { Text("نشانهٔ غذا (ایموجی)") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("غذا موجود است", Modifier.weight(1f))
                    Switch(checked = available, onCheckedChange = { available = it })
                }
                error?.let { Text(it, color = Red, fontSize = 13.sp) }
                if (onDelete != null) {
                    if (confirmDelete) {
                        Button(
                            onClick = onDelete,
                            colors = ButtonDefaults.buttonColors(containerColor = Red),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("بلی، غذا حذف شود") }
                    } else {
                        TextButton(onClick = { confirmDelete = true }) {
                            Text("حذف غذا", color = Red)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val r = restaurant
                    when {
                        name.isBlank() -> error = "نام غذا را وارد کنید."
                        r == null -> error = "رستورانت را انتخاب کنید."
                        (price.toIntOrNull() ?: 0) <= 0 -> error = "قیمت درست را وارد کنید."
                        else -> {
                            busy = true
                            onSave(
                                initial.copy(
                                    name = name.trim(), restaurantId = r.id,
                                    restaurantName = r.name, area = r.area,
                                    category = category, price = price.toInt(),
                                    description = description.trim(),
                                    emoji = emoji.trim().ifBlank { "🍽️" },
                                    available = available
                                )
                            ) { busy = false }
                        }
                    }
                },
                enabled = !busy,
                colors = ButtonDefaults.buttonColors(containerColor = Orange)
            ) { Text(if (busy) "در حال ذخیره…" else "ذخیره") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("لغو") } }
    )
}

// ------------------------------------------------------------------ settings

@Composable
private fun AdminSettings(
    session: FirebaseApi.AuthSession,
    counts: Triple<Int, Int, Int>,
    onLogout: () -> Unit,
    onSession: (FirebaseApi.AuthSession?) -> Unit,
    notify: (String) -> Unit,
    onSeed: ((Boolean) -> Unit) -> Unit
) {
    val scope = rememberCoroutineScope()
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var confirmSeed by remember { mutableStateOf(false) }

    LazyColumn(
        Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("خلاصه", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text("سفارش‌ها: ${counts.first} • رستورانت‌ها: ${counts.second} • غذاها: ${counts.third}")
                    Text("مناطق تحویل: شهرنو، وزیر اکبرخان، کارته سه (در هر رستورانت قابل تغییر است).",
                        color = Color.Gray, fontSize = 13.sp)
                    Text("پرداخت: نقدی هنگام تحویل.", color = Color.Gray, fontSize = 13.sp)
                    Text("Kabul Food نسخهٔ $APP_VERSION", color = Color.Gray, fontSize = 12.sp)
                }
            }
        }
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("دادهٔ نمونه", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(
                        "یک رستورانت نمونه با ۵ غذای نمونه می‌سازد تا اپ خالی نباشد. " +
                            "بعداً نام‌ها و قیمت‌ها را واقعی کنید یا حذف‌شان کنید.",
                        color = Color.Gray, fontSize = 13.sp
                    )
                    if (confirmSeed) {
                        Button(
                            onClick = {
                                busy = true
                                onSeed { ok -> busy = false; if (ok) confirmSeed = false }
                            },
                            enabled = !busy,
                            colors = ButtonDefaults.buttonColors(containerColor = Orange),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (busy) "در حال ثبت…" else "بلی، دادهٔ نمونه ثبت شود") }
                    } else {
                        OutlinedButton(onClick = { confirmSeed = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("ثبت دادهٔ نمونه")
                        }
                    }
                }
            }
        }
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("تغییر رمز ادمین", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    OutlinedTextField(newPassword, { newPassword = it },
                        label = { Text("رمز تازه") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(confirmPassword, { confirmPassword = it },
                        label = { Text("تکرار رمز تازه") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = {
                            when {
                                newPassword.length < 6 -> notify("رمز تازه حداقل ۶ حرف یا عدد باشد.")
                                newPassword != confirmPassword -> notify("رمز و تکرار آن یکسان نیست.")
                                else -> {
                                    busy = true
                                    scope.launch {
                                        try {
                                            val s = FirebaseApi.changePassword(session, newPassword)
                                            onSession(s)
                                            newPassword = ""; confirmPassword = ""
                                            notify("رمز ادمین تغییر کرد ✅")
                                        } catch (e: ApiException) {
                                            notify(e.dariMessage)
                                        } finally { busy = false }
                                    }
                                }
                            }
                        },
                        enabled = !busy,
                        colors = ButtonDefaults.buttonColors(containerColor = Orange),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (busy) "در حال تغییر…" else "تغییر رمز") }
                }
            }
        }
        item {
            Button(
                onClick = onLogout,
                colors = ButtonDefaults.buttonColors(containerColor = Red),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Logout, null); Spacer(Modifier.width(6.dp)); Text("خروج از پنل مدیریت")
            }
        }
    }
}
