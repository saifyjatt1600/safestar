package com.example.safestarr.dialogs

import android.app.ActionBar
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.LayoutInflater
import com.example.safestarr.databinding.DialogRemoveLocationBinding

class DialogRemoveWork(
    context: Context,
    private val locationType: String,
    private val onDeleteConfirmed: () -> Unit
) : Dialog(context) {

    init {
        val binding = DialogRemoveLocationBinding.inflate(LayoutInflater.from(context))
        setCancelable(false)
        setContentView(binding.root)

        window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        window?.setLayout(
            ActionBar.LayoutParams.MATCH_PARENT,
            ActionBar.LayoutParams.WRAP_CONTENT
        )

        binding.tvTitle.text = when (locationType) {
            "HOME" -> "Remove Home Location"
            "WORK" -> "Remove Work Location"
            else -> "Remove Location"
        }

        binding.tvBlock2.text = "Are you sure you want to remove this location?"

        binding.cancelBtn.setOnClickListener {
            dismiss()
        }

        binding.yesBtn.setOnClickListener {
            dismiss()
            onDeleteConfirmed()
        }
    }
}