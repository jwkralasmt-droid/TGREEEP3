package com.jokercapital.delivery

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.jokercapital.delivery.data.Order
import com.jokercapital.delivery.data.OrderItem
import com.jokercapital.delivery.data.Product
import com.jokercapital.delivery.data.Repo
import com.jokercapital.delivery.data.Status
import com.jokercapital.delivery.data.YemenPhone
import com.jokercapital.delivery.data.statusLabel
import com.jokercapital.delivery.ui.Badge
import com.jokercapital.delivery.ui.EmptyText
import com.jokercapital.delivery.ui.Header
import com.jokercapital.delivery.ui.JokerGreen
import com.jokercapital.delivery.ui.JokerRed
import com.jokercapital.delivery.ui.Loading
import com.jokercapital.delivery.ui.RequestNotificationPermission
import com.jokercapital.delivery.ui.collectNullable
import com.jokercapital.delivery.ui.dial
import com.jokercapital.delivery.ui.fmtTime
import com.jokercapital.delivery.ui.itemsSummary
import com.jokercapital.delivery.ui.money
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

@Composable
fun CustomerApp() {
    RequestNotificationPermission()

    var uid by remember { mutableStateOf(Repo.auth.currentUser?.uid) }
    var authError by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        if (uid == null) {
            try {
                uid = Repo.auth.signInAnonymously().await().user?.uid
            } catch (e: Exception) {
                authError = e.localizedMessage ?: "تعذر الاتصال"
            }
        }
        uid?.let { Repo.subscribe("customer_$it") }
    }

    val userId = uid
    if (userId == null) {
        if (authError != null) EmptyText("تعذر تسجيل الدخول:\n$authError") else Loading()
        return
    }

    val cart = remember { mutableStateMapOf<String, OrderItem>() }
    var tab by remember { mutableIntStateOf(0) }
    var trackingId by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = trackingId != null) { trackingId = null }

    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tab == 0 && trackingId == null,
                    onClick = { tab = 0; trackingId = null },
                    icon = { Text("🍔") }, label = { Text("القائمة") },
                )
                NavigationBarItem(
                    selected = tab == 1 && trackingId == null,
                    onClick = { tab = 1; trackingId = null },
                    icon = { Text("🛒") },
                    label = { Text("السلة (${cart.values.sumOf { it.qty }})") },
                )
                NavigationBarItem(
                    selected = tab == 2 || trackingId != null,
                    onClick = { tab = 2; trackingId = null },
                    icon = { Text("📦") }, label = { Text("طلباتي") },
                )
            }
        }
    ) { pad ->
        Column(Modifier.padding(pad)) {
            val id = trackingId
            when {
                id != null -> {
                    Header("تتبع الطلب")
                    TrackingScreen(id)
                }
                tab == 0 -> {
                    Header("جوكر العاصمة")
                    MenuScreen(cart)
                }
                tab == 1 -> {
                    Header("سلة الطلب")
                    CartScreen(cart) { newId -> trackingId = newId }
                }
                else -> {
                    Header("طلباتي")
                    OrdersScreen(userId) { trackingId = it }
                }
            }
        }
    }
}

@Composable
private fun MenuScreen(cart: SnapshotStateMap<String, OrderItem>) {
    val flow = remember { Repo.products() }
    val products by flow.collectNullable()
    val list = products
    if (list == null) { Loading(); return }
    if (list.isEmpty()) { EmptyText("لا توجد منتجات حالياً"); return }

    LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(list, key = { it.id }) { p -> ProductRow(p, cart) }
    }
}

@Composable
private fun ProductRow(p: Product, cart: SnapshotStateMap<String, OrderItem>) {
    Card(colors = CardDefaults.cardColors(containerColor = Color.White), elevation = CardDefaults.cardElevation(2.dp)) {
        Row(Modifier.padding(10.dp).fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            AsyncImage(
                model = p.imageUrl.ifBlank { null },
                contentDescription = p.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(76.dp).clip(RoundedCornerShape(12.dp)),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(p.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                if (p.category.isNotBlank()) Text(p.category, color = Color.Gray, fontSize = 12.sp)
                Text(money(p.price), color = JokerRed, fontWeight = FontWeight.Bold)
            }
            if (p.available) {
                Button(onClick = {
                    val cur = cart[p.id]?.qty ?: 0
                    cart[p.id] = OrderItem(p.id, p.name, p.price, cur + 1)
                }) { Text("أضف") }
            } else {
                Badge("غير متوفر", Color.Gray)
            }
        }
    }
}

@Composable
private fun CartScreen(cart: SnapshotStateMap<String, OrderItem>, onOrdered: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var address by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var sending by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    if (cart.isEmpty()) { EmptyText("السلة فارغة. أضف منتجات من القائمة."); return }

    LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(cart.values.toList(), key = { it.productId }) { it0 ->
            Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Row(Modifier.padding(10.dp).fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(it0.name, fontWeight = FontWeight.Bold)
                        Text(money(it0.price * it0.qty), color = JokerRed)
                    }
                    OutlinedButton(onClick = {
                        if (it0.qty <= 1) cart.remove(it0.productId) else cart[it0.productId] = it0.copy(qty = it0.qty - 1)
                    }) { Text("−") }
                    Text("${it0.qty}", Modifier.padding(horizontal = 10.dp), fontWeight = FontWeight.Bold)
                    OutlinedButton(onClick = { cart[it0.productId] = it0.copy(qty = it0.qty + 1) }) { Text("+") }
                }
            }
        }
        item {
            Text("الإجمالي: ${money(cart.values.sumOf { it.price * it.qty })}", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(name, { name = it }, label = { Text("الاسم") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                phone, { phone = it }, label = { Text("رقم الهاتف (مثال 771234567)") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(address, { address = it }, label = { Text("العنوان بالتفصيل") }, modifier = Modifier.fillMaxWidth())
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Spacer(Modifier.height(8.dp))
            Button(
                enabled = !sending,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    val normalized = YemenPhone.normalize(phone)
                    when {
                        name.isBlank() || address.isBlank() -> error = "أكمل الاسم والعنوان"
                        normalized == null -> error = "رقم هاتف يمني غير صحيح (يبدأ بـ 77 أو 78 أو 73 أو 71 أو 70)"
                        else -> {
                            error = null; sending = true
                            scope.launch {
                                try {
                                    val id = Repo.placeOrder(name.trim(), normalized, address.trim(), cart.values.toList())
                                    cart.clear()
                                    onOrdered(id)
                                } catch (e: Exception) {
                                    error = "تعذر إرسال الطلب: ${e.localizedMessage}"
                                } finally { sending = false }
                            }
                        }
                    }
                },
            ) { Text(if (sending) "جاري الإرسال..." else "إرسال الطلب") }
        }
    }
}

@Composable
private fun OrdersScreen(uid: String, onOpen: (String) -> Unit) {
    val flow = remember(uid) { Repo.customerOrders(uid) }
    val orders by flow.collectNullable()
    val list = orders
    if (list == null) { Loading(); return }
    if (list.isEmpty()) { EmptyText("لا توجد طلبات سابقة"); return }
    LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(list, key = { it.orderId }) { o ->
            Card(Modifier.fillMaxWidth().clickable { onOpen(o.orderId) }, colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(Modifier.padding(12.dp)) {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Text(fmtTime(o.createdAt), Modifier.weight(1f), color = Color.Gray)
                        Badge(statusLabel(o.status), if (o.status == Status.DELIVERED) JokerGreen else JokerRed)
                    }
                    Text(itemsSummary(o), Modifier.padding(top = 6.dp))
                    Text(money(o.totalPrice), color = JokerRed, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun TrackingScreen(orderId: String) {
    val flow = remember(orderId) { Repo.observeOrder(orderId) }
    val order by flow.collectNullable()
    val o = order
    if (o == null) { Loading(); return }
    val ctx = LocalContext.current

    LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { StatusSteps(o.status) }
        item {
            if (o.status == Status.PENDING) {
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF4E5))) {
                    Row(Modifier.padding(16.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
                        Spacer(Modifier.width(12.dp))
                        Text("جاري مراجعة طلبك وتعيين موصل...", fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                DriverCard(o, onCall = { phone -> ctx.dial(phone) })
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("تفاصيل الطلب", fontWeight = FontWeight.Bold)
                    o.items.forEach { Text("${it.name} × ${it.qty} — ${money(it.price * it.qty)}") }
                    Text("الإجمالي: ${money(o.totalPrice)}", color = JokerRed, fontWeight = FontWeight.Bold)
                    Text("العنوان: ${o.address}", color = Color.Gray)
                }
            }
        }
    }
}

@Composable
private fun DriverCard(o: Order, onCall: (String) -> Unit) {
    val name = o.assignedDriverName
    val phone = o.assignedDriverPhone
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFE8F5E9))) {
        Column(Modifier.padding(16.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(if (o.status == Status.DELIVERED) "تم تسليم طلبك ✅" else "موصل طلبك", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text(name ?: "—", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(phone ?: "—", color = Color.DarkGray)
            if (!phone.isNullOrBlank() && o.status != Status.DELIVERED) {
                Button(onClick = { onCall(phone) }, modifier = Modifier.fillMaxWidth()) { Text("اتصال بالموصل") }
            }
        }
    }
}

@Composable
private fun StatusSteps(status: String) {
    val steps = listOf(Status.PENDING, Status.ASSIGNED, Status.ON_THE_WAY, Status.DELIVERED)
    val current = steps.indexOf(status).coerceAtLeast(0)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        steps.forEachIndexed { i, s ->
            Text(
                statusLabel(s),
                fontSize = 12.sp,
                fontWeight = if (i == current) FontWeight.Bold else FontWeight.Normal,
                color = if (i <= current) JokerRed else Color.LightGray,
            )
        }
    }
}
