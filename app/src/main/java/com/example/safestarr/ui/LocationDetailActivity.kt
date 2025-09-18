package com.example.safestarr.ui

import android.app.Activity
import android.content.Intent
import android.location.Geocoder
import android.os.Bundle
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import com.example.safestarr.databinding.ActivityLocationDetailBinding
import com.google.android.gms.maps.model.LatLng
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.mapbox.geojson.Point
import com.mapbox.maps.CameraOptions
import com.mapbox.maps.MapView
import com.mapbox.maps.MapboxMap
import com.mapbox.maps.Style
import com.mapbox.maps.plugin.gestures.addOnMapClickListener
import java.io.IOException
import java.text.DecimalFormat
import java.util.Locale
import android.location.Location

class LocationDetailActivity : AppCompatActivity() {
    private lateinit var binding: ActivityLocationDetailBinding
    private lateinit var mapView: MapView
    private lateinit var mapboxMap: MapboxMap
    private var selectedLatLng: LatLng? = null
    private var selectedLocationName: String? = null
    private var selectedLocationAddress: String? = null
    private lateinit var bottomSheetBehavior: BottomSheetBehavior<*>
    private var currentLocation: Location? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        binding = ActivityLocationDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)
        hideNavigationBar()

        bottomSheetBehavior = BottomSheetBehavior.from(binding.bottomSheet)
        bottomSheetBehavior.state = BottomSheetBehavior.STATE_HIDDEN

        val locationType = intent.getStringExtra("LOCATION_TYPE")
        binding.saveButton.text = when (locationType) {
            "HOME" -> "Set As Home Location"
            "WORK" -> "Set As Work Location"
            else -> "Save Location"
        }

        val currentLatitude = intent.getDoubleExtra("CURRENT_LATITUDE", 0.0)
        val currentLongitude = intent.getDoubleExtra("CURRENT_LONGITUDE", 0.0)
        if (currentLatitude != 0.0 && currentLongitude != 0.0) {
            currentLocation = Location("").apply {
                latitude = currentLatitude
                longitude = currentLongitude
            }
        }

        mapView = binding.mapView
        mapboxMap = mapView.getMapboxMap() // Assume layout has <com.mapbox.maps.MapView android:id="@+id/map"/>

        mapboxMap.loadStyleUri(Style.MAPBOX_STREETS) { style ->
            val locationName = intent.getStringExtra("LOCATION_NAME")
            val locationAddress = intent.getStringExtra("LOCATION_ADDRESS")
            val latitude = intent.getDoubleExtra("LATITUDE", 0.0)
            val longitude = intent.getDoubleExtra("LONGITUDE", 0.0)

            if (latitude != 0.0 && longitude != 0.0) {
                val latLng = LatLng(latitude, longitude)
                selectedLatLng = latLng
                selectedLocationName = locationName
                selectedLocationAddress = locationAddress
                showLocationOnMap(latLng, locationName, locationAddress)
            } else if (!locationName.isNullOrEmpty()) {
                getLatLngFrom(locationName, locationAddress)
            }

            mapboxMap.addOnMapClickListener { point ->
                selectedLatLng = LatLng(point.latitude(), point.longitude())
                getAddressFromLocation(selectedLatLng!!)
                bottomSheetBehavior.state = BottomSheetBehavior.STATE_EXPANDED
                true
            }
        }

        binding.back.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        binding.cancel.setOnClickListener {
            finish()
        }

        binding.saveButton.setOnClickListener {
            if (selectedLatLng != null && selectedLocationName != null && selectedLocationAddress != null) {
                val resultIntent = Intent().apply {
                    putExtra("LOCATION_NAME", selectedLocationName)
                    putExtra("LOCATION_ADDRESS", selectedLocationAddress)
                    putExtra("LATITUDE", selectedLatLng!!.latitude)
                    putExtra("LONGITUDE", selectedLatLng!!.longitude)
                    putExtra("LOCATION_TYPE", locationType)
                }
                setResult(Activity.RESULT_OK, resultIntent)
                finish()
            }
        }
    }

    private fun getLatLngFrom(locationName: String, locationAddress: String?) {
        val geocoder = Geocoder(this, Locale.getDefault())
        try {
            val addresses = geocoder.getFromLocationName(locationAddress ?: locationName, 1)
            if (!addresses.isNullOrEmpty()) {
                val address = addresses[0]
                val latLng = LatLng(address.latitude, address.longitude)
                selectedLatLng = latLng
                selectedLocationName = locationName
                selectedLocationAddress = address.getAddressLine(0)
                showLocationOnMap(latLng, locationName, address.getAddressLine(0))
            }
        } catch (e: IOException) {
            // Handle exception
        }
    }

    private fun getAddressFromLocation(latLng: LatLng) {
        val geocoder = Geocoder(this, Locale.getDefault())
        try {
            val addresses = geocoder.getFromLocation(latLng.latitude, latLng.longitude, 1)
            if (!addresses.isNullOrEmpty()) {
                val address = addresses[0]
                selectedLocationName = address.featureName ?: "Unknown Location"
                selectedLocationAddress = address.getAddressLine(0) ?: "No Address Found"
                showLocationOnMap(latLng, selectedLocationName, selectedLocationAddress)
            }
        } catch (e: IOException) {
            // Handle exception
        }
    }

    private fun showLocationOnMap(latLng: LatLng, locationName: String?, locationDetail: String?) {
        val point = Point.fromLngLat(latLng.longitude, latLng.latitude)
        mapboxMap.setCamera(CameraOptions.Builder().center(point).zoom(15.0).build())
        binding.locationName.text = locationName ?: "Unknown Location"
        binding.locationDetail.text = locationDetail ?: "No Address Found"

        if (currentLocation != null && latLng.latitude != 0.0 && latLng.longitude != 0.0) {
            val targetLocation = Location("").apply {
                latitude = latLng.latitude
                longitude = latLng.longitude
            }
            val distanceMeters = currentLocation!!.distanceTo(targetLocation)
            val distanceKm = distanceMeters / 1000f
            val decimalFormat = DecimalFormat("#.#")
            binding.distance.text = "${decimalFormat.format(distanceKm)} km"
        } else {
            binding.distance.text = "N/A"
        }
        bottomSheetBehavior.state = BottomSheetBehavior.STATE_EXPANDED
    }

    private fun hideNavigationBar() {
        window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                        View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                )
    }

    override fun onStart() {
        super.onStart()
        mapView.onStart()
    }

    override fun onStop() {
        super.onStop()
        mapView.onStop()
    }

    override fun onLowMemory() {
        super.onLowMemory()
        mapView.onLowMemory()
    }

    override fun onDestroy() {
        super.onDestroy()
        mapView.onDestroy()
    }
}