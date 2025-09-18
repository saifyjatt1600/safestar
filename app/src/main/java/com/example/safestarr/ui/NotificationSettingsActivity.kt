package com.example.safestarr.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.example.safestarr.databinding.ActivityNotificationSettingsBinding
import com.example.safestarr.utils.SharedPref

class NotificationSettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityNotificationSettingsBinding
    private lateinit var sh: SharedPref

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityNotificationSettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        onViews()
        hideNavigationBar()
    }

    private fun onViews() {
        sh = SharedPref(this)
        // Initialize switch states from SharedPref
        binding.switchReceivePushNotification.isChecked = sh.getBoolean("receive_notifications", true)
        binding.switchVoiceAlert.isChecked = sh.getBoolean("voice_alerts", true)
        binding.switchLocationAlert.isChecked = sh.getBoolean("location_alerts", true)
        binding.switchEmergencyAlert.isChecked = sh.getBoolean("emergency_alerts", true)
        binding.switchVisualAlert.isChecked = sh.getBoolean("visual_alerts", true)
        binding.switchSelectedAlert.isChecked = sh.getBoolean("selected_alerts", true)
        binding.switchUpdateAlert.isChecked = sh.getBoolean("update_alerts", true)
        listenClicks()
    }

    private fun listenClicks() {
        binding.toolbar.setNavigationOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        binding.switchReceivePushNotification.setOnCheckedChangeListener { _, isChecked ->
            updateNotificationSetting("receive_notifications", isChecked)
        }

        binding.switchVoiceAlert.setOnCheckedChangeListener { _, isChecked ->
            updateNotificationSetting("voice_alerts", isChecked)
        }

        binding.switchLocationAlert.setOnCheckedChangeListener { _, isChecked ->
            updateNotificationSetting("location_alerts", isChecked)
        }

        binding.switchEmergencyAlert.setOnCheckedChangeListener { _, isChecked ->
            updateNotificationSetting("emergency_alerts", isChecked)
        }

        binding.switchVisualAlert.setOnCheckedChangeListener { _, isChecked ->
            updateNotificationSetting("visual_alerts", isChecked)
        }

        binding.switchSelectedAlert.setOnCheckedChangeListener { _, isChecked ->
            updateNotificationSetting("selected_alerts", isChecked)
        }

        binding.switchUpdateAlert.setOnCheckedChangeListener { _, isChecked ->
            updateNotificationSetting("update_alerts", isChecked)
        }
    }

    private fun updateNotificationSetting(key: String, isChecked: Boolean) {
        sh.setBoolean(key, isChecked)
    }

    private fun hideNavigationBar() {
        window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                )
    }
}