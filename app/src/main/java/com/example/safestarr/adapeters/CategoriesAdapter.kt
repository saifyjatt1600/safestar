package com.example.safestarr.adapeters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.safestarr.R
import com.example.safestarr.dataModel.MyUnsafeLocation
import com.example.safestarr.utils.CategoryData

class CategoriesAdapter(
    private val locationList: List<MyUnsafeLocation>
) : RecyclerView.Adapter<CategoriesAdapter.ViewHolder>() {

    class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val imageCategories: ImageView = itemView.findViewById(R.id.imageCategories)
        val locationName: TextView = itemView.findViewById(R.id.locationName)
        val distance: TextView = itemView.findViewById(R.id.distance)
        val locationDetails: TextView = itemView.findViewById(R.id.locationDetails)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_rv_categories, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val location = locationList[position]

        // Set location name and details
        holder.locationName.text = location.title
        holder.locationDetails.text = location.address
        holder.distance.text = location.distance

        // Set category image based on CategoryData
        val category = CategoryData.getCategories().find { it.name == location.category }
        category?.imageResId?.let { holder.imageCategories.setImageResource(it) }
    }

    override fun getItemCount(): Int = locationList.size
}