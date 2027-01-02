package com.unreal.stromort.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.unreal.stromort.databinding.ItemCitySuggestionBinding
import com.unreal.stromort.domain.model.CitySuggestion

class CitySuggestionAdapter(
    private val onSuggestionClick: (CitySuggestion) -> Unit
) : ListAdapter<CitySuggestion, CitySuggestionAdapter.SuggestionViewHolder>(SuggestionDiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SuggestionViewHolder {
        val binding = ItemCitySuggestionBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return SuggestionViewHolder(binding)
    }

    override fun onBindViewHolder(holder: SuggestionViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class SuggestionViewHolder(
        private val binding: ItemCitySuggestionBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(suggestion: CitySuggestion) {
            binding.tvSuggestionPrimary.text = suggestion.primaryText
            binding.tvSuggestionSecondary.text = suggestion.secondaryText
            binding.tvSuggestionSecondary.visibility =
                if (suggestion.secondaryText.isNullOrBlank()) {
                    android.view.View.GONE
                } else {
                    android.view.View.VISIBLE
                }
            binding.root.setOnClickListener { onSuggestionClick(suggestion) }
        }
    }

    companion object SuggestionDiffCallback : DiffUtil.ItemCallback<CitySuggestion>() {
        override fun areItemsTheSame(oldItem: CitySuggestion, newItem: CitySuggestion): Boolean =
            oldItem.primaryText == newItem.primaryText &&
                oldItem.secondaryText == newItem.secondaryText &&
                oldItem.latitude == newItem.latitude &&
                oldItem.longitude == newItem.longitude

        override fun areContentsTheSame(oldItem: CitySuggestion, newItem: CitySuggestion): Boolean =
            oldItem == newItem
    }
}
