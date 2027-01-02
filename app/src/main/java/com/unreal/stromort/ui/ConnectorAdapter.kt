package com.unreal.stromort.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.color.MaterialColors
import com.unreal.stromort.R
import com.unreal.stromort.databinding.ItemConnectorBinding
import com.unreal.stromort.domain.model.Connector
import java.util.Locale

class ConnectorAdapter : ListAdapter<Connector, ConnectorAdapter.ConnectorViewHolder>(
    ConnectorDiffCallback
) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ConnectorViewHolder {
        val binding = ItemConnectorBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ConnectorViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ConnectorViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ConnectorViewHolder(
        private val binding: ItemConnectorBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(connector: Connector) {
            val context = binding.root.context
            binding.tvConnectorType.text = connector.typeName

            val powerText = connector.powerKw?.let { kw ->
                if (kw % 1.0 == 0.0) {
                    "${kw.toInt()} kW"
                } else {
                    String.format(Locale.US, "%.1f kW", kw)
                }
            } ?: context.getString(R.string.connector_power_unknown)
            val quantityText = context.getString(R.string.connector_quantity, connector.quantity)
            binding.tvConnectorMeta.text = "$powerText • $quantityText"

            val operational = connector.isOperational
            binding.tvConnectorStatus.text = context.getString(
                if (operational) R.string.operational else R.string.unavailable
            )
            binding.tvConnectorStatus.setBackgroundResource(
                if (operational) {
                    R.drawable.bg_status_operational
                } else {
                    R.drawable.bg_status_unavailable
                }
            )
            val textColorAttr = if (operational) {
                com.google.android.material.R.attr.colorOnPrimaryContainer
            } else {
                com.google.android.material.R.attr.colorOnErrorContainer
            }
            binding.tvConnectorStatus.setTextColor(
                MaterialColors.getColor(binding.tvConnectorStatus, textColorAttr)
            )
        }
    }

    companion object ConnectorDiffCallback : DiffUtil.ItemCallback<Connector>() {
        override fun areItemsTheSame(oldItem: Connector, newItem: Connector): Boolean =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: Connector, newItem: Connector): Boolean =
            oldItem == newItem
    }
}
