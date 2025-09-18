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

class SuspiciousActivityAdapter(
    private val activities: MutableList<MyUnsafeLocation>,
    private val onItemClick: (MyUnsafeLocation) -> Unit
) : RecyclerView.Adapter<SuspiciousActivityAdapter.ViewHolder>() {

    class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val imageView: ImageView = itemView.findViewById(R.id.ivImage)
        val locationName: TextView = itemView.findViewById(R.id.locationName)
        val category: TextView = itemView.findViewById(R.id.category)
        val address: TextView = itemView.findViewById(R.id.address)
        val ivCategory: ImageView = itemView.findViewById(R.id.ivCategory)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_suspicious_activity, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val activity = activities[position]

        holder.locationName.text = activity.title
        holder.category.text = activity.category
        holder.address.text = activity.address

        val imageUrl = activity.imageURLs.firstOrNull()
        Glide.with(holder.itemView.context)
            .load(imageUrl)
            .placeholder(R.drawable.profile_placeholder)
            .error(R.drawable.ic_profile_place)
            .into(holder.imageView)

        val matched = com.example.safestarr.utils.CategoryData.getCategories()
            .find { it.name.equals(activity.category, true) }
        holder.ivCategory.setImageResource(matched?.imageResId ?: 0)

        holder.itemView.setOnClickListener { onItemClick(activity) }
    }

    override fun getItemCount() = activities.size
}