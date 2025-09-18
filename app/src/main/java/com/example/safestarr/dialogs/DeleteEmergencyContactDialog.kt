package com.example.safestarr.dialogs

import android.app.ActionBar
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.LayoutInflater
import com.example.safestarr.databinding.DeleteEmergencyContactBinding

class DeleteEmergencyContactDialog(
    context: Context,
    private val onDeleteConfirmed: () -> Unit
) : Dialog(context) {

    init {
        val binding = DeleteEmergencyContactBinding.inflate(LayoutInflater.from(context))
        setCancelable(false)
        setContentView(binding.root)

        window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        window?.setLayout(
            ActionBar.LayoutParams.MATCH_PARENT,
            ActionBar.LayoutParams.WRAP_CONTENT
        )

        binding.cancelBtn.setOnClickListener {
            dismiss()
        }

        binding.yesBtn.setOnClickListener {
            dismiss()
            onDeleteConfirmed()
        }
    }
}
