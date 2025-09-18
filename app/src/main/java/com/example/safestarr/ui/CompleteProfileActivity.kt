package com.example.safestarr.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.telephony.TelephonyManager
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.example.safestarr.adapeters.AdapterGenderSp
import com.example.safestarr.dataModel.User
import com.example.safestarr.databinding.ActivityCompleteProfileBinding
import com.example.safestarr.dialogs.LoadingDialog
import com.example.safestarr.utils.SharedPref
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageException
import com.google.firebase.Timestamp
import com.google.gson.Gson
import io.michaelrocks.libphonenumber.android.NumberParseException
import io.michaelrocks.libphonenumber.android.PhoneNumberUtil
import io.michaelrocks.libphonenumber.android.Phonenumber
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.delay
import java.util.Locale

class CompleteProfileActivity : AppCompatActivity() {
    private lateinit var binding: ActivityCompleteProfileBinding
    private lateinit var userProfile: User
    private lateinit var sp: SharedPref
    private lateinit var uid: String
    private var imageUri: Uri? = null
    private lateinit var phoneUtil: PhoneNumberUtil
    private lateinit var fusedLocationClient: FusedLocationProviderClient

    // Increased timeout values
    private val IMAGE_UPLOAD_TIMEOUT = 120_000L // 2 minutes for image upload
    private val FIRESTORE_TIMEOUT = 90_000L // 1.5 minutes for Firestore operations
    private val MAX_RETRIES = 3 // Increased retry attempts
    private val RETRY_DELAY = 3000L // 3 seconds between retries
    private val LOCATION_PERMISSION_REQUEST_CODE = 1001

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()
        binding = ActivityCompleteProfileBinding.inflate(layoutInflater)
        setContentView(binding.root)

        phoneUtil = PhoneNumberUtil.createInstance(this)
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        Log.d(TAG, "PhoneNumberUtil initialized successfully")

        sp = SharedPref(this)
        userProfile = sp.getUserProfile()!!

        hideNavigationBar()

        uid = userProfile.uid.toString()

        val adapter = AdapterGenderSp(this, getGenderOptions())
        binding.spGender.adapter = adapter
        binding.spGender.setSelection(0)

        // Initialize country code picker with user's location
        initializeCountryCodePicker()

        binding.addImage.setOnClickListener {
            val intent = Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
            startActivityForResult(intent, 1)
        }

        binding.etAddress.setOnClickListener {
            startActivityForResult(Intent(this, LocationPermissionActivity::class.java), 100)
        }

        binding.button.setOnClickListener {
            handleSubmitButton()
        }

        binding.back.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
            finish()
        }
    }

    private fun handleSubmitButton() {
        if (!isNetworkAvailable()) {
            showToast("No internet connection. Please check your network.")
            return
        }

        val phone = binding.etPhoneNumber.text.toString().trim()
        val about = binding.etabout.text.toString().trim()
        val gender = binding.spGender.selectedItem?.toString() ?: ""
        val address = binding.etAddress.text.toString().trim()
        val countryCode = binding.ccp.selectedCountryCodeWithPlus
        val countryIso = binding.ccp.selectedCountryNameCode

        Log.d(TAG, "Phone: $phone, CountryCode: $countryCode, CountryIso: $countryIso")

        // Validation
        if (!validateInputs(imageUri, gender, phone, countryCode, countryIso, about, address)) {
            return
        }

        // Update user profile
        userProfile.apply {
            this.gender = gender
            this.phoneNo = phone
            this.phoneCode = countryCode
            this.about = about
            this.address = address
            this.status = 2
        }

        // Log profile size for debugging
        logUserProfileSize()

        val dialog = LoadingDialog(this)
        dialog.show()

        CoroutineScope(Dispatchers.Main).launch {
            uploadImageAndSaveProfile(dialog)
        }
    }

    private fun validateInputs(
        imageUri: Uri?,
        gender: String,
        phone: String,
        countryCode: String,
        countryIso: String,
        about: String,
        address: String
    ): Boolean {
        when {
            imageUri == null -> {
                showToast("Please select an image")
                return false
            }
            gender.isEmpty() || gender == "Select Gender" -> {
                showToast("Please select a valid gender")
                return false
            }
            phone.isEmpty() -> {
                showToast("Please enter phone number")
                binding.etPhoneNumber.error = "Phone number is required"
                return false
            }
            !isValidPhoneNumber(phone, countryCode, countryIso) -> {
                binding.etPhoneNumber.error = "Invalid phone number for selected country"
                showToast("Invalid phone number for selected country")
                return false
            }
            about.isEmpty() -> {
                showToast("Please enter about information")
                binding.etabout.error = "About is required"
                return false
            }
            about.length < 5 -> {
                showToast("About should be at least 5 characters")
                binding.etabout.error = "Too short"
                return false
            }
            address.isEmpty() -> {
                showToast("Please enter address")
                binding.etAddress.error = "Address is required"
                return false
            }
            else -> return true
        }
    }

    private fun logUserProfileSize() {
        try {
            val gson = Gson()
            val jsonString = gson.toJson(userProfile)
            val sizeInBytes = jsonString.toByteArray().size
            val sizeInKB = sizeInBytes / 1024.0
            Log.d(TAG, "User profile size: ${"%.2f".format(sizeInKB)} KB")

            if (sizeInKB > 500) { // If larger than 500KB
                Log.w(TAG, "User profile is quite large: ${"%.2f".format(sizeInKB)} KB")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error calculating profile size: ${e.message}")
        }
    }

    private suspend fun uploadImageAndSaveProfile(dialog: LoadingDialog) {
        try {
            // First check network again
            if (!isNetworkAvailable()) {
                withContext(Dispatchers.Main) {
                    dialog.dismiss()
                    showToast("Network connection lost. Please try again.")
                }
                return
            }

            // Upload image with retry mechanism
            val imageUrl = uploadImageWithRetry()

            if (imageUrl == null) {
                withContext(Dispatchers.Main) {
                    dialog.dismiss()
                    showToast("Failed to upload image. Please check your internet connection and try again.")
                }
                return
            }

            // Update profile with image URL
            userProfile.imageUrl = imageUrl
            Log.d(TAG, "Image uploaded successfully: $imageUrl")

            // Save to Firestore with retry mechanism
            val saveSuccess = saveToFirestoreWithRetry()

            withContext(Dispatchers.Main) {
                dialog.dismiss()

                if (saveSuccess) {
                    sp.saveUserProfile(userProfile)
                    showToast("Profile saved successfully!")
                    navigateToNextActivity()
                } else {
                    showToast("Failed to save profile. Please try again.")
                }
            }

        } catch (e: Exception) {
            withContext(Dispatchers.Main) {
                dialog.dismiss()
                Log.e(TAG, "Unexpected error in upload process: ${e.message}", e)
                showToast("An unexpected error occurred. Please try again.")
            }
        }
    }

    private suspend fun uploadImageWithRetry(): String? {
        val storageRef = FirebaseStorage.getInstance().reference.child("profile_images/$uid.jpg")

        repeat(MAX_RETRIES) { attempt ->
            Log.d(TAG, "Image upload attempt: ${attempt + 1}")

            try {
                // Check network before each attempt
                if (!isNetworkAvailable()) {
                    Log.w(TAG, "Network unavailable during upload attempt ${attempt + 1}")
                    delay(RETRY_DELAY)
                    return@repeat
                }

                val uploadResult = withTimeoutOrNull(IMAGE_UPLOAD_TIMEOUT) {
                    try {
                        // Upload file
                        val uploadTask = storageRef.putFile(imageUri!!).await()
                        Log.d(TAG, "File uploaded, getting download URL...")

                        // Get download URL
                        val downloadUrl = storageRef.downloadUrl.await().toString()
                        Log.d(TAG, "Download URL obtained: $downloadUrl")
                        downloadUrl
                    } catch (e: StorageException) {
                        Log.e(TAG, "Storage error (code ${e.errorCode}): ${e.message}", e)
                        null
                    } catch (e: Exception) {
                        Log.e(TAG, "Upload error: ${e.message}", e)
                        null
                    }
                }

                if (uploadResult != null) {
                    Log.d(TAG, "Image upload successful on attempt ${attempt + 1}")
                    return uploadResult
                } else {
                    Log.w(TAG, "Upload failed on attempt ${attempt + 1}")
                }

            } catch (e: Exception) {
                Log.e(TAG, "Exception during upload attempt ${attempt + 1}: ${e.message}", e)
            }

            // Wait before retry (except for the last attempt)
            if (attempt < MAX_RETRIES - 1) {
                Log.d(TAG, "Waiting ${RETRY_DELAY}ms before retry...")
                withContext(Dispatchers.Main) {
                    showToast("Retrying image upload... (${attempt + 1}/$MAX_RETRIES)")
                }
                delay(RETRY_DELAY)
            }
        }

        Log.e(TAG, "All image upload attempts failed")
        return null
    }

    private suspend fun saveToFirestoreWithRetry(): Boolean {
        userProfile.updated = Timestamp.now()

        repeat(MAX_RETRIES) { attempt ->
            Log.d(TAG, "Firestore save attempt: ${attempt + 1}")

            try {
                // Check network before each attempt
                if (!isNetworkAvailable()) {
                    Log.w(TAG, "Network unavailable during save attempt ${attempt + 1}")
                    delay(RETRY_DELAY)
                    return@repeat
                }

                val saveResult = withTimeoutOrNull(FIRESTORE_TIMEOUT) {
                    try {
                        FirebaseFirestore.getInstance()
                            .collection("Users")
                            .document(uid)
                            .set(userProfile, SetOptions.merge())
                            .await()

                        Log.d(TAG, "Profile saved to Firestore successfully")
                        true
                    } catch (e: Exception) {
                        Log.e(TAG, "Firestore save error: ${e.message}", e)
                        false
                    }
                }

                if (saveResult == true) {
                    Log.d(TAG, "Firestore save successful on attempt ${attempt + 1}")
                    return true
                } else {
                    Log.w(TAG, "Firestore save failed on attempt ${attempt + 1}")
                }

            } catch (e: Exception) {
                Log.e(TAG, "Exception during save attempt ${attempt + 1}: ${e.message}", e)
            }

            // Wait before retry (except for the last attempt)
            if (attempt < MAX_RETRIES - 1) {
                Log.d(TAG, "Waiting ${RETRY_DELAY}ms before retry...")
                withContext(Dispatchers.Main) {
                    showToast("Retrying save... (${attempt + 1}/$MAX_RETRIES)")
                }
                delay(RETRY_DELAY)
            }
        }

        Log.e(TAG, "All Firestore save attempts failed")
        return false
    }

    private fun navigateToNextActivity() {
        startActivity(Intent(this, ConcernsActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        })
        finish()
    }

    private fun showToast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun initializeCountryCodePicker() {
        try {
            // Method 1: Try to get country from SIM card
            val telephonyManager = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
            var countryCode = telephonyManager.simCountryIso?.uppercase(Locale.getDefault())

            Log.d(TAG, "SIM Country Code: $countryCode")

            // Method 2: If SIM country is not available, try network country
            if (countryCode.isNullOrEmpty()) {
                countryCode = telephonyManager.networkCountryIso?.uppercase(Locale.getDefault())
                Log.d(TAG, "Network Country Code: $countryCode")
            }

            // Method 3: If still not available, try to get from locale
            if (countryCode.isNullOrEmpty()) {
                countryCode = Locale.getDefault().country
                Log.d(TAG, "Locale Country Code: $countryCode")
            }

            // Method 4: If location permission is available, try to get location-based country
            if (countryCode.isNullOrEmpty() || countryCode.length != 2) {
                if (hasLocationPermission()) {
                    getCurrentLocationCountry()
                } else {
                    requestLocationPermission()
                }
                // Set default to US for now
                setCountryCodePicker("US")
            } else {
                // Set the country code picker with detected country
                setCountryCodePicker(countryCode)
            }

        } catch (e: Exception) {
            Log.e(TAG, "Error initializing country code picker: ${e.message}")
            // Default to US (+1) if any error occurs
            setCountryCodePicker("US")
        }
    }

    private fun hasLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestLocationPermission() {
        ActivityCompat.requestPermissions(
            this,
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ),
            LOCATION_PERMISSION_REQUEST_CODE
        )
    }

    private fun getCurrentLocationCountry() {
        if (!hasLocationPermission()) {
            setCountryCodePicker("US")
            return
        }

        try {
            fusedLocationClient.lastLocation.addOnSuccessListener { location: Location? ->
                if (location != null) {
                    // Get country from coordinates using Geocoder
                    try {
                        val geocoder = android.location.Geocoder(this, Locale.getDefault())
                        val addresses = geocoder.getFromLocation(location.latitude, location.longitude, 1)

                        if (!addresses.isNullOrEmpty()) {
                            val countryCode = addresses[0].countryCode
                            Log.d(TAG, "Location-based Country Code: $countryCode")
                            if (!countryCode.isNullOrEmpty()) {
                                setCountryCodePicker(countryCode)
                                return@addOnSuccessListener
                            }
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Geocoder error: ${e.message}")
                    }
                }
                // Fallback to US if location-based detection fails
                setCountryCodePicker("US")
            }.addOnFailureListener { exception ->
                Log.e(TAG, "Failed to get location: ${exception.message}")
                setCountryCodePicker("US")
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "Location permission denied: ${e.message}")
            setCountryCodePicker("US")
        }
    }

    private fun setCountryCodePicker(countryCode: String) {
        try {
            binding.ccp.setCountryForNameCode(countryCode)
            Log.d(TAG, "Country code picker set to: $countryCode")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to set country code picker to $countryCode: ${e.message}")
            // Final fallback to US
            try {
                binding.ccp.setCountryForNameCode("US")
                Log.d(TAG, "Country code picker set to default: US")
            } catch (e2: Exception) {
                Log.e(TAG, "Failed to set default country code: ${e2.message}")
            }
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)

        when (requestCode) {
            LOCATION_PERMISSION_REQUEST_CODE -> {
                if (grantResults.isNotEmpty() &&
                    (grantResults[0] == PackageManager.PERMISSION_GRANTED ||
                            grantResults.getOrNull(1) == PackageManager.PERMISSION_GRANTED)) {
                    // Permission granted, try to get location-based country
                    getCurrentLocationCountry()
                } else {
                    // Permission denied, use default
                    setCountryCodePicker("US")
                }
            }
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode == 100 && resultCode == RESULT_OK && data != null) {
            val selectedAddress = data.getStringExtra("selected_address")
            binding.etAddress.setText(selectedAddress)
        }

        if (requestCode == 1 && resultCode == RESULT_OK && data != null) {
            imageUri = data.data
            binding.ivProfile.setImageURI(imageUri)
        }
    }

    private fun isNetworkAvailable(): Boolean {
        val connectivityManager = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val network = connectivityManager.activeNetwork ?: return false
            val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false

            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } else {
            @Suppress("DEPRECATION")
            val activeNetwork = connectivityManager.activeNetworkInfo
            activeNetwork?.isConnected == true
        }
    }

    private fun isValidPhoneNumber(phone: String, countryCode: String, countryIso: String): Boolean {
        return try {
            val fullNumber = "$countryCode$phone"
            val phoneNumber: Phonenumber.PhoneNumber = phoneUtil.parse(fullNumber, countryIso)
            val isValid = phoneUtil.isValidNumberForRegion(phoneNumber, countryIso)
            Log.d(TAG, "Phone validation: $fullNumber, Country: $countryIso, Valid: $isValid")
            isValid
        } catch (e: NumberParseException) {
            Log.e(TAG, "Phone number parsing failed: ${e.message}")
            false
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected error in phone validation: ${e.message}")
            false
        }
    }

    private fun getGenderOptions(): List<String> {
        return listOf("Select Gender", "Male", "Female", "Other")
    }

    private fun hideNavigationBar() {
        window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                )
    }

    companion object {
        private const val TAG = "CompleteProfile"
    }
}