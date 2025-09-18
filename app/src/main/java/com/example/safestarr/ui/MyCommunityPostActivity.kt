package com.example.safestarr.ui

import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.safestarr.adapeters.PostAdapter
import com.example.safestarr.dataModel.Post
import com.example.safestarr.databinding.ActivityMyCommunityPostBinding
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query

class MyCommunityPostActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMyCommunityPostBinding
    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()
    private val posts = mutableListOf<Post>()
    private lateinit var adapter: PostAdapter
    private val TAG = "MyCommunityPostActivity"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityMyCommunityPostBinding.inflate(layoutInflater)
        setContentView(binding.root)
        hideNavigationBar()
        Log.d(TAG, "Activity created")

        adapter = PostAdapter(posts)
        binding.recyclerView.layoutManager = LinearLayoutManager(this)
        binding.recyclerView.adapter = adapter
        Log.d(TAG, "RecyclerView initialized")


        binding.backBtn.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        fetchUserPosts()
    }

    private fun fetchUserPosts() {
        val userId = auth.currentUser?.uid ?: run {
            Log.e(TAG, "User not authenticated")
            Toast.makeText(this, "User not authenticated", Toast.LENGTH_SHORT).show()
            return
        }
        Log.d(TAG, "Fetching posts for user: $userId")
        db.collection("Posts")
            .whereEqualTo("userId", userId)
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, e ->
                if (e != null) {
                    Log.e(TAG, "Error fetching posts", e)
                    if (e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.FAILED_PRECONDITION) {
                        Toast.makeText(this, "Database index missing. Please contact support.", Toast.LENGTH_LONG).show()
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