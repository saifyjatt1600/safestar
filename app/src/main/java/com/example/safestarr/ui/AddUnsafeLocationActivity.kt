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
import com.example.safestarr.databinding.ActivityAddUnsafeLocationBinding
import com.example.safestarr.dialogs.LoadingDialog
import com.example.safestarr.utils.Functions
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.GeoPoint
import com.google.firebase.firestore.ktx.firestore
import com.google.firebase.ktx.Firebase
import com.google.firebase.storage.FirebaseStorage
import java.util.UUID

class AddUnsafeLocationActivity : AppCompatActivity() {
    private lateinit var binding: ActivityAddUnsafeLocationBinding
    private lateinit var imageAdapter: UnsafeImagesAdapter
    private lateinit var loadingDialog: LoadingDialog
    private val imageUriList = mutableListOf<Uri>()
    private val imageUrlList = mutableListOf<String>()
    private var selectedGeoPoint: GeoPoint? = null
    private var selectedAddress: String = ""
    private var isLocationSelected: Boolean = false
    private var isPublishing = false
    private val MAX_IMAGES = 10
    private val categoriesList = mutableListOf<String>()

    private val db = Firebase.firestore
    private val unsafeLocationsRef = db.collection("unsafeLocations")
    private val storage = FirebaseStorage.getInstance().reference

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityAddUnsafeLocationBinding.inflate(layoutInflater)
        setContentView(binding.root)
        loadingDialog = LoadingDialog(this, "Loading Categories...")

        setupRecyclerView()
        hideNavigationBar()
        setupListeners()
        fetchCategoriesFromFirestore()
    }

    private fun fetchCategoriesFromFirestore() {
        loadingDialog.show()

        db.collection("concerns")
            .get()
            .addOnSuccessListener { documents ->
                categoriesList.clear()
                categoriesList.add("Select Category")
                for (document in documents) {
                    val concern = document.toObject(Concern::class.java)
                    if (concern.title.isNotEmpty()) {
                        categoriesList.add(concern.title)
                    }
                }

                if (categoriesList.size <= 1) {
                    loadingDialog.dismiss()
                    Toast.makeText(this, "No categories found in database", Toast.LENGTH_SHORT).show()
                } else {
                    setupSpinner()
                    loadingDialog.dismiss()
                }
            }
            .addOnFailureListener { exception ->
                loadingDialog.dismiss()
                Log.e("AddUnsafeLocationActivity", "Error fetching categories: ", exception)
                Toast.makeText(this, "Failed to load categories: ${exception.message}", Toast.LENGTH_SHORT).show()
            }
    }

    private fun setupRecyclerView() {
        imageAdapter = UnsafeImagesAdapter(imageUriList.map { it.toString() }.toMutableList()) { position ->
            imageUriList.removeAt(position)
            imageAdapter.notifyItemRemoved(position)
            imageAdapter.notifyItemRangeChanged(position, imageUriList.size)
        }

        binding.rvAddImage.apply {
            layoutManager = LinearLayoutManager(this@AddUnsafeLocationActivity, LinearLayoutManager.HORIZONTAL, false)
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

    private fun setupListeners() {
        binding.addMore.setOnClickListener {
            if (imageUriList.size >= MAX_IMAGES) {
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
            validateAndPublish()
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
                val remainingSlots = MAX_IMAGES - imageUriList.size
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
        imageAdapter.updateList(imageUriList.map { it.toString() }.toMutableList())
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
            Log.w("AddUnsafeLocation", "Map picker canceled or failed, resultCode: ${result.resultCode}")
            Toast.makeText(this, "Location selection canceled", Toast.LENGTH_SHORT).show()
        }
    }

    private fun validateAndPublish() {
        if (isPublishing) return
        if (!validateInputs()) return

        isPublishing = true
        Functions.loadingDialog(true, this)

        if (imageUriList.isNotEmpty()) {
            uploadImagesToFirebase()
        } else {
            saveUnsafeLocation()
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
                Toast.makeText(this@AddUnsafeLocationActivity, "Please select a category", Toast.LENGTH_SHORT).show()
                isValid = false
            }
            if (etAddress.text.isNullOrEmpty()) {
                Toast.makeText(this@AddUnsafeLocationActivity, "Please select address first", Toast.LENGTH_SHORT).show()
                isValid = false
            }
            if (etDescription.text.isNullOrEmpty()) {
                etDescription.error = "Description is required"
                isValid = false
            }
            if (imageUriList.isEmpty()) {
                Toast.makeText(this@AddUnsafeLocationActivity, "Please add at least one image", Toast.LENGTH_SHORT).show()
                isValid = false
            }
            if (selectedGeoPoint == null) {
                Log.w("AddUnsafeLocation", "Invalid coordinates detected: geoPoint=$selectedGeoPoint, Address=$selectedAddress")
                Toast.makeText(this@AddUnsafeLocationActivity, "Invalid coordinates. Please select a valid location.", Toast.LENGTH_LONG).show()
                isValid = false
            }
        }

        return isValid
    }

    private fun uploadImagesToFirebase() {
        val totalImages = imageUriList.size
        var uploadedCount = 0

        imageUrlList.clear()

        imageUriList.forEach { uri ->
            val fileName = "unsafe_locations/${UUID.randomUUID()}.jpg"
            storage.child(fileName).putFile(uri)
                .addOnSuccessListener { task ->
                    task.storage.downloadUrl.addOnSuccessListener { url ->
                        imageUrlList.add(url.toString())
                        uploadedCount++

                        if (uploadedCount == totalImages) {
                            saveUnsafeLocation()
                        }
                    }.addOnFailureListener {
                        Functions.loadingDialog(false, this)
                        Toast.makeText(this, "Failed to get image URL", Toast.LENGTH_SHORT).show()
                        isPublishing = false
                    }
                }
                .addOnFailureListener {
                    Functions.loadingDialog(false, this)
                    Toast.makeText(this, "Image upload failed", Toast.LENGTH_SHORT).show()
                    isPublishing = false
                }
        }
    }

    private fun saveUnsafeLocation() {
        val selectedCategory = binding.spCategory.selectedItem.toString()

        val location = MyUnsafeLocation(
            id = unsafeLocationsRef.document().id,
            title = binding.etTitle.text.toString().trim(),
            address = selectedAddress,
            category = selectedCategory,
            description = binding.etDescription.text.toString().trim(),
            imageURLs = imageUrlList,
            uid = FirebaseAuth.getInstance().currentUser?.uid ?: "",
            status = "approved",
            geoPoint = selectedGeoPoint,
            categoryImage = "",
            distance = "",
            rating = 0,
            timestamp = Timestamp.now(),
            type = "unSafeLocation"
        )

        Log.d("AddUnsafeLocation", "Saving location: $location")

        unsafeLocationsRef.document(location.id)
            .set(location)
            .addOnSuccessListener {
                Functions.loadingDialog(false, this)
                Toast.makeText(this, "Location reported successfully", Toast.LENGTH_SHORT).show()
                isPublishing = false
                finish()
            }
            .addOnFailureListener { e ->
                Functions.loadingDialog(false, this)
                Toast.makeText(this, "Failed to save: ${e.message}", Toast.LENGTH_SHORT).show()
                isPublishing = false
            }
    }

    private fun hideNavigationBar() {
        window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                )
    }
}


