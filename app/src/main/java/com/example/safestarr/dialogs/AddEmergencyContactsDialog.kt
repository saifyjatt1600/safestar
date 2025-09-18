package com.example.safestarr.dialogs

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.graphics.drawable.toDrawable
import com.example.safestarr.databinding.AddEmergencyContatsDialogBinding

class AddEmergencyContactsDialog(
    private val context: Context,
    private val onConfirm: (String) -> Unit
) {
    fun show() {
        val dialog = Dialog(context)
        val binding = AddEmergencyContatsDialogBinding.inflate(LayoutInflater.from(context))
        dialog.setContentView(binding.root)
        dialog.setCancelable(false)
        dialog.window?.setBackgroundDrawable(Color.TRANSPARENT.toDrawable())
        dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

        binding.icCross.setOnClickListener {
            dialog.dismiss()
        }

        binding.btnSave.setOnClickListener {
            val username = binding.etUserName.text.toString().trim()
            if (username.isEmpty()) {
                Toast.makeText(context, "Please enter a username", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            onConfirm(username)
            dialog.dismiss()
        }

        dialog.show()
    }
}

