package com.example.safestarr.dialogs

import android.app.ActionBar
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.view.LayoutInflater
import android.widget.Toast
import androidx.core.graphics.drawable.toDrawable
import com.example.safestarr.databinding.DialogDeleteUnsafeBinding
import com.google.firebase.firestore.ktx.firestore
import com.google.firebase.ktx.Firebase

class DeleteConfirmationDialog(
    context: Context,
    private val locationId: String,
    private val onDeleted: () -> Unit
) : Dialog(context) {

    init {
        val binding = DialogDeleteUnsafeBinding.inflate(LayoutInflater.from(context))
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
            Firebase.firestore.collection("unsafeLocations")
                .document(locationId)
                .delete()
                .addOnSuccessListener {
                    Toast.makeText(context, "Location deleted", Toast.LENGTH_SHORT).show()
                    dismiss()
                    onDeleted()
                }
                .addOnFailureListener {
                    Toast.makeText(context, "Failed to delete", Toast.LENGTH_SHORT).show()
                }
        }
    }
}
