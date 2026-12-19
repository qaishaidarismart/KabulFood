package af.kabulfood.app

import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

internal val Orange = Color(0xFFE85D2A)
internal val DarkOrange = Color(0xFFB53F14)
internal val Ink = Color(0xFF252321)
internal val Cream = Color(0xFFFFF8F2)
internal val SoftOrange = Color(0xFFFFEEE4)
internal val Green = Color(0xFF1E7D46)
internal val Red = Color(0xFFC62828)

internal const val APP_VERSION = "2.2.0"
internal val AREAS = listOf("شهرنو", "وزیر اکبرخان", "کارته سه")

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                KabulFoodApp { msg -> Toast.makeText(this, msg, Toast.LENGTH_LONG).show() }
            }
        }
    }
}

private enum class Screen { HOME, CART, ORDERS, ADMIN }

// ------------------------------------------------------------- local storage

private fun loadCart(ctx: Context): MutableMap<String, Int> {
    val raw = ctx.getSharedPreferences("kabulfood", Context.MODE_PRIVATE)
        .getString("cart", null) ?: return mutableMapOf()
    return try {
        val obj = JSONObject(raw)
        val map = mutableMapOf<String, Int>()
        obj.keys().forEach { k -> map[k] = obj.optInt(k) }
        map
    } catch (e: Exception) { mutableMapOf() }
}

private fun saveCart(ctx: Context, cart: Map<String, Int>) {
    val obj = JSONObject()
    cart.forEach { (k, v) -> if (v > 0) obj.put(k, v) }
    ctx.getSharedPreferences("kabulfood", Context.MODE_PRIVATE)
        .edit().putString("cart", obj.toString()).apply()
}

internal fun loadMyOrderCodes(ctx: Context): List<String> {
    val raw = ctx.getSharedPreferences("kabulfood", Context.MODE_PRIVATE)
        .getString("my_orders", null) ?: return emptyList()
    return try {
        val arr = JSONArray(raw)
        (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }
    } catch (e: Exception) { emptyList() }
}

internal fun saveMyOrderCodes(ctx: Context, codes: List<String>) {
    ctx.getSharedPreferences("kabulfood", Context.MODE_PRIVATE)
        .edit().putString("my_orders", JSONArray(codes).toString()).apply()
}

internal fun validAfghanPhone(raw: String): Boolean {
    val p = raw.replace(" ", "").replace("-", "")
    return Regex("^07\\d{8}$").matches(p) ||
        Regex("^\\+937\\d{8}$").matches(p) ||
        Regex("^00937\\d{8}$").matches(p)
}

// ------------------------------------------------------------------- app root

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KabulFoodApp(notify: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var screen by remember { mutableStateOf(Screen.HOME) }
    var restaurants by remember { mutableStateOf<List<Restaurant>>(emptyList()) }
    var dishes by remember { mutableStateOf<List<Dish>>(emptyList()) }
    var menuLoading by remember { mutableStateOf(true) }
    var menuError by remember { mutableStateOf<String?>(null) }

    val cart = remember { mutableStateMapOf<String, Int>().apply { putAll(loadCart(ctx)) } }
    var search by remember { mutableStateOf("") }
    var selectedArea by remember { mutableStateOf("همه مناطق") }
    var selectedCategory by remember { mutableStateOf("همه") }
    var detailDish by remember { mutableStateOf<Dish?>(null) }
    var confirmation by remember { mutableStateOf<FoodOrder?>(null) }
    var myCodes by remember { mutableStateOf(loadMyOrderCodes(ctx)) }

    fun refreshMenu() {
        scope.launch {
            menuLoading = true
            try {
                restaurants = FirebaseApi.fetchRestaurants()
                dishes = FirebaseApi.fetchDishes()
                menuError = null
            } catch (e: ApiException) {
                menuError = e.dariMessage
            } catch (e: Exception) {
                menuError = "خطای نامشخص در گرفتن منو از سرور. دوباره تلاش کنید."
            } finally {
                menuLoading = false
            }
        }
    }
    LaunchedEffect(Unit) { refreshMenu() }

    fun persistCart() = saveCart(ctx, cart)
    fun setQty(dishId: String, qty: Int) {
        if (qty <= 0) cart.remove(dishId) else cart[dishId] = qty
        persistCart()
    }

    val cartDishes = dishes.filter { (cart[it.id] ?: 0) > 0 }
    val cartCount = cart.values.sum()
    val subtotal = cartDishes.sumOf { it.price * (cart[it.id] ?: 0) }
    // Real delivery fee: sum of fees of the distinct restaurants in the cart.
    val deliveryFee = cartDishes.map { it.restaurantId }.distinct().sumOf { rid ->
        restaurants.firstOrNull { it.id == rid }?.deliveryFee ?: 50
    }

    MaterialTheme(colorScheme = lightColorScheme(primary = Orange, background = Cream, surface = Color.White)) {
        Scaffold(
            containerColor = Cream,
            topBar = {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(
                                painter = painterResource(R.drawable.kabul_food_logo),
                                contentDescription = "لوگوی Kabul Food",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(46.dp).clip(RoundedCornerShape(12.dp))
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text("Kabul Food — کابل فود", fontWeight = FontWeight.ExtraBold, color = Ink, fontSize = 20.sp)
                                Text("غذای دلخواه، درب منزل شما • نسخهٔ $APP_VERSION", fontSize = 12.sp, color = Color.Gray)
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = { refreshMenu() }) {
                            Icon(Icons.Default.Refresh, "تازه کردن منو", tint = Ink)
                        }
                        BadgedBox(badge = { if (cartCount > 0) Badge { Text(cartCount.toString()) } }) {
                            IconButton(onClick = { screen = Screen.CART }) {
                                Icon(Icons.Default.ShoppingCart, "سبد خرید", tint = Orange)
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Cream)
                )
            },
            bottomBar = {
                NavigationBar(containerColor = Color.White) {
                    NavigationBarItem(selected = screen == Screen.HOME, onClick = { screen = Screen.HOME },
                        icon = { Icon(Icons.Default.Home, null) }, label = { Text("خانه") })
                    NavigationBarItem(selected = screen == Screen.CART, onClick = { screen = Screen.CART },
                        icon = {
                            BadgedBox(badge = { if (cartCount > 0) Badge { Text(cartCount.toString()) } }) {
                                Icon(Icons.Default.ShoppingBag, null)
                            }
                        }, label = { Text("سبد خرید") })
                    NavigationBarItem(selected = screen == Screen.ORDERS, onClick = { screen = Screen.ORDERS },
                        icon = { Icon(Icons.Default.ReceiptLong, null) }, label = { Text("سفارش‌ها") })
                    NavigationBarItem(selected = screen == Screen.ADMIN, onClick = { screen = Screen.ADMIN },
                        icon = { Icon(Icons.Default.AdminPanelSettings, null) }, label = { Text("مدیریت") })
                }
            }
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                when (screen) {
                    Screen.HOME -> HomeScreen(
                        restaurants = restaurants, dishes = dishes,
                        loading = menuLoading, error = menuError,
                        onRetry = { refreshMenu() },
                        search = search, onSearch = { search = it },
                        selectedArea = selectedArea, onArea = { selectedArea = it },
                        selectedCategory = selectedCategory, onCategory = { selectedCategory = it },
                        cart = cart,
                        onDishClick = { detailDish = it },
                        onAdd = { dish ->
                            setQty(dish.id, (cart[dish.id] ?: 0) + 1)
                            notify("${dish.name} به سبد خرید اضافه شد.")
                        },
                        onSetQty = { id, qty -> setQty(id, qty) }
                    )
                    Screen.CART -> CartScreen(
                        cartDishes = cartDishes, cart = cart,
                        subtotal = subtotal, deliveryFee = deliveryFee,
                        onSetQty = { id, qty -> setQty(id, qty) },
                        onClear = { cart.clear(); persistCart() },
                        onGoHome = { screen = Screen.HOME },
                        notify = notify,
                        onOrderPlaced = { order ->
                            myCodes = listOf(order.code) + myCodes.filter { it != order.code }
                            saveMyOrderCodes(ctx, myCodes)
                            cart.clear(); persistCart()
                            confirmation = order
                        }
                    )
                    Screen.ORDERS -> MyOrdersScreen(
                        codes = myCodes,
                        onCodesChange = { codes ->
                            myCodes = codes; saveMyOrderCodes(ctx, codes)
                        },
                        onGoHome = { screen = Screen.HOME },
                        notify = notify
                    )
                    Screen.ADMIN -> AdminScreen(
                        notify = notify,
                        onMenuChanged = { refreshMenu() }
                    )
                }
            }
        }

        detailDish?.let { dish ->
            DishDetailDialog(
                dish = dish,
                restaurantOpen = restaurants.firstOrNull { it.id == dish.restaurantId }?.open ?: true,
                initialQty = cart[dish.id] ?: 1,
                onDismiss = { detailDish = null },
                onAdd = { qty ->
                    setQty(dish.id, qty)
                    detailDish = null
                    notify("${dish.name} به سبد خرید اضافه شد.")
                }
            )
        }

        confirmation?.let { order ->
            AlertDialog(
                onDismissRequest = { confirmation = null; screen = Screen.ORDERS },
                icon = { Icon(Icons.Default.CheckCircle, null, tint = Green, modifier = Modifier.size(44.dp)) },
                title = { Text("سفارش شما ثبت شد ✅", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("کد سفارش: ${order.code}", fontWeight = FontWeight.ExtraBold, color = DarkOrange, fontSize = 17.sp)
                        Text("مجموع قابل پرداخت نقدی هنگام تحویل: ${order.total} افغانی")
                        Text(
                            "سفارش به سرور Kabul Food فرستاده شد. با همین کد، در صفحهٔ «سفارش‌ها» " +
                                "حالت سفارش‌تان را می‌بینید. کد را نگه دارید.",
                            color = Color.Gray, fontSize = 12.sp
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { confirmation = null; screen = Screen.ORDERS },
                        colors = ButtonDefaults.buttonColors(containerColor = Orange)
                    ) { Text("دیدن سفارش‌ها") }
                }
            )
        }
    }
}

// ------------------------------------------------------------ shared pieces

@Composable
internal fun LoadingRow(text: String) {
    Row(
        Modifier.fillMaxWidth().padding(16.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircularProgressIndicator(color = Orange, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, color = Ink)
    }
}

@Composable
internal fun ErrorCard(message: String, onRetry: (() -> Unit)? = null) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFEBEE)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("⚠️ $message", color = Red, fontSize = 14.sp)
            if (onRetry != null) {
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(containerColor = Orange)
                ) { Text("دوباره تلاش کن") }
            }
        }
    }
}

@Composable
internal fun QtyControls(qty: Int, onSetQty: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onSetQty(qty - 1) }) {
            Icon(Icons.Default.RemoveCircle, "کم کردن", tint = Orange)
        }
        Text(qty.toString(), fontWeight = FontWeight.Bold, color = Ink, fontSize = 16.sp)
        IconButton(onClick = { onSetQty(qty + 1) }) {
            Icon(Icons.Default.AddCircle, "زیاد کردن", tint = Orange)
        }
    }
}

// --------------------------------------------------------------------- home

@Composable
private fun HomeScreen(
    restaurants: List<Restaurant>, dishes: List<Dish>,
    loading: Boolean, error: String?, onRetry: () -> Unit,
    search: String, onSearch: (String) -> Unit,
    selectedArea: String, onArea: (String) -> Unit,
    selectedCategory: String, onCategory: (String) -> Unit,
    cart: Map<String, Int>,
    onDishClick: (Dish) -> Unit, onAdd: (Dish) -> Unit, onSetQty: (String, Int) -> Unit
) {
    val areas = (AREAS + restaurants.map { it.area } + dishes.map { it.area })
        .filter { it.isNotBlank() }.distinct()
    val categories = listOf("همه") + dishes.map { it.category }.filter { it.isNotBlank() }.distinct()
    val visible = dishes.filter { dish ->
        dish.available &&
            (selectedArea == "همه مناطق" || dish.area == selectedArea) &&
            (selectedCategory == "همه" || dish.category == selectedCategory) &&
            (search.isBlank() || dish.name.contains(search.trim()) ||
                dish.restaurantName.contains(search.trim()) ||
                dish.description.contains(search.trim()))
    }

    LazyColumn(
        Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Black),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Image(
                        painter = painterResource(R.drawable.kabul_food_logo),
                        contentDescription = "لوگوی Kabul Food — غذای دلخواه، درب منزل شما",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().aspectRatio(1.35f)
                    )
                    Column(Modifier.padding(16.dp)) {
                        Text("طعم خوش کابل، نزدیک شماست! 🍽️", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text("از رستورانت‌های منطقهٔ خود غذا انتخاب کنید.", color = Color(0xFFFFDCCB), fontSize = 13.sp)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "🚴 پرداخت نقدی هنگام تحویل • شهرنو، وزیر اکبرخان، کارته سه",
                            color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp
                        )
                    }
                }
            }
        }
        item {
            OutlinedTextField(
                value = search, onValueChange = onSearch, singleLine = true,
                label = { Text("جستجوی غذا یا رستورانت…") },
                leadingIcon = { Icon(Icons.Default.Search, null, tint = Orange) },
                trailingIcon = {
                    if (search.isNotEmpty()) IconButton(onClick = { onSearch("") }) {
                        Icon(Icons.Default.Clear, "پاک کردن جستجو")
                    }
                },
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)
            )
        }
        item { Text("منطقهٔ تحویل", fontWeight = FontWeight.Bold, color = Ink, fontSize = 16.sp) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                (listOf("همه مناطق") + areas).forEach { area ->
                    FilterChip(
                        selected = selectedArea == area, onClick = { onArea(area) },
                        label = { Text(area, fontSize = 12.sp) }
                    )
                }
            }
        }
        if (categories.size > 1) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    categories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat, onClick = { onCategory(cat) },
                            label = { Text(cat, fontSize = 12.sp) }
                        )
                    }
                }
            }
        }
        item { Text("رستورانت‌ها (${restaurants.size})", fontWeight = FontWeight.Bold, color = Ink, fontSize = 19.sp) }
        items(restaurants.filter {
            (selectedArea == "همه مناطق" || it.area.contains(selectedArea)) &&
            (search.isBlank() || it.name.contains(search, true) || it.area.contains(search, true))
        }, key = { "rest-" + it.id }) { rest ->
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                modifier = Modifier.fillMaxWidth().clickable { onSearch(rest.name) }
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(56.dp).background(SoftOrange, RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center
                    ) { Text("🍽️", fontSize = 28.sp) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(rest.name, fontWeight = FontWeight.Bold, color = Ink, fontSize = 15.sp)
                        Text(rest.area, color = Orange, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        if (rest.description.isNotBlank())
                            Text(rest.description, color = Color.Gray, fontSize = 11.sp)
                        Text(
                            if (rest.open) "باز است" else "به‌زودی فعال می‌شود",
                            color = if (rest.open) Color(0xFF1B8A4B) else Red,
                            fontSize = 11.sp, fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
        item { Text("غذاهای پیشنهادی", fontWeight = FontWeight.Bold, color = Ink, fontSize = 19.sp) }

        when {
            loading -> item { LoadingRow("منو از سرور گرفته می‌شود…") }
            error != null -> item { ErrorCard(error, onRetry) }
            dishes.isEmpty() -> item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("🍽️", fontSize = 36.sp)
                        Text("هنوز غذایی ثبت نشده است.", fontWeight = FontWeight.Bold, color = Ink)
                        Text(
                            "مدیر باید از پنل مدیریت، رستورانت و غذا اضافه کند.",
                            color = Color.Gray, fontSize = 12.sp, textAlign = TextAlign.Center
                        )
                    }
                }
            }
            visible.isEmpty() -> item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("🔍", fontSize = 36.sp)
                        Text("غذایی با این جستجو پیدا نشد.", fontWeight = FontWeight.Bold, color = Ink)
                        Text("نام دیگری امتحان کنید یا فیلتر منطقه را عوض کنید.", color = Color.Gray, fontSize = 12.sp)
                    }
                }
            }
            else -> items(visible, key = { it.id }) { dish ->
                val qty = cart[dish.id] ?: 0
                val restOpen = restaurants.firstOrNull { it.id == dish.restaurantId }?.open ?: true
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    modifier = Modifier.fillMaxWidth().clickable { onDishClick(dish) }
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(64.dp).background(SoftOrange, RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center
                        ) { Text(dish.emoji, fontSize = 34.sp) }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(dish.name, fontWeight = FontWeight.Bold, color = Ink, fontSize = 16.sp)
                            Text("${dish.restaurantName} • ${dish.area}", color = Color.Gray, fontSize = 12.sp)
                            if (dish.description.isNotBlank())
                                Text(dish.description, color = Color.Gray, fontSize = 11.sp)
                            Text("${dish.price} افغانی", color = Orange, fontWeight = FontWeight.Bold)
                            if (!restOpen)
                                Text("رستورانت فعلاً بسته است", color = Red, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        if (qty == 0) {
                            IconButton(onClick = { if (restOpen) onAdd(dish) }, enabled = restOpen) {
                                Icon(
                                    Icons.Default.AddCircle, "افزودن",
                                    tint = if (restOpen) Orange else Color.LightGray,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        } else {
                            QtyControls(qty) { onSetQty(dish.id, it) }
                        }
                    }
                }
            }
        }
        item {
            Text(
                "Kabul Food نسخهٔ $APP_VERSION • سفارش‌ها به سرور فرستاده می‌شوند و پرداخت نقدی هنگام تحویل است.",
                color = Color.Gray, fontSize = 11.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun DishDetailDialog(
    dish: Dish, restaurantOpen: Boolean, initialQty: Int,
    onDismiss: () -> Unit, onAdd: (Int) -> Unit
) {
    var qty by remember { mutableStateOf(initialQty.coerceAtLeast(1)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${dish.emoji} ${dish.name}", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${dish.restaurantName} • ${dish.area} • ${dish.category}", color = Color.Gray, fontSize = 13.sp)
                if (dish.description.isNotBlank()) Text(dish.description)
                Text("قیمت: ${dish.price} افغانی", color = Orange, fontWeight = FontWeight.Bold)
                if (!restaurantOpen) Text("رستورانت فعلاً بسته است.", color = Red, fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("تعداد:", fontWeight = FontWeight.Bold)
                    QtyControls(qty) { qty = it.coerceIn(1, 50) }
                }
                Text("مجموع: ${dish.price * qty} افغانی", fontWeight = FontWeight.ExtraBold, color = Ink)
            }
        },
        confirmButton = {
            Button(
                onClick = { onAdd(qty) }, enabled = restaurantOpen,
                colors = ButtonDefaults.buttonColors(containerColor = Orange)
            ) { Text("افزودن به سبد") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("بستن") } }
    )
}

// --------------------------------------------------------------------- cart

@Composable
private fun CartScreen(
    cartDishes: List<Dish>, cart: Map<String, Int>,
    subtotal: Int, deliveryFee: Int,
    onSetQty: (String, Int) -> Unit, onClear: () -> Unit, onGoHome: () -> Unit,
    notify: (String) -> Unit, onOrderPlaced: (FoodOrder) -> Unit
) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var area by remember { mutableStateOf(AREAS.first()) }
    var address by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var phoneError by remember { mutableStateOf<String?>(null) }
    var formError by remember { mutableStateOf<String?>(null) }
    var placing by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }

    LazyColumn(
        Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Text("سبد خرید شما", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Ink) }
        if (cartDishes.isEmpty()) {
            item {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Text("🛒", fontSize = 40.sp)
                    Text("سبد خرید خالی است.", color = Color.Gray)
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = onGoHome, colors = ButtonDefaults.buttonColors(containerColor = Orange)) {
                        Text("دیدن غذاها")
                    }
                }
            }
        } else {
            items(cartDishes, key = { it.id }) { dish ->
                val qty = cart[dish.id] ?: 0
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(dish.emoji, fontSize = 28.sp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(dish.name, fontWeight = FontWeight.Bold, color = Ink)
                            Text("${dish.restaurantName} • ${dish.price} افغانی", color = Color.Gray, fontSize = 12.sp)
                            Text("${dish.price * qty} افغانی", color = Orange, fontWeight = FontWeight.Bold)
                        }
                        QtyControls(qty) { onSetQty(dish.id, it) }
                    }
                }
            }
            item {
                TextButton(onClick = { confirmClear = true }) {
                    Text("پاک کردن سبد خرید", color = Red)
                }
            }
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("مجموع غذا"); Text("$subtotal افغانی")
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("هزینهٔ تحویل"); Text("$deliveryFee افغانی")
                        }
                        Divider()
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("مجموع قابل پرداخت", fontWeight = FontWeight.ExtraBold)
                            Text("${subtotal + deliveryFee} افغانی", fontWeight = FontWeight.ExtraBold, color = DarkOrange)
                        }
                        Text("پرداخت نقدی هنگام تحویل", color = Green, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
            item { Text("مشخصات تحویل", fontWeight = FontWeight.Bold, color = Ink, fontSize = 17.sp) }
            item {
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, singleLine = true,
                    label = { Text("نام مشتری *") }, modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it; phoneError = null },
                    singleLine = true, isError = phoneError != null,
                    label = { Text("شماره تماس (07…) *") },
                    supportingText = phoneError?.let { { Text(it, color = Red) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AREAS.forEach { a ->
                        FilterChip(selected = area == a, onClick = { area = a }, label = { Text(a, fontSize = 12.sp) })
                    }
                }
            }
            item {
                OutlinedTextField(
                    value = address, onValueChange = { address = it },
                    label = { Text("آدرس دقیق در کابل *") }, modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                OutlinedTextField(
                    value = notes, onValueChange = { notes = it },
                    label = { Text("یادداشت (اختیاری)") }, modifier = Modifier.fillMaxWidth()
                )
            }
            formError?.let { err -> item { ErrorCard(err) } }
            item {
                Button(
                    onClick = {
                        when {
                            name.isBlank() -> formError = "نام مشتری را وارد کنید."
                            !validAfghanPhone(phone) -> {
                                phoneError = "شمارهٔ تماس درست نیست؛ مثال: 0700123456"
                                formError = null
                            }
                            address.isBlank() -> formError = "آدرس دقیق را وارد کنید."
                            else -> {
                                formError = null
                                placing = true
                                val items = cartDishes.map {
                                    OrderItem(it.id, it.name, it.price, cart[it.id] ?: 0)
                                }
                                val order = FoodOrder(
                                    code = FirebaseApi.newOrderCode(),
                                    customerName = name.trim(), phone = phone.trim(),
                                    area = area, address = address.trim(), notes = notes.trim(),
                                    items = items,
                                    itemsText = items.joinToString("\n") {
                                        "${it.name} × ${it.qty} = ${it.price * it.qty} افغانی"
                                    },
                                    subtotal = subtotal, deliveryFee = deliveryFee,
                                    total = subtotal + deliveryFee,
                                    status = "new", createdAt = FirebaseApi.nowIso()
                                )
                                scope.launch {
                                    try {
                                        FirebaseApi.placeOrder(order)
                                        onOrderPlaced(order)
                                    } catch (e: ApiException) {
                                        formError = "سفارش ثبت نشد: ${e.dariMessage}"
                                    } catch (e: Exception) {
                                        formError = "سفارش ثبت نشد؛ انترنت را بررسی کنید و دوباره تلاش کنید."
                                    } finally {
                                        placing = false
                                    }
                                }
                            }
                        }
                    },
                    enabled = !placing,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Orange)
                ) {
                    if (placing) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("در حال فرستادن سفارش به سرور…")
                    } else Text("ثبت سفارش", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("سبد خرید پاک شود؟") },
            text = { Text("همهٔ غذاهای انتخاب‌شده از سبد حذف می‌شوند.") },
            confirmButton = {
                Button(
                    onClick = { onClear(); confirmClear = false },
                    colors = ButtonDefaults.buttonColors(containerColor = Red)
                ) { Text("بلی، پاک کو") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("نخیر") } }
        )
    }
}

// ---------------------------------------------------------------- my orders

@Composable
private fun MyOrdersScreen(
    codes: List<String>, onCodesChange: (List<String>) -> Unit,
    onGoHome: () -> Unit, notify: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var orders by remember { mutableStateOf<Map<String, FoodOrder>>(emptyMap()) }
    var errors by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var loading by remember { mutableStateOf(false) }
    var manualCode by remember { mutableStateOf("") }

    fun refresh() {
        if (codes.isEmpty()) return
        scope.launch {
            loading = true
            val newOrders = mutableMapOf<String, FoodOrder>()
            val newErrors = mutableMapOf<String, String>()
            for (code in codes) {
                try {
                    newOrders[code] = FirebaseApi.fetchOrderByCode(code)
                } catch (e: ApiException) {
                    newErrors[code] = e.dariMessage
                } catch (e: Exception) {
                    newErrors[code] = "حالت سفارش گرفته نشد؛ انترنت را بررسی کنید."
                }
            }
            orders = newOrders; errors = newErrors; loading = false
        }
    }
    LaunchedEffect(codes) { refresh() }

    LazyColumn(
        Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("سفارش‌های من", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Ink)
                IconButton(onClick = { refresh() }) { Icon(Icons.Default.Refresh, "تازه کردن", tint = Orange) }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = manualCode, onValueChange = { manualCode = it },
                    singleLine = true, label = { Text("کد سفارش (KF-…)") },
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        val code = manualCode.trim().uppercase()
                        if (code.isBlank()) notify("کد سفارش را وارد کنید.")
                        else {
                            if (code !in codes) onCodesChange(listOf(code) + codes)
                            manualCode = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Orange)
                ) { Text("پیگیری") }
            }
        }
        if (loading) item { LoadingRow("حالت سفارش‌ها از سرور گرفته می‌شود…") }
        if (codes.isEmpty()) {
            item {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Text("🧾", fontSize = 40.sp)
                    Text("هنوز سفارشی ندارید.", color = Color.Gray)
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = onGoHome, colors = ButtonDefaults.buttonColors(containerColor = Orange)) {
                        Text("سفارش غذا")
                    }
                }
            }
        }
        items(codes, key = { it }) { code ->
            val order = orders[code]
            val err = errors[code]
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(code, fontWeight = FontWeight.ExtraBold, color = DarkOrange)
                        if (order != null) {
                            Text(
                                OrderStatus.dari(order.status),
                                color = when (order.status) {
                                    "delivered" -> Green
                                    "cancelled" -> Red
                                    else -> Orange
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    when {
                        order != null -> {
                            Text(order.itemsText, fontSize = 13.sp)
                            Text(
                                "مجموع: ${order.total} افغانی (نقدی هنگام تحویل) • ${order.area}",
                                fontSize = 13.sp, color = Color.Gray
                            )
                        }
                        err != null -> Text(err, color = Red, fontSize = 13.sp)
                        else -> Text("در حال گرفتن حالت…", color = Color.Gray, fontSize = 13.sp)
                    }
                    TextButton(onClick = { onCodesChange(codes.filter { it != code }) }) {
                        Text("حذف از این موبایل", color = Red, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}
