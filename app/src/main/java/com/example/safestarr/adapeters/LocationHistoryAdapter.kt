package com.example.safestarr.adapeters

import android.location.Location
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import com.example.safestarr.R
import com.example.safestarr.dataModel.SearchedAndSavedLocation
import java.text.DecimalFormat

class LocationHistoryAdapter(
    private val currentLocationProvider: () -> Location?,
    private val onItemClick: (SearchedAndSavedLocation) -> Unit,
    private val onItemLongClick: (SearchedAndSavedLocation) -> Unit
) : RecyclerView.Adapter<LocationHistoryAdapter.ViewHolder>() {

    private var locations: List<SearchedAndSavedLocation> = emptyList()

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val locationName: TextView = view.findViewById(R.id.locationName)
        val locationDetails: TextView = view.findViewById(R.id.locationDetails)
        val distance: TextView = view.findViewById(R.id.distance)

        fun bind(
            location: SearchedAndSavedLocation,
            currentLocation: Location?,
            onItemClick: (SearchedAndSavedLocation) -> Unit,
            onItemLongClick: (SearchedAndSavedLocation) -> Unit
        ) {
            locationName.text = location.name
            locationDetails.text = location.formattedAddress

            val currentLocStr = if (currentLocation != null) "lat=${currentLocation.latitude}, lon=${currentLocation.longitude}" else "null"
            Log.d("LocationHistoryAdapter", "Binding ${location.name}: currentLocation=$currentLocStr, coordinates=${location.coordinates}")

            if (currentLocation != null && location.coordinates != null) {
                val historyLocation = Location("").apply {
                    latitude = location.coordinates!!.latitude
                    longitude = location.coordinates!!.longitude
                }
                val distanceMeters = currentLocation.distanceTo(historyLocation)
                val distanceKm = distanceMeters / 1000f
                val decimalFormat = DecimalFormat("#.#")
                distance.text = "${decimalFormat.format(distanceKm)} km"
                Log.d("LocationHistoryAdapter", "Distance to ${location.name}: ${distanceKm} km")
            } else {
                distance.text = "N/A"
                Log.w("LocationHistoryAdapter", "Cannot calculate distance for ${location.name}: currentLocation=$currentLocStr, coordinates=${location.coordinates}")
            }

            itemView.setOnClickListener {
                onItemClick(location)
            }
            itemView.setOnLongClickListener {
                onItemLongClick(location)
                true
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_history_work, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(locations[position], currentLocationProvider(), onItemClick, onItemLongClick)
    }

    override fun getItemCount(): Int = locations.size

    fun submitList(newLocations: List<SearchedAndSavedLocation>) {
        val diffCallback = LocationDiffCallback(locations, newLocations)
        val diffResult = DiffUtil.calculateDiff(diffCallback)
        locations = newLocations
        diffResult.dispatchUpdatesTo(this)
    }

    private class LocationDiffCallback(
        private val oldList: List<SearchedAndSavedLocation>,
        private val newList: List<SearchedAndSavedLocation>
    ) : DiffUtil.Callback() {
        override fun getOldListSize(): Int = oldList.size
        override fun getNewListSize(): Int = newList.size

        override fun areItemsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean {
            return oldList[oldItemPosition].Id == newList[newItemPosition].Id
        }

        override fun areContentsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean {
            return oldList[oldItemPosition] == newList[newItemPosition]
        }
    }
}