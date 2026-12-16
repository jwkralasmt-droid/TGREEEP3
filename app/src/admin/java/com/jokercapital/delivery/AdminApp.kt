package com.jokercapital.delivery

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.jokercapital.delivery.data.Driver
import com.jokercapital.delivery.data.Order
import com.jokercapital.delivery.data.Product
import com.jokercapital.delivery.data.Repo
import com.jokercapital.delivery.data.Status
import com.jokercapital.delivery.data.statusLabel
import com.jokercapital.delivery.ui.Badge
import com.jokercapital.delivery.ui.EmptyText
import com.jokercapital.delivery.ui.JokerGreen
import com.jokercapital.delivery.ui.JokerRed
import com.jokercapital.delivery.ui.Loading
import com.jokercapital.delivery.ui.RequestNotificationPermission
import com.jokercapital.delivery.ui.collectNullable
import com.jokercapital.delivery.ui.dial
import com.jokercapital.delivery.ui.fmtTime
import com.jokercapital.delivery.ui.money
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

@Composable
fun AdminApp() {
    var user by remember { mutableStateOf<FirebaseUser?>(Repo.auth.currentUser) }
    DisposableEffect(Unit) {
        val l = FirebaseAuth.AuthStateListener { user = it.currentUser }
        Repo.auth.addAuthStateListener(l)
        onDispose { Repo.auth.removeAuthStateListener(l) }
    }

    val u = user
    if (u == null) { LoginScreen(); return }

    val isAdmin by produceState<Boolean?>(initialValue = null, u.uid) { value = Repo.isAdmin(u.uid) }
    when (isAdmin) {
        null -> Loading()
        false -> Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
            Text("هذا الحساب ليس لديه صلاحية الإدارة.", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text("أضف وثيقة باسم ${u.uid} في مجموعة admins من لوحة Firebase.", color = Color.Gray, modifier = Modifier.padding(vertical = 8.dp))
            OutlinedButton(onClick = { Repo.auth.signOut() }) { Text("تسجيل الخروج") }
        }
        true -> AdminHome()
    }
}

@Composable
private fun LoginScreen() {
    var email by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
        Text("تطبيق الإدارة", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = JokerRed)
        Spacer(Modifier.padding(8.dp))
        OutlinedTextField(email, { email = it }, label = { Text("البريد الإلكتروني") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth())
        OutlinedTextField(pass, { pass = it }, label = { Text("كلمة المرور") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(
            enabled = !busy && email.isNotBlank() && pass.isNotBlank(),
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            onClick = {
                busy = true; error = null
                scope.launch {
                    try { Repo.auth.signInWithEmailAndPassword(email.trim(), pass).await() }
                    catch (e: Exception) { error = "فشل الدخول: ${e.localizedMessage}" }
                    finally { busy = false }
                }
            },
        ) { Text(if (busy) "..." else "دخول") }
    }
}

@Composable
private fun AdminHome() {
    RequestNotificationPermission()
    LaunchedEffect(Unit) { Repo.subscribe("admin_orders") }
    var tab by remember { mutableIntStateOf(0) }
    val titles = listOf("الطلبات الجديدة", "كل الطلبات", "الموصلون", "المتجر")

    Scaffold(
        bottomBar = {
            NavigationBar {
                listOf("📥", "📋", "🛵", "🏪").forEachIndexed { i, ic ->
                    NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = { Text(ic) }, label = { Text(titles[i], fontSize = 11.sp) })
                }
            }
        }
    ) { pad ->
        Column(Modifier.padding(pad)) {
            Row(
                Modifier.fillMaxWidth().background(JokerRed).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(titles[tab], Modifier.weight(1f), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                TextButton(onClick = {
                    Repo.unsubscribe("admin_orders")
                    Repo.auth.signOut()
                }) { Text("خروج", color = Color.White) }
            }
            when (tab) {
                0 -> OrdersTab(pendingOnly = true)
                1 -> OrdersTab(pendingOnly = false)
                2 -> DriversTab()
                else -> StoreTab()
            }
        }
    }
}

// ---------------------------------------------------------------- Orders

@Composable
private fun OrdersTab(pendingOnly: Boolean) {
    val flow = remember(pendingOnly) { if (pendingOnly) Repo.pendingOrders() else Repo.allOrders() }
    val orders by flow.collectNullable()
    var assigning by remember { mutableStateOf<Order?>(null) }
    val list = orders
    if (list == null) { Loading(); return }
    if (list.isEmpty()) { EmptyText(if (pendingOnly) "لا توجد طلبات جديدة" else "لا توجد طلبات"); return }

    LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(list, key = { it.orderId }) { o ->
            OrderCard(o, canAssign = o.status == Status.PENDING || o.status == Status.ASSIGNED) { assigning = o }
        }
    }
    assigning?.let { AssignDialog(it) { assigning = null } }
}

@Composable
private fun OrderCard(o: Order, canAssign: Boolean, onAssign: () -> Unit) {
    val ctx = LocalContext.current
    Card(colors = CardDefaults.cardColors(containerColor = Color.White), elevation = CardDefaults.cardElevation(2.dp)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(fmtTime(o.createdAt), Modifier.weight(1f), color = Color.Gray)
                Badge(statusLabel(o.status), if (o.status == Status.DELIVERED) JokerGreen else JokerRed)
            }
            Text(o.customerName, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text(o.customerPhone, color = Color.DarkGray, modifier = Modifier.clickable { ctx.dial(o.customerPhone) })
            Text("العنوان: ${o.address}")
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            o.items.forEach { Text("${it.name} × ${it.qty}") }
            Text("الإجمالي: ${money(o.totalPrice)}", color = JokerRed, fontWeight = FontWeight.Bold)
            if (!o.assignedDriverName.isNullOrBlank()) {
                Text("الموصل: ${o.assignedDriverName} (${o.assignedDriverPhone ?: ""})", color = JokerGreen, fontWeight = FontWeight.Bold)
            }
            if (canAssign) {
                Button(onClick = onAssign, modifier = Modifier.fillMaxWidth()) {
                    Text(if (o.status == Status.PENDING) "اختيار موصل وتحويل الطلب" else "تغيير الموصل")
                }
            }
        }
    }
}

@Composable
private fun AssignDialog(order: Order, onDismiss: () -> Unit) {
    val flow = remember { Repo.approvedDrivers() }
    val drivers by flow.collectNullable()
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("اختر الموصل") },
        text = {
            val list = drivers
            when {
                list == null -> Loading()
                list.isEmpty() -> Text("لا يوجد موصلون معتمدون. اعتمد موصلاً من تبويب الموصلون أولاً.")
                else -> Column {
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    LazyColumn(Modifier.heightIn(max = 320.dp)) {
                        items(list, key = { it.driverId }) { d ->
                            Column(
                                Modifier.fillMaxWidth().clickable(enabled = !busy) {
                                    busy = true; error = null
                                    scope.launch {
                                        try { Repo.assignOrder(order.orderId, d); onDismiss() }
                                        catch (e: Exception) { error = "تعذر التحويل: ${e.localizedMessage}"; busy = false }
                                    }
                                }.padding(vertical = 10.dp)
                            ) {
                                Text(d.name, fontWeight = FontWeight.Bold)
                                Text(d.phone, color = Color.Gray)
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("إلغاء") } },
    )
}

// ---------------------------------------------------------------- Drivers

@Composable
private fun DriversTab() {
    val flow = remember { Repo.allDrivers() }
    val drivers by flow.collectNullable()
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val list = drivers
    if (list == null) { Loading(); return }
    if (list.isEmpty()) { EmptyText("لم يسجل أي موصل بعد"); return }

    LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(list, key = { it.driverId }) { d -> DriverRow(d, onCall = { ctx.dial(d.phone) }) { approve ->
            scope.launch { try { Repo.setDriverApproved(d.driverId, approve) } catch (e: Exception) { } }
        } }
    }
}

@Composable
private fun DriverRow(d: Driver, onCall: () -> Unit, onSetApproved: (Boolean) -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(d.name, Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 17.sp)
                if (d.isApproved) Badge("معتمد", JokerGreen) else Badge("بانتظار الاعتماد")
            }
            Text(d.phone, color = Color.DarkGray, modifier = Modifier.clickable { onCall() })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!d.isApproved) Button(onClick = { onSetApproved(true) }) { Text("قبول وتفعيل") }
                else OutlinedButton(onClick = { onSetApproved(false) }) { Text("إيقاف") }
            }
        }
    }
}

// ---------------------------------------------------------------- Store

@Composable
private fun StoreTab() {
    val flow = remember { Repo.products() }
    val products by flow.collectNullable()
    var editing by remember { mutableStateOf<Product?>(null) }
    val list = products
    if (list == null) { Loading(); return }

    LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Button(onClick = { editing = Product() }, modifier = Modifier.fillMaxWidth()) { Text("إضافة منتج جديد") } }
        items(list, key = { it.id }) { p ->
            Card(Modifier.fillMaxWidth().clickable { editing = p }, colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(p.name, fontWeight = FontWeight.Bold)
                        Text(money(p.price), color = JokerRed)
                    }
                    if (!p.available) Badge("غير متوفر", Color.Gray)
                    Spacer(Modifier.width(8.dp))
                    Text("تعديل", color = Color.Gray)
                }
            }
        }
    }
    editing?.let { ProductDialog(it) { editing = null } }
}

@Composable
private fun ProductDialog(initial: Product, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(initial.name) }
    var price by remember { mutableStateOf(if (initial.price == 0.0) "" else initial.price.toLong().toString()) }
    var image by remember { mutableStateOf(initial.imageUrl) }
    var category by remember { mutableStateOf(initial.category) }
    var available by remember { mutableStateOf(initial.available) }
    var confirmDelete by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id.isBlank()) "منتج جديد" else "تعديل المنتج") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("الاسم") }, singleLine = true)
                OutlinedTextField(price, { price = it }, label = { Text("السعر (ريال)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(category, { category = it }, label = { Text("التصنيف") }, singleLine = true)
                OutlinedTextField(image, { image = it }, label = { Text("رابط الصورة") }, singleLine = true)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("متوفر", Modifier.weight(1f))
                    Switch(available, { available = it })
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(onClick = {
                val p = price.toDoubleOrNull()
                if (name.isBlank() || p == null || p <= 0) { error = "أدخل اسماً وسعراً صحيحاً"; return@Button }
                scope.launch {
                    try { Repo.saveProduct(initial.copy(name = name.trim(), price = p, imageUrl = image.trim(), category = category.trim(), available = available)); onDismiss() }
                    catch (e: Exception) { error = "تعذر الحفظ: ${e.localizedMessage}" }
                }
            }) { Text("حفظ") }
        },
        dismissButton = {
            Row {
                if (initial.id.isNotBlank()) {
                    TextButton(onClick = {
                        if (!confirmDelete) confirmDelete = true
                        else scope.launch {
                            try { Repo.deleteProduct(initial.id); onDismiss() }
                            catch (e: Exception) { error = "تعذر الحذف: ${e.localizedMessage}" }
                        }
                    }) { Text(if (confirmDelete) "تأكيد الحذف" else "حذف", color = JokerRed) }
                }
                TextButton(onClick = onDismiss) { Text("إلغاء") }
            }
        },
    )
}
