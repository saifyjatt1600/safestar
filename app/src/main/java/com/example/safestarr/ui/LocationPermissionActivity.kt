/*
package com.example.safestarr.ui

import android.content.Context
import android.content.Intent
import android.location.LocationManager
import android.os.Bundle
import android.provider.Settings
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.example.safestarr.databinding.ActivityLocationPermissionBinding

class LocationPermissionActivity : AppCompatActivity() {
    private lateinit var binding: ActivityLocationPermissionBinding

    // Launcher for location settings
    private val locationSettingsLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (isLocationEnabled()) {
            openMap()
        } else {
            // Optionally, show a message or finish the activity if location is still disabled
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityLocationPermissionBinding.inflate(layoutInflater)
        setContentView(binding.root)

        hideNavigationBar()

        // Check if location is already enabled
        if (isLocationEnabled()) {
            openMap()
        } else {
            listenClicks()
        }
    }

    private fun listenClicks() {
        binding.btnAllow.setOnClickListener { promptEnableLocation() }
        binding.btnWhileUsingApp.setOnClickListener { promptEnableLocation() }
        binding.btnDontAllow.setOnClickListener { finish() }
    }

    private fun promptEnableLocation() {
        // Open location settings to enable GPS
        val intent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
        locationSettingsLauncher.launch(intent)
    }

    private fun openMap() {
        val intent = Intent(this, MapsActivity::class.java)
        startActivityForResult(intent, 101)
    }

    private fun isLocationEnabled(): Boolean {
        val locationManager = getSystemService(LOCATION_SERVICE) as LocationManager
        return locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode == 101 && resultCode == RESULT_OK) {
            setResult(RESULT_OK, data)
            finish()
        }
    }

    private fun hideNavigationBar() {
        window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                )
    }
}*/


package com.example.safestarr.ui

import android.content.Intent
import android.location.LocationManager
import android.os.Bundle
import android.provider.Settings
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.example.safestarr.databinding.ActivityLocationPermissionBinding

class LocationPermissionActivity : AppCompatActivity() {
    private lateinit var binding: ActivityLocationPermissionBinding

    // Launcher for location settings
    private val locationSettingsLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (isLocationEnabled()) {
            openMap()
        } else {
            // Return canceled result to calling activity
            setResult(RESULT_CANCELED)
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityLocationPermissionBinding.inflate(layoutInflater)
        setContentView(binding.root)

        hideNavigationBar()

        // Check if location is already enabled
        if (isLocationEnabled()) {
            openMap()
        } else {
            listenClicks()
        }
    }

    private fun listenClicks() {
        binding.btnAllow.setOnClickListener { promptEnableLocation() }
        binding.btnWhileUsingApp.setOnClickListener { promptEnableLocation() }
        binding.btnDontAllow.setOnClickListener {
            setResult(RESULT_CANCELED)
            finish()
        }
    }

    private fun promptEnableLocation() {
        // Open location settings to enable GPS
        val intent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
        locationSettingsLauncher.launch(intent)
    }

    private fun openMap() {
        val intent = Intent(this, MapsActivity::class.java)
        startActivityForResult(intent, 101)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode == 101) {
            // Pass the result back to the calling activity and finish
            setResult(resultCode, data)
            finish()
        }
    }

    private fun isLocationEnabled(): Boolean {
        val locationManager = getSystemService(LOCATION_SERVICE) as LocationManager
        return locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    }

    private fun hideNavigationBar() {
        window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                )
    }

    override fun onBackPressed() {
        // Ensure back press returns canceled result to calling activity
        setResult(RESULT_CANCELED)
        super.onBackPressed()
    }
}