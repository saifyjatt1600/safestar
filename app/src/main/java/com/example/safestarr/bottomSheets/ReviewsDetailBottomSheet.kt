package com.example.safestarr.bottomSheets

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import com.bumptech.glide.Glide
import com.example.safestarr.R
import com.example.safestarr.dataModel.Review
import com.example.safestarr.databinding.ReviewsDetailBottomsheetBinding
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ktx.toObject
import java.text.SimpleDateFormat
import java.util.Locale

class ReviewsDetailBottomSheet : BottomSheetDialogFragment() {

    private lateinit var _binding: ReviewsDetailBottomsheetBinding
    private val binding get() = _binding
    private val db = FirebaseFirestore.getInstance()

    companion object {
        const val TAG = "ReviewsDetailBottomSheet"
        private const val ARG_DOCUMENT_ID = "document_id"

        fun newInstance(documentId: String): ReviewsDetailBottomSheet {
            val fragment = ReviewsDetailBottomSheet()
            val bundle = Bundle().apply {
                putString(ARG_DOCUMENT_ID, documentId)
            }
            fragment.arguments = bundle
            return fragment
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = ReviewsDetailBottomsheetBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Get document ID from arguments
        val documentId = arguments?.getString(ARG_DOCUMENT_ID) ?: return

        // Show loading state
        binding.progressBar?.visibility = View.VISIBLE
        binding.bottomSheet.visibility = View.GONE

        // Fetch review from Firestore (using new collection name)
        db.collection("reviews").document(documentId).get()
            .addOnSuccessListener { document ->
                binding.progressBar?.visibility = View.GONE
                binding.bottomSheet.visibility = View.VISIBLE

                val review = document.toObject<Review>()
                if (review != null) {
                    // Fetch user data and populate review details
                    fetchUserDataAndPopulateReview(review)
                } else {
                    Toast.makeText(context, "Review not found", Toast.LENGTH_SHORT).show()
                    dismiss()
                }
            }
            .addOnFailureListener { e ->
                binding.progressBar?.visibility = View.GONE
                Toast.makeText(context, "Failed to load review: ${e.message}", Toast.LENGTH_SHORT).show()
                dismiss()
            }
    }

    private fun fetchUserDataAndPopulateReview(review: Review) {
        // Fetch user data from Users collection
        db.collection("Users").document(review.userId).get()
            .addOnSuccessListener { userDocument ->
                val userName = userDocument.getString("name") ?: "Anonymous"
                val userImageUrl = userDocument.getString("imageUrl") ?: ""

                // Populate review details with user data
                populateReviewDetails(review, userName, userImageUrl)
            }
            .addOnFailureListener { e ->
                // If user data fetch fails, still show review with default values
                populateReviewDetails(review, "Anonymous", "")
            }
    }

    private fun populateReviewDetails(review: Review, userName: String, userImageUrl: String) {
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

        // Set name
        binding.name.text = userName

        // Set date - convert Timestamp to formatted string
        val dateString = try {
            val sdf = SimpleDateFormat("dd MMM, yyyy", Locale.getDefault())
            sdf.format(review.timestamp.toDate())
        } catch (e: Exception) {
            "Unknown date"
        }
        binding.date.text = dateString

        // Set ratings using new field names
        binding.ratingOverallSafety.text = String.format("%.1f", review.overallSafety)
        binding.ratingCleanliness.text = String.format("%.1f", review.cleanliness)
        binding.ratingSuspiciousActivities.text = String.format("%.1f", review.suspiciousActivities)
        binding.ratingLighting.text = String.format("%.1f", review.lighting)

        // Set comment (feedback)
        binding.comment.text = review.feedback.ifEmpty { "No comment provided" }
    }

    override fun onDestroyView() {
        super.onDestroyView()
    }
}