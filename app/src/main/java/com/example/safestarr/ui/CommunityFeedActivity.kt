package com.example.safestarr.ui

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.bumptech.glide.Glide
import com.example.safestarr.R
import com.example.safestarr.adapeters.PostAdapter
import com.example.safestarr.dataModel.Post
import com.example.safestarr.databinding.ActivityCommunityFeedBinding
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query

class CommunityFeedActivity : AppCompatActivity() {

    private lateinit var binding: ActivityCommunityFeedBinding
    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()
    private val posts = mutableListOf<Post>()
    private lateinit var adapter: PostAdapter
    private val TAG = "CommunityFeedActivity"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityCommunityFeedBinding.inflate(layoutInflater)
        setContentView(binding.root)
        hideNavigationBar()
        Log.d(TAG, "Activity created")

        adapter = PostAdapter(posts)
        binding.recyclerView.layoutManager = LinearLayoutManager(this)
        binding.recyclerView.adapter = adapter
        Log.d(TAG, "RecyclerView initialized")

        val userId = auth.currentUser?.uid
        if (userId == null) {
            Log.e(TAG, "User not authenticated")

            finish()
            return
        }

        db.collection("Users").document(userId).get()
            .addOnSuccessListener { document ->
                val userImageUrl = document.getString("imageUrl")
                if (!userImageUrl.isNullOrEmpty()) {
                    Glide.with(this)
                        .load(userImageUrl)
                        .placeholder(R.drawable.picture)
                        .error(R.drawable.picture)
                        .into(binding.ivProfile)
                    Log.d(TAG, "Profile image loaded: $userImageUrl")
                } else {
                    Glide.with(this)
                        .load(R.drawable.picture)
                        .into(binding.ivProfile)
                    Log.w(TAG, "No profile image found, using default")
                }
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Failed to fetch user data", e)
                Glide.with(this).load(R.drawable.picture).into(binding.ivProfile)
            }

        binding.backBtn.setOnClickListener {
            Log.d(TAG, "Back button clicked")
            onBackPressedDispatcher.onBackPressed()
        }

        binding.addPost.setOnClickListener {
            Log.d(TAG, "Add post button clicked")
            startActivity(Intent(this, AddCommunityPostActivity::class.java))
        }

        fetchAllPosts()
    }

    private fun fetchAllPosts() {
        Log.d(TAG, "Fetching all posts")
        db.collection("Posts")
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, e ->
                if (e != null) {
                    Log.e(TAG, "Error fetching posts", e)
                    if (e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.FAILED_PRECONDITION) {

                    } else {

                        Toast.makeText(this, "Failed to load posts", Toast.LENGTH_SHORT).show()
                    }
                    return@addSnapshotListener
                }
                posts.clear()
                snapshot?.documents?.forEach { doc ->
                    val post = doc.toObject(Post::class.java)?.copy(postId = doc.id)
                    if (post != null && post.timestamp != null) { // Skip posts with null timestamp
                        posts.add(post)
                        Log.d(TAG, "Post fetched: ${post.postId}")
                    } else {
                        Log.w(TAG, "Skipping post with null timestamp: ${doc.id}")
                    }
                }
                adapter.notifyDataSetChanged()
                Log.d(TAG, "Posts updated, count: ${posts.size}")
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