package com.example.safestarr.adapeters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.example.safestarr.R

class UnsafeImagesAdapter(
    private val images: MutableList<String>,
    private val onRemoveClick: (Int) -> Unit
) : RecyclerView.Adapter<UnsafeImagesAdapter.ImageViewHolder>() {

    inner class ImageViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val ivImage: ImageView = itemView.findViewById(R.id.iv_multi)
        val ivCancel: ImageView = itemView.findViewById(R.id.iv_cencel)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ImageViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_add_image, parent, false)
        return ImageViewHolder(view)
    }

    override fun onBindViewHolder(holder: ImageViewHolder, position: Int) {
        val url = images[position]
        Glide.with(holder.itemView.context)
            .load(url)
            .placeholder(R.drawable.picture)
            .into(holder.ivImage)

        holder.ivCancel.setOnClickListener {
            onRemoveClick(position)
            images.removeAt(position)
            notifyItemRemoved(position)
        }
    }

    override fun getItemCount(): Int {
        return if (images.size > 10) 10 else images.size
    }

    fun updateList(newImages: List<String>) {
        images.clear()
        if (newImages.size > 10) {
            images.addAll(newImages.take(10))
        } else {
            images.addAll(newImages)
        }
        notifyDataSetChanged()
    }
}
