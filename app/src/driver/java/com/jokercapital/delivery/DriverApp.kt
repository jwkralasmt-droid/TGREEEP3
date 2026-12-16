package com.jokercapital.delivery

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.jokercapital.delivery.data.Driver
import com.jokercapital.delivery.data.DriverState
import com.jokercapital.delivery.data.Order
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

@Composable
fun DriverApp() {
    RequestNotificationPermission()

    var user by remember { mutableStateOf<FirebaseUser?>(Repo.auth.currentUser) }
    DisposableEffect(Unit) {
        val l = FirebaseAuth.AuthStateListener { user = it.currentUser }
        Repo.auth.addAuthStateListener(l)
        onDispose { Repo.auth.removeAuthStateListener(l) }
    }

    val u = user
    if (u == null) { PhoneAuthScreen(); return }

    val flow = remember(u.uid) { Repo.observeDriver(u.uid) }
    val state by flow.collectAsState(initial = DriverState.Loading)

    LaunchedEffect(u.uid, state is DriverState.Present) {
        if (state is DriverState.Present) {
            Repo.subscribe("driver_${u.uid}")
            try { Repo.refreshDriverToken() } catch (e: Exception) { }
        }
    }

    when (val s = state) {
        DriverState.Loading -> Loading()
        DriverState.Missing -> RegisterScreen(u.uid)
        is DriverState.Present ->
            if (s.driver.isApproved) OrdersScreen(s.driver) else PendingScreen(s.driver)
    }
}

private fun signOut(uid: String?) {
    uid?.let { Repo.unsubscribe("driver_$it") }
    Repo.auth.signOut()
}

// ---------------------------------------------------------------- Auth

@Composable
private fun PhoneAuthScreen(vm: DriverAuthViewModel = viewModel()) {
    val activity = LocalContext.current as ComponentActivity
    var phone by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
        Text("تطبيق الموصلين", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = JokerRed)
        Text("سجّل الدخول برقم هاتفك اليمني", color = Color.Gray, modifier = Modifier.padding(bottom = 16.dp))

        if (vm.step == AuthStep.PHONE) {
            OutlinedTextField(
                phone, { phone = it }, label = { Text("رقم الهاتف (مثال 771234567)") }, singleLine = true,
                prefix = { Text("+967 ") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth(),
            )
            vm.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(
                onClick = { vm.sendCode(activity, phone) }, enabled = !vm.busy && phone.isNotBlank(),
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            ) { Text(if (vm.busy) "جاري الإرسال..." else "إرسال رمز التحقق") }
        } else {
            Text("أرسلنا رمزاً إلى ${vm.phoneShown}")
            OutlinedTextField(
                code, { if (it.length <= 6) code = it }, label = { Text("رمز التحقق") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
            )
            vm.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(
                onClick = { vm.verify(code) }, enabled = !vm.busy && code.length == 6,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            ) { Text(if (vm.busy) "جاري التحقق..." else "تأكيد") }
            Row {
                TextButton(onClick = { vm.sendCode(activity, phone) }, enabled = !vm.busy) { Text("إعادة الإرسال") }
                TextButton(onClick = { vm.backToPhone() }) { Text("تغيير الرقم") }
            }
        }
    }
}

@Composable
private fun RegisterScreen(uid: String) {
    var name by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
        Text("أهلاً بك! أكمل تسجيلك", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = JokerRed)
        Text("سيتم إرسال طلبك للإدارة للموافقة عليه.", color = Color.Gray, modifier = Modifier.padding(bottom = 12.dp))
        OutlinedTextField(name, { name = it }, label = { Text("الاسم الكامل") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(
            enabled = !busy, modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            onClick = {
                if (name.trim().length < 3) { error = "أدخل اسمك الكامل"; return@Button }
                busy = true; error = null
                scope.launch {
                    try { Repo.registerDriver(name.trim()) }
                    catch (e: Exception) { error = "تعذر التسجيل: ${e.localizedMessage}" }
                    finally { busy = false }
                }
            },
        ) { Text(if (busy) "..." else "تسجيل") }
        TextButton(onClick = { signOut(uid) }) { Text("تسجيل الخروج") }
    }
}

@Composable
private fun PendingScreen(d: Driver) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("⏳", fontSize = 56.sp)
        Text("حسابك قيد المراجعة من الإدارة", fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text("مرحباً ${d.name}، سيصلك إشعار بمجرد اعتماد حسابك ويمكنك بعدها استلام الطلبات.",
            color = Color.Gray, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 12.dp))
        OutlinedButton(onClick = { signOut(d.driverId) }) { Text("تسجيل الخروج") }
    }
}

// ---------------------------------------------------------------- Orders

@Composable
private fun OrdersScreen(d: Driver) {
    val flow = remember(d.driverId) { Repo.driverOrders(d.driverId) }
    val orders by flow.collectNullable()
    val list = orders

    Scaffold { pad ->
        Column(Modifier.padding(pad)) {
            Row(
                Modifier.fillMaxWidth().background(JokerRed).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("طلباتي — ${d.name}", Modifier.weight(1f), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                TextButton(onClick = { signOut(d.driverId) }) { Text("خروج", color = Color.White) }
            }
            when {
                list == null -> Loading()
                list.isEmpty() -> EmptyText("لا توجد طلبات مسندة إليك حالياً.\nسيصلك إشعار عند تعيين طلب.")
                else -> {
                    val sorted = list.sortedBy { if (it.status == Status.DELIVERED) 1 else 0 }
                    LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(sorted, key = { it.orderId }) { o -> DriverOrderCard(o) }
                    }
                }
            }
        }
    }
}

@Composable
private fun DriverOrderCard(o: Order) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun setStatus(s: String) {
        busy = true; error = null
        scope.launch {
            try { Repo.setOrderStatus(o.orderId, s) }
            catch (e: Exception) { error = "تعذر التحديث: ${e.localizedMessage}" }
            finally { busy = false }
        }
    }

    Card(colors = CardDefaults.cardColors(containerColor = Color.White), elevation = CardDefaults.cardElevation(2.dp)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(fmtTime(o.createdAt), Modifier.weight(1f), color = Color.Gray)
                Badge(statusLabel(o.status), if (o.status == Status.DELIVERED) JokerGreen else JokerRed)
            }
            Text(o.customerName, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text("العنوان: ${o.address}")
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            o.items.forEach { Text("${it.name} × ${it.qty}") }
            Text("المبلغ المطلوب: ${money(o.totalPrice)}", color = JokerRed, fontWeight = FontWeight.Bold)
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                OutlinedButton(onClick = { ctx.dial(o.customerPhone) }) { Text("اتصال بالعميل") }
                when (o.status) {
                    Status.ASSIGNED -> Button(onClick = { setStatus(Status.ON_THE_WAY) }, enabled = !busy) { Text("بدأت التوصيل") }
                    Status.ON_THE_WAY -> Button(onClick = { setStatus(Status.DELIVERED) }, enabled = !busy) { Text("تم التسليم") }
                    else -> {}
                }
            }
        }
    }
}
