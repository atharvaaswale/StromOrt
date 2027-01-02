package com.unreal.stromort.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.unreal.stromort.databinding.ItemStationBinding
import com.unreal.stromort.domain.model.Station
import java.util.Locale

class StationAdapter(
    private val onStationClick: (Station) -> Unit,
    private val onDirectionsClick: ((Station) -> Unit)? = null
) : ListAdapter<Station, StationAdapter.StationViewHolder>(StationDiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): StationViewHolder {
        val binding = ItemStationBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return StationViewHolder(binding)
    }

    override fun onBindViewHolder(holder: StationViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class StationViewHolder(
        private val binding: ItemStationBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(station: Station) {
            binding.tvStationName.text = station.name
            binding.tvStatus.text = if (station.isOperational) "Operational" else station.statusText

            val distancePart = station.distanceKm?.let {
                String.format(Locale.US, "%.1f km", it)
            }
            val plugCount = station.totalsConnectorQuantity().takeIf { it > 0 }
                ?.let { "$it pts" }
            val powerPart = station.maxPowerKw.takeIf { it > 0.0 }?.let {
                "up to ${it.toInt()} kW"
            }

            binding.tvStationMeta.text = listOfNotNull(distancePart, plugCount, powerPart)
                .joinToString(" • ")
                .ifBlank { station.address }

            binding.root.setOnClickListener { onStationClick(station) }

            val directionsCallback = onDirectionsClick
            binding.btnDirections.isVisible = directionsCallback != null
            if (directionsCallback != null) {
                binding.btnDirections.setOnClickListener { directionsCallback(station) }
            } else {
                binding.btnDirections.setOnClickListener(null)
            }
        }

        private fun Station.totalsConnectorQuantity(): Int =
            connectors.sumOf { it.quantity }
    }

    companion object StationDiffCallback : DiffUtil.ItemCallback<Station>() {
        override fun areItemsTheSame(oldItem: Station, newItem: Station): Boolean =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: Station, newItem: Station): Boolean =
            oldItem == newItem
    }
}
