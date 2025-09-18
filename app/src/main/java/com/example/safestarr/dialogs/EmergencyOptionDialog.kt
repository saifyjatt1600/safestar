package com.example.safestarr.dialogs

import android.Manifest
import android.app.Activity
import android.app.Dialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.telephony.TelephonyManager
import android.util.Log
import android.view.LayoutInflater
import android.view.Window
import android.widget.Toast
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.example.safestarr.dataModel.Notification
import com.example.safestarr.databinding.EmergencyOptionDialogBinding

class EmergencyOptionDialog(
    private val activity: Activity,
    private val onNotifyContactsClick: () -> Unit
) : Dialog(activity) {

    private lateinit var binding: EmergencyOptionDialogBinding
    private val CALL_PHONE_PERMISSION_REQUEST_CODE = 1001

    init {
        setupDialog()
    }

    private fun setupDialog() {
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        binding = EmergencyOptionDialogBinding.inflate(LayoutInflater.from(activity))
        setContentView(binding.root)

        window?.setBackgroundDrawableResource(android.R.color.transparent)

        setCancelable(true)
        setCanceledOnTouchOutside(true)

        setupClickListeners()
    }

    private fun setupClickListeners() {
        binding.icCross.setOnClickListener {
            dismiss()
        }

        binding.NotifyEmergencyContacts.setOnClickListener {
            dismiss()
            showEmergencyAlert()
        }

        binding.layoutEmergencyCall.setOnClickListener {
            dismiss()
            Toast.makeText(
                activity,
                "This Feature is not implemented yet.",
                Toast.LENGTH_LONG
            ).show()
            /*makeEmergencyCall()*/
        }
    }

    private fun showEmergencyAlert() {
        val notification = Notification(
            id = "",
            title = "Emergency Alert",
            message = "Please confirm to notify your emergency contacts.",
            isRead = false,
            timestamp = System.currentTimeMillis(),
            senderUid = "",
            latitude = null,
            longitude = null
        )

        EmergencyAlert(activity, notification) {
            Log.d("EmergencyOptionDialog", "Emergency notifications sent via NotificationAlert")
        }.show()
    }

 /*   private fun makeEmergencyCall() {
        try {
            val emergencyNumber = "911"
            val telephonyManager = activity.getSystemService(Activity.TELEPHONY_SERVICE) as TelephonyManager

            if (telephonyManager.simState == TelephonyManager.SIM_STATE_ABSENT) {
                Toast.makeText(
                    activity,
                    "No SIM card detected. Opening dialer with emergency number.",
                    Toast.LENGTH_LONG
                ).show()
                openDialer(emergencyNumber)
                return
            }

            // Check for CALL_PHONE permission
            if (ContextCompat.checkSelfPermission(activity, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) {
                // Permission granted, initiate direct call
                val callIntent = Intent(Intent.ACTION_CALL).apply {
                    data = Uri.parse("tel:$emergencyNumber")
                }
                if (callIntent.resolveActivity(activity.packageManager) != null) {
                    activity.startActivity(callIntent)
                } else {
                    openDialer(emergencyNumber)
                }
            } else {
                // Request CALL_PHONE permission
                ActivityCompat.requestPermissions(
                    activity,
                    arrayOf(Manifest.permission.CALL_PHONE),
                    CALL_PHONE_PERMISSION_REQUEST_CODE
                )
                Toast.makeText(
                    activity,
                    "Permission required to make direct call. Opening dialer instead.",
                    Toast.LENGTH_LONG
                ).show()
                openDialer(emergencyNumber)
            }

        } catch (e: Exception) {
            Log.e("EmergencyOptionDialog", "Error making emergency call: ${e.message}")
            Toast.makeText(
                activity,
                "Unable to process emergency call. Please try again.",
                Toast.LENGTH_LONG
            ).show()
        }
    }*/

    private fun openDialer(emergencyNumber: String) {
        val dialerIntent = Intent(Intent.ACTION_DIAL).apply {
            data = Uri.parse("tel:$emergencyNumber")
        }
        activity.startActivity(dialerIntent)
    }

    // Handle permission result (to be called from the hosting Activity)
    fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        if (requestCode == CALL_PHONE_PERMISSION_REQUEST_CODE) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                //makeEmergencyCall() // Retry the call with permission granted
            } else {
                Toast.makeText(
                    activity,
                    "CALL_PHONE permission denied. Using dialer instead.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    companion object {
        fun show(activity: Activity, onNotifyContactsClick: () -> Unit) {
            EmergencyOptionDialog(activity, onNotifyContactsClick).show()
        }
    }
}