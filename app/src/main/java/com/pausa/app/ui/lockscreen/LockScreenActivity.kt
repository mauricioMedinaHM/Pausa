package com.pausa.app.ui.lockscreen

import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.pausa.app.R
import com.pausa.app.data.LockPreferences
import com.pausa.app.databinding.ActivityLockScreenBinding
import com.pausa.app.service.AppBlockerService

/**
 * Pantalla de bloqueo que aparece sobre la app interceptada.
 * Muestra el tiempo restante y permite ingresar el PIN para desbloquear la sesión.
 *
 * Los gestos del sistema (swipe home, recientes) están habilitados intencionalmente
 * para que el usuario pueda salir fácilmente y seguir usando el teléfono.
 */
class LockScreenActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLockScreenBinding
    private lateinit var lockPreferences: LockPreferences
    private var blockedPackage: String = ""

    companion object {
        const val EXTRA_PACKAGE_NAME = "extra_package_name"
        const val EXTRA_REMAINING_MS = "remaining_ms"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        @Suppress("DEPRECATION")
        window.addFlags(
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
            WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD or
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
            WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
        )

        binding = ActivityLockScreenBinding.inflate(layoutInflater)
        setContentView(binding.root)

        lockPreferences = LockPreferences(this)
        blockedPackage = intent.getStringExtra(EXTRA_PACKAGE_NAME) ?: ""

        configurarUI()
        configurarBotonDesbloquear()
        // Los gestos del sistema están habilitados — el usuario puede salir con swipe
    }

    private fun configurarUI() {
        val appName = try {
            packageManager.getApplicationLabel(
                packageManager.getApplicationInfo(blockedPackage, 0)
            ).toString()
        } catch (e: PackageManager.NameNotFoundException) {
            blockedPackage
        }

        binding.tvAppBloqueada.text = "$appName está bloqueada"

        try {
            binding.ivAppIcon.setImageDrawable(
                packageManager.getApplicationIcon(blockedPackage)
            )
        } catch (e: PackageManager.NameNotFoundException) {
            binding.ivAppIcon.setImageResource(R.drawable.ic_lock)
        }

        val remainingMs = intent.getLongExtra(EXTRA_REMAINING_MS, -1L)
        if (remainingMs >= 0) {
            val min = remainingMs / 60_000
            val seg = (remainingMs % 60_000) / 1_000
            binding.tvTiempoRestante.text = "Tiempo restante: %02d:%02d".format(min, seg)
        } else {
            val estado = lockPreferences.loadLockState(blockedPackage)
            if (estado != null) {
                val restanteMs = (estado.durationMs - (System.currentTimeMillis() - estado.startTimeMs))
                    .coerceAtLeast(0L)
                val min = restanteMs / 60_000
                val seg = (restanteMs % 60_000) / 1_000
                binding.tvTiempoRestante.text = "Tiempo restante: %02d:%02d".format(min, seg)
            } else {
                binding.tvTiempoRestante.text = ""
            }
        }
    }

    private fun configurarBotonDesbloquear() {
        binding.btnDesbloquear.setOnClickListener {
            val pinIngresado = binding.etPin.text?.toString()?.trim() ?: ""

            val blockerPrefs = getSharedPreferences(AppBlockerService.PREFS_BLOCKER, MODE_PRIVATE)
            val lockedApps = AppBlockerService.getLockedApps(blockerPrefs)
            val blockerPin = if (lockedApps.has(blockedPackage)) {
                lockedApps.getJSONObject(blockedPackage).getString("pin")
            } else null

            val estado = lockPreferences.loadLockState(blockedPackage)

            val pinCorrecto = when {
                blockerPin != null -> pinIngresado == blockerPin
                estado != null     -> pinIngresado == estado.pin
                else               -> false
            }

            val isLocked = lockedApps.has(blockedPackage) || estado != null

            when {
                !isLocked -> finish()

                pinCorrecto -> {
                    AppBlockerService.removeLockedApp(blockerPrefs, blockedPackage)
                    lockPreferences.clearLockState(blockedPackage)
                    lockPreferences.addToSessionUnlocked(blockedPackage)
                    finish()
                }

                else -> {
                    Toast.makeText(this, "PIN incorrecto", Toast.LENGTH_SHORT).show()
                    binding.etPin.text?.clear()
                }
            }
        }
    }
}
