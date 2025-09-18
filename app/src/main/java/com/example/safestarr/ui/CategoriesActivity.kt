package com.example.safestarr.ui

import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.example.safestarr.bottomSheets.CategoriesBottomSheet
import com.example.safestarr.databinding.ActivityCategoriesBinding

class CategoriesActivity : AppCompatActivity() {
    private lateinit var binding: ActivityCategoriesBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityCategoriesBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val category = intent.getStringExtra("category")
        if (category != null) {
            showBottomSheet(category)
        }
        binding.toolbar.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        binding.highCarTheft.setOnClickListener {
            showBottomSheet("High Car Theft Area")
        }
        binding.highCrimeZone.setOnClickListener {
            showBottomSheet("High Crime Areas")
        }
        binding.highViolentCrime.setOnClickListener {
            showBottomSheet("High Violent Crime")
        }
        binding.kidnapping.setOnClickListener {
            showBottomSheet("Kidnappings")
        }
        binding.carJacking.setOnClickListener {
            showBottomSheet("Car Jacking")
        }
        binding.sexualAssual.setOnClickListener {
            showBottomSheet("Registered Sex Offenders")
        }
        binding.raciallyArea.setOnClickListener {
            showBottomSheet("Racially Discriminatory Area")
        }
        binding.historicallSundowns.setOnClickListener {
            showBottomSheet("Historical Sundown Towns")
        }
    }

    private fun showBottomSheet(category: String) {
        val bottomSheet = CategoriesBottomSheet.newInstance(category)
        bottomSheet.show(supportFragmentManager, CategoriesBottomSheet.TAG)
    }
}