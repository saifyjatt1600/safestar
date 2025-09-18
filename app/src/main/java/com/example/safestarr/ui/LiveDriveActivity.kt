package com.example.safestarr.ui

import android.Manifest
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PorterDuff
import android.location.Location
import android.net.ConnectivityManager
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.example.safestarr.R
import com.example.safestarr.dataModel.MyUnsafeLocation
import com.example.safestarr.dataModel.Notification
import com.example.safestarr.dataModel.NotificationRequest
import com.example.safestarr.dataModel.RouteDataHolder
import com.example.safestarr.databinding.ActivityLiveDriveBinding
import com.example.safestarr.dialogs.AIDangerZoneAlert
import com.example.safestarr.dialogs.NotificationAlert
import com.example.safestarr.services.ApiService
import com.example.safestarr.utils.FireRef
import com.example.safestarr.utils.SharedPref
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.maps.model.LatLng
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.GeoPoint
import com.google.firebase.firestore.ListenerRegistration
import com.mapbox.api.directions.v5.DirectionsCriteria
import com.mapbox.api.directions.v5.MapboxDirections
import com.mapbox.api.directions.v5.models.DirectionsResponse
import com.mapbox.api.directions.v5.models.DirectionsRoute
import com.mapbox.api.directions.v5.models.RouteOptions
import com.mapbox.geojson.Point
import com.mapbox.geojson.utils.PolylineUtils
import com.mapbox.maps.CameraOptions
import com.mapbox.maps.EdgeInsets
import com.mapbox.maps.MapView
import com.mapbox.maps.MapboxMap
import com.mapbox.maps.Style
import com.mapbox.maps.extension.style.layers.properties.generated.IconAnchor
import com.mapbox.maps.extension.style.sources.addSource
import com.mapbox.maps.extension.style.sources.generated.RasterDemSource
import com.mapbox.maps.extension.style.terrain.generated.Terrain
import com.mapbox.maps.extension.style.terrain.generated.setTerrain
import com.mapbox.maps.extension.style.utils.ColorUtils
import com.mapbox.maps.plugin.animation.camera
import com.mapbox.maps.plugin.animation.flyTo
import com.mapbox.maps.plugin.annotation.annotations
import com.mapbox.maps.plugin.annotation.generated.PointAnnotation
import com.mapbox.maps.plugin.annotation.generated.PointAnnotationOptions
import com.mapbox.maps.plugin.annotation.generated.PolylineAnnotation
import com.mapbox.maps.plugin.annotation.generated.PolylineAnnotationOptions
import com.mapbox.maps.plugin.annotation.generated.createPointAnnotationManager
import com.mapbox.maps.plugin.annotation.generated.createPolylineAnnotationManager
import com.mapbox.maps.plugin.attribution.attribution
import com.mapbox.maps.plugin.compass.compass
import com.mapbox.maps.plugin.logo.logo
import com.mapbox.maps.plugin.scalebar.scalebar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class LiveDriveActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var mapView: MapView
    private lateinit var mapboxMap: MapboxMap
    private lateinit var pointAnnotationManager: com.mapbox.maps.plugin.annotation.generated.PointAnnotationManager
    private lateinit var polylineAnnotationManager: com.mapbox.maps.plugin.annotation.generated.PolylineAnnotationManager
    private lateinit var binding: ActivityLiveDriveBinding
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var sharedPreferences: SharedPreferences
    private lateinit var sharedPref: SharedPref
    private var currentLatLng: LatLng? = null
    private var destinationLatLng: LatLng? = null
    private var destinationTitle: String? = null
    private var travelMode: String = "drive"
    private var initialRoutePoints: List<LatLng>? = null
    private val unsafeList = mutableListOf<MyUnsafeLocation>()
    private var userConcerns = listOf<String>()
    private var unsafeListenerRegistration: ListenerRegistration? = null
    private var locationCallback: LocationCallback? = null
    private var userAnnotation: PointAnnotation? = null
    private var destinationAnnotation: PointAnnotation? = null
    private var currentRouteAnnotation: PolylineAnnotation? = null
    private var currentRoutePoints: List<LatLng> = emptyList()
    private var pointCumDist: List<Double> = emptyList()
    private var routeSteps: List<Step> = emptyList()
    private var initialCameraSet: Boolean = false
    private var remainingDistance: Double = 0.0
    private var totalDistance: Double = 0.0
    private var totalDuration: Double = 0.0
    private var estimatedTime: String = "N/A"
    private var lastLocation: Location? = null
    private var lastRouteFetchTime: Long = 0
    private var lastRouteFetchAttempt: Long = 0
    private var isOffRoute: Boolean = false
    private val crossedStepIndices = mutableSetOf<Int>()
    private var isLocationUpdatesPaused: Boolean = false
    private var isMapReady: Boolean = false
    private var pendingDefaultLocation: Boolean = false
    private lateinit var tts: TextToSpeech
    private var nextTurnAnnounced: Boolean = false
    private var currentNextStepIndex: Int = -1
    private var isRouteFetching: Boolean = false
    private var dangerZoneRadius: Float = 0f
    private val alertedLocations = mutableSetOf<String>()
    private var isOverspeedAlerted: Boolean = false
    private val aiAlertedLocations = mutableSetOf<String>()

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            startLocationUpdates()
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
        internal const val TAG = "LiveDriveActivity"
        private const val MINIMUM_UPDATE_INTERVAL_MS = 100L
        private const val MAX_GPS_ACCURACY_M = 20.0f
        private const val OFF_ROUTE_THRESHOLD_M = 100.0
        private const val ROUTE_FETCH_DEBOUNCE_MS = 5000L
        private const val MIN_ROUTE_FETCH_INTERVAL_MS = 60000L // Increased to 1 minute to reduce API calls
        private const val TURN_CROSS_THRESHOLD_M = 10.0
        private const val INITIAL_ZOOM_LEVEL = 15.0
        private const val DEFAULT_BOUNDS_PADDING = 150.0
        private const val MAX_RETRY_ATTEMPTS = 2
        private const val RETRY_DELAY_MS = 2000L
        private const val VOICE_ANNOUNCEMENT_THRESHOLD_M = 200.0
        private const val MILES_TO_METERS = 1609.34f
        private const val OVERSPEED_ALERT_ID = "overspeed_alert"
        private const val AI_RISK_THRESHOLD = 70
        private const val AI_ALERT_DISTANCE_KM = 10.0
        private const val DEFAULT_DANGER_ZONE_RADIUS = 1.0f
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityLiveDriveBinding.inflate(layoutInflater)
        setContentView(binding.root)

        sharedPreferences = getSharedPreferences("SafeStarrPrefs", MODE_PRIVATE)
        sharedPref = SharedPref(this)
        dangerZoneRadius = sharedPreferences.getFloat("danger_zone_radius", DEFAULT_DANGER_ZONE_RADIUS)
        Log.d(TAG, "Danger zone radius: $dangerZoneRadius miles")

        Log.d(TAG, "Activity created")

        hideNavigationBar()

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        tts = TextToSpeech(this, this)

        destinationTitle = RouteDataHolder.locationName ?: "Unknown Destination"
        val destLat = RouteDataHolder.destLat ?: 0.0
        val destLng = RouteDataHolder.destLng ?: 0.0
        travelMode = RouteDataHolder.travelMode?.lowercase() ?: "drive"

        initialRoutePoints = RouteDataHolder.routePoints?.map { point ->
            LatLng(point.latitude(), point.longitude())
        }

        Log.d(
            TAG, "Parsed from RouteDataHolder: destinationTitle=$destinationTitle, " +
                    "destLat=$destLat, destLng=$destLng, travelMode=$travelMode, " +
                    "initialRoutePointsSize=${initialRoutePoints?.size}"
        )

        if (destLat == 0.0 && destLng == 0.0) {
            Log.e(TAG, "Invalid destination coordinates: ($destLat, $destLng)")
            Toast.makeText(this, "Destination location is missing", Toast.LENGTH_LONG).show()
            pendingDefaultLocation = true
        } else {
            destinationLatLng = LatLng(destLat, destLng)
            Log.d(
                TAG, "Destination set: $destinationTitle at ($destLat, $destLng), " +
                        "travelMode=$travelMode, routePointsSize=${initialRoutePoints?.size}"
            )
        }

        updateCurrentTime()
        binding.speedMeter.visibility = View.VISIBLE

        binding.icSearch.setOnClickListener {
            startActivity(Intent(this, MainSearchActivity::class.java))
        }

        mapView = binding.mapView
        mapboxMap = mapView.getMapboxMap()
        mapboxMap.loadStyleUri(Style.MAPBOX_STREETS) { style ->

            // ✅ Enable 3D terrain for visuals
            enable3DTerrain(style)

            val annotationApi = mapView.annotations
            pointAnnotationManager = annotationApi.createPointAnnotationManager()
            polylineAnnotationManager = annotationApi.createPolylineAnnotationManager()

            style.addImage("user-icon", BitmapFactory.decodeResource(resources, R.drawable.spot_start_point))
            style.addImage("dest-icon", BitmapFactory.decodeResource(resources, R.drawable.spot_end_point))

            // ✅ Enable Mapbox default UI controls
            mapView.compass.enabled = true
            mapView.scalebar.enabled = true
            mapView.attribution.enabled = true
            mapView.logo.enabled = true

            // ✅ Compass click listener (reset north + pause/resume location updates)
            mapView.compass.addCompassClickListener {
                // Reset camera to north
                mapView.camera.easeTo(
                    CameraOptions.Builder()
                        .bearing(0.0)
                        .build()
                )

                // Pause/Resume updates
                if (isLocationUpdatesPaused) {
                    resumeLocationUpdates()
                    Toast.makeText(this, "Resume location updates", Toast.LENGTH_SHORT).show()
                } else {
                    pauseLocationUpdates()
                    Toast.makeText(this, "Pause location updates", Toast.LENGTH_SHORT).show()
                }
            }

            isMapReady = true
            Log.d(TAG, "Map is ready")

            if (pendingDefaultLocation) {
                useDefaultLocation()
            } else {
                checkLocationPermission()
            }
        }
    }

    private fun enable3DTerrain(style: Style) {

        val rasterDemSource = RasterDemSource(
            RasterDemSource.Builder("terrain-source")
                .tileSize(512)
        ).url("mapbox://mapbox.mapbox-terrain-dem-v1")
            .maxzoom(14L)
        style.addSource(rasterDemSource)

        // Add terrain
        val terrain = Terrain("terrain-source")
        terrain.exaggeration(1.5) // Exaggerate for better 3D effect
        style.setTerrain(terrain)

        // Adjust camera pitch for 3D view
        mapboxMap.setCamera(
            CameraOptions.Builder()
                .pitch(60.0) // Increased pitch for better 3D perspective
                .build()
        )
        Log.d(TAG, "3D terrain enabled with exaggeration 1.5 and pitch 60")
    }


    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts.language = Locale.getDefault()
            Log.d(TAG, "TTS initialized successfully")
        } else {
            Log.e(TAG, "TTS initialization failed, retrying...")
            tts = TextToSpeech(this, this) // Retry initialization
        }
    }

    private fun fetchUserConcerns() {
        val userId = FirebaseAuth.getInstance().currentUser?.uid
        if (userId == null) {
            Log.e(TAG, "No authenticated user, cannot fetch concerns")
            Toast.makeText(this, "User not authenticated", Toast.LENGTH_SHORT).show()
            return
        }

        CoroutineScope(Dispatchers.IO).launch {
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
                                this@LiveDriveActivity,
                                "No concerns selected, showing all unsafe locations",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                        if (isMapReady) {
                            loadLocationsOnMap()
                        }
                    }
                } else {
                    Log.w(TAG, "User document not found for UID: $userId")
                    withContext(Dispatchers.Main) {
                        Toast.makeText(
                            this@LiveDriveActivity,
                            "User data not found",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error fetching user concerns: ${e.message}", e)
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        this@LiveDriveActivity,
                        "Failed to fetch user concerns: ${e.message}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    private fun updateCurrentTime() {
        val sdf = SimpleDateFormat("HH:mm", Locale.getDefault())
        binding.tvCurrentTime.text = sdf.format(Date())
        binding.tvCurrentTime.postDelayed({ updateCurrentTime() }, 60_000)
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
            if (isMapReady) {
                useDefaultLocation()
            } else {
                pendingDefaultLocation = true
            }
            return
        }

        if (isLocationUpdatesPaused) {
            Log.d(TAG, "Location updates are paused, not starting")
            return
        }

        fusedLocationClient.lastLocation.addOnSuccessListener { location ->
            if (location != null) {
                Log.d(TAG, "Initial last location: (${location.latitude}, ${location.longitude}), speed=${location.speed * 3.6f}km/h")
                currentLatLng = LatLng(location.latitude, location.longitude)
                lastLocation = location
                updateSpeed(location)
                updateUserLocation(location)
                calculateRemainingAlongRoute(location)
                updateNavigationInfo(location)
                fetchUserConcerns()
                if (destinationLatLng != null && destinationLatLng?.latitude != 0.0 && destinationLatLng?.longitude != 0.0) {
                    initializeRoute()
                } else if (isMapReady) {
                    Log.w(TAG, "Destination coordinates invalid, using default location")
                    useDefaultLocation()
                } else {
                    pendingDefaultLocation = true
                }
            } else {
                Log.w(TAG, "Initial last location is null")
                binding.speedNumber.text = "0"
                if (destinationLatLng == null || destinationLatLng?.latitude == 0.0 || destinationLatLng?.longitude == 0.0) {
                    if (isMapReady) {
                        useDefaultLocation()
                    } else {
                        pendingDefaultLocation = true
                    }
                }
            }
        }.addOnFailureListener { e ->
            Log.e(TAG, "Failed to get last location: ${e.message}")
            binding.speedNumber.text = "0"
            if (isMapReady) {
                useDefaultLocation()
            } else {
                pendingDefaultLocation = true
            }
        }

        val locationRequest = LocationRequest.create().apply {
            interval = MINIMUM_UPDATE_INTERVAL_MS
            fastestInterval = MINIMUM_UPDATE_INTERVAL_MS / 2
            priority = LocationRequest.PRIORITY_HIGH_ACCURACY
            smallestDisplacement = 0.5f
        }

        locationCallback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.lastLocation?.let { location ->
                    if (location.accuracy > MAX_GPS_ACCURACY_M) {
                        Log.d(TAG, "Ignoring location with poor accuracy: ${location.accuracy}m")
                        return@let
                    }
                    currentLatLng = LatLng(location.latitude, location.longitude)
                    lastLocation = location
                    checkOverspeeding(location)
                    checkProximityToUnsafeLocations(location)
                    checkAIDangerZones(location)
                    updateUserLocation(location)
                    updateSpeed(location)
                    calculateRemainingAlongRoute(location)
                    updateNavigationInfo(location)
                    checkRouteDeviation(location)

                    Log.d(TAG, "Location update: (${location.latitude}, ${location.longitude}), accuracy=${location.accuracy}m, speed=${location.speed * 3.6f}km/h")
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
            if (isMapReady) {
                useDefaultLocation()
            } else {
                pendingDefaultLocation = true
            }
        }
    }

    private fun initializeRoute() {
        if (!isMapReady) {
            Log.w(TAG, "Map not ready, deferring route initialization")
            return
        }
        if (currentLatLng == null || destinationLatLng == null || destinationLatLng?.latitude == 0.0 || destinationLatLng?.longitude == 0.0) {
            Log.w(TAG, "Cannot initialize route: currentLatLng=$currentLatLng, destinationLatLng=$destinationLatLng")
            Toast.makeText(this, "Cannot load route: invalid coordinates", Toast.LENGTH_SHORT).show()
            return
        }

        if (!initialCameraSet) {
            setInitialCameraBounds()
        }

        if (initialRoutePoints != null && initialRoutePoints!!.isNotEmpty()) {
            currentRoutePoints = initialRoutePoints!!
            val points = initialRoutePoints!!.map { Point.fromLngLat(it.longitude, it.latitude) }
            if (currentRouteAnnotation != null && points != currentRouteAnnotation?.points) {
                polylineAnnotationManager.delete(currentRouteAnnotation!!)
            }
            drawHighlightedRoute(points)
            computeCumulativeDistances()
            Log.d(TAG, "Initial route polyline drawn with ${points.size} points")
            updateNextTurnInfo()
        }

        fetchRoute(currentLatLng!!, destinationLatLng!!)
    }

    private fun setInitialCameraBounds() {
        if (currentLatLng == null || destinationLatLng == null) return

        val boundsBuilder = mutableListOf<Point>()
        boundsBuilder.add(Point.fromLngLat(currentLatLng!!.longitude, currentLatLng!!.latitude))
        boundsBuilder.add(Point.fromLngLat(destinationLatLng!!.longitude, destinationLatLng!!.latitude))
        currentRoutePoints.forEach { point ->
            boundsBuilder.add(Point.fromLngLat(point.longitude, point.latitude))
        }

        if (boundsBuilder.isNotEmpty()) {
            val padding = EdgeInsets(DEFAULT_BOUNDS_PADDING, DEFAULT_BOUNDS_PADDING, DEFAULT_BOUNDS_PADDING, DEFAULT_BOUNDS_PADDING)
            val camera = mapboxMap.cameraForCoordinates(boundsBuilder, padding, bearing = 0.0, pitch = 60.0) // Increased pitch for 3D
            mapboxMap.flyTo(camera)
            initialCameraSet = true
            Log.d(TAG, "Initial camera set to include start, destination, and route with bounds: $boundsBuilder")
        }
    }

    private fun pauseLocationUpdates() {
        if (!isLocationUpdatesPaused) {
            locationCallback?.let { fusedLocationClient.removeLocationUpdates(it) }
            isLocationUpdatesPaused = true
            binding.speedNumber.text = "0"
            Log.d(TAG, "Location updates paused")
        }
    }

    private fun resumeLocationUpdates() {
        if (isLocationUpdatesPaused) {
            isLocationUpdatesPaused = false
            startLocationUpdates()
            Log.d(TAG, "Location updates resumed")
        }
    }

    private fun checkOverspeeding(location: Location) {
        val speedSettings = getSharedPreferences("SpeedSettings", MODE_PRIVATE)
        val alertWhenSpeeding = speedSettings.getBoolean("alert_when_speeding", false)
        if (!alertWhenSpeeding || !sharedPref.getBoolean("location_alerts", true)) return

        var speedLimit = 80
        try {
            speedLimit = speedSettings.getInt("speed_limit", 80)
        } catch (e: ClassCastException) {
            val speedLimitString = speedSettings.getString("speed_limit", "80")
            speedLimit = speedLimitString?.toIntOrNull() ?: 80
            Log.w(TAG, "speed_limit was String: $speedLimitString, parsed to: $speedLimit")
            speedSettings.edit().putInt("speed_limit", speedLimit).apply()
        }

        var speedingThreshold = 5
        try {
            speedingThreshold = speedSettings.getInt("speeding_threshold", 5)
        } catch (e: ClassCastException) {
            val thresholdString = speedSettings.getString("speeding_threshold", "5")
            speedingThreshold = thresholdString?.toIntOrNull() ?: 5
            Log.w(TAG, "speeding_threshold was String: $thresholdString, parsed to: $speedingThreshold")
            speedSettings.edit().putInt("speeding_threshold", speedingThreshold).apply()
        }

        val currentSpeedKmH = location.speed * 3.6f

        if (currentSpeedKmH > (speedLimit + speedingThreshold).toFloat() && !isOverspeedAlerted) {
            val overspeedLocation = MyUnsafeLocation(
                id = OVERSPEED_ALERT_ID,
                title = "Over Speeding",
                category = "Overspeeding",
                geoPoint = GeoPoint(location.latitude, location.longitude)
            )
            showNotificationAlert(overspeedLocation, 0f)
            isOverspeedAlerted = true
            alertedLocations.add(OVERSPEED_ALERT_ID)
            Log.d(TAG, "Overspeed alert triggered: speed=$currentSpeedKmH, limit=$speedLimit, threshold=$speedingThreshold")
        } else if (currentSpeedKmH <= speedLimit.toFloat() && isOverspeedAlerted) {
            isOverspeedAlerted = false
            alertedLocations.remove(OVERSPEED_ALERT_ID)
            Log.d(TAG, "Overspeed alert cleared: speed=$currentSpeedKmH")
        }
    }

    private fun checkProximityToUnsafeLocations(location: Location) {
        if (dangerZoneRadius == 0f || !sharedPref.getBoolean("location_alerts", true)) {
            Log.d(TAG, "Proximity check skipped: dangerZoneRadius=$dangerZoneRadius, location_alerts=${sharedPref.getBoolean("location_alerts", true)}")
            return
        }

        val userLocation = Location("user").apply {
            latitude = location.latitude
            longitude = location.longitude
        }
        val radiusMeters = dangerZoneRadius * MILES_TO_METERS
        Log.d(TAG, "Checking proximity: userLocation=(${userLocation.latitude}, ${userLocation.longitude}), radius=$radiusMeters meters, unsafeLocations=${unsafeList.size}")

        unsafeList.forEach { unsafeLoc ->
            if (unsafeLoc.geoPoint == null) {
                Log.w(TAG, "Invalid unsafe location: id=${unsafeLoc.id}, title=${unsafeLoc.title}")
                return@forEach
            }
            if (userConcerns.isNotEmpty() && unsafeLoc.category !in userConcerns) {
                Log.d(TAG, "Skipping unsafe location: id=${unsafeLoc.id}, category=${unsafeLoc.category} not in concerns=$userConcerns")
                return@forEach
            }

            val unsafeLocation = Location("unsafe").apply {
                latitude = unsafeLoc.geoPoint.latitude
                longitude = unsafeLoc.geoPoint.longitude
            }
            val distanceMeters = userLocation.distanceTo(unsafeLocation)
            Log.d(TAG, "Unsafe location: id=${unsafeLoc.id}, title=${unsafeLoc.title}, category=${unsafeLoc.category}, distance=$distanceMeters meters")

            if (distanceMeters <= radiusMeters && !alertedLocations.contains(unsafeLoc.id)) {
                showNotificationAlert(unsafeLoc, distanceMeters / 1000f)
                alertedLocations.add(unsafeLoc.id)
                Log.d(TAG, "Alert triggered for unsafe location: id=${unsafeLoc.id}, distance=$distanceMeters meters")
            } else if (distanceMeters > radiusMeters && alertedLocations.contains(unsafeLoc.id)) {
                alertedLocations.remove(unsafeLoc.id)
                Log.d(TAG, "Alert cleared for unsafe location: id=${unsafeLoc.id}, distance=$distanceMeters meters")
            }
        }
    }

    private fun checkAIDangerZones(location: Location) {
        if (currentRoutePoints.isEmpty() || destinationLatLng == null || !sharedPref.getBoolean("location_alerts", true)) {
            Log.d(TAG, "AI Danger Zone check skipped: routePoints=${currentRoutePoints.size}, destination=$destinationLatLng")
            return
        }

        val userLocation = Location("user").apply {
            latitude = location.latitude
            longitude = location.longitude
        }

        currentRoutePoints.forEachIndexed { index, routePoint ->
            val routeLocation = Location("route").apply {
                latitude = routePoint.latitude
                longitude = routePoint.longitude
            }
            val distanceToPoint = userLocation.distanceTo(routeLocation) / 1000.0 // Convert to km
            if (distanceToPoint <= AI_ALERT_DISTANCE_KM) {
                val point = Point.fromLngLat(routePoint.longitude, routePoint.latitude)
                val riskScore = AIDangerZoneAlert.calculateAIRiskScore(point)
                if (riskScore > AI_RISK_THRESHOLD && !aiAlertedLocations.contains("ai_${index}_${routePoint.latitude}_${routePoint.longitude}")) {
                    showAIDangerZoneAlert(riskScore, routePoint)
                    aiAlertedLocations.add("ai_${index}_${routePoint.latitude}_${routePoint.longitude}")
                    Log.d(TAG, "AI Danger Zone alert triggered: risk=$riskScore, point=$routePoint, distance=$distanceToPoint km")
                }
            }
        }
    }

    private fun showAIDangerZoneAlert(riskLevel: Int, point: LatLng) {
        val areaName = "Near ${point.latitude.toInt()}, ${point.longitude.toInt()}"
        val dialog = AIDangerZoneAlert(
            context = this,
            riskLevel = riskLevel,
            areaName = areaName,
            onSafeRouteClick = {
                fetchSafeRoute(currentLatLng!!, destinationLatLng!!)
            },
            onContinueClick = {
                Log.d(TAG, "User chose to continue on current route")
            }
        )
        dialog.show()
    }

    private fun fetchSafeRoute(start: LatLng, end: LatLng) {
        CoroutineScope(Dispatchers.IO).launch {
            if (!isNetworkAvailable()) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@LiveDriveActivity, "No internet connection for safe route", Toast.LENGTH_SHORT).show()
                }
                return@launch
            }

            try {
                val avoidTolls = sharedPreferences.getBoolean("avoid_toll_roads", true) && travelMode == "drive"
                val avoidHighways = sharedPreferences.getBoolean("avoid_highways", true) && travelMode == "drive"
                val avoidDifficultJunctions = sharedPreferences.getBoolean("avoid_difficult_junctions", true)
                val excludeList = mutableListOf<String>()
                if (avoidTolls) excludeList.add(DirectionsCriteria.EXCLUDE_TOLL)
                if (avoidHighways) excludeList.add(DirectionsCriteria.EXCLUDE_MOTORWAY)

                var profile = if (travelMode == "bike") DirectionsCriteria.PROFILE_CYCLING else DirectionsCriteria.PROFILE_DRIVING
                var routes = fetchDirections(start, end, profile, excludeList)

                if (travelMode == "bike" && (routes.isNullOrEmpty())) {
                    Log.w(TAG, "No biking routes found, falling back to driving mode")
                    withContext(Dispatchers.Main) {
                        Toast.makeText(this@LiveDriveActivity, "No biking routes available, using driving route", Toast.LENGTH_LONG).show()
                    }
                    profile = DirectionsCriteria.PROFILE_DRIVING
                    routes = fetchDirections(start, end, profile, excludeList)
                }

                if (routes != null && routes.isNotEmpty()) {
                    val safestRoute = routes.minByOrNull { route ->
                        val geometry = route.geometry() ?: ""
                        val points = PolylineUtils.decode(geometry, 5).map { LatLng(it.latitude(), it.longitude()) }
                        points.map {
                            val point = Point.fromLngLat(it.longitude, it.latitude)
                            AIDangerZoneAlert.calculateAIRiskScore(point)
                        }.average().toInt()
                    }

                    withContext(Dispatchers.Main) {
                        safestRoute?.let { route ->
                            val firstLeg = route.legs()?.firstOrNull()
                            routeSteps = firstLeg?.steps()?.map { step ->
                                Step(
                                    distance = step.distance() ?: 0.0,
                                    duration = step.duration() ?: 0.0,
                                    end_location = LatLng(step.maneuver().location().latitude(), step.maneuver().location().longitude()),
                                    instructions = step.maneuver()?.instruction() ?: ""
                                )
                            } ?: emptyList()
                            crossedStepIndices.clear()
                            nextTurnAnnounced = false
                            totalDuration = route.duration()
                            val geometry = route.geometry() ?: ""
                            val decodedPath = PolylineUtils.decode(geometry, 5).map { LatLng(it.latitude(), it.longitude()) }
                            if (currentRouteAnnotation != null && decodedPath != currentRoutePoints) {
                                polylineAnnotationManager.delete(currentRouteAnnotation!!)
                            }
                            val points = decodedPath.map { Point.fromLngLat(it.longitude, it.latitude) }
                            drawHighlightedRoute(points)
                            currentRoutePoints = decodedPath
                            computeCumulativeDistances()
                            totalDistance = if (pointCumDist.isNotEmpty()) pointCumDist.last() / 1000.0 else route.distance() / 1000.0
                            remainingDistance = totalDistance
                            estimatedTime = formatDuration(totalDuration)
                            lastRouteFetchTime = System.currentTimeMillis()
                            aiAlertedLocations.clear()

                            binding.txtDistance.text = String.format("%.2f km", remainingDistance)
                            binding.txtTime.text = estimatedTime
                            updateNextTurnInfo()

                            if (!initialCameraSet) {
                                setInitialCameraBounds()
                            }

                            Log.d(TAG, "Safe route fetched: distance=$totalDistance km, time=$estimatedTime, mode=$profile, steps=${routeSteps.size}")
                        } ?: run {
                            Toast.makeText(this@LiveDriveActivity, "No safe routes available", Toast.LENGTH_LONG).show()
                        }
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        val errorMessage = "No routes available"
                        Log.e(TAG, "Failed to fetch safe route: $errorMessage")
                        Toast.makeText(this@LiveDriveActivity, "Failed to fetch safe route: $errorMessage", Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Log.e(TAG, "Safe route fetch error: ${e.message}", e)
                    Toast.makeText(this@LiveDriveActivity, "Failed to fetch safe route: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun checkRouteDeviation(location: Location) {
        if (currentRoutePoints.isEmpty() || destinationLatLng == null) {
            Log.w(TAG, "No route or destination, skipping deviation check")
            return
        }

        val userLocation = Location("user").apply {
            latitude = location.latitude
            longitude = location.longitude
        }

        var minDistance = Float.MAX_VALUE
        var closestPointIndex = -1
        currentRoutePoints.forEachIndexed { index, routePoint ->
            val routeLocation = Location("route").apply {
                latitude = routePoint.latitude
                longitude = routePoint.longitude
            }
            val distance = userLocation.distanceTo(routeLocation)
            if (distance < minDistance) {
                minDistance = distance
                closestPointIndex = index
            }
        }

        // Validate distance to prevent unrealistic values
        if (minDistance > 1_000_000) {
            Log.w(TAG, "Invalid deviation distance: $minDistance meters, skipping off-route trigger")
            return
        }

        if (minDistance > OFF_ROUTE_THRESHOLD_M && !isOffRoute) {
            isOffRoute = true
            Log.d(TAG, "User is off-route by $minDistance meters at point index $closestPointIndex")
            Toast.makeText(this, "You are off the route. Recalculating...", Toast.LENGTH_SHORT).show()
            fetchRoute(LatLng(location.latitude, location.longitude), destinationLatLng!!)
        } else if (minDistance <= OFF_ROUTE_THRESHOLD_M && isOffRoute) {
            isOffRoute = false
            Log.d(TAG, "User is back on route")
            Toast.makeText(this, "Back on route", Toast.LENGTH_SHORT).show()
            updateNextTurnInfo()
        }
    }

    private fun updateUserLocation(location: Location) {
        val positionPoint = Point.fromLngLat(location.longitude, location.latitude)
        val position = LatLng(location.latitude, location.longitude)

        if (userAnnotation == null) {
            val options = PointAnnotationOptions()
                .withPoint(positionPoint)
                .withIconImage("user-icon")
                .withIconAnchor(IconAnchor.BOTTOM)
            userAnnotation = pointAnnotationManager.create(options)
            Log.d(TAG, "Created new user annotation at: $position")
        } else {
            userAnnotation?.point = positionPoint
            Log.d(TAG, "Updated user annotation to: $position")
        }

        mapboxMap.flyTo(
            CameraOptions.Builder()
                .center(positionPoint)
                .bearing(location.bearing.toDouble())
                .pitch(60.0) // Increased for 3D visuals
                .zoom(INITIAL_ZOOM_LEVEL)
                .build()
        )
        Log.d(TAG, "Camera centered to: $position, zoom: $INITIAL_ZOOM_LEVEL")
    }

    private fun updateSpeed(location: Location) {
        val speedSettings = getSharedPreferences("SpeedSettings", MODE_PRIVATE)
        val showOnMap = speedSettings.getBoolean("show_on_map", true)
        if (!showOnMap) {
            binding.speedMeter.visibility = View.GONE
            binding.speedNumber.text = "0"
            return
        }

        val speedKmH = if (location.hasSpeed()) location.speed * 3.6f else 0f
        val speedText = DecimalFormat("#").format(speedKmH)
        binding.speedNumber.text = speedText
        binding.speedMeter.visibility = View.VISIBLE
        Log.d(TAG, "Speed updated: $speedText km/h")
    }

    private fun calculateRemainingAlongRoute(location: Location) {
        if (currentRoutePoints.isEmpty() || pointCumDist.isEmpty()) {
            // Fallback to straight-line distance
            if (destinationLatLng != null) {
                val currentLocation = Location("current").apply {
                    latitude = location.latitude
                    longitude = location.longitude
                }
                val destLocation = Location("destination").apply {
                    latitude = destinationLatLng!!.latitude
                    longitude = destinationLatLng!!.longitude
                }
                remainingDistance = currentLocation.distanceTo(destLocation) / 1000.0
            } else {
                remainingDistance = 0.0
            }
            return
        }

        val userLocation = Location("user").apply {
            latitude = location.latitude
            longitude = location.longitude
        }

        var minDistance = Float.MAX_VALUE
        var closestIndex = 0
        currentRoutePoints.forEachIndexed { index, routePoint ->
            val routeLocation = Location("route").apply {
                latitude = routePoint.latitude
                longitude = routePoint.longitude
            }
            val distance = userLocation.distanceTo(routeLocation)
            if (distance < minDistance) {
                minDistance = distance
                closestIndex = index
            }
        }

        val distToClosestAlongRoute = pointCumDist[closestIndex]
        var remainingMeters = pointCumDist.last() - distToClosestAlongRoute
        remainingMeters += minDistance.toDouble() // Add perpendicular distance approximation
        remainingDistance = remainingMeters / 1000.0 // in km
    }

    private fun updateNavigationInfo(location: Location) {
        binding.txtDistance.text = String.format("%.2f km", remainingDistance)

        val speedKmH = if (location.hasSpeed()) location.speed * 3.6f else 0f
        if (speedKmH > 1.0f) {
            val hours = remainingDistance / speedKmH
            val hoursInt = hours.toInt()
            val minutes = ((hours - hoursInt) * 60).toInt()
            estimatedTime = if (hoursInt > 0) {
                String.format("%dh %dm", hoursInt, minutes)
            } else {
                String.format("%dm", minutes)
            }
        } else if (totalDuration > 0 && totalDistance > 0) {
            val remainingDuration = totalDuration * (remainingDistance / totalDistance)
            estimatedTime = formatDuration(remainingDuration)
        } else {
            estimatedTime = "N/A"
        }

        binding.txtTime.text = estimatedTime
        Log.d(TAG, "Navigation updated: distance=$remainingDistance km, time=$estimatedTime")

        updateNextTurnInfo()
    }

    private fun updateNextTurnInfo() {
        if (routeSteps.isEmpty() || currentLatLng == null) {
            binding.changeOverdistance.text = "N/A"
            binding.nextChangeOver.text = "Proceed to destination"
            currentNextStepIndex = -1
            nextTurnAnnounced = false
            Log.d(TAG, "No route steps or current location, setting default next turn info")
            return
        }

        val currentLocation = Location("current").apply {
            latitude = currentLatLng!!.latitude
            longitude = currentLatLng!!.longitude
        }

        var nextStep: Step? = null
        var distanceToNext: Float = Float.MAX_VALUE
        var nextStepIndex: Int = -1

        routeSteps.forEachIndexed { index, step ->
            if (index in crossedStepIndices) return@forEachIndexed

            val stepEnd = Location("step").apply {
                latitude = step.end_location.latitude
                longitude = step.end_location.longitude
            }
            val distance = currentLocation.distanceTo(stepEnd)

            if (distance <= TURN_CROSS_THRESHOLD_M) {
                crossedStepIndices.add(index)
                nextTurnAnnounced = false
                Log.d(TAG, "Step $index crossed: distance=$distance m")
                return@forEachIndexed
            }

            if (distance < distanceToNext) {
                distanceToNext = distance
                nextStep = step
                nextStepIndex = index
            }
        }

        if (nextStepIndex != currentNextStepIndex) {
            currentNextStepIndex = nextStepIndex
            nextTurnAnnounced = false
        }

        if (nextStep != null && distanceToNext < 5000) {
            binding.changeOverdistance.text = if (distanceToNext < 1000) {
                "${distanceToNext.toInt()} m"
            } else {
                val decimalFormat = DecimalFormat("#.##")
                "${decimalFormat.format(distanceToNext / 1000)} km"
            }
            binding.nextChangeOver.text = nextStep!!.instructions
                ?.trim()
                ?.takeIf { it.isNotEmpty() } ?: "Continue straight"
            Log.d(TAG, "Next turn updated: index=$nextStepIndex, distance=${binding.changeOverdistance.text}, instruction=${binding.nextChangeOver.text}")

            if (distanceToNext <= VOICE_ANNOUNCEMENT_THRESHOLD_M && !nextTurnAnnounced && !isLocationUpdatesPaused) {
                val announcement = "In ${binding.changeOverdistance.text}, ${binding.nextChangeOver.text}"
                tts.speak(announcement, TextToSpeech.QUEUE_FLUSH, null, null)
                nextTurnAnnounced = true
                Log.d(TAG, "Voice announcement: $announcement")
            }
        } else {
            binding.changeOverdistance.text = "N/A"
            binding.nextChangeOver.text = "Proceed to destination"
            currentNextStepIndex = -1
            nextTurnAnnounced = false
            Log.d(TAG, "No valid next turn found; all steps crossed or out of range")
        }
    }

    private fun useDefaultLocation() {
        if (!isMapReady) {
            Log.w(TAG, "Map not ready, deferring default location setup")
            pendingDefaultLocation = true
            return
        }
        val defaultLocation = LatLng(30.3753, 69.3451)
        currentLatLng = defaultLocation
        pointAnnotationManager.deleteAll()
        polylineAnnotationManager.deleteAll()
        userAnnotation = null
        destinationAnnotation = null
        currentRouteAnnotation = null
        val defaultPoint = Point.fromLngLat(defaultLocation.longitude, defaultLocation.latitude)
        val options = PointAnnotationOptions()
            .withPoint(defaultPoint)
            .withIconImage("user-icon")
            .withIconAnchor(IconAnchor.BOTTOM)
        userAnnotation = pointAnnotationManager.create(options)
        mapboxMap.flyTo(CameraOptions.Builder().center(defaultPoint).zoom(INITIAL_ZOOM_LEVEL).build())
        binding.changeOverdistance.text = "N/A"
        binding.nextChangeOver.text = "N/A"
        binding.speedNumber.text = "0"
        binding.txtDistance.text = "N/A"
        binding.txtTime.text = "N/A"
        Toast.makeText(this, "Unable to load route due to missing coordinates", Toast.LENGTH_LONG).show()
        pendingDefaultLocation = false
        Log.d(TAG, "Set default location: $defaultLocation")
    }

    private fun loadLocationsOnMap() {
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

                        val locationId = data["id"] as? String
                            ?: data["Id"] as? String
                            ?: doc.id

                        val geoPoint = data["geoPoint"] as? GeoPoint
                            ?: data["location"] as? GeoPoint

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

                        Log.d(TAG, "Location loaded: ${location.title}, Status: ${location.status}, GeoPoint: ${location.geoPoint}")
                        location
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

                Log.d(TAG, "=== LOCATION LOADING SUMMARY ===")
                Log.d(TAG, "Total documents from Firestore: ${snapshot?.documents?.size}")
                Log.d(TAG, "Successfully converted locations: ${locations.size}")
                Log.d(TAG, "After status filter (pending/approved): ${statusFilteredLocations.size}")
                Log.d(TAG, "After user concerns filter: ${finalFilteredLocations.size}")

                val pendingCount = locations.count { it.status == "pending" }
                val approvedCount = locations.count { it.status == "approved" }
                val otherStatusCount = locations.count { it.status != "pending" && it.status != "approved" }

                Log.d(TAG, "Status breakdown - Pending: $pendingCount, Approved: $approvedCount, Other: $otherStatusCount")

                val androidLocations = locations.filter { it.geoPoint != null }
                val iosLocations = locations.size - androidLocations.size

                Log.d(TAG, "Platform breakdown - Android: ${androidLocations.size}, iOS: $iosLocations")

                locations.take(3).forEach { location ->
                    Log.d(TAG, "Sample location: Title=${location.title}, Status=${location.status}, HasGeoPoint=${location.geoPoint != null}")
                }

                updateMapMarkers(finalFilteredLocations)
            }
    }

    private fun updateMapMarkers(locations: List<MyUnsafeLocation>?) {
        pointAnnotationManager.deleteAll()
        // Do NOT delete polylines here - this keeps the route intact
        userAnnotation = null
        destinationAnnotation = null
        val current = currentLatLng
        val destination = destinationLatLng
        var validUnsafeLocations = 0

        if (current != null && current.latitude != 0.0 && current.longitude != 0.0) {
            val positionPoint = Point.fromLngLat(current.longitude, current.latitude)
            val options = PointAnnotationOptions()
                .withPoint(positionPoint)
                .withIconImage("user-icon")
                .withIconAnchor(IconAnchor.BOTTOM)
            userAnnotation = pointAnnotationManager.create(options)
            Log.d(TAG, "User annotation added at: ($current)")
        }

        if (destination != null && destination.latitude != 0.0 && destination.longitude != 0.0) {
            val positionPoint = Point.fromLngLat(destination.longitude, destination.latitude)
            val options = PointAnnotationOptions()
                .withPoint(positionPoint)
                .withIconImage("dest-icon")
                .withIconAnchor(IconAnchor.BOTTOM)
            destinationAnnotation = pointAnnotationManager.create(options)
            Log.d(TAG, "Destination annotation added at: ($destination)")
        }

        unsafeList.clear()
        if (locations != null) {
            mapboxMap.getStyle { style ->
                locations.forEach { loc ->
                    if (loc.geoPoint == null) {
                        Log.w(TAG, "Skipping invalid unsafe location: id=${loc.id}, title=${loc.title}")
                        return@forEach
                    }
                    if (userConcerns.isEmpty() || loc.category in userConcerns) {
                        if (!unsafeList.any { it.id == loc.id }) {
                            unsafeList.add(loc)
                            Log.d(TAG, "Added unsafe location to list: id=${loc.id}, title=${loc.title}, category=${loc.category}")
                        }

                        val category = loc.category
                        val iconId = "unsafe-${category.replace(" ", "_").lowercase()}"
                        if (!style.hasStyleImage(iconId)) {
                            val bitmap = getCategoryIcon(category)
                            style.addImage(iconId, bitmap)
                        }
                        val positionPoint = Point.fromLngLat(loc.geoPoint.longitude, loc.geoPoint.latitude)
                        val options = PointAnnotationOptions()
                            .withPoint(positionPoint)
                            .withIconImage(iconId)
                            .withIconAnchor(IconAnchor.CENTER)
                        pointAnnotationManager.create(options)
                        validUnsafeLocations++
                        Log.d(TAG, "Annotation added for unsafe location: id=${loc.id}, title=${loc.title}, position=($positionPoint)")
                    }
                }
            }
        }

        if (validUnsafeLocations == 0 && !locations.isNullOrEmpty()) {
            Toast.makeText(this, "No valid unsafe locations found for your concerns", Toast.LENGTH_LONG).show()
        }
        // Do NOT call initializeRoute() here - route is managed separately and should persist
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
        start: LatLng,
        end: LatLng,
        profile: String,
        exclude: List<String>,
        attempt: Int = 1
    ): List<DirectionsRoute>? {

        val routeOptions = RouteOptions.builder()
            .coordinatesList(listOf(Point.fromLngLat(start.longitude, start.latitude), Point.fromLngLat(end.longitude, end.latitude)))
            .profile(profile)
            .overview(DirectionsCriteria.OVERVIEW_FULL)
            .steps(true)
            .alternatives(true)
            .excludeList(exclude)
            .build()

        val client = MapboxDirections.builder()
            .routeOptions(routeOptions)
            .accessToken(getString(R.string.mapbox_access_token))
            .build()

        return try {
            suspendCancellableCoroutine { cont ->
                client.enqueueCall(object : Callback<DirectionsResponse> {
                    override fun onResponse(call: Call<DirectionsResponse>, response: Response<DirectionsResponse>) {
                        if (response.isSuccessful) {
                            cont.resume(response.body()?.routes() ?: emptyList())
                        } else {
                            cont.resumeWithException(Exception("HTTP error ${response.code()} ${response.message()}"))
                        }
                    }

                    override fun onFailure(call: Call<DirectionsResponse>, t: Throwable) {
                        cont.resumeWithException(t)
                    }
                })
                cont.invokeOnCancellation {
                    client.cancelCall()
                }
            }
        } catch (e: Exception) {
            if (attempt < MAX_RETRY_ATTEMPTS) {
                Log.w(TAG, "Directions API attempt $attempt failed: ${e.message}")
                delay(RETRY_DELAY_MS)
                fetchDirections(start, end, profile, exclude, attempt + 1)
            } else {
                Log.e(TAG, "Directions API failed after $MAX_RETRY_ATTEMPTS attempts: ${e.message}")
                null
            }
        }
    }

    private fun fetchRoute(start: LatLng, end: LatLng) {
        CoroutineScope(Dispatchers.IO).launch {
            val now = System.currentTimeMillis()
            if (now - lastRouteFetchAttempt < ROUTE_FETCH_DEBOUNCE_MS) {
                Log.d(TAG, "Route fetch debounced")
                return@launch
            }
            lastRouteFetchAttempt = now

            if (now - lastRouteFetchTime < MIN_ROUTE_FETCH_INTERVAL_MS && !isOffRoute) {
                Log.d(TAG, "Skipping route fetch: interval not elapsed and not off-route")
                return@launch
            }

            if (isRouteFetching) {
                Log.d(TAG, "Route fetch in progress, skipping")
                return@launch
            }
            isRouteFetching = true

            if (start.latitude == 0.0 || start.longitude == 0.0 || end.latitude == 0.0 || end.longitude == 0.0) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@LiveDriveActivity, "Invalid coordinates", Toast.LENGTH_SHORT).show()
                    binding.changeOverdistance.text = "N/A"
                    binding.nextChangeOver.text = "Proceed to destination"
                }
                isRouteFetching = false
                return@launch
            }

            if (!isNetworkAvailable()) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@LiveDriveActivity, "No internet connection", Toast.LENGTH_SHORT).show()
                    binding.changeOverdistance.text = "N/A"
                    binding.nextChangeOver.text = "Proceed to destination"
                }
                isRouteFetching = false
                return@launch
            }

            try {
                val avoidTolls = sharedPreferences.getBoolean("avoid_toll_roads", true) && travelMode == "drive"
                val avoidHighways = sharedPreferences.getBoolean("avoid_highways", true) && travelMode == "drive"
                val avoidDifficultJunctions = sharedPreferences.getBoolean("avoid_difficult_junctions", true)
                val excludeList = mutableListOf<String>()
                if (avoidTolls) excludeList.add(DirectionsCriteria.EXCLUDE_TOLL)
                if (avoidHighways) excludeList.add(DirectionsCriteria.EXCLUDE_MOTORWAY)

                var profile = if (travelMode == "bike") DirectionsCriteria.PROFILE_CYCLING else DirectionsCriteria.PROFILE_DRIVING
                var routes = fetchDirections(start, end, profile, excludeList)

                if (travelMode == "bike" && (routes.isNullOrEmpty())) {
                    Log.w(TAG, "No biking routes found, falling back to driving mode")
                    withContext(Dispatchers.Main) {
                        Toast.makeText(this@LiveDriveActivity, "No biking routes available, using driving route", Toast.LENGTH_LONG).show()
                    }
                    profile = DirectionsCriteria.PROFILE_DRIVING
                    routes = fetchDirections(start, end, profile, excludeList)
                }

                withContext(Dispatchers.Main) {
                    if (!routes.isNullOrEmpty()) {
                        val shortestRoute = if (avoidDifficultJunctions) {
                            routes.minByOrNull { route ->
                                route.legs()?.firstOrNull()?.steps()?.count { step ->
                                    val type = step.maneuver()?.type() ?: ""
                                    type == "turn" || type.contains("roundabout") || type == "fork" || type == "merge" || type.contains("ramp")
                                } ?: Int.MAX_VALUE
                            }
                        } else {
                            routes.minByOrNull { it.distance() }
                        }

                        shortestRoute?.let { route ->
                            val firstLeg = route.legs()?.firstOrNull()
                            routeSteps = firstLeg?.steps()?.map { step ->
                                Step(
                                    distance = step.distance() ?: 0.0,
                                    duration = step.duration() ?: 0.0,
                                    end_location = LatLng(step.maneuver().location().latitude(), step.maneuver().location().longitude()),
                                    instructions = step.maneuver()?.instruction() ?: ""
                                )
                            } ?: emptyList()
                            crossedStepIndices.clear()
                            nextTurnAnnounced = false
                            totalDuration = route.duration()
                            val geometry = route.geometry() ?: ""
                            val decodedPath = PolylineUtils.decode(geometry, 5).map { LatLng(it.latitude(), it.longitude()) }
                            if (currentRouteAnnotation != null && decodedPath != currentRoutePoints) {
                                polylineAnnotationManager.delete(currentRouteAnnotation!!)
                            }
                            val points = decodedPath.map { Point.fromLngLat(it.longitude, it.latitude) }
                            drawHighlightedRoute(points)
                            currentRoutePoints = decodedPath
                            computeCumulativeDistances()
                            totalDistance = if (pointCumDist.isNotEmpty()) pointCumDist.last() / 1000.0 else route.distance() / 1000.0
                            remainingDistance = totalDistance
                            estimatedTime = formatDuration(totalDuration)
                            lastRouteFetchTime = System.currentTimeMillis()

                            binding.txtDistance.text = String.format("%.2f km", remainingDistance)
                            binding.txtTime.text = estimatedTime
                            updateNextTurnInfo()

                            if (!initialCameraSet) {
                                setInitialCameraBounds() }

                            Log.d(TAG, "Route fetched: distance=$totalDistance km, time=$estimatedTime, mode=$profile, steps=${routeSteps.size}")
                        } ?: run {
                            Toast.makeText(this@LiveDriveActivity, "No valid routes available", Toast.LENGTH_LONG).show()
                            binding.changeOverdistance.text = "N/A"
                            binding.nextChangeOver.text = "Proceed to destination"
                        }
                    } else {
                        val errorMessage = "No routes available"
                        Log.e(TAG, "Failed to fetch route: $errorMessage")
                        Toast.makeText(this@LiveDriveActivity, "Failed to fetch route: $errorMessage", Toast.LENGTH_LONG).show()
                        binding.changeOverdistance.text = "N/A"
                        binding.nextChangeOver.text = "Proceed to destination"
                    }
                    isRouteFetching = false
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Log.e(TAG, "Route fetch error: ${e.message}", e)
                    Toast.makeText(this@LiveDriveActivity, "Failed to fetch route: ${e.message}", Toast.LENGTH_SHORT).show()
                    binding.changeOverdistance.text = "N/A"
                    binding.nextChangeOver.text = "Proceed to destination"
                    isRouteFetching = false
                }
            }
        }
    }

    private fun showNotificationAlert(unsafeLoc: MyUnsafeLocation, distanceKm: Float) {
        if (!sharedPref.getBoolean("location_alerts", true)) {
            Log.d(TAG, "Location alerts disabled, skipping notification alert")
            return
        }

        Log.d(TAG, "Showing alert dialog for unsafe location: id=${unsafeLoc.id}, title=${unsafeLoc.title}, distance=$distanceKm km")
        val dialog = NotificationAlert(this, unsafeLoc, distanceKm)
        dialog.show()

        val userId = FirebaseAuth.getInstance().currentUser?.uid
        if (userId == null) {
            Log.e(TAG, "No authenticated user, cannot send notification")
            return
        }

        val (title, message) = when (unsafeLoc.category) {
            "High Car Theft Area" -> {
                "Car Theft Area Alert" to "High risk of car theft reported in your area. Secure your vehicle and stay cautious. Stay safe and vigilant."
            }
            "High Crime Areas" -> {
                "High Crime Area Alert" to "High risk of violent crime reported in your area. Exercise extreme caution and remain vigilant. Stay safe and aware."
            }
            "High Violent Crime" -> {
                "High Violent Crime Area Alert" to "High risk of violent crime reported in your area. Exercise extreme caution and remain vigilant. Stay safe and aware."
            }
            "Registered Sex Offenders" -> {
                "Sexual Assault Alert" to "High risk of sexual assault reported in your area. Stay vigilant and avoid risky situations. Stay safe and aware."
            }
            "Kidnappings" -> {
                "Kidnappings Alert" to "High risk of kidnappings reported nearby. Remain cautious and avoid secluded areas. Stay safe and alert."
            }
            "Car Jacking" -> {
                "Car Jackings Alert" to "High risk of car jackings reported in your vicinity. Stay vigilant and secure your vehicle. Avoid isolated areas. Stay safe."
            }
            "Historical Sundown Towns" -> {
                "Historical Sundown Town Alert" to "Please be aware of the area's historical significance and exercise caution, especially if you belong to marginalized communities."
            }
            "Racially Discriminatory Area" -> {
                "Racially Discriminatory Area Alert" to "Racially Discriminatory Area! Exercise vigilance, especially if you belong to marginalized groups. Stay safe and vigilant."
            }
            "Overspeeding" -> {
                "Over Speeding Alert" to "You are exceeding your speed limit. It's too risky. Slow down to stay safe."
            }
            else -> {
                "Unknown Unsafe Area Alert" to "You are in an unknown unsafe area. Please stay vigilant and exercise caution."
            }
        }

        val notification = Notification(
            id = UUID.randomUUID().toString(),
            title = title,
            message = message,
            isRead = false,
            timestamp = System.currentTimeMillis(),
            senderUid = "system",
            receiverUid = userId,
            latitude = unsafeLoc.geoPoint?.latitude ?: 0.0,
            longitude = unsafeLoc.geoPoint?.longitude ?: 0.0
        )

        CoroutineScope(Dispatchers.IO).launch {
            try {
                FirebaseFirestore.getInstance()
                    .collection("Notifications")
                    .document(notification.id)
                    .set(notification)
                    .await()
                Log.d(TAG, "In-app notification stored in Firestore: ${notification.id}, title: $title")

                Log.d(TAG, "Fetching FCM token for current user: $userId")
                val userDoc = FirebaseFirestore.getInstance()
                    .collection("Users")
                    .document(userId)
                    .get()
                    .await()
                Log.d(TAG, "Current user document exists: ${userDoc.exists()}, data: ${userDoc.data}")

                if (!userDoc.exists()) {
                    Log.e(TAG, "Current user document does not exist for UID: $userId")
                    withContext(Dispatchers.Main) {
                        Toast.makeText(this@LiveDriveActivity, "User data not found", Toast.LENGTH_SHORT).show()
                    }
                    return@launch
                }

                val fcmToken = userDoc.getString("fcmToken")
                if (fcmToken.isNullOrEmpty()) {
                    Log.w(TAG, "FCM token is empty for current user UID: $userId")
                    withContext(Dispatchers.Main) {
                        Toast.makeText(this@LiveDriveActivity, "FCM token not available for current user", Toast.LENGTH_SHORT).show()
                    }
                    return@launch
                }
                Log.d(TAG, "Current user FCM token retrieved: $fcmToken")

                val retrofit = Retrofit.Builder()
                    .baseUrl("https://appistaan.com/cardioSpot/api/safestarr/") // Adjust if needed
                    .addConverterFactory(GsonConverterFactory.create())
                    .build()

                val api = retrofit.create(ApiService::class.java)

                val notificationRequest = NotificationRequest(
                    fcm_token = fcmToken,
                    title = notification.title,
                    body = notification.message,
                    data = mapOf(
                        "id" to notification.id,
                        "title" to notification.title,
                        "message" to notification.message,
                        "timestamp" to notification.timestamp.toString(),
                        "senderUid" to notification.senderUid,
                        "receiverUid" to notification.receiverUid
                    )
                )
                Log.d(TAG, "Sending push notification to CURRENT USER: $notificationRequest")

                try {
                    val response = api.sendNotification(notificationRequest)
                    if (response.isSuccessful) {
                        Log.d(TAG, "Push notification sent successfully to current user: $userId")
                        withContext(Dispatchers.Main) {
                            Toast.makeText(this@LiveDriveActivity, "Safety alert sent to your device", Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        Log.e(TAG, "Failed to send push notification to current user: $userId, code: ${response.code()}, body: ${response.errorBody()?.string()}")
                        withContext(Dispatchers.Main) {
                            Toast.makeText(this@LiveDriveActivity, "Failed to send push notification: ${response.code()}", Toast.LENGTH_SHORT).show()
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Exception sending push notification to current user: $userId: ${e.message}", e)
                    withContext(Dispatchers.Main) {
                        Toast.makeText(this@LiveDriveActivity, "Error sending push notification: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error processing notification: ${e.message}", e)
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@LiveDriveActivity, "Failed to process notification: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun computeCumulativeDistances() {
        if (currentRoutePoints.isEmpty()) return
        val cumDist = mutableListOf(0.0)
        for (i in 1 until currentRoutePoints.size) {
            val p1 = currentRoutePoints[i - 1]
            val p2 = currentRoutePoints[i]
            val loc1 = Location("p1").apply {
                latitude = p1.latitude
                longitude = p1.longitude
            }
            val loc2 = Location("p2").apply {
                latitude = p2.latitude
                longitude = p2.longitude
            }
            val segDist = loc1.distanceTo(loc2).toDouble()
            cumDist.add(cumDist.last() + segDist)
        }
        pointCumDist = cumDist
    }

    private fun drawHighlightedRoute(points: List<Point>) {
        val lineOptions = PolylineAnnotationOptions()
            .withPoints(points)
            .withLineColor(ColorUtils.colorToRgbaString(Color.parseColor("#EA4B07")))
            .withLineWidth(12.0)
            .withLineOpacity(1.0)
        currentRouteAnnotation = polylineAnnotationManager.create(lineOptions)

        val shadowOptions = PolylineAnnotationOptions()
            .withPoints(points)
            .withLineColor(ColorUtils.colorToRgbaString(Color.BLACK))
            .withLineWidth(16.0) // Slightly thicker for shadow
            .withLineOpacity(0.3)
        polylineAnnotationManager.create(shadowOptions)
        Log.d(TAG, "Highlighted route drawn with main line and shadow")
    }

    private fun formatDuration(seconds: Double): String {
        val hours = (seconds / 3600).toInt()
        val mins = ((seconds % 3600) / 60).toInt()
        return if (hours > 0) "$hours h $mins min" else "$mins min"
    }

    override fun onResume() {
        super.onResume()
        if (isMapReady && currentLatLng != null && destinationLatLng != null) {
            initializeRoute()
        }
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
        if (::tts.isInitialized) {
            tts.stop()
            tts.shutdown()
        }
        Log.d(TAG, "Activity destroyed, listeners and resources cleaned up")
    }

    private fun hideNavigationBar() {
        window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                        View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                )
    }

    data class Step(
        val distance: Double,
        val duration: Double,
        val end_location: LatLng,
        val instructions: String?
    )
}