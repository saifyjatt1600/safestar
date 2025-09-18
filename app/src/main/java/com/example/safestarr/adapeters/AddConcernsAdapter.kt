package com.example.safestarr.adapeters

import android.graphics.Color
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.example.safestarr.R
import com.example.safestarr.databinding.ItemChipBinding

class AddConcernsAdapter(
    private val items: List<String>,
    private val preSelected: List<String> = emptyList(),
    private val onItemSelected: (List<String>) -> Unit
) : RecyclerView.Adapter<AddConcernsAdapter.ViewHolder>() {

    private val selectedConcerns = preSelected.toMutableList()

    inner class ViewHolder(private val binding: ItemChipBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(item: String) {
            val isSelected = selectedConcerns.contains(item)

            binding.concernsBtn.text = item
            binding.concernsBtn.setBackgroundResource(
                if (isSelected) R.drawable.chip_selected else R.drawable.chip_unselected
            )
            binding.concernsBtn.setTextColor(
                if (isSelected) Color.WHITE else ContextCompat.getColor(
                    binding.root.context,
                    R.color.buttonText
                )
            )

            binding.concernsBtn.setOnClickListener {
                if (selectedConcerns.contains(item)) {
                    selectedConcerns.remove(item)
                } else {
                    selectedConcerns.add(item)
                }
                notifyItemChanged(adapterPosition)
                onItemSelected(selectedConcerns)
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemChipBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    fun getSelectedConcerns(): List<String> {
        return selectedConcerns
    }
}