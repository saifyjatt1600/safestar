package com.example.safestarr.adapeters

import android.annotation.SuppressLint
import android.net.Uri
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.Toast
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.bitmap.CenterCrop
import com.bumptech.glide.load.resource.bitmap.RoundedCorners
import com.example.safestarr.databinding.ItemGalleryImageBinding
import jp.wasabeef.glide.transformations.BlurTransformation

class GalleryImageAdapter(
    private val imageUris: List<Uri>,
    private val selectedImageUris: MutableList<Uri>,
    private val maxImages: Int,
    private val onImageSelected: (Uri, Boolean) -> Unit
) : RecyclerView.Adapter<GalleryImageAdapter.GalleryImageViewHolder>() {

    inner class GalleryImageViewHolder(private val binding: ItemGalleryImageBinding) :
        RecyclerView.ViewHolder(binding.root) {

        @SuppressLint("CheckResult")
        fun bind(uri: Uri) {
            val isSelected = selectedImageUris.contains(uri)
            val shouldBlur = selectedImageUris.size >= maxImages && !isSelected

            // Load image with conditional blur
            val glideRequest = Glide.with(binding.imageView.context)
                .load(uri)
                .transform(CenterCrop(), RoundedCorners(8))

            if (shouldBlur) {
                glideRequest.transform(
                    CenterCrop(),
                    RoundedCorners(8),
                    BlurTransformation(25, 3)
                )
            }

            glideRequest.into(binding.imageView)

            // Set checkbox state without triggering listener
            binding.checkbox.setOnCheckedChangeListener(null)
            binding.checkbox.isChecked = isSelected
            binding.checkbox.isEnabled = !shouldBlur

            // Set click listener for the entire item
            binding.root.setOnClickListener {
                handleImageClick(uri, isSelected, shouldBlur)
            }

            // Set checkbox click listener
            binding.checkbox.setOnCheckedChangeListener { _, isChecked ->
                if (isChecked != isSelected) {
                    handleImageClick(uri, isSelected, shouldBlur)
                }
            }

            // Visual feedback for disabled items
            binding.root.alpha = if (shouldBlur) 0.5f else 1.0f
        }

        private fun handleImageClick(uri: Uri, isSelected: Boolean, shouldBlur: Boolean) {
            when {
                // If image is selected, allow unselection
                isSelected -> {
                    onImageSelected(uri, false)
                    notifyDataSetChanged() // Refresh all items to remove blur if needed
                }
                // If image is not selected and not blurred, allow selection
                !shouldBlur && selectedImageUris.size < maxImages -> {
                    onImageSelected(uri, true)
                    // If we've reached the limit, refresh all items to apply blur
                    if (selectedImageUris.size >= maxImages) {
                        notifyDataSetChanged()
                    } else {
                        // Just update this item
                        notifyItemChanged(adapterPosition)
                    }
                }
                // If blurred or limit reached, show toast
                else -> {
                    Toast.makeText(
                        binding.imageView.context,
                        "Maximum $maxImages images allowed",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): GalleryImageViewHolder {
        val binding = ItemGalleryImageBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return GalleryImageViewHolder(binding)
    }

    override fun onBindViewHolder(holder: GalleryImageViewHolder, position: Int) {
        holder.bind(imageUris[position])
    }

    override fun getItemCount(): Int = imageUris.size

    // Helper method to refresh adapter when selection changes externally
    fun refreshSelection() {
        notifyDataSetChanged()
    }
}