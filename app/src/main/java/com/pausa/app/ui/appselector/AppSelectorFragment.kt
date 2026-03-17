package com.pausa.app.ui.appselector

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.pausa.app.R
import com.pausa.app.databinding.FragmentAppSelectorBinding
import com.pausa.app.model.AppInfo
import com.pausa.app.model.LockedAppInfo

/**
 * Pantalla 1 — Selección de la app a bloquear.
 * Muestra en la parte superior las apps actualmente bloqueadas con timer en vivo.
 * Tocar una app bloqueada lleva directo a su pantalla de bloqueo activo.
 */
class AppSelectorFragment : Fragment() {

    private var _binding: FragmentAppSelectorBinding? = null
    private val binding get() = _binding!!

    private val viewModel: AppSelectorViewModel by viewModels()
    private lateinit var adapter: AppAdapter
    private lateinit var lockedAppAdapter: LockedAppAdapter

    private val timerHandler = Handler(Looper.getMainLooper())
    private val timerRunnable = object : Runnable {
        override fun run() {
            val locked = viewModel.lockedApps.value ?: return
            // Filtrar expiradas y actualizar
            val activas = locked.filter { it.isActive }
            if (activas.size != locked.size) {
                // Alguna expiró — recarga desde disco para limpiar la lista
                viewModel.refreshLockedApps()
            } else {
                // Solo hacer tick del timer en los items visibles
                lockedAppAdapter.tickTimers()
            }
            if (activas.isNotEmpty()) {
                timerHandler.postDelayed(this, 1_000)
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAppSelectorBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        configurarRecyclerView()
        configurarLockedApps()
        configurarObservadores()
        configurarBotones()
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshLockedApps()
    }

    override fun onPause() {
        super.onPause()
        timerHandler.removeCallbacks(timerRunnable)
    }

    private fun configurarRecyclerView() {
        adapter = AppAdapter { app -> navegarASeleccionTiempo(app) }
        binding.rvApps.layoutManager = LinearLayoutManager(requireContext())
        binding.rvApps.adapter = adapter
    }

    private fun configurarLockedApps() {
        lockedAppAdapter = LockedAppAdapter { lockedApp -> navegarABloqueoActivo(lockedApp) }
        binding.rvLockedApps.layoutManager = LinearLayoutManager(requireContext())
        binding.rvLockedApps.adapter = lockedAppAdapter
    }

    private fun configurarObservadores() {
        viewModel.displayedApps.observe(viewLifecycleOwner) { apps ->
            adapter.submitList(apps)
        }

        viewModel.lockedApps.observe(viewLifecycleOwner) { locked ->
            timerHandler.removeCallbacks(timerRunnable)
            if (locked.isNullOrEmpty()) {
                binding.sectionAppsLocked.visibility = View.GONE
            } else {
                binding.sectionAppsLocked.visibility = View.VISIBLE
                lockedAppAdapter.submitList(locked)
                timerHandler.postDelayed(timerRunnable, 1_000)
            }
        }
    }

    private fun configurarBotones() {
        binding.btnBuscarOtras.setOnClickListener {
            binding.rvApps.smoothScrollToPosition(0)
        }
    }

    private fun navegarASeleccionTiempo(app: AppInfo) {
        val args = bundleOf(
            "packageName" to app.packageName,
            "appName" to app.appName
        )
        findNavController().navigate(R.id.action_appSelector_to_timeSelector, args)
    }

    private fun navegarABloqueoActivo(lockedApp: LockedAppInfo) {
        val args = bundleOf(
            "packageName" to lockedApp.packageName,
            "appName" to lockedApp.appName,
            "durationMillis" to lockedApp.durationMs
        )
        findNavController().navigate(R.id.action_appSelector_to_activeLock, args)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        timerHandler.removeCallbacks(timerRunnable)
        _binding = null
    }
}
