package com.pausa.app.ui.activelock

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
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
import com.pausa.app.databinding.FragmentActiveLockBinding
import java.util.Locale

/**
 * Pantalla 3 — Bloqueo activo.
 * Estado A (timer activo): candado, countdown, botón de emergencia.
 * Estado B (timer terminado): revelación animada del PIN de desbloqueo.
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
        configurarTitulo()
        configurarObservadores()
        // El ViewModel ignora llamadas posteriores a la primera (flag yaInicializado)
        viewModel.iniciarBloqueo(packageName, durationMillis)
        configurarBotones()
    }

    private fun configurarTitulo() {
        binding.tvTituloBloqueo.text = "$appName bloqueada"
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
            // Formato visual: "X · X · X · X"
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
        val progreso = if (durationMillis > 0) {
            ((msRestantes.toFloat() / durationMillis.toFloat()) * 100).toInt().coerceIn(0, 100)
        } else 0
        binding.progressCuentaRegresiva.progress = progreso
    }

    /**
     * Transición animada Estado A → Estado B:
     * fade out del candado/countdown, fade in + scale up del PIN.
     */
    private fun transicionarAEstadoB() {
        val fadeOutCandado =
            ObjectAnimator.ofFloat(binding.ivCandado, View.ALPHA, 1f, 0f).setDuration(300)
        val fadeOutCountdown =
            ObjectAnimator.ofFloat(binding.layoutCountdown, View.ALPHA, 1f, 0f).setDuration(300)
        val fadeOutEmergencia =
            ObjectAnimator.ofFloat(binding.btnEmergencia, View.ALPHA, 1f, 0f).setDuration(300)

        binding.cardPin.alpha = 0f
        binding.cardPin.scaleX = 0.8f
        binding.cardPin.scaleY = 0.8f
        binding.cardPin.visibility = View.VISIBLE

        val fadeInPin =
            ObjectAnimator.ofFloat(binding.cardPin, View.ALPHA, 0f, 1f).apply {
                duration = 400; startDelay = 300
            }
        val scaleXPin =
            ObjectAnimator.ofFloat(binding.cardPin, View.SCALE_X, 0.8f, 1f).apply {
                duration = 400; startDelay = 300
            }
        val scaleYPin =
            ObjectAnimator.ofFloat(binding.cardPin, View.SCALE_Y, 0.8f, 1f).apply {
                duration = 400; startDelay = 300
            }

        AnimatorSet().apply {
            playTogether(
                fadeOutCandado, fadeOutCountdown, fadeOutEmergencia,
                fadeInPin, scaleXPin, scaleYPin
            )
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

        // "Listo" navega a inicio limpiando el backstack
        binding.btnListo.setOnClickListener {
            val navOptions = NavOptions.Builder()
                .setPopUpTo(R.id.appSelectorFragment, inclusive = true)
                .build()
            findNavController().navigate(R.id.appSelectorFragment, null, navOptions)
        }
    }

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
            .setMessage("Te quedan $usosLeft de 2 usos hoy. ¿Cuál es el motivo?")
            .setView(etMotivo)
            .setPositiveButton("Desbloquear", null)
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
                viewModel.usarDesbloqueoEmergencia(packageName, durationMillis)
                dialog.dismiss()
                // TODO: FASE 2 — aquí se lanzaría la app bloqueada con Intent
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
