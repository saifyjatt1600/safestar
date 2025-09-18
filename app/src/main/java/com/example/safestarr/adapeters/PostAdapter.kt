package com.example.safestarr.adapeters

import android.content.Intent
import android.util.Log
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import androidx.cardview.widget.CardView
import androidx.fragment.app.FragmentActivity
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.example.safestarr.R
import com.example.safestarr.bottomSheets.BsCommentOnPost
import com.example.safestarr.dataModel.Post
import com.example.safestarr.dialogs.DialogDeletePost
import com.example.safestarr.ui.EditPostActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Date
import java.util.concurrent.TimeUnit

class PostAdapter(private val posts: MutableList<Post>) : RecyclerView.Adapter<PostAdapter.PostViewHolder>() {

    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()
    private val TAG = "PostAdapter"

    inner class PostViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val ivProfile: ImageView = itemView.findViewById(R.id.ivProfile)
        val tvName: TextView = itemView.findViewById(R.id.name)
        val tvUserName: TextView = itemView.findViewById(R.id.username)
        val tvTime: TextView = itemView.findViewById(R.id.time)
        val ivMore: ImageView = itemView.findViewById(R.id.more)
        val tvLocation: TextView = itemView.findViewById(R.id.location)
        val tvDescription: TextView = itemView.findViewById(R.id.description)
        val cvImage: CardView = itemView.findViewById(R.id.cvImage)
        val ivPostImage: ImageView = itemView.findViewById(R.id.imagePost)
        val ivLike: ImageView = itemView.findViewById(R.id.like)
        val tvLikeCount: TextView = itemView.findViewById(R.id.likeCount)
        val ivDisLike: ImageView = itemView.findViewById(R.id.disLike)
        val tvDisLikeCount: TextView = itemView.findViewById(R.id.disLikeCount)
        val ivComment: ImageView = itemView.findViewById(R.id.comment)
        val tvCommentCount: TextView = itemView.findViewById(R.id.commentCount)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PostViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_post, parent, false)
        Log.d(TAG, "Creating view holder")
        return PostViewHolder(view)
    }

    override fun onBindViewHolder(holder: PostViewHolder, position: Int) {
        val post = posts[position]
        val userId = auth.currentUser?.uid
        Log.d(TAG, "Binding post: ${post.postId}, hasImage: ${!post.imageUrl.isNullOrEmpty()}")

        // Fetch user name
        db.collection("Users").document(post.userId).get()
            .addOnSuccessListener { document ->
                val name = document.getString("name") ?: "Unknown User"
                holder.tvName.text = name
                Log.d(TAG, "Fetched user name: $name for post: ${post.postId}")
            }
            .addOnFailureListener { e ->
                holder.tvName.text = "Unknown User"
                Log.e(TAG, "Failed to fetch user name for post: ${post.postId}", e)
            }

        holder.tvUserName.text = post.userName
        holder.tvTime.text = post.timestamp?.toDate()?.let { formatTimestamp(it) } ?: "Just now"
        holder.tvLocation.text = post.location
        holder.tvDescription.text = post.description
        holder.tvLikeCount.text = post.likeCount.toString()
        holder.tvDisLikeCount.text = post.disLikeCount.toString()
        holder.tvCommentCount.text = post.commentCount.toString()

        // Load profile image
        if (!post.userImageUrl.isNullOrEmpty()) {
            Log.d(TAG, "Loading profile image: ${post.userImageUrl}")
            Glide.with(holder.itemView.context)
                .load(post.userImageUrl)
                .placeholder(R.drawable.picture)
                .error(R.drawable.picture)
                .into(holder.ivProfile)
        } else {
            Log.d(TAG, "No profile image, using default")
            Glide.with(holder.itemView.context)
                .load(R.drawable.picture)
                .into(holder.ivProfile)
        }

        // Load post image
        if (!post.imageUrl.isNullOrEmpty()) {
            Log.d(TAG, "Showing post image: ${post.imageUrl}")
            holder.cvImage.visibility = View.VISIBLE
            holder.ivPostImage.visibility = View.VISIBLE
            Glide.with(holder.itemView.context)
                .load(post.imageUrl)
                .placeholder(R.drawable.profile_placeholder)
                .error(R.drawable.ic_person_placeholder)
                .into(holder.ivPostImage)
        } else {
            Log.d(TAG, "Hiding post image for post: ${post.postId}")
            holder.cvImage.visibility = View.GONE
            holder.ivPostImage.visibility = View.GONE
        }

        // Ensure layoutPostReaction is visible
        holder.itemView.findViewById<LinearLayout>(R.id.layoutPostReaction).visibility = View.VISIBLE

        // Set like/dislike drawables
        updateLikeDislikeDrawables(holder, post, userId)

        holder.ivLike.setOnClickListener {
            if (userId != null) {
                Log.d(TAG, "Like clicked for post: ${post.postId}")
                toggleLikeDislike(post, userId, isLike = true, position, holder)
            } else {
                Log.w(TAG, "User not authenticated, cannot like post: ${post.postId}")
            }
        }

        holder.ivDisLike.setOnClickListener {
            if (userId != null) {
                Log.d(TAG, "Dislike clicked for post: ${post.postId}")
                toggleLikeDislike(post, userId, isLike = false, position, holder)
            } else {
                Log.w(TAG, "User not authenticated, cannot dislike post: ${post.postId}")
            }
        }

        holder.ivComment.setOnClickListener {
            Log.d(TAG, "Comment clicked for post: ${post.postId}")
            val fragment = BsCommentOnPost.newInstance(post)
            fragment.show((holder.itemView.context as FragmentActivity).supportFragmentManager, "BsCommentOnPost")
        }

        holder.ivMore.setOnClickListener {
            Log.d(TAG, "More clicked for post: ${post.postId}")
            if (post.userId == userId) {
                showPopupMenu(it, post, holder)
            } else {
                Log.d(TAG, "User ${userId} is not the owner of post ${post.postId}, hiding popup")
            }
        }
    }

    private fun showPopupMenu(view: View, post: Post, holder: PostViewHolder) {
        val popup = PopupMenu(view.context, view, Gravity.END, 0, R.style.CustomPopupMenu)
        popup.menu.add(0, 1, 0, "Edit")
        popup.menu.add(0, 2, 1, "Delete")
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> {
                    Log.d(TAG, "Edit selected for post: ${post.postId}")
                    val intent = Intent(view.context, EditPostActivity::class.java).apply {
                        putExtra("postId", post.postId)
                    }
                    view.context.startActivity(intent)
                    true
                }
                2 -> {
                    Log.d(TAG, "Delete selected for post: ${post.postId}")
                    val dialog = DialogDeletePost.newInstance(post) { postId ->
                        synchronized(posts) {
                            val index = posts.indexOfFirst { it.postId == postId }
                            if (index != -1) {
                                posts.removeAt(index)
                                notifyItemRemoved(index)
                                Log.d(TAG, "Post deleted from adapter: $postId at index: $index")
                            } else {
                                Log.w(TAG, "Post not found in adapter: $postId")
                            }
                        }
                    }
                    dialog.show((holder.itemView.context as FragmentActivity).supportFragmentManager, "DialogDeletePost")
                    true
                }
                else -> false
            }
        }
        popup.show()
    }

    private fun updateLikeDislikeDrawables(holder: PostViewHolder, post: Post, userId: String?) {
        holder.ivLike.setImageResource(
            if (post.likedBy.contains(userId)) R.drawable.filled_like else R.drawable.like_post
        )
        holder.ivDisLike.setImageResource(
            if (post.disLikedBy.contains(userId)) R.drawable.filled_dislike else R.drawable.dislike_post
        )
        Log.d(TAG, "Updated drawables for post: ${post.postId}, likedByUser: ${post.likedBy.contains(userId)}, dislikedByUser: ${post.disLikedBy.contains(userId)}")
    }

    private fun toggleLikeDislike(post: Post, userId: String, isLike: Boolean, position: Int, holder: PostViewHolder) {
        val postRef = db.collection("Posts").document(post.postId)
        db.runTransaction { transaction ->
            val snapshot = transaction.get(postRef)
            val postData = snapshot.toObject(Post::class.java) ?: run {
                Log.e(TAG, "Post not found in Firestore: ${post.postId}")
                return@runTransaction
            }

            val likedBy = postData.likedBy.toMutableList()
            val disLikedBy = postData.disLikedBy.toMutableList()
            var likeCount = postData.likeCount
            var disLikeCount = postData.disLikeCount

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

            posts[position] = post.copy(
                likeCount = likeCount,
                disLikeCount = disLikeCount,
                likedBy = likedBy,
                disLikedBy = disLikedBy
            )
        }.addOnSuccessListener {
            Log.d(TAG, "Transaction succeeded for post: ${post.postId}, likeCount: ${posts[position].likeCount}, disLikeCount: ${posts[position].disLikeCount}")
            updateLikeDislikeDrawables(holder, posts[position], userId)
            notifyItemChanged(position)
        }.addOnFailureListener { e ->
            Log.e(TAG, "Transaction failed for post: ${post.postId}", e)
        }
    }

    override fun getItemCount(): Int = posts.size

    private fun formatTimestamp(date: Date): String {
        val now = Date()
        val diffInMillis = now.time - date.time
        val diffInSeconds = TimeUnit.MILLISECONDS.toSeconds(diffInMillis)
        val diffInMinutes = TimeUnit.MILLISECONDS.toMinutes(diffInMillis)
        val diffInHours = TimeUnit.MILLISECONDS.toHours(diffInMillis)
        val diffInDays = TimeUnit.MILLISECONDS.toDays(diffInMillis)

        return when {
            diffInSeconds < 60 -> "now"
            diffInMinutes < 60 -> "$diffInMinutes min ago"
            diffInHours < 24 -> if (diffInHours == 1L) "1 hour ago" else "$diffInHours hours ago"
            diffInDays < 30 -> if (diffInDays == 1L) "1 day ago" else "$diffInDays days ago"
            diffInDays < 365 -> {
                val months = (diffInDays / 30).toInt()
                if (months == 1) "1 month ago" else "$months months ago"
            }
            else -> {
                val years = (diffInDays / 365).toInt()
                if (years == 1) "1 year ago" else "$years years ago"
            }
        }
    }
}