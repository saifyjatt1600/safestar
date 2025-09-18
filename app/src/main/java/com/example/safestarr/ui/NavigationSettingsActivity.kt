package com.example.safestarr.ui

import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.example.safestarr.databinding.ActivityNavigationSettingsBinding

class NavigationSettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityNavigationSettingsBinding
    private lateinit var sharedPreferences: android.content.SharedPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityNavigationSettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        hideNavigationBar()

        sharedPreferences = getSharedPreferences("SafeStarrPrefs", MODE_PRIVATE)

        initializeSwitches()

        listenClicks()
    }

    private fun initializeSwitches() {

        binding.switchAvoidTallRoad.isChecked = sharedPreferences.getBoolean("avoid_toll_roads", true)
        binding.switchAvoidMotorWay.isChecked = sharedPreferences.getBoolean("avoid_motorways", true)
        binding.switchAvoidDifficultJunctions.isChecked = sharedPreferences.getBoolean("avoid_difficult_junctions", true)
    }

    private fun listenClicks() {

        binding.toolbar.setNavigationOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        binding.switchAvoidTallRoad.setOnCheckedChangeListener { _, isChecked ->
            sharedPreferences.edit().putBoolean("avoid_toll_roads", isChecked).apply()
            Toast.makeText(
                this,
                if (isChecked) "Avoiding toll roads enabled" else "Avoiding toll roads disabled",
                Toast.LENGTH_SHORT
            ).show()
        }

        binding.switchAvoidMotorWay.setOnCheckedChangeListener { _, isChecked ->
            sharedPreferences.edit().putBoolean("avoid_motorways", isChecked).apply()
            Toast.makeText(
                this,
                if (isChecked) "Avoiding motorways enabled" else "Avoiding motorways disabled",
                Toast.LENGTH_SHORT
            ).show()
        }

        binding.switchAvoidDifficultJunctions.setOnCheckedChangeListener { _, isChecked ->
            sharedPreferences.edit().putBoolean("avoid_difficult_junctions", isChecked).apply()
            Toast.makeText(
                this,
                if (isChecked) "Avoiding difficult junctions enabled" else "Avoiding difficult junctions disabled",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun hideNavigationBar() {
        window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                        View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                )
    }
}