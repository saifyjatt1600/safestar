package com.example.safestarr.adapeters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.example.safestarr.R
import com.example.safestarr.dataModel.MyUnsafeLocation

class UnsafeLocationAdapter(
    private val items: List<MyUnsafeLocation>,
    private val onItemClick: (MyUnsafeLocation) -> Unit
) : RecyclerView.Adapter<UnsafeLocationAdapter.ViewHolder>() {

    class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val imageView: ImageView = itemView.findViewById(R.id.ivImage)
        val locationName: TextView = itemView.findViewById(R.id.locationName)
        val category: TextView = itemView.findViewById(R.id.category)
        val address: TextView = itemView.findViewById(R.id.address)
        val ivCategory: ImageView = itemView.findViewById(R.id.ivCategory)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_myunsafe_locations, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val loc = items[position]
        holder.locationName.text = loc.title
        holder.category.text = loc.category
        holder.address.text = loc.address

        Glide.with(holder.itemView.context)
            .load(loc.imageURLs.firstOrNull())
            .placeholder(R.drawable.profile_placeholder)
            .into(holder.imageView)
        val matched = com.example.safestarr.utils.CategoryData.getCategories()
            .find { it.name.equals(loc.category, true) }
        holder.ivCategory.setImageResource(matched?.imageResId ?: 0)

        holder.itemView.setOnClickListener { onItemClick(loc) }
    }

    override fun getItemCount() = items.size
}