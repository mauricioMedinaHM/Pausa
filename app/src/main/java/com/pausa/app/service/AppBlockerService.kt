package com.pausa.app.service

import android.accessibilityservice.AccessibilityService
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import androidx.core.app.NotificationCompat
import com.pausa.app.MainActivity
import com.pausa.app.R
import org.json.JSONObject

class AppBlockerService : AccessibilityService() {

    companion object {
        const val PREFS_BLOCKER   = "blocker"
        // JSON map: { "com.pkg": { "unlockTime": Long, "pin": "XXXX" } }
        const val KEY_LOCKED_APPS = "locked_apps_json"

        private const val TAG = "PAUSA_DEBUG"
        private const val CHANNEL_ID = "pausa_blocker_channel"
        private const val NOTIFICATION_ID = 1001
        private const val DETECT_COOLDOWN_MS = 2_000L

        /** Lee el mapa de apps bloqueadas desde SharedPreferences */
        fun getLockedApps(prefs: SharedPreferences): JSONObject {
            val json = prefs.getString(KEY_LOCKED_APPS, null) ?: return JSONObject()
            return try { JSONObject(json) } catch (e: Exception) { JSONObject() }
        }

        /** Agrega o actualiza una app bloqueada */
        fun setLockedApp(prefs: SharedPreferences, pkg: String, unlockTime: Long, pin: String) {
            val all = getLockedApps(prefs)
            all.put(pkg, JSONObject().apply {
                put("unlockTime", unlockTime)
                put("pin", pin)
            })
            prefs.edit().putString(KEY_LOCKED_APPS, all.toString()).apply()
        }

        /** Elimina una app del mapa de bloqueadas */
        fun removeLockedApp(prefs: SharedPreferences, pkg: String) {
            val all = getLockedApps(prefs)
            all.remove(pkg)
            prefs.edit().putString(KEY_LOCKED_APPS, all.toString()).apply()
        }
    }

    private lateinit var overlay: LockOverlayManager
    private var lastDetectMs = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        overlay = LockOverlayManager(this) {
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

        val prefs = getSharedPreferences(PREFS_BLOCKER, Context.MODE_PRIVATE)
        val lockedApps = getLockedApps(prefs)
        val now = System.currentTimeMillis()

        if (!lockedApps.has(pkg)) return

        val appEntry = try { lockedApps.getJSONObject(pkg) } catch (e: Exception) { return }
        val unlockTime = appEntry.getLong("unlockTime")

        Log.d(TAG, "🔒 lockedPkg=$pkg | remaining=${unlockTime - now}ms")

        if (now >= unlockTime) {
            Log.d(TAG, "⏰ Bloqueo expirado, limpiando $pkg")
            removeLockedApp(prefs, pkg)
            overlay.dismiss()
            return
        }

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
        overlay.show(pkg, unlockTime)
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
