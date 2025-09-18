package com.example.safestarr.dialogs

import android.app.ActionBar
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.view.LayoutInflater
import android.widget.Toast
import androidx.core.graphics.drawable.toDrawable
import com.example.safestarr.databinding.DialogDeleteSuspiciousBinding
import com.example.safestarr.utils.FireRef

class DeleteSuspiciousActivityDialog(
    context: Context,
    private val activityId: String,
    private val onDeleted: () -> Unit
) : Dialog(context) {

    init {
        val binding = DialogDeleteSuspiciousBinding.inflate(LayoutInflater.from(context))
        setContentView(binding.root)
        setCancelable(false)

        window?.setBackgroundDrawable(Color.TRANSPARENT.toDrawable())
        window?.setLayout(
            ActionBar.LayoutParams.MATCH_PARENT,
            ActionBar.LayoutParams.WRAP_CONTENT
        )

        binding.cancelBtn.setOnClickListener {
            dismiss()
        }

        binding.yesBtn.setOnClickListener {
            FireRef.unsafeLocations
                .document(activityId)
                .delete()
                .addOnSuccessListener {
                    Toast.makeText(context, "Activity deleted successfully", Toast.LENGTH_SHORT).show()
                    dismiss()
                    onDeleted()
                }
                .addOnFailureListener { e ->
                    Toast.makeText(context, "Failed to delete: ${e.message}", Toast.LENGTH_SHORT).show()
                }
        }
    }
}