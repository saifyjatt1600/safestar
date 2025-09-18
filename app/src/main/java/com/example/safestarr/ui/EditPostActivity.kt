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
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage

class EditPostActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAddCommunityPostBinding
    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()
    private val storage = FirebaseStorage.getInstance()
    private var selectedImageUri: Uri? = null
    private var selectedLocation: String = ""
    private var selectedLat: Double = 0.0
    private var selectedLng: Double = 0.0
    private var existingImageUrl: String? = null
    private lateinit var postId: String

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

        // Get postId from intent
        postId = intent.getStringExtra("postId") ?: run {
            Toast.makeText(this, "Invalid post", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        // Fetch user and post data
        val userId = auth.currentUser?.uid
        if (userId == null) {
            Toast.makeText(this, "User not authenticated", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        // Fetch user profile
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

        // Fetch post data
        db.collection("Posts").document(postId).get()
            .addOnSuccessListener { document ->
                val post = document.toObject(Post::class.java)
                if (post == null || post.userId != userId) {
                    Toast.makeText(this, "Post not found or unauthorized", Toast.LENGTH_SHORT).show()
                    finish()
                    return@addOnSuccessListener
                }

                // Pre-populate UI
                binding.etDescription.setText(post.description)
                selectedLocation = post.location
                selectedLat = post.latitude
                selectedLng = post.longitude
                binding.etLocation.setText(post.location)
                existingImageUrl = post.imageUrl
                if (!post.imageUrl.isNullOrEmpty()) {
                    binding.addimageView.visibility = View.GONE
                    binding.imageAdded.visibility = View.VISIBLE
                    Glide.with(this).load(post.imageUrl).into(binding.imagePost)
                } else {
                    binding.addimageView.visibility = View.VISIBLE
                    binding.imageAdded.visibility = View.GONE
                }
            }
            .addOnFailureListener {
                Toast.makeText(this, "Failed to fetch post data", Toast.LENGTH_SHORT).show()
                finish()
            }

        // Update UI for editing
        binding.mainText.text = "Edit Post"
        binding.btnPublish.text = "Update Post"

        binding.cancelPostImage.setOnClickListener {
            selectedImageUri = null
            existingImageUrl = null
            binding.imageAdded.visibility = View.GONE
            binding.addimageView.visibility = View.VISIBLE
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

        // Location selection
        binding.etLocation.setOnClickListener {
            val intent = Intent(this, MapsActivity::class.java)
            locationPicker.launch(intent)
        }

        // Update post
        binding.btnPublish.setOnClickListener {
            updatePost()
        }
    }

    private fun updatePost() {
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
                    Toast.makeText(this, "Failed to update post", Toast.LENGTH_SHORT).show()
                }
        } else {
            savePostToFirestore(postId, userId, description, existingImageUrl)
        }
    }

    private fun savePostToFirestore(postId: String, userId: String, description: String, imageUrl: String?) {
        db.collection("Users").document(userId).get()
            .addOnSuccessListener { document ->
                val name = document.getString("name") ?: "Unknown"
                val userImageUrl = document.getString("imageUrl")

                // Fetch existing post to preserve fields like likeCount, commentCount
                db.collection("Posts").document(postId).get()
                    .addOnSuccessListener { postDoc ->
                        val existingPost = postDoc.toObject(Post::class.java)
                        if (existingPost == null) {
                            binding.progressbar.visibility = View.GONE
                            binding.btnPublish.isEnabled = true
                            Toast.makeText(this, "Post not found", Toast.LENGTH_SHORT).show()
                            return@addOnSuccessListener
                        }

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
                            likeCount = existingPost.likeCount,
                            disLikeCount = existingPost.disLikeCount,
                            commentCount = existingPost.commentCount,
                            likedBy = existingPost.likedBy,
                            disLikedBy = existingPost.disLikedBy,
                            timestamp = existingPost.timestamp
                        )

                        db.collection("Posts").document(postId).set(post)
                            .addOnSuccessListener {
                                binding.progressbar.visibility = View.GONE
                                binding.btnPublish.isEnabled = true
                                Toast.makeText(this, "Post updated successfully", Toast.LENGTH_SHORT).show()
                                startActivity(Intent(this, CommunityFeedActivity::class.java))
                                finish()
                            }
                            .addOnFailureListener {
                                binding.progressbar.visibility = View.GONE
                                binding.btnPublish.isEnabled = true
                                Toast.makeText(this, "Failed to update post", Toast.LENGTH_SHORT).show()
                            }
                    }
                    .addOnFailureListener {
                        binding.progressbar.visibility = View.GONE
                        binding.btnPublish.isEnabled = true
                        Toast.makeText(this, "Failed to fetch post data", Toast.LENGTH_SHORT).show()
                    }
            }
            .addOnFailureListener {
                binding.progressbar.visibility = View.GONE
                binding.btnPublish.isEnabled = true
                Toast.makeText(this, "Failed to fetch user data", Toast.LENGTH_SHORT).show()
            }
    }

    private fun hideNavigationBar() {
        window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                        View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                )
    }
}


/*
package com.example.safestarr.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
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
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage

class EditPostActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAddCommunityPostBinding
    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()
    private val storage = FirebaseStorage.getInstance()
    private var selectedImageUri: Uri? = null
    private var selectedLocation: String = ""
    private var selectedLat: Double = 0.0
    private var selectedLng: Double = 0.0
    private var existingImageUrl: String? = null
    private lateinit var postId: String
    private val TAG = "EditPostActivity"

    private val imagePicker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            selectedImageUri = uri
            binding.addimageView.visibility = View.GONE
            binding.imageAdded.visibility = View.VISIBLE
            Glide.with(this).load(uri).into(binding.imagePost)
            Log.d(TAG, "Image selected: $uri")
        } else {
            Log.w(TAG, "No image selected")
        }
    }

    private val locationPicker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            result.data?.let { data ->
                selectedLocation = data.getStringExtra("selected_address") ?: ""
                selectedLat = data.getDoubleExtra("latitude", 0.0)
                selectedLng = data.getDoubleExtra("longitude", 0.0)
                binding.etLocation.setText(selectedLocation)
                Log.d(TAG, "Location selected: $selectedLocation ($selectedLat, $selectedLng)")
            }
        } else {
            Log.w(TAG, "Location selection cancelled or failed")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAddCommunityPostBinding.inflate(layoutInflater)
        enableEdgeToEdge()
        setContentView(binding.root)
        hideNavigationBar()
        Log.d(TAG, "Activity created")

        // Get postId from intent
        postId = intent.getStringExtra("postId") ?: run {
            Log.e(TAG, "No postId provided")
            Toast.makeText(this, "Invalid post", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        // Fetch user and post data
        val userId = auth.currentUser?.uid
        if (userId == null) {
            Log.e(TAG, "User not authenticated")
            Toast.makeText(this, "User not authenticated", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        // Fetch user profile
        db.collection("Users").document(userId).get()
            .addOnSuccessListener { document ->
                val name = document.getString("name") ?: "Unknown"
                val userImageUrl = document.getString("imageUrl")
                binding.name.text = name
                if (!userImageUrl.isNullOrEmpty()) {
                    Glide.with(this).load(userImageUrl).into(binding.ivProfile)
                    Log.d(TAG, "Profile image loaded: $userImageUrl")
                } else {
                    Glide.with(this).load(R.drawable.picture).into(binding.ivProfile)
                    Log.w(TAG, "No profile image found, using default")
                }
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Failed to fetch user data", e)
                Toast.makeText(this, "Failed to fetch user data", Toast.LENGTH_SHORT).show()
                Glide.with(this).load(R.drawable.picture).into(binding.ivProfile)
            }

        // Fetch post data
        db.collection("Posts").document(postId).get()
            .addOnSuccessListener { document ->
                val post = document.toObject(Post::class.java)
                if (post == null || post.userId != userId) {
                    Log.e(TAG, "Post not found or user not authorized")
                    Toast.makeText(this, "Post not found or unauthorized", Toast.LENGTH_SHORT).show()
                    finish()
                    return@addOnSuccessListener
                }

                // Pre-populate UI
                binding.etDescription.setText(post.description)
                selectedLocation = post.location
                selectedLat = post.latitude
                selectedLng = post.longitude
                binding.etLocation.setText(post.location)
                existingImageUrl = post.imageUrl
                if (!post.imageUrl.isNullOrEmpty()) {
                    binding.addimageView.visibility = View.GONE
                    binding.imageAdded.visibility = View.VISIBLE
                    Glide.with(this).load(post.imageUrl).into(binding.imagePost)
                    Log.d(TAG, "Post image loaded: ${post.imageUrl}")
                } else {
                    binding.addimageView.visibility = View.VISIBLE
                    binding.imageAdded.visibility = View.GONE
                }
                Log.d(TAG, "Post data loaded: $postId")
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Failed to fetch post data", e)
                Toast.makeText(this, "Failed to fetch post data", Toast.LENGTH_SHORT).show()
                finish()
            }

        // Update UI for editing
        binding.btnPublish.text = "Update Post"
        binding.cancelPostImage.setOnClickListener {
            selectedImageUri = null
            existingImageUrl = null
            binding.imageAdded.visibility = View.GONE
            binding.addimageView.visibility = View.VISIBLE
            Log.d(TAG, "Cancel image clicked")
        }

        // Back button
        binding.backBtn.setOnClickListener {
            Log.d(TAG, "Back button clicked")
            onBackPressedDispatcher.onBackPressed()
        }

        // Image selection
        binding.addimageView.setOnClickListener {
            Log.d(TAG, "Add image view clicked")
            imagePicker.launch("image/*")
        }

        binding.galleryIcon.setOnClickListener {
            Log.d(TAG, "Gallery icon clicked")
            imagePicker.launch("image/*")
        }

        // Location selection
        binding.etLocation.setOnClickListener {
            Log.d(TAG, "Location EditText clicked")
            val intent = Intent(this, MapsActivity::class.java)
            locationPicker.launch(intent)
        }

        // Update post
        binding.btnPublish.setOnClickListener {
            Log.d(TAG, "Update button clicked")
            updatePost()
        }
    }

    private fun updatePost() {
        val description = binding.etDescription.text.toString().trim()
        if (description.isEmpty()) {
            Log.w(TAG, "Description is empty")
            Toast.makeText(this, "Please enter a description", Toast.LENGTH_SHORT).show()
            return
        }

        if (selectedLocation.isEmpty()) {
            Log.w(TAG, "Location is empty")
            Toast.makeText(this, "Please select a location", Toast.LENGTH_SHORT).show()
            return
        }

        val userId = auth.currentUser?.uid ?: run {
            Log.e(TAG, "User not authenticated")
            Toast.makeText(this, "User not authenticated", Toast.LENGTH_SHORT).show()
            return
        }

        if (selectedImageUri != null) {
            Log.d(TAG, "Uploading new image to Firebase Storage")
            val imageRef = storage.reference.child("post_images/$postId.jpg")
            imageRef.putFile(selectedImageUri!!)
                .addOnSuccessListener {
                    imageRef.downloadUrl.addOnSuccessListener { uri ->
                        Log.d(TAG, "Image uploaded successfully: $uri")
                        savePostToFirestore(postId, userId, description, uri.toString())
                    }
                }
                .addOnFailureListener { e ->
                    Log.e(TAG, "Failed to upload image", e)
                    Toast.makeText(this, "Failed to upload image", Toast.LENGTH_SHORT).show()
                }
        } else {
            Log.d(TAG, "No new image selected, using existing image URL")
            savePostToFirestore(postId, userId, description, existingImageUrl)
        }
    }

    private fun savePostToFirestore(postId: String, userId: String, description: String, imageUrl: String?) {
        db.collection("Users").document(userId).get()
            .addOnSuccessListener { document ->
                val name = document.getString("name") ?: "Unknown"
                val userImageUrl = document.getString("imageUrl")

                // Fetch existing post to preserve fields like likeCount, commentCount
                db.collection("Posts").document(postId).get()
                    .addOnSuccessListener { postDoc ->
                        val existingPost = postDoc.toObject(Post::class.java)
                        if (existingPost == null) {
                            Log.e(TAG, "Existing post not found")
                            Toast.makeText(this, "Post not found", Toast.LENGTH_SHORT).show()
                            return@addOnSuccessListener
                        }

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
                            likeCount = existingPost.likeCount,
                            disLikeCount = existingPost.disLikeCount,
                            commentCount = existingPost.commentCount,
                            likedBy = existingPost.likedBy,
                            disLikedBy = existingPost.disLikedBy,
                            timestamp = existingPost.timestamp
                        )

                        Log.d(TAG, "Updating post in Firestore: $post")
                        db.collection("Posts").document(postId).set(post)
                            .addOnSuccessListener {
                                Log.d(TAG, "Post updated successfully: $postId")
                                Toast.makeText(this, "Post updated successfully", Toast.LENGTH_SHORT).show()
                                startActivity(Intent(this, CommunityFeedActivity::class.java))
                                finish()
                            }
                            .addOnFailureListener { e ->
                                Log.e(TAG, "Failed to update post", e)
                                Toast.makeText(this, "Failed to update post", Toast.LENGTH_SHORT).show()
                            }
                    }
                    .addOnFailureListener { e ->
                        Log.e(TAG, "Failed to fetch existing post", e)
                        Toast.makeText(this, "Failed to fetch post data", Toast.LENGTH_SHORT).show()
                    }
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Failed to fetch user data", e)
                Toast.makeText(this, "Failed to fetch user data", Toast.LENGTH_SHORT).show()
            }
    }

    private fun hideNavigationBar() {
        window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                        View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                )
        Log.d(TAG, "Navigation bar hidden")
    }
}

 */