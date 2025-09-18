package com.example.safestarr.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.bumptech.glide.Glide
import com.example.safestarr.R
import com.example.safestarr.dataModel.Post
import com.example.safestarr.databinding.ActivityAddCommunityPostBinding
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.Timestamp
import java.util.UUID

class AddCommunityPostActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAddCommunityPostBinding
    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()
    private val storage = FirebaseStorage.getInstance()
    private var selectedImageUri: Uri? = null
    private var selectedLocation: String = ""
    private var selectedLat: Double = 0.0
    private var selectedLng: Double = 0.0

    private val imagePicker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            selectedImageUri = uri
            binding.addimageView.visibility = View.GONE
            binding.imageAdded.visibility = View.VISIBLE
            Glide.with(this).load(uri).into(binding.imagePost)
        }
    }

    private val locationPicker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            result.data?.let { data ->
                selectedLocation = data.getStringExtra("selected_address") ?: ""
                selectedLat = data.getDoubleExtra("latitude", 0.0)
                selectedLng = data.getDoubleExtra("longitude", 0.0)
                binding.etLocation.setText(selectedLocation)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAddCommunityPostBinding.inflate(layoutInflater)
        enableEdgeToEdge()
        setContentView(binding.root)
        hideNavigationBar()

        val userId = auth.currentUser?.uid
        if (userId == null) {
            Toast.makeText(this, "User not authenticated", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        db.collection("Users").document(userId).get()
            .addOnSuccessListener { document ->
                val name = document.getString("name") ?: "Unknown"
                val userImageUrl = document.getString("imageUrl")
                binding.name.text = name
                if (!userImageUrl.isNullOrEmpty()) {
                    Glide.with(this).load(userImageUrl).into(binding.ivProfile)
                } else {
                    Glide.with(this).load(R.drawable.picture).into(binding.ivProfile)
                }
            }
            .addOnFailureListener {
                Glide.with(this).load(R.drawable.picture).into(binding.ivProfile)
            }

        // Back button
        binding.backBtn.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        // Image selection
        binding.addimageView.setOnClickListener {
            imagePicker.launch("image/*")
        }

        binding.galleryIcon.setOnClickListener {
            imagePicker.launch("image/*")
        }

        binding.cancelPostImage.setOnClickListener {
            selectedImageUri = null
            binding.imageAdded.visibility = View.GONE
            binding.addimageView.visibility = View.VISIBLE
        }

        // Location selection
        binding.etLocation.setOnClickListener {
            val intent = Intent(this, MapsActivity::class.java)
            locationPicker.launch(intent)
        }

        // Publish post
        binding.btnPublish.setOnClickListener {
            publishPost()
        }
    }

    private fun publishPost() {
        val description = binding.etDescription.text.toString().trim()
        if (description.isEmpty()) {
            Toast.makeText(this, "Please enter a description", Toast.LENGTH_SHORT).show()
            return
        }

        if (selectedLocation.isEmpty()) {
            Toast.makeText(this, "Please select a location", Toast.LENGTH_SHORT).show()
            return
        }

        val userId = auth.currentUser?.uid ?: run {
            Toast.makeText(this, "User not authenticated", Toast.LENGTH_SHORT).show()
            return
        }

        // Show progress bar and disable button
        binding.progressbar.visibility = View.VISIBLE
        binding.btnPublish.isEnabled = false

        val postId = UUID.randomUUID().toString()

        if (selectedImageUri != null) {
            val imageRef = storage.reference.child("post_images/$postId.jpg")
            imageRef.putFile(selectedImageUri!!)
                .addOnSuccessListener {
                    imageRef.downloadUrl.addOnSuccessListener { uri ->
                        savePostToFirestore(postId, userId, description, uri.toString())
                    }
                }
                .addOnFailureListener {
                    binding.progressbar.visibility = View.GONE
                    binding.btnPublish.isEnabled = true
                    Toast.makeText(this, "Failed to publish post", Toast.LENGTH_SHORT).show()
                }
        } else {
            savePostToFirestore(postId, userId, description, null)
        }
    }

    private fun savePostToFirestore(postId: String, userId: String, description: String, imageUrl: String?) {
        db.collection("Users").document(userId).get()
            .addOnSuccessListener { document ->
                val name = document.getString("name") ?: "Unknown"
                val userImageUrl = document.getString("imageUrl")
                val post = Post(
                    postId = postId,
                    userId = userId,
                    userName = name,
                    userImageUrl = userImageUrl,
                    description = description,
                    imageUrl = imageUrl,
                    location = selectedLocation,
                    latitude = selectedLat,
                    longitude = selectedLng,
                    likeCount = 0,
                    disLikeCount = 0,
                    commentCount = 0,
                    likedBy = emptyList(),
                    disLikedBy = emptyList(),
                    timestamp = Timestamp.now()
                )

                db.collection("Posts").document(postId).set(
                    post.toMap() + mapOf("timestamp" to FieldValue.serverTimestamp())
                )
                    .addOnSuccessListener {
                        binding.progressbar.visibility = View.GONE
                        binding.btnPublish.isEnabled = true
                        Toast.makeText(this, "Post published successfully", Toast.LENGTH_SHORT).show()
                        startActivity(Intent(this, CommunityFeedActivity::class.java))
                        finish()
                    }
                    .addOnFailureListener {
                        binding.progressbar.visibility = View.GONE
                        binding.btnPublish.isEnabled = true
                        Toast.makeText(this, "Failed to publish post", Toast.LENGTH_SHORT).show()
                    }
            }
            .addOnFailureListener {
                binding.progressbar.visibility = View.GONE
                binding.btnPublish.isEnabled = true
                Toast.makeText(this, "Failed to publish post", Toast.LENGTH_SHORT).show()
            }
    }

    // Helper function to convert Post to Map and exclude timestamp
    private fun Post.toMap(): Map<String, Any?> {
        return mapOf(
            "postId" to postId,
            "userId" to userId,
            "userName" to userName,
            "userImageUrl" to userImageUrl,
            "description" to description,
            "imageUrl" to imageUrl,
            "location" to location,
            "latitude" to latitude,
            "longitude" to longitude,
            "likeCount" to likeCount,
            "disLikeCount" to disLikeCount,
            "commentCount" to commentCount,
            "likedBy" to likedBy,
            "disLikedBy" to disLikedBy,
            "comments" to comments
        )
    }

    private fun hideNavigationBar() {
        window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                        View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                )
    }
}