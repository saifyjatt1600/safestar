package com.example.safestarr.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.example.safestarr.databinding.ActivityShowSpeedLimitBinding

class ShowSpeedLimitActivity : AppCompatActivity() {

    private lateinit var binding: ActivityShowSpeedLimitBinding
    private val TAG = "ShowSpeedLimitActivity"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityShowSpeedLimitBinding.inflate(layoutInflater)
        setContentView(binding.root)

        hideNavigationBar()
        setupRadioGroup()
        listenClicks()
    }

    private fun setupRadioGroup() {
        // Load saved selection from SharedPreferences
        val sharedPreferences = getSharedPreferences("SpeedSettings", MODE_PRIVATE)
        val savedSpeedLimit = sharedPreferences.getString("speed_limit", "Always")
        Log.d(TAG, "Loaded speed_limit: $savedSpeedLimit")
        when (savedSpeedLimit) {
            "Always" -> binding.radioAlways.isChecked = true
            "When above the speed limit" -> binding.radioAtSpeedLimit.isChecked = true
            "Never" -> binding.radioNever.isChecked = true
        }

        // Set listener for radio group
        binding.radioGroupSpeedLimit.setOnCheckedChangeListener { _, checkedId ->
            val selectedSpeedLimit = when (checkedId) {
                binding.radioAlways.id -> "Always"
                binding.radioAtSpeedLimit.id -> "When above the speed limit"
                binding.radioNever.id -> "Never"
                else -> "Always"
            }
            Log.d(TAG, "Selected speed_limit: $selectedSpeedLimit")

            // Save selection to SharedPreferences
            sharedPreferences.edit().putString("speed_limit", selectedSpeedLimit).apply()

            // Return result to SpeedometerActivity
            val resultIntent = Intent().putExtra("selected_speed_limit", selectedSpeedLimit)
            setResult(RESULT_OK, resultIntent)
            Log.d(TAG, "Sending result with selected_speed_limit: $selectedSpeedLimit")
            finish() // Close activity after selection
        }
    }

    private fun listenClicks() {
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