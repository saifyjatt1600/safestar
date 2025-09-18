package com.example.safestarr.bottomSheets

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.example.safestarr.dataModel.Notification
import com.example.safestarr.dataModel.SearchedAndSavedLocation
import com.example.safestarr.databinding.SaveLocationDetailBinding
import com.example.safestarr.dialogs.EmergencyAlert
import com.example.safestarr.ui.AllReviewsActivity
import com.example.safestarr.ui.GiveRatingActivity
import com.example.safestarr.ui.OnTheWayActivity
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.GeoPoint
import com.google.firebase.firestore.ListenerRegistration
import java.text.DecimalFormat

class SaveLocationDetailBottomSheet : BottomSheetDialogFragment() {
    private var _binding: SaveLocationDetailBinding? = null
    private val binding get() = _binding
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var auth: FirebaseAuth
    private lateinit var firestore: FirebaseFirestore
    private var locationCallback: LocationCallback? = null
    private var ratingsListener: ListenerRegistration? = null
    private var isLocationFetched = false
    private var isLocationSaved = false
    private var savedLocationId: String? = null
    private var isSaveOperationInProgress = false

    private var locationName: String? = null
    private var locationAddress: String? = null
    private var latitude: Double = 0.0
    private var longitude: Double = 0.0
    private var locationType: String? = null
    private var currentLocation: Location? = null
    private var currentLatitude: Double = 0.0
    private var currentLongitude: Double = 0.0
    private var locationId: String? = null

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        ) {
            startLocationUpdates()
        } else {
            _binding?.let { binding ->
                binding.distance.text = "N/A"
            }
            showToast("Location permission denied")
        }
    }

    companion object {
        internal const val TAG = "SaveLocationDetailBottomSheet"
        private const val ARG_LOCATION_NAME = "location_name"
        private const val ARG_LOCATION_ADDRESS = "location_address"
        private const val ARG_LATITUDE = "latitude"
        private const val ARG_LONGITUDE = "longitude"
        private const val ARG_LOCATION_TYPE = "location_type"
        private const val ARG_CURRENT_LATITUDE = "current_latitude"
        private const val ARG_CURRENT_LONGITUDE = "current_longitude"
        private const val ARG_LOCATION_ID = "location_id"
        private const val MINIMUM_UPDATE_INTERVAL_MS = 100L
        private const val COORDINATE_PRECISION = 0.0001
        private const val OPERATION_TIMEOUT_MS = 5000L

        fun newInstance(
            locationName: String,
            locationAddress: String,
            latitude: Double,
            longitude: Double,
            locationType: String,
            currentLatitude: Double,
            currentLongitude: Double,
            locationId: String?
        ): SaveLocationDetailBottomSheet {
            return SaveLocationDetailBottomSheet().apply {
                arguments = Bundle().apply {
                    putString(ARG_LOCATION_NAME, locationName)
                    putString(ARG_LOCATION_ADDRESS, locationAddress)
                    putDouble(ARG_LATITUDE, latitude)
                    putDouble(ARG_LONGITUDE, longitude)
                    putString(ARG_LOCATION_TYPE, locationType)
                    putDouble(ARG_CURRENT_LATITUDE, currentLatitude)
                    putDouble(ARG_CURRENT_LONGITUDE, currentLongitude)
                    putString(ARG_LOCATION_ID, locationId)
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(requireContext())
        auth = FirebaseAuth.getInstance()
        firestore = FirebaseFirestore.getInstance()
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): BottomSheetDialog {
        val dialog = super.onCreateDialog(savedInstanceState) as BottomSheetDialog
        dialog.setOnShowListener {
            val bottomSheet = dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            bottomSheet?.setBackgroundResource(android.R.color.transparent)
        }
        return dialog
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = SaveLocationDetailBinding.inflate(inflater, container, false)
        return binding!!.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val behavior = BottomSheetBehavior.from(view.parent as View)
        behavior.isDraggable = false
        behavior.state = BottomSheetBehavior.STATE_EXPANDED

        // Initially hide rating and counting - will be shown when data is fetched
        _binding?.let { binding ->
            binding.rating.visibility = View.GONE
            binding.counting.visibility = View.GONE
        }

        arguments?.let { args ->
            locationName = args.getString(ARG_LOCATION_NAME, "Unknown Location")
            locationAddress = args.getString(ARG_LOCATION_ADDRESS, "No Address")
            latitude = args.getDouble(ARG_LATITUDE, 0.0)
            longitude = args.getDouble(ARG_LONGITUDE, 0.0)
            locationType = args.getString(ARG_LOCATION_TYPE, "SAVED")
            currentLatitude = args.getDouble(ARG_CURRENT_LATITUDE, 0.0)
            currentLongitude = args.getDouble(ARG_CURRENT_LONGITUDE, 0.0)
            locationId = args.getString(ARG_LOCATION_ID)
            Log.d(TAG, "Received args: name=$locationName, address=$locationAddress, lat=$latitude, lng=$longitude, type=$locationType, currentLat=$currentLatitude, currentLng=$currentLongitude, locationId=$locationId")
        }

        // Set up basic UI
        _binding?.let { binding ->
            binding.locationName.text = locationName
            binding.locationDetail.text = locationAddress
            binding.viewRootButton.text = "View Routes"
        }

        // Initialize location data
        if (locationId == null) {
            fetchOrCreateLocationId(
                locationName ?: "Unknown Location",
                locationAddress ?: "No Address",
                latitude,
                longitude,
                locationType ?: "saved"
            ) { newLocationId ->
                locationId = newLocationId
                fetchFirestoreRatings()
            }
        } else {
            fetchFirestoreRatings()
        }

        // Check if location is saved and set up UI
        checkIfLocationSaved()
        updateDistance()
        requestLocationPermissions()

        // Set up click listeners
        setupClickListeners()
    }

    private fun setupClickListeners() {
        // Save button click listener
        _binding?.ivSave?.setOnClickListener {
            if (!isSaveOperationInProgress) {
                saveLocation()
            } else {
                showToast("Please wait, processing your request...")
            }
        }

        // Unsave button click listener
        _binding?.ivSaved?.setOnClickListener {
            if (!isSaveOperationInProgress) {
                unsaveLocation()
            } else {
                showToast("Please wait, processing your request...")
            }
        }

        // Give rating button
        _binding?.giveRating?.setOnClickListener {
            val intent = Intent(requireContext(), GiveRatingActivity::class.java).apply {
                putExtra("latitude", latitude)
                putExtra("longitude", longitude)
                putExtra("placeId", locationId)
                putExtra("title", locationName)
                putExtra("address", locationAddress)
                putExtra("locationType", locationType)
            }
            startActivity(intent)
        }

        // Emergency contacts button
        _binding?.notifiContacts?.setOnClickListener {
            showEmergencyAlert()
        }

        // View routes button
        _binding?.viewRootButton?.setOnClickListener {
            if (latitude == 0.0 || longitude == 0.0) {
                showToast("Invalid destination location")
                return@setOnClickListener
            }
            val intent = Intent(requireContext(), OnTheWayActivity::class.java).apply {
                putExtra("destination_title", locationName ?: "Unknown Destination")
                putExtra("destination_address", locationAddress ?: "No Address")
                putExtra("destination_latitude", latitude)
                putExtra("destination_longitude", longitude)
                putExtra("current_latitude", currentLatitude)
                putExtra("current_longitude", currentLongitude)
                putExtra("travel_mode", "drive") // Default to drive mode
                putExtra("show_time_calculation_sheet", true)
            }
            startActivity(intent)
            Log.d(TAG, "Navigating to OnTheWayActivity with drive mode")
        }

        // Rating click listener
        _binding?.rating?.setOnClickListener {
            val intent = Intent(requireContext(), AllReviewsActivity::class.java).apply {
                putExtra("latitude", latitude)
                putExtra("longitude", longitude)
                putExtra("locationId", locationId)
                putExtra("title", locationName)
            }
            startActivity(intent)
        }

        // Counting click listener
        _binding?.counting?.setOnClickListener {
            val intent = Intent(requireContext(), AllReviewsActivity::class.java).apply {
                putExtra("latitude", latitude)
                putExtra("longitude", longitude)
                putExtra("locationId", locationId)
                putExtra("title", locationName)
            }
            startActivity(intent)
        }
    }

    private fun saveLocation() {
        if (!isAdded || _binding == null) {
            Log.w(TAG, "Cannot save location: Fragment not attached or binding is null")
            showToast("Cannot perform action: Fragment not attached")
            return
        }

        isSaveOperationInProgress = true
        updateSaveButtonUI()

        val timeoutHandler = Handler(Looper.getMainLooper())
        timeoutHandler.postDelayed({
            if (isSaveOperationInProgress && isAdded && _binding != null) {
                Log.w(TAG, "Save operation timed out")
                isSaveOperationInProgress = false
                checkIfLocationSaved()
            }
        }, OPERATION_TIMEOUT_MS)

        val userId = auth.currentUser?.uid ?: run {
            isSaveOperationInProgress = false
            timeoutHandler.removeCallbacksAndMessages(null)
            showToast("User not authenticated")
            Log.w(TAG, "No authenticated user for save")
            return
        }

        // Check for duplicates first
        firestore.collection("SearchedAndSavedLocations")
            .whereEqualTo("userId", userId)
            .get()
            .addOnSuccessListener { querySnapshot ->
                if (!isAdded || _binding == null) {
                    isSaveOperationInProgress = false
                    timeoutHandler.removeCallbacksAndMessages(null)
                    return@addOnSuccessListener
                }

                var duplicateFound = false
                for (document in querySnapshot.documents) {
                    val coordinates = document.get("coordinates") as? GeoPoint
                    if (coordinates != null &&
                        Math.abs(coordinates.latitude - latitude) < COORDINATE_PRECISION &&
                        Math.abs(coordinates.longitude - longitude) < COORDINATE_PRECISION
                    ) {
                        duplicateFound = true
                        savedLocationId = document.id
                        isLocationSaved = true
                        Log.d(TAG, "Duplicate location found: $savedLocationId")
                        showToast("Location already saved")
                        break
                    }
                }

                if (!duplicateFound) {
                    // Save new location
                    val location = SearchedAndSavedLocation(
                        Id = firestore.collection("SearchedAndSavedLocations").document().id,
                        coordinates = GeoPoint(latitude, longitude),
                        formattedAddress = locationAddress ?: "No Address",
                        name = locationName ?: "Unknown Location",
                        type = "saved",
                        userId = userId,
                        timestamp = System.currentTimeMillis()
                    )

                    firestore.collection("SearchedAndSavedLocations")
                        .document(location.Id)
                        .set(location)
                        .addOnSuccessListener {
                            Log.d(TAG, "Save operation successful, ID: ${location.Id}")
                            savedLocationId = location.Id
                            isLocationSaved = true
                            if (isAdded && _binding != null) {
                                showToast("Location Saved Successfully")
                            }
                        }
                        .addOnFailureListener { e ->
                            Log.e(TAG, "Failed to save location: ${e.message}", e)
                            isLocationSaved = false
                            if (isAdded && _binding != null) {
                                showToast("Failed to save location")
                            }
                        }
                        .addOnCompleteListener {
                            isSaveOperationInProgress = false
                            timeoutHandler.removeCallbacksAndMessages(null)
                            if (isAdded && _binding != null) {
                                updateSaveButtonUI()
                            }
                        }
                } else {
                    isSaveOperationInProgress = false
                    timeoutHandler.removeCallbacksAndMessages(null)
                    if (isAdded && _binding != null) {
                        updateSaveButtonUI()
                    }
                }
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Failed to check for duplicates: ${e.message}", e)
                isLocationSaved = false
                isSaveOperationInProgress = false
                timeoutHandler.removeCallbacksAndMessages(null)
                if (isAdded && _binding != null) {
                    showToast("Failed to save location")
                    updateSaveButtonUI()
                }
            }
    }

    private fun unsaveLocation() {
        if (!isAdded || _binding == null || savedLocationId == null) {
            Log.w(TAG, "Cannot unsave location: Fragment not attached or no saved location ID")
            showToast("Cannot unsave location")
            return
        }

        isSaveOperationInProgress = true
        updateSaveButtonUI()

        val timeoutHandler = Handler(Looper.getMainLooper())
        timeoutHandler.postDelayed({
            if (isSaveOperationInProgress && isAdded && _binding != null) {
                Log.w(TAG, "Unsave operation timed out")
                isSaveOperationInProgress = false
                checkIfLocationSaved()
            }
        }, OPERATION_TIMEOUT_MS)

        firestore.collection("SearchedAndSavedLocations")
            .document(savedLocationId!!)
            .delete()
            .addOnSuccessListener {
                Log.d(TAG, "Unsave operation successful")
                isLocationSaved = false
                savedLocationId = null
                if (isAdded && _binding != null) {
                    showToast("Location Removed Successfully")
                }
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Failed to unsave location: ${e.message}", e)
                if (isAdded && _binding != null) {
                    showToast("Failed to remove location")
                }
            }
            .addOnCompleteListener {
                isSaveOperationInProgress = false
                timeoutHandler.removeCallbacksAndMessages(null)
                if (isAdded && _binding != null) {
                    updateSaveButtonUI()
                }
            }
    }

    private fun fetchOrCreateLocationId(
        locationName: String,
        locationAddress: String,
        latitude: Double,
        longitude: Double,
        locationType: String,
        callback: (String?) -> Unit
    ) {
        val userId = auth.currentUser?.uid ?: run {
            Log.w(TAG, "No authenticated user")
            callback(null)
            return
        }

        firestore.collection("SearchedAndSavedLocations")
            .whereEqualTo("coordinates", GeoPoint(latitude, longitude))
            .whereEqualTo("userId", userId)
            .whereEqualTo("type", locationType.lowercase())
            .get()
            .addOnSuccessListener { querySnapshot ->
                if (!querySnapshot.isEmpty) {
                    val locationId = querySnapshot.documents.first().id
                    Log.d(TAG, "Found existing locationId: $locationId")
                    callback(locationId)
                } else {
                    val newLocation = SearchedAndSavedLocation(
                        Id = firestore.collection("SearchedAndSavedLocations").document().id,
                        coordinates = GeoPoint(latitude, longitude),
                        formattedAddress = locationAddress,
                        name = locationName,
                        type = locationType.lowercase(),
                        userId = userId,
                        timestamp = System.currentTimeMillis()
                    )

                    firestore.collection("SearchedAndSavedLocations")
                        .document(newLocation.Id)
                        .set(newLocation)
                        .addOnSuccessListener {
                            Log.d(TAG, "Created new location with ID: ${newLocation.Id}")
                            callback(newLocation.Id)
                        }
                        .addOnFailureListener { e ->
                            Log.e(TAG, "Failed to create location: ${e.message}", e)
                            callback(null)
                        }
                }
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Failed to query SearchedAndSavedLocations: ${e.message}", e)
                callback(null)
            }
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

        EmergencyAlert(requireContext(), notification) {
            Log.d("EmergencyOptionDialog", "Emergency notifications sent via NotificationAlert")
        }.show()
    }

    private fun fetchFirestoreRatings() {
        if (locationId.isNullOrEmpty()) {
            Log.w(TAG, "Invalid locationId, cannot fetch ratings: locationId=$locationId")
            _binding?.let { binding ->
                binding.rating.text = "0.0"
                binding.counting.text = "(0)"
                binding.rating.visibility = View.VISIBLE
                binding.counting.visibility = View.VISIBLE
            }
            return
        }

        ratingsListener = firestore.collection("reviews")
            .whereEqualTo("locationId", locationId)
            .addSnapshotListener { snapshot, e ->
                if (e != null) {
                    if (!isAdded || _binding == null) {
                        return@addSnapshotListener
                    }
                    _binding?.let { binding ->
                        binding.rating.text = "0.0"
                        binding.counting.text = "(0)"
                        binding.rating.visibility = View.VISIBLE
                        binding.counting.visibility = View.VISIBLE
                        Log.e(TAG, "Failed to fetch reviews for locationId=$locationId: ${e.message}", e)
                        showToast("Failed to load ratings")
                    }
                    return@addSnapshotListener
                }

                if (!isAdded || _binding == null) {
                    return@addSnapshotListener
                }

                _binding?.let { binding ->
                    val reviews = snapshot?.documents?.mapNotNull { doc ->
                        doc.toObject(com.example.safestarr.dataModel.Review::class.java)
                    } ?: emptyList()

                    val reviewCount = reviews.size
                    val averageRating = if (reviews.isNotEmpty()) {
                        reviews.map { it.averageRating }.average().toFloat()
                    } else {
                        0f
                    }

                    binding.rating.text = String.format("%.1f", averageRating)
                    binding.counting.text = "($reviewCount)"
                    binding.rating.visibility = View.VISIBLE
                    binding.counting.visibility = View.VISIBLE
                    Log.d(TAG, "Fetched $reviewCount reviews with average rating: $averageRating for locationId: $locationId")
                }
            }
    }

    private fun showToast(message: String) {
        if (isAdded && context != null) {
            try {
                Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to show toast: ${e.message}")
            }
        } else {
            Log.w(TAG, "Cannot show toast: Fragment not attached - Message: $message")
        }
    }

    private fun checkIfLocationSaved() {
        val userId = auth.currentUser?.uid ?: run {
            _binding?.let { binding ->
                binding.ivSaved.visibility = View.GONE
                binding.ivSave.visibility = View.VISIBLE
            }
            Log.w(TAG, "No authenticated user")
            return
        }

        Log.d(TAG, "Checking if location is saved for user: $userId")

        firestore.collection("SearchedAndSavedLocations")
            .whereEqualTo("userId", userId)
            .get()
            .addOnSuccessListener { querySnapshot ->
                if (!isAdded || _binding == null) {
                    return@addOnSuccessListener
                }

                var found = false
                for (document in querySnapshot.documents) {
                    val coordinates = document.get("coordinates") as? GeoPoint
                    if (coordinates != null &&
                        Math.abs(coordinates.latitude - latitude) < COORDINATE_PRECISION &&
                        Math.abs(coordinates.longitude - longitude) < COORDINATE_PRECISION
                    ) {
                        isLocationSaved = true
                        savedLocationId = document.id
                        found = true
                        Log.d(TAG, "Found saved location with ID: ${document.id}")
                        break
                    }
                }

                if (!found) {
                    isLocationSaved = false
                    savedLocationId = null
                    Log.d(TAG, "Location is not saved yet")
                }

                updateSaveButtonUI()
            }
            .addOnFailureListener { e ->
                if (!isAdded || _binding == null) {
                    return@addOnFailureListener
                }
                isLocationSaved = false
                savedLocationId = null
                Log.e(TAG, "Failed to check saved location: ${e.message}", e)
                showToast("Failed to load save status")
                updateSaveButtonUI()
            }
    }

    private fun updateSaveButtonUI() {
        Log.d(TAG, "updateSaveButtonUI called with isLocationSaved: $isLocationSaved")
        if (!isAdded || _binding == null) {
            Log.w(TAG, "Cannot update UI: Fragment not attached or binding is null")
            return
        }

        _binding?.let { binding ->
            if (isLocationSaved) {
                binding.ivSaved.visibility = View.VISIBLE
                binding.ivSave.visibility = View.GONE
            } else {
                binding.ivSaved.visibility = View.GONE
                binding.ivSave.visibility = View.VISIBLE
            }

            // Disable buttons during operation
            binding.ivSaved.isEnabled = !isSaveOperationInProgress
            binding.ivSave.isEnabled = !isSaveOperationInProgress
        }
    }

    private fun requestLocationPermissions() {
        if (ContextCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            startLocationUpdates()
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    private fun startLocationUpdates() {
        if (isLocationFetched) return

        val locationRequest = LocationRequest.create().apply {
            interval = MINIMUM_UPDATE_INTERVAL_MS
            fastestInterval = MINIMUM_UPDATE_INTERVAL_MS / 2
            priority = LocationRequest.PRIORITY_HIGH_ACCURACY
            smallestDisplacement = 0.5f
        }

        locationCallback = object : LocationCallback() {
            override fun onLocationResult(locationResult: LocationResult) {
                locationResult.lastLocation?.let { location ->
                    isLocationFetched = true
                    currentLocation = location
                    currentLatitude = location.latitude
                    currentLongitude = location.longitude
                    updateDistance()
                }
            }
        }

        try {
            fusedLocationClient.requestLocationUpdates(
                locationRequest,
                locationCallback!!,
                Looper.getMainLooper()
            )
        } catch (e: SecurityException) {
            Log.e(TAG, "Security exception: ${e.message}")
            _binding?.let { binding ->
                binding.distance.text = "N/A"
            }
            showToast("Location permission required")
        }
    }

    private fun updateDistance() {
        if (!isAdded || _binding == null) {
            return
        }

        _binding?.let { binding ->
            if (currentLocation != null && latitude != 0.0 && longitude != 0.0) {
                val targetLocation = Location("").apply {
                    latitude = this@SaveLocationDetailBottomSheet.latitude
                    longitude = this@SaveLocationDetailBottomSheet.longitude
                }
                val distanceMeters = currentLocation!!.distanceTo(targetLocation)
                val distanceKm = distanceMeters / 1000f
                val decimalFormat = DecimalFormat("#.#")
                binding.distance.text = "${decimalFormat.format(distanceKm)} km"
            } else {
                binding.distance.text = "N/A"
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        locationCallback?.let { fusedLocationClient.removeLocationUpdates(it) }
        ratingsListener?.remove()
        isSaveOperationInProgress = false
        _binding = null
    }

    override fun onPause() {
        super.onPause()
        locationCallback?.let { fusedLocationClient.removeLocationUpdates(it) }
    }

    override fun onResume() {
        super.onResume()
        isSaveOperationInProgress = false
        if (isLocationFetched) {
            startLocationUpdates()
        }
    }

    override fun onCancel(dialog: android.content.DialogInterface) {
        super.onCancel(dialog)
        Log.d(TAG, "SaveLocationDetailBottomSheet cancelled")
        if (!isAdded) return

        dismiss()
    }
}