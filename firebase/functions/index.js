// Cloud Functions (2nd gen) — FCM routing for the 3-app delivery system.
//   new order      -> topic "admin_orders"
//   new driver     -> topic "admin_orders"
//   order assigned -> topic "driver_{driverId}"
//   driver approved-> topic "driver_{driverId}"
//   status changes -> topic "customer_{customerId}"
const { onDocumentCreated, onDocumentUpdated } = require("firebase-functions/v2/firestore");
const { initializeApp } = require("firebase-admin/app");
const { getMessaging } = require("firebase-admin/messaging");

initializeApp();

// IMPORTANT: must match your Firestore database location family
// (nam5 -> "us-central1", eur3 -> "europe-west1", ...). Check it in the Firebase console.
const REGION = "us-central1";

function send({ topic, title, body, data = {} }) {
  return getMessaging().send({
    topic,
    notification: { title, body },
    data: Object.fromEntries(Object.entries(data).map(([k, v]) => [k, String(v)])),
    android: { priority: "high", notification: { channelId: "orders" } },
  });
}

exports.onOrderCreated = onDocumentCreated(
  { document: "orders/{orderId}", region: REGION },
  async (event) => {
    const o = event.data && event.data.data();
    if (!o || o.status !== "pending") return;
    await send({
      topic: "admin_orders",
      title: "طلب جديد 🛎️",
      body: `${o.customerName || "عميل"} — ${o.totalPrice || 0} ريال`,
      data: { type: "new_order", orderId: event.params.orderId },
    });
  }
);

exports.onDriverCreated = onDocumentCreated(
  { document: "drivers/{driverId}", region: REGION },
  async (event) => {
    const d = event.data && event.data.data();
    if (!d || d.isApproved === true) return;
    await send({
      topic: "admin_orders",
      title: "موصل جديد بانتظار الاعتماد",
      body: `${d.name || ""} ${d.phone || ""}`.trim(),
      data: { type: "new_driver", driverId: event.params.driverId },
    });
  }
);

exports.onDriverUpdated = onDocumentUpdated(
  { document: "drivers/{driverId}", region: REGION },
  async (event) => {
    const before = event.data.before.data();
    const after = event.data.after.data();
    if (before.isApproved !== true && after.isApproved === true) {
      await send({
        topic: `driver_${event.params.driverId}`,
        title: "تم اعتماد حسابك ✅",
        body: "يمكنك الآن استلام الطلبات من الإدارة.",
        data: { type: "driver_approved" },
      });
    }
  }
);

const CUSTOMER_TEXT = {
  assigned: (o) => `تم تعيين الموصل ${o.assignedDriverName || ""} لطلبك`,
  on_the_way: () => "الموصل في طريقه إليك",
  delivered: () => "تم تسليم طلبك. بالهناء والشفاء!",
};

exports.onOrderUpdated = onDocumentUpdated(
  { document: "orders/{orderId}", region: REGION },
  async (event) => {
    const before = event.data.before.data();
    const after = event.data.after.data();
    const orderId = event.params.orderId;
    const jobs = [];

    // Admin dispatched the order to a (new) driver -> notify ONLY that driver.
    if (
      after.status === "assigned" &&
      after.assignedDriverId &&
      before.assignedDriverId !== after.assignedDriverId
    ) {
      jobs.push(
        send({
          topic: `driver_${after.assignedDriverId}`,
          title: "طلب جديد مسند إليك 🛵",
          body: `${after.customerName || ""} — ${after.address || ""}`.trim(),
          data: { type: "order_assigned", orderId },
        })
      );
    }

    // Any status change -> customer.
    if (before.status !== after.status && after.customerId && CUSTOMER_TEXT[after.status]) {
      jobs.push(
        send({
          topic: `customer_${after.customerId}`,
          title: "تحديث على طلبك",
          body: CUSTOMER_TEXT[after.status](after),
          data: { type: "order_status", orderId, status: after.status },
        })
      );
    }

    await Promise.all(jobs);
  }
);
