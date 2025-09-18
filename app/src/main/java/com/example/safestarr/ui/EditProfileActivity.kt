package com.example.safestarr.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.bumptech.glide.Glide
import com.example.safestarr.R
import com.example.safestarr.adapeters.AdapterGenderSp
import com.example.safestarr.dataModel.User
import com.example.safestarr.databinding.ActivityEditProfileBinding
import com.example.safestarr.dialogs.LoadingDialog
import com.example.safestarr.utils.SharedPref
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageException
import io.michaelrocks.libphonenumber.android.NumberParseException
import io.michaelrocks.libphonenumber.android.PhoneNumberUtil
import io.michaelrocks.libphonenumber.android.Phonenumber
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

class EditProfileActivity : AppCompatActivity() {

    private lateinit var binding: ActivityEditProfileBinding
    private lateinit var sp: SharedPref
    private lateinit var user: User
    private var imageUri: Uri? = null
    private val db = FirebaseFirestore.getInstance()
    private val storage = FirebaseStorage.getInstance()
    private lateinit var phoneUtil: PhoneNumberUtil
    private var isUsernameValid = true
    private val OPERATION_TIMEOUT = 60_000L // 60 seconds for image upload
    private val MAX_RETRIES = 2 // Retry upload up to 2 times

    private val imagePickerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK && result.data != null) {
            imageUri = result.data?.data
            binding.ivProfile.setImageURI(imageUri)
        }
    }

    private val locationLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK && result.data != null) {
            val selectedAddress = result.data?.getStringExtra("selected_address")
            val lat = result.data?.getDoubleExtra("lat", 0.0) ?: 0.0
            val lng = result.data?.getDoubleExtra("lng", 0.0) ?: 0.0

            binding.etAddress.setText(selectedAddress)
            user.lat_lng = com.google.firebase.firestore.GeoPoint(lat, lng)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()
        hideNavigationBar()

        binding = ActivityEditProfileBinding.inflate(layoutInflater)
        setContentView(binding.root)

        phoneUtil = PhoneNumberUtil.createInstance(this)
        sp = SharedPref(this)
        user = sp.getUserProfile() ?: User()

        setupViews()
        loadUserData()
        setupClickListeners()
    }

    private fun setupViews() {
        val adapter = AdapterGenderSp(this, getGenderOptions())
        binding.spGender.adapter = adapter
        binding.etEmail.isEnabled = false
    }

    private fun getGenderOptions(): List<String> {
        return listOf("Select Gender", "Male", "Female", "Other")
    }

    private fun loadUserData() {
        binding.etName.setText(user.name ?: "")
        binding.etUsername.setText(user.userName ?: "")
        binding.etEmail.setText(user.email ?: "")
        binding.etPhoneNumber.setText(user.phoneNo ?: "")
        binding.etAbout.setText(user.about ?: "")
        binding.etAddress.setText(user.address ?: "")

        val phoneCode = user.phoneCode?.replace("+", "")?.toIntOrNull() ?: 92
        binding.ccp.setCountryForPhoneCode(phoneCode)

        user.gender?.let { gender ->
            val position = (binding.spGender.adapter as AdapterGenderSp).getPosition(gender)
            if (position >= 0) {
                binding.spGender.setSelection(position)
            }
        }

        user.imageUrl?.let { imageUrl ->
            if (imageUrl.isNotEmpty()) {
                Glide.with(this)
                    .load(imageUrl)
                    .placeholder(R.drawable.ic_profile_place)
                    .error(R.drawable.ic_profile_place)
                    .into(binding.ivProfile)
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupClickListeners() {
        binding.ivAdd.setOnClickListener {
            val intent = Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
            imagePickerLauncher.launch(intent)
        }

        binding.etAddress.setOnClickListener {
            val intent = Intent(this, LocationPermissionActivity::class.java).apply {
                user.lat_lng?.let { geoPoint ->
                    putExtra("current_lat", geoPoint.latitude)
                    putExtra("current_lng", geoPoint.longitude)
                }
                putExtra("current_address", user.address)
            }
            locationLauncher.launch(intent)
        }

        binding.btnSave.setOnClickListener {
            if (!isNetworkAvailable()) {
                Toast.makeText(this, "No internet connection", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            CoroutineScope(Dispatchers.Main).launch {
                validateAndSaveProfile()
            }
        }

        binding.ivBack.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        binding.etUsername.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) {
                resetUsernameUI()
            } else if (binding.etUsername.text.toString().trim() != user.userName) {
                CoroutineScope(Dispatchers.Main).launch {
                    checkUsernameAvailability(binding.etUsername.text.toString().trim())
                }
            }
        }

        binding.etUsername.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                resetUsernameUI()
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun resetUsernameUI() {
        isUsernameValid = true
        binding.etUsername.setBackgroundResource(R.drawable.et_background)
        binding.etUsername.setCompoundDrawablesWithIntrinsicBounds(0, 0, 0, 0)
        binding.etUsername.setTextColor(resources.getColor(android.R.color.black))
    }

    private fun isNetworkAvailable(): Boolean {
        val connectivityManager = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
        val activeNetwork = connectivityManager.activeNetworkInfo
        return activeNetwork != null && activeNetwork.isConnected
    }

    private suspend fun checkUsernameAvailability(username: String): Boolean {
        if (!isNetworkAvailable()) {
            withContext(Dispatchers.Main) {
                isUsernameValid = false
                showError("No internet connection")
            }
            return false
        }

        val queryTask = withTimeoutOrNull(OPERATION_TIMEOUT) {
            try {
                val querySnapshot = db.collection("Users")
                    .whereEqualTo("userName", username)
                    .get()
                    .await()
                querySnapshot
            } catch (e: Exception) {
                null
            }
        }

        return withContext(Dispatchers.Main) {
            if (queryTask == null) {
                isUsernameValid = false
                showError("Failed to check username: Operation timed out")
                return@withContext false
            }

            if (!queryTask.isEmpty && username != user.userName) {
                isUsernameValid = false
                binding.etUsername.setBackgroundResource(R.drawable.wrong_background)
                binding.etUsername.setCompoundDrawablesWithIntrinsicBounds(0, 0, R.drawable.wrong, 0)
                binding.etUsername.setTextColor(resources.getColor(android.R.color.holo_red_dark))
                showError("Username already taken")
                false
            } else {
                isUsernameValid = true
                binding.etUsername.setBackgroundResource(R.drawable.et_background)
                binding.etUsername.setCompoundDrawablesWithIntrinsicBounds(0, 0, 0, 0)
                binding.etUsername.setTextColor(resources.getColor(android.R.color.black))
                true
            }
        }
    }

    private fun isValidPhoneNumber(phone: String, countryCode: String, countryIso: String): Boolean {
        return try {
            val fullNumber = "$countryCode$phone"
            val phoneNumber: Phonenumber.PhoneNumber = phoneUtil.parse(fullNumber, countryIso)
            phoneUtil.isValidNumberForRegion(phoneNumber, countryIso)
        } catch (e: NumberParseException) {
            false
        } catch (e: Exception) {
            false
        }
    }

    private suspend fun validateAndSaveProfile() {
        val name = binding.etName.text.toString().trim()
        val userName = binding.etUsername.text.toString().trim()
        val phone = binding.etPhoneNumber.text.toString().trim()
        val about = binding.etAbout.text.toString().trim()
        val address = binding.etAddress.text.toString().trim()
        val gender = binding.spGender.selectedItem?.toString() ?: ""
        val countryCode = binding.ccp.selectedCountryCodeWithPlus
        val countryIso = binding.ccp.selectedCountryNameCode

        if (name.isEmpty()) {
            showError("Please enter name")
            return
        }

        if (userName.isEmpty()) {
            showError("Please enter username")
            return
        }

        if (!isUsernameValid || !checkUsernameAvailability(userName) && userName != user.userName) {
            showError("Username already taken")
            return
        }

        if (phone.isEmpty()) {
            showError("Please enter phone number")
            return
        }

        if (!isValidPhoneNumber(phone, countryCode, countryIso)) {
            showError("Invalid phone number for selected country")
            return
        }

        if (gender.isEmpty() || gender == "Select Gender") {
            showError("Please select gender")
            return
        }

        if (about.isEmpty()) {
            showError("Please enter about")
            return
        }

        if (address.isEmpty()) {
            showError("Please enter address")
            return
        }

        user.apply {
            this.name = name
            this.userName = userName
            this.phoneNo = phone
            this.phoneCode = countryCode
            this.about = about
            this.address = address
            this.gender = gender
        }

        val dialog = LoadingDialog(this)
        dialog.show()

        if (imageUri != null) {
            uploadImageWithRetry(dialog)
        } else {
            saveProfileToFirestore(dialog)
        }
    }

    private suspend fun uploadImageWithRetry(dialog: LoadingDialog) {
        if (!isNetworkAvailable()) {
            withContext(Dispatchers.Main) {
                dialog.dismiss()
                showError("No internet connection")
            }
            return
        }

        user.uid?.let { uid ->
            var attempt = 0
            var success = false
            var imageUrl: String? = null
            val storageRef = storage.reference.child("profile_images/$uid.jpg")

            while (attempt <= MAX_RETRIES && !success) {
                attempt++
                Log.d(TAG, "Image upload attempt: $attempt")

                val uploadTask = withTimeoutOrNull(OPERATION_TIMEOUT) {
                    try {
                        storageRef.putFile(imageUri!!).await()
                        storageRef.downloadUrl.await().toString()
                    } catch (e: StorageException) {
                        Log.e(TAG, "Storage error (code ${e.errorCode}): ${e.message}", e)
                        null
                    } catch (e: Exception) {
                        Log.e(TAG, "Unexpected error during upload: ${e.message}", e)
                        null
                    }
                }

                if (uploadTask != null) {
                    imageUrl = uploadTask
                    success = true
                } else if (attempt <= MAX_RETRIES) {
                    Log.d(TAG, "Retrying image upload...")
                    withContext(Dispatchers.Main) {
                        Toast.makeText(this@EditProfileActivity, "Retrying image upload...", Toast.LENGTH_SHORT).show()
                    }
                }
            }

            withContext(Dispatchers.Main) {
                if (!success || imageUrl == null) {
                    dialog.dismiss()
                    showError("Failed to upload image after $MAX_RETRIES retries")
                    return@withContext
                }

                user.imageUrl = imageUrl
                saveProfileToFirestore(dialog)
            }
        } ?: run {
            withContext(Dispatchers.Main) {
                dialog.dismiss()
                showError("User ID not found")
            }
        }
    }

    private suspend fun saveProfileToFirestore(dialog: LoadingDialog) {
        user.uid?.let { uid ->
            val saveTask = withTimeoutOrNull(OPERATION_TIMEOUT) {
                try {
                    db.collection("Users")
                        .document(uid)
                        .set(user, SetOptions.merge())
                        .await()
                    true
                } catch (e: Exception) {
                    Log.e(TAG, "Firestore save failed: ${e.message}", e)
                    null
                }
            }

            withContext(Dispatchers.Main) {
                if (saveTask == null) {
                    dialog.dismiss()
                    showError("Failed to update profile: Operation timed out")
                    return@withContext
                }

                sp.saveUserProfile(user)
                dialog.dismiss()
                showSuccess("Profile updated successfully")
                startActivity(Intent(this@EditProfileActivity, DashboardActivity::class.java))
                finish()
            }
        } ?: run {
            withContext(Dispatchers.Main) {
                dialog.dismiss()
                showError("User ID not found")
            }
        }
    }

    private fun showError(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun showSuccess(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun hideNavigationBar() {
        window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                )
    }

    companion object {
        private const val TAG = "EditProfile"
    }
}