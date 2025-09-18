package com.example.safestarr.ui


import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PorterDuff
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.GestureDetectorCompat
import androidx.core.view.GravityCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import com.example.safestarr.R
import com.example.safestarr.bottomSheets.BsMainDashboardBottomSheet
import com.example.safestarr.bottomSheets.LocationInformationPicsBottomSheet
import com.example.safestarr.bottomSheets.SaveLocationDetailBottomSheet
import com.example.safestarr.bottomSheets.SuspiciousActivityBottomSheet
import com.example.safestarr.dataModel.MyUnsafeLocation
import com.example.safestarr.dataModel.Notification
import com.example.safestarr.dataModel.User
import com.example.safestarr.databinding.ActivityDashboardBinding
import com.example.safestarr.dialogs.EmergencyAlert
import com.example.safestarr.dialogs.EmergencyOptionDialog
import com.example.safestarr.utils.FireRef
import com.example.safestarr.utils.NotificationDatabase
import com.example.safestarr.utils.SharedPref
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.GeoPoint
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import com.google.firebase.messaging.FirebaseMessaging
import com.mapbox.geojson.Point
import com.mapbox.maps.CameraOptions
import com.mapbox.maps.MapView
import com.mapbox.maps.MapboxMap
import com.mapbox.maps.Style
import com.mapbox.maps.plugin.annotation.annotations
import com.mapbox.maps.plugin.annotation.generated.PointAnnotation
import com.mapbox.maps.plugin.annotation.generated.PointAnnotationManager
import com.mapbox.maps.plugin.annotation.generated.PointAnnotationOptions
import com.mapbox.maps.plugin.annotation.generated.createPointAnnotationManager
import com.mapbox.maps.plugin.gestures.gestures
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlin.math.abs

class DashboardActivity : AppCompatActivity(),
    LocationListener,
    BsMainDashboardBottomSheet.OnBottomSheetDismissListener,
    com.mapbox.maps.plugin.gestures.OnMapClickListener {

    internal lateinit var binding: ActivityDashboardBinding
    private lateinit var mapView: MapView
    private lateinit var mapboxMap: MapboxMap
    private lateinit var pointAnnotationManager: PointAnnotationManager
    private lateinit var gestureDetector: GestureDetectorCompat
    private lateinit var bottomSheetOpenerGestureDetector: GestureDetectorCompat
    private lateinit var sharedPrefs: SharedPref
    private lateinit var locationManager: LocationManager
    private var currentLocationAnnotation: PointAnnotation? = null
    private var locationDialog: AlertDialog? = null
    private var bottomSheetFragment: BsMainDashboardBottomSheet? = null
    private var bottomSheetBehavior: com.google.android.material.bottomsheet.BottomSheetBehavior<View>? = null
    private val unsafeList = mutableListOf<MyUnsafeLocation>()
    private var unsafeListenerRegistration: ListenerRegistration? = null
    private var userConcerns = listOf<String>()
    private var emergencyDialog: EmergencyOptionDialog? = null
    private var isInitialCameraSet = false // Track if camera has been set initially

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        ) {
            checkAndPromptLocationServices()
        } else {
            handlePermissionDenied()
        }
    }

    private val notificationUpdateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                "com.example.safestarr.NOTIFICATION_UPDATED" -> {
                    Log.d("DashboardActivity", "Notification update received, refreshing indicator")
                    setupNotificationIndicator()
                }
            }
        }
    }

    private val locationUpdateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                "com.example.safestarr.LOCATION_UPDATED" -> {
                    Log.d("DashboardActivity", "Location updated received")
                }
                "com.example.safestarr.LOCATION_REMOVED" -> {
                    Log.d("DashboardActivity", "Location removed received")
                }
            }
        }
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        binding = ActivityDashboardBinding.inflate(layoutInflater)
        setContentView(binding.root)
        enableEdgeToEdge()
        hideNavigationBar()
        onOtherClicks()

        sharedPrefs = SharedPref(this)
        locationManager = getSystemService(LOCATION_SERVICE) as LocationManager

        // Generate and save FCM token
        generateAndSaveFcmToken()

        // Fetch user concerns
        fetchUserConcerns()

        // Initialize Mapbox
        mapView = binding.map
        mapboxMap = mapView.getMapboxMap()
        mapboxMap.loadStyleUri(Style.MAPBOX_STREETS) {
            // Enable 3D buildings
            mapboxMap.getStyle()?.setStyleLayerProperty(
                "building-extrusion",
                "visibility",
                com.mapbox.bindgen.Value.valueOf("visible")
            )
            // Set initial camera with 3D perspective
            mapboxMap.setCamera(
                CameraOptions.Builder()
                    .center(Point.fromLngLat(0.0, 0.0))
                    .zoom(10.0)
                    .pitch(45.0)
                    .build()
            )
            initMap()
        }

        val filter = IntentFilter().apply {
            addAction("com.example.safestarr.LOCATION_UPDATED")
            addAction("com.example.safestarr.LOCATION_REMOVED")
            addAction("com.example.safestarr.NOTIFICATION_UPDATED")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            registerReceiver(locationUpdateReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            registerReceiver(notificationUpdateReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(locationUpdateReceiver, filter)
            registerReceiver(notificationUpdateReceiver, filter)
        }

        binding.menu.setOnClickListener {
            if (binding.drawerLayout.isDrawerOpen(GravityCompat.START))
                binding.drawerLayout.closeDrawer(GravityCompat.START)
            else
                binding.drawerLayout.openDrawer(GravityCompat.START)
        }
        setupSwipeToOpenDrawer()
        setupBottomSheetListener()
        setupNotificationIndicator()

        intent.getParcelableExtra<MyUnsafeLocation>("unsafe_location")?.let { location ->
            LocationInformationPicsBottomSheet
                .newInstance(location)
                .show(supportFragmentManager, "LocationInfoPicsSheet")
            intent.removeExtra("unsafe_location")
        }
        intent.getParcelableExtra<MyUnsafeLocation>("suspicious_activity")?.let { activity ->
            SuspiciousActivityBottomSheet
                .newInstance(activity)
                .show(supportFragmentManager, "SuspiciousActivitySheet")
            intent.removeExtra("suspicious_activity")
        }
        handleSavedLocationIntent(intent)
    }

    private fun initMap() {
        // Initialize annotation manager for markers
        pointAnnotationManager = mapView.annotations.createPointAnnotationManager()
        mapView.gestures.addOnMapClickListener(this)
        // Enable zoom gestures
        mapView.gestures.pinchToZoomEnabled = true
        mapView.gestures.doubleTapToZoomInEnabled = true
        mapView.gestures.doubleTouchToZoomOutEnabled = true
        requestLocationPermissions()
        loadLocationsOnMap()
    }

    private fun fetchUserConcerns() {
        val userId = FirebaseAuth.getInstance().currentUser?.uid
        if (userId == null) {
            Log.e("DashboardActivity", "No authenticated user, cannot fetch concerns")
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
                    Log.d("DashboardActivity", "User concerns fetched: $userConcerns")

                    withContext(Dispatchers.Main) {
                        if (userConcerns.isEmpty()) {
                            Toast.makeText(
                                this@DashboardActivity,
                                "No concerns selected, showing all unsafe locations",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                        // Reload locations after getting concerns
                        loadLocationsOnMap()
                    }
                } else {
                    Log.w("DashboardActivity", "User document not found for UID: $userId")
                }
            } catch (e: Exception) {
                Log.e("DashboardActivity", "Error fetching user concerns: ${e.message}", e)
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        this@DashboardActivity,
                        "Failed to fetch user concerns",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    private fun setupNotificationIndicator() {
        lifecycleScope.launch {
            try {
                val currentUserUid = FirebaseAuth.getInstance().currentUser?.uid
                if (currentUserUid == null) {
                    Log.w("DashboardActivity", "No user logged in, hiding notification indicator")
                    updateNotificationIndicator(0)
                    return@launch
                }

                NotificationDatabase.getDatabase(this@DashboardActivity)
                    .notificationDao()
                    .getNotificationsByReceiverUid(currentUserUid)
                    .collectLatest { notifications ->
                        val unreadCount = notifications.count { !it.isRead }
                        Log.d("DashboardActivity", "Unread notifications for user $currentUserUid: $unreadCount")
                        updateNotificationIndicator(unreadCount)
                    }
            } catch (e: Exception) {
                Log.e("DashboardActivity", "Error fetching unread notifications: $e")
                updateNotificationIndicator(0)
            }
        }
    }

    private fun updateNotificationIndicator(unreadCount: Int) {
        if (unreadCount > 0) {
            binding.ivIndicator.visibility = View.VISIBLE
            binding.tvUnreadNotificationCount.visibility = View.VISIBLE
            binding.tvUnreadNotificationCount.text =
                if (unreadCount > 9) "9+" else unreadCount.toString()
            Log.d(
                "DashboardActivity",
                "Notification indicator visible, count: ${binding.tvUnreadNotificationCount.text}"
            )
        } else {
            binding.ivIndicator.visibility = View.GONE
            binding.tvUnreadNotificationCount.visibility = View.GONE
            Log.d("DashboardActivity", "Notification indicator hidden, no unread notifications")
        }
    }

    private fun handleSavedLocationIntent(intent: Intent) {
        val locationName = intent.getStringExtra("saved_location_name")
        val locationAddress = intent.getStringExtra("saved_location_address")
        val latitude = intent.getDoubleExtra("saved_location_latitude", 0.0)
        val longitude = intent.getDoubleExtra("saved_location_longitude", 0.0)
        val locationType = intent.getStringExtra("saved_location_type")
        val currentLatitude = intent.getDoubleExtra("current_latitude", 0.0)
        val currentLongitude = intent.getDoubleExtra("current_longitude", 0.0)

        if (locationName != null && locationAddress != null && locationType != null) {
            if (!isFinishing) {
                val fragment = SaveLocationDetailBottomSheet()
                val args = Bundle().apply {
                    putString("location_name", locationName)
                    putString("location_address", locationAddress)
                    putDouble("latitude", latitude)
                    putDouble("longitude", longitude)
                    putString("location_type", locationType)
                    putString("location_id", null)
                    putDouble("current_latitude", currentLatitude)
                    putDouble("current_longitude", currentLongitude)
                }
                fragment.arguments = args
                fragment.show(supportFragmentManager, "SaveLocationSheet")
                Log.d(
                    "DashboardActivity",
                    "SaveLocationDetailBottomSheet shown with name=$locationName, address=$locationAddress, lat=$latitude, lng=$longitude, type=$locationType"
                )
            } else {
                Log.w(
                    "DashboardActivity",
                    "Activity is finishing, cannot show SaveLocationDetailBottomSheet"
                )
            }
            intent.removeExtra("saved_location_name")
            intent.removeExtra("saved_location_address")
            intent.removeExtra("saved_location_latitude")
            intent.removeExtra("saved_location_longitude")
            intent.removeExtra("saved_location_type")
            intent.removeExtra("current_latitude")
            intent.removeExtra("current_longitude")
        }
    }

    private fun setupBottomSheetListener() {
        supportFragmentManager.addFragmentOnAttachListener { _, fragment ->
            if (fragment is BsMainDashboardBottomSheet ||
                fragment is SaveLocationDetailBottomSheet ||
                fragment is LocationInformationPicsBottomSheet
            ) {
                Log.d("DashboardActivity", "${fragment.javaClass.simpleName} attached")
                if (fragment is BsMainDashboardBottomSheet) {
                    bottomSheetFragment = fragment
                    fragment.setOnDismissListener(this)
                }
                binding.bottomSheetOpener.visibility = View.GONE
                fragment.dialog?.setOnShowListener { dialogInterface ->
                    val dialog = dialogInterface as? com.google.android.material.bottomsheet.BottomSheetDialog
                    var bottomSheet =
                        dialog?.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
                    if (bottomSheet == null) {
                        bottomSheet = fragment.view?.parent as? View
                        Log.w(
                            "DashboardActivity",
                            "design_bottom_sheet not found, using fallback: ${bottomSheet?.javaClass?.name}"
                        )
                    }
                    bottomSheet?.let { sheet ->
                        bottomSheetBehavior = com.google.android.material.bottomsheet.BottomSheetBehavior.from(sheet)
                        bottomSheetBehavior?.state = com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
                        bottomSheetBehavior?.isHideable = true
                        bottomSheetBehavior?.isDraggable = true
                    } ?: run {
                        Log.e(
                            "DashboardActivity",
                            "BottomSheet view not found for ${fragment.javaClass.simpleName}"
                        )
                        binding.bottomSheetOpener.visibility = View.VISIBLE
                    }
                } ?: run {
                    Log.e(
                        "DashboardActivity",
                        "Dialog not found for ${fragment.javaClass.simpleName}"
                    )
                    binding.bottomSheetOpener.visibility = View.VISIBLE
                }
            }
        }

        supportFragmentManager.addOnBackStackChangedListener {
            val bottomSheet = supportFragmentManager.findFragmentByTag("BsMainDashboardBottomSheet")
                ?: supportFragmentManager.findFragmentByTag("SaveLocationSheet")
                ?: supportFragmentManager.findFragmentByTag("LocationInfoPicsSheet")
            binding.bottomSheetOpener.visibility =
                if (bottomSheet == null) View.VISIBLE else View.GONE
            Log.d(
                "DashboardActivity",
                "Back stack changed, bottomSheetOpener visibility: ${binding.bottomSheetOpener.visibility}"
            )
        }
    }

    override fun onBottomSheetDismissed() {
        binding.bottomSheetOpener.visibility = View.VISIBLE
        Log.d("DashboardActivity", "Bottom sheet dismissed, bottomSheetOpener set to VISIBLE")
    }

    private fun onOtherClicks() {
        binding.search.setOnClickListener {
            val intent = Intent(this, MainSearchActivity::class.java).apply {
                putExtra("caller", "DashboardActivity")
            }
            startActivity(intent)
        }
        binding.notifiContacts.setOnClickListener {
            showEmergencyAlert()
        }
    }

    private fun requestLocationPermissions() {
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            checkAndPromptLocationServices()
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    private fun checkAndPromptLocationServices() {
        val isGpsEnabled = locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)
        val isNetworkEnabled = locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)

        if (isGpsEnabled || isNetworkEnabled) {
            locationDialog?.dismiss()
            locationDialog = null
            startLocationUpdates()
            Log.d("DashboardActivity", "Location services enabled, dialog dismissed")
            return
        }

        if (locationDialog?.isShowing == true) {
            Log.d("DashboardActivity", "Location dialog already showing")
            return
        }

        locationDialog = AlertDialog.Builder(this)
            .setTitle("Enable Location Services")
            .setMessage("This app requires location services to be enabled to function properly. Please turn on location services.")
            .setPositiveButton("Go to Settings") { _, _ ->
                startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                Log.d("DashboardActivity", "Navigating to location settings")
            }
            .setNegativeButton("Cancel") { dialog, _ ->
                Toast.makeText(this, "Location services required", Toast.LENGTH_SHORT).show()
                Log.d("DashboardActivity", "Location dialog cancel clicked, reopening dialog")
                dialog.dismiss()
                checkAndPromptLocationServices()
            }
            .setCancelable(false)
            .show()
        Log.d("DashboardActivity", "Location dialog shown")
    }

    private fun handlePermissionDenied() {
        if (shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION) ||
            shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_COARSE_LOCATION)
        ) {
            AlertDialog.Builder(this)
                .setTitle("Location Permission Required")
                .setMessage("This app requires location access to function properly. Please grant location permissions.")
                .setPositiveButton("OK") { _, _ ->
                    requestLocationPermissions()
                }
                .setNegativeButton("Cancel") { _, _ ->
                    requestLocationPermissions()
                }
                .setCancelable(false)
                .show()
        } else {
            AlertDialog.Builder(this)
                .setTitle("Location Permission Denied")
                .setMessage("Location permissions are required. Please enable them in the app settings.")
                .setPositiveButton("Go to Settings") { _, _ ->
                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", packageName, null)
                    }
                    startActivity(intent)
                }
                .setNegativeButton("Cancel") { _, _ ->
                    requestLocationPermissions()
                }
                .setCancelable(false)
                .show()
        }
    }

    private fun startLocationUpdates() {
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            locationManager.requestLocationUpdates(
                LocationManager.GPS_PROVIDER,
                5000L,
                10f,
                this
            )
            locationManager.requestLocationUpdates(
                LocationManager.NETWORK_PROVIDER,
                5000L,
                10f,
                this
            )
        }
    }


    override fun onLocationChanged(location: Location) {
        if (!::mapboxMap.isInitialized) return
        val point = Point.fromLngLat(location.longitude, location.latitude)

        // Remove previous current location annotation if it exists
        currentLocationAnnotation?.let { pointAnnotationManager.delete(it) }

        // Create and add new annotation for current location
        val bitmap = createMarkerBitmap(Color.BLUE)
        val annotationOptions = PointAnnotationOptions()
            .withPoint(point)
            .withIconImage(bitmap)
            .withTextField("Your Location")
        currentLocationAnnotation = pointAnnotationManager.create(annotationOptions)

        // Only set camera on initial location update
        if (!isInitialCameraSet) {
            mapboxMap.setCamera(
                CameraOptions.Builder()
                    .center(point)
                    .zoom(15.0) // Increased zoom level for closer focus on user location
                    .pitch(45.0)
                    .build()
            )
            isInitialCameraSet = true
            Log.d("DashboardActivity", "Initial camera set to user location: ($point) with zoom level 15")
        }
    }

    private fun loadLocationsOnMap() {
        unsafeListenerRegistration = FireRef.unsafeLocations
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.e("DashboardActivity", "Failed to fetch unsafe locations: ${error.message}")
                    Toast.makeText(this, "Failed to load unsafe locations", Toast.LENGTH_SHORT)
                        .show()
                    updateMapAnnotations(null)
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

                updateMapAnnotations(finalFilteredLocations)
            }
    }

    private fun updateMapAnnotations(locations: List<MyUnsafeLocation>?) {
        pointAnnotationManager.deleteAll()
        currentLocationAnnotation?.let { annotation ->
            pointAnnotationManager.create(
                PointAnnotationOptions()
                    .withPoint(annotation.point)
                    .withIconImage(createMarkerBitmap(Color.BLUE))
                    .withTextField("Your Location")
            )
        }

        if (locations.isNullOrEmpty()) {
            Log.w("DashboardActivity", "No locations to display")
            return
        }

        unsafeList.clear()
        locations.forEach { loc ->
            if (loc.geoPoint == null) {
                Log.w("DashboardActivity", "Invalid location: ${loc.id}, geoPoint is null")
                return@forEach
            }

            if (userConcerns.isEmpty() || loc.category in userConcerns) {
                unsafeList.add(loc)
                val point = Point.fromLngLat(loc.geoPoint.longitude, loc.geoPoint.latitude)
                val bitmap = createMarkerBitmap(getCategoryColor(loc.category))
                val annotationOptions = PointAnnotationOptions()
                    .withPoint(point)
                    .withIconImage(bitmap)
                    .withData(com.google.gson.Gson().toJsonTree(loc).asJsonObject)
                pointAnnotationManager.create(annotationOptions)
                Log.d("DashboardActivity", "Added annotation: ${loc.title} at (${loc.geoPoint.latitude}, ${loc.geoPoint.longitude})")
            }
        }

        Log.d("DashboardActivity", "Total annotations on map: ${unsafeList.size}")
    }

    private fun getCategoryColor(category: String): Int {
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
        return color
    }

    private fun createMarkerBitmap(color: Int): Bitmap {
        val drawable = ContextCompat.getDrawable(this, R.drawable.ic_star_filled_xml)
        val bitmap = Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable?.setBounds(0, 0, canvas.width, canvas.height)
        drawable?.setColorFilter(color, PorterDuff.Mode.SRC_IN)
        drawable?.draw(canvas)
        return bitmap
    }

    override fun onMapClick(point: Point): Boolean {
        val screenPoint = mapboxMap.pixelForCoordinate(point)
        val annotations = pointAnnotationManager.annotations
        annotations.forEach { annotation ->
            val data = annotation.getData()
            if (data != null) {
                val location = com.google.gson.Gson().fromJson(data, MyUnsafeLocation::class.java)
                val annotationPoint = mapboxMap.pixelForCoordinate(annotation.point)
                if (abs(screenPoint.x - annotationPoint.x) < 50 &&
                    abs(screenPoint.y - annotationPoint.y) < 50
                ) {
                    val currentLat = currentLocationAnnotation?.point?.latitude() ?: 0.0
                    val currentLng = currentLocationAnnotation?.point?.longitude() ?: 0.0
                    LocationInformationPicsBottomSheet
                        .newInstance(location, currentLat, currentLng)
                        .show(supportFragmentManager, "LocationInfoPicsSheet")
                    Log.d(
                        "DashboardActivity",
                        "Annotation clicked: Showing LocationInformationPicsBottomSheet for ${location.title}"
                    )
                    return true
                }
            }
        }
        return false
    }

    override fun onBackPressed() {
        val bottomSheet = supportFragmentManager.findFragmentByTag("BsMainDashboardBottomSheet")
        if (bottomSheet != null) {
            (bottomSheet as? BsMainDashboardBottomSheet)?.dismiss()
        } else {
            super.onBackPressed()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        unsafeListenerRegistration?.remove()
        unregisterReceiver(locationUpdateReceiver)
        unregisterReceiver(notificationUpdateReceiver)
        locationManager.removeUpdates(this)
        locationDialog?.dismiss()
        locationDialog = null
        bottomSheetFragment?.dismiss()
        Log.d("DashboardActivity", "onDestroy: Cleaned up resources")
        mapView.onDestroy()
    }

    private fun generateAndSaveFcmToken() {
        val userProfile = sharedPrefs.getUserProfile()
        val uid = userProfile?.uid ?: FirebaseAuth.getInstance().currentUser?.uid
        if (uid.isNullOrEmpty()) {
            Log.w("DashboardActivity", "User UID is null or empty, cannot generate FCM token")
            Toast.makeText(this, "User not authenticated", Toast.LENGTH_SHORT).show()
            return
        }

        FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
            if (!task.isSuccessful) {
                Log.w("DashboardActivity", "Fetching FCM registration token failed", task.exception)
                return@addOnCompleteListener
            }

            // Get new FCM registration token
            val token = task.result
            Log.d("DashboardActivity", "FCM Token generated: $token")

            // Save token to Firestore
            saveFcmTokenToFirestore(uid, token)
        }
    }

    private fun saveFcmTokenToFirestore(uid: String, token: String) {
        val db = FirebaseFirestore.getInstance()
        val userRef = db.collection("Users").document(uid)
        val updateData = mapOf("fcmToken" to token)

        userRef.set(updateData, SetOptions.merge())
            .addOnSuccessListener {
                Log.d("DashboardActivity", "FCM token saved to Firestore for user: $uid")
                // Update SharedPreferences with the new token
                val userProfile = sharedPrefs.getUserProfile() ?: User(uid = uid)
                val updatedProfile = userProfile.copy(fcmToken = token)
                sharedPrefs.saveUserProfile(updatedProfile)
            }
            .addOnFailureListener { e ->
                Log.e("DashboardActivity", "Error saving FCM token to Firestore: $e")
            }
    }

    private fun hideNavigationBar() {
        window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                        View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                )
    }

    private fun showEmergencyAlert() {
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
            Log.d("EmergencyOptionDialog", "Emergency notifications sent via NotificationAlert")
        }.show()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupSwipeToOpenDrawer() {
        gestureDetector = GestureDetectorCompat(
            this,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onFling(
                    e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float
                ): Boolean {
                    if (e1 == null || e2 == null) return false
                    if (e2.x - e1.x > 50 && abs(velocityX) > abs(velocityY)) {
                        if (!binding.drawerLayout.isDrawerOpen(GravityCompat.START)) {
                            binding.drawerLayout.openDrawer(GravityCompat.START)
                            Log.d("DashboardActivity", "Drawer opened via swipe")
                            return true
                        }
                    }
                    if (e1.x - e2.x > 50 && abs(velocityX) > abs(velocityY)) {
                        if (binding.drawerLayout.isDrawerOpen(GravityCompat.START)) {
                            binding.drawerLayout.closeDrawer(GravityCompat.START)
                            Log.d("DashboardActivity", "Drawer closed via swipe")
                            return true
                        }
                    }
                    return false
                }

                override fun onSingleTapUp(e: MotionEvent): Boolean {
                    if (binding.drawerLayout.isDrawerOpen(GravityCompat.START)) {
                        val drawerView =
                            binding.drawerLayout.findViewById<View>(R.id.nav_drawer_fragment)
                        val drawerWidth = drawerView?.width ?: 0
                        if (e.x > drawerWidth) {
                            binding.drawerLayout.closeDrawer(GravityCompat.START)
                            Log.d("DashboardActivity", "Drawer closed via tap")
                            return true
                        }
                    }
                    return false
                }
            })

        bottomSheetOpenerGestureDetector = GestureDetectorCompat(
            this,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onFling(
                    e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float
                ): Boolean {
                    if (e1 == null || e2 == null) return false
                    if (e2.y < e1.y && abs(e1.y - e2.y) > 30 && velocityY < -100) {
                        openBottomSheet()
                        return true
                    }
                    return false
                }

                override fun onSingleTapUp(e: MotionEvent): Boolean {
                    openBottomSheet()
                    return true
                }

                private fun openBottomSheet() {
                    val existingBottomSheet =
                        supportFragmentManager.findFragmentByTag("BsMainDashboardBottomSheet")
                    if (existingBottomSheet == null) {
                        Log.d("DashboardActivity", "Opening bottom sheet via gesture")
                        val bottomSheet = BsMainDashboardBottomSheet()
                        bottomSheet.show(supportFragmentManager, "BsMainDashboardBottomSheet")
                        supportFragmentManager.executePendingTransactions()
                    } else {
                        Log.d("DashboardActivity", "Bottom sheet already open")
                    }
                }
            })

        binding.bottomSheetOpener.setOnTouchListener { _, event ->
            Log.d("DashboardActivity", "Touch event on bottomSheetOpener: ${event.action}")
            bottomSheetOpenerGestureDetector.onTouchEvent(event)
            true
        }

        binding.root.setOnTouchListener { _, event ->
            val bottomSheet = supportFragmentManager.findFragmentByTag("BsMainDashboardBottomSheet")
            if (bottomSheet == null) {
                gestureDetector.onTouchEvent(event)
            }
            false
        }
    }

    override fun onResume() {
        super.onResume()
        checkAndPromptLocationServices()
        startLocationUpdates()
        binding.bottomSheetOpener.visibility =
            if (supportFragmentManager.findFragmentByTag("BsMainDashboardBottomSheet") == null) View.VISIBLE else View.GONE
        Log.d(
            "DashboardActivity",
            "onResume: bottomSheetOpener visibility: ${binding.bottomSheetOpener.visibility}"
        )
        setupNotificationIndicator()
    }

    override fun onPause() {
        super.onPause()
        locationManager.removeUpdates(this)
        locationDialog?.dismiss()
        locationDialog = null
        Log.d("DashboardActivity", "onPause: Dialog dismissed to prevent leaks")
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

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        emergencyDialog?.onRequestPermissionsResult(requestCode, permissions, grantResults)
    }

    companion object {
        const val RECEIVER_NOT_EXPORTED = 4
    }
}