package com.example.safestarr.dialogs

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.widget.TextView
import androidx.appcompat.app.ActionBar
import com.example.safestarr.R


class LoadingDialog(context: Context, text: String = "Loading...") : Dialog(context) {

    init {

        setContentView(R.layout.dialog_loading)
        setCancelable(false)
        window!!.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        window!!.setLayout(ActionBar.LayoutParams.MATCH_PARENT, ActionBar.LayoutParams.WRAP_CONTENT)
        val tv = findViewById<TextView>(R.id.tvLoading)
        tv.text = text
    }
}