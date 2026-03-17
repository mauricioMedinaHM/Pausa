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
 * Soporta múltiples bloqueos simultáneos — cada instancia maneja un package.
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
    private var currentPackageName: String = ""
    var totalDurationMs: Long = 0L
        private set

    // Bandera para evitar re-inicialización al rotar la pantalla
    private var yaInicializado = false

    /**
     * Inicia el bloqueo o reanuda uno existente para el package.
     * Si ya existe un bloqueo activo guardado, lo retoma sin generar nuevo PIN.
     * Si no existe (o expiró), genera uno nuevo.
     */
    fun iniciarBloqueo(packageName: String, durationMs: Long) {
        if (yaInicializado) return
        yaInicializado = true
        currentPackageName = packageName

        // ¿Existe ya un bloqueo activo para este package?
        val estadoExistente = lockPreferences.loadLockState(packageName)
        val ahora = System.currentTimeMillis()
        if (estadoExistente != null) {
            val restante = estadoExistente.durationMs - (ahora - estadoExistente.startTimeMs)
            if (restante > 0) {
                // Reanudar bloqueo existente
                totalDurationMs = estadoExistente.durationMs
                _pin.value = estadoExistente.pin
                _emergencyUsesLeft.value = estadoExistente.emergencyUsesLeft
                iniciarCountdown(estadoExistente.startTimeMs, estadoExistente.durationMs)
                return
            }
        }

        // Iniciar bloqueo nuevo
        totalDurationMs = durationMs
        val pin = (1000..9999).random().toString()
        _pin.value = pin

        val hoy = LocalDate.now().toString()
        val usosEmergencia = calcularUsosEmergencia(packageName, hoy)
        _emergencyUsesLeft.value = usosEmergencia

        lockPreferences.saveLockState(
            packageName = packageName,
            pin = pin,
            startTimeMs = ahora,
            durationMs = durationMs,
            emergencyUsesLeft = usosEmergencia,
            emergencyUsesResetDate = hoy
        )

        val blockerPrefs = getApplication<Application>()
            .getSharedPreferences(AppBlockerService.PREFS_BLOCKER, Context.MODE_PRIVATE)
        AppBlockerService.setLockedApp(blockerPrefs, packageName, ahora + durationMs, pin)

        iniciarCountdown(ahora, durationMs)
    }

    /**
     * Descuenta 1 uso de emergencia y persiste el nuevo conteo.
     * El bloqueo permanece activo — la app sigue bloqueada hasta que el usuario
     * ingrese el PIN en el overlay. NO limpia el estado del bloqueo.
     */
    fun usarDesbloqueoEmergencia(packageName: String) {
        val nuevosUsos = maxOf(0, (_emergencyUsesLeft.value ?: 0) - 1)
        _emergencyUsesLeft.value = nuevosUsos

        val estado = lockPreferences.loadLockState(packageName) ?: return
        lockPreferences.saveLockState(
            packageName = packageName,
            pin = estado.pin,
            startTimeMs = estado.startTimeMs,
            durationMs = estado.durationMs,
            emergencyUsesLeft = nuevosUsos,
            emergencyUsesResetDate = LocalDate.now().toString()
        )
        // El bloqueo en blocker prefs se mantiene intacto — el overlay seguirá apareciendo
    }

    /** Borra solo el estado de este package al terminar el bloqueo de forma normal */
    fun limpiarBloqueo() {
        lockPreferences.clearLockState(currentPackageName)
        val blockerPrefs = getApplication<Application>()
            .getSharedPreferences(AppBlockerService.PREFS_BLOCKER, Context.MODE_PRIVATE)
        AppBlockerService.removeLockedApp(blockerPrefs, currentPackageName)
    }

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

    private fun calcularUsosEmergencia(packageName: String, hoy: String): Int {
        val estado = lockPreferences.loadLockState(packageName)
        return if (estado == null || estado.emergencyUsesResetDate != hoy) {
            2
        } else {
            estado.emergencyUsesLeft
        }
    }

    override fun onCleared() {
        super.onCleared()
        countdownJob?.cancel()
    }
}
