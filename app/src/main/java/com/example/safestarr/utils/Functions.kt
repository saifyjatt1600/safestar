package com.example.safestarr.utils

import android.app.Activity
import android.app.Dialog
import android.view.LayoutInflater
import android.view.View
import android.view.inputmethod.InputMethodManager
import com.example.safestarr.R
import java.util.UUID
import java.util.regex.Pattern

object Functions {
    private var loadingDialog: Dialog? = null

    fun customAutoId(): String {
        return UUID.randomUUID().toString()
    }

    fun loadingDialog(show: Boolean, activity: Activity) {
        if (show) {
            if (loadingDialog == null) {
                loadingDialog = Dialog(activity)
                val view: View = LayoutInflater.from(activity).inflate(R.layout.dialog_loading, null)
                loadingDialog!!.setContentView(view)
                loadingDialog!!.setCancelable(false)
                loadingDialog!!.window?.setBackgroundDrawableResource(android.R.color.transparent)
            }
            loadingDialog!!.show()
        } else {
            loadingDialog?.dismiss()
            loadingDialog = null
        }
    }

    fun isValidEmailAddress(email: String): Boolean {
        val ePattern =
            "^[a-zA-Z0-9.!#$%&'*+/=?^_`{|}~-]+@((\\[[0-9]{1,3}\\.[0-9]{1,3}\\.[0-9]{1,3}\\.[0-9]{1,3}])|(([a-zA-Z\\-0-9]+\\.)+[a-zA-Z]{2,}))$"
        val p = Pattern.compile(ePattern)
        val m = p.matcher(email)
        return m.matches()
    }

    fun hideKeyboard(activity: Activity, view: View) {
        val imm = activity.getSystemService(Activity.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(view.windowToken, 0)
    }
}
