package com.pausa.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.pausa.app.databinding.ActivityMainBinding
import com.pausa.app.service.AppBlockerService

/**
 * Actividad principal — aloja el NavHostFragment.
 * Verifica permisos en cada onResume y expone un botón de test para activar el bloqueo.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnTestLock.setOnClickListener { activarBloqueoTest() }
    }

    override fun onResume() {
        super.onResume()
        verificarPermisos()
    }

    /**
     * TEST — escribe ig_locked=true + PIN "1234" en "blocker" prefs.
     * PIN visible en el botón hint del campo de texto.
     * Remover en producción; el bloqueo real lo inicia ActiveLockViewModel.
     */
    private fun activarBloqueoTest() {
        getSharedPreferences(AppBlockerService.PREFS_BLOCKER, MODE_PRIVATE)
            .edit()
            .putBoolean(AppBlockerService.KEY_LOCKED, true)
            .putLong(AppBlockerService.KEY_UNLOCK_TIME, System.currentTimeMillis() + 15 * 60 * 1000L)
            .putString(AppBlockerService.KEY_LOCKED_PKG, "com.instagram.android")
            .putString(AppBlockerService.KEY_LOCK_PIN, "1234")
            .apply()

        Toast.makeText(this, "Bloqueo activado — PIN: 1234. Abrí Instagram.", Toast.LENGTH_LONG).show()
    }

    private fun verificarPermisos() {
        when {
            !tienePermisoOverlay() -> pedirPermisoOverlay()
            !tieneAccesibilidad()  -> pedirAccesibilidad()
        }
    }

    private fun tienePermisoOverlay(): Boolean = Settings.canDrawOverlays(this)

    private fun tieneAccesibilidad(): Boolean {
        val servicio = "${packageName}/${AppBlockerService::class.java.canonicalName}"
        val habilitados = Settings.Secure.getString(
            contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(habilitados)
        while (splitter.hasNext()) {
            if (splitter.next().equals(servicio, ignoreCase = true)) return true
        }
        return false
    }

    private fun pedirPermisoOverlay() {
        AlertDialog.Builder(this)
            .setTitle("Permiso necesario")
            .setMessage("Pausa necesita permiso para mostrarse sobre otras apps. Activalo en la siguiente pantalla.")
            .setPositiveButton("Ir a configuración") { _, _ ->
                startActivity(
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                        data = Uri.fromParts("package", packageName, null)
                    }
                )
            }
            .setCancelable(false)
            .show()
    }

    private fun pedirAccesibilidad() {
        AlertDialog.Builder(this)
            .setTitle("Servicio de accesibilidad")
            .setMessage("Pausa necesita el servicio de accesibilidad para detectar cuándo abrís una app bloqueada. Activá \"Pausa\" en la siguiente pantalla.")
            .setPositiveButton("Ir a configuración") { _, _ ->
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
            .setCancelable(false)
            .show()
    }
}
