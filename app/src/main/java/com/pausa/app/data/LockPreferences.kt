package com.pausa.app.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

/**
 * Wrapper de SharedPreferences para persistir el estado de todos los bloqueos activos.
 * Los estados se guardan como JSON keyed por packageName:
 * { "com.pkg": { pin, startTimeMs, durationMs, emergencyUsesLeft, emergencyUsesResetDate } }
 */
class LockPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    companion object {
        private const val PREFS_NAME = "pausa_lock_prefs"
        private const val KEY_LOCK_STATES = "lock_states_v2"
        private const val KEY_SESSION_UNLOCKED = "session_unlocked"
    }

    /** Guarda o actualiza el estado de bloqueo para un package */
    fun saveLockState(
        packageName: String,
        pin: String,
        startTimeMs: Long,
        durationMs: Long,
        emergencyUsesLeft: Int,
        emergencyUsesResetDate: String
    ) {
        val all = loadAllStatesJson()
        all.put(packageName, JSONObject().apply {
            put("pin", pin)
            put("startTimeMs", startTimeMs)
            put("durationMs", durationMs)
            put("emergencyUsesLeft", emergencyUsesLeft)
            put("emergencyUsesResetDate", emergencyUsesResetDate)
        })
        prefs.edit().putString(KEY_LOCK_STATES, all.toString()).apply()
    }

    /** Lee el estado de un package específico; retorna null si no existe */
    fun loadLockState(packageName: String): LockState? {
        val all = loadAllStatesJson()
        if (!all.has(packageName)) return null
        return try {
            val obj = all.getJSONObject(packageName)
            LockState(
                packageName = packageName,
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

    /** Retorna todos los estados de bloqueo guardados */
    fun loadAllLockStates(): List<LockState> {
        val all = loadAllStatesJson()
        val result = mutableListOf<LockState>()
        val keys = all.keys()
        while (keys.hasNext()) {
            val pkg = keys.next()
            loadLockState(pkg)?.let { result.add(it) }
        }
        return result
    }

    /** Borra el estado de un package específico */
    fun clearLockState(packageName: String) {
        val all = loadAllStatesJson()
        all.remove(packageName)
        prefs.edit().putString(KEY_LOCK_STATES, all.toString()).apply()
    }

    /**
     * Retorna true si el package tiene un bloqueo activo (timer corriendo).
     */
    fun isPackageLocked(packageName: String): Boolean {
        val state = loadLockState(packageName) ?: return false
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

    /** Limpia todos los desbloqueos de sesión */
    fun clearSessionUnlocked() {
        prefs.edit().remove(KEY_SESSION_UNLOCKED).apply()
    }

    private fun loadAllStatesJson(): JSONObject {
        val json = prefs.getString(KEY_LOCK_STATES, null) ?: return JSONObject()
        return try { JSONObject(json) } catch (e: Exception) { JSONObject() }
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
