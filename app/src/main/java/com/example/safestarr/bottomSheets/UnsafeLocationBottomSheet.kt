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
import com.example.safestarr.databinding.BsEditorDeleteUnsafeBinding
import com.example.safestarr.dialogs.DeleteConfirmationDialog
import com.example.safestarr.dialogs.EmergencyAlert
import com.example.safestarr.ui.AllReviewsActivity
import com.example.safestarr.ui.EditUnsafeLocationActivity
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import java.math.BigInteger
import java.security.MessageDigest
import kotlin.math.roundToInt

class UnsafeLocationBottomSheet : BottomSheetDialogFragment() {

    companion object {
        private const val ARG_LOCATION = "arg_location"
        internal const val TAG = "UnsafeLocationSheet"

        fun newInstance(location: MyUnsafeLocation) = UnsafeLocationBottomSheet().apply {
            arguments = Bundle().apply {
                putParcelable(ARG_LOCATION, location)
            }
        }
    }

    private var _binding: BsEditorDeleteUnsafeBinding? = null
    private lateinit var location: MyUnsafeLocation
    private lateinit var imageAdapter: AddedLocationsImagesAdapter
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var firestore: FirebaseFirestore
    private var reviewsListener: ListenerRegistration? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        location = requireArguments().getParcelable(ARG_LOCATION)!!
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(requireActivity())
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
        _binding = BsEditorDeleteUnsafeBinding.inflate(inflater, container, false)
        return _binding!!.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val binding = _binding ?: return // Early return if binding is null

        // Initially hide rating and counting until data is loaded
        binding.rating.visibility = View.GONE
        binding.counting.visibility = View.GONE

        // Setup image adapter
        imageAdapter = AddedLocationsImagesAdapter(location.imageURLs)
        binding.rvImage.layoutManager = GridLayoutManager(requireContext(), 3)
        binding.rvImage.adapter = imageAdapter

        // Set location details
        binding.locationName.text = location.title
        binding.address.text = location.address
        binding.category.text = location.category
        binding.textView.text = location.description

        // Set category icon
        val matched = com.example.safestarr.utils.CategoryData.getCategories()
            .find { it.name.equals(location.category, ignoreCase = true) }
        if (matched != null) {
            binding.ivCategory.setImageResource(matched.imageResId)
        } else {
            Log.w(TAG, "No matching category found for: ${location.category}")
            binding.ivCategory.setImageResource(0)
            android.widget.Toast.makeText(
                requireContext(),
                "Category image not found for ${location.category}",
                android.widget.Toast.LENGTH_SHORT
            ).show()
        }

        // Calculate distance and fetch ratings
        calculateAndDisplayDistance()
        fetchFirestoreRatings()
        setupListeners()
    }

    private fun fetchFirestoreRatings() {
        if (!isAdded || _binding == null) return // Prevent accessing binding if fragment is detached
        val binding = _binding ?: return

        // Collect possible location IDs
        val locationIds = mutableListOf<String>()
        if (!location.placeId.isNullOrEmpty()) {
            locationIds.add(location.placeId!!)
        }
        if (location.id.isNotEmpty()) {
            locationIds.add(location.id)
        }
        if (location.geoPoint != null) {
            val lat = location.geoPoint!!.latitude
            val lon = location.geoPoint!!.longitude
            listOf(
                "$lat,$lon",
                String.format("%.7f,%.7f", lat, lon),
                String.format("%.6f,%.6f", lat, lon),
                "$lat,$lon".replace("39999999", "4")
            ).forEach { input ->
                val generatedId = generateLocationId(input)
                if (generatedId !in locationIds) {
                    locationIds.add(generatedId)
                }
            }
        }

        if (locationIds.isEmpty()) {
            Log.w(TAG, "No valid location IDs, cannot fetch ratings: id=${location.id}, placeId=${location.placeId}")
            showDefaultRatings()
            android.widget.Toast.makeText(
                requireContext(),
                "Invalid location data",
                android.widget.Toast.LENGTH_SHORT
            ).show()
            return
        }

        Log.d(TAG, "Querying reviews for locationIds: $locationIds")

        var reviewsFound = false
        var totalReviews = emptyList<com.example.safestarr.dataModel.Review>()
        var completedQueries = 0

        locationIds.forEach { locId ->
            reviewsListener = firestore.collection("reviews")
                .whereEqualTo("locationId", locId)
                .addSnapshotListener { snapshot, error ->
                    if (!isAdded || _binding == null) {
                        Log.w(TAG, "Fragment detached, skipping reviews update for locationId: $locId")
                        return@addSnapshotListener
                    }
                    val localBinding = _binding ?: return@addSnapshotListener

                    if (error != null) {
                        completedQueries++
                        Log.e(TAG, "Failed to fetch reviews for locationId: $locId, error: ${error.message}", error)
                        updateUIIfComplete(reviewsFound, totalReviews, completedQueries, locationIds.size)
                        return@addSnapshotListener
                    }

                    val reviews = snapshot?.documents?.mapNotNull {
                        it.toObject(com.example.safestarr.dataModel.Review::class.java)
                    } ?: emptyList()

                    if (reviews.isNotEmpty()) {
                        totalReviews = reviews
                        reviewsFound = true
                    }
                    completedQueries++
                    updateUIIfComplete(reviewsFound, totalReviews, completedQueries, locationIds.size)
                    Log.d(TAG, "Fetched ${reviews.size} reviews for locationId: $locId")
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
            Log.w(TAG, "Fragment detached, skipping UI update")
            return
        }
        val binding = _binding ?: return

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
                    "No reviews available for this location",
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
        if (!isAdded || _binding == null) return
        val binding = _binding ?: return
        binding.rating.text = "0.0"
        binding.counting.text = "(0)"
        binding.rating.visibility = View.VISIBLE
        binding.counting.visibility = View.VISIBLE
    }

    private fun calculateAndDisplayDistance() {
        if (!isAdded || _binding == null) return
        val binding = _binding ?: return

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
                    if (!isAdded || _binding == null) return@addOnSuccessListener
                    val localBinding = _binding ?: return@addOnSuccessListener
                    if (currentLocation != null && location.geoPoint != null) {
                        val unsafeLocation = Location("").apply {
                            latitude = location.geoPoint!!.latitude
                            longitude = location.geoPoint!!.longitude
                        }
                        val distanceMeters = currentLocation.distanceTo(unsafeLocation)
                        val distanceKm = (distanceMeters / 1000.0).roundToInt() / 10.0
                        localBinding.distance.text = if (distanceKm < 0.1) "< 0.1 km" else "$distanceKm km"
                    } else {
                        localBinding.distance.text = "N/A"
                    }
                }
                .addOnFailureListener {
                    if (!isAdded || _binding == null) return@addOnFailureListener
                    val localBinding = _binding ?: return@addOnFailureListener
                    localBinding.distance.text = "N/A"
                }
        } else {
            binding.distance.text = "N/A"
        }
    }

    private fun shareLocation() {
        if (!isAdded) return
        val shareText = """
            Unsafe Location: ${location.title}
            Address: ${location.address}
            Category: ${location.category}
            Location: https://maps.google.com/?q=${location.geoPoint?.latitude ?: 0.0},${location.geoPoint?.longitude ?: 0.0}
        """.trimIndent()

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Shared Unsafe Location")
            putExtra(Intent.EXTRA_TEXT, shareText)
        }

        startActivity(Intent.createChooser(shareIntent, "Share Location via"))
    }

    private fun setupListeners() {
        if (!isAdded || _binding == null) return
        val binding = _binding ?: return
        binding.editLocation.setOnClickListener {
            val intent = Intent(requireContext(), EditUnsafeLocationActivity::class.java).apply {
                putExtra("location", location)
            }
            startActivity(intent)
            dismiss()
        }

        binding.deleteLoction.setOnClickListener {
            val deleteDialog = DeleteConfirmationDialog(requireContext(), location.id) {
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
                latitude = location.geoPoint?.latitude,
                longitude = location.geoPoint?.longitude
            )
            EmergencyAlert(requireContext(), notification) {
                Log.d(TAG, "Emergency notifications sent via NotificationAlert")
            }.show()
        }

        binding.shareBtn.setOnClickListener {
            shareLocation()
        }

        binding.rating.setOnClickListener {
            navigateToAllReviews()
        }

        binding.counting.setOnClickListener {
            navigateToAllReviews()
        }
    }

    private fun navigateToAllReviews() {
        if (!isAdded) return
        val intent = Intent(requireContext(), AllReviewsActivity::class.java).apply {
            if (location.geoPoint != null) {
                putExtra("latitude", location.geoPoint!!.latitude)
                putExtra("longitude", location.geoPoint!!.longitude)
            }
            putExtra("placeId", location.placeId)
            putExtra("title", location.title)
            putExtra("locationId", location.id)
            putExtra("location", location)
        }
        startActivity(intent)
    }

    override fun onDestroyView() {
        reviewsListener?.remove()
        _binding = null
        super.onDestroyView()
    }
}