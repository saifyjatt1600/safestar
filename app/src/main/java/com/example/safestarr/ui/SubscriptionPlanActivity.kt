package com.example.safestarr.ui

import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.example.safestarr.databinding.ActivitySubscriptionPlanBinding

class SubscriptionPlanActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySubscriptionPlanBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivitySubscriptionPlanBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.close.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        binding.faetureForBasicUser.visibility = android.view.View.VISIBLE
        binding.faetureForProUser.visibility = android.view.View.GONE

        // Handle radio button selection
        binding.basicUser.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked) {
                binding.faetureForBasicUser.visibility = android.view.View.VISIBLE
                binding.faetureForProUser.visibility = android.view.View.GONE
            }
        }

        binding.proUser.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked) {
                binding.faetureForBasicUser.visibility = android.view.View.GONE
                binding.faetureForProUser.visibility = android.view.View.VISIBLE
            }
        }
    }
}