package com.pausa.app.service

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import com.pausa.app.R
import com.pausa.app.databinding.ActivityLockScreenBinding

/**
 * Dibuja la pantalla de bloqueo sobre cualquier app usando WindowManager.
 *
 * @param context         Contexto del AccessibilityService.
 * @param onGoHome        Llamado cuando el usuario toca "Volver" — el servicio
 *                        ejecuta performGlobalAction(GLOBAL_ACTION_HOME).
 */
class LockOverlayManager(
    private val context: Context,
    private val onGoHome: () -> Unit
) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var binding: ActivityLockScreenBinding? = null

    // Handler para el countdown en vivo
    private val handler = Handler(Looper.getMainLooper())
    private var unlockTimeMs = 0L
    private val tickRunnable = object : Runnable {
        override fun run() {
            val b = binding ?: return
            val remaining = (unlockTimeMs - System.currentTimeMillis()).coerceAtLeast(0L)
            val min = remaining / 60_000
            val seg = (remaining % 60_000) / 1_000
            b.tvTiempoRestante.text = "Tiempo restante: %02d:%02d".format(min, seg)

            if (remaining > 0) {
                handler.postDelayed(this, 1_000)
            } else {
                // Tiempo expirado — cerrar overlay automáticamente
                Log.d(TAG, "⏰ Tiempo expirado, cerrando overlay")
                dismiss()
            }
        }
    }

    val isShowing: Boolean get() = binding != null

    @SuppressLint("InflateParams")
    fun show(blockedPackage: String, unlockTime: Long) {
        if (isShowing) {
            Log.d(TAG, "⚠️ Overlay ya visible, ignorando")
            return
        }
        if (!Settings.canDrawOverlays(context)) {
            Log.e(TAG, "❌ canDrawOverlays=false, abortando")
            return
        }

        try {
            unlockTimeMs = unlockTime

            val themedContext = ContextThemeWrapper(context, R.style.Theme_Pausa)
            val inflater = LayoutInflater.from(themedContext)
            binding = ActivityLockScreenBinding.inflate(inflater)

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.OPAQUE
            ).apply {
                softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            }

            setupUI(blockedPackage)
            windowManager.addView(binding!!.root, params)
            Log.d(TAG, "✅ Overlay añadido al WindowManager")

            // Arrancar countdown sincronizado con unlock_time real de SharedPreferences
            handler.post(tickRunnable)

            // Foco + teclado
            handler.postDelayed({
                binding?.etPin?.requestFocus()
                val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                imm.showSoftInput(binding?.etPin, InputMethodManager.SHOW_FORCED)
            }, 200)

        } catch (e: Exception) {
            Log.e(TAG, "❌ Error al mostrar overlay: ${e.message}", e)
            binding = null
        }
    }

    fun dismiss() {
        handler.removeCallbacks(tickRunnable)
        val b = binding ?: return
        try {
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.hideSoftInputFromWindow(b.etPin.windowToken, 0)
            windowManager.removeView(b.root)
            Log.d(TAG, "✅ Overlay removido")
        } catch (e: Exception) {
            Log.e(TAG, "Error al remover overlay: ${e.message}")
        }
        binding = null
    }

    private fun setupUI(blockedPackage: String) {
        val b = binding ?: return

        // Nombre e ícono
        try {
            val appInfo = context.packageManager.getApplicationInfo(blockedPackage, 0)
            b.tvAppBloqueada.text =
                "${context.packageManager.getApplicationLabel(appInfo)} está bloqueada"
            b.ivAppIcon.setImageDrawable(context.packageManager.getApplicationIcon(blockedPackage))
        } catch (_: PackageManager.NameNotFoundException) {
            b.tvAppBloqueada.text = "App bloqueada"
            b.ivAppIcon.setImageResource(R.drawable.ic_lock)
        }

        // Botón volver — cierra el overlay y va al inicio, Instagram sigue bloqueada
        b.btnCerrar.setOnClickListener {
            dismiss()
            onGoHome()
        }

        // Botón desbloquear con PIN
        b.btnDesbloquear.setOnClickListener {
            val pinIngresado = b.etPin.text?.toString()?.trim() ?: ""
            val prefs = context.getSharedPreferences(
                AppBlockerService.PREFS_BLOCKER, Context.MODE_PRIVATE
            )
            val savedPin = prefs.getString(AppBlockerService.KEY_LOCK_PIN, null)

            if (savedPin != null && pinIngresado == savedPin) {
                prefs.edit().putBoolean(AppBlockerService.KEY_LOCKED, false).apply()
                dismiss()
            } else {
                Toast.makeText(context, "PIN incorrecto", Toast.LENGTH_SHORT).show()
                b.etPin.text?.clear()
            }
        }
    }

    companion object {
        private const val TAG = "PAUSA_DEBUG"
    }
}
