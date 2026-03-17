package com.pausa.app.ui.activelock

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.content.pm.PackageManager
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.NavOptions
import androidx.navigation.fragment.findNavController
import com.pausa.app.R
import com.pausa.app.data.LockPreferences
import com.pausa.app.databinding.FragmentActiveLockBinding
import java.util.Locale

/**
 * Pantalla 3 — Bloqueo activo.
 * Estado A: timer corriendo + botón de emergencia.
 * Estado B: timer expirado, se revela el PIN de desbloqueo.
 *
 * También se usa cuando el usuario toca una app ya bloqueada desde el inicio:
 * el ViewModel detecta el bloqueo existente y lo reanuda automáticamente.
 */
class ActiveLockFragment : Fragment() {

    private var _binding: FragmentActiveLockBinding? = null
    private val binding get() = _binding!!

    private val viewModel: ActiveLockViewModel by viewModels()

    private val packageName: String by lazy { arguments?.getString("packageName") ?: "" }
    private val appName: String by lazy { arguments?.getString("appName") ?: "" }
    private val durationMillis: Long by lazy { arguments?.getLong("durationMillis") ?: 60_000L }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentActiveLockBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        configurarCabecera()
        configurarObservadores()
        viewModel.iniciarBloqueo(packageName, durationMillis)
        configurarBotones()
    }

    private fun configurarCabecera() {
        binding.tvTituloBloqueo.text = appName

        try {
            val icon = requireContext().packageManager.getApplicationIcon(packageName)
            binding.ivAppIcon.setImageDrawable(icon)
        } catch (e: PackageManager.NameNotFoundException) {
            binding.ivAppIcon.setImageResource(R.drawable.ic_lock)
        }
    }

    private fun configurarObservadores() {
        viewModel.tiempoRestanteMs.observe(viewLifecycleOwner) { msRestantes ->
            actualizarCountdown(msRestantes)
            actualizarProgressBar(msRestantes)
        }
        viewModel.timerTerminado.observe(viewLifecycleOwner) { terminado ->
            if (terminado) transicionarAEstadoB()
        }
        viewModel.pin.observe(viewLifecycleOwner) { pin ->
            binding.tvPin.text = pin.toCharArray().joinToString(" · ")
            binding.tvSubtextoPin.text = "Ingresá este PIN para abrir $appName"
        }
        viewModel.emergencyUsesLeft.observe(viewLifecycleOwner) { usosLeft ->
            binding.btnEmergencia.visibility =
                if (usosLeft > 0) View.VISIBLE else View.GONE
        }
    }

    private fun actualizarCountdown(msRestantes: Long) {
        val segundosTotales = msRestantes / 1000
        val min = segundosTotales / 60
        val seg = segundosTotales % 60
        binding.tvCountdown.text =
            String.format(Locale.getDefault(), "%02d:%02d", min, seg)
    }

    private fun actualizarProgressBar(msRestantes: Long) {
        val total = viewModel.totalDurationMs
        val progreso = if (total > 0) {
            ((msRestantes.toFloat() / total.toFloat()) * 100).toInt().coerceIn(0, 100)
        } else 0
        binding.progressCuentaRegresiva.progress = progreso
    }

    /**
     * Transición animada Estado A → Estado B:
     * fade out del timer, fade in + scale up del PIN.
     */
    private fun transicionarAEstadoB() {
        val fadeOutTimer =
            ObjectAnimator.ofFloat(binding.layoutCountdown, View.ALPHA, 1f, 0f).setDuration(300)
        val fadeOutEmergencia =
            ObjectAnimator.ofFloat(binding.btnEmergencia, View.ALPHA, 1f, 0f).setDuration(300)

        binding.cardPin.alpha = 0f
        binding.cardPin.scaleX = 0.85f
        binding.cardPin.scaleY = 0.85f
        binding.cardPin.visibility = View.VISIBLE

        val fadeInPin = ObjectAnimator.ofFloat(binding.cardPin, View.ALPHA, 0f, 1f).apply {
            duration = 400; startDelay = 300
        }
        val scaleXPin = ObjectAnimator.ofFloat(binding.cardPin, View.SCALE_X, 0.85f, 1f).apply {
            duration = 400; startDelay = 300
        }
        val scaleYPin = ObjectAnimator.ofFloat(binding.cardPin, View.SCALE_Y, 0.85f, 1f).apply {
            duration = 400; startDelay = 300
        }

        AnimatorSet().apply {
            playTogether(fadeOutTimer, fadeOutEmergencia, fadeInPin, scaleXPin, scaleYPin)
            start()
        }

        binding.btnListo.apply {
            alpha = 0f
            visibility = View.VISIBLE
            animate().alpha(1f).setStartDelay(500).setDuration(300).start()
        }

        binding.btnEmergencia.isEnabled = false
        viewModel.limpiarBloqueo()
    }

    private fun configurarBotones() {
        binding.btnEmergencia.setOnClickListener { mostrarDialogoEmergencia() }

        binding.btnListo.setOnClickListener {
            val navOptions = NavOptions.Builder()
                .setPopUpTo(R.id.appSelectorFragment, inclusive = true)
                .build()
            findNavController().navigate(R.id.appSelectorFragment, null, navOptions)
        }
    }

    /**
     * Paso 1: el usuario ingresa el motivo de la emergencia.
     * Solo si el motivo es válido se avanza al paso 2 (mostrar PIN).
     */
    private fun mostrarDialogoEmergencia() {
        val usosLeft = viewModel.emergencyUsesLeft.value ?: 0

        val etMotivo = EditText(requireContext()).apply {
            hint = "Motivo (mínimo 10 caracteres)"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                    android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 2
            val paddingPx = (20 * resources.displayMetrics.density).toInt()
            setPadding(paddingPx, paddingPx / 2, paddingPx, paddingPx / 2)
        }

        val dialog = AlertDialog.Builder(requireContext())
            .setTitle("Desbloqueo de emergencia")
            .setMessage("Te quedan $usosLeft de 2 usos hoy. Ingresá el motivo por el que necesitás acceder:")
            .setView(etMotivo)
            .setPositiveButton("Ver PIN de emergencia", null)
            .setNegativeButton("Cancelar", null)
            .create()

        dialog.show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = false

        etMotivo.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled =
                    (s?.trim()?.length ?: 0) >= 10
            }
        })

        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val motivo = etMotivo.text?.toString()?.trim() ?: ""
            if (motivo.length >= 10) {
                viewModel.usarDesbloqueoEmergencia(packageName)
                dialog.dismiss()
                mostrarPinEmergencia()
            }
        }
    }

    /**
     * Paso 2: muestra el PIN de emergencia.
     * La app sigue bloqueada — el usuario debe ingresar este PIN en el overlay.
     */
    private fun mostrarPinEmergencia() {
        val pin = viewModel.pin.value ?: ""

        AlertDialog.Builder(requireContext())
            .setTitle("PIN de emergencia")
            .setMessage("Su pin de desbloqueo de emergencia es el siguiente: $pin\n\nIngresá este PIN cuando la app te lo solicite. Si no lo ingresás, la app seguirá bloqueada.")
            .setPositiveButton("Entendido") { _, _ ->
                val navOptions = NavOptions.Builder()
                    .setPopUpTo(R.id.appSelectorFragment, inclusive = true)
                    .build()
                findNavController().navigate(R.id.appSelectorFragment, null, navOptions)
            }
            .setCancelable(false)
            .show()
    }

    override fun onResume() {
        super.onResume()
        // Si el bloqueo fue cancelado externamente (PIN ingresado en el overlay),
        // volver al inicio en lugar de seguir mostrando el timer.
        if (packageName.isNotEmpty() && !LockPreferences(requireContext()).isPackageLocked(packageName)) {
            val timerTerminado = viewModel.timerTerminado.value ?: false
            if (!timerTerminado) {
                val navOptions = NavOptions.Builder()
                    .setPopUpTo(R.id.appSelectorFragment, inclusive = true)
                    .build()
                findNavController().navigate(R.id.appSelectorFragment, null, navOptions)
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
