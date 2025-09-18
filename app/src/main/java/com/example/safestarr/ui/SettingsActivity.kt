package com.example.safestarr.ui

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.PopupWindow
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.example.safestarr.R
import com.example.safestarr.databinding.ActivitySettingsBinding
import com.example.safestarr.databinding.BsDangerZoneRadiusBinding
import com.example.safestarr.dialogs.DeleteAccountDialog
import com.google.android.material.bottomsheet.BottomSheetDialog

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private lateinit var sharedPreferences: android.content.SharedPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        hideNavigationBar()
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        sharedPreferences = getSharedPreferences("SafeStarrPrefs", MODE_PRIVATE)

        hideNavigationBar()
        listenClicks()
    }

    private fun listenClicks() {
        binding.txtTermsCodition.setOnClickListener {
            startActivity(Intent(this, TermsAndConditionActivity::class.java))
        }

        binding.txtPolicy.setOnClickListener {
            startActivity(Intent(this, PrivacyPolicyActivity::class.java))
        }

        binding.txtSetting.setOnClickListener {
            startActivity(Intent(this, NavigationSettingsActivity::class.java))
        }

        binding.txtDelete.setOnClickListener {
            showDeleteDialoge()
        }

        binding.txtRate.setOnClickListener {
            Toast.makeText(this, "Not implemented yet", Toast.LENGTH_SHORT).show()
        }

        binding.txtInviteFriend.setOnClickListener {
            showInviteFriendDialog()
        }

        binding.txtDangerZone.setOnClickListener {
            showBottomSheet()
        }

        binding.txtSpeedometer.setOnClickListener {
            startActivity(Intent(this, SpeedometerActivity::class.java))
        }

        binding.txtChangePassword.setOnClickListener {
            startActivity(Intent(this, ChangePasswordActivity::class.java))
        }

        binding.txtNotificationSetting.setOnClickListener {
            startActivity(Intent(this, NotificationSettingsActivity::class.java))
        }

        binding.toolbar.setNavigationOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }
    }

    private fun showBottomSheet() {
        val bottomSheetDialog = BottomSheetDialog(this, R.style.BottomSheetDialogTheme)
        val bottomSheetBinding = BsDangerZoneRadiusBinding.inflate(layoutInflater)
        bottomSheetDialog.setContentView(bottomSheetBinding.root)
        bottomSheetDialog.setCancelable(true)

        // Retrieve the saved radius from SharedPreferences, default to 0 if not set
        val savedRadius = sharedPreferences.getFloat("danger_zone_radius", 0f).toInt()
        // Set the SeekBar progress to the saved radius
        bottomSheetBinding.seekBar.progress = savedRadius
        // Update the TextView to show the saved radius
        bottomSheetBinding.tvZeroValue.text = "$savedRadius Miles"

        bottomSheetBinding.icCross.setOnClickListener {
            bottomSheetDialog.dismiss()
        }

        bottomSheetBinding.btnSaveChange.setOnClickListener {
            val radius = bottomSheetBinding.seekBar.progress.toFloat()
            sharedPreferences.edit().putFloat("danger_zone_radius", radius).apply()
            Toast.makeText(this, "Danger Zone Radius set to $radius Miles", Toast.LENGTH_SHORT).show()
            bottomSheetDialog.dismiss()
        }

        bottomSheetBinding.seekBar.setOnSeekBarChangeListener(object :
            SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                bottomSheetBinding.tvZeroValue.text = "$progress Miles"
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        bottomSheetDialog.show()
    }

    private fun showSeekBarValue(seekBar: SeekBar, text: String) {
        val popup = PopupWindow(this)
        val textView = TextView(this)

        textView.text = text
        textView.setTextColor(Color.WHITE)
        textView.setBackgroundResource(R.drawable.seekbar_value_bg)
        textView.setPadding(20, 10, 20, 10)

        popup.contentView = textView
        popup.height = ViewGroup.LayoutParams.WRAP_CONTENT
        popup.width = ViewGroup.LayoutParams.WRAP_CONTENT
        popup.isOutsideTouchable = false

        val thumbOffset = seekBar.thumb.bounds.exactCenterX().toInt()
        val popupOffsetY = -seekBar.height - 100

        seekBar.post {
            popup.showAsDropDown(seekBar, thumbOffset, popupOffsetY)
        }
    }

    private fun hideNavigationBar() {
        window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                        View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                )
    }

    private fun showInviteFriendDialog() {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Invite your friend")
            putExtra(
                Intent.EXTRA_TEXT,
                "Hey! Check out this awesome app: https://play.google.com/store/apps/details?id=${packageName}"
            )
        }
        startActivity(Intent.createChooser(intent, "Invite Friend via"))
    }

    private fun showDeleteDialoge() {
        val dialog = DeleteAccountDialog(this) {
            Toast.makeText(this, "Confirmed!", Toast.LENGTH_SHORT).show()
        }
        dialog.show()
    }
}
