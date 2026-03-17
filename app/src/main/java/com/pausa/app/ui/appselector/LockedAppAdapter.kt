package com.pausa.app.ui.appselector

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.pausa.app.databinding.ItemLockedAppBinding
import com.pausa.app.model.LockedAppInfo

class LockedAppAdapter(
    private val onAppClick: (LockedAppInfo) -> Unit
) : ListAdapter<LockedAppInfo, LockedAppAdapter.VH>(DIFF) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemLockedAppBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return VH(binding)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        holder.bind(getItem(position), onAppClick)
    }

    /** Refresca los tiempos sin recargar la lista completa desde disco */
    fun tickTimers() {
        val count = itemCount
        if (count > 0) notifyItemRangeChanged(0, count, PAYLOAD_TICK)
    }

    class VH(private val binding: ItemLockedAppBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: LockedAppInfo, onClick: (LockedAppInfo) -> Unit) {
            binding.tvLockedAppName.text = item.appName
            item.icon?.let { binding.ivLockedAppIcon.setImageDrawable(it) }
            actualizarTiempo(item)
            binding.root.setOnClickListener { onClick(item) }
        }

        fun actualizarTiempo(item: LockedAppInfo) {
            val remaining = item.remainingMs
            val min = remaining / 60_000
            val seg = (remaining % 60_000) / 1_000
            binding.tvLockedAppTime.text = "%02d:%02d restantes".format(min, seg)
        }
    }

    override fun onBindViewHolder(holder: VH, position: Int, payloads: List<Any>) {
        if (payloads.contains(PAYLOAD_TICK)) {
            holder.actualizarTiempo(getItem(position))
        } else {
            super.onBindViewHolder(holder, position, payloads)
        }
    }

    companion object {
        private const val PAYLOAD_TICK = "tick"

        private val DIFF = object : DiffUtil.ItemCallback<LockedAppInfo>() {
            override fun areItemsTheSame(old: LockedAppInfo, new: LockedAppInfo) =
                old.packageName == new.packageName
            override fun areContentsTheSame(old: LockedAppInfo, new: LockedAppInfo) =
                old.packageName == new.packageName &&
                old.startTimeMs == new.startTimeMs &&
                old.durationMs == new.durationMs
        }
    }
}
