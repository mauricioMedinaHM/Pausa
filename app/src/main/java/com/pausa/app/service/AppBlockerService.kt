package com.pausa.app.service

import android.accessibilityservice.AccessibilityService
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import androidx.core.app.NotificationCompat
import com.pausa.app.MainActivity
import com.pausa.app.R

class AppBlockerService : AccessibilityService() {

    companion object {
        const val PREFS_BLOCKER   = "blocker"
        const val KEY_LOCKED      = "ig_locked"
        const val KEY_UNLOCK_TIME = "unlock_time"
        const val KEY_LOCKED_PKG  = "locked_pkg"
        const val KEY_LOCK_PIN    = "lock_pin"

        private const val TAG = "PAUSA_DEBUG"
        private const val CHANNEL_ID = "pausa_blocker_channel"
        private const val NOTIFICATION_ID = 1001
        private const val DETECT_COOLDOWN_MS = 2_000L
    }

    private lateinit var overlay: LockOverlayManager
    private var lastDetectMs = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        overlay = LockOverlayManager(this) {
            // "Volver": cierra overlay y manda al usuario a la pantalla de inicio
            performGlobalAction(GLOBAL_ACTION_HOME)
        }
        crearCanalNotificacion()
        mostrarNotificacionServicio()
        Log.d(TAG, "✅ AccessibilityService conectado")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return

        val pkg = event.packageName?.toString() ?: return
        if (pkg == applicationContext.packageName) return

        Log.d(TAG, "📱 Ventana detectada: $pkg")

        val prefs      = getSharedPreferences(PREFS_BLOCKER, Context.MODE_PRIVATE)
        val isLocked   = prefs.getBoolean(KEY_LOCKED, false)
        val unlockTime = prefs.getLong(KEY_UNLOCK_TIME, 0L)
        val lockedPkg  = prefs.getString(KEY_LOCKED_PKG, "") ?: ""
        val now        = System.currentTimeMillis()

        Log.d(TAG, "🔒 isLocked=$isLocked | lockedPkg=$lockedPkg | remaining=${unlockTime - now}ms")

        if (isLocked && now >= unlockTime) {
            Log.d(TAG, "⏰ Bloqueo expirado, limpiando")
            prefs.edit().putBoolean(KEY_LOCKED, false).putLong(KEY_UNLOCK_TIME, 0L).apply()
            overlay.dismiss()
            return
        }

        val packageMatches = lockedPkg.isNotEmpty() && pkg == lockedPkg
        Log.d(TAG, "📦 packageMatches=$packageMatches")

        if (isLocked && now < unlockTime && packageMatches) {
            if (now - lastDetectMs < DETECT_COOLDOWN_MS) {
                Log.d(TAG, "⏳ Cooldown activo, ignorando")
                return
            }
            lastDetectMs = now

            val canDraw = Settings.canDrawOverlays(this)
            Log.d(TAG, "🖼️ canDrawOverlays=$canDraw | overlay.isShowing=${overlay.isShowing}")

            if (!canDraw) {
                Log.e(TAG, "❌ Sin permiso SYSTEM_ALERT_WINDOW — no se puede mostrar overlay")
                return
            }

            Log.d(TAG, "🚀 Mostrando overlay sobre $pkg")
            // Pasar unlockTime absoluto (no remainingMs) para que el countdown
            // siempre esté sincronizado con el reloj real, incluso si el overlay
            // se muestra tarde o se re-abre
            overlay.show(pkg, unlockTime)
        }
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        super.onDestroy()
        overlay.dismiss()
        getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
    }

    private fun crearCanalNotificacion() {
        val channel = NotificationChannel(
            CHANNEL_ID, "Pausa — Bloqueador activo", NotificationManager.IMPORTANCE_LOW
        ).apply { setShowBadge(false) }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun mostrarNotificacionServicio() {
        val intent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Pausa activo")
            .setContentText("Monitoreando apps bloqueadas")
            .setSmallIcon(R.drawable.ic_lock)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setContentIntent(intent)
            .build()
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification)
    }
}
