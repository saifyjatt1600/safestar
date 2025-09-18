package com.example.safestarr.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Geocoder
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.example.safestarr.R
import com.example.safestarr.databinding.ActivityMapsBinding
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.OnMapReadyCallback
import com.google.android.gms.maps.SupportMapFragment
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MarkerOptions
import java.io.IOException
import java.util.Locale

class MapsActivity : AppCompatActivity(), OnMapReadyCallback {

    private lateinit var mMap: GoogleMap
    private lateinit var binding: ActivityMapsBinding
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private var selectedAddress: String = ""
    private var selectedLatLng: LatLng? = null
    private val TAG = "MapsActivity"

    private val locationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
            if (isGranted) {
                getUserLocation()
            } else {
                val defaultLocation = LatLng(30.3753, 69.3451)
                selectedLatLng = defaultLocation
                mMap.moveCamera(CameraUpdateFactory.newLatLngZoom(defaultLocation, 10f))
                mMap.addMarker(
                    MarkerOptions()
                        .position(defaultLocation)
                        .title("Default Location")
                )
                getAddressFromLatLng(defaultLocation)
                Toast.makeText(
                    this,
                    "Location permission denied. Using default location.",
                    Toast.LENGTH_SHORT
                ).show()
                Log.w(TAG, "Location permission denied, using default location")
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        hideNavigationBar()

        binding = ActivityMapsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)

        val mapFragment = supportFragmentManager.findFragmentById(R.id.map) as SupportMapFragment
        mapFragment.getMapAsync(this)

        binding.ivBack.setOnClickListener {
            setResult(RESULT_CANCELED)
            finish()
        }

        binding.btnSave.setOnClickListener {
            if (selectedLatLng != null && selectedAddress.isNotEmpty()) {
                val resultIntent = Intent().apply {
                    putExtra("latitude", selectedLatLng!!.latitude)
                    putExtra("longitude", selectedLatLng!!.longitude)
                    putExtra("selected_address", selectedAddress)
                }
                Log.d(
                    TAG,
                    "Saving: Lat=${selectedLatLng!!.latitude}, Lng=${selectedLatLng!!.longitude}, Address=$selectedAddress"
                )
                setResult(RESULT_OK, resultIntent)
                finish()
            } else {
                Log.w(TAG, "Save failed: LatLng=$selectedLatLng, Address=$selectedAddress")
                Toast.makeText(this, "Please select a valid location", Toast.LENGTH_SHORT).show()
            }
        }

        binding.cvSearch.setOnClickListener {
            val locationName = binding.searchView.text.toString().trim()
            if (locationName.isNotEmpty()) {
                searchLocation(locationName)
            } else {
                Toast.makeText(this, "Please enter a location", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onMapReady(googleMap: GoogleMap) {
        mMap = googleMap
        mMap.uiSettings.isMyLocationButtonEnabled = true

        val caller = intent.getStringExtra("caller")
        val currentLat = intent.getDoubleExtra("current_lat", 0.0)
        val currentLng = intent.getDoubleExtra("current_lng", 0.0)
        val passedAddress = intent.getStringExtra("selected_address")

        if (currentLat != 0.0 && currentLng != 0.0) {
            selectedLatLng = LatLng(currentLat, currentLng)
            mMap.clear()
            mMap.addMarker(
                MarkerOptions()
                    .position(selectedLatLng!!)
                    .title(passedAddress ?: "Selected Location")
            )
            mMap.moveCamera(CameraUpdateFactory.newLatLngZoom(selectedLatLng!!, 15f))
            selectedAddress = passedAddress ?: ""

            if (selectedAddress.isEmpty()) {
                getAddressFromLatLng(selectedLatLng!!)
            } else {
                Toast.makeText(this, "Location: $selectedAddress", Toast.LENGTH_SHORT).show()
                Log.d(TAG, "Loaded passed location: $selectedAddress at ($currentLat, $currentLng)")
            }
        } else {
            checkLocationPermission()
        }

        mMap.setOnMapClickListener { latLng ->
            mMap.clear()
            selectedLatLng = latLng
            mMap.addMarker(
                MarkerOptions()
                    .position(latLng)
                    .title("Selected Location")
            )
            mMap.animateCamera(CameraUpdateFactory.newLatLngZoom(latLng, 15f))
            getAddressFromLatLng(latLng)
            Log.d(TAG, "Map clicked: Lat=${latLng.latitude}, Lng=${latLng.longitude}")
        }
    }

    private fun checkLocationPermission() {
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            getUserLocation()
        } else {
            locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    private fun getUserLocation() {
        try {
            mMap.isMyLocationEnabled = true
            fusedLocationClient.lastLocation.addOnSuccessListener { location ->
                if (location != null) {
                    selectedLatLng = LatLng(location.latitude, location.longitude)
                    mMap.clear()
                    mMap.addMarker(
                        MarkerOptions()
                            .position(selectedLatLng!!)
                            .title("Current Location")
                    )
                    mMap.moveCamera(CameraUpdateFactory.newLatLngZoom(selectedLatLng!!, 15f))
                    getAddressFromLatLng(selectedLatLng!!)
                    Log.d(TAG, "User location: Lat=${location.latitude}, Lng=${location.longitude}")
                } else {
                    val defaultLocation = LatLng(30.3753, 69.3451)
                    selectedLatLng = defaultLocation
                    mMap.clear()
                    mMap.moveCamera(CameraUpdateFactory.newLatLngZoom(defaultLocation, 10f))
                    mMap.addMarker(
                        MarkerOptions()
                            .position(defaultLocation)
                            .title("Default Location")
                    )
                    getAddressFromLatLng(defaultLocation)
                    Toast.makeText(
                        this,
                        "Unable to get current location. Using default location.",
                        Toast.LENGTH_SHORT
                    ).show()
                    Log.w(TAG, "Last known location is null")
                }
            }.addOnFailureListener { e ->
                Log.e(TAG, "Failed to get location: ${e.message}")
                val defaultLocation = LatLng(30.3753, 69.3451)
                selectedLatLng = defaultLocation
                mMap.clear()
                mMap.moveCamera(CameraUpdateFactory.newLatLngZoom(defaultLocation, 10f))
                mMap.addMarker(
                    MarkerOptions()
                        .position(defaultLocation)
                        .title("Default Location")
                )
                getAddressFromLatLng(defaultLocation)
                Toast.makeText(
                    this,
                    "Failed to get location. Using default location.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "Location permission error: ${e.message}")
            val defaultLocation = LatLng(30.3753, 69.3451)
            selectedLatLng = defaultLocation
            mMap.clear()
            mMap.moveCamera(CameraUpdateFactory.newLatLngZoom(defaultLocation, 10f))
            mMap.addMarker(
                MarkerOptions()
                    .position(defaultLocation)
                    .title("Default Location")
            )
            getAddressFromLatLng(defaultLocation)
            Toast.makeText(
                this,
                "Location permission required. Using default location.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun getAddressFromLatLng(latLng: LatLng) {
        val geocoder = Geocoder(this, Locale.getDefault())
        try {
            val addresses = geocoder.getFromLocation(latLng.latitude, latLng.longitude, 1)
            if (!addresses.isNullOrEmpty()) {
                selectedAddress = addresses[0].getAddressLine(0) ?: "Unknown Address"
                Toast.makeText(this, "Selected: $selectedAddress", Toast.LENGTH_SHORT).show()
                Log.d(
                    TAG,
                    "Address resolved: $selectedAddress for Lat=${latLng.latitude}, Lng=${latLng.longitude}"
                )
            } else {
                selectedAddress = "Unknown Address"
                Toast.makeText(this, "Address Not Found", Toast.LENGTH_SHORT).show()
                Log.w(TAG, "No address found for Lat=${latLng.latitude}, Lng=${latLng.longitude}")
            }
        } catch (e: IOException) {
            Log.e(TAG, "Geocoding failed: ${e.message}")
            selectedAddress = "Unknown Address"
            Toast.makeText(this, "Failed to get address", Toast.LENGTH_SHORT).show()
        }
    }

    private fun searchLocation(locationName: String) {
        val geocoder = Geocoder(this, Locale.getDefault())
        try {
            val addresses = geocoder.getFromLocationName(locationName, 1)
            if (!addresses.isNullOrEmpty()) {
                val address = addresses[0]
                selectedLatLng = LatLng(address.latitude, address.longitude)
                mMap.clear()
                mMap.addMarker(
                    MarkerOptions()
                        .position(selectedLatLng!!)
                        .title(locationName)
                )
                mMap.moveCamera(CameraUpdateFactory.newLatLngZoom(selectedLatLng!!, 15f))
                selectedAddress = address.getAddressLine(0) ?: "Unknown Address"
                Toast.makeText(this, "Location Found: $selectedAddress", Toast.LENGTH_SHORT).show()
                Log.d(
                    TAG,
                    "Search result: Lat=${selectedLatLng!!.latitude}, Lng=${selectedLatLng!!.longitude}, Address=$selectedAddress"
                )
            } else {
                Toast.makeText(this, "No Location Found", Toast.LENGTH_SHORT).show()
                Log.w(TAG, "Search failed: No location found for '$locationName'")
            }
        } catch (e: IOException) {
            Log.e(TAG, "Search failed: ${e.message}")
            Toast.makeText(this, "Failed to search location", Toast.LENGTH_SHORT).show()
        }
    }

    private fun hideNavigationBar() {
        window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                )
    }

    override fun onBackPressed() {
        setResult(RESULT_CANCELED)
        super.onBackPressed()
    }
}