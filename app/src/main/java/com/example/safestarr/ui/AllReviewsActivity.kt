package com.example.safestarr.ui

import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.safestarr.adapeters.ReviewAdapter
import com.example.safestarr.bottomSheets.ReviewsDetailBottomSheet
import com.example.safestarr.dataModel.Review
import com.example.safestarr.databinding.ActivityAllReviewsBinding
import com.google.firebase.firestore.FirebaseFirestore
import kotlin.math.roundToInt

class AllReviewsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAllReviewsBinding
    private val db = FirebaseFirestore.getInstance()
    private val TAG = "AllReviewsActivity"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityAllReviewsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.main) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        binding.toolBar.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        val title = intent.getStringExtra("title") ?: "All Reviews"
        val locationId = intent.getStringExtra("locationId")
        binding.mainText.text = title

        Log.d(TAG, "Received: locationId=$locationId, title=$title")

        if (locationId.isNullOrEmpty()) {
            Log.w(TAG, "No locationId provided")
            Toast.makeText(this, "Invalid location", Toast.LENGTH_SHORT).show()
            setEmptyReviewsUI()
            return
        }

        fetchReviews(locationId)
    }

    private fun fetchReviews(locationId: String) {
        db.collection("reviews")
            .whereEqualTo("locationId", locationId)
            .addSnapshotListener { snapshots, e ->
                if (e != null) {
                    Log.e(TAG, "Failed to fetch reviews: ${e.message}", e)
                    setEmptyReviewsUI()
                    Toast.makeText(this, "Failed to load reviews", Toast.LENGTH_SHORT).show()
                    return@addSnapshotListener
                }

                val reviews = snapshots?.documents?.map { doc ->
                    val review = doc.toObject(Review::class.java)
                    if (review?.id.isNullOrEmpty()) {
                        review?.copy(id = doc.id) ?: Review()
                    } else {
                        review!!
                    }
                }?.sortedByDescending { it.timestamp?.toDate()?.time } ?: emptyList()

                Log.d(TAG, "Fetched ${reviews.size} reviews for locationId: $locationId")
                Log.d(TAG, "Reviews: ${reviews.map { "ID: ${it.id}, User: ${it.userId}, Rating: ${it.averageRating}, Feedback: ${it.feedback}, Timestamp: ${it.timestamp?.toDate()}" }}")

                // Update RecyclerView adapter
                Log.d(TAG, "Initializing ReviewAdapter with ${reviews.size} reviews")
                binding.rvReviews.layoutManager = LinearLayoutManager(this)
                binding.rvReviews.adapter = ReviewAdapter(reviews.map { it.id to it }) { documentId ->
                    Log.d(TAG, "Review clicked: documentId=$documentId")
                    val bottomSheet = ReviewsDetailBottomSheet.newInstance(documentId)
                    bottomSheet.show(supportFragmentManager, ReviewsDetailBottomSheet.TAG)
                }

                updateRatingUI(reviews)
            }
    }

    private fun updateRatingUI(reviews: List<Review>) {
        val reviewCount = reviews.size
        val averageRating = if (reviews.isNotEmpty()) {
            reviews.map { it.averageRating }.average().toFloat()
        } else {
            0f
        }

        Log.d(TAG, "updateRatingUI: $reviewCount reviews, Average Rating: $averageRating")

        // Update overall rating and review count
        binding.rating.text = String.format("%.1f", averageRating)
        binding.reviewsCount.text = "$reviewCount Reviews"
        binding.ratingBar.rating = averageRating

        // Calculate distribution for progress bars
        val ratingCounts = IntArray(5) { 0 }
        reviews.forEach { review ->
            val roundedRating = review.averageRating.coerceIn(1.0, 5.0).roundToInt()
            if (roundedRating in 1..5) {
                ratingCounts[roundedRating - 1]++
            }
        }

        val totalReviews = reviews.size
        if (totalReviews > 0) {
            binding.progress5.progress = (ratingCounts[4] * 100 / totalReviews) // 5 stars
            binding.progress4.progress = (ratingCounts[3] * 100 / totalReviews) // 4 stars
            binding.progress3.progress = (ratingCounts[2] * 100 / totalReviews) // 3 stars
            binding.progress2.progress = (ratingCounts[1] * 100 / totalReviews) // 2 stars
            binding.progress1.progress = (ratingCounts[0] * 100 / totalReviews) // 1 star
        } else {
            setEmptyProgressBars()
        }

        Log.d(TAG, "Updated UI: Average Rating = $averageRating, Review Count = $reviewCount, Rating Counts = ${ratingCounts.joinToString()}")
    }

    private fun setEmptyReviewsUI() {
        binding.reviewsCount.text = "0 Reviews"
        binding.ratingBar.rating = 0f
        binding.rating.text = "0.0"
        setEmptyProgressBars()
        Toast.makeText(this, "No reviews available for this location yet", Toast.LENGTH_LONG).show()
    }

    private fun setEmptyProgressBars() {
        binding.progress5.progress = 0
        binding.progress4.progress = 0
        binding.progress3.progress = 0
        binding.progress2.progress = 0
        binding.progress1.progress = 0
    }
}
