package com.example.safestarr.bottomSheets

import android.content.Intent
import android.location.Location
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.GridLayoutManager
import com.example.safestarr.adapeters.AddedLocationsImagesAdapter
import com.example.safestarr.dataModel.MyUnsafeLocation
import com.example.safestarr.dataModel.Notification
import com.example.safestarr.dataModel.SearchedAndSavedLocation
import com.example.safestarr.databinding.BsLocationInfoPicsBinding
import com.example.safestarr.dialogs.EmergencyAlert
import com.example.safestarr.ui.AllReviewsActivity
import com.example.safestarr.ui.GiveRatingActivity
import com.example.safestarr.ui.OnTheWayActivity
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.GeoPoint
import java.math.BigInteger
import java.security.MessageDigest

class LocationInformationPicsBottomSheet : BottomSheetDialogFragment() {

    private var _binding: BsLocationInfoPicsBinding? = null
    private val binding get() = _binding!!
    private lateinit var location: MyUnsafeLocation
    private lateinit var imageAdapter: AddedLocationsImagesAdapter
    private var currentLatitude: Double = 0.0
    private var currentLongitude: Double = 0.0
    private lateinit var auth: FirebaseAuth
    private lateinit var firestore: FirebaseFirestore
    private var isLocationSaved = false
    private var savedLocationId: String? = null
    private var isSaveOperationInProgress = false

    companion object {
        private const val ARG_LOCATION = "arg_location"
        private const val ARG_CURRENT_LATITUDE = "current_latitude"
        private const val ARG_CURRENT_LONGITUDE = "current_longitude"
        private const val TAG = "LocationInfoPicsSheet"
        private const val COORDINATE_PRECISION = 0.0001 // ~11 meters tolerance
        private const val OPERATION_TIMEOUT_MS = 5000L // 5 seconds timeout

        fun newInstance(
            location: MyUnsafeLocation,
            currentLatitude: Double = 0.0,
            currentLongitude: Double = 0.0
        ) = LocationInformationPicsBottomSheet().apply {
            arguments = Bundle().apply {
                putParcelable(ARG_LOCATION, location)
                putDouble(ARG_CURRENT_LATITUDE, currentLatitude)
                putDouble(ARG_CURRENT_LONGITUDE, currentLongitude)
            }
        }
    }

    private fun getLocationLatitude(): Double {
        return location.geoPoint?.latitude ?: 0.0
    }

    private fun getLocationLongitude(): Double {
        return location.geoPoint?.longitude ?: 0.0
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        location = requireArguments().getParcelable(ARG_LOCATION)!!
        currentLatitude = requireArguments().getDouble(ARG_CURRENT_LATITUDE, 0.0)
        currentLongitude = requireArguments().getDouble(ARG_CURRENT_LONGITUDE, 0.0)
        Log.d(TAG, "Received: title=${location.title}, lat=${getLocationLatitude()}, lng=${getLocationLongitude()}, currLat=$currentLatitude, currLng=$currentLongitude, id=${location.id}, placeId=${location.placeId}")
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
        _binding = BsLocationInfoPicsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.rating.visibility = View.GONE
        binding.counting.visibility = View.GONE

        setupRecyclerView()
        setupUI()
        setupListeners()
        checkIfLocationSaved()
        fetchFirestoreRatings()
    }

    private fun fetchFirestoreRatings() {
        // Collect possible location IDs
        val locationIds = mutableListOf<String>()
        if (!location.id.isNullOrEmpty()) {
            locationIds.add(location.id)
        }
        if (!location.placeId.isNullOrEmpty()) {
            locationIds.add(location.placeId!!)
        }
        // Add generated location IDs with different precision levels
        val lat = getLocationLatitude()
        val lon = getLocationLongitude()
        if (lat != 0.0 && lon != 0.0) {
            listOf(
                "$lat,$lon", // Exact coordinates
                String.format("%.7f,%.7f", lat, lon), // 7 decimal places
                String.format("%.6f,%.6f", lat, lon), // 6 decimal places
                "$lat,$lon".replace("39999999", "4") // Handle rounded longitude
            ).forEach { input ->
                val generatedId = generateLocationId(input)
                if (generatedId !in locationIds) {
                    locationIds.add(generatedId)
                }
            }
        }

        if (locationIds.isEmpty()) {
            Log.w(TAG, "No valid location IDs, cannot fetch ratings: id=${location.id}, placeId=${location.placeId}")
            updateRatingUI(0f, 0)
            showToast("Invalid location data")
            return
        }

        Log.d(TAG, "Querying reviews for locationIds: $locationIds")

        showLoadingState()

        // Query reviews for all possible locationIds
        var reviewsFound = false
        var totalReviews = emptyList<com.example.safestarr.dataModel.Review>()
        var completedQueries = 0

        locationIds.forEach { locId ->
            firestore.collection("reviews")
                .whereEqualTo("locationId", locId)
                .get()
                .addOnSuccessListener { documents ->
                    if (!isAdded || _binding == null) {
                        Log.w(TAG, "Fragment not attached or binding null, skipping review query")
                        completedQueries++
                        updateUIIfComplete(reviewsFound, totalReviews, completedQueries, locationIds.size)
                        return@addOnSuccessListener
                    }
                    val reviews = documents.mapNotNull {
                        try {
                            it.toObject(com.example.safestarr.dataModel.Review::class.java)
                        } catch (e: Exception) {
                            Log.w(TAG, "Failed to parse review document: ${it.id}", e)
                            null
                        }
                    }
                    if (reviews.isNotEmpty()) {
                        totalReviews = reviews
                        reviewsFound = true
                    }
                    completedQueries++
                    updateUIIfComplete(reviewsFound, totalReviews, completedQueries, locationIds.size)
                    Log.d(TAG, "Fetched ${reviews.size} reviews for locationId: $locId")
                }
                .addOnFailureListener { e ->
                    if (!isAdded || _binding == null) {
                        Log.w(TAG, "Fragment not attached or binding null, skipping review error")
                    }
                    completedQueries++
                    Log.e(TAG, "Failed to fetch reviews for locationId: $locId, error: ${e.message}", e)
                    updateUIIfComplete(reviewsFound, totalReviews, completedQueries, locationIds.size)
                }
        }
    }

    private fun updateUIIfComplete(
        reviewsFound: Boolean,
        reviews: List<com.example.safestarr.dataModel.Review>,
        completedQueries: Int,
        totalQueries: Int
    ) {
        if (!isAdded || _binding == null) {
            Log.w(TAG, "Fragment not attached or binding null, skipping UI update")
            return
        }
        if (completedQueries == totalQueries) {
            hideLoadingState()
            val reviewCount = reviews.size
            val averageRating = if (reviews.isNotEmpty()) {
                reviews.map { it.averageRating }.average().toFloat()
            } else {
                0f
            }

            updateRatingUI(averageRating, reviewCount)
            if (reviewsFound) {
                Log.d(TAG, "Updated UI with $reviewCount reviews, average rating: $averageRating")
            } else {
                Log.w(TAG, "No reviews found after checking all locationIds")
                showToast("No reviews available")
            }
        }
    }

    private fun generateLocationId(input: String): String {
        val md = MessageDigest.getInstance("MD5")
        val digest = md.digest(input.toByteArray())
        return BigInteger(1, digest).toString(16).padStart(32, '0')
    }

    private fun updateRatingUI(rating: Float, count: Int) {
        binding.rating.text = String.format("%.1f", rating)
        binding.counting.text = "($count)"
        binding.rating.visibility = View.VISIBLE
        binding.counting.visibility = View.VISIBLE
    }

    private fun showLoadingState() {
        binding.rating.text = "..."
        binding.counting.text = "Loading"
        binding.rating.visibility = View.VISIBLE
        binding.counting.visibility = View.VISIBLE
    }

    private fun hideLoadingState() {
        // Handled by updateRatingUI
    }

    private fun showToast(message: String) {
        if (!isAdded || context == null) {
            Log.w(TAG, "Cannot show toast: Fragment not attached")
            return
        }
        android.widget.Toast.makeText(
            requireContext(),
            message,
            android.widget.Toast.LENGTH_SHORT
        ).show()
    }

    private fun setupRecyclerView() {
        imageAdapter = AddedLocationsImagesAdapter(location.imageURLs)
        binding.rvImage.apply {
            layoutManager = GridLayoutManager(requireContext(), 3)
            adapter = imageAdapter
        }
    }

    private fun setupUI() {
        val locationLat = getLocationLatitude()
        val locationLng = getLocationLongitude()

        binding.locationName.text = location.title.ifEmpty { "Unknown" }
        binding.address.text = location.address.ifEmpty { "No Address" }
        binding.category.text = location.category.ifEmpty { "Unknown" }
        binding.textView.text = location.description.ifEmpty { "No Description" }

        val distanceText = if (currentLatitude != 0.0 && currentLongitude != 0.0 &&
            locationLat != 0.0 && locationLng != 0.0
        ) {
            val distance = calculateDistance(
                currentLatitude,
                currentLongitude,
                locationLat,
                locationLng
            )
            if (distance < 1000) "${distance.toInt()} m" else String.format("%.2f km", distance / 1000)
        } else {
            location.distance.ifEmpty { "N/A" }
        }
        binding.distance.text = distanceText

        val matched = com.example.safestarr.utils.CategoryData.getCategories()
            .find { it.name.equals(location.category, true) }
        binding.category.setCompoundDrawablesWithIntrinsicBounds(
            matched?.imageResId ?: 0, 0, 0, 0
        )
    }

    private fun calculateDistance(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double
    ): Float {
        val startPoint = Location("current").apply {
            latitude = lat1
            longitude = lon1
        }
        val endPoint = Location("destination").apply {
            latitude = lat2
            longitude = lon2
        }
        return startPoint.distanceTo(endPoint)
    }

    private fun checkIfLocationSaved() {
        val locationLat = getLocationLatitude()
        val locationLng = getLocationLongitude()

        val userId = auth.currentUser?.uid ?: run {
            binding.ivSaved.visibility = View.GONE
            binding.ivSave.visibility = View.VISIBLE
            Log.w(TAG, "No authenticated user")
            showToast("Please log in to save locations")
            return
        }

        Log.d(TAG, "Checking if location is saved for user: $userId")

        firestore.collection("SearchedAndSavedLocations")
            .whereEqualTo("userId", userId)
            .get()
            .addOnSuccessListener { querySnapshot ->
                if (!isAdded || _binding == null) {
                    Log.w(TAG, "Fragment not attached or binding null, skipping save check")
                    return@addOnSuccessListener
                }
                var found = false
                for (document in querySnapshot.documents) {
                    val coordinates = document.get("coordinates") as? GeoPoint
                    if (coordinates != null &&
                        Math.abs(coordinates.latitude - locationLat) < COORDINATE_PRECISION &&
                        Math.abs(coordinates.longitude - locationLng) < COORDINATE_PRECISION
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
                    Log.w(TAG, "Fragment not attached or binding null, skipping save error")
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
        Log.d(TAG, "updateSaveButtonUI: isLocationSaved=$isLocationSaved")

        if (!isAdded || _binding == null) {
            Log.w(TAG, "Cannot update UI: Fragment not attached or binding null")
            return
        }

        if (isLocationSaved) {
            binding.ivSaved.visibility = View.VISIBLE
            binding.ivSave.visibility = View.GONE
        } else {
            binding.ivSaved.visibility = View.GONE
            binding.ivSave.visibility = View.VISIBLE
        }
    }

    private fun toggleLocationSaveState() {
        val locationLat = getLocationLatitude()
        val locationLng = getLocationLongitude()

        Log.d(TAG, "toggleLocationSaveState: isSaveOperationInProgress=$isSaveOperationInProgress")

        if (!isAdded || _binding == null) {
            Log.w(TAG, "Cannot toggle save: Fragment not attached or binding null")
            showToast("Cannot perform action")
            return
        }

        if (isSaveOperationInProgress) {
            Log.d(TAG, "Save operation in progress, ignoring click")
            showToast("Processing request...")
            return
        }

        isSaveOperationInProgress = true

        val timeoutHandler = Handler(Looper.getMainLooper())
        timeoutHandler.postDelayed({
            if (isSaveOperationInProgress && isAdded && _binding != null) {
                Log.w(TAG, "Operation timed out")
                isSaveOperationInProgress = false
                checkIfLocationSaved()
            }
        }, OPERATION_TIMEOUT_MS)

        val userId = auth.currentUser?.uid ?: run {
            isSaveOperationInProgress = false
            timeoutHandler.removeCallbacksAndMessages(null)
            showToast("User not authenticated")
            Log.w(TAG, "No authenticated user")
            return
        }

        if (isLocationSaved && savedLocationId != null) {
            Log.d(TAG, "Deleting location: $savedLocationId")
            isLocationSaved = false
            updateSaveButtonUI()

            firestore.collection("SearchedAndSavedLocations")
                .document(savedLocationId!!)
                .delete()
                .addOnSuccessListener {
                    Log.d(TAG, "Delete successful")
                    if (isAdded && _binding != null) {
                        showToast("Location Removed")
                    }
                }
                .addOnFailureListener { e ->
                    Log.e(TAG, "Failed to unsave: ${e.message}", e)
                    isLocationSaved = true
                    if (isAdded && _binding != null) {
                        updateSaveButtonUI()
                        showToast("Failed to remove location")
                    }
                }
                .addOnCompleteListener {
                    isSaveOperationInProgress = false
                    timeoutHandler.removeCallbacksAndMessages(null)
                    Log.d(TAG, "Reset isSaveOperationInProgress after delete")
                    if (isAdded && _binding != null) {
                        checkIfLocationSaved()
                    }
                }
        } else {
            Log.d(TAG, "Checking for duplicates before saving")
            isLocationSaved = true
            updateSaveButtonUI()

            firestore.collection("SearchedAndSavedLocations")
                .whereEqualTo("userId", userId)
                .get()
                .addOnSuccessListener { querySnapshot ->
                    if (!isAdded || _binding == null) {
                        Log.w(TAG, "Fragment not attached, skipping duplicate check")
                        isSaveOperationInProgress = false
                        timeoutHandler.removeCallbacksAndMessages(null)
                        return@addOnSuccessListener
                    }
                    var duplicateFound = false
                    for (document in querySnapshot.documents) {
                        val coordinates = document.get("coordinates") as? GeoPoint
                        if (coordinates != null &&
                            Math.abs(coordinates.latitude - locationLat) < COORDINATE_PRECISION &&
                            Math.abs(coordinates.longitude - locationLng) < COORDINATE_PRECISION
                        ) {
                            duplicateFound = true
                            savedLocationId = document.id
                            Log.d(TAG, "Duplicate found: $savedLocationId")
                            showToast("Location already saved")
                            break
                        }
                    }

                    if (!duplicateFound) {
                        Log.d(TAG, "Saving new location")
                        val savedLocation = SearchedAndSavedLocation(
                            Id = firestore.collection("SearchedAndSavedLocations").document().id,
                            coordinates = GeoPoint(locationLat, locationLng),
                            formattedAddress = location.address.ifEmpty { "No Address" },
                            name = location.title.ifEmpty { "Unknown Location" },
                            type = "unsafe",
                            userId = userId,
                            timestamp = System.currentTimeMillis()
                        )

                        firestore.collection("SearchedAndSavedLocations")
                            .document(savedLocation.Id)
                            .set(savedLocation)
                            .addOnSuccessListener {
                                Log.d(TAG, "Save successful: ${savedLocation.Id}")
                                savedLocationId = savedLocation.Id
                                if (isAdded && _binding != null) {
                                    showToast("Location Saved")
                                }
                            }
                            .addOnFailureListener { e ->
                                Log.e(TAG, "Failed to save: ${e.message}", e)
                                isLocationSaved = false
                                if (isAdded && _binding != null) {
                                    updateSaveButtonUI()
                                    showToast("Failed to save location")
                                }
                            }
                            .addOnCompleteListener {
                                isSaveOperationInProgress = false
                                timeoutHandler.removeCallbacksAndMessages(null)
                                Log.d(TAG, "Reset isSaveOperationInProgress after save")
                                if (isAdded && _binding != null) {
                                    checkIfLocationSaved()
                                }
                            }
                    } else {
                        isSaveOperationInProgress = false
                        timeoutHandler.removeCallbacksAndMessages(null)
                        Log.d(TAG, "Reset isSaveOperationInProgress - duplicate")
                        if (isAdded && _binding != null) {
                            checkIfLocationSaved()
                        }
                    }
                }
                .addOnFailureListener { e ->
                    if (!isAdded || _binding == null) {
                        Log.w(TAG, "Fragment not attached, skipping duplicate error")
                        isSaveOperationInProgress = false
                        timeoutHandler.removeCallbacksAndMessages(null)
                        return@addOnFailureListener
                    }
                    Log.e(TAG, "Failed to check duplicates: ${e.message}", e)
                    isLocationSaved = false
                    updateSaveButtonUI()
                    showToast("Failed to save location")
                    isSaveOperationInProgress = false
                    timeoutHandler.removeCallbacksAndMessages(null)
                    checkIfLocationSaved()
                }
        }
    }

    private fun setupListeners() {
        val locationLat = getLocationLatitude()
        val locationLng = getLocationLongitude()

        binding.ivSave.setOnClickListener {
            if (!isSaveOperationInProgress) {
                toggleLocationSaveState()
            } else {
                showToast("Processing request...")
            }
        }

        binding.ivSaved.setOnClickListener {
            if (!isSaveOperationInProgress) {
                toggleLocationSaveState()
            } else {
                showToast("Processing request...")
            }
        }

        binding.giveRating.setOnClickListener {
            val intent = Intent(requireContext(), GiveRatingActivity::class.java).apply {
                putExtra("latitude", locationLat)
                putExtra("longitude", locationLng)
                putExtra("placeId", location.placeId ?: "")
                putExtra("title", location.title)
                putExtra("address", location.address)
                putExtra("locationType", location.type ?: "unsafe")
                putExtra("locationId", location.id)
                putExtra("location", location) // Pass MyUnsafeLocation for id
            }
            Log.d(TAG, "Navigating to GiveRatingActivity with locationId=${location.id}, placeId=${location.placeId}")
            startActivity(intent)
        }

        binding.rating.setOnClickListener {
            val intent = Intent(requireContext(), AllReviewsActivity::class.java).apply {
                putExtra("latitude", locationLat)
                putExtra("longitude", locationLng)
                putExtra("locationId", location.id)
                putExtra("placeId", location.placeId)
                putExtra("title", location.title)
                putExtra("location", location)
            }
            Log.d(TAG, "Navigating to AllReviewsActivity with locationId=${location.id}, placeId=${location.placeId}")
            startActivity(intent)
        }

        binding.counting.setOnClickListener {
            val intent = Intent(requireContext(), AllReviewsActivity::class.java).apply {
                putExtra("latitude", locationLat)
                putExtra("longitude", locationLng)
                putExtra("locationId", location.id)
                putExtra("placeId", location.placeId)
                putExtra("title", location.title)
                putExtra("location", location)
            }
            Log.d(TAG, "Navigating to AllReviewsActivity with locationId=${location.id}, placeId=${location.placeId}")
            startActivity(intent)
        }

        binding.viewRoutes.setOnClickListener {
            if (locationLat == 0.0 || locationLng == 0.0) {
                showToast("Invalid destination coordinates")
                Log.e(TAG, "Invalid destination: lat=$locationLat, lng=$locationLng")
                return@setOnClickListener
            }
            val intent = Intent(requireContext(), OnTheWayActivity::class.java).apply {
                putExtra("destination_title", location.title.ifEmpty { "Unknown Destination" })
                putExtra("destination_latitude", locationLat)
                putExtra("destination_longitude", locationLng)
                putExtra("current_latitude", currentLatitude)
                putExtra("current_longitude", currentLongitude)
                putExtra("destination_address", location.address.ifEmpty { "No Address" })
                putExtra("travel_mode", "drive") // Default to drive mode
            }
            Log.d(TAG, "Navigating to OnTheWayActivity with drive mode: title=${location.title}, destLat=$locationLat, destLng=$locationLng")
            startActivity(intent)
        }

        binding.notifiContacts.setOnClickListener {
            showEmergencyAlert()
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

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}