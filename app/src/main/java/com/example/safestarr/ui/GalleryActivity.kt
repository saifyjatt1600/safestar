package com.example.safestarr.ui

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.GridLayoutManager
import com.example.safestarr.adapeters.GalleryImageAdapter
import com.example.safestarr.databinding.ActivityGalleryBinding

class GalleryActivity : AppCompatActivity() {
    private lateinit var binding: ActivityGalleryBinding
    private lateinit var imageAdapter: GalleryImageAdapter
    private val imageUriList = mutableListOf<Uri>()
    private val selectedImageUris = mutableListOf<Uri>()
    private val MAX_IMAGES = 10

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        hideNavigationBar()

        binding = ActivityGalleryBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Retrieve previously selected images from intent, if any
        intent.getParcelableArrayListExtra<Uri>("selected_images")?.let { previouslySelected ->
            selectedImageUris.clear()
            selectedImageUris.addAll(previouslySelected)
            Log.d("GalleryActivity", "Previously selected images: ${selectedImageUris.size}")
        }

        setupRecyclerView()
        checkPermissionAndLoadImages()
        setupListeners()
        updateUI()
    }

    private fun setupRecyclerView() {
        imageAdapter = GalleryImageAdapter(
            imageUriList,
            selectedImageUris,
            MAX_IMAGES,
            onImageSelected = { uri, isSelected ->
                handleImageSelection(uri, isSelected)
            }
        )

        binding.rvGallery.apply {
            layoutManager = GridLayoutManager(this@GalleryActivity, 3)
            setHasFixedSize(true)
            adapter = imageAdapter
        }

        // Refresh adapter to ensure previously selected images are checked
        imageAdapter.refreshSelection()
    }

    private fun handleImageSelection(uri: Uri, isSelected: Boolean) {
        if (isSelected) {
            if (!selectedImageUris.contains(uri) && selectedImageUris.size < MAX_IMAGES) {
                selectedImageUris.add(uri)
                Log.d("GalleryActivity", "Image selected. Total: ${selectedImageUris.size}")
            } else if (selectedImageUris.size >= MAX_IMAGES) {
                Toast.makeText(this, "Maximum $MAX_IMAGES images allowed", Toast.LENGTH_SHORT).show()
            }
        } else {
            selectedImageUris.remove(uri)
            Log.d("GalleryActivity", "Image unselected. Total: ${selectedImageUris.size}")
        }
        imageAdapter.refreshSelection()
        updateUI()
    }

    private fun updateUI() {
        // Update button text to show selection count
        binding.btnDone.text = "Done (${selectedImageUris.size}/$MAX_IMAGES)"
        binding.btnDone.isEnabled = selectedImageUris.isNotEmpty()
    }

    private fun checkPermissionAndLoadImages() {
        val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            android.Manifest.permission.READ_MEDIA_IMAGES
        } else {
            android.Manifest.permission.READ_EXTERNAL_STORAGE
        }

        if (ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(permission), PERMISSION_REQUEST_CODE)
        } else {
            loadImagesFromGallery()
        }
    }

    private fun loadImagesFromGallery() {
        try {
            val projection = arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DATA,
                MediaStore.Images.Media.DATE_ADDED
            )

            val cursor = contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                "${MediaStore.Images.Media.DATE_ADDED} DESC"
            )

            cursor?.use {
                val idColumn = it.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                imageUriList.clear()

                while (it.moveToNext()) {
                    val id = it.getLong(idColumn)
                    val uri = Uri.withAppendedPath(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        id.toString()
                    )
                    imageUriList.add(uri)
                }
            }

            imageAdapter.notifyDataSetChanged()
            Log.d("GalleryActivity", "Images loaded: ${imageUriList.size}, Previously selected: ${selectedImageUris.size}")

        } catch (e: Exception) {
            Toast.makeText(this, "Error loading images: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)

        if (requestCode == PERMISSION_REQUEST_CODE) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                loadImagesFromGallery()
            } else {
                Toast.makeText(this, "Permission denied to access gallery", Toast.LENGTH_SHORT).show()
                finish()
            }
        }
    }

    private fun hideNavigationBar() {
        window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                )
    }

    private fun setupListeners() {
        binding.btnDone.setOnClickListener {
            if (selectedImageUris.isEmpty()) {
                Toast.makeText(this, "Please select at least one image", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val intent = Intent().apply {
                putParcelableArrayListExtra("selected_images", ArrayList(selectedImageUris))
            }
            setResult(RESULT_OK, intent)
            finish()
        }

        binding.btnCancel.setOnClickListener {
            setResult(RESULT_CANCELED)
            finish()
        }
    }

    companion object {
        private const val PERMISSION_REQUEST_CODE = 100
    }
}