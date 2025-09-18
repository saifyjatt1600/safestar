package com.example.safestarr.adapeters

import android.util.Log
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.example.safestarr.R
import com.example.safestarr.dataModel.Review
import com.example.safestarr.databinding.ItemReviewsDetailBinding
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.Locale

class ReviewAdapter(
    private val reviews: List<Pair<String, Review>>, // Pair of document ID and Review
    private val onReviewClick: (String) -> Unit // Pass document ID on click
) : RecyclerView.Adapter<ReviewAdapter.ReviewViewHolder>() {

    private val db = FirebaseFirestore.getInstance()
    private val TAG = "ReviewAdapter"

    inner class ReviewViewHolder(private val binding: ItemReviewsDetailBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(review: Review, documentId: String) {
            // Log binding
            Log.d(TAG, "Binding review: ID=$documentId, User=${review.userId}, Rating=${review.averageRating}, Feedback=${review.feedback}, Timestamp=${review.timestamp?.toDate()}")

            // Fetch user data and bind review
            fetchUserDataAndBind(review, documentId)

            // Set click listener
            binding.root.setOnClickListener {
                Log.d(TAG, "Review clicked: ID=$documentId")
                onReviewClick(documentId)
            }
        }

        private fun fetchUserDataAndBind(review: Review, documentId: String) {
            // Fetch user data from Users collection
            db.collection("Users").document(review.userId).get()
                .addOnSuccessListener { userDocument ->
                    val userName = userDocument.getString("name") ?: "Anonymous"
                    val userImageUrl = userDocument.getString("imageUrl") ?: ""
                    Log.d(TAG, "Fetched user data for ${review.userId}: name=$userName, imageUrl=$userImageUrl")
                    bindReviewData(review, userName, userImageUrl)
                }
                .addOnFailureListener { e ->
                    Log.e(TAG, "Failed to fetch user data for ${review.userId}: ${e.message}")
                    bindReviewData(review, "Anonymous", "")
                }
        }

        private fun bindReviewData(review: Review, userName: String, userImageUrl: String) {
            // Load profile image
            if (userImageUrl.isEmpty()) {
                binding.ivProfile.setImageResource(R.drawable.picture)
            } else {
                Glide.with(binding.ivProfile.context)
                    .load(userImageUrl)
                    .placeholder(R.drawable.picture)
                    .error(R.drawable.picture)
                    .into(binding.ivProfile)
            }

            // Bind other fields
            binding.name.text = userName

            // Convert timestamp to formatted date
            val dateString = try {
                val sdf = SimpleDateFormat("dd MMM, yyyy HH:mm:ss", Locale.getDefault())
                review.timestamp?.toDate()?.let { sdf.format(it) } ?: "Unknown date"
            } catch (e: Exception) {
                Log.e(TAG, "Error formatting timestamp: ${e.message}")
                "Unknown date"
            }
            binding.date.text = dateString

            // Use feedback instead of comment
            binding.comment.text = review.feedback.ifEmpty { "No comment" }

            // Use averageRating
            binding.rating.text = String.format("%.1f", review.averageRating)
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ReviewViewHolder {
        val binding = ItemReviewsDetailBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ReviewViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ReviewViewHolder, position: Int) {
        val (documentId, review) = reviews[position]
        holder.bind(review, documentId)
    }

    override fun getItemCount(): Int {
        Log.d(TAG, "getItemCount: ${reviews.size}")
        return reviews.size
    }
}
