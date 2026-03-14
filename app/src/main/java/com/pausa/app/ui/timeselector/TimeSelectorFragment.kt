package com.pausa.app.ui.timeselector

import android.content.pm.PackageManager
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.pausa.app.R
import com.pausa.app.databinding.FragmentTimeSelectorBinding

/**
 * Pantalla 2 — Selección del tiempo de bloqueo.
 * Recibe packageName y appName vía arguments Bundle.
 */
class TimeSelectorFragment : Fragment() {

    private var _binding: FragmentTimeSelectorBinding? = null
    private val binding get() = _binding!!

    private val packageName: String by lazy { arguments?.getString("packageName") ?: "" }
    private val appName: String by lazy { arguments?.getString("appName") ?: "" }

    private var duracionSeleccionadaMs: Long = -1L

    companion object {
        // TODO: reemplazar por tiempos reales en producción
        private const val DURACION_TEST_MS = 60_000L // 1 minuto (modo testing)

        // Tiempos reales de producción
        private const val DURACION_15_MIN_MS = 900_000L
        private const val DURACION_30_MIN_MS = 1_800_000L
        private const val DURACION_1_HORA_MS = 3_600_000L
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentTimeSelectorBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        configurarHeader()
        configurarCards()
        configurarBotonBloquear()
    }

    private fun configurarHeader() {
        binding.tvAppName.text = appName
        try {
            val icon = requireContext().packageManager.getApplicationIcon(packageName)
            binding.ivAppIcon.setImageDrawable(icon)
        } catch (e: PackageManager.NameNotFoundException) {
            // Si no se encuentra el ícono se mantiene el placeholder
        }
    }

    private fun configurarCards() {
        val cards = listOf(
            binding.card15Min to DURACION_15_MIN_MS,
            binding.card30Min to DURACION_30_MIN_MS,
            binding.card1Hora to DURACION_1_HORA_MS,
            // SOLO TESTING, REMOVER EN PRODUCCIÓN
            binding.cardTest1Min to DURACION_TEST_MS
        )
        cards.forEach { (card, duracion) ->
            card.setOnClickListener {
                duracionSeleccionadaMs = duracion
                actualizarEstadoVisual()
                binding.btnBloquear.isEnabled = true
            }
        }
    }

    private fun actualizarEstadoVisual() {
        val opciones = mapOf(
            binding.card15Min to Pair(binding.tv15Min, DURACION_15_MIN_MS),
            binding.card30Min to Pair(binding.tv30Min, DURACION_30_MIN_MS),
            binding.card1Hora to Pair(binding.tv1Hora, DURACION_1_HORA_MS),
            // SOLO TESTING, REMOVER EN PRODUCCIÓN
            binding.cardTest1Min to Pair(binding.tvTest1Min, DURACION_TEST_MS)
        )
        opciones.forEach { (card, tvYDuracion) ->
            val (tv, duracion) = tvYDuracion
            val seleccionada = duracion == duracionSeleccionadaMs
            if (seleccionada) {
                card.setCardBackgroundColor(
                    ContextCompat.getColor(requireContext(), R.color.black_accent)
                )
                card.strokeWidth = 0
                tv.setTextColor(ContextCompat.getColor(requireContext(), android.R.color.white))
            } else {
                card.setCardBackgroundColor(
                    ContextCompat.getColor(requireContext(), R.color.surface)
                )
                card.strokeWidth = resources.getDimensionPixelSize(R.dimen.card_stroke_width)
                tv.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary))
            }
        }
    }

    private fun configurarBotonBloquear() {
        // Botón siempre visible y habilitado; valida que haya selección al tocar
        binding.btnBloquear.setOnClickListener {
            if (duracionSeleccionadaMs <= 0) {
                Toast.makeText(
                    requireContext(),
                    "Seleccioná un tiempo antes de bloquear",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }
            val args = bundleOf(
                "packageName" to packageName,
                "appName" to appName,
                "durationMillis" to duracionSeleccionadaMs
            )
            findNavController().navigate(R.id.action_timeSelector_to_activeLock, args)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
