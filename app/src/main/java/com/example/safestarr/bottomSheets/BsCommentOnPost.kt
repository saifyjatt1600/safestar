package com.example.safestarr.bottomSheets

import android.annotation.SuppressLint
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.recyclerview.widget.LinearLayoutManager
import com.bumptech.glide.Glide
import com.example.safestarr.R
import com.example.safestarr.adapeters.CommentsAdapter
import com.example.safestarr.dataModel.Comment
import com.example.safestarr.dataModel.Post
import com.example.safestarr.databinding.BsCommentOnPostBinding
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.ktx.toObject
import java.util.Date
import java.util.concurrent.TimeUnit

class BsCommentOnPost : BottomSheetDialogFragment() {

    private lateinit var binding: BsCommentOnPostBinding
    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()
    private lateinit var post: Post
    private val comments = mutableListOf<Comment>()
    private lateinit var adapter: CommentsAdapter
    private val TAG = "BsCommentOnPost"

    companion object {
        private const val ARG_POST = "post"

        fun newInstance(post: Post): BsCommentOnPost {
            val args = Bundle().apply {
                putSerializable(ARG_POST, post)
            }
            return BsCommentOnPost().apply {
                arguments = args
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        binding = BsCommentOnPostBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        post = arguments?.getSerializable(ARG_POST) as Post
        Log.d(TAG, "Post loaded: ${post.postId}")
        setupViews()
        setupRecyclerView()
        fetchComments()
        setupClickListeners()
    }

    @SuppressLint("CheckResult")
    private fun setupViews() {
        // Fetch user name from Users collection
        db.collection("Users").document(post.userId).get()
            .addOnSuccessListener { document ->
                val name = document.getString("name") ?: "Unknown User"
                binding.name.text = name
                Log.d(TAG, "Fetched user name: $name for userId: ${post.userId}")
            }
            .addOnFailureListener { e ->
                binding.name.text = "Unknown User"
                Log.e(TAG, "Failed to fetch user name", e)
            }

        binding.userName.text = post.userName
        binding.time.text = post.timestamp?.toDate()?.let { formatTimestamp(it) } ?: "Just now"
        binding.location.text = post.location
        binding.description.text = post.description
        binding.likeCount.text = post.likeCount.toString()
        binding.disLikeCount.text = post.disLikeCount.toString()
        binding.commentCount.text = post.commentCount.toString()
        binding.allcomentsCount.text = "Comments (${post.commentCount})"

        // Set like/dislike drawables
        updateLikeDislikeDrawables()

        // Load profile image
        if (!post.userImageUrl.isNullOrEmpty()) {
            Log.d(TAG, "Loading profile image: ${post.userImageUrl}")
            Glide.with(requireContext())
                .load(post.userImageUrl)
                .placeholder(R.drawable.picture)
                .error(R.drawable.picture)
                .into(binding.ivProfile)
        } else {
            Log.d(TAG, "No profile image, using default")
            binding.ivProfile.setImageResource(R.drawable.picture)
        }

        // Load post image
        if (!post.imageUrl.isNullOrEmpty()) {
            Log.d(TAG, "Loading post image: ${post.imageUrl}")
            binding.imagePost.visibility = View.VISIBLE
            binding.cvImage?.visibility = View.VISIBLE
            Glide.with(requireContext())
                .load(post.imageUrl)
                .placeholder(R.drawable.profile_placeholder)
                .error(R.drawable.ic_person_placeholder)
                .into(binding.imagePost)
        } else {
            Log.d(TAG, "No post image, hiding view")
            binding.imagePost.visibility = View.GONE
            binding.cvImage?.visibility = View.GONE
        }
    }

    private fun setupRecyclerView() {
        adapter = CommentsAdapter(comments, auth.currentUser?.uid ?: "") { comment, isReply ->
            if (isReply) {
                db.collection("Users").document(comment.userId).get()
                    .addOnSuccessListener { document ->
                        val name = document.getString("name") ?: comment.userName
                        binding.commentBody.hint = "Replying to $name..."
                        binding.commentBody.tag = comment.commentId
                        Log.d(TAG, "Fetched name for reply: $name")
                    }
                    .addOnFailureListener { e ->
                        binding.commentBody.hint = "Replying to ${comment.userName}..."
                        binding.commentBody.tag = comment.commentId
                        Log.e(TAG, "Failed to fetch name for reply", e)
                    }
            }
        }
        binding.recyclerView.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerView.adapter = adapter
        Log.d(TAG, "RecyclerView initialized")
    }

    private fun fetchComments() {
        db.collection("Comments")
            .whereEqualTo("postId", post.postId)
            .orderBy("timestamp", Query.Direction.ASCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.e(TAG, "Error loading comments", error)
                    if (error is FirebaseFirestoreException && error.code == FirebaseFirestoreException.Code.FAILED_PRECONDITION) {
                        Toast.makeText(
                            requireContext(),
                            "Comment loading failed due to missing index. Please contact support.",
                            Toast.LENGTH_LONG
                        ).show()
                    } else {
                        Toast.makeText(requireContext(), "Error loading comments", Toast.LENGTH_SHORT).show()
                    }
                    return@addSnapshotListener
                }

                comments.clear()
                snapshot?.documents?.forEach { doc ->
                    val comment = doc.toObject<Comment>()?.copy(commentId = doc.id)
                    if (comment != null) {
                        comments.add(comment)
                        Log.d(TAG, "Comment fetched: ${comment.commentId}")
                    }
                }
                adapter.notifyDataSetChanged()
                Log.d(TAG, "Comments updated, count: ${comments.size}")
            }
    }

    private fun setupClickListeners() {
        binding.sendBtn.setOnClickListener {
            val commentText = binding.commentBody.text.toString().trim()
            if (commentText.isEmpty()) {
                Toast.makeText(requireContext(), "Comment cannot be empty", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val userId = auth.currentUser?.uid ?: run {
                Toast.makeText(requireContext(), "Please sign in to comment", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            db.collection("Users").document(userId).get()
                .addOnSuccessListener { document ->
                    val userName = document.getString("name") ?: "Anonymous"
                    val userImageUrl = document.getString("imageUrl") ?: ""

                    val parentCommentId = binding.commentBody.tag as? String
                    val mentionedUser = if (parentCommentId != null) {
                        comments.find { it.commentId == parentCommentId }?.userName
                    } else null

                    val comment = Comment(
                        postId = post.postId,
                        userId = userId,
                        userName = userName,
                        userImageUrl = userImageUrl,
                        text = commentText,
                        parentCommentId = parentCommentId,
                        mentionedUser = mentionedUser,
                        timestamp = System.currentTimeMillis()
                    )

                    db.collection("Comments").add(comment)
                        .addOnSuccessListener { docRef ->
                            Log.d(TAG, "Comment posted: ${comment.text}, ID: ${docRef.id}")
                            post = post.copy(commentCount = post.commentCount + 1)
                            binding.commentCount.text = post.commentCount.toString()
                            binding.allcomentsCount.text = "Comments (${post.commentCount})"
                            db.collection("Posts").document(post.postId)
                                .update("commentCount", post.commentCount)
                                .addOnSuccessListener {
                                    binding.commentBody.text.clear()
                                    binding.commentBody.tag = null
                                    binding.commentBody.hint = "Write a comment..."
                                    Log.d(TAG, "Comment count updated for post: ${post.postId}")
                                }
                                .addOnFailureListener { e ->
                                    Log.e(TAG, "Failed to update comment count", e)
                                    Toast.makeText(requireContext(), "Failed to update comment count", Toast.LENGTH_SHORT).show()
                                }
                        }
                        .addOnFailureListener { e ->
                            Log.e(TAG, "Failed to post comment", e)
                            Toast.makeText(requireContext(), "Failed to post comment", Toast.LENGTH_SHORT).show()
                        }
                }
                .addOnFailureListener { e ->
                    Log.e(TAG, "Failed to fetch user data", e)
                    Toast.makeText(requireContext(), "Failed to fetch user data", Toast.LENGTH_SHORT).show()
                }
        }

        binding.like.setOnClickListener {
            Log.d(TAG, "Like button clicked for post: ${post.postId}")
            togglePostLikeDislike(true)
        }

        binding.disLike.setOnClickListener {
            Log.d(TAG, "Dislike button clicked for post: ${post.postId}")
            togglePostLikeDislike(false)
        }
    }

    private fun togglePostLikeDislike(isLike: Boolean) {
        val userId = auth.currentUser?.uid ?: run {
            Toast.makeText(requireContext(), "Please sign in to like/dislike", Toast.LENGTH_SHORT).show()
            return
        }
        val postRef = db.collection("Posts").document(post.postId)

        db.runTransaction { transaction ->
            val snapshot = transaction.get(postRef)
            val currentPost = snapshot.toObject(Post::class.java) ?: run {
                Log.e(TAG, "Post not found in Firestore: ${post.postId}")
                return@runTransaction
            }

            val likedBy = currentPost.likedBy.toMutableList()
            val disLikedBy = currentPost.disLikedBy.toMutableList()
            var likeCount = currentPost.likeCount
            var disLikeCount = currentPost.disLikeCount

            if (isLike) {
                if (likedBy.contains(userId)) {
                    likedBy.remove(userId)
                    likeCount--
                    Log.d(TAG, "Unliked post: ${post.postId}")
                } else {
                    likedBy.add(userId)
                    likeCount++
                    if (disLikedBy.contains(userId)) {
                        disLikedBy.remove(userId)
                        disLikeCount--
                    }
                    Log.d(TAG, "Liked post: ${post.postId}")
                }
            } else {
                if (disLikedBy.contains(userId)) {
                    disLikedBy.remove(userId)
                    disLikeCount--
                    Log.d(TAG, "Undisliked post: ${post.postId}")
                } else {
                    disLikedBy.add(userId)
                    disLikeCount++
                    if (likedBy.contains(userId)) {
                        likedBy.remove(userId)
                        likeCount--
                    }
                    Log.d(TAG, "Disliked post: ${post.postId}")
                }
            }

            transaction.update(postRef, mapOf(
                "likeCount" to likeCount,
                "disLikeCount" to disLikeCount,
                "likedBy" to likedBy,
                "disLikedBy" to disLikedBy
            ))

            post = post.copy(
                likeCount = likeCount,
                disLikeCount = disLikeCount,
                likedBy = likedBy,
                disLikedBy = disLikedBy
            )
        }.addOnSuccessListener {
            Log.d(TAG, "Post reaction updated: like=$isLike, likeCount=${post.likeCount}, disLikeCount=${post.disLikeCount}")
            updateLikeDislikeDrawables()
            binding.likeCount.text = post.likeCount.toString()
            binding.disLikeCount.text = post.disLikeCount.toString()
        }.addOnFailureListener { e ->
            Log.e(TAG, "Failed to update reaction", e)
            Toast.makeText(requireContext(), "Failed to update reaction", Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateLikeDislikeDrawables() {
        val userId = auth.currentUser?.uid
        binding.like.setImageResource(
            if (userId != null && post.likedBy.contains(userId)) R.drawable.filled_like else R.drawable.like_post
        )
        binding.disLike.setImageResource(
            if (userId != null && post.disLikedBy.contains(userId)) R.drawable.filled_dislike else R.drawable.dislike_post
        )
        Log.d(TAG, "Like/Dislike drawables updated for post: ${post.postId}")
    }

    private fun formatTimestamp(date: Date): String {
        val now = Date()
        val diffInMillis = now.time - date.time
        val diffInMinutes = TimeUnit.MILLISECONDS.toMinutes(diffInMillis)
        val diffInHours = TimeUnit.MILLISECONDS.toHours(diffInMillis)
        val diffInDays = TimeUnit.MILLISECONDS.toDays(diffInMillis)

        return when {
            diffInMinutes < 60 -> "$diffInMinutes min ago"
            diffInHours < 24 -> if (diffInHours == 1L) "1 hour ago" else "$diffInHours hours ago"
            diffInDays < 30 -> if (diffInDays == 1L) "1 day ago" else "$diffInDays days ago"
            else -> {
                val months = (diffInDays / 30).toInt()
                if (months == 1) "1 month ago" else "$months months ago"
            }
        }
    }
}

