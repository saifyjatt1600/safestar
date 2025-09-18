package com.example.safestarr.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.example.safestarr.databinding.ActivitySpeedingThersholdBinding

class SpeedingThresholdActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySpeedingThersholdBinding
    private val TAG = "SpeedingThresholdActivity"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivitySpeedingThersholdBinding.inflate(layoutInflater)
        setContentView(binding.root)

        hideNavigationBar()
        setupRadioGroup()
        listenerClicks()
    }

    private fun setupRadioGroup() {
        // Load saved selection from SharedPreferences
        val sharedPreferences = getSharedPreferences("SpeedSettings", MODE_PRIVATE)
        val savedThreshold = sharedPreferences.getString("speeding_threshold", "At speed limit")
        Log.d(TAG, "Loaded speeding_threshold: $savedThreshold")
        when (savedThreshold) {
            "At speed limit" -> binding.radioAtSpeed.isChecked = true
            "5 km/h above limit" -> binding.radioFiveKmAbove.isChecked = true
            "10 km/h above limit" -> binding.radioTenKmAbove.isChecked = true
            "15 km/h above limit" -> binding.radioFifteenKmAbove.isChecked = true
            "20 km/h above limit" -> binding.radioTwentyKmAbove.isChecked = true
            "5% above limit" -> binding.radioFivePerAbove.isChecked = true
            "10% above limit" -> binding.radioTenPerAbove.isChecked = true
            "15% above limit" -> binding.radioFifteenPerAbove.isChecked = true
        }

        // Set listener for radio group
        binding.radioGroupThreshold.setOnCheckedChangeListener { _, checkedId ->
            val selectedThreshold = when (checkedId) {
                binding.radioAtSpeed.id -> "At speed limit"
                binding.radioFiveKmAbove.id -> "5 km/h above limit"
                binding.radioTenKmAbove.id -> "10 km/h above limit"
                binding.radioFifteenKmAbove.id -> "15 km/h above limit"
                binding.radioTwentyKmAbove.id -> "20 km/h above limit"
                binding.radioFivePerAbove.id -> "5% above limit"
                binding.radioTenPerAbove.id -> "10% above limit"
                binding.radioFifteenPerAbove.id -> "15% above limit"
                else -> "At speed limit"
            }
            Log.d(TAG, "Selected speeding_threshold: $selectedThreshold")

            // Save selection to SharedPreferences
            sharedPreferences.edit().putString("speeding_threshold", selectedThreshold).apply()

            // Return result to SpeedometerActivity
            val resultIntent = Intent().putExtra("selected_threshold", selectedThreshold)
            setResult(RESULT_OK, resultIntent)
            Log.d(TAG, "Sending result with selected_threshold: $selectedThreshold")
            finish() // Close activity after selection
        }
    }

    private fun listenerClicks() {
        binding.toolbar.setNavigationOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }
    }

    private fun hideNavigationBar() {
        window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                )
    }
}