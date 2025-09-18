package com.example.safestarr.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PorterDuff
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.net.ConnectivityManager
import android.os.Bundle
import android.text.SpannableString
import android.text.style.ImageSpan
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.text.set
import androidx.lifecycle.lifecycleScope
import com.example.safestarr.R
import com.example.safestarr.dataModel.MyUnsafeLocation
import com.example.safestarr.dataModel.Notification
import com.example.safestarr.dataModel.RouteDataHolder
import com.example.safestarr.databinding.ActivityOnTheWayBinding
import com.example.safestarr.dialogs.EmergencyAlert
import com.example.safestarr.dialogs.LoadingDialog
import com.example.safestarr.utils.FireRef
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.GeoPoint
import com.google.firebase.firestore.ListenerRegistration
import com.mapbox.api.directions.v5.DirectionsCriteria
import com.mapbox.api.directions.v5.models.RouteOptions
import com.mapbox.geojson.Point
import com.mapbox.geojson.utils.PolylineUtils
import com.mapbox.maps.CameraOptions
import com.mapbox.maps.EdgeInsets
import com.mapbox.maps.MapView
import com.mapbox.maps.MapboxMap
import com.mapbox.maps.Style
import com.mapbox.maps.extension.style.layers.properties.generated.IconAnchor
import com.mapbox.maps.extension.style.utils.ColorUtils
import com.mapbox.maps.plugin.animation.flyTo
import com.mapbox.maps.plugin.annotation.annotations
import com.mapbox.maps.plugin.annotation.generated.PointAnnotation
import com.mapbox.maps.plugin.annotation.generated.PointAnnotationOptions
import com.mapbox.maps.plugin.annotation.generated.PolylineAnnotation
import com.mapbox.maps.plugin.annotation.generated.PolylineAnnotationOptions
import com.mapbox.maps.plugin.annotation.generated.createPointAnnotationManager
import com.mapbox.maps.plugin.annotation.generated.createPolylineAnnotationManager
import com.mapbox.navigation.base.options.NavigationOptions
import com.mapbox.navigation.base.route.NavigationRoute
import com.mapbox.navigation.base.route.NavigationRouterCallback
import com.mapbox.navigation.base.route.RouterFailure
import com.mapbox.navigation.base.route.RouterOrigin
import com.mapbox.navigation.core.MapboxNavigation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.text.DecimalFormat
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class OnTheWayActivity : AppCompatActivity() {

    private lateinit var mapView: MapView
    private lateinit var mapboxMap: MapboxMap
    private lateinit var pointAnnotationManager: com.mapbox.maps.plugin.annotation.generated.PointAnnotationManager
    private lateinit var polylineAnnotationManager: com.mapbox.maps.plugin.annotation.generated.PolylineAnnotationManager
    private lateinit var binding: ActivityOnTheWayBinding
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var sharedPreferences: android.content.SharedPreferences
    private lateinit var mapboxNavigation: MapboxNavigation
    private var currentPoint: Point? = null
    private var destinationPoint: Point? = null
    private var destinationTitle: String? = null
    private var destinationAddress: String? = null
    private val unsafeList = mutableListOf<MyUnsafeLocation>()
    private var userConcerns = listOf<String>()
    private var unsafeListenerRegistration: ListenerRegistration? = null
    private var locationCallback: LocationCallback? = null
    private var userAnnotation: PointAnnotation? = null
    private var currentRouteAnnotation: PolylineAnnotation? = null
    private var currentRoutePoints: List<Point> = emptyList()
    private var lastRouteFetchTime: Long = 0
    private var isOffRoute: Boolean = false
    private var travelMode: String = "drive"
    private var initialZoomSet: Boolean = false

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            startLocationUpdates()
        } else {
            Toast.makeText(this, "Location permission denied", Toast.LENGTH_SHORT).show()
            useDefaultLocation()
        }
    }

    companion object {
        private const val TAG = "OnTheWayActivity"
        private const val MINIMUM_UPDATE_INTERVAL_MS = 5000L
        private const val OFF_ROUTE_THRESHOLD_M = 100.0 // Increased threshold
        private const val MIN_ROUTE_FETCH_INTERVAL_MS = 30000L // 30 seconds
        private const val DEFAULT_ZOOM_LEVEL = 15.0
        private const val DEFAULT_BOUNDS_PADDING = 100.0
        private const val MAX_RETRY_ATTEMPTS = 2
        private const val RETRY_DELAY_MS = 2000L
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityOnTheWayBinding.inflate(layoutInflater)
        setContentView(binding.root)

        hideNavigationBar()

        // Initialize MapboxNavigation
        mapboxNavigation = MapboxNavigation(
            NavigationOptions.Builder(this)
                .accessToken(getString(R.string.mapbox_access_token))
                .build()
        )

        // Initialize shared preferences
        sharedPreferences = getSharedPreferences("SafeStarrPrefs", MODE_PRIVATE)

        // Initialize location client
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)

        // Retrieve intent extras
        destinationTitle = intent.getStringExtra("destination_title") ?: "Unknown Destination"
        destinationAddress = intent.getStringExtra("destination_address") ?: "No Address"
        val destLat = intent.getDoubleExtra("destination_latitude", 0.0)
        val destLng = intent.getDoubleExtra("destination_longitude", 0.0)
        val currLat = intent.getDoubleExtra("current_latitude", 0.0)
        val currLng = intent.getDoubleExtra("current_longitude", 0.0)
        val showTimeCalculationSheet = intent.getBooleanExtra("show_time_calculation_sheet", false)
        travelMode = intent.getStringExtra("travel_mode")?.lowercase() ?: "drive"

        Log.d(
            TAG,
            "Received extras: title=$destinationTitle, address=$destinationAddress, destLat=$destLat, destLng=$destLng, currLat=$currLat, currLng=$currLng, showTimeCalculationSheet=$showTimeCalculationSheet, travelMode=$travelMode"
        )

        // Validate and set destination
        if (destLat == 0.0 || destLng == 0.0) {
            Log.e(TAG, "Invalid destination coordinates: ($destLat, $destLng)")
            Toast.makeText(this, "Destination location is missing", Toast.LENGTH_LONG).show()
            useDefaultLocation()
            return
        } else {
            destinationPoint = Point.fromLngLat(destLng, destLat)
            Log.d(TAG, "Destination title set to: $destinationTitle")
        }

        // Set current location if provided
        if (currLat != 0.0 && currLng != 0.0) {
            currentPoint = Point.fromLngLat(currLng, currLat)
            setStartLocationName(currLat, currLng)
        } else {
            setStartLocationName(0.0, 0.0) // Will set default text
        }

        // Always show layoutTop
        binding.layoutTop.visibility = View.VISIBLE

        // Set initial bottom sheet views
        binding.locationName.text = destinationTitle
        binding.locationDetail.text = destinationAddress
        binding.time.text = "N/A"
        binding.distance.text = "0 km"

        // Back button click listener
        binding.back.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        // Go Now button click listener
        binding.goNowButton.setOnClickListener {
            RouteDataHolder.routePoints = currentRoutePoints
            RouteDataHolder.locationName = destinationTitle
            RouteDataHolder.travelMode = travelMode
            RouteDataHolder.destLat = destLat
            RouteDataHolder.destLng = destLng
            RouteDataHolder.distance = 0.0 // Will be updated after route fetch

            val intent = Intent(this, LiveDriveActivity::class.java)
            startActivity(intent)
        }

        // Notify contacts click listener
        binding.notifiContacts.setOnClickListener {
            val notification = Notification(
                id = "",
                title = "Emergency Alert",
                message = "Please confirm to notify your emergency contacts.",
                isRead = false,
                timestamp = System.currentTimeMillis(),
                senderUid = "",
                latitude = null,
                longitude = null
            )
            EmergencyAlert(this, notification) {
                Log.d(TAG, "Emergency notifications sent via EmergencyAlert")
            }.show()
        }

        // Fetch user concerns
        fetchUserConcerns()

        // Initialize map
        mapView = binding.mapView
        mapboxMap = mapView.getMapboxMap()
        mapboxMap.loadStyleUri(Style.MAPBOX_STREETS) { style ->
            val annotationApi = mapView.annotations
            pointAnnotationManager = annotationApi.createPointAnnotationManager()
            polylineAnnotationManager = annotationApi.createPolylineAnnotationManager()

            // Add fixed icons to style
            style.addImage("user-icon", BitmapFactory.decodeResource(resources, R.drawable.spot_start_point))
            style.addImage("dest-icon", BitmapFactory.decodeResource(resources, R.drawable.spot_end_point))

            if (currentPoint == null) {
                checkLocationPermission()
            } else if (destinationPoint != null) {
                loadLocationsOnMap()
                fetchRoute(currentPoint!!, destinationPoint!!)
            } else {
                Log.e(TAG, "No valid destination coordinates, using default location")
                useDefaultLocation()
            }
        }
    }

    private fun fetchUserConcerns() {
        val userId = FirebaseAuth.getInstance().currentUser?.uid
        if (userId == null) {
            Log.e(TAG, "No authenticated user")
            Toast.makeText(this, "User not authenticated", Toast.LENGTH_SHORT).show()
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
                                this@OnTheWayActivity,
                                "No concerns selected, showing all unsafe locations",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                } else {
                    Log.w(TAG, "User document not found for UID: $userId")
                    withContext(Dispatchers.Main) {
                        Toast.makeText(
                            this@OnTheWayActivity,
                            "User data not found",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error fetching user concerns: ${e.message}", e)
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        this@OnTheWayActivity,
                        "Failed to fetch user concerns",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    private fun setStartLocationName(lat: Double, lng: Double) {
        lifecycleScope.launch {
            try {
                val geocoder = Geocoder(this@OnTheWayActivity, Locale.getDefault())
                val addresses: List<Address>? = if (lat != 0.0 && lng != 0.0) {
                    withContext(Dispatchers.IO) {
                        geocoder.getFromLocation(lat, lng, 1)
                    }
                } else {
                    null
                }
                val startLocationName = if (!addresses.isNullOrEmpty()) {
                    addresses[0].getAddressLine(0) ?: "My Location"
                } else {
                    "My Location"
                }
                val destinationName = destinationTitle ?: "Unknown Destination"
                withContext(Dispatchers.Main) {
                    val fullText = "$startLocationName  ->  $destinationName"
                    val spannableString = SpannableString(fullText)
                    val drawable = ContextCompat.getDrawable(this@OnTheWayActivity, R.drawable.forward)
                    if (drawable != null) {
                        val textSizePx = binding.MyStartLocation.textSize
                        drawable.setBounds(0, 0, textSizePx.toInt(), textSizePx.toInt())
                        val drawableStart = startLocationName.length + 2
                        val drawableEnd = drawableStart + 3
                        val imageSpan = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                            ImageSpan(drawable, ImageSpan.ALIGN_CENTER)
                        } else {
                            ImageSpan(drawable, ImageSpan.ALIGN_BASELINE)
                        }
                        spannableString[drawableStart, drawableEnd] = imageSpan
                    }
                    binding.MyStartLocation.text = spannableString
                    Log.d(TAG, "Spannable string set: $startLocationName -> $destinationName")
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    val startLocationName = "My Location"
                    val destinationName = destinationTitle ?: "Unknown Destination"
                    val fullText = "$startLocationName  ->  $destinationName"
                    val spannableString = SpannableString(fullText)
                    val drawable = ContextCompat.getDrawable(this@OnTheWayActivity, R.drawable.forward)
                    if (drawable != null) {
                        val textSizePx = binding.MyStartLocation.textSize
                        drawable.setBounds(0, 0, textSizePx.toInt(), textSizePx.toInt())
                        val drawableStart = startLocationName.length + 2
                        val drawableEnd = drawableStart + 3
                        val imageSpan = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                            ImageSpan(drawable, ImageSpan.ALIGN_CENTER)
                        } else {
                            ImageSpan(drawable, ImageSpan.ALIGN_BASELINE)
                        }
                        spannableString[drawableStart, drawableEnd] = imageSpan
                    }
                    binding.MyStartLocation.text = spannableString
                    Log.e(TAG, "Failed to reverse geocode start location: ${e.message}")
                }
            }
        }
    }

    private fun checkLocationPermission() {
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            startLocationUpdates()
        } else {
            locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    private fun startLocationUpdates() {
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            Log.w(TAG, "Location permission not granted")
            Toast.makeText(this, "Location permission required", Toast.LENGTH_SHORT).show()
            useDefaultLocation()
            return
        }

        val locationRequest = LocationRequest.create().apply {
            interval = MINIMUM_UPDATE_INTERVAL_MS
            fastestInterval = MINIMUM_UPDATE_INTERVAL_MS / 2
            priority = LocationRequest.PRIORITY_HIGH_ACCURACY
        }

        locationCallback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.lastLocation?.let { location ->
                    currentPoint = Point.fromLngLat(location.longitude, location.latitude)
                    updateUserAnnotation(currentPoint!!)
                    checkRouteDeviation(location)
                    setStartLocationName(location.latitude, location.longitude)
                    Log.d(TAG, "Location updated: (${location.latitude}, ${location.longitude})")
                }
            }
        }

        try {
            fusedLocationClient.requestLocationUpdates(
                locationRequest,
                locationCallback!!,
                null
            )
        } catch (e: SecurityException) {
            Log.e(TAG, "Security exception: ${e.message}")
            Toast.makeText(this, "Location permission required", Toast.LENGTH_SHORT).show()
            useDefaultLocation()
        }

        if (currentPoint == null) {
            fusedLocationClient.lastLocation.addOnSuccessListener { location ->
                if (location != null) {
                    currentPoint = Point.fromLngLat(location.longitude, location.latitude)
                    updateUserAnnotation(currentPoint!!)
                    setStartLocationName(location.latitude, location.longitude)
                    loadLocationsOnMap()
                    if (destinationPoint != null) {
                        fetchRoute(currentPoint!!, destinationPoint!!)
                    } else {
                        useDefaultLocation()
                    }
                } else {
                    Log.w(TAG, "Initial location is null")
                    useDefaultLocation()
                }
            }.addOnFailureListener { e ->
                Log.e(TAG, "Failed to get initial location: ${e.message}")
                useDefaultLocation()
            }
        } else if (destinationPoint != null) {
            loadLocationsOnMap()
            fetchRoute(currentPoint!!, destinationPoint!!)
        } else {
            useDefaultLocation()
        }
    }

    private fun updateUserAnnotation(point: Point) {
        userAnnotation?.let { pointAnnotationManager.delete(it) }
        val options = PointAnnotationOptions()
            .withPoint(point)
            .withIconImage("user-icon")
            .withIconAnchor(IconAnchor.BOTTOM)
        userAnnotation = pointAnnotationManager.create(options)
        // Removed automatic centering to avoid jerks; user can zoom/pan manually
        if (!initialZoomSet) {
            mapboxMap.flyTo(CameraOptions.Builder().center(point).zoom(DEFAULT_ZOOM_LEVEL).build())
            initialZoomSet = true
        }
        Log.d(TAG, "User annotation updated at: ($point)")
    }

    private fun checkRouteDeviation(location: Location) {
        if (currentRoutePoints.isEmpty() || destinationPoint == null) return

        val userLocation = Location("user").apply {
            latitude = location.latitude
            longitude = location.longitude
        }

        var minDistance = Float.MAX_VALUE
        currentRoutePoints.forEach { routePoint ->
            val routeLocation = Location("route").apply {
                latitude = routePoint.latitude()
                longitude = routePoint.longitude()
            }
            val distance = userLocation.distanceTo(routeLocation)
            if (distance < minDistance) {
                minDistance = distance
            }
        }

        if (minDistance > OFF_ROUTE_THRESHOLD_M && !isOffRoute) {
            isOffRoute = true
            Log.d(TAG, "User is off-route by $minDistance meters")
            Toast.makeText(this, "You are off the route. Recalculating...", Toast.LENGTH_SHORT).show()
            fetchRoute(Point.fromLngLat(location.longitude, location.latitude), destinationPoint!!)
        } else if (minDistance <= OFF_ROUTE_THRESHOLD_M && isOffRoute) {
            isOffRoute = false
            Log.d(TAG, "User is back on route")
        }
    }

    private fun useDefaultLocation() {
        val defaultPoint = Point.fromLngLat(69.3451, 30.3753) // Default to Quetta, Pakistan
        currentPoint = defaultPoint
        pointAnnotationManager.deleteAll()
        polylineAnnotationManager.deleteAll()
        userAnnotation = null
        currentRouteAnnotation = null
        updateUserAnnotation(defaultPoint)
        mapboxMap.flyTo(CameraOptions.Builder().center(defaultPoint).zoom(10.0).build())
        setStartLocationName(0.0, 0.0)
        Toast.makeText(this, "Unable to load route due to missing coordinates", Toast.LENGTH_LONG).show()
        Log.d(TAG, "Using default location: ($defaultPoint)")
    }

    private fun loadLocationsOnMap() {
        unsafeList.clear()
        unsafeListenerRegistration = FireRef.unsafeLocations
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.e(TAG, "Failed to fetch unsafe locations: ${error.message}")
                    Toast.makeText(this, "Failed to load unsafe locations", Toast.LENGTH_SHORT).show()
                    updateMapMarkers(null)
                    return@addSnapshotListener
                }

                val locations = snapshot?.documents?.mapNotNull { doc ->
                    try {
                        val data = doc.data ?: return@mapNotNull null
                        val locationId = data["id"] as? String ?: data["Id"] as? String ?: doc.id
                        val geoPoint = data["geoPoint"] as? GeoPoint ?: data["location"] as? GeoPoint
                        val imageUrls = when (val urls = data["imageURLs"]) {
                            is List<*> -> urls.mapNotNull { it as? String }
                            is Array<*> -> urls.mapNotNull { it as? String }
                            else -> emptyList()
                        }
                        MyUnsafeLocation(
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
                    } catch (e: Exception) {
                        Log.e(TAG, "Error converting document ${doc.id}: ${e.message}")
                        null
                    }
                } ?: emptyList()

                val statusFilteredLocations = locations.filter {
                    it.status == "pending" || it.status == "approved"
                }

                val finalFilteredLocations = if (userConcerns.isEmpty()) {
                    statusFilteredLocations
                } else {
                    statusFilteredLocations.filter { it.category in userConcerns }
                }

                Log.d(TAG, "Total locations: ${snapshot?.documents?.size}, Filtered: ${finalFilteredLocations.size}")
                updateMapMarkers(finalFilteredLocations)
            }
    }

    private fun updateMapMarkers(locations: List<MyUnsafeLocation>?) {
        pointAnnotationManager.deleteAll()
        polylineAnnotationManager.deleteAll()
        currentRouteAnnotation = null
        userAnnotation = null
        val current = currentPoint
        val destination = destinationPoint
        var validUnsafeLocations = 0

        if (current != null) {
            updateUserAnnotation(current)
            Log.d(TAG, "User annotation added at: ($current)")
        }

        if (destination != null) {
            val options = PointAnnotationOptions()
                .withPoint(destination)
                .withIconImage("dest-icon")
                .withIconAnchor(IconAnchor.BOTTOM)
            pointAnnotationManager.create(options)
            Log.d(TAG, "Destination annotation added at: ($destination)")
        }

        if (locations != null) {
            unsafeList.clear()
            locations.forEach { loc ->
                if (!unsafeList.any { it.id == loc.id }) {
                    if (userConcerns.isEmpty() || loc.category in userConcerns) {
                        unsafeList.add(loc)
                        Log.d(TAG, "Added unsafe location: id=${loc.id}, title=${loc.title}, category=${loc.category}")
                    } else {
                        Log.d(TAG, "Filtered out: id=${loc.id}, category=${loc.category}")
                    }
                }
            }
        }

        mapboxMap.getStyle { style ->
            unsafeList.forEach { loc ->
                if (loc.geoPoint == null) {
                    Log.w(TAG, "Skipping invalid unsafe location: id=${loc.id}, title=${loc.title}")
                    return@forEach
                }
                val category = loc.category
                val iconId = "unsafe-${category.replace(" ", "_").lowercase()}"
                if (!style.hasStyleImage(iconId)) {
                    val bitmap = getCategoryIcon(category)
                    style.addImage(iconId, bitmap)
                }
                val position = Point.fromLngLat(loc.geoPoint.longitude, loc.geoPoint.latitude)
                val options = PointAnnotationOptions()
                    .withPoint(position)
                    .withIconImage(iconId)
                    .withIconAnchor(IconAnchor.CENTER)
                pointAnnotationManager.create(options)
                validUnsafeLocations++
                Log.d(TAG, "Annotation added for unsafe location: id=${loc.id}, title=${loc.title}, position=($position)")
            }
        }

        if (validUnsafeLocations == 0 && !locations.isNullOrEmpty()) {
            Toast.makeText(this, "No valid unsafe locations found for your concerns", Toast.LENGTH_LONG).show()
        }

        if (current != null && destination != null) {
            fetchRoute(current, destination)
        }

        val boundsBuilder = mutableListOf<Point>()
        if (current != null) boundsBuilder.add(current)
        if (destination != null) boundsBuilder.add(destination)
        unsafeList.forEach { loc ->
            if (loc.geoPoint != null) {
                boundsBuilder.add(Point.fromLngLat(loc.geoPoint.longitude, loc.geoPoint.latitude))
            }
        }
        if (boundsBuilder.isNotEmpty()) {
            val padding = EdgeInsets(DEFAULT_BOUNDS_PADDING, DEFAULT_BOUNDS_PADDING, DEFAULT_BOUNDS_PADDING, DEFAULT_BOUNDS_PADDING)
            val camera = mapboxMap.cameraForCoordinates(boundsBuilder, padding)
            mapboxMap.flyTo(camera) // Use flyTo for smooth animation
        } else {
            mapboxMap.flyTo(CameraOptions.Builder().center(Point.fromLngLat(69.3451, 30.3753)).zoom(10.0).build())
            Log.w(TAG, "No points for bounds")
        }
    }

    private fun getCategoryIcon(category: String): Bitmap {
        val color = when (category) {
            "Racially Discriminatory Area" -> Color.rgb(139, 69, 19)
            "High Violent Crime" -> Color.RED
            "Car Jackings" -> Color.BLUE
            "Historical Sundown Towns" -> Color.rgb(255, 165, 0)
            "Sexual Assaults" -> Color.RED
            "High Crime Areas" -> Color.RED
            "Kidnappings" -> Color.rgb(255, 105, 180)
            "High Car Theft Area" -> Color.GREEN
            else -> Color.RED
        }
        Log.d(TAG, "Category: $category, Assigned Color: $color")
        val drawable = ContextCompat.getDrawable(this, R.drawable.ic_star_filled_xml)
        val bitmap = Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable?.setBounds(0, 0, canvas.width, canvas.height)
        drawable?.setColorFilter(color, PorterDuff.Mode.SRC_IN)
        drawable?.draw(canvas)
        return bitmap
    }

    private fun isNetworkAvailable(): Boolean {
        val connectivityManager = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
        val activeNetwork = connectivityManager.activeNetworkInfo
        return activeNetwork != null && activeNetwork.isConnected
    }

    private suspend fun fetchDirections(
        start: Point,
        end: Point,
        profile: String,
        avoid: List<String>,
        attempt: Int = 1
    ): List<NavigationRoute>? {
        var routeOptions = RouteOptions.builder()
            .coordinatesList(listOf(start, end))
            .profile(profile)
            .overview(DirectionsCriteria.OVERVIEW_FULL)
            .steps(true)
            .alternatives(true)
            .build()

        if (avoid.contains("tolls")) {
            routeOptions = routeOptions.toBuilder()
                .excludeList(listOf(DirectionsCriteria.EXCLUDE_TOLL))
                .build()
        }

        return try {
            suspendCancellableCoroutine { cont ->
                mapboxNavigation.requestRoutes(routeOptions, object : NavigationRouterCallback {
                    override fun onRoutesReady(
                        routes: List<NavigationRoute>,
                        routerOrigin: RouterOrigin
                    ) {
                        cont.resume(routes)
                    }

                    override fun onFailure(
                        reasons: List<RouterFailure>,
                        routeOptions: RouteOptions
                    ) {
                        cont.resumeWithException(Exception(reasons.joinToString { it.message ?: "Unknown error" }))
                    }

                    override fun onCanceled(routeOptions: RouteOptions, routerOrigin: RouterOrigin) {
                        cont.cancel(CancellationException("Route request canceled"))
                    }
                })
            }
        } catch (e: Exception) {
            if (attempt < MAX_RETRY_ATTEMPTS) {
                Log.w(TAG, "Directions API attempt $attempt failed: ${e.message}")
                delay(RETRY_DELAY_MS)
                fetchDirections(start, end, profile, avoid, attempt + 1)
            } else {
                Log.e(TAG, "Directions API failed after $MAX_RETRY_ATTEMPTS attempts: ${e.message}")
                null
            }
        }
    }

    private fun fetchRoute(start: Point, end: Point) {
        lifecycleScope.launch {
            val loadingDialog = LoadingDialog(this@OnTheWayActivity, "Fetching route...")
            if (!isFinishing && !isDestroyed) {
                loadingDialog.show()
            }

            try {
                if (start.latitude() == 0.0 || start.longitude() == 0.0 || end.latitude() == 0.0 || end.longitude() == 0.0) {
                    withContext(Dispatchers.Main) {
                        if (!isFinishing && !isDestroyed) {
                            Toast.makeText(this@OnTheWayActivity, "Invalid coordinates", Toast.LENGTH_SHORT).show()
                            drawFallbackRoute(start, end)
                            updateBottomSheetViews(0.0, "N/A")
                            loadingDialog.dismiss()
                        }
                    }
                    return@launch
                }

                if (!isNetworkAvailable()) {
                    withContext(Dispatchers.Main) {
                        if (!isFinishing && !isDestroyed) {
                            Toast.makeText(this@OnTheWayActivity, "No internet connection", Toast.LENGTH_SHORT).show()
                            drawFallbackRoute(start, end)
                            updateBottomSheetViews(0.0, "N/A")
                            loadingDialog.dismiss()
                        }
                    }
                    return@launch
                }

                if (System.currentTimeMillis() - lastRouteFetchTime < MIN_ROUTE_FETCH_INTERVAL_MS) {
                    Log.d(TAG, "Skipping route fetch: too soon since last fetch")
                    withContext(Dispatchers.Main) {
                        if (!isFinishing && !isDestroyed) {
                            loadingDialog.dismiss()
                        }
                    }
                    return@launch
                }

                val avoidTolls = sharedPreferences.getBoolean("avoid_toll_roads", true) && travelMode == "drive"
                val avoidList = if (avoidTolls) listOf("tolls") else emptyList()

                var profile = if (travelMode == "bike") DirectionsCriteria.PROFILE_CYCLING else DirectionsCriteria.PROFILE_DRIVING
                var routes = fetchDirections(start, end, profile, avoidList)

                if (travelMode == "bike" && (routes.isNullOrEmpty())) {
                    Log.w(TAG, "No biking routes found, falling back to driving mode")
                    withContext(Dispatchers.Main) {
                        Toast.makeText(this@OnTheWayActivity, "No biking routes available, using driving route", Toast.LENGTH_LONG).show()
                    }
                    profile = DirectionsCriteria.PROFILE_DRIVING
                    routes = fetchDirections(start, end, profile, avoidList)
                }

                val avoidDifficultJunctions = sharedPreferences.getBoolean("avoid_difficult_junctions", true)

                withContext(Dispatchers.Main) {
                    if (!isFinishing && !isDestroyed) {
                        if (!routes.isNullOrEmpty()) {
                            val shortestRoute = if (avoidDifficultJunctions) {
                                routes.minByOrNull { route ->
                                    route.directionsRoute.legs()?.getOrNull(0)?.steps()?.count { step ->
                                        val type = step.maneuver()?.type() ?: ""
                                        type == "turn" || type.contains("roundabout") || type == "fork" || type == "merge" || type.contains("ramp")
                                    } ?: Int.MAX_VALUE
                                }
                            } else {
                                routes.minByOrNull { it.directionsRoute.distance() }
                            }

                            shortestRoute?.let { route ->
                                val geometry = route.directionsRoute.geometry() ?: ""
                                val decodedPath = PolylineUtils.decode(geometry, 6)
                                currentRouteAnnotation?.let { polylineAnnotationManager.delete(it) }
                                val lineOptions = PolylineAnnotationOptions()
                                    .withPoints(decodedPath)
                                    .withLineColor(ColorUtils.colorToRgbaString(Color.parseColor("#EA4B07")))
                                    .withLineWidth(10.0)
                                currentRouteAnnotation = polylineAnnotationManager.create(lineOptions)
                                currentRoutePoints = decodedPath
                                lastRouteFetchTime = System.currentTimeMillis()
                                val durationSeconds = route.directionsRoute.duration() ?: 0.0
                                val hours = (durationSeconds / 3600).toInt()
                                val mins = ((durationSeconds % 3600) / 60).toInt()
                                val duration = if (hours > 0) "$hours h $mins min" else "$mins min"
                                val distanceMeters = route.directionsRoute.distance() ?: 0.0
                                val distanceKm = distanceMeters / 1000.0
                                updateBottomSheetViews(distanceKm, duration)
                                RouteDataHolder.distance = distanceKm // Update for goNowButton
                                Log.d(TAG, "Route fetched: distance=$distanceKm km, duration=$duration, profile=$profile")

                                // Adjust camera to show the entire route smoothly
                                val boundsBuilder = mutableListOf<Point>()
                                boundsBuilder.addAll(decodedPath)
                                if (boundsBuilder.isNotEmpty()) {
                                    val padding = EdgeInsets(DEFAULT_BOUNDS_PADDING, DEFAULT_BOUNDS_PADDING, DEFAULT_BOUNDS_PADDING, DEFAULT_BOUNDS_PADDING)
                                    val camera = mapboxMap.cameraForCoordinates(boundsBuilder, padding)
                                    mapboxMap.flyTo(camera) // Smooth fly to the route bounds
                                }
                            } ?: run {
                                Toast.makeText(this@OnTheWayActivity, "No valid routes available", Toast.LENGTH_LONG).show()
                                drawFallbackRoute(start, end)
                                updateBottomSheetViews(0.0, "N/A")
                            }
                        } else {
                            val errorMessage = "No routes available"
                            Log.e(TAG, "Failed to fetch route: $errorMessage")
                            Toast.makeText(this@OnTheWayActivity, "Failed to fetch route: $errorMessage", Toast.LENGTH_LONG).show()
                            drawFallbackRoute(start, end)
                            updateBottomSheetViews(0.0, "N/A")
                        }
                        loadingDialog.dismiss()
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    if (!isFinishing && !isDestroyed) {
                        Log.e(TAG, "Route fetch error: ${e.message}", e)
                        Toast.makeText(this@OnTheWayActivity, "Failed to fetch route: ${e.message}", Toast.LENGTH_SHORT).show()
                        drawFallbackRoute(start, end)
                        updateBottomSheetViews(0.0, "N/A")
                        loadingDialog.dismiss()
                    }
                }
            }
        }
    }

    private fun drawFallbackRoute(start: Point, end: Point) {
        val fallbackPoints = listOf(start, end)
        polylineAnnotationManager.create(
            PolylineAnnotationOptions()
                .withPoints(fallbackPoints)
                .withLineColor(ColorUtils.colorToRgbaString(Color.parseColor("#EA4B07")))
                .withLineWidth(10.0)
        )
    }

    private fun updateBottomSheetViews(distance: Double, estimatedTime: String) {
        binding.time.text = estimatedTime
        binding.distance.text = if (distance < 1) {
            "${(distance * 1000).toInt()} m"
        } else {
            DecimalFormat("#.##").format(distance) + " km"
        }
        Log.d(TAG, "Bottom sheet views updated: distance=$distance, time=$estimatedTime")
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
        unsafeListenerRegistration?.remove()
        locationCallback?.let { fusedLocationClient.removeLocationUpdates(it) }
        mapboxNavigation.onDestroy()
        Log.d(TAG, "Activity destroyed, listeners removed")
    }

    private fun hideNavigationBar() {
        window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                        View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                )
    }
}