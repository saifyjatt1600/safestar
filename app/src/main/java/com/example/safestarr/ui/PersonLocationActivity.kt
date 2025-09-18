package com.example.safestarr.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PorterDuff
import android.location.Geocoder
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresPermission
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.safestarr.R
import com.example.safestarr.dataModel.MyUnsafeLocation
import com.example.safestarr.databinding.ActivityPersonLocationBinding
import com.example.safestarr.utils.FireRef
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.OnMapReadyCallback
import com.google.android.gms.maps.SupportMapFragment
import com.google.android.gms.maps.model.BitmapDescriptor
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.android.gms.maps.model.Marker
import com.google.android.gms.maps.model.MarkerOptions
import com.google.android.gms.maps.model.Polyline
import com.google.android.gms.maps.model.PolylineOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.GeoPoint
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.util.Locale
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class PersonLocationActivity : AppCompatActivity(), OnMapReadyCallback {

    private lateinit var mMap: GoogleMap
    private lateinit var binding: ActivityPersonLocationBinding
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private var currentLatLng: LatLng? = null
    private var senderLatLng: LatLng? = null
    private val unsafeList = mutableListOf<MyUnsafeLocation>()
    private var unsafeListenerRegistration: ListenerRegistration? = null
    private var userMarker: Marker? = null
    private var senderMarker: Marker? = null
    private var currentRoute: Polyline? = null
    private var isMapReady = false
    private var pendingDefaultLocation = false
    private var userConcerns = listOf<String>()
    private var senderUid: String? = null

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) @RequiresPermission(allOf = [Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION]) { isGranted ->
        if (isGranted) {
            initializeMapWithLocations()
        } else {
            Toast.makeText(this, "Location permission denied", Toast.LENGTH_SHORT).show()
            if (isMapReady) {
                useDefaultLocation()
            } else {
                pendingDefaultLocation = true
            }
        }
    }

    companion object {
        private const val TAG = "PersonLocationActivity"
        private const val EARTH_RADIUS_KM = 6371.0
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityPersonLocationBinding.inflate(layoutInflater)
        setContentView(binding.root)

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)

        // Extract sender's location and UID from intent
        val senderLat = intent.getDoubleExtra("latitude", 0.0)
        val senderLng = intent.getDoubleExtra("longitude", 0.0)
        senderUid = intent.getStringExtra("senderUid")

        if (senderLat == 0.0 || senderLng == 0.0) {
            Log.e(TAG, "Invalid sender coordinates: ($senderLat, $senderLng)")
            Toast.makeText(this, "Sender location is missing", Toast.LENGTH_LONG).show()
            pendingDefaultLocation = true
        } else {
            senderLatLng = LatLng(senderLat, senderLng)
        }

        binding.toolbar.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        // Set up Go Now button click listener
        binding.goNowButton.setOnClickListener {
            val intent = Intent(this, LiveDriveActivity::class.java).apply {
                putExtra("latitude", senderLatLng?.latitude ?: 0.0)
                putExtra("longitude", senderLatLng?.longitude ?: 0.0)
                putExtra("senderUid", senderUid)
            }
            startActivity(intent)
        }

        // Fetch sender's name and address
        if (senderUid != null) {
            fetchSenderName(senderUid!!)
            if (senderLatLng != null) {
                fetchSenderAddress(senderLatLng!!)
            }
        } else {
            Log.w(TAG, "Sender UID is null, cannot fetch name")
            binding.personName.text = "Unknown User"
        }

        // Fetch user concerns
        fetchUserConcerns()

        val mapFragment = supportFragmentManager
            .findFragmentById(R.id.map) as SupportMapFragment
        mapFragment.getMapAsync(this)
    }

    private fun fetchSenderName(senderUid: String) {
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val userDoc = FirebaseFirestore.getInstance()
                    .collection("Users")
                    .document(senderUid)
                    .get()
                    .await()

                if (userDoc.exists()) {
                    val name = userDoc.getString("name") ?: "Unknown User"
                    withContext(Dispatchers.Main) {
                        binding.personName.text = name
                        Log.d(TAG, "Sender name fetched: $name")
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        binding.personName.text = "Unknown User"
                        Log.w(TAG, "Sender document not found for UID: $senderUid")
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error fetching sender name: ${e.message}", e)
                withContext(Dispatchers.Main) {
                    binding.personName.text = "Unknown User"
                    Toast.makeText(this@PersonLocationActivity, "Failed to fetch sender name", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun fetchSenderAddress(location: LatLng) {
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val geocoder = Geocoder(this@PersonLocationActivity, Locale.getDefault())
                val addresses = geocoder.getFromLocation(location.latitude, location.longitude, 1)
                val address = addresses?.firstOrNull()?.getAddressLine(0) ?: "Unknown Location"
                withContext(Dispatchers.Main) {
                    binding.personLocation.text = address
                    Log.d(TAG, "Sender address fetched: $address")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error fetching sender address: ${e.message}", e)
                withContext(Dispatchers.Main) {
                    binding.personLocation.text = "Unknown Location"
                    Toast.makeText(this@PersonLocationActivity, "Failed to fetch sender address", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun calculateDistance(start: LatLng, end: LatLng): String {
        val lat1 = Math.toRadians(start.latitude)
        val lon1 = Math.toRadians(start.longitude)
        val lat2 = Math.toRadians(end.latitude)
        val lon2 = Math.toRadians(end.longitude)

        val dLat = lat2 - lat1
        val dLon = lon2 - lon1

        val a = sin(dLat / 2) * sin(dLat / 2) +
                cos(lat1) * cos(lat2) * sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * asin(sqrt(a))
        val distanceKm = EARTH_RADIUS_KM * c

        return when {
            distanceKm < 1 -> String.format("%.0f m", distanceKm * 1000)
            else -> String.format("%.1f KM", distanceKm)
        }
    }

    private fun fetchUserConcerns() {
        val userId = FirebaseAuth.getInstance().currentUser?.uid
        if (userId == null) {
            Log.e(TAG, "No authenticated user, cannot fetch concerns")
            return
        }

        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val userDoc = FirebaseFirestore.getInstance()
                    .collection("Users")
                    .document(userId)
                    .get()
                    .await()

                if (userDoc.exists()) {
                    @Suppress("UNCHECKED_CAST")
                    userConcerns = userDoc.get("selectedConcerns") as? List<String> ?: emptyList()
                    Log.d(TAG, "User concerns fetched: $userConcerns")

                    withContext(Dispatchers.Main) {
                        if (userConcerns.isEmpty()) {
                            Toast.makeText(
                                this@PersonLocationActivity,
                                "No concerns selected, showing all unsafe locations",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                        // Load locations after getting concerns if map is ready
                        if (isMapReady && currentLatLng != null) {
                            loadLocationsOnMap()
                        }
                    }
                } else {
                    Log.w(TAG, "User document not found for UID: $userId")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error fetching user concerns: ${e.message}", e)
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        this@PersonLocationActivity,
                        "Failed to fetch user concerns",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    override fun onMapReady(googleMap: GoogleMap) {
        mMap = googleMap
        isMapReady = true
        mMap.uiSettings.isMyLocationButtonEnabled = true

        if (pendingDefaultLocation) {
            useDefaultLocation()
        } else {
            checkLocationPermission()
        }
    }

    private fun checkLocationPermission() {
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            initializeMapWithLocations()
        } else {
            locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    @RequiresPermission(allOf = [Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION])
    private fun initializeMapWithLocations() {
        fusedLocationClient.lastLocation.addOnSuccessListener { location ->
            if (location != null) {
                currentLatLng = LatLng(location.latitude, location.longitude)
                // Update distance if both locations are available
                if (senderLatLng != null) {
                    val distanceText = calculateDistance(currentLatLng!!, senderLatLng!!)
                    binding.distance.text = distanceText
                }
                loadLocationsOnMap()
                if (senderLatLng != null) {
                    fetchRoute(currentLatLng!!, senderLatLng!!)
                } else if (isMapReady) {
                    useDefaultLocation()
                } else {
                    pendingDefaultLocation = true
                }
            } else {
                Log.w(TAG, "Last location unavailable")
                if (isMapReady) {
                    useDefaultLocation()
                } else {
                    pendingDefaultLocation = true
                }
            }
        }.addOnFailureListener {
            Log.e(TAG, "Failed to get last location: ${it.message}")
            if (isMapReady) {
                useDefaultLocation()
            } else {
                pendingDefaultLocation = true
            }
        }
    }

    private fun useDefaultLocation() {
        val defaultLocation = LatLng(30.3753, 69.3451)
        currentLatLng = defaultLocation
        mMap.clear()
        mMap.addMarker(
            MarkerOptions()
                .position(defaultLocation)
                .title("Default Location")
                .icon(BitmapDescriptorFactory.fromResource(R.drawable.spot_start_point))
        )
        mMap.moveCamera(CameraUpdateFactory.newLatLngZoom(defaultLocation, 10f))
        Toast.makeText(this, "Unable to load location data", Toast.LENGTH_LONG).show()
        pendingDefaultLocation = false
        binding.distance.text = "N/A"
        binding.personLocation.text = "Unknown Location"
    }

    private fun loadLocationsOnMap() {
        unsafeList.clear()
        unsafeListenerRegistration = FireRef.unsafeLocations
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.e("DashboardActivity", "Failed to fetch unsafe locations: ${error.message}")
                    Toast.makeText(this, "Failed to load unsafe locations", Toast.LENGTH_SHORT)
                        .show()
                    updateMapMarkers(null)
                    return@addSnapshotListener
                }

                val locations = snapshot?.documents?.mapNotNull { doc ->
                    try {
                        val data = doc.data ?: return@mapNotNull null

                        // Handle both iOS and Android id formats
                        val locationId = data["id"] as? String
                            ?: data["Id"] as? String
                            ?: doc.id

                        // Handle both iOS (location) and Android (geoPoint) formats
                        val geoPoint = data["geoPoint"] as? GeoPoint
                            ?: data["location"] as? GeoPoint

                        // Handle imageURLs - iOS might have different format
                        val imageUrls = when (val urls = data["imageURLs"]) {
                            is List<*> -> urls.mapNotNull { it as? String }
                            is Array<*> -> urls.mapNotNull { it as? String }
                            else -> emptyList()
                        }

                        val location = MyUnsafeLocation(
                            id = locationId,
                            title = data["title"] as? String ?: "",
                            address = data["address"] as? String ?: "",
                            category = data["category"] as? String ?: "",
                            description = data["description"] as? String ?: "",
                            imageURLs = imageUrls,
                            categoryImage = data["categoryImage"] as? String ?: "",
                            status = data["status"] as? String ?: "pending",
                            uid = data["uid"] as? String ?: "",
                            geoPoint = geoPoint,
                            timestamp = data["timestamp"] as? com.google.firebase.Timestamp,
                            rating = when (val rating = data["rating"]) {
                                is Long -> rating.toInt()
                                is Double -> rating.toInt()
                                is Int -> rating
                                else -> 0
                            },
                            distance = data["distance"] as? String ?: "",
                            type = data["type"] as? String ?: "unSafeLocation",
                            placeId = data["placeId"] as? String
                        )

                        // Log each location for debugging
                        Log.d("DashboardActivity", "Location loaded: ${location.title}, Status: ${location.status}, GeoPoint: ${location.geoPoint}")

                        location
                    } catch (e: Exception) {
                        Log.e("DashboardActivity", "Error converting document ${doc.id}: ${e.message}")
                        null
                    }
                } ?: emptyList()

                // Filter by status - include both pending and approved
                val statusFilteredLocations = locations.filter {
                    it.status == "pending" || it.status == "approved"
                }

                // Filter by user concerns
                val finalFilteredLocations = if (userConcerns.isEmpty()) {
                    statusFilteredLocations
                } else {
                    statusFilteredLocations.filter { it.category in userConcerns }
                }

                // Detailed logging for debugging
                Log.d("DashboardActivity", "=== LOCATION LOADING SUMMARY ===")
                Log.d("DashboardActivity", "Total documents from Firestore: ${snapshot?.documents?.size}")
                Log.d("DashboardActivity", "Successfully converted locations: ${locations.size}")
                Log.d("DashboardActivity", "After status filter (pending/approved): ${statusFilteredLocations.size}")
                Log.d("DashboardActivity", "After user concerns filter: ${finalFilteredLocations.size}")

                // Log breakdown by status
                val pendingCount = locations.count { it.status == "pending" }
                val approvedCount = locations.count { it.status == "approved" }
                val otherStatusCount = locations.count { it.status != "pending" && it.status != "approved" }

                Log.d("DashboardActivity", "Status breakdown - Pending: $pendingCount, Approved: $approvedCount, Other: $otherStatusCount")

                // Log breakdown by platform (if we can identify)
                val androidLocations = locations.filter { it.geoPoint != null }
                val iosLocations = locations.size - androidLocations.size

                Log.d("DashboardActivity", "Platform breakdown - Android: ${androidLocations.size}, iOS: $iosLocations")

                // Log sample of location data for debugging
                locations.take(3).forEach { location ->
                    Log.d("DashboardActivity", "Sample location: Title=${location.title}, Status=${location.status}, HasGeoPoint=${location.geoPoint != null}")
                }

                updateMapMarkers(finalFilteredLocations)
            }
    }

    private fun updateMapMarkers(locations: List<MyUnsafeLocation>?) {
        mMap.clear()
        userMarker = null
        senderMarker = null
        currentRoute?.remove()
        currentRoute = null
        var validUnsafeLocations = 0

        if (currentLatLng != null) {
            userMarker = mMap.addMarker(
                MarkerOptions()
                    .position(currentLatLng!!)
                    .title("You")
                    .icon(BitmapDescriptorFactory.fromResource(R.drawable.spot_start_point))
                    .anchor(0.5f, 1.0f)
            )
        }

        if (senderLatLng != null) {
            senderMarker = mMap.addMarker(
                MarkerOptions()
                    .position(senderLatLng!!)
                    .title("Sender")
                    .icon(BitmapDescriptorFactory.fromResource(R.drawable.spot_end_point))
                    .anchor(0.5f, 1.0f)
            )
        }

        if (locations != null) {
            unsafeList.clear()
            locations.forEach { loc ->
                if (!unsafeList.any { it.id == loc.id }) {
                    unsafeList.add(loc)
                }
            }
        }

        unsafeList.forEach { loc ->
            if (loc.geoPoint == null) {
                Log.w(TAG, "Skipping invalid unsafe location: id=${loc.id}, title=${loc.title}")
                return@forEach
            }
            if (userConcerns.isEmpty() || loc.category in userConcerns) {
                val position = LatLng(loc.geoPoint.latitude, loc.geoPoint.longitude)
                mMap.addMarker(
                    MarkerOptions()
                        .position(position)
                        .title(loc.title)
                        .icon(getCategoryIcon(loc.category))
                )
                validUnsafeLocations++
                Log.d(
                    TAG,
                    "Marker added for unsafe location: id=${loc.id}, title=${loc.title}, position=($position)"
                )
            } else {
                Log.d(
                    TAG,
                    "Filtered out unsafe location: id=${loc.id}, category=${loc.category} not in concerns=$userConcerns"
                )
            }
        }

        if (validUnsafeLocations == 0 && locations?.isNotEmpty() == true) {
            Toast.makeText(this, "No valid unsafe locations found", Toast.LENGTH_SHORT).show()
        }

        if (currentLatLng != null && senderLatLng != null) {
            fetchRoute(currentLatLng!!, senderLatLng!!)
        }

        val boundsBuilder = LatLngBounds.Builder()
        if (currentLatLng != null) boundsBuilder.include(currentLatLng!!)
        if (senderLatLng != null) boundsBuilder.include(senderLatLng!!)
        unsafeList.forEach { loc ->
            if (loc.geoPoint != null) {
                boundsBuilder.include(LatLng(loc.geoPoint.latitude, loc.geoPoint.longitude))
            }
        }
        try {
            mMap.moveCamera(CameraUpdateFactory.newLatLngBounds(boundsBuilder.build(), 100))
        } catch (e: IllegalStateException) {
            mMap.moveCamera(
                CameraUpdateFactory.newLatLngZoom(currentLatLng ?: LatLng(30.3753, 69.3451), 10f)
            )
        }
    }

 /*   private fun getCategoryIcon(category: String): BitmapDescriptor {
        val categories = CategoryMarkersData.getCategories()
        val categoryData = categories.find { it.name == category }
        val resourceId = categoryData?.imageResId ?: R.drawable.ic_high_crime_area_marker
        return try {
            val bitmap = BitmapFactory.decodeResource(resources, resourceId)
            if (bitmap != null) {
                BitmapDescriptorFactory.fromBitmap(bitmap)
            } else {
                BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_RED)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load category icon for $category: ${e.message}")
            BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_RED)
        }
    }*/

    private fun getCategoryIcon(category: String): BitmapDescriptor {
        val color = when (category) {
            "Racially Discriminatory Area" -> Color.rgb(139, 69, 19)  // Brown
            "High Violent Crime" -> Color.RED  // Red
            "Car Jackings" -> Color.BLUE  // Blue
            "Historical Sundown Towns" -> Color.rgb(255, 165, 0)  // Orange
            "Sexual Assaults" -> Color.RED  // Red
            "High Crime Areas" -> Color.RED  // Red
            "Kidnappings" -> Color.rgb(255, 105, 180)  // Pink
            "High Car Theft Area" -> Color.GREEN  // Green
            else -> Color.RED  // Default to red
        }
        Log.d("DashboardActivity", "Category: $category, Assigned Color: $color")
        val drawable = ContextCompat.getDrawable(this, R.drawable.ic_star_filled_xml)
        val bitmap = Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable?.setBounds(0, 0, canvas.width, canvas.height)
        drawable?.setColorFilter(color, PorterDuff.Mode.SRC_IN)
        drawable?.draw(canvas)
        return BitmapDescriptorFactory.fromBitmap(bitmap)
    }

    private fun isNetworkAvailable(): Boolean {
        val connectivityManager = getSystemService(CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val activeNetwork = connectivityManager.activeNetworkInfo
        return activeNetwork != null && activeNetwork.isConnected
    }

    private fun fetchRoute(start: LatLng, end: LatLng) {
        lifecycleScope.launch {
            if (start.latitude == 0.0 || start.longitude == 0.0 || end.latitude == 0.0 || end.longitude == 0.0) {
                Toast.makeText(this@PersonLocationActivity, "Invalid coordinates", Toast.LENGTH_SHORT).show()
                mMap.addPolyline(
                    PolylineOptions()
                        .add(start, end)
                        .color(Color.parseColor("#EA4B07"))
                        .width(10f)
                )
                return@launch
            }

            if (!isNetworkAvailable()) {
                Toast.makeText(this@PersonLocationActivity, "No internet connection", Toast.LENGTH_SHORT).show()
                mMap.addPolyline(
                    PolylineOptions()
                        .add(start, end)
                        .color(Color.parseColor("#EA4B07"))
                        .width(10f)
                )
                return@launch
            }

            try {
                val directionsApi = Retrofit.Builder()
                    .baseUrl("https://maps.googleapis.com/")
                    .addConverterFactory(GsonConverterFactory.create())
                    .client(OkHttpClient.Builder().build())
                    .build()
                    .create(DirectionsApi::class.java)

                val response = withContext(Dispatchers.IO) {
                    directionsApi.getDirections(
                        origin = "${start.latitude},${start.longitude}",
                        destination = "${end.latitude},${end.longitude}",
                        mode = "driving",
                        apiKey = "AIzaSyAU_WeYjLv8UG8sa58i7GdVziv9N3iE-PQ",
                        alternatives = "true"
                    )
                }

                if (response.status == "OK" && response.routes?.isNotEmpty() == true) {
                    val shortestRoute = response.routes.minByOrNull { route ->
                        route.legs?.firstOrNull()?.distance?.value ?: Int.MAX_VALUE
                    }

                    shortestRoute?.let { route ->
                        val decodedPath = decodePolylinePoints(route.overview_polyline.points)
                        currentRoute?.remove()
                        currentRoute = mMap.addPolyline(
                            PolylineOptions()
                                .addAll(decodedPath)
                                .color(Color.parseColor("#EA4B07"))
                                .width(10f)
                        )
                    } ?: run {
                        Toast.makeText(this@PersonLocationActivity, "No valid routes available", Toast.LENGTH_LONG).show()
                        mMap.addPolyline(
                            PolylineOptions()
                                .add(start, end)
                                .color(Color.parseColor("#EA4B07"))
                                .width(10f)
                        )
                    }
                } else {
                    val errorMessage = response.error_message ?: "No routes available"
                    Toast.makeText(this@PersonLocationActivity, "Failed to fetch route: $errorMessage", Toast.LENGTH_LONG).show()
                    mMap.addPolyline(
                        PolylineOptions()
                            .add(start, end)
                            .color(Color.parseColor("#EA4B07"))
                            .width(10f)
                    )
                }
            } catch (e: Exception) {
                Toast.makeText(this@PersonLocationActivity, "Failed to fetch route: ${e.message}", Toast.LENGTH_LONG).show()
                mMap.addPolyline(
                    PolylineOptions()
                        .add(start, end)
                        .color(Color.parseColor("#EA4B07"))
                        .width(10f)
                )
            }
        }
    }

    private fun decodePolylinePoints(encoded: String): List<LatLng> {
        val polyline = mutableListOf<LatLng>()
        var index = 0
        var lat = 0
        var lng = 0

        while (index < encoded.length) {
            var b: Int
            var shift = 0
            var result = 0
            do {
                b = encoded[index++].toInt() - 63
                result = result or (b and 0x1f shl shift)
                shift += 5
            } while (b >= 0x20)
            val dlat = if (result and 1 != 0) -(result shr 1) else result shr 1
            lat += dlat

            shift = 0
            result = 0
            do {
                b = encoded[index++].toInt() - 63
                result = result or (b and 0x1f shl shift)
                shift += 5
            } while (b >= 0x20)
            val dlng = if (result and 1 != 0) -(result shr 1) else result shr 1
            lng += dlng

            polyline.add(LatLng(lat / 1E5, lng / 1E5))
        }
        return polyline
    }

    override fun onDestroy() {
        super.onDestroy()
        unsafeListenerRegistration?.remove()
    }

    interface DirectionsApi {
        @GET("maps/api/directions/json")
        suspend fun getDirections(
            @Query("origin") origin: String,
            @Query("destination") destination: String,
            @Query("mode") mode: String,
            @Query("key") apiKey: String,
            @Query("alternatives") alternatives: String = "false",
            @Query("avoid") avoid: String = ""
        ): DirectionsResponse
    }

    data class DirectionsResponse(
        val status: String,
        val routes: List<Route>?,
        val error_message: String? = null
    )

    data class Route(
        val overview_polyline: PolylineData,
        val legs: List<Leg>? = null
    )

    data class Leg(
        val distance: Distance,
        val duration: Duration,
        val steps: List<Step>
    )

    data class Step(
        val distance: Distance,
        val duration: Duration,
        val html_instructions: String?,
        val polyline: PolylineData
    )

    data class Distance(
        val text: String,
        val value: Int
    )

    data class Duration(
        val text: String,
        val value: Int
    )

    data class PolylineData(
        val points: String
    )
}
