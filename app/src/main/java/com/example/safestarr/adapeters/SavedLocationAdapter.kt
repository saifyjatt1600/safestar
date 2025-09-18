package com.example.safestarr.adapeters

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.safestarr.R
import com.example.safestarr.dataModel.SearchedAndSavedLocation
import com.example.safestarr.databinding.ItemFavoriteLocationsBinding

class SavedLocationAdapter(
    private var locations: MutableList<SearchedAndSavedLocation>,
    private val onItemClick: (SearchedAndSavedLocation) -> Unit
) : RecyclerView.Adapter<SavedLocationAdapter.ViewHolder>() {

    inner class ViewHolder(private val binding: ItemFavoriteLocationsBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(location: SearchedAndSavedLocation) {
            binding.locationName.text = location.name.takeIf { it.isNotBlank() } ?: "Unnamed Location"
            binding.locationDetails.text = location.formattedAddress.takeIf { it.isNotBlank() } ?: "No Address"
            binding.distance.text = location.distance ?: "N/A"
            binding.image.setImageResource(
                when (location.type) {
                    "work" -> R.drawable.work_location
                    "saved" -> R.drawable.favourite
                    else -> R.drawable.favourite // Default to favourite for any other type
                }
            )
            binding.root.setOnClickListener { onItemClick(location) }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemFavoriteLocationsBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(locations[position])
    }

    override fun getItemCount(): Int {
        return locations.size
    }

    fun updateLocations(newLocations: List<SearchedAndSavedLocation>) {
        locations.clear()
        locations.addAll(newLocations)
        notifyDataSetChanged()
    }
}