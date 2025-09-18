package com.example.safestarr.bottomSheets

import android.Manifest
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.location.Location
import android.os.Bundle
import android.os.Looper
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.example.safestarr.R
import com.example.safestarr.dataModel.Notification
import com.example.safestarr.dataModel.RouteDataHolder
import com.example.safestarr.databinding.BsTimeColculationBinding
import com.example.safestarr.dialogs.EmergencyAlert
import com.example.safestarr.ui.LiveDriveActivity
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.mapbox.geojson.Point
import java.text.DecimalFormat

class TimeCalculationBottomSheet : BottomSheetDialogFragment() {

    private var _binding: BsTimeColculationBinding? = null
    private val binding get() = _binding!!
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private var locationCallback: LocationCallback? = null

    private var locationName: String? = null
    private var locationAddress: String? = null
    private var distance: Double = 0.0
    private var estimatedTime: String? = null
    private var destLat: Double = 0.0
    private var destLng: Double = 0.0
    private var travelMode: String? = null
    private var routePoints: List<Point>? = null

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        ) {
            startLocationUpdates()
        } else {
            _binding?.speedNumber?.text = "0"
            updateSpeedometerVisibility()
            Toast.makeText(requireContext(), "Location permission denied", Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        private const val TAG = "TimeCalculationBottomSheet"
        private const val ARG_LOCATION_NAME = "location_name"
        private const val ARG_LOCATION_ADDRESS = "location_address"
        private const val ARG_DISTANCE = "distance"
        private const val ARG_ESTIMATED_TIME = "estimated_time"
        private const val ARG_DEST_LAT = "destination_latitude"
        private const val ARG_DEST_LNG = "destination_longitude"
        private const val ARG_TRAVEL_MODE = "travel_mode"
        private const val ARG_ROUTE_POINTS = "route_points"
        private const val MINIMUM_UPDATE_INTERVAL_MS = 100L // High frequency for accuracy

        fun newInstance(
            locationName: String,
            locationAddress: String,
            distance: Double,
            estimatedTime: String,
            destLat: Double,
            destLng: Double,
            travelMode: String,
            routePoints: List<Point>?
        ): TimeCalculationBottomSheet {
            val fragment = TimeCalculationBottomSheet()
            val args = Bundle().apply {
                putString(ARG_LOCATION_NAME, locationName)
                putString(ARG_LOCATION_ADDRESS, locationAddress)
                putDouble(ARG_DISTANCE, distance)
                putString(ARG_ESTIMATED_TIME, estimatedTime)
                putDouble(ARG_DEST_LAT, destLat)
                putDouble(ARG_DEST_LNG, destLng)
                putString(ARG_TRAVEL_MODE, travelMode)
                putParcelableArrayList(ARG_ROUTE_POINTS, routePoints?.let { points ->
                    ArrayList(points.map { point ->
                        Bundle().apply {
                            putDouble("longitude", point.longitude())
                            putDouble("latitude", point.latitude())
                        }
                    })
                })
            }
            fragment.arguments = args
            return fragment
        }
    }

    private inner class TransparentBottomSheetDialog(context: Context) :
        BottomSheetDialog(context, R.style.TransparentBottomSheetStyle) {
        override fun onCreate(savedInstanceState: Bundle?) {
            super.onCreate(savedInstanceState)

            window?.apply {
                navigationBarColor = ContextCompat.getColor(context, android.R.color.black)
                addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
                clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION)
                decorView.systemUiVisibility =
                    decorView.systemUiVisibility or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            }

            findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)?.apply {
                setBackgroundColor(Color.TRANSPARENT)
                background = null
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setStyle(STYLE_NORMAL, R.style.TransparentBottomSheetStyle)
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(requireContext())
        arguments?.let { args ->
            locationName = args.getString(ARG_LOCATION_NAME, "Unknown Location")
            locationAddress = args.getString(ARG_LOCATION_ADDRESS, "No Address")
            distance = args.getDouble(ARG_DISTANCE, 0.0)
            estimatedTime = args.getString(ARG_ESTIMATED_TIME, "N/A")
            destLat = args.getDouble(ARG_DEST_LAT, 0.0)
            destLng = args.getDouble(ARG_DEST_LNG, 0.0)
            travelMode = args.getString(ARG_TRAVEL_MODE, "drive")
            routePoints = args.getParcelableArrayList<Bundle>(ARG_ROUTE_POINTS)?.map { bundle ->
                Point.fromLngLat(
                    bundle.getDouble("longitude"),
                    bundle.getDouble("latitude")
                )
            }
            Log.d(TAG, "Received args: name=$locationName, address=$locationAddress, distance=$distance, time=$estimatedTime, destLat=$destLat, destLng=$destLng, travelMode=$travelMode, routePointsSize=${routePoints?.size}")
        }
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        return TransparentBottomSheetDialog(requireContext()).apply {
            setOnShowListener {
                val bottomSheet =
                    findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
                BottomSheetBehavior.from(bottomSheet!!).apply {
                    state = BottomSheetBehavior.STATE_EXPANDED
                    skipCollapsed = true
                }
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = BsTimeColculationBinding.inflate(inflater, container, false)
        return binding.root.apply {
            setBackgroundColor(Color.TRANSPARENT)
            background = null
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        dialog?.window?.apply {
            navigationBarColor = ContextCompat.getColor(requireContext(), android.R.color.black)
            addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
        }

        binding.locationName.text = locationName
        binding.locationDetail.text = locationAddress
        binding.time.text = estimatedTime
        binding.distance.text = if (distance < 1) {
            "${(distance * 1000).toInt()} m"
        } else {
            DecimalFormat("#.##").format(distance) + " km"
        }
        binding.speedNumber.text = "0"

        updateSpeedometerVisibility()
        requestLocationPermissions()

        binding.goNowButton.setOnClickListener {

            RouteDataHolder.routePoints = routePoints
            RouteDataHolder.locationName = locationName
            RouteDataHolder.travelMode = travelMode
            RouteDataHolder.destLat = destLat
            RouteDataHolder.destLng = destLng
            RouteDataHolder.distance = distance

            val intent = Intent(requireContext(), LiveDriveActivity::class.java)
            startActivity(intent)
            dismiss()
        }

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
            EmergencyAlert(requireContext(), notification) {
                Log.d(TAG, "Emergency notifications sent via EmergencyAlert")
            }.show()
        }
    }

    private fun updateSpeedometerVisibility() {
        val sharedPreferences = requireContext().getSharedPreferences("SpeedSettings", Context.MODE_PRIVATE)
        val showOnMap = sharedPreferences.getBoolean("show_on_map", true)
        Log.d(TAG, "Applying show_on_map: $showOnMap")
        binding.speedMeter.visibility = if (showOnMap) View.VISIBLE else View.GONE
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
        val locationRequest = LocationRequest.create().apply {
            interval = MINIMUM_UPDATE_INTERVAL_MS
            fastestInterval = MINIMUM_UPDATE_INTERVAL_MS / 2
            priority = LocationRequest.PRIORITY_HIGH_ACCURACY
            smallestDisplacement = 0.5f // Capture small movements
        }

        locationCallback = object : LocationCallback() {
            override fun onLocationResult(locationResult: LocationResult) {
                locationResult.lastLocation?.let { location ->
                    updateSpeed(location)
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
            _binding?.speedNumber?.text = "0"
            updateSpeedometerVisibility()
            Toast.makeText(requireContext(), "Location permission required", Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateSpeed(location: Location) {
        if (_binding == null) return

        val sharedPreferences = requireContext().getSharedPreferences("SpeedSettings", Context.MODE_PRIVATE)
        val showOnMap = sharedPreferences.getBoolean("show_on_map", true)
        if (!showOnMap) {
            binding.speedMeter.visibility = View.GONE
            return
        }

        // Convert speed from m/s to km/h
        val speedKmH = location.speed * 3.6f

        // Format speed as integer
        val speedText = DecimalFormat("#").format(speedKmH)

        binding.speedNumber.text = speedText
        binding.speedMeter.visibility = View.VISIBLE
        Log.d(TAG, "Speed updated: $speedText km/h")
    }

    override fun onStop() {
        super.onStop()
        locationCallback?.let {
            fusedLocationClient.removeLocationUpdates(it)
            locationCallback = null
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    override fun onResume() {
        super.onResume()
        updateSpeedometerVisibility()
        requestLocationPermissions()
    }
}



