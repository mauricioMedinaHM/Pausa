package com.pausa.app.ui.activelock

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.pausa.app.data.LockPreferences
import com.pausa.app.service.AppBlockerService
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * ViewModel para el bloqueo activo.
 * Sobrevive rotaciones de pantalla gracias al scope de ViewModel.
 * El PIN se genera una sola vez y el countdown corre en una coroutine.
 */
class ActiveLockViewModel(application: Application) : AndroidViewModel(application) {

    private val lockPreferences = LockPreferences(application)

    private val _pin = MutableLiveData<String>()
    val pin: LiveData<String> = _pin

    private val _tiempoRestanteMs = MutableLiveData<Long>()
    val tiempoRestanteMs: LiveData<Long> = _tiempoRestanteMs

    private val _timerTerminado = MutableLiveData(false)
    val timerTerminado: LiveData<Boolean> = _timerTerminado

    private val _emergencyUsesLeft = MutableLiveData<Int>()
    val emergencyUsesLeft: LiveData<Int> = _emergencyUsesLeft

    private var countdownJob: Job? = null

    // Bandera para evitar re-inicialización al rotar la pantalla
    private var yaInicializado = false

    /**
     * Inicia el bloqueo por primera vez:
     * - Genera el PIN
     * - Calcula los usos de emergencia disponibles
     * - Guarda el estado en SharedPreferences
     * - Arranca el countdown
     */
    fun iniciarBloqueo(packageName: String, durationMs: Long) {
        if (yaInicializado) return
        yaInicializado = true

        val pin = (1000..9999).random().toString()
        _pin.value = pin

        val hoy = LocalDate.now().toString()
        val usosEmergencia = calcularUsosEmergencia(hoy)
        _emergencyUsesLeft.value = usosEmergencia

        val ahora = System.currentTimeMillis()
        lockPreferences.saveLockState(
            packageName = packageName,
            pin = pin,
            startTimeMs = ahora,
            durationMs = durationMs,
            emergencyUsesLeft = usosEmergencia,
            emergencyUsesResetDate = hoy
        )

        // Write to "blocker" prefs so AppBlockerService can intercept the app
        getApplication<Application>()
            .getSharedPreferences(AppBlockerService.PREFS_BLOCKER, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(AppBlockerService.KEY_LOCKED, true)
            .putLong(AppBlockerService.KEY_UNLOCK_TIME, ahora + durationMs)
            .putString(AppBlockerService.KEY_LOCKED_PKG, packageName)
            .putString(AppBlockerService.KEY_LOCK_PIN, pin)   // needed for LockScreen validation
            .apply()

        iniciarCountdown(ahora, durationMs)
    }

    /**
     * Descuenta 1 uso de emergencia, cancela el timer y limpia el estado.
     * Llamar cuando el usuario confirma el desbloqueo de emergencia.
     */
    fun usarDesbloqueoEmergencia(packageName: String, durationMs: Long) {
        countdownJob?.cancel()
        val nuevosUsos = maxOf(0, (_emergencyUsesLeft.value ?: 0) - 1)
        _emergencyUsesLeft.value = nuevosUsos

        // Actualizamos los usos restantes en prefs antes de limpiar
        lockPreferences.saveLockState(
            packageName = packageName,
            pin = _pin.value ?: "",
            startTimeMs = System.currentTimeMillis(),
            durationMs = durationMs,
            emergencyUsesLeft = nuevosUsos,
            emergencyUsesResetDate = LocalDate.now().toString()
        )
        lockPreferences.clearLockState()
    }

    /** Borra el estado al terminar el bloqueo de forma normal */
    fun limpiarBloqueo() {
        lockPreferences.clearLockState()
        getApplication<Application>()
            .getSharedPreferences(AppBlockerService.PREFS_BLOCKER, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(AppBlockerService.KEY_LOCKED, false)
            .apply()
    }

    /**
     * Lanza la coroutine del countdown.
     * Emite el tiempo restante cada segundo.
     */
    private fun iniciarCountdown(startTimeMs: Long, durationMs: Long) {
        countdownJob?.cancel()
        countdownJob = viewModelScope.launch {
            while (true) {
                val ahora = System.currentTimeMillis()
                val restante = durationMs - (ahora - startTimeMs)
                if (restante <= 0) {
                    _tiempoRestanteMs.value = 0L
                    _timerTerminado.value = true
                    break
                }
                _tiempoRestanteMs.value = restante
                delay(1_000L)
            }
        }
    }

    /**
     * Calcula los usos de emergencia disponibles para hoy.
     * Si es un día nuevo (fecha != fecha guardada), resetea a 2.
     */
    private fun calcularUsosEmergencia(hoy: String): Int {
        val estado = lockPreferences.loadLockState()
        return if (estado == null || estado.emergencyUsesResetDate != hoy) {
            2 // Máximo 2 usos por día calendario
        } else {
            estado.emergencyUsesLeft
        }
    }

    override fun onCleared() {
        super.onCleared()
        countdownJob?.cancel()
    }
}
