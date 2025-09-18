/*
package com.example.safestarr.ui

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.example.safestarr.R
import com.example.safestarr.dataModel.MyUnsafeLocation
import com.example.safestarr.dataModel.Review
import com.example.safestarr.databinding.ActivityGiveRatingBinding
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.GeoPoint
import java.math.BigInteger
import java.security.MessageDigest
import java.util.UUID

class GiveRatingActivity : AppCompatActivity() {

    private lateinit var binding: ActivityGiveRatingBinding
    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()
    private val TAG = "GiveRatingActivity"
    private var isSubmitting = false // Debouncing flag

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityGiveRatingBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Retrieve data from Intent
        val latitude = intent.getDoubleExtra("latitude", 0.0)
        val longitude = intent.getDoubleExtra("longitude", 0.0)
        val location = GeoPoint(latitude, longitude)
        val placeId = intent.getStringExtra("placeId") ?: ""
        val title = intent.getStringExtra("title") ?: "Unknown Location"
        val address = intent.getStringExtra("address") ?: "No Address"
        val locationType = intent.getStringExtra("locationType") ?: "searched"
        val unsafeLocation = intent.getParcelableExtra<MyUnsafeLocation>("location")
        // Use MyUnsafeLocation.id if available, otherwise fall back to placeId or generated ID
        val locationId = when {
            unsafeLocation?.id?.isNotEmpty() == true -> unsafeLocation.id
            placeId.isNotEmpty() -> placeId
            else -> generateLocationId(latitude, longitude)
        }

        Log.d(TAG, "Received: locationId=$locationId, latitude=$latitude, longitude=$longitude, title=$title, unsafeLocationId=${unsafeLocation?.id}")

        binding.conditionSuspiciosActivity.visibility = View.GONE
        binding.conditionLightning.visibility = View.GONE
        binding.conditionCleanliness.visibility = View.GONE
        binding.conditionOverallSafety.visibility = View.GONE

        setupStarRating(
            listOf(
                binding.safetyStar1,
                binding.safetyStar2,
                binding.safetyStar3,
                binding.safetyStar4,
                binding.safetyStar5
            ),
            binding.conditionOverallSafety,
            "Safety"
        )
        setupStarRating(
            listOf(
                binding.star1,
                binding.star2,
                binding.star3,
                binding.star4,
                binding.star5
            ),
            binding.conditionCleanliness,
            "Cleanliness"
        )
        setupStarRating(
            listOf(
                binding.SuspiciouStar1,
                binding.SuspiciouStar2,
                binding.SuspiciouStar3,
                binding.SuspiciouStar4,
                binding.SuspiciouStar5
            ),
            binding.conditionSuspiciosActivity,
            "Suspicious"
        )
        setupStarRating(
            listOf(
                binding.LightingStar1,
                binding.LightingStar2,
                binding.LightingStar3,
                binding.LightingStar4,
                binding.LightingStar5
            ),
            binding.conditionLightning,
            "Lighting"
        )

        binding.tvFeedBack.setOnClickListener {
            Toast.makeText(this, "Feedback section clicked", Toast.LENGTH_SHORT).show()
        }

        binding.back.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        binding.btnSubmit.setOnClickListener {
            if (isSubmitting) {
                Log.d(TAG, "Submit button ignored: already submitting")
                return@setOnClickListener
            }
            isSubmitting = true
            binding.btnSubmit.isEnabled = false // Disable button during submission

            val safetyRating = getRatingFromStars(
                listOf(
                    binding.safetyStar1,
                    binding.safetyStar2,
                    binding.safetyStar3,
                    binding.safetyStar4,
                    binding.safetyStar5
                ),
                "Safety"
            )
            val cleanlinessRating = getRatingFromStars(
                listOf(
                    binding.star1,
                    binding.star2,
                    binding.star3,
                    binding.star4,
                    binding.star5
                ),
                "Cleanliness"
            )
            val suspiciousRating = getRatingFromStars(
                listOf(
                    binding.SuspiciouStar1,
                    binding.SuspiciouStar2,
                    binding.SuspiciouStar3,
                    binding.SuspiciouStar4,
                    binding.SuspiciouStar5
                ),
                "Suspicious"
            )
            val lightingRating = getRatingFromStars(
                listOf(
                    binding.LightingStar1,
                    binding.LightingStar2,
                    binding.LightingStar3,
                    binding.LightingStar4,
                    binding.LightingStar5
                ),
                "Lighting"
            )

            Log.d(TAG, "Ratings - Safety: $safetyRating, Cleanliness: $cleanlinessRating, Suspicious: $suspiciousRating, Lighting: $lightingRating")

            if (safetyRating == 0 || cleanlinessRating == 0 || suspiciousRating == 0 || lightingRating == 0) {
                Toast.makeText(this, "Please provide a rating for all categories", Toast.LENGTH_SHORT).show()
                isSubmitting = false
                binding.btnSubmit.isEnabled = true
                return@setOnClickListener
            }

            val comment = binding.etDescription.text.toString().trim()
            */
/*if (comment.isEmpty()) {
                Toast.makeText(this, "Please provide a comment", Toast.LENGTH_SHORT).show()
                isSubmitting = false
                binding.btnSubmit.isEnabled = true
                return@setOnClickListener
            }*/
/*


            val ratings = listOf(safetyRating, cleanlinessRating, suspiciousRating, lightingRating)
            val averageRating = ratings.average()

            val currentUser = auth.currentUser
            if (currentUser != null) {
                val reviewId = UUID.randomUUID().toString()
                val review = Review(
                    averageRating = averageRating,
                    cleanliness = cleanlinessRating.toDouble(),
                    feedback = comment,
                    id = reviewId,
                    lighting = lightingRating.toDouble(),
                    locationId = locationId,
                    locationType = locationType,
                    overallSafety = safetyRating.toDouble(),
                    suspiciousActivities = suspiciousRating.toDouble(),
                    timestamp = Timestamp.now(),
                    userId = currentUser.uid
                )

                Log.d(TAG, "Submitting review: $review")

                db.collection("reviews").document(reviewId).set(review)
                    .addOnSuccessListener {
                        Log.d(TAG, "Review saved successfully: reviewId=$reviewId")
                        Toast.makeText(this, "Review submitted successfully", Toast.LENGTH_SHORT).show()

                        resetUI()
                        val intent = Intent(this, AllReviewsActivity::class.java).apply {
                            putExtra("latitude", location.latitude)
                            putExtra("longitude", location.longitude)
                            putExtra("locationId", locationId)
                            putExtra("title", title)
                        }
                        startActivity(intent)
                        finish()
                        isSubmitting = false
                        binding.btnSubmit.isEnabled = true
                    }
                    .addOnFailureListener { e ->
                        Log.e(TAG, "Error saving review", e)
                        Toast.makeText(this, "Failed to save review", Toast.LENGTH_SHORT).show()
                        isSubmitting = false
                        binding.btnSubmit.isEnabled = true
                    }
            } else {
                Toast.makeText(this, "Please log in to submit a review", Toast.LENGTH_SHORT).show()
                isSubmitting = false
                binding.btnSubmit.isEnabled = true
            }
        }
    }

    private fun setupStarRating(stars: List<ImageView>, conditionTextView: TextView, category: String) {
        stars.forEachIndexed { index, star ->
            star.isClickable = true
            star.isFocusable = true
            star.setOnClickListener {
                updateStarRating(stars, index + 1)
                updateConditionText(conditionTextView, index + 1)
                conditionTextView.visibility = View.VISIBLE
                Log.d(TAG, "Star clicked: ${index + 1} for $category")
            }
        }
    }

    private fun updateStarRating(stars: List<ImageView>, selectedStars: Int) {
        stars.forEachIndexed { index, star ->
            star.setImageResource(
                if (index < selectedStars) R.drawable.ic_star_filled
                else R.drawable.ic_star_empty
            )
            star.tag = if (index < selectedStars) "filled" else "empty"
        }
    }

    private fun updateConditionText(textView: TextView, rating: Int) {
        val condition = when (rating) {
            1 -> "Poor"
            2 -> "Fair"
            3 -> "Good"
            4 -> "Very Good"
            5 -> "Excellent"
            else -> "Not Rated"
        }
        textView.text = condition
    }

    private fun getRatingFromStars(stars: List<ImageView>, category: String): Int {
        val rating = stars.count { it.tag == "filled" }
        Log.d(TAG, "Calculated rating for $category: $rating, tags: ${stars.map { it.tag }}")
        return rating
    }

    private fun resetUI() {
        listOf(
            listOf(binding.safetyStar1, binding.safetyStar2, binding.safetyStar3, binding.safetyStar4, binding.safetyStar5),
            listOf(binding.star1, binding.star2, binding.star3, binding.star4, binding.star5),
            listOf(binding.SuspiciouStar1, binding.SuspiciouStar2, binding.SuspiciouStar3, binding.SuspiciouStar4, binding.SuspiciouStar5),
            listOf(binding.LightingStar1, binding.LightingStar2, binding.LightingStar3, binding.LightingStar4, binding.LightingStar5)
        ).forEach { stars ->
            stars.forEach { star ->
                star.setImageResource(R.drawable.ic_star_empty)
                star.tag = "empty"
            }
        }
        binding.conditionSuspiciosActivity.visibility = View.GONE
        binding.conditionLightning.visibility = View.GONE
        binding.conditionCleanliness.visibility = View.GONE
        binding.conditionOverallSafety.visibility = View.GONE
        binding.etDescription.text.clear()
    }

    private fun generateLocationId(latitude: Double, longitude: Double): String {
        val input = "$latitude,$longitude"
        val md = MessageDigest.getInstance("MD5")
        val digest = md.digest(input.toByteArray())
        return BigInteger(1, digest).toString(16).padStart(32, '0')
    }
}*/






package com.example.safestarr.ui

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.example.safestarr.R
import com.example.safestarr.dataModel.MyUnsafeLocation
import com.example.safestarr.dataModel.Review
import com.example.safestarr.databinding.ActivityGiveRatingBinding
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.GeoPoint
import java.math.BigInteger
import java.security.MessageDigest
import java.util.UUID

class GiveRatingActivity : AppCompatActivity() {

    private lateinit var binding: ActivityGiveRatingBinding
    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()
    private val TAG = "GiveRatingActivity"
    private var isSubmitting = false // Debouncing flag

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityGiveRatingBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Progress bar کو initially hide کریں
        binding.progressBar.visibility = View.GONE

        // Retrieve data from Intent
        val latitude = intent.getDoubleExtra("latitude", 0.0)
        val longitude = intent.getDoubleExtra("longitude", 0.0)
        val location = GeoPoint(latitude, longitude)
        val placeId = intent.getStringExtra("placeId") ?: ""
        val title = intent.getStringExtra("title") ?: "Unknown Location"
        val address = intent.getStringExtra("address") ?: "No Address"
        val locationType = intent.getStringExtra("locationType") ?: "searched"
        val unsafeLocation = intent.getParcelableExtra<MyUnsafeLocation>("location")
        // Use MyUnsafeLocation.id if available, otherwise fall back to placeId or generated ID
        val locationId = when {
            unsafeLocation?.id?.isNotEmpty() == true -> unsafeLocation.id
            placeId.isNotEmpty() -> placeId
            else -> generateLocationId(latitude, longitude)
        }

        Log.d(TAG, "Received: locationId=$locationId, latitude=$latitude, longitude=$longitude, title=$title, unsafeLocationId=${unsafeLocation?.id}")

        binding.conditionSuspiciosActivity.visibility = View.GONE
        binding.conditionLightning.visibility = View.GONE
        binding.conditionCleanliness.visibility = View.GONE
        binding.conditionOverallSafety.visibility = View.GONE

        setupStarRating(
            listOf(
                binding.safetyStar1,
                binding.safetyStar2,
                binding.safetyStar3,
                binding.safetyStar4,
                binding.safetyStar5
            ),
            binding.conditionOverallSafety,
            "Safety"
        )
        setupStarRating(
            listOf(
                binding.star1,
                binding.star2,
                binding.star3,
                binding.star4,
                binding.star5
            ),
            binding.conditionCleanliness,
            "Cleanliness"
        )
        setupStarRating(
            listOf(
                binding.SuspiciouStar1,
                binding.SuspiciouStar2,
                binding.SuspiciouStar3,
                binding.SuspiciouStar4,
                binding.SuspiciouStar5
            ),
            binding.conditionSuspiciosActivity,
            "Suspicious"
        )
        setupStarRating(
            listOf(
                binding.LightingStar1,
                binding.LightingStar2,
                binding.LightingStar3,
                binding.LightingStar4,
                binding.LightingStar5
            ),
            binding.conditionLightning,
            "Lighting"
        )

        binding.tvFeedBack.setOnClickListener {
            Toast.makeText(this, "Feedback section clicked", Toast.LENGTH_SHORT).show()
        }

        binding.back.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        binding.btnSubmit.setOnClickListener {
            if (isSubmitting) {
                Log.d(TAG, "Submit button ignored: already submitting")
                return@setOnClickListener
            }
            isSubmitting = true
            binding.btnSubmit.isEnabled = false // Disable button during submission

            // Progress bar show کریں
            binding.progressBar.visibility = View.VISIBLE

            val safetyRating = getRatingFromStars(
                listOf(
                    binding.safetyStar1,
                    binding.safetyStar2,
                    binding.safetyStar3,
                    binding.safetyStar4,
                    binding.safetyStar5
                ),
                "Safety"
            )
            val cleanlinessRating = getRatingFromStars(
                listOf(
                    binding.star1,
                    binding.star2,
                    binding.star3,
                    binding.star4,
                    binding.star5
                ),
                "Cleanliness"
            )
            val suspiciousRating = getRatingFromStars(
                listOf(
                    binding.SuspiciouStar1,
                    binding.SuspiciouStar2,
                    binding.SuspiciouStar3,
                    binding.SuspiciouStar4,
                    binding.SuspiciouStar5
                ),
                "Suspicious"
            )
            val lightingRating = getRatingFromStars(
                listOf(
                    binding.LightingStar1,
                    binding.LightingStar2,
                    binding.LightingStar3,
                    binding.LightingStar4,
                    binding.LightingStar5
                ),
                "Lighting"
            )

            Log.d(TAG, "Ratings - Safety: $safetyRating, Cleanliness: $cleanlinessRating, Suspicious: $suspiciousRating, Lighting: $lightingRating")

            if (safetyRating == 0 || cleanlinessRating == 0 || suspiciousRating == 0 || lightingRating == 0) {
                Toast.makeText(this, "Please provide a rating for all categories", Toast.LENGTH_SHORT).show()

                // Progress bar hide کریں validation fail ہونے پر
                binding.progressBar.visibility = View.GONE
                isSubmitting = false
                binding.btnSubmit.isEnabled = true
                return@setOnClickListener
            }

            val comment = binding.etDescription.text.toString().trim()
            /*if (comment.isEmpty()) {
                Toast.makeText(this, "Please provide a comment", Toast.LENGTH_SHORT).show()
                binding.progressBar.visibility = View.GONE
                isSubmitting = false
                binding.btnSubmit.isEnabled = true
                return@setOnClickListener
            }*/

            val ratings = listOf(safetyRating, cleanlinessRating, suspiciousRating, lightingRating)
            val averageRating = ratings.average()

            val currentUser = auth.currentUser
            if (currentUser != null) {
                val reviewId = UUID.randomUUID().toString()
                val review = Review(
                    averageRating = averageRating,
                    cleanliness = cleanlinessRating.toDouble(),
                    feedback = comment,
                    id = reviewId,
                    lighting = lightingRating.toDouble(),
                    locationId = locationId,
                    locationType = locationType,
                    overallSafety = safetyRating.toDouble(),
                    suspiciousActivities = suspiciousRating.toDouble(),
                    timestamp = Timestamp.now(),
                    userId = currentUser.uid
                )

                Log.d(TAG, "Submitting review: $review")

                db.collection("reviews").document(reviewId).set(review)
                    .addOnSuccessListener {
                        Log.d(TAG, "Review saved successfully: reviewId=$reviewId")
                        Toast.makeText(this, "Review submitted successfully", Toast.LENGTH_SHORT).show()

                        // Progress bar hide کریں success پر
                        binding.progressBar.visibility = View.GONE

                        resetUI()
                        val intent = Intent(this, AllReviewsActivity::class.java).apply {
                            putExtra("latitude", location.latitude)
                            putExtra("longitude", location.longitude)
                            putExtra("locationId", locationId)
                            putExtra("title", title)
                        }
                        startActivity(intent)
                        finish()
                        isSubmitting = false
                        binding.btnSubmit.isEnabled = true
                    }
                    .addOnFailureListener { e ->
                        Log.e(TAG, "Error saving review", e)
                        Toast.makeText(this, "Failed to save review", Toast.LENGTH_SHORT).show()

                        // Progress bar hide کریں failure پر
                        binding.progressBar.visibility = View.GONE
                        isSubmitting = false
                        binding.btnSubmit.isEnabled = true
                    }
            } else {
                Toast.makeText(this, "Please log in to submit a review", Toast.LENGTH_SHORT).show()

                // Progress bar hide کریں اگر user logged in نہیں ہے
                binding.progressBar.visibility = View.GONE
                isSubmitting = false
                binding.btnSubmit.isEnabled = true
            }
        }
    }

    private fun setupStarRating(stars: List<ImageView>, conditionTextView: TextView, category: String) {
        stars.forEachIndexed { index, star ->
            star.isClickable = true
            star.isFocusable = true
            star.setOnClickListener {
                updateStarRating(stars, index + 1)
                updateConditionText(conditionTextView, index + 1)
                conditionTextView.visibility = View.VISIBLE
                Log.d(TAG, "Star clicked: ${index + 1} for $category")
            }
        }
    }

    private fun updateStarRating(stars: List<ImageView>, selectedStars: Int) {
        stars.forEachIndexed { index, star ->
            star.setImageResource(
                if (index < selectedStars) R.drawable.ic_star_filled
                else R.drawable.ic_star_empty
            )
            star.tag = if (index < selectedStars) "filled" else "empty"
        }
    }

    private fun updateConditionText(textView: TextView, rating: Int) {
        val condition = when (rating) {
            1 -> "Poor"
            2 -> "Fair"
            3 -> "Good"
            4 -> "Very Good"
            5 -> "Excellent"
            else -> "Not Rated"
        }
        textView.text = condition
    }

    private fun getRatingFromStars(stars: List<ImageView>, category: String): Int {
        val rating = stars.count { it.tag == "filled" }
        Log.d(TAG, "Calculated rating for $category: $rating, tags: ${stars.map { it.tag }}")
        return rating
    }

    private fun resetUI() {
        // Progress bar hide کریں
        binding.progressBar.visibility = View.GONE

        listOf(
            listOf(binding.safetyStar1, binding.safetyStar2, binding.safetyStar3, binding.safetyStar4, binding.safetyStar5),
            listOf(binding.star1, binding.star2, binding.star3, binding.star4, binding.star5),
            listOf(binding.SuspiciouStar1, binding.SuspiciouStar2, binding.SuspiciouStar3, binding.SuspiciouStar4, binding.SuspiciouStar5),
            listOf(binding.LightingStar1, binding.LightingStar2, binding.LightingStar3, binding.LightingStar4, binding.LightingStar5)
        ).forEach { stars ->
            stars.forEach { star ->
                star.setImageResource(R.drawable.ic_star_empty)
                star.tag = "empty"
            }
        }
        binding.conditionSuspiciosActivity.visibility = View.GONE
        binding.conditionLightning.visibility = View.GONE
        binding.conditionCleanliness.visibility = View.GONE
        binding.conditionOverallSafety.visibility = View.GONE
        binding.etDescription.text.clear()
    }

    private fun generateLocationId(latitude: Double, longitude: Double): String {
        val input = "$latitude,$longitude"
        val md = MessageDigest.getInstance("MD5")
        val digest = md.digest(input.toByteArray())
        return BigInteger(1, digest).toString(16).padStart(32, '0')
    }
}