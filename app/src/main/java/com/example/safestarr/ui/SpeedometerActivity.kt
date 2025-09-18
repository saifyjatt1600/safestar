package com.example.safestarr.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.example.safestarr.databinding.ActivitySpeedometerBinding

class SpeedometerActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySpeedometerBinding
    private val TAG = "SpeedometerActivity"

    private val thresholdLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        Log.d(TAG, "ThresholdLauncher resultCode: ${result.resultCode}")
        if (result.resultCode == RESULT_OK) {
            result.data?.getStringExtra("selected_threshold")?.let { threshold ->
                Log.d(TAG, "Received selected_threshold: $threshold")
                binding.tvSpeedLimit.text = threshold
                savePreference("speeding_threshold", threshold)
            } ?: Log.d(TAG, "No selected_threshold received")
        } else {
            Log.d(TAG, "ThresholdLauncher failed with resultCode: ${result.resultCode}")
        }
    }

    private val speedLimitLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        Log.d(TAG, "SpeedLimitLauncher resultCode: ${result.resultCode}")
        if (result.resultCode == RESULT_OK) {
            result.data?.getStringExtra("selected_speed_limit")?.let { speedLimit ->
                Log.d(TAG, "Received selected_speed_limit: $speedLimit")
                binding.tvAtSpeedLimit.text = speedLimit
                savePreference("speed_limit", speedLimit)
            } ?: Log.d(TAG, "No selected_speed_limit received")
        } else {
            Log.d(TAG, "SpeedLimitLauncher failed with resultCode: ${result.resultCode}")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivitySpeedometerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        hideNavigationBar()
        loadSavedPreferences()
        setupSwitches()
        clicksListener()
    }

    private fun loadSavedPreferences() {
        val sharedPreferences = getSharedPreferences("SpeedSettings", MODE_PRIVATE)
        val threshold = sharedPreferences.getString("speeding_threshold", "At speed limit") ?: "At speed limit"
        val speedLimit = sharedPreferences.getString("speed_limit", "Always") ?: "Always"
        val showOnMap = sharedPreferences.getBoolean("show_on_map", true)
        val alertWhenSpeeding = sharedPreferences.getBoolean("alert_when_speeding", false)
        Log.d(TAG, "Loaded preferences - speeding_threshold: $threshold, speed_limit: $speedLimit, show_on_map: $showOnMap, alert_when_speeding: $alertWhenSpeeding")
        binding.tvSpeedLimit.text = threshold
        binding.tvAtSpeedLimit.text = speedLimit
        binding.switchShowOnMap.isChecked = showOnMap
        binding.switchAlertWhenSpeeding.isChecked = alertWhenSpeeding
    }

    private fun savePreference(key: String, value: Any) {
        val sharedPreferences = getSharedPreferences("SpeedSettings", MODE_PRIVATE)
        with(sharedPreferences.edit()) {
            when (value) {
                is String -> putString(key, value)
                is Boolean -> putBoolean(key, value)
            }
            apply()
        }
        Log.d(TAG, "Saved preference - $key: $value")
    }

    private fun setupSwitches() {

        binding.switchShowOnMap.setOnCheckedChangeListener { _, isChecked ->
            Log.d(TAG, "switchShowOnMap changed to: $isChecked")
            savePreference("show_on_map", isChecked)
            Toast.makeText(this, "Speedometer ${if (isChecked) "enabled" else "disabled"} on map", Toast.LENGTH_SHORT).show()
        }

        binding.switchAlertWhenSpeeding.setOnCheckedChangeListener { _, isChecked ->
            Log.d(TAG, "switchAlertWhenSpeeding changed to: $isChecked")
            savePreference("alert_when_speeding", isChecked)
            Toast.makeText(this, "Overspeeding alerts ${if (isChecked) "enabled" else "disabled"}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun clicksListener() {
        binding.toolbar.setNavigationOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        binding.whenAboveLimit.setOnClickListener {
            Log.d(TAG, "Launching SpeedingThresholdActivity")
            thresholdLauncher.launch(Intent(this, SpeedingThresholdActivity::class.java))
        }

        binding.atSpeedLimit.setOnClickListener {
            Log.d(TAG, "Launching ShowSpeedLimitActivity")
            speedLimitLauncher.launch(Intent(this, ShowSpeedLimitActivity::class.java))
        }
    }

    private fun hideNavigationBar() {
        window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                )
    }
}