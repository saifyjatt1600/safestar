package com.example.safestarr.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.safestarr.adapeters.SavedLocationAdapter
import com.example.safestarr.bottomSheets.LocationInformationPicsBottomSheet
import com.example.safestarr.bottomSheets.SaveLocationDetailBottomSheet
import com.example.safestarr.dataModel.MyUnsafeLocation
import com.example.safestarr.dataModel.SearchedAndSavedLocation
import com.example.safestarr.databinding.ActivitySavedLocationBinding
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.GeoPoint
import com.google.firebase.firestore.ListenerRegistration

class SavedLocationActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySavedLocationBinding
    private lateinit var auth: FirebaseAuth
    private lateinit var firestore: FirebaseFirestore
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var adapter: SavedLocationAdapter
    private var currentLocation: Location? = null
    private var locationsListener: ListenerRegistration? = null
    private val TAG = "SavedLocationActivity"

    private val mapActivityLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            result.data?.let { data ->
                val latitude = data.getDoubleExtra("latitude", 0.0)
                val longitude = data.getDoubleExtra("longitude", 0.0)
                val address = data.getStringExtra("selected_address") ?: "Unknown Address"
                if (latitude != 0.0 && longitude != 0.0) {
                    saveLocationToFirestore(latitude, longitude, address, "saved")
                } else {
                    Log.w(TAG, "Invalid coordinates received: ($latitude, $longitude)")
                    Toast.makeText(this, "Invalid location data", Toast.LENGTH_SHORT).show()
                }
            }
        } else {
            Log.d(TAG, "Map activity returned with result code: ${result.resultCode}")
        }
    }

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            getCurrentLocation()
        } else {
            loadLocations(null)
            Toast.makeText(this, "Location permission denied", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivitySavedLocationBinding.inflate(layoutInflater)
        setContentView(binding.root)

        auth = FirebaseAuth.getInstance()
        firestore = FirebaseFirestore.getInstance()
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)

        hideNavigationBar()
        setupRecyclerView()
        setupListeners()
        checkLocationPermission()
    }

    private fun setupRecyclerView() {
        adapter = SavedLocationAdapter(
            locations = mutableListOf(),
            onItemClick = { location ->
                checkIfUnsafeLocation(location)
            }
        )
        binding.recyclerView.layoutManager = LinearLayoutManager(this)
        binding.recyclerView.adapter = adapter
    }

    private fun setupListeners() {
        binding.back.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        binding.fabButton.setOnClickListener {
            val intent = Intent(this, MainSearchActivity::class.java).apply {
                putExtra("caller", "SavedLocationActivity")
            }
            mapActivityLauncher.launch(intent)
        }
    }

    private fun checkLocationPermission() {
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            getCurrentLocation()
        } else {
            locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    private fun getCurrentLocation() {
        try {
            fusedLocationClient.lastLocation
                .addOnSuccessListener { location ->
                    currentLocation = location
                    loadLocations(location)
                    Log.d(TAG, "Current location: lat=${location?.latitude}, lng=${location?.longitude}")
                }
                .addOnFailureListener { e ->
                    loadLocations(null)
                    Log.e(TAG, "Failed to get current location", e)
                    Toast.makeText(this, "Failed to get current location", Toast.LENGTH_SHORT).show()
                }
        } catch (e: SecurityException) {
            loadLocations(null)
            Log.e(TAG, "Location permission required", e)
            Toast.makeText(this, "Location permission required", Toast.LENGTH_SHORT).show()
        }
    }

    private fun loadLocations(currentLocation: Location?) {
        val userId = auth.currentUser?.uid ?: run {
            Log.e(TAG, "No authenticated user")
            Toast.makeText(this, "User not authenticated", Toast.LENGTH_SHORT).show()
            return
        }

        // Remove previous listener to prevent duplicates
        locationsListener?.remove()

        // Load Home location
        firestore.collection("SearchedAndSavedLocations")
            .whereEqualTo("userId", userId)
            .whereEqualTo("type", "Home")
            .get()
            .addOnSuccessListener { snapshot ->
                val homeLocation = snapshot.documents.firstOrNull()?.toObject(SearchedAndSavedLocation::class.java)
                if (homeLocation != null) {
                    binding.myLocationDetails.text = homeLocation.formattedAddress
                    binding.myLocation.visibility = View.VISIBLE
                } else {
                    binding.myLocation.visibility = View.GONE
                }
            }
            .addOnFailureListener { e ->
                binding.myLocation.visibility = View.GONE
                Log.e(TAG, "Failed to load Home location: ${e.message}", e)
                Toast.makeText(this, "Failed to load Home location", Toast.LENGTH_SHORT).show()
            }

        // Load Work location
        firestore.collection("SearchedAndSavedLocations")
            .whereEqualTo("userId", userId)
            .whereEqualTo("type", "Work")
            .get()
            .addOnSuccessListener { snapshot ->
                val workLocation = snapshot.documents.firstOrNull()?.toObject(SearchedAndSavedLocation::class.java)
                if (workLocation != null) {
                    binding.workLocationDetails.text = workLocation.formattedAddress
                    binding.distance.text = calculateDistance(currentLocation, workLocation.coordinates)
                    binding.workLocation.visibility = View.VISIBLE
                } else {
                    binding.workLocation.visibility = View.GONE
                }
            }
            .addOnFailureListener { e ->
                binding.workLocation.visibility = View.GONE
                Log.e(TAG, "Failed to load Work location: ${e.message}", e)
                Toast.makeText(this, "Failed to load Work location", Toast.LENGTH_SHORT).show()
            }

        // Real-time listener for saved locations
        locationsListener = firestore.collection("SearchedAndSavedLocations")
            .whereEqualTo("userId", userId)
            .whereEqualTo("type", "saved")
            .orderBy("timestamp", com.google.firebase.firestore.Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.e(TAG, "Failed to listen for saved locations: ${error.message}", error)
                    Toast.makeText(this, "Failed to load saved locations", Toast.LENGTH_SHORT).show()
                    adapter.updateLocations(emptyList())
                    return@addSnapshotListener
                }

                val locations = snapshot?.toObjects(SearchedAndSavedLocation::class.java) ?: emptyList()
                if (currentLocation != null) {
                    locations.forEach { it.distance = calculateDistance(currentLocation, it.coordinates) }
                } else {
                    locations.forEach { it.distance = "N/A" }
                }
                adapter.updateLocations(locations)
                Log.d(TAG, "Loaded ${locations.size} saved locations in real-time")
            }
    }

    private fun saveLocationToFirestore(latitude: Double, longitude: Double, address: String, type: String) {
        val userId = auth.currentUser?.uid ?: run {
            Log.e(TAG, "No authenticated user")
            Toast.makeText(this, "User not authenticated", Toast.LENGTH_SHORT).show()
            return
        }

        if (latitude == 0.0 && longitude == 0.0) {
            Log.w(TAG, "Invalid coordinates: ($latitude, $longitude)")
            Toast.makeText(this, "Invalid location coordinates", Toast.LENGTH_SHORT).show()
            return
        }

        // Delete any existing location of the same type to avoid duplicates
        firestore.collection("SearchedAndSavedLocations")
            .whereEqualTo("userId", userId)
            .whereEqualTo("type", type)
            .get()
            .addOnSuccessListener { snapshot ->
                for (doc in snapshot.documents) {
                    doc.reference.delete()
                }

                // Save new location
                val location = SearchedAndSavedLocation(
                    Id = firestore.collection("SearchedAndSavedLocations").document().id,
                    coordinates = GeoPoint(latitude, longitude),
                    formattedAddress = address,
                    name = address.split(",")[0].trim().takeIf { it.isNotEmpty() } ?: "Unnamed Location",
                    type = type,
                    userId = userId,
                    timestamp = System.currentTimeMillis()
                )

                firestore.collection("SearchedAndSavedLocations")
                    .document(location.Id)
                    .set(location)
                    .addOnSuccessListener {
                        Log.d(TAG, "${type.replaceFirstChar { it.uppercase() }} location saved: $address")
                        Toast.makeText(this, "${type.replaceFirstChar { it.uppercase() }} location saved", Toast.LENGTH_SHORT).show()
                    }
                    .addOnFailureListener { e ->
                        Log.e(TAG, "Failed to save location: ${e.message}", e)
                        Toast.makeText(this, "Failed to save location", Toast.LENGTH_SHORT).show()
                    }
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Failed to check existing $type location: ${e.message}")
                Toast.makeText(this, "Failed to save location", Toast.LENGTH_SHORT).show()
            }
    }

    private fun calculateDistance(currentLocation: Location?, target: GeoPoint?): String {
        if (currentLocation == null || target == null) return "N/A"
        val targetLocation = Location("").apply {
            latitude = target.latitude
            longitude = target.longitude
        }
        val distanceKm = currentLocation.distanceTo(targetLocation) / 1000.0
        return if (distanceKm < 0.1) "< 0.1 km" else String.format("%.1f km", distanceKm)
    }

    private fun checkIfUnsafeLocation(location: SearchedAndSavedLocation) {
        val latitude = location.coordinates?.latitude ?: 0.0
        val longitude = location.coordinates?.longitude ?: 0.0

        firestore.collection("unsafeLocations")
            .whereEqualTo("latitude", latitude)
            .whereEqualTo("longitude", longitude)
            .get()
            .addOnSuccessListener { snapshot ->
                if (!snapshot.isEmpty) {
                    val unsafeLocation = snapshot.documents.first().toObject(MyUnsafeLocation::class.java)
                    unsafeLocation?.let {
                        fetchCurrentLocationForUnsafeLocation(it, location)
                    } ?: fetchCurrentLocationForBottomSheet(location)
                } else {
                    fetchCurrentLocationForBottomSheet(location)
                }
            }
            .addOnFailureListener {
                fetchCurrentLocationForBottomSheet(location)
            }
    }

    private fun fetchCurrentLocationForUnsafeLocation(unsafeLocation: MyUnsafeLocation, savedLocation: SearchedAndSavedLocation) {
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            fusedLocationClient.lastLocation
                .addOnSuccessListener { currentLoc: Location? ->
                    val currentLatitude = currentLoc?.latitude ?: 0.0
                    val currentLongitude = currentLoc?.longitude ?: 0.0
                    showLocationInformationPicsBottomSheet(unsafeLocation, currentLatitude, currentLongitude)
                }
                .addOnFailureListener {
                    showLocationInformationPicsBottomSheet(unsafeLocation, 0.0, 0.0)
                }
        } else {
            locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    private fun fetchCurrentLocationForBottomSheet(location: SearchedAndSavedLocation) {
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            fusedLocationClient.lastLocation
                .addOnSuccessListener { currentLoc: Location? ->
                    val currentLatitude = currentLoc?.latitude ?: 0.0
                    val currentLongitude = currentLoc?.longitude ?: 0.0
                    showSaveLocationDetailBottomSheet(location, currentLatitude, currentLongitude)
                }
                .addOnFailureListener {
                    showSaveLocationDetailBottomSheet(location, 0.0, 0.0)
                }
        } else {
            locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    private fun showLocationInformationPicsBottomSheet(
        unsafeLocation: MyUnsafeLocation,
        currentLatitude: Double,
        currentLongitude: Double
    ) {
        LocationInformationPicsBottomSheet.newInstance(
            location = unsafeLocation,
            currentLatitude = currentLatitude,
            currentLongitude = currentLongitude
        ).show(supportFragmentManager, "LocationInformationPicsSheet")
    }

    private fun showSaveLocationDetailBottomSheet(
        location: SearchedAndSavedLocation,
        currentLatitude: Double,
        currentLongitude: Double
    ) {
        if (!isFinishing) {
            val fragment = SaveLocationDetailBottomSheet()
            val args = Bundle().apply {
                putString("location_name", location.name)
                putString("location_address", location.formattedAddress)
                putDouble("latitude", location.coordinates?.latitude ?: 0.0)
                putDouble("longitude", location.coordinates?.longitude ?: 0.0)
                putString("location_type", "SAVED")
                putString("location_id", location.Id)
                putDouble("current_latitude", currentLatitude)
                putDouble("current_longitude", currentLongitude)
            }
            fragment.arguments = args
            fragment.show(supportFragmentManager, "SaveLocationSheet")
            Log.d(TAG, "SaveLocationDetailBottomSheet shown for location: ${location.name}, id=${location.Id}")
        } else {
            Log.w(TAG, "Activity is finishing, cannot show SaveLocationDetailBottomSheet")
        }
    }

    private fun hideNavigationBar() {
        window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                        View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                )
    }

    override fun onDestroy() {
        super.onDestroy()
        locationsListener?.remove()
        Log.d(TAG, "Activity destroyed, listener removed")
    }
}