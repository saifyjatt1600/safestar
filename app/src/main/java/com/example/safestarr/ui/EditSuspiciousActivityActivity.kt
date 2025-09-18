/*
package com.example.safestarr.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.AdapterView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.safestarr.R
import com.example.safestarr.adapeters.ReportedLocationImageAdapter
import com.example.safestarr.adapeters.SpinnerCategoryAdapter
import com.example.safestarr.dataModel.MyUnsafeLocation
import com.example.safestarr.databinding.ActivityEditSuspiciosActivityBinding
import com.example.safestarr.utils.Functions
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.GeoPoint
import com.google.firebase.firestore.ktx.firestore
import com.google.firebase.ktx.Firebase
import com.google.firebase.storage.FirebaseStorage
import java.util.UUID

class EditSuspiciousActivityActivity : AppCompatActivity() {
    private lateinit var binding: ActivityEditSuspiciosActivityBinding
    private lateinit var imageAdapter: ReportedLocationImageAdapter
    private val imageUriList = mutableListOf<Uri>()
    private val imageUrlList = mutableListOf<String>()
    private var selectedGeoPoint: GeoPoint? = null
    private var selectedAddress: String = ""
    private var isLocationSelected: Boolean = false
    private var isUpdating: Boolean = false
    private lateinit var unsafeLocation: MyUnsafeLocation
    private val MAX_IMAGES = 10

    private val db = Firebase.firestore
    private val unsafeLocationsRef = db.collection("unsafeLocations")
    private val storage = FirebaseStorage.getInstance().reference

    // Mapping from spinner categories to Firestore category names
    private val categoryMapping = mapOf(
        "Racial Discrimination" to "Racially Discriminatory Area",
        "High Violent Crime" to "High Violent Crime",
        "Car Jacking" to "Car Jacking",
        "Historical Sundown Town" to "Historical Sundown Towns",
        "High Crime Area" to "High Crime Areas",
        "Kidnapping" to "Kidnappings",
        "High Car Theft" to "High Car Theft Area",
        "Sexual Assault" to "Registered Sex Offenders"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityEditSuspiciosActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)

        unsafeLocation = intent.getParcelableExtra<MyUnsafeLocation>("activity") ?: run {
            Toast.makeText(this, "No activity selected", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        setupViews()
        hideNavigationBar()
        populateFields()
        setupListeners()
    }

    private fun setupViews() {
        setupRecyclerView()
        setupSpinner()
    }

    private fun setupRecyclerView() {
        imageAdapter = ReportedLocationImageAdapter(mutableListOf()) { position ->
            if (position < imageUriList.size) {
                imageUriList.removeAt(position)
            } else {
                val urlPosition = position - imageUriList.size
                val removedUrl = imageUrlList.removeAt(urlPosition)
                deleteImageFromStorage(removedUrl)
            }
            updateImageAdapter()
        }

        binding.rvAddImage.apply {
            layoutManager = LinearLayoutManager(this@EditSuspiciousActivityActivity, LinearLayoutManager.HORIZONTAL, false)
            setHasFixedSize(true)
            adapter = imageAdapter
        }
    }

    private fun setupSpinner() {
        val spinner = binding.spCategory
        val items = resources.getStringArray(R.array.Categories).toMutableList()
        val adapter = SpinnerCategoryAdapter(this, items)

        spinner.adapter = adapter
        spinner.setSelection(0)

        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>, view: View?, position: Int, id: Long) {
                if (position != 0) {
                    adapter.setSelectedPosition(position)
                }
            }

            override fun onNothingSelected(parent: AdapterView<*>) {}
        }
    }

    private fun populateFields() {
        with(binding) {
            etTitle.setText(unsafeLocation.title)
            etDescription.setText(unsafeLocation.description)
            etAddress.setText(unsafeLocation.address)

            // Map Firestore category back to spinner category
            val reverseCategoryMapping = categoryMapping.entries.associate { it.value to it.key }
            val spinnerCategory = reverseCategoryMapping[unsafeLocation.category] ?: unsafeLocation.category
            val categories = resources.getStringArray(R.array.Categories)
            val categoryIndex = categories.indexOf(spinnerCategory)
            if (categoryIndex >= 0) {
                spCategory.setSelection(categoryIndex)
            }

            selectedGeoPoint = unsafeLocation.geoPoint
            selectedAddress = unsafeLocation.address
            isLocationSelected = selectedGeoPoint != null

            imageUrlList.addAll(unsafeLocation.imageURLs)
            updateImageAdapter()
        }
    }

    private fun setupListeners() {
        binding.addMore.setOnClickListener {
            val totalImages = imageUriList.size + imageUrlList.size
            if (totalImages >= MAX_IMAGES) {
                Toast.makeText(this, "Maximum $MAX_IMAGES images allowed", Toast.LENGTH_SHORT).show()
            } else {
                val intent = Intent(this, GalleryActivity::class.java).apply {
                    putParcelableArrayListExtra("selected_images", ArrayList(imageUriList))
                    putStringArrayListExtra("firebase_images", ArrayList(imageUrlList))
                }
                selectImages.launch(intent)
            }
        }

        binding.etAddress.setOnClickListener {
            pickLocationFromMap()
        }

        binding.btnPublish.setOnClickListener {
            validateAndUpdate()
        }
        binding.close.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }
    }

    private val selectImages = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            result.data?.let { data ->
                val selectedUris = data.getParcelableArrayListExtra<Uri>("selected_images") ?: emptyList()
                val totalImages = imageUrlList.size + selectedUris.size
                val remainingSlots = MAX_IMAGES - imageUrlList.size
                if (totalImages > MAX_IMAGES) {
                    Toast.makeText(this, "Cannot select more than $remainingSlots images. Only $remainingSlots added.", Toast.LENGTH_LONG).show()
                }
                imageUriList.clear()
                imageUriList.addAll(selectedUris.take(remainingSlots))
                updateImageAdapter()
            }
        } else {
            Toast.makeText(this, "Image selection canceled", Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateImageAdapter() {
        val combinedList = mutableListOf<String>().apply {
            addAll(imageUriList.map { it.toString() })
            addAll(imageUrlList)
        }
        imageAdapter.updateList(combinedList)
        imageAdapter.notifyDataSetChanged()
    }

    private fun pickLocationFromMap() {
        Intent(this, MapsActivity::class.java).apply {
            if (isLocationSelected && selectedGeoPoint != null) {
                putExtra("current_lat", selectedGeoPoint!!.latitude)
                putExtra("current_lng", selectedGeoPoint!!.longitude)
            }
            mapPickerLauncher.launch(this)
        }
    }

    private val mapPickerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            result.data?.let { data ->
                val latitude = data.getDoubleExtra("latitude", 0.0)
                val longitude = data.getDoubleExtra("longitude", 0.0)
                selectedGeoPoint = GeoPoint(latitude, longitude)
                selectedAddress = data.getStringExtra("selected_address") ?: "Selected Location"
                isLocationSelected = true
                binding.etAddress.setText(selectedAddress)
                binding.etAddress.error = null
            }
        }
    }

    private fun validateAndUpdate() {
        if (isUpdating) return
        if (!validateInputs()) return

        isUpdating = true
        Functions.loadingDialog(true, this)

        if (imageUriList.isNotEmpty()) {
            uploadImagesToFirebase()
        } else {
            updateSuspiciousActivity()
        }
    }

    private fun validateInputs(): Boolean {
        var isValid = true

        with(binding) {
            if (etTitle.text.isNullOrEmpty()) {
                etTitle.error = "Title is required"
                isValid = false
            }
            if (spCategory.selectedItemPosition == 0) {
                Toast.makeText(this@EditSuspiciousActivityActivity, "Please select a category", Toast.LENGTH_SHORT).show()
                isValid = false
            }
            if (etAddress.text.isNullOrEmpty()) {
                Toast.makeText(this@EditSuspiciousActivityActivity, "Please select address first", Toast.LENGTH_SHORT).show()
                isValid = false
            }
            if (etDescription.text.isNullOrEmpty()) {
                etDescription.error = "Description is required"
                isValid = false
            }
            if (imageUriList.isEmpty() && imageUrlList.isEmpty()) {
                Toast.makeText(this@EditSuspiciousActivityActivity, "Please add at least one image", Toast.LENGTH_SHORT).show()
                isValid = false
            }
        }

        return isValid
    }

    private fun uploadImagesToFirebase() {
        val totalImages = imageUriList.size
        var uploadedCount = 0

        imageUriList.forEach { uri ->
            val fileName = "unsafe_locations/${UUID.randomUUID()}.jpg"
            storage.child(fileName).putFile(uri)
                .addOnSuccessListener { task ->
                    task.storage.downloadUrl.addOnSuccessListener { url ->
                        imageUrlList.add(url.toString())
                        uploadedCount++

                        if (uploadedCount == totalImages) {
                            updateSuspiciousActivity()
                        }
                    }.addOnFailureListener {
                        Functions.loadingDialog(false, this)
                        Toast.makeText(this, "Failed to get image URL", Toast.LENGTH_SHORT).show()
                        isUpdating = false
                    }
                }
                .addOnFailureListener {
                    Functions.loadingDialog(false, this)
                    Toast.makeText(this, "Image upload failed", Toast.LENGTH_SHORT).show()
                    isUpdating = false
                }
        }
    }

    private fun updateSuspiciousActivity() {
        val selectedCategory = binding.spCategory.selectedItem.toString()
        val mappedCategory = categoryMapping[selectedCategory] ?: selectedCategory

        val updatedActivity = MyUnsafeLocation(
            id = unsafeLocation.id,
            title = binding.etTitle.text.toString().trim(),
            address = selectedAddress,
            category = mappedCategory,
            description = binding.etDescription.text.toString().trim(),
            imageURLs = imageUrlList,
            uid = FirebaseAuth.getInstance().currentUser?.uid ?: "",
            status = "pending",
            geoPoint = selectedGeoPoint,
            categoryImage = unsafeLocation.categoryImage,
            distance = unsafeLocation.distance,
            rating = unsafeLocation.rating,
            timestamp = Timestamp.now(),
            type = "suspiciousActivity",
            placeId = unsafeLocation.placeId
        )

        unsafeLocationsRef.document(updatedActivity.id)
            .set(updatedActivity)
            .addOnSuccessListener {
                Functions.loadingDialog(false, this)
                Toast.makeText(this, "Activity updated successfully", Toast.LENGTH_SHORT).show()
                isUpdating = false
                finish()
            }
            .addOnFailureListener { e ->
                Functions.loadingDialog(false, this)
                Toast.makeText(this, "Failed to update: ${e.message}", Toast.LENGTH_SHORT).show()
                isUpdating = false
            }
    }

    private fun deleteImageFromStorage(imageUrl: String) {
        try {
            val storageRef = FirebaseStorage.getInstance().getReferenceFromUrl(imageUrl)
            storageRef.delete()
                .addOnSuccessListener {
                    Log.d("Storage", "Image deleted: $imageUrl")
                }
                .addOnFailureListener { e ->
                    Log.e("Storage", "Failed to delete image: ${e.message}")
                }
        } catch (e: Exception) {
            Log.e("Storage", "Invalid image URL: $imageUrl, error: ${e.message}")
        }
    }

    private fun hideNavigationBar() {
        window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                )
    }
}*/




package com.example.safestarr.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.AdapterView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.safestarr.adapeters.ReportedLocationImageAdapter
import com.example.safestarr.adapeters.SpinnerCategoryAdapter
import com.example.safestarr.dataModel.Concern
import com.example.safestarr.dataModel.MyUnsafeLocation
import com.example.safestarr.databinding.ActivityEditSuspiciosActivityBinding
import com.example.safestarr.dialogs.LoadingDialog
import com.example.safestarr.utils.Functions
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.GeoPoint
import com.google.firebase.firestore.ktx.firestore
import com.google.firebase.ktx.Firebase
import com.google.firebase.storage.FirebaseStorage
import java.util.UUID

class EditSuspiciousActivityActivity : AppCompatActivity() {
    private lateinit var binding: ActivityEditSuspiciosActivityBinding
    private lateinit var imageAdapter: ReportedLocationImageAdapter
    private lateinit var loadingDialog: LoadingDialog
    private val imageUriList = mutableListOf<Uri>()
    private val imageUrlList = mutableListOf<String>()
    private var selectedGeoPoint: GeoPoint? = null
    private var selectedAddress: String = ""
    private var isLocationSelected: Boolean = false
    private var isUpdating: Boolean = false
    private lateinit var unsafeLocation: MyUnsafeLocation
    private val MAX_IMAGES = 10
    private val categoriesList = mutableListOf<String>()

    private val db = Firebase.firestore
    private val unsafeLocationsRef = db.collection("unsafeLocations")
    private val storage = FirebaseStorage.getInstance().reference

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityEditSuspiciosActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
        loadingDialog = LoadingDialog(this, "Loading Categories...")

        unsafeLocation = intent.getParcelableExtra<MyUnsafeLocation>("activity") ?: run {
            Toast.makeText(this, "No activity selected", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        setupRecyclerView()
        hideNavigationBar()
        populateFields()
        setupListeners()
        fetchCategoriesFromFirestore()
    }

    private fun fetchCategoriesFromFirestore() {
        loadingDialog.show()

        db.collection("concerns")
            .get()
            .addOnSuccessListener { documents ->
                categoriesList.clear()
                categoriesList.add("Select Category") // Add default placeholder
                for (document in documents) {
                    val concern = document.toObject(Concern::class.java)
                    if (concern.title.isNotEmpty()) {
                        categoriesList.add(concern.title)
                    }
                }

                if (categoriesList.size <= 1) { // Only "Select Category" is present
                    loadingDialog.dismiss()
                    Toast.makeText(this, "No categories found in database", Toast.LENGTH_SHORT).show()
                } else {
                    setupSpinner()
                    // Set the spinner to the existing category
                    val categoryIndex = categoriesList.indexOf(unsafeLocation.category)
                    if (categoryIndex >= 0) {
                        binding.spCategory.setSelection(categoryIndex)
                    }
                    loadingDialog.dismiss()
                }
            }
            .addOnFailureListener { exception ->
                loadingDialog.dismiss()
                Log.e("EditSuspiciousActivityActivity", "Error fetching categories: ", exception)
                Toast.makeText(this, "Failed to load categories: ${exception.message}", Toast.LENGTH_SHORT).show()
            }
    }

    private fun setupRecyclerView() {
        imageAdapter = ReportedLocationImageAdapter(mutableListOf()) { position ->
            if (position < imageUriList.size) {
                imageUriList.removeAt(position)
            } else {
                val urlPosition = position - imageUriList.size
                val removedUrl = imageUrlList.removeAt(urlPosition)
                deleteImageFromStorage(removedUrl)
            }
            updateImageAdapter()
        }

        binding.rvAddImage.apply {
            layoutManager = LinearLayoutManager(this@EditSuspiciousActivityActivity, LinearLayoutManager.HORIZONTAL, false)
            setHasFixedSize(true)
            adapter = imageAdapter
        }
    }

    private fun setupSpinner() {
        val spinner = binding.spCategory
        val adapter = SpinnerCategoryAdapter(this, categoriesList)

        spinner.adapter = adapter
        spinner.setSelection(0)

        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>, view: View?, position: Int, id: Long) {
                if (position != 0) {
                    adapter.setSelectedPosition(position)
                }
            }

            override fun onNothingSelected(parent: AdapterView<*>) {}
        }
    }

    private fun populateFields() {
        with(binding) {
            etTitle.setText(unsafeLocation.title)
            etDescription.setText(unsafeLocation.description)
            etAddress.setText(unsafeLocation.address)

            selectedGeoPoint = unsafeLocation.geoPoint
            selectedAddress = unsafeLocation.address
            isLocationSelected = selectedGeoPoint != null

            imageUrlList.addAll(unsafeLocation.imageURLs)
            updateImageAdapter()
        }
    }

    private fun setupListeners() {
        binding.addMore.setOnClickListener {
            val totalImages = imageUriList.size + imageUrlList.size
            if (totalImages >= MAX_IMAGES) {
                Toast.makeText(this, "Maximum $MAX_IMAGES images allowed", Toast.LENGTH_SHORT).show()
            } else {
                val intent = Intent(this, GalleryActivity::class.java).apply {
                    putParcelableArrayListExtra("selected_images", ArrayList(imageUriList))
                    putStringArrayListExtra("firebase_images", ArrayList(imageUrlList))
                }
                selectImages.launch(intent)
            }
        }

        binding.etAddress.setOnClickListener {
            pickLocationFromMap()
        }

        binding.btnPublish.setOnClickListener {
            validateAndUpdate()
        }
        binding.close.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }
    }

    private val selectImages = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            result.data?.let { data ->
                val selectedUris = data.getParcelableArrayListExtra<Uri>("selected_images") ?: emptyList()
                val totalImages = imageUrlList.size + selectedUris.size
                val remainingSlots = MAX_IMAGES - imageUrlList.size
                if (totalImages > MAX_IMAGES) {
                    Toast.makeText(this, "Cannot select more than $remainingSlots images. Only $remainingSlots added.", Toast.LENGTH_LONG).show()
                }
                imageUriList.clear()
                imageUriList.addAll(selectedUris.take(remainingSlots))
                updateImageAdapter()
            }
        } else {
            Toast.makeText(this, "Image selection canceled", Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateImageAdapter() {
        val combinedList = mutableListOf<String>().apply {
            addAll(imageUriList.map { it.toString() })
            addAll(imageUrlList)
        }
        imageAdapter.updateList(combinedList)
        imageAdapter.notifyDataSetChanged()
    }

    private fun pickLocationFromMap() {
        Intent(this, MapsActivity::class.java).apply {
            if (isLocationSelected && selectedGeoPoint != null) {
                putExtra("current_lat", selectedGeoPoint!!.latitude)
                putExtra("current_lng", selectedGeoPoint!!.longitude)
            }
            mapPickerLauncher.launch(this)
        }
    }

    private val mapPickerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            result.data?.let { data ->
                val latitude = data.getDoubleExtra("latitude", 0.0)
                val longitude = data.getDoubleExtra("longitude", 0.0)
                selectedGeoPoint = GeoPoint(latitude, longitude)
                selectedAddress = data.getStringExtra("selected_address") ?: "Selected Location"
                isLocationSelected = true
                binding.etAddress.setText(selectedAddress)
                binding.etAddress.error = null
            }
        }
    }

    private fun validateAndUpdate() {
        if (isUpdating) return
        if (!validateInputs()) return

        isUpdating = true
        Functions.loadingDialog(true, this)

        if (imageUriList.isNotEmpty()) {
            uploadImagesToFirebase()
        } else {
            updateSuspiciousActivity()
        }
    }

    private fun validateInputs(): Boolean {
        var isValid = true

        with(binding) {
            if (etTitle.text.isNullOrEmpty()) {
                etTitle.error = "Title is required"
                isValid = false
            }
            if (spCategory.selectedItemPosition == 0) {
                Toast.makeText(this@EditSuspiciousActivityActivity, "Please select a category", Toast.LENGTH_SHORT).show()
                isValid = false
            }
            if (etAddress.text.isNullOrEmpty()) {
                Toast.makeText(this@EditSuspiciousActivityActivity, "Please select address first", Toast.LENGTH_SHORT).show()
                isValid = false
            }
            if (etDescription.text.isNullOrEmpty()) {
                etDescription.error = "Description is required"
                isValid = false
            }
            if (imageUriList.isEmpty() && imageUrlList.isEmpty()) {
                Toast.makeText(this@EditSuspiciousActivityActivity, "Please add at least one image", Toast.LENGTH_SHORT).show()
                isValid = false
            }
        }

        return isValid
    }

    private fun uploadImagesToFirebase() {
        val totalImages = imageUriList.size
        var uploadedCount = 0

        imageUriList.forEach { uri ->
            val fileName = "unsafe_locations/${UUID.randomUUID()}.jpg"
            storage.child(fileName).putFile(uri)
                .addOnSuccessListener { task ->
                    task.storage.downloadUrl.addOnSuccessListener { url ->
                        imageUrlList.add(url.toString())
                        uploadedCount++

                        if (uploadedCount == totalImages) {
                            updateSuspiciousActivity()
                        }
                    }.addOnFailureListener {
                        Functions.loadingDialog(false, this)
                        Toast.makeText(this, "Failed to get image URL", Toast.LENGTH_SHORT).show()
                        isUpdating = false
                    }
                }
                .addOnFailureListener {
                    Functions.loadingDialog(false, this)
                    Toast.makeText(this, "Image upload failed", Toast.LENGTH_SHORT).show()
                    isUpdating = false
                }
        }
    }

    private fun updateSuspiciousActivity() {
        val selectedCategory = binding.spCategory.selectedItem.toString()

        val updatedActivity = MyUnsafeLocation(
            id = unsafeLocation.id,
            title = binding.etTitle.text.toString().trim(),
            address = selectedAddress,
            category = selectedCategory,
            description = binding.etDescription.text.toString().trim(),
            imageURLs = imageUrlList,
            uid = FirebaseAuth.getInstance().currentUser?.uid ?: "",
            status = "pending",
            geoPoint = selectedGeoPoint,
            categoryImage = unsafeLocation.categoryImage,
            distance = unsafeLocation.distance,
            rating = unsafeLocation.rating,
            timestamp = Timestamp.now(),
            type = "suspiciousActivity",
            placeId = unsafeLocation.placeId
        )

        unsafeLocationsRef.document(updatedActivity.id)
            .set(updatedActivity)
            .addOnSuccessListener {
                Functions.loadingDialog(false, this)
                Toast.makeText(this, "Activity updated successfully", Toast.LENGTH_SHORT).show()
                isUpdating = false
                finish()
            }
            .addOnFailureListener { e ->
                Functions.loadingDialog(false, this)
                Toast.makeText(this, "Failed to update: ${e.message}", Toast.LENGTH_SHORT).show()
                isUpdating = false
            }
    }

    private fun deleteImageFromStorage(imageUrl: String) {
        try {
            val storageRef = FirebaseStorage.getInstance().getReferenceFromUrl(imageUrl)
            storageRef.delete()
                .addOnSuccessListener {
                    Log.d("Storage", "Image deleted: $imageUrl")
                }
                .addOnFailureListener { e ->
                    Log.e("Storage", "Failed to delete image: ${e.message}")
                }
        } catch (e: Exception) {
            Log.e("Storage", "Invalid image URL: $imageUrl, error: ${e.message}")
        }
    }

    private fun hideNavigationBar() {
        window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                )
    }
}