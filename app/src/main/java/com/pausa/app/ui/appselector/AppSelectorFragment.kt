package com.pausa.app.ui.appselector

import android.os.Bundle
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

/**
 * Pantalla 1 — Selección de la app a bloquear.
 */
class AppSelectorFragment : Fragment() {

    private var _binding: FragmentAppSelectorBinding? = null
    private val binding get() = _binding!!

    private val viewModel: AppSelectorViewModel by viewModels()
    private lateinit var adapter: AppAdapter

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
        configurarObservadores()
        configurarBotones()
    }

    private fun configurarRecyclerView() {
        adapter = AppAdapter { app -> navegarASeleccionTiempo(app) }
        binding.rvApps.layoutManager = LinearLayoutManager(requireContext())
        binding.rvApps.adapter = adapter
    }

    private fun configurarObservadores() {
        viewModel.displayedApps.observe(viewLifecycleOwner) { apps ->
            adapter.submitList(apps)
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

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
