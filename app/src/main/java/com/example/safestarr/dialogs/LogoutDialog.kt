package com.example.safestarr.dialogs

import android.app.ActionBar
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.LayoutInflater
import com.example.safestarr.databinding.LogoutDialogBinding
import com.example.safestarr.ui.SignInActivity
import com.example.safestarr.utils.SharedPref
import com.google.firebase.auth.FirebaseAuth

class LogoutDialog(context: Context) : Dialog(context) {

    private var sp: SharedPref

    init {
        val binding = LogoutDialogBinding.inflate(LayoutInflater.from(context))
        val dialog = Dialog(context)
        dialog.setCancelable(false)
        dialog.setContentView(binding.root)
        dialog.window!!.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window!!
            .setLayout(ActionBar.LayoutParams.MATCH_PARENT, ActionBar.LayoutParams.WRAP_CONTENT)
        dialog.show()

        sp = SharedPref(context)

        binding.icCancel.setOnClickListener {
            dialog.dismiss()
        }

        binding.mtbLogout.setOnClickListener {
            dialog.dismiss()
            sp.clear()
            FirebaseAuth.getInstance().signOut()

       context.startActivity(Intent(context, SignInActivity::class.java)
           .setFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}