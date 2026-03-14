package com.pausa.app.ui.lockscreen

import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import com.pausa.app.R
import com.pausa.app.data.LockPreferences
import com.pausa.app.databinding.ActivityLockScreenBinding
import com.pausa.app.service.AppBlockerService

/**
 * Pantalla de bloqueo que aparece sobre la app interceptada.
 * Muestra el tiempo restante y permite ingresar el PIN para desbloquear la sesión.
 *
 * Recibe EXTRA_PACKAGE_NAME y EXTRA_REMAINING_MS vía intent desde AppBlockerService.
 * El PIN se valida contra LockPreferences (guardado por ActiveLockViewModel).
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

        // CRITICAL: window flags MUST be set before setContentView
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
        bloquearBotonAtras()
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

        // Prefer remaining_ms from intent (set by AppBlockerService, always fresh)
        val remainingMs = intent.getLongExtra(EXTRA_REMAINING_MS, -1L)
        if (remainingMs >= 0) {
            val min = remainingMs / 60_000
            val seg = (remainingMs % 60_000) / 1_000
            binding.tvTiempoRestante.text = "Tiempo restante: %02d:%02d".format(min, seg)
        } else {
            // Fallback: calculate from LockPreferences if intent extra not present
            val estado = lockPreferences.loadLockState()
            if (estado != null && estado.packageName == blockedPackage) {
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
            val isLocked    = blockerPrefs.getBoolean(AppBlockerService.KEY_LOCKED, false)
            val blockerPin  = blockerPrefs.getString(AppBlockerService.KEY_LOCK_PIN, null)

            // Also check LockPreferences (used by the real UI flow via ActiveLockViewModel)
            val estado = lockPreferences.loadLockState()

            val pinCorrecto = when {
                blockerPin != null -> pinIngresado == blockerPin          // test mode or bridged
                estado != null     -> pinIngresado == estado.pin          // real flow only
                else               -> false
            }

            when {
                !isLocked && estado == null -> finish()   // no active lock, let through

                pinCorrecto -> {
                    blockerPrefs.edit().putBoolean(AppBlockerService.KEY_LOCKED, false).apply()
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

    /** Impide saltar la pantalla de bloqueo con el botón atrás */
    private fun bloquearBotonAtras() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // No hacer nada — la app está bloqueada
            }
        })
    }
}
