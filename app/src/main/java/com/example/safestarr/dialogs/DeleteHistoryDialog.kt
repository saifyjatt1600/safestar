package com.example.safestarr.dialogs

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.util.Log
import android.view.LayoutInflater
import android.widget.Toast
import com.example.safestarr.databinding.DgDeleteHistoryBinding
import com.google.firebase.firestore.FirebaseFirestore

class DeleteHistoryDialog(
    context: Context,
    private val historyId: String,
    private val onDeleteSuccess: () -> Unit
) : Dialog(context) {

    init {
        val binding = DgDeleteHistoryBinding.inflate(LayoutInflater.from(context))
        setCancelable(false)
        setContentView(binding.root)

        window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        window?.setLayout(
            android.app.ActionBar.LayoutParams.MATCH_PARENT,
            android.app.ActionBar.LayoutParams.WRAP_CONTENT
        )
        window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)

        binding.cancelBtn.setOnClickListener {
            dismiss()
        }

        binding.yesBtn.setOnClickListener {
            deleteHistoryItem()
        }
    }

    private fun deleteHistoryItem() {
        val db = FirebaseFirestore.getInstance()
        db.collection("SearchedAndSavedLocations")
            .document(historyId)
            .delete()
            .addOnSuccessListener {
                Log.d("DeleteHistoryDialog", "History item deleted: $historyId")
                onDeleteSuccess()
                dismiss()
            }
            .addOnFailureListener { e ->
                Log.e("DeleteHistoryDialog", "Failed to delete history item: ${e.message}", e)
                Toast.makeText(context, "Failed to delete history item", Toast.LENGTH_SHORT).show()
                dismiss()
            }
    }
}