package com.example.safestarr.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.provider.Settings
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresPermission
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.safestarr.adapeters.LocationHistoryAdapter
import com.example.safestarr.dataModel.SearchedAndSavedLocation
import com.example.safestarr.databinding.ActivitySearchLocationBinding
import com.example.safestarr.dialogs.DeleteHistoryDialog
import com.example.safestarr.utils.Functions
import com.example.safestarr.utils.SharedPref
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import java.io.IOException
import java.util.Date
import java.util.Locale
import java.util.UUID

class SearchLocationActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySearchLocationBinding
    private lateinit var sharedPrefs: SharedPref
    private lateinit var adapter: LocationHistoryAdapter
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private var searchHistoryListener: ListenerRegistration? = null
    private var myLocationListener: ListenerRegistration? = null
    private var locationCallback: LocationCallback? = null
    private var isLocationFetched = false
    private val currentHistoryItems = mutableListOf<SearchedAndSavedLocation>()
    private var currentLocation: Location? = null

    private val locationDetailLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            setResult(RESULT_OK, result.data)
            finish()
        }
    }

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        ) {
            fetchCurrentLocation()
        } else {
            binding.myLocationDetails.visibility = View.GONE
            adapter.notifyDataSetChanged()
            Toast.makeText(this, "Location permissions required", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        hideNavigationBar()
        enableEdgeToEdge()
        binding = ActivitySearchLocationBinding.inflate(layoutInflater)
        setContentView(binding.root)

        sharedPrefs = SharedPref(this)
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)

        val locationType = intent.getStringExtra("LOCATION_TYPE")
        binding.homeLocation.visibility = if (locationType == "HOME") View.VISIBLE else View.GONE
        binding.workLocation.visibility = if (locationType == "WORK") View.VISIBLE else View.GONE

        adapter = LocationHistoryAdapter(
            currentLocationProvider = { currentLocation },
            onItemClick = { selectedLocation ->
                val intent = Intent(this, LocationDetailActivity::class.java).apply {
                    putExtra("LOCATION_NAME", selectedLocation.name)
                    putExtra("LOCATION_ADDRESS", selectedLocation.formattedAddress)
                    putExtra("LATITUDE", selectedLocation.coordinates?.latitude ?: 0.0)
                    putExtra("LONGITUDE", selectedLocation.coordinates?.longitude ?: 0.0)
                    putExtra("LOCATION_TYPE", locationType)
                    putExtra("CURRENT_LATITUDE", currentLocation?.latitude ?: 0.0)
                    putExtra("CURRENT_LONGITUDE", currentLocation?.longitude ?: 0.0)
                }
                locationDetailLauncher.launch(intent)
            },
            onItemLongClick = { selectedLocation ->
                val dialog = DeleteHistoryDialog(
                    context = this,
                    historyId = selectedLocation.Id,
                    onDeleteSuccess = {
                        currentHistoryItems.removeAll { it.Id == selectedLocation.Id }
                        adapter.submitList(currentHistoryItems.toList())
                        Toast.makeText(this, "History item deleted", Toast.LENGTH_SHORT).show()
                    }
                )
                dialog.show()
            }
        )

        binding.rvHistory.layoutManager = LinearLayoutManager(this)
        binding.rvHistory.adapter = adapter
        adapter.submitList(emptyList())

        setupSearchHistoryListener()
        requestLocationPermissions()
        migrateMissingCoordinates()

        binding.search.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) {
                val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
                imm.showSoftInput(binding.search, InputMethodManager.SHOW_IMPLICIT)
            }
        }

        binding.search.isFocusable = true
        binding.search.isFocusableInTouchMode = true

        binding.search.setOnEditorActionListener { _, actionId, event ->
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH ||
                actionId == android.view.inputmethod.EditorInfo.IME_ACTION_DONE ||
                (event != null && event.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
            ) {
                Functions.loadingDialog(true, this)
                performSearch()
                binding.search.text.clear()
                val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
                imm.hideSoftInputFromWindow(binding.search.windowToken, 0)
                return@setOnEditorActionListener true
            }
            false
        }

        binding.back.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        binding.myLocationDetails.setOnClickListener {
            if (currentLocation == null) {
                isLocationFetched = false
                fetchCurrentLocation()
                Toast.makeText(this, "Retrying location fetch", Toast.LENGTH_SHORT).show()
            } else {
                val location = currentHistoryItems.find { it.type == "saved" }
                if (location != null) {
                    val intent = Intent(this, LocationDetailActivity::class.java).apply {
                        putExtra("LOCATION_NAME", location.name)
                        putExtra("LOCATION_ADDRESS", location.formattedAddress)
                        putExtra("LATITUDE", location.coordinates?.latitude ?: 0.0)
                        putExtra("LONGITUDE", location.coordinates?.longitude ?: 0.0)
                        putExtra("LOCATION_TYPE", locationType)
                        putExtra("CURRENT_LATITUDE", currentLocation?.latitude ?: 0.0)
                        putExtra("CURRENT_LONGITUDE", currentLocation?.longitude ?: 0.0)
                    }
                    locationDetailLauncher.launch(intent)
                }
            }
        }
    }

    private fun requestLocationPermissions() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        ) {
            fetchCurrentLocation()
        } else {
            locationPermissionLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
        }
    }

    private fun fetchCurrentLocation() {
        if (isLocationFetched) return

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        ) {
            val locationManager = getSystemService(LOCATION_SERVICE) as LocationManager
            if (!locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) &&
                !locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
            ) {
                showEnableLocationDialog()
                return
            }

            val googleApiAvailability = GoogleApiAvailability.getInstance()
            val resultCode = googleApiAvailability.isGooglePlayServicesAvailable(this)
            if (resultCode != ConnectionResult.SUCCESS) {
                if (googleApiAvailability.isUserResolvableError(resultCode)) {
                    googleApiAvailability.getErrorDialog(this, resultCode, 9000)?.show()
                } else {
                    Toast.makeText(this, "Google Play Services not available", Toast.LENGTH_SHORT).show()
                    binding.myLocationDetails.visibility = View.GONE
                    adapter.notifyDataSetChanged()
                }
                return
            }

            fusedLocationClient.lastLocation.addOnSuccessListener { location ->
                if (location != null) {
                    isLocationFetched = true
                    currentLocation = location
                    convertLocationToAddress(location.latitude, location.longitude)
                    adapter.notifyDataSetChanged()
                } else {
                    requestLocationUpdates()
                }
            }.addOnFailureListener {
                requestLocationUpdates()
            }
        } else {
            Toast.makeText(this, "Location permissions required", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showEnableLocationDialog() {
        AlertDialog.Builder(this)
            .setTitle("Enable Location Services")
            .setMessage("Location services are disabled. Please enable GPS or network location to fetch your current location.")
            .setPositiveButton("Settings") { _, _ ->
                startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            }
            .setNegativeButton("Cancel") { dialog, _ ->
                dialog.dismiss()
                binding.myLocationDetails.visibility = View.GONE
                adapter.notifyDataSetChanged()
                Toast.makeText(this, "Location services required", Toast.LENGTH_SHORT).show()
            }
            .setCancelable(false)
            .show()
    }

    @RequiresPermission(allOf = [Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION])
    private fun requestLocationUpdates() {
        val locationRequest = LocationRequest.create().apply {
            interval = 10000
            fastestInterval = 5000
            priority = LocationRequest.PRIORITY_HIGH_ACCURACY
            numUpdates = 1
        }

        locationCallback = object : LocationCallback() {
            override fun onLocationResult(locationResult: LocationResult) {
                locationResult.lastLocation?.let { location ->
                    isLocationFetched = true
                    currentLocation = location
                    convertLocationToAddress(location.latitude, location.longitude)
                    adapter.notifyDataSetChanged()
                } ?: run {
                    binding.myLocationDetails.visibility = View.GONE
                    Toast.makeText(this@SearchLocationActivity, "Unable to get location", Toast.LENGTH_SHORT).show()
                    adapter.notifyDataSetChanged()
                }
            }
        }

        try {
            fusedLocationClient.requestLocationUpdates(locationRequest, locationCallback!!, Looper.getMainLooper())

        } catch (e: Exception) {
            Toast.makeText(this, "Failed to fetch location", Toast.LENGTH_SHORT).show()
            binding.myLocationDetails.visibility = View.GONE
            adapter.notifyDataSetChanged()
        }
    }

    private fun convertLocationToAddress(latitude: Double, longitude: Double) {
        val geocoder = Geocoder(this, Locale.getDefault())
        try {
            val addresses = geocoder.getFromLocation(latitude, longitude, 1)
            if (!addresses.isNullOrEmpty()) {
                val address = addresses[0]
                val addressLine = address.getAddressLine(0) ?: "No Address Found"
                val name = address.featureName ?: "Current Location"
                saveCurrentLocationToFirestore(name, addressLine, latitude, longitude)
            } else {
                binding.myLocationDetails.visibility = View.GONE
                Toast.makeText(this, "Unable to find address", Toast.LENGTH_SHORT).show()
            }
        } catch (e: IOException) {
            binding.myLocationDetails.visibility = View.GONE
            Toast.makeText(this, "Geocoder service unavailable", Toast.LENGTH_SHORT).show()
        }
    }

    private fun saveCurrentLocationToFirestore(name: String, address: String, latitude: Double, longitude: Double) {
        val userId = FirebaseAuth.getInstance().currentUser?.uid ?: run {
            binding.myLocationDetails.visibility = View.GONE
            return
        }
        val db = FirebaseFirestore.getInstance()
        val location = SearchedAndSavedLocation(
            Id = userId,
            coordinates = com.google.firebase.firestore.GeoPoint(latitude, longitude),
            formattedAddress = address,
            name = name,
            type = "saved",
            userId = userId,
            time = Date()
        )

        db.collection("SearchedAndSavedLocations")
            .document(userId)
            .set(location)
            .addOnFailureListener {
                binding.myLocationDetails.visibility = View.GONE
            }
    }

    private fun setupSearchHistoryListener() {
        val userId = FirebaseAuth.getInstance().currentUser?.uid ?: run {
            adapter.submitList(emptyList())
            return
        }
        val db = FirebaseFirestore.getInstance()

        db.collection("SearchedAndSavedLocations")
            .whereEqualTo("userId", userId)
            .whereEqualTo("type", "searched")
            .get()
            .addOnSuccessListener { snapshot ->
                val locations = snapshot.toObjects(SearchedAndSavedLocation::class.java)
                currentHistoryItems.clear()
                currentHistoryItems.addAll(locations)
                adapter.submitList(currentHistoryItems.toList())
            }
            .addOnFailureListener {
                Toast.makeText(this, "Failed to load history", Toast.LENGTH_SHORT).show()
            }

        searchHistoryListener = db.collection("SearchedAndSavedLocations")
            .whereEqualTo("userId", userId)
            .whereEqualTo("type", "searched")
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) {
                    Toast.makeText(this, "Failed to update history", Toast.LENGTH_SHORT).show()
                    currentHistoryItems.clear()
                    adapter.submitList(emptyList())
                    return@addSnapshotListener
                }

                val locations = snapshot.toObjects(SearchedAndSavedLocation::class.java)
                currentHistoryItems.clear()
                currentHistoryItems.addAll(locations)
                adapter.submitList(currentHistoryItems.toList())
            }

        myLocationListener = db.collection("SearchedAndSavedLocations")
            .document(userId)
            .addSnapshotListener { snapshot, error ->
                if (error != null || !snapshot!!.exists()) {
                    binding.myLocationDetails.visibility = View.GONE
                    return@addSnapshotListener
                }

                val location = snapshot.toObject(SearchedAndSavedLocation::class.java)
                if (location != null && location.type == "saved") {
                    binding.myLocationDetails.text = location.formattedAddress
                    binding.myLocationDetails.visibility = View.VISIBLE
                } else {
                    binding.myLocationDetails.visibility = View.GONE
                }
            }
    }

    private fun migrateMissingCoordinates() {
        val userId = FirebaseAuth.getInstance().currentUser?.uid ?: return
        val db = FirebaseFirestore.getInstance()
        db.collection("SearchedAndSavedLocations")
            .whereEqualTo("userId", userId)
            .whereEqualTo("type", "searched")
            .whereEqualTo("coordinates", null)
            .get()
            .addOnSuccessListener { snapshot ->
                snapshot.documents.forEach { doc ->
                    val loc = doc.toObject(SearchedAndSavedLocation::class.java)
                    if (loc != null && loc.formattedAddress.isNotEmpty()) {
                        val geocoder = Geocoder(this, Locale.getDefault())
                        try {
                            val addresses = geocoder.getFromLocationName(loc.formattedAddress, 1)
                            if (!addresses.isNullOrEmpty()) {
                                val address = addresses[0]
                                db.collection("SearchedAndSavedLocations")
                                    .document(loc.Id)
                                    .update("coordinates", com.google.firebase.firestore.GeoPoint(address.latitude, address.longitude))
                            }
                        } catch (e: IOException) {
                        }
                    }
                }
            }
    }

    private fun performSearch() {
        val searchText = binding.search.text.toString().trim()
        if (searchText.isEmpty()) {
            Functions.loadingDialog(false, this)
            Toast.makeText(this, "Please enter a location", Toast.LENGTH_SHORT).show()
            return
        }

        val userId = FirebaseAuth.getInstance().currentUser?.uid ?: run {
            Functions.loadingDialog(false, this)
            Toast.makeText(this, "User not authenticated", Toast.LENGTH_SHORT).show()
            return
        }
        val db = FirebaseFirestore.getInstance()
        val locationType = intent.getStringExtra("LOCATION_TYPE")

        db.collection("SearchedAndSavedLocations")
            .whereEqualTo("userId", userId)
            .whereEqualTo("type", "searched")
            .whereEqualTo("name", searchText)
            .get()
            .addOnSuccessListener { snapshot ->
                Functions.loadingDialog(false, this)
                if (!snapshot.isEmpty) {
                    val location = snapshot.toObjects(SearchedAndSavedLocation::class.java).first()
                    val intent = Intent(this, LocationDetailActivity::class.java).apply {
                        putExtra("LOCATION_NAME", location.name)
                        putExtra("LOCATION_ADDRESS", location.formattedAddress)
                        putExtra("LATITUDE", location.coordinates?.latitude ?: 0.0)
                        putExtra("LONGITUDE", location.coordinates?.longitude ?: 0.0)
                        putExtra("LOCATION_TYPE", locationType)
                        putExtra("CURRENT_LATITUDE", currentLocation?.latitude ?: 0.0)
                        putExtra("CURRENT_LONGITUDE", currentLocation?.longitude ?: 0.0)
                    }
                    locationDetailLauncher.launch(intent)
                    binding.search.text.clear()
                } else {
                    performGeocoderSearch(searchText, locationType)
                }
            }
            .addOnFailureListener {
                Functions.loadingDialog(false, this)
                Toast.makeText(this, "Failed to check search history", Toast.LENGTH_SHORT).show()
                performGeocoderSearch(searchText, locationType)
            }
    }

    private fun performGeocoderSearch(searchText: String, locationType: String?) {
        val geocoder = Geocoder(this, Locale.getDefault())
        try {
            val addresses = geocoder.getFromLocationName(searchText, 1)
            if (!addresses.isNullOrEmpty()) {
                val address = addresses[0]
                val latitude = address.latitude
                val longitude = address.longitude
                if (latitude == 0.0 && longitude == 0.0) {
                    Functions.loadingDialog(false, this)
                    Toast.makeText(this, "Invalid location coordinates", Toast.LENGTH_SHORT).show()
                    return
                }
                val addressLine = address.getAddressLine(0) ?: "No Address Found"

                saveSearchToFirestore(searchText, addressLine, latitude, longitude) { newLocation ->
                    currentHistoryItems.add(0, newLocation)
                    adapter.submitList(currentHistoryItems.toList())
                }

                val intent = Intent(this, LocationDetailActivity::class.java).apply {
                    putExtra("LOCATION_NAME", searchText)
                    putExtra("LOCATION_ADDRESS", addressLine)
                    putExtra("LATITUDE", latitude)
                    putExtra("LONGITUDE", longitude)
                    putExtra("LOCATION_TYPE", locationType)
                    putExtra("CURRENT_LATITUDE", currentLocation?.latitude ?: 0.0)
                    putExtra("CURRENT_LONGITUDE", currentLocation?.longitude ?: 0.0)
                }
                locationDetailLauncher.launch(intent)
                Functions.loadingDialog(false, this)
                binding.search.text.clear()
            } else {
                Functions.loadingDialog(false, this)
                Toast.makeText(this, "Location not found", Toast.LENGTH_SHORT).show()
            }
        } catch (e: IOException) {
            Functions.loadingDialog(false, this)
            Toast.makeText(this, "Failed to fetch location", Toast.LENGTH_SHORT).show()
        }
    }

    private fun saveSearchToFirestore(
        name: String,
        address: String,
        latitude: Double,
        longitude: Double,
        onSuccess: (SearchedAndSavedLocation) -> Unit
    ) {
        val userId = FirebaseAuth.getInstance().currentUser?.uid ?: return
        val db = FirebaseFirestore.getInstance()
        val location = SearchedAndSavedLocation(
            Id = UUID.randomUUID().toString(),
            coordinates = com.google.firebase.firestore.GeoPoint(latitude, longitude),
            formattedAddress = address,
            name = name,
            type = "searched",
            userId = userId,
            time = Date()
        )

        db.collection("SearchedAndSavedLocations")
            .document(location.Id)
            .set(location)
            .addOnSuccessListener {
                onSuccess(location)
            }
            .addOnFailureListener {
                Toast.makeText(this, "Failed to save search history", Toast.LENGTH_SHORT).show()
            }
    }

    override fun onDestroy() {
        super.onDestroy()
        searchHistoryListener?.remove()
        myLocationListener?.remove()
        locationCallback?.let { fusedLocationClient.removeLocationUpdates(it) }
    }

    private fun hideNavigationBar() {
        window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                        View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                )
    }
}