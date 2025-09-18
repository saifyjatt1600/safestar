package com.example.safestarr.adapeters

import android.location.Location
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.safestarr.databinding.ItemSuggestionsBinding
import com.mapbox.geojson.Point

data class Suggestion(
    val id: String,
    val name: String,
    val formattedAddress: String,
    val point: Point
)

class SuggestionAdapter(
    private val currentLocationProvider: () -> Location?,
    private val onItemClick: (Suggestion) -> Unit
) : ListAdapter<Suggestion, SuggestionAdapter.ViewHolder>(SuggestionDiffCallback()) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemSuggestionsBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val suggestion = getItem(position)
        holder.bind(suggestion)
    }

    inner class ViewHolder(private val binding: ItemSuggestionsBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(suggestion: Suggestion) {
            binding.locationName.text = suggestion.name
            binding.locationDetails.text = suggestion.formattedAddress
            binding.distance.text = calculateDistance(suggestion)

            binding.root.setOnClickListener {
                onItemClick(suggestion)
            }
        }

        private fun calculateDistance(suggestion: Suggestion): String {
            val currentLocation = currentLocationProvider() ?: return "N/A"
            val targetLocation = Location("").apply {
                latitude = suggestion.point.latitude()
                longitude = suggestion.point.longitude()
            }
            val distanceInMeters = currentLocation.distanceTo(targetLocation) / 1000
            return "${String.format("%.1f", distanceInMeters)}km"
        }
    }

    class SuggestionDiffCallback : DiffUtil.ItemCallback<Suggestion>() {
        override fun areItemsTheSame(oldItem: Suggestion, newItem: Suggestion): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: Suggestion, newItem: Suggestion): Boolean {
            return oldItem == newItem
        }
    }
}