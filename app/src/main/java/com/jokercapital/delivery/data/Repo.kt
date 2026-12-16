package com.jokercapital.delivery.data

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

object Repo {
    private const val TAG = "Repo"
    val auth: FirebaseAuth get() = FirebaseAuth.getInstance()
    private val db: FirebaseFirestore get() = FirebaseFirestore.getInstance()

    private fun <T> Query.listFlow(mapper: (DocumentSnapshot) -> T): Flow<List<T>> = callbackFlow {
        val reg = addSnapshotListener { snap, err ->
            if (err != null || snap == null) {
                Log.w(TAG, "listener error", err)
                trySend(emptyList())
            } else {
                trySend(snap.documents.map(mapper))
            }
        }
        awaitClose { reg.remove() }
    }

    private fun newestFirst(list: List<Order>) =
        list.sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }

    // ---------- Topics / tokens ----------
    fun subscribe(topic: String) { FirebaseMessaging.getInstance().subscribeToTopic(topic) }
    fun unsubscribe(topic: String) { FirebaseMessaging.getInstance().unsubscribeFromTopic(topic) }

    // ---------- Products ----------
    fun products(): Flow<List<Product>> =
        db.collection("products").listFlow { it.toProduct() }.map { l -> l.sortedBy { it.name } }

    suspend fun saveProduct(p: Product) {
        val ref = if (p.id.isBlank()) db.collection("products").document()
        else db.collection("products").document(p.id)
        ref.set(
            mapOf(
                "name" to p.name, "price" to p.price, "imageUrl" to p.imageUrl,
                "category" to p.category, "available" to p.available,
            )
        ).await()
    }

    suspend fun deleteProduct(id: String) { db.collection("products").document(id).delete().await() }

    // ---------- Orders (customer) ----------
    suspend fun placeOrder(name: String, phone: String, address: String, items: List<OrderItem>): String {
        val uid = auth.currentUser?.uid ?: error("not signed in")
        val ref = db.collection("orders").document()
        ref.set(
            mapOf(
                "orderId" to ref.id,
                "customerId" to uid,
                "customerName" to name,
                "customerPhone" to phone,
                "items" to items.map {
                    mapOf("productId" to it.productId, "name" to it.name, "price" to it.price, "qty" to it.qty)
                },
                "totalPrice" to items.sumOf { it.price * it.qty },
                "address" to address,
                "status" to Status.PENDING,
                "assignedDriverId" to null,
                "assignedDriverName" to null,
                "assignedDriverPhone" to null,
                "createdAt" to FieldValue.serverTimestamp(),
            )
        ).await()
        return ref.id
    }

    fun observeOrder(orderId: String): Flow<Order?> = callbackFlow {
        val reg = db.collection("orders").document(orderId).addSnapshotListener { s, e ->
            if (e != null) Log.w(TAG, "order listener", e)
            trySend(if (s != null && s.exists()) s.toOrder() else null)
        }
        awaitClose { reg.remove() }
    }

    fun customerOrders(uid: String): Flow<List<Order>> =
        db.collection("orders").whereEqualTo("customerId", uid).listFlow { it.toOrder() }.map { newestFirst(it) }

    // ---------- Admin ----------
    suspend fun isAdmin(uid: String): Boolean =
        try { db.collection("admins").document(uid).get().await().exists() } catch (e: Exception) { false }

    fun pendingOrders(): Flow<List<Order>> =
        db.collection("orders").whereEqualTo("status", Status.PENDING).listFlow { it.toOrder() }.map { newestFirst(it) }

    fun allOrders(): Flow<List<Order>> =
        db.collection("orders").listFlow { it.toOrder() }.map { newestFirst(it) }

    fun approvedDrivers(): Flow<List<Driver>> =
        db.collection("drivers").whereEqualTo("isApproved", true).listFlow { it.toDriver() }

    fun allDrivers(): Flow<List<Driver>> =
        db.collection("drivers").listFlow { it.toDriver() }.map { l -> l.sortedBy { it.isApproved } }

    suspend fun setDriverApproved(driverId: String, approved: Boolean) {
        db.collection("drivers").document(driverId).update("isApproved", approved).await()
    }

    suspend fun assignOrder(orderId: String, d: Driver) {
        db.collection("orders").document(orderId).update(
            mapOf(
                "status" to Status.ASSIGNED,
                "assignedDriverId" to d.driverId,
                "assignedDriverName" to d.name,
                "assignedDriverPhone" to d.phone,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        ).await()
    }

    // ---------- Driver ----------
    fun observeDriver(uid: String): Flow<DriverState> = callbackFlow {
        val reg = db.collection("drivers").document(uid).addSnapshotListener { s, e ->
            if (e != null) Log.w(TAG, "driver listener", e)
            trySend(
                when {
                    s != null && s.exists() -> DriverState.Present(s.toDriver())
                    else -> DriverState.Missing
                }
            )
        }
        awaitClose { reg.remove() }
    }

    suspend fun registerDriver(name: String) {
        val user = auth.currentUser ?: error("not signed in")
        val token = try { FirebaseMessaging.getInstance().token.await() } catch (e: Exception) { "" }
        db.collection("drivers").document(user.uid).set(
            mapOf(
                "driverId" to user.uid,
                "name" to name,
                "phone" to (user.phoneNumber ?: ""),
                "isApproved" to false,
                "fcmToken" to token,
                "createdAt" to FieldValue.serverTimestamp(),
            )
        ).await()
    }

    fun driverOrders(uid: String): Flow<List<Order>> =
        db.collection("orders").whereEqualTo("assignedDriverId", uid).listFlow { it.toOrder() }.map { newestFirst(it) }

    suspend fun setOrderStatus(orderId: String, status: String) {
        db.collection("orders").document(orderId)
            .update(mapOf("status" to status, "updatedAt" to FieldValue.serverTimestamp())).await()
    }

    suspend fun refreshDriverToken() {
        val uid = auth.currentUser?.uid ?: return
        val token = FirebaseMessaging.getInstance().token.await()
        db.collection("drivers").document(uid).update("fcmToken", token).await()
    }

    fun updateDriverTokenQuietly(token: String) {
        val uid = auth.currentUser?.uid ?: return
        db.collection("drivers").document(uid).update("fcmToken", token)
            .addOnFailureListener { Log.w(TAG, "token update skipped", it) }
    }
}
