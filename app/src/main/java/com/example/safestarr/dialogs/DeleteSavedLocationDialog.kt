package com.example.safestarr.dialogs

import android.app.ActionBar
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.view.LayoutInflater
import android.widget.Toast
import androidx.core.graphics.drawable.toDrawable
import com.example.safestarr.databinding.DialogDeleteSavedLocationBinding
import com.google.firebase.firestore.ktx.firestore
import com.google.firebase.ktx.Firebase

class DeleteSavedLocationDialog(
    context: Context,
    private val locationId: String,
    private val onDeleted: () -> Unit
) : Dialog(context) {

    init {
        val binding = DialogDeleteSavedLocationBinding.inflate(LayoutInflater.from(context))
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
            Firebase.firestore.collection("SearchedAndSavedLocations")
                .document(locationId)
                .delete()
                .addOnSuccessListener {
                    Toast.makeText(context, "Saved location deleted", Toast.LENGTH_SHORT).show()
                    onDeleted()
                    dismiss()
                }
                .addOnFailureListener {
                    Toast.makeText(context, "Failed to delete saved location", Toast.LENGTH_SHORT).show()
                    dismiss()
                }
        }
    }
}
