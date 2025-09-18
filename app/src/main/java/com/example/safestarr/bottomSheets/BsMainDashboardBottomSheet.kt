package com.example.safestarr.bottomSheets

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.PopupMenu
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.safestarr.R
import com.example.safestarr.adapeters.SavedLocationAdapter
import com.example.safestarr.dataModel.Notification
import com.example.safestarr.dataModel.SearchedAndSavedLocation
import com.example.safestarr.databinding.BsMainDashboardBinding
import com.example.safestarr.dialogs.DialogRemoveWork
import com.example.safestarr.dialogs.EmergencyAlert
import com.example.safestarr.ui.MainSearchActivity
import com.example.safestarr.ui.SearchLocationActivity
import com.example.safestarr.utils.SharedPref
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.GeoPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.Date

class BsMainDashboardBottomSheet : BottomSheetDialogFragment() {

    private var _binding: BsMainDashboardBinding? = null
    private val binding get(): BsMainDashboardBinding? = _binding
    private lateinit var sharedPrefs: SharedPref
    private lateinit var savedLocationAdapter: SavedLocationAdapter
    private val savedLocations = mutableListOf<SearchedAndSavedLocation>()
    private var originalAddressTextColor: Int = 0
    private var bottomSheetBehavior: BottomSheetBehavior<View>? = null
    private var dismissListener: OnBottomSheetDismissListener? = null
    private var firestoreJob: Job? = null

    interface OnBottomSheetDismissListener {
        fun onBottomSheetDismissed()
    }

    fun setOnDismissListener(listener: OnBottomSheetDismissListener) {
        this.dismissListener = listener
    }

    private val locationResultLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.let { data ->
                val locationName = data.getStringExtra("LOCATION_NAME") ?: "Unknown Location"
                val locationAddress = normalizeAddress(data.getStringExtra("LOCATION_ADDRESS") ?: "No Address")
                val latitude = data.getDoubleExtra("LATITUDE", 0.0)
                val longitude = data.getDoubleExtra("LONGITUDE", 0.0)
                val locationType = data.getStringExtra("LOCATION_TYPE")
                updateLocation(locationType, locationName, locationAddress, latitude, longitude)
            }
        }
    }

    private val locationUpdateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                "com.example.safestarr.LOCATION_UPDATED" -> {
                    val locationType = intent.getStringExtra("LOCATION_TYPE")
                    val locationName = intent.getStringExtra("LOCATION_NAME") ?: "Unknown Location"
                    val locationAddress = intent.getStringExtra("LOCATION_ADDRESS") ?: "No Address"
                    val latitude = intent.getDoubleExtra("LATITUDE", 0.0)
                    val longitude = intent.getDoubleExtra("LONGITUDE", 0.0)
                    updateLocation(locationType, locationName, locationAddress, latitude, longitude)
                    Log.d("BsMainDashboard", "Location updated: $locationType - $locationName")
                }
                "com.example.safestarr.LOCATION_REMOVED" -> {
                    if (_binding == null) return
                    val locationType = intent.getStringExtra("LOCATION_TYPE")
                    when (locationType) {
                        "HOME" -> {
                            binding?.homeText?.text = "Home"
                            binding?.homeAddress?.text = "Set once and go"
                            binding?.homeAddress?.setTextColor(originalAddressTextColor)
                            binding?.homeLocationMore?.visibility = View.GONE
                            sharedPrefs.clearHomeLocation()
                            saveLocationToFirebase("HOME", null, null, null, null)
                            Log.d("BsMainDashboard", "Home location removed")
                        }
                        "WORK" -> {
                            binding?.workText?.text = "Work Location"
                            binding?.workAddress?.text = "Set once and go"
                            binding?.workAddress?.setTextColor(originalAddressTextColor)
                            binding?.workLocationMore?.visibility = View.GONE
                            sharedPrefs.clearWorkLocation()
                            saveLocationToFirebase("WORK", null, null, null, null)
                            Log.d("BsMainDashboard", "Work location removed")
                        }
                    }
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sharedPrefs = SharedPref(requireContext())
        originalAddressTextColor = ContextCompat.getColor(requireContext(), R.color.primaryColor)
        isCancelable = true
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): BottomSheetDialog {
        val dialog = super.onCreateDialog(savedInstanceState) as BottomSheetDialog
        dialog.setOnShowListener {
            val bottomSheet = dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            bottomSheet?.let {
                it.setBackgroundResource(android.R.color.transparent)
                bottomSheetBehavior = BottomSheetBehavior.from(it)
                bottomSheetBehavior?.state = BottomSheetBehavior.STATE_EXPANDED
                bottomSheetBehavior?.isHideable = true
                bottomSheetBehavior?.isDraggable = true
                bottomSheetBehavior?.addBottomSheetCallback(object : BottomSheetBehavior.BottomSheetCallback() {
                    override fun onStateChanged(bottomSheet: View, newState: Int) {
                        if (newState == BottomSheetBehavior.STATE_HIDDEN) {
                            dismiss()
                        }
                    }
                    override fun onSlide(bottomSheet: View, slideOffset: Float) {}
                })
            }
        }
        return dialog
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = BsMainDashboardBinding.inflate(inflater, container, false)
        return _binding!!.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        dialog?.setOnCancelListener {
            dismiss()
        }

        setupRecyclerView()
        updateLocationUIFromSharedPrefs()
        loadSavedLocations()
        setupClickListeners()

        val filter = IntentFilter().apply {
            addAction("com.example.safestarr.LOCATION_UPDATED")
            addAction("com.example.safestarr.LOCATION_REMOVED")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            requireContext().registerReceiver(locationUpdateReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            ContextCompat.registerReceiver(
                requireContext(),
                locationUpdateReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }
    }

    private fun setupRecyclerView() {
        savedLocationAdapter = SavedLocationAdapter(
            locations = mutableListOf(),
            onItemClick = { location ->
                Log.d("BsMainDashboard", "Opening SaveLocationDetailBottomSheet for location: ${location.name}")
                SaveLocationDetailBottomSheet.newInstance(
                    locationName = location.name,
                    locationAddress = location.formattedAddress,
                    latitude = location.coordinates?.latitude ?: 0.0,
                    longitude = location.coordinates?.longitude ?: 0.0,
                    locationType = "SAVED",
                    currentLatitude = 0.0,
                    currentLongitude = 0.0,
                    locationId = location.Id
                ).show(parentFragmentManager, SaveLocationDetailBottomSheet.TAG)
            }
        )
        binding?.recyclerView?.layoutManager = LinearLayoutManager(requireContext())
        binding?.recyclerView?.adapter = savedLocationAdapter
    }

    private fun loadSavedLocations() {
        val userProfile = sharedPrefs.getUserProfile()
        val uid = userProfile?.uid

        FirebaseFirestore.getInstance()
            .collection("SearchedAndSavedLocations")
            .whereEqualTo("userId", uid)
            .whereEqualTo("type", "saved")
            .addSnapshotListener { snapshot, e ->
                if (_binding == null) return@addSnapshotListener
                savedLocations.clear()
                snapshot?.toObjects(SearchedAndSavedLocation::class.java)?.let { locations ->
                    savedLocations.addAll(locations)
                    savedLocationAdapter.updateLocations(savedLocations)
                    Log.d("BsMainDashboard", "Loaded ${savedLocations.size} saved locations")
                } ?: Log.d("BsMainDashboard", "No saved locations found")
            }
    }

    private fun setupClickListeners() {
        binding?.search?.setOnClickListener {
            val intent = Intent(requireContext(), MainSearchActivity::class.java).apply {
                putExtra("caller", "BsMainDashboardBottomSheet")
            }
            startActivity(intent)
        }

        binding?.homeLocation?.setOnClickListener {
            if (binding?.homeLocationMore?.visibility == View.GONE) {
                locationResultLauncher.launch(
                    Intent(requireContext(), SearchLocationActivity::class.java)
                        .putExtra("LOCATION_TYPE", "HOME")
                )
            } else {
                sharedPrefs.getHomeLocation()?.let { (name, address, latitude, longitude) ->
                    SaveLocationDetailBottomSheet.newInstance(
                        locationName = name,
                        locationAddress = address,
                        latitude = latitude,
                        longitude = longitude,
                        locationType = "HOME",
                        currentLatitude = 0.0,
                        currentLongitude = 0.0,
                        locationId = null
                    ).show(parentFragmentManager, SaveLocationDetailBottomSheet.TAG)
                }
            }
        }

        binding?.workLocation?.setOnClickListener {
            if (binding?.workLocationMore?.visibility == View.GONE) {
                locationResultLauncher.launch(
                    Intent(requireContext(), SearchLocationActivity::class.java)
                        .putExtra("LOCATION_TYPE", "WORK")
                )
            } else {
                sharedPrefs.getWorkLocation()?.let { (name, address, latitude, longitude) ->
                    SaveLocationDetailBottomSheet.newInstance(
                        locationName = name,
                        locationAddress = address,
                        latitude = latitude,
                        longitude = longitude,
                        locationType = "WORK",
                        currentLatitude = 0.0,
                        currentLongitude = 0.0,
                        locationId = null
                    ).show(parentFragmentManager, SaveLocationDetailBottomSheet.TAG)
                }
            }
        }

        binding?.homeLocationMore?.setOnClickListener { view ->
            sharedPrefs.getHomeLocation()?.let { (name, address, latitude, longitude) ->
                val popup = PopupMenu(requireContext(), view)
                popup.menuInflater.inflate(R.menu.location_options_menu, popup.menu)
                popup.menu.findItem(R.id.edit).title = "Edit Home"
                popup.menu.findItem(R.id.remove).title = "Remove Home"
                popup.setOnMenuItemClickListener { item ->
                    when (item.itemId) {
                        R.id.edit -> {
                            val intent = Intent(requireContext(), SearchLocationActivity::class.java).apply {
                                putExtra("LOCATION_TYPE", "HOME")
                            }
                            locationResultLauncher.launch(intent)
                            true
                        }
                        R.id.remove -> {
                            showRemoveConfirmationDialog("HOME")
                            true
                        }
                        else -> false
                    }
                }
                popup.show()
            }
        }

        binding?.workLocationMore?.setOnClickListener { view ->
            sharedPrefs.getWorkLocation()?.let { (name, address, latitude, longitude) ->
                val popup = PopupMenu(requireContext(), view)
                popup.menuInflater.inflate(R.menu.location_options_menu, popup.menu)
                popup.menu.findItem(R.id.edit).title = "Edit Work"
                popup.menu.findItem(R.id.remove).title = "Remove Work"
                popup.setOnMenuItemClickListener { item ->
                    when (item.itemId) {
                        R.id.edit -> {
                            val intent = Intent(requireContext(), SearchLocationActivity::class.java).apply {
                                putExtra("LOCATION_TYPE", "WORK")
                            }
                            locationResultLauncher.launch(intent)
                            true
                        }
                        R.id.remove -> {
                            showRemoveConfirmationDialog("WORK")
                            true
                        }
                        else -> false
                    }
                }
                popup.show()
            }
        }

        binding?.notifiContacts?.setOnClickListener {
            showEmergencyAlert()
        }
    }

    private fun showRemoveConfirmationDialog(locationType: String) {
        val dialog = DialogRemoveWork(requireContext(), locationType) {
            when (locationType) {
                "HOME" -> sharedPrefs.clearHomeLocation()
                "WORK" -> sharedPrefs.clearWorkLocation()
            }
            saveLocationToFirebase(locationType, null, null, null, null)
            val intent = Intent("com.example.safestarr.LOCATION_REMOVED").apply {
                putExtra("LOCATION_TYPE", locationType)
            }
            requireContext().sendBroadcast(intent)
        }
        dialog.show()
    }

    private fun normalizeAddress(address: String): String {
        return address.trim().lowercase().replace(Regex("[^a-z0-9\\s]"), "")
    }

    private fun updateLocation(
        locationType: String?,
        locationName: String,
        locationAddress: String,
        latitude: Double,
        longitude: Double
    ) {
        if (_binding == null) return
        when (locationType) {
            "HOME" -> {
                binding?.homeText?.text = locationName
                binding?.homeAddress?.text = locationAddress
                binding?.homeAddress?.setTextColor(0xFF9A9A9A.toInt())
                binding?.homeLocationMore?.visibility = View.VISIBLE
                sharedPrefs.saveHomeLocation(locationName, locationAddress, latitude, longitude)
                saveLocationToFirebase("HOME", locationName, locationAddress, latitude, longitude)
                broadcastLocationUpdate("HOME", locationName, locationAddress, latitude, longitude)
            }
            "WORK" -> {
                binding?.workText?.text = locationName
                binding?.workAddress?.text = locationAddress
                binding?.workAddress?.setTextColor(0xFF9A9A9A.toInt())
                binding?.workLocationMore?.visibility = View.VISIBLE
                sharedPrefs.saveWorkLocation(locationName, locationAddress, latitude, longitude)
                saveLocationToFirebase("WORK", locationName, locationAddress, latitude, longitude)
                broadcastLocationUpdate("WORK", locationName, locationAddress, latitude, longitude)
            }
        }
    }

    private fun saveLocationToFirebase(
        locationType: String,
        name: String?,
        address: String?,
        latitude: Double?,
        longitude: Double?
    ) {
        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            val userProfile = sharedPrefs.getUserProfile()
            val uid = userProfile?.uid
            val db = FirebaseFirestore.getInstance()

            try {
                // If location data is null, remove the existing location
                if (name == null || address == null || latitude == null || longitude == null) {
                    val snapshot = db.collection("SearchedAndSavedLocations")
                        .whereEqualTo("userId", uid)
                        .whereEqualTo("type", locationType.lowercase())
                        .get()
                        .await()
                    for (doc in snapshot.documents) {
                        doc.reference.delete().await()
                    }
                    Log.d("BsMainDashboard", "$locationType location removed")
                } else {
                    val snapshot = db.collection("SearchedAndSavedLocations")
                        .whereEqualTo("userId", uid)
                        .whereEqualTo("type", locationType.lowercase())
                        .get()
                        .await()
                    for (doc in snapshot.documents) {
                        doc.reference.delete().await()
                    }

                    val locationData = SearchedAndSavedLocation(
                        Id = db.collection("SearchedAndSavedLocations").document().id,
                        coordinates = GeoPoint(latitude, longitude),
                        formattedAddress = address,
                        name = name,
                        type = locationType.lowercase(),
                        userId = uid.toString(),
                        timestamp = System.currentTimeMillis(),
                        time = Date()
                    )

                    db.collection("SearchedAndSavedLocations")
                        .document(locationData.Id)
                        .set(locationData)
                        .await()
                    Log.d("BsMainDashboard", "$locationType location saved: $address")
                }
            } catch (e: Exception) {
                Log.e("BsMainDashboard", "Failed to save/remove $locationType location: ${e.message}")
            }
        }
    }

    private fun broadcastLocationUpdate(
        locationType: String?,
        locationName: String,
        locationAddress: String,
        latitude: Double,
        longitude: Double
    ) {
        val intent = Intent("com.example.safestarr.LOCATION_UPDATED").apply {
            putExtra("LOCATION_TYPE", locationType)
            putExtra("LOCATION_NAME", locationName)
            putExtra("LOCATION_ADDRESS", locationAddress)
            putExtra("LATITUDE", latitude)
            putExtra("LONGITUDE", longitude)
            setPackage("com.example.safestarr")
        }
        requireContext().sendBroadcast(intent)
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

    private fun updateLocationUIFromSharedPrefs() {
        firestoreJob?.cancel()
        firestoreJob = viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            val userProfile = sharedPrefs.getUserProfile()
            val uid = userProfile?.uid
            val db = FirebaseFirestore.getInstance()

            try {
                // Load Home location
                val homeSnapshot = db.collection("SearchedAndSavedLocations")
                    .whereEqualTo("userId", uid)
                    .whereEqualTo("type", "home")
                    .get()
                    .await()
                withContext(Dispatchers.Main) {
                    if (_binding == null) return@withContext
                    val homeLocation = homeSnapshot.documents.firstOrNull()?.toObject(SearchedAndSavedLocation::class.java)
                    if (homeLocation != null) {
                        binding?.homeText?.text = homeLocation.name
                        binding?.homeAddress?.text = homeLocation.formattedAddress
                        binding?.homeAddress?.setTextColor(0xFF9A9A9A.toInt())
                        binding?.homeLocationMore?.visibility = View.VISIBLE
                        sharedPrefs.saveHomeLocation(
                            homeLocation.name,
                            homeLocation.formattedAddress,
                            homeLocation.coordinates?.latitude ?: 0.0,
                            homeLocation.coordinates?.longitude ?: 0.0
                        )
                    } else {
                        binding?.homeText?.text = "Home"
                        binding?.homeAddress?.text = "Set once and go"
                        binding?.homeAddress?.setTextColor(originalAddressTextColor)
                        binding?.homeLocationMore?.visibility = View.GONE
                        sharedPrefs.clearHomeLocation()
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    if (_binding == null) return@withContext
                    Log.e("BsMainDashboard", "Failed to load Home location: ${e.message}")
                    binding?.homeText?.text = "Home"
                    binding?.homeAddress?.text = "Set once and go"
                    binding?.homeAddress?.setTextColor(originalAddressTextColor)
                    binding?.homeLocationMore?.visibility = View.GONE
                    sharedPrefs.clearHomeLocation()
                }
            }

            try {
                // Load Work location
                val workSnapshot = db.collection("SearchedAndSavedLocations")
                    .whereEqualTo("userId", uid)
                    .whereEqualTo("type", "work")
                    .get()
                    .await()
                withContext(Dispatchers.Main) {
                    if (_binding == null) return@withContext
                    val workLocation = workSnapshot.documents.firstOrNull()?.toObject(SearchedAndSavedLocation::class.java)
                    if (workLocation != null) {
                        binding?.workText?.text = workLocation.name
                        binding?.workAddress?.text = workLocation.formattedAddress
                        binding?.workAddress?.setTextColor(0xFF9A9A9A.toInt())
                        binding?.workLocationMore?.visibility = View.VISIBLE
                        sharedPrefs.saveWorkLocation(
                            workLocation.name,
                            workLocation.formattedAddress,
                            workLocation.coordinates?.latitude ?: 0.0,
                            workLocation.coordinates?.longitude ?: 0.0
                        )
                    } else {
                        binding?.workText?.text = "Work Location"
                        binding?.workAddress?.text = "Set once and go"
                        binding?.workAddress?.setTextColor(originalAddressTextColor)
                        binding?.workLocationMore?.visibility = View.GONE
                        sharedPrefs.clearWorkLocation()
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    if (_binding == null) return@withContext
                    Log.e("BsMainDashboard", "Failed to load Work location: ${e.message}")
                    binding?.workText?.text = "Work Location"
                    binding?.workAddress?.text = "Set once and go"
                    binding?.workAddress?.setTextColor(originalAddressTextColor)
                    binding?.workLocationMore?.visibility = View.GONE
                    sharedPrefs.clearWorkLocation()
                }
            }
        }
    }

    override fun onDismiss(dialog: android.content.DialogInterface) {
        super.onDismiss(dialog)
        dismissListener?.onBottomSheetDismissed()
        Log.d("BsMainDashboard", "Bottom sheet dismissed")
    }

    override fun onDestroyView() {
        super.onDestroyView()
        firestoreJob?.cancel()
        requireContext().unregisterReceiver(locationUpdateReceiver)
        _binding = null
    }
}