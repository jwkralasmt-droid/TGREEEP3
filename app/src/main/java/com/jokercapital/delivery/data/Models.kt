package com.jokercapital.delivery.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot

object Status {
    const val PENDING = "pending"
    const val ASSIGNED = "assigned"
    const val ON_THE_WAY = "on_the_way"
    const val DELIVERED = "delivered"
}

fun statusLabel(s: String): String = when (s) {
    Status.PENDING -> "قيد المراجعة"
    Status.ASSIGNED -> "تم تعيين موصل"
    Status.ON_THE_WAY -> "الموصل في الطريق"
    Status.DELIVERED -> "تم التسليم"
    else -> s
}

data class Product(
    val id: String = "",
    val name: String = "",
    val price: Double = 0.0,
    val imageUrl: String = "",
    val category: String = "",
    val available: Boolean = true,
)

data class OrderItem(
    val productId: String = "",
    val name: String = "",
    val price: Double = 0.0,
    val qty: Int = 1,
)

data class Order(
    val orderId: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val items: List<OrderItem> = emptyList(),
    val totalPrice: Double = 0.0,
    val address: String = "",
    val status: String = Status.PENDING,
    val assignedDriverId: String? = null,
    val assignedDriverName: String? = null,
    val assignedDriverPhone: String? = null,
    val createdAt: Timestamp? = null,
)

data class Driver(
    val driverId: String = "",
    val name: String = "",
    val phone: String = "",
    val isApproved: Boolean = false,
    val fcmToken: String = "",
    val createdAt: Timestamp? = null,
)

sealed interface DriverState {
    data object Loading : DriverState
    data object Missing : DriverState
    data class Present(val driver: Driver) : DriverState
}

// Manual mapping on purpose: Firestore's reflection mapper mangles Kotlin "isXxx" properties.

fun DocumentSnapshot.toProduct() = Product(
    id = id,
    name = getString("name") ?: "",
    price = getDouble("price") ?: 0.0,
    imageUrl = getString("imageUrl") ?: "",
    category = getString("category") ?: "",
    available = getBoolean("available") ?: true,
)

fun DocumentSnapshot.toOrder(): Order {
    val items = (get("items") as? List<*>)?.mapNotNull { raw ->
        (raw as? Map<*, *>)?.let {
            OrderItem(
                productId = it["productId"] as? String ?: "",
                name = it["name"] as? String ?: "",
                price = (it["price"] as? Number)?.toDouble() ?: 0.0,
                qty = (it["qty"] as? Number)?.toInt() ?: 1,
            )
        }
    } ?: emptyList()
    return Order(
        orderId = id,
        customerId = getString("customerId") ?: "",
        customerName = getString("customerName") ?: "",
        customerPhone = getString("customerPhone") ?: "",
        items = items,
        totalPrice = getDouble("totalPrice") ?: 0.0,
        address = getString("address") ?: "",
        status = getString("status") ?: Status.PENDING,
        assignedDriverId = getString("assignedDriverId"),
        assignedDriverName = getString("assignedDriverName"),
        assignedDriverPhone = getString("assignedDriverPhone"),
        createdAt = getTimestamp("createdAt"),
    )
}

fun DocumentSnapshot.toDriver() = Driver(
    driverId = id,
    name = getString("name") ?: "",
    phone = getString("phone") ?: "",
    isApproved = getBoolean("isApproved") ?: false,
    fcmToken = getString("fcmToken") ?: "",
    createdAt = getTimestamp("createdAt"),
)
