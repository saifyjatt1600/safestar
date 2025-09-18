package com.example.safestarr.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.safestarr.adapeters.Suggestion
import com.example.safestarr.adapeters.SuggestionAdapter
import com.example.safestarr.bottomSheets.SaveLocationDetailBottomSheet
import com.example.safestarr.dataModel.SearchedAndSavedLocation
import com.example.safestarr.databinding.ActivityMainSearchBinding
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.GeoPoint
import com.mapbox.api.geocoding.v5.MapboxGeocoding
import com.mapbox.api.geocoding.v5.models.CarmenFeature
import com.mapbox.api.geocoding.v5.models.GeocodingResponse
import com.mapbox.geojson.Point
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import java.math.BigInteger
import java.security.MessageDigest
import java.util.Locale

class MainSearchActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainSearchBinding
    private lateinit var auth: FirebaseAuth
    private lateinit var firestore: FirebaseFirestore
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var adapter: SuggestionAdapter
    private var currentLocation: Location? = null
    private val TAG = "MainSearchActivity"
    private val handler = Handler(Looper.getMainLooper())
    private var searchRunnable: Runnable? = null
    private var isFromSavedLocationActivity = false
    private val COORDINATE_PRECISION = 0.0001

    private val mapActivityLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            result.data?.let { data ->
                val latitude = data.getDoubleExtra("latitude", 0.0)
                val longitude = data.getDoubleExtra("longitude", 0.0)
                val address = data.getStringExtra("selected_address") ?: "Unknown Address"
                if (latitude != 0.0 && longitude != 0.0) {
                    Log.d(
                        TAG,
                        "Received from MapboxMapActivity: Lat=$latitude, Lng=$longitude, Address=$address"
                    )
                    if (isFromSavedLocationActivity) {
                        // Return data to SavedLocationActivity
                        setResult(RESULT_OK, Intent().apply {
                            putExtra("latitude", latitude)
                            putExtra("longitude", longitude)
                            putExtra("selected_address", address)
                        })
                        finish()
                    } else {
                        // Show SaveLocationDetailBottomSheet for other cases
                        showSaveLocationDetailBottomSheet(latitude, longitude, address)
                    }
                } else {
                    Log.w(TAG, "Invalid coordinates received: ($latitude, $longitude)")
                    Toast.makeText(this, "Invalid location data", Toast.LENGTH_SHORT).show()
                }
            }
        } else {
            Log.d(TAG, "MapboxMapActivity returned with result code: ${result.resultCode}")
            if (isFromSavedLocationActivity) {
                setResult(RESULT_CANCELED)
                finish()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityMainSearchBinding.inflate(layoutInflater)
        setContentView(binding.root)

        auth = FirebaseAuth.getInstance()
        firestore = FirebaseFirestore.getInstance()
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)

        val caller = intent.getStringExtra("caller")
        isFromSavedLocationActivity = caller == "SavedLocationActivity"
        if (isFromSavedLocationActivity) {
            binding.categories.visibility = View.GONE
            updateSeparatorConstraints()
        }

        hideNavigationBar()
        setupRecyclerView()
        setupListeners()
        checkLocationPermission()
    }

    private fun generateLocationId(latitude: Double, longitude: Double): String {
        val input = "$latitude,$longitude"
        val md = MessageDigest.getInstance("MD5")
        val digest = md.digest(input.toByteArray())
        return BigInteger(1, digest).toString(16).padStart(32, '0')
    }

    private fun showSaveLocationDetailBottomSheet(
        latitude: Double,
        longitude: Double,
        address: String
    ) {
        if (!isFinishing) {
            val userId = auth.currentUser?.uid
            if (userId == null) {
                Log.e(TAG, "No authenticated user, cannot check saved locations")
                Toast.makeText(this, "User not authenticated", Toast.LENGTH_SHORT).show()
                return
            }

            // Check if location is saved in Firestore
            firestore.collection("SearchedAndSavedLocations")
                .whereEqualTo("userId", userId)
                .get()
                .addOnSuccessListener { querySnapshot ->
                    var locationId: String? = null
                    var locationType = "searched"
                    for (document in querySnapshot.documents) {
                        val coordinates = document.get("coordinates") as? GeoPoint
                        if (coordinates != null &&
                            Math.abs(coordinates.latitude - latitude) < COORDINATE_PRECISION &&
                            Math.abs(coordinates.longitude - longitude) < COORDINATE_PRECISION
                        ) {
                            locationId = document.id
                            locationType = document.getString("type") ?: "saved"
                            Log.d(
                                TAG,
                                "Found saved location with ID: $locationId, type: $locationType"
                            )
                            break
                        }
                    }

                    if (locationId == null) {
                        locationId = generateLocationId(latitude, longitude)
                        Log.d(TAG, "Generated locationId for unsaved location: $locationId")
                    }

                    val fragment = SaveLocationDetailBottomSheet.newInstance(
                        locationName = address.split(",")[0].trim().takeIf { it.isNotEmpty() }
                            ?: "Unnamed Location",
                        locationAddress = address,
                        latitude = latitude,
                        longitude = longitude,
                        locationType = locationType,
                        currentLatitude = currentLocation?.latitude ?: 0.0,
                        currentLongitude = currentLocation?.longitude ?: 0.0,
                        locationId = locationId
                    )
                    fragment.show(supportFragmentManager, SaveLocationDetailBottomSheet.TAG)
                    Log.d(
                        TAG,
                        "SaveLocationDetailBottomSheet shown for: $address, locationId=$locationId, type=$locationType"
                    )
                }
                .addOnFailureListener { e ->
                    Log.e(TAG, "Failed to check saved locations: ${e.message}", e)
                    val locationId = generateLocationId(latitude, longitude)
                    val fragment = SaveLocationDetailBottomSheet.newInstance(
                        locationName = address.split(",")[0].trim().takeIf { it.isNotEmpty() }
                            ?: "Unnamed Location",
                        locationAddress = address,
                        latitude = latitude,
                        longitude = longitude,
                        locationType = "searched",
                        currentLatitude = currentLocation?.latitude ?: 0.0,
                        currentLongitude = currentLocation?.longitude ?: 0.0,
                        locationId = locationId
                    )
                    fragment.show(supportFragmentManager, SaveLocationDetailBottomSheet.TAG)
                    Log.d(
                        TAG,
                        "SaveLocationDetailBottomSheet shown for unsaved location: $address, locationId=$locationId"
                    )
                    Toast.makeText(this, "Failed to load saved locations", Toast.LENGTH_SHORT)
                        .show()
                }
        } else {
            Log.w(TAG, "Activity is finishing, cannot show SaveLocationDetailBottomSheet")
        }
    }

    private fun updateSeparatorConstraints() {
        val constraintLayout = binding.root as? ConstraintLayout
        constraintLayout?.let {
            val constraintSet = androidx.constraintlayout.widget.ConstraintSet()
            constraintSet.clone(it)
            constraintSet.clear(
                binding.seprator.id,
                androidx.constraintlayout.widget.ConstraintSet.TOP
            )
            constraintSet.connect(
                binding.seprator.id,
                androidx.constraintlayout.widget.ConstraintSet.TOP,
                if (binding.categories.visibility == View.VISIBLE) {
                    binding.categories.id
                } else {
                    binding.searchBar.id
                },
                androidx.constraintlayout.widget.ConstraintSet.BOTTOM,
                8
            )
            constraintSet.applyTo(it)
        }
    }

    private fun setupRecyclerView() {
        adapter = SuggestionAdapter(
            currentLocationProvider = { currentLocation },
            onItemClick = { suggestion ->
                Log.d(TAG, "Selected suggestion: ${suggestion.name}")
                if (!isFinishing) {
                    showSaveLocationDetailBottomSheet(
                        suggestion.point.latitude(),
                        suggestion.point.longitude(),
                        suggestion.formattedAddress
                    )
                } else {
                    Log.w(TAG, "Activity is finishing, cannot show SaveLocationDetailBottomSheet")
                }
            }
        )
        binding.rvHistory.layoutManager = LinearLayoutManager(this)
        binding.rvHistory.adapter = adapter
        binding.rvHistory.setItemViewCacheSize(50)
    }

    private fun setupListeners() {
        binding.savedLocations.setOnClickListener {
            startActivity(Intent(this, SavedLocationActivity::class.java))
        }

        binding.back.setOnClickListener {
            if (isFromSavedLocationActivity) {
                setResult(RESULT_CANCELED)
            }
            onBackPressedDispatcher.onBackPressed()
        }

        binding.moreCategories.setOnClickListener {
            startActivity(Intent(this, CategoriesActivity::class.java))
        }

        binding.sexualAssual.setOnClickListener {
            val intent = Intent(this, CategoriesActivity::class.java).apply {
                putExtra("category", "Registered Sex Offenders")
            }
            startActivity(intent)
        }

        binding.highCarTheft.setOnClickListener {
            val intent = Intent(this, CategoriesActivity::class.java).apply {
                putExtra("category", "High Car Theft Area")
            }
            startActivity(intent)
        }

        binding.highViolentCrime.setOnClickListener {
            val intent = Intent(this, CategoriesActivity::class.java).apply {
                putExtra("category", "High Violent Crime")
            }
            startActivity(intent)
        }

        binding.btnFindLocation.setOnClickListener {
            val intent = Intent(this, MapsActivity                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                  ::class.java).apply {
                putExtra(
                    "caller",
                    if (isFromSavedLocationActivity) "SavedLocationActivity" else "MainSearchActivity"
                )
            }
            mapActivityLauncher.launch(intent)
        }

        binding.searchBar.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus && !isFromSavedLocationActivity) {
                binding.categories.visibility = View.GONE
                updateSeparatorConstraints()
                Log.d(TAG, "Search bar focused, hiding categories")
            }
        }

        binding.searchBar.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}

            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val query = s.toString().trim()
                searchRunnable?.let { handler.removeCallbacks(it) }
                if (query.isNotEmpty()) {
                    if (!isFromSavedLocationActivity && binding.categories.visibility == View.VISIBLE) {
                        binding.categories.visibility = View.GONE
                        updateSeparatorConstraints()
                        Log.d(TAG, "Search bar has text, hiding categories")
                    }
                    searchRunnable = Runnable { fetchSuggestions(query) }
                    handler.postDelayed(searchRunnable!!, 500)
                } else {
                    if (!isFromSavedLocationActivity && binding.categories.visibility != View.VISIBLE) {
                        binding.categories.visibility = View.VISIBLE
                        updateSeparatorConstraints()
                        Log.d(TAG, "Search bar cleared, showing categories")
                    }
                    adapter.submitList(emptyList())
                    Log.d(TAG, "Search bar cleared, RecyclerView emptied")
                }
            }

            override fun afterTextChanged(s: android.text.Editable?) {}
        })

        binding.searchBar.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) {
                val query = binding.searchBar.text.toString().trim()
                if (query.isNotEmpty()) {
                    searchRunnable?.let { handler.removeCallbacks(it) }
                    fetchFamousLocations(query)
                } else {
                    if (!isFromSavedLocationActivity && binding.categories.visibility != View.VISIBLE) {
                        binding.categories.visibility = View.VISIBLE
                        updateSeparatorConstraints()
                        Log.d(TAG, "Search triggered with empty query, showing categories")
                    }
                    adapter.submitList(emptyList())
                    Log.d(TAG, "Search triggered with empty query, RecyclerView emptied")
                }
                true
            } else {
                false
            }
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
            requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), 100)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 100 && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            getCurrentLocation()
        } else {
            updateLocationViews(null)
            adapter.submitList(emptyList())
            Log.w(TAG, "Location permission denied")
        }
    }

    private fun getCurrentLocation() {
        try {
            fusedLocationClient.lastLocation.addOnSuccessListener { location ->
                currentLocation = location
                updateLocationViews(location)
                Log.d(
                    TAG,
                    "Current location: lat=${location?.latitude}, lng=${location?.longitude}"
                )
            }.addOnFailureListener { e ->
                updateLocationViews(null)
                Log.e(TAG, "Failed to get current location", e)
                Toast.makeText(this, "Failed to get current location", Toast.LENGTH_SHORT).show()
            }
        } catch (e: SecurityException) {
            updateLocationViews(null)
            Log.e(TAG, "Location permission error", e)
            Toast.makeText(this, "Location permission required", Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateLocationViews(currentLocation: Location?) {
        val userId = auth.currentUser?.uid ?: run {
            Log.e(TAG, "No authenticated user")
            Toast.makeText(this, "User not authenticated", Toast.LENGTH_SHORT).show()
            return
        }

        // Update current location
        if (currentLocation != null) {
            val geocoder = android.location.Geocoder(this, Locale.getDefault())
            try {
                @Suppress("DEPRECATION") // Geocoder.getFromLocation is deprecated but used for compatibility
                val addresses =
                    geocoder.getFromLocation(currentLocation.latitude, currentLocation.longitude, 1)
                binding.myLocationDetails.text =
                    addresses?.firstOrNull()?.getAddressLine(0) ?: "Unknown"
            } catch (e: Exception) {
                binding.myLocationDetails.text = "Unknown"
                Log.e(TAG, "Geocoder failed for current location", e)
            }
        } else {
            binding.myLocationDetails.text = "Set once and go"
        }

        // Fetch Work location from SearchedAndSavedLocations
        firestore.collection("SearchedAndSavedLocations")
            .whereEqualTo("userId", userId)
            .whereEqualTo("type", "Work")
            .get()
            .addOnSuccessListener { snapshot ->
                val workLocation =
                    snapshot.documents.firstOrNull()?.toObject(SearchedAndSavedLocation::class.java)
                if (workLocation != null) {
                    binding.workLocationDetails.text = workLocation.formattedAddress
                    binding.distance.text =
                        calculateDistance(currentLocation, workLocation.coordinates)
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
    }

    private fun fetchSuggestions(query: String) {
        Log.d(TAG, "Fetching autocomplete suggestions for query: $query")
        binding.rvHistory.visibility = View.GONE
        binding.progressBar.visibility = View.VISIBLE

        val suggestions = mutableListOf<Suggestion>()
        val mapboxGeocoding = MapboxGeocoding.builder()
            .accessToken(getString(com.example.safestarr.R.string.mapbox_access_token))
            .query(query)
            .autocomplete(true)
            .limit(10)
            .build()

        mapboxGeocoding.enqueueCall(object : Callback<GeocodingResponse> {
            override fun onResponse(
                call: Call<GeocodingResponse>,
                response: Response<GeocodingResponse>
            ) {
                val features = response.body()?.features()
                if (features != null && features.isNotEmpty()) {
                    Log.d(TAG, "Received ${features.size} geocoding suggestions")
                    features.forEachIndexed { index, feature ->
                        val placeName = feature.placeName() ?: return@forEachIndexed
                        val coordinates = feature.center()
                        if (coordinates != null) {
                            val suggestion = Suggestion(
                                id = feature.id() ?: generateLocationId(coordinates.latitude(), coordinates.longitude()),
                                name = feature.text() ?: "Unnamed Location",
                                formattedAddress = placeName,
                                point = coordinates
                            )
                            synchronized(suggestions) {
                                if (suggestions.none { it.id == suggestion.id }) {
                                    suggestions.add(suggestion)
                                    Log.d(TAG, "Added suggestion $index: ${suggestion.name}")
                                }
                            }
                        } else {
                            Log.w(TAG, "Skipping feature with null coordinates: ${feature.id()}")
                        }
                    }
                    adapter.submitList(suggestions.toList())
                    binding.rvHistory.visibility = View.VISIBLE
                    binding.progressBar.visibility = View.GONE
                    Log.d(TAG, "Final suggestions count: ${suggestions.size}")
                    if (suggestions.isEmpty()) {
                        Toast.makeText(this@MainSearchActivity, "No suggestions found", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    Log.w(TAG, "No suggestions found for query: $query")
                    binding.rvHistory.visibility = View.VISIBLE
                    binding.progressBar.visibility = View.GONE
                    adapter.submitList(emptyList())
                    Toast.makeText(this@MainSearchActivity, "No suggestions found", Toast.LENGTH_SHORT).show()
                }
            }

            override fun onFailure(call: Call<GeocodingResponse>, t: Throwable) {
                Log.e(TAG, "Failed to load suggestions: ${t.message}", t)
                binding.rvHistory.visibility = View.VISIBLE
                binding.progressBar.visibility = View.GONE
                adapter.submitList(emptyList())
                Toast.makeText(this@MainSearchActivity, "Failed to load suggestions", Toast.LENGTH_SHORT).show()
            }
        })
    }

    private fun fetchFamousLocations(query: String) {
        Log.d(TAG, "Fetching famous locations for query: $query")
        binding.rvHistory.visibility = View.GONE
        binding.progressBar.visibility = View.VISIBLE

        val suggestions = mutableListOf<Suggestion>()
        val mapboxGeocoding = MapboxGeocoding.builder()
            .accessToken(getString(com.example.safestarr.R.string.mapbox_access_token))
            .query(query)
            .autocomplete(true)
            .limit(10)
            .build()

        mapboxGeocoding.enqueueCall(object : Callback<GeocodingResponse> {
            override fun onResponse(
                call: Call<GeocodingResponse>,
                response: Response<GeocodingResponse>
            ) {
                val features = response.body()?.features()
                if (features != null && features.isNotEmpty()) {
                    Log.d(TAG, "Received ${features.size} geocoding suggestions")
                    features.forEachIndexed { index, feature ->
                        val placeName = feature.placeName() ?: return@forEachIndexed
                        val coordinates = feature.center()
                        if (coordinates != null) {
                            val suggestion = Suggestion(
                                id = feature.id() ?: generateLocationId(coordinates.latitude(), coordinates.longitude()),
                                name = feature.text() ?: "Unnamed Location",
                                formattedAddress = placeName,
                                point = coordinates
                            )
                            synchronized(suggestions) {
                                if (suggestions.none { it.id == suggestion.id }) {
                                    suggestions.add(suggestion)
                                    Log.d(TAG, "Added POI $index: ${suggestion.name}")
                                }
                            }
                        } else {
                            Log.w(TAG, "Skipping feature with null coordinates: ${feature.id()}")
                        }
                    }
                    adapter.submitList(suggestions.toList())
                    binding.rvHistory.visibility = View.VISIBLE
                    binding.progressBar.visibility = View.GONE
                    Log.d(TAG, "Final POI suggestions count: ${suggestions.size}")
                    if (suggestions.isEmpty()) {
                        Toast.makeText(this@MainSearchActivity, "No famous locations found", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    Log.w(TAG, "No famous locations found for query: $query")
                    binding.rvHistory.visibility = View.VISIBLE
                    binding.progressBar.visibility = View.GONE
                    adapter.submitList(emptyList())
                    Toast.makeText(this@MainSearchActivity, "No famous locations found", Toast.LENGTH_SHORT).show()
                }
            }

            override fun onFailure(call: Call<GeocodingResponse>, t: Throwable) {
                Log.e(TAG, "Failed to load famous locations: ${t.message}", t)
                binding.rvHistory.visibility = View.VISIBLE
                binding.progressBar.visibility = View.GONE
                adapter.submitList(emptyList())
                Toast.makeText(this@MainSearchActivity, "Failed to load famous locations", Toast.LENGTH_SHORT).show()
            }
        })
    }

    private fun calculateDistance(currentLocation: Location?, target: GeoPoint?): String {
        if (currentLocation == null || target == null) return "N/A"
        val targetLocation = Location("").apply {
            latitude = target.latitude
            longitude = target.longitude
        }
        val distanceInMeters = currentLocation.distanceTo(targetLocation) / 1000.0
        return "${String.format("%.1f", distanceInMeters)}km"
    }

    private fun hideNavigationBar() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.insetsController?.let {
                it.hide(WindowInsets.Type.navigationBars())
                it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (
                    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    )
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        searchRunnable?.let { handler.removeCallbacks(it) }
        Log.d(TAG, "Activity destroyed, searchRunnable cleared")
    }
}