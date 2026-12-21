package com.ibrahim.jax.services

import android.app.Service
import android.content.Intent
import android.os.IBinder

class JaxFloatingService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
    // نقطة ربط جاهزة للنافذة العائمة فوق التطبيقات بعد منح SYSTEM_ALERT_WINDOW
}
