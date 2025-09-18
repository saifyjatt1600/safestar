package com.example.safestarr.dialogs

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.LayoutInflater
import com.example.safestarr.databinding.DialogDeleteNotificationBinding

class DialogDeleteNotification(
    context: Context,
    private val onDeleteConfirmed: () -> Unit
) : Dialog(context) {

    init {
        val binding = DialogDeleteNotificationBinding.inflate(LayoutInflater.from(context))
        setCancelable(true)
        setContentView(binding.root)

        // Set dialog window properties
        window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        window?.setLayout(
            android.app.ActionBar.LayoutParams.MATCH_PARENT,
            android.app.ActionBar.LayoutParams.WRAP_CONTENT
        )
        window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)

        // Set up button listeners
        binding.yesBtn.setOnClickListener {
            onDeleteConfirmed()
            dismiss()
        }

        binding.cancelBtn.setOnClickListener {
            dismiss()
        }
    }
}