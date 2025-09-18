package com.example.safestarr.bottomSheets

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.GridLayoutManager
import com.example.safestarr.adapeters.AddedLocationsImagesAdapter
import com.example.safestarr.dataModel.MyUnsafeLocation
import com.example.safestarr.dataModel.Notification
import com.example.safestarr.databinding.BsEditorDeleteSuspiciousBinding
import com.example.safestarr.dialogs.DeleteSuspiciousActivityDialog
import com.example.safestarr.dialogs.EmergencyAlert
import com.example.safestarr.ui.AllReviewsActivity
import com.example.safestarr.ui.EditSuspiciousActivityActivity
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.firebase.firestore.FirebaseFirestore
import java.math.BigInteger
import java.security.MessageDigest
import kotlin.math.roundToInt

class SuspiciousActivityBottomSheet : BottomSheetDialogFragment() {

    companion object {
        private const val ARG_ACTIVITY = "arg_activity"
        internal const val TAG = "SuspiciousActivitySheet"

        fun newInstance(activity: MyUnsafeLocation) = SuspiciousActivityBottomSheet().apply {
            arguments = Bundle().apply {
                putParcelable(ARG_ACTIVITY, activity)
            }
        }
    }

    private var _binding: BsEditorDeleteSuspiciousBinding? = null
    private val binding get() = _binding!!
    private lateinit var activity: MyUnsafeLocation
    private lateinit var imageAdapter: AddedLocationsImagesAdapter
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var firestore: FirebaseFirestore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        activity = requireArguments().getParcelable(ARG_ACTIVITY)!!
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(requireActivity())
        firestore = FirebaseFirestore.getInstance()
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): BottomSheetDialog {
        val dialog = super.onCreateDialog(savedInstanceState) as BottomSheetDialog
        dialog.setOnShowListener {
            val bottomSheet = dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            bottomSheet?.let {
                it.setBackgroundResource(android.R.color.transparent)
            }
        }
        return dialog
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = BsEditorDeleteSuspiciousBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.rating.visibility = View.GONE
        binding.counting.visibility = View.GONE

        imageAdapter = AddedLocationsImagesAdapter(activity.imageURLs)
        binding.rvImage.layoutManager = GridLayoutManager(requireContext(), 3)
        binding.rvImage.adapter = imageAdapter

        binding.locationName.text = activity.title
        binding.address.text = activity.address
        binding.category.text = activity.category
        binding.textView.text = activity.description

        val matched = com.example.safestarr.utils.CategoryData.getCategories()
            .find { it.name.equals(activity.category, ignoreCase = true) }
        binding.ivCategory.setImageResource(matched?.imageResId ?: 0)

        calculateAndDisplayDistance()
        fetchFirestoreRatings()
        setupListeners()
    }

    private fun fetchFirestoreRatings() {
        // Collect possible location IDs
        val locationIds = mutableListOf<String>()
        if (!activity.placeId.isNullOrEmpty()) {
            locationIds.add(activity.placeId!!)
        }
        if (activity.id.isNotEmpty()) {
            locationIds.add(activity.id)
        }
        // Add generated location IDs with different precision levels
        if (activity.geoPoint != null) {
            val lat = activity.geoPoint!!.latitude
            val lon = activity.geoPoint!!.longitude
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
            Log.w(TAG, "No valid location IDs, cannot fetch ratings: id=${activity.id}, placeId=${activity.placeId}")
            showDefaultRatings()
            android.widget.Toast.makeText(
                requireContext(),
                "Invalid location data",
                android.widget.Toast.LENGTH_SHORT
            ).show()
            return
        }

        Log.d(TAG, "Querying reviews for locationIds: $locationIds")

        // Query reviews for all possible locationIds
        var reviewsFound = false
        var totalReviews = emptyList<com.example.safestarr.dataModel.Review>()
        var completedQueries = 0

        locationIds.forEach { locId ->
            firestore.collection("reviews")
                .whereEqualTo("locationId", locId)
                .get()
                .addOnSuccessListener { documents ->
                    val reviews = documents.mapNotNull {
                        it.toObject(com.example.safestarr.dataModel.Review::class.java)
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
            Log.w(TAG, "Fragment not attached or view destroyed, skipping UI update")
            return
        }
        if (completedQueries == totalQueries) {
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

            if (reviewsFound) {
                Log.d(TAG, "Updated UI with $reviewCount reviews, average rating: $averageRating")
            } else {
                Log.w(TAG, "No reviews found after checking all locationIds")
                android.widget.Toast.makeText(
                    requireContext(),
                    "No reviews available for this activity",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun generateLocationId(input: String): String {
        val md = MessageDigest.getInstance("MD5")
        val digest = md.digest(input.toByteArray())
        return BigInteger(1, digest).toString(16).padStart(32, '0')
    }

    private fun showDefaultRatings() {
        if (!isAdded || _binding == null) {
            Log.w(TAG, "Fragment not attached or view destroyed, skipping default ratings")
            return
        }
        binding.rating.text = "0.0"
        binding.counting.text = "(0)"
        binding.rating.visibility = View.VISIBLE
        binding.counting.visibility = View.VISIBLE
    }

    private fun calculateAndDisplayDistance() {
        if (ContextCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            fusedLocationClient.lastLocation
                .addOnSuccessListener { currentLocation: Location? ->
                    if (!isAdded || _binding == null) {
                        Log.w(TAG, "Fragment not attached or view destroyed, skipping distance update")
                        return@addOnSuccessListener
                    }
                    if (currentLocation != null && activity.geoPoint != null) {
                        val suspiciousLocation = Location("").apply {
                            latitude = activity.geoPoint!!.latitude
                            longitude = activity.geoPoint!!.longitude
                        }
                        val distanceMeters = currentLocation.distanceTo(suspiciousLocation)
                        val distanceKm = (distanceMeters / 1000.0).roundToInt() / 10.0
                        binding.distance.text = if (distanceKm < 0.1) "< 0.1 km" else "$distanceKm km"
                    } else {
                        binding.distance.text = "N/A"
                    }
                }
                .addOnFailureListener {
                    if (!isAdded || _binding == null) {
                        Log.w(TAG, "Fragment not attached or view destroyed, skipping distance update")
                        return@addOnFailureListener
                    }
                    binding.distance.text = "N/A"
                }
        } else {
            if (isAdded && _binding != null) {
                binding.distance.text = "N/A"
            }
        }
    }

    private fun shareActivity() {
        val shareText = """
            Suspicious Activity: ${activity.title}
            Address: ${activity.address}
            Category: ${activity.category}
            Location: https://maps.google.com/?q=${activity.geoPoint?.latitude ?: 0.0},${activity.geoPoint?.longitude ?: 0.0}
        """.trimIndent()

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Shared Suspicious Activity")
            putExtra(Intent.EXTRA_TEXT, shareText)
        }

        startActivity(Intent.createChooser(shareIntent, "Share Activity via"))
    }

    private fun setupListeners() {
        binding.editLocation.setOnClickListener {
            val intent = Intent(requireContext(), EditSuspiciousActivityActivity::class.java).apply {
                putExtra("activity", activity)
            }
            startActivity(intent)
            dismiss()
        }

        binding.deleteLocation.setOnClickListener {
            val deleteDialog = DeleteSuspiciousActivityDialog(requireContext(), activity.id) {
                dismiss()
            }
            deleteDialog.show()
        }

        binding.notifiContacts.setOnClickListener {
            val notification = Notification(
                id = "",
                title = "Emergency Alert",
                message = "Please confirm to notify your emergency contacts.",
                isRead = false,
                timestamp = System.currentTimeMillis(),
                senderUid = "",
                latitude = activity.geoPoint?.latitude,
                longitude = activity.geoPoint?.longitude
            )
            EmergencyAlert(requireContext(), notification) {
                Log.d(TAG, "Emergency notifications sent via NotificationAlert")
            }.show()
        }

        binding.shareBtn.setOnClickListener {
            shareActivity()
        }

        binding.rating.setOnClickListener {
            navigateToAllReviews()
        }

        binding.counting.setOnClickListener {
            navigateToAllReviews()
        }
    }

    private fun navigateToAllReviews() {
        val intent = Intent(requireContext(), AllReviewsActivity::class.java).apply {
            if (activity.geoPoint != null) {
                putExtra("latitude", activity.geoPoint!!.latitude)
                putExtra("longitude", activity.geoPoint!!.longitude)
            }
            putExtra("placeId", activity.placeId)
            putExtra("title", activity.title)
            putExtra("locationId", activity.id)
            putExtra("location", activity)
        }
        startActivity(intent)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}