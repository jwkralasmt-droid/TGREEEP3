package com.jokercapital.delivery

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build

class JokerApp : Application() {
    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= 26) {
            val ch = NotificationChannel("orders", "الطلبات", NotificationManager.IMPORTANCE_HIGH)
            getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
    }
}
