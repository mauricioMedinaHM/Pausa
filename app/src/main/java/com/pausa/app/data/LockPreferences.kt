package com.pausa.app.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

/**
 * Wrapper de SharedPreferences para persistir el estado del bloqueo activo.
 * El estado se guarda como JSON con la siguiente estructura:
 * { packageName, pin, startTimeMs, durationMs, emergencyUsesLeft, emergencyUsesResetDate }
 */
class LockPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    companion object {
        private const val PREFS_NAME = "pausa_lock_prefs"
        private const val KEY_LOCK_STATE = "lock_state"
        private const val KEY_SESSION_UNLOCKED = "session_unlocked"
    }

    /** Guarda el estado completo del bloqueo */
    fun saveLockState(
        packageName: String,
        pin: String,
        startTimeMs: Long,
        durationMs: Long,
        emergencyUsesLeft: Int,
        emergencyUsesResetDate: String
    ) {
        val json = JSONObject().apply {
            put("packageName", packageName)
            put("pin", pin)
            put("startTimeMs", startTimeMs)
            put("durationMs", durationMs)
            put("emergencyUsesLeft", emergencyUsesLeft)
            put("emergencyUsesResetDate", emergencyUsesResetDate)
        }
        prefs.edit().putString(KEY_LOCK_STATE, json.toString()).apply()
    }

    /** Lee el estado guardado del bloqueo; retorna null si no hay ninguno */
    fun loadLockState(): LockState? {
        val json = prefs.getString(KEY_LOCK_STATE, null) ?: return null
        return try {
            val obj = JSONObject(json)
            LockState(
                packageName = obj.getString("packageName"),
                pin = obj.getString("pin"),
                startTimeMs = obj.getLong("startTimeMs"),
                durationMs = obj.getLong("durationMs"),
                emergencyUsesLeft = obj.getInt("emergencyUsesLeft"),
                emergencyUsesResetDate = obj.getString("emergencyUsesResetDate")
            )
        } catch (e: Exception) {
            null
        }
    }

    /** Borra el estado al terminar el bloqueo o al desbloqueo de emergencia */
    fun clearLockState() {
        prefs.edit().remove(KEY_LOCK_STATE).apply()
    }

    /**
     * Retorna true si el package tiene un bloqueo activo (timer corriendo).
     * Usado por AppBlockerService para decidir si interceptar el lanzamiento.
     */
    fun isPackageLocked(packageName: String): Boolean {
        val state = loadLockState() ?: return false
        if (state.packageName != packageName) return false
        val elapsed = System.currentTimeMillis() - state.startTimeMs
        return elapsed < state.durationMs
    }

    /** Marca la app como desbloqueada para esta sesión (PIN correcto ingresado) */
    fun addToSessionUnlocked(packageName: String) {
        val set = prefs.getStringSet(KEY_SESSION_UNLOCKED, emptySet())
            ?.toMutableSet() ?: mutableSetOf()
        set.add(packageName)
        prefs.edit().putStringSet(KEY_SESSION_UNLOCKED, set).apply()
    }

    /** Verifica si el package fue desbloqueado manualmente en esta sesión */
    fun isSessionUnlocked(packageName: String): Boolean {
        val set = prefs.getStringSet(KEY_SESSION_UNLOCKED, emptySet()) ?: emptySet()
        return packageName in set
    }

    /** Limpia todos los desbloqueos de sesión (llamar al limpiar el lock) */
    fun clearSessionUnlocked() {
        prefs.edit().remove(KEY_SESSION_UNLOCKED).apply()
    }

    data class LockState(
        val packageName: String,
        val pin: String,
        val startTimeMs: Long,
        val durationMs: Long,
        val emergencyUsesLeft: Int,
        val emergencyUsesResetDate: String
    )
}
