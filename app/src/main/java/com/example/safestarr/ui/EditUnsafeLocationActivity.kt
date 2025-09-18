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
import com.example.safestarr.adapeters.SpinnerCategoryAdapter
import com.example.safestarr.adapeters.UnsafeImagesAdapter
import com.example.safestarr.dataModel.Concern
import com.example.safestarr.dataModel.MyUnsafeLocation
import com.example.safestarr.databinding.ActivityEditUnsafeLocationBinding
import com.example.safestarr.dialogs.LoadingDialog
import com.example.safestarr.utils.Functions
import com.google.firebase.firestore.GeoPoint
import com.google.firebase.firestore.ktx.firestore
import com.google.firebase.ktx.Firebase
import com.google.firebase.storage.FirebaseStorage
import java.util.UUID

class EditUnsafeLocationActivity : AppCompatActivity() {
    private lateinit var binding: ActivityEditUnsafeLocationBinding
    private lateinit var imageAdapter: UnsafeImagesAdapter
    private lateinit var loadingDialog: LoadingDialog
    private val imageUriList = mutableListOf<Uri>()
    private val imageUrlList = mutableListOf<String>()
    private var selectedGeoPoint: GeoPoint? = null
    private var selectedAddress: String = ""
    private var isLocationSelected: Boolean = false
    private var isUpdating = false
    private lateinit var unsafeLocation: MyUnsafeLocation
    private val MAX_IMAGES = 10
    private val categoriesList = mutableListOf<String>()

    private val db = Firebase.firestore
    private val unsafeLocationsRef = db.collection("unsafeLocations")
    private val storage = FirebaseStorage.getInstance().reference

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityEditUnsafeLocationBinding.inflate(layoutInflater)
        setContentView(binding.root)
        loadingDialog = LoadingDialog(this, "Loading Categories...")

        unsafeLocation = intent.getParcelableExtra<MyUnsafeLocation>("location") ?: run {
            Toast.makeText(this, "No location selected", Toast.LENGTH_SHORT).show()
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
                Log.e("EditUnsafeLocationActivity", "Error fetching categories: ", exception)
                Toast.makeText(this, "Failed to load categories: ${exception.message}", Toast.LENGTH_SHORT).show()
            }
    }

    private fun setupRecyclerView() {
        imageAdapter = UnsafeImagesAdapter(mutableListOf()) { position ->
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
            layoutManager = LinearLayoutManager(this@EditUnsafeLocationActivity, LinearLayoutManager.HORIZONTAL, false)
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
            isLocationSelected = true

            imageUrlList.addAll(unsafeLocation.imageURLs)
            updateImageAdapter()
        }
    }

    private fun setupListeners() {
        binding.addMore.setOnClickListener {
            if (imageUriList.size + imageUrlList.size >= MAX_IMAGES) {
                Toast.makeText(this, "Maximum $MAX_IMAGES images allowed", Toast.LENGTH_SHORT).show()
            } else {
                val intent = Intent(this, GalleryActivity::class.java).apply {
                    putParcelableArrayListExtra("selected_images", ArrayList(imageUriList))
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
                val remainingSlots = MAX_IMAGES - (imageUriList.size + imageUrlList.size)
                if (selectedUris.size > remainingSlots) {
                    Toast.makeText(this, "Cannot select more than $remainingSlots images. Only $remainingSlots added.", Toast.LENGTH_LONG).show()
                }
                selectedUris.take(remainingSlots).let { selected ->
                    imageUriList.addAll(selected)
                    updateImageAdapter()
                }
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
                val latitude = data.getDoubleExtra("latitude", 0.0).also {
                    Log.d("Location", "Latitude: $it")
                }
                val longitude = data.getDoubleExtra("longitude", 0.0).also {
                    Log.d("Location", "Longitude: $it")
                }
                selectedGeoPoint = GeoPoint(latitude, longitude)
                selectedAddress = data.getStringExtra("selected_address") ?: "Selected Location".also {
                    Log.d("Location", "Address: $it")
                }
                isLocationSelected = true
                binding.etAddress.setText(selectedAddress)
                binding.etAddress.error = null
            }
        } else {
            Log.w("EditUnsafeLocation", "Map picker canceled or failed, resultCode: ${result.resultCode}")
            Toast.makeText(this, "Location selection canceled", Toast.LENGTH_SHORT).show()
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
            updateUnsafeLocation()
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
                Toast.makeText(this@EditUnsafeLocationActivity, "Please select a category", Toast.LENGTH_SHORT).show()
                isValid = false
            }
            if (etAddress.text.isNullOrEmpty()) {
                Toast.makeText(this@EditUnsafeLocationActivity, "Please select address first", Toast.LENGTH_SHORT).show()
                isValid = false
            }
            if (etDescription.text.isNullOrEmpty()) {
                etDescription.error = "Description is required"
                isValid = false
            }
            if (imageUriList.isEmpty() && imageUrlList.isEmpty()) {
                Toast.makeText(this@EditUnsafeLocationActivity, "Please add at least one image", Toast.LENGTH_SHORT).show()
                isValid = false
            }
            if (selectedGeoPoint == null) {
                Toast.makeText(this@EditUnsafeLocationActivity, "Invalid coordinates. Please select a valid location.", Toast.LENGTH_LONG).show()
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
                            updateUnsafeLocation()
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

    private fun updateUnsafeLocation() {
        val selectedCategory = binding.spCategory.selectedItem.toString()

        val updatedLocation = unsafeLocation.copy(
            title = binding.etTitle.text.toString().trim(),
            address = selectedAddress,
            category = selectedCategory,
            description = binding.etDescription.text.toString().trim(),
            imageURLs = imageUrlList,
            geoPoint = selectedGeoPoint,
            status = "pending"
        )

        unsafeLocationsRef.document(updatedLocation.id)
            .set(updatedLocation)
            .addOnSuccessListener {
                Functions.loadingDialog(false, this)
                Toast.makeText(this, "Location updated successfully", Toast.LENGTH_SHORT).show()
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