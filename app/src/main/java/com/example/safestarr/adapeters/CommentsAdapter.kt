package com.example.safestarr.adapeters

import android.text.SpannableString
import android.text.Spanned
import android.text.style.StyleSpan
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.example.safestarr.R
import com.example.safestarr.dataModel.Comment
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Date
import java.util.concurrent.TimeUnit

class CommentsAdapter(
    private val comments: MutableList<Comment>,
    private val currentUserId: String,
    private val onReplyClick: (Comment, Boolean) -> Unit
) : RecyclerView.Adapter<CommentsAdapter.CommentViewHolder>() {

    private val db = FirebaseFirestore.getInstance()
    private val TAG = "CommentsAdapter"

    inner class CommentViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val ivProfile: ImageView = itemView.findViewById(R.id.ivProfile)
        val name: TextView = itemView.findViewById(R.id.name)
        val time: TextView = itemView.findViewById(R.id.time)
        val comment: TextView = itemView.findViewById(R.id.comment)
        val likeComment: ImageView = itemView.findViewById(R.id.likeComment)
        val likeCommentCount: TextView = itemView.findViewById(R.id.likeCommentCount)
        val reply: TextView = itemView.findViewById(R.id.reply)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CommentViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_comments_post, parent, false)
        Log.d(TAG, "Creating view holder for comment")
        return CommentViewHolder(view)
    }

    override fun onBindViewHolder(holder: CommentViewHolder, position: Int) {
        val comment = comments[position]
        Log.d(TAG, "Binding comment: ${comment.commentId}")

        // Fetch user name from Users collection
        db.collection("Users").document(comment.userId).get()
            .addOnSuccessListener { document ->
                val name = document.getString("name") ?: comment.userName
                holder.name.text = name
                Log.d(TAG, "Fetched user name: $name for userId: ${comment.userId}")
            }
            .addOnFailureListener { e ->
                holder.name.text = comment.userName
                Log.e(TAG, "Failed to fetch user name", e)
            }

        // Load profile image
        if (!comment.userImageUrl.isNullOrEmpty()) {
            Log.d(TAG, "Loading profile image: ${comment.userImageUrl}")
            Glide.with(holder.itemView.context)
                .load(comment.userImageUrl)
                .placeholder(R.drawable.picture)
                .error(R.drawable.picture)
                .into(holder.ivProfile)
        } else {
            Log.d(TAG, "No profile image, using default")
            holder.ivProfile.setImageResource(R.drawable.picture)
        }

        holder.time.text = formatTimestamp(Date(comment.timestamp))
        holder.likeCommentCount.text = comment.likeCount.toString()
        // Set drawable based on like state
        holder.likeComment.setImageResource(
            if (comment.likedBy.contains(currentUserId)) R.drawable.filled_like_heart
            else R.drawable.heart_like
        )

        // Format comment text with mention
        if (comment.mentionedUser != null) {
            // Fetch mentioned user's name
            db.collection("Users").document(comment.parentCommentId?.let { parentId ->
                comments.find { it.commentId == parentId }?.userId
            } ?: comment.userId).get()
                .addOnSuccessListener { document ->
                    val mentionedName = document.getString("name") ?: comment.mentionedUser
                    val mention = "@$mentionedName "
                    val fullText = "$mention${comment.text}"
                    val spannable = SpannableString(fullText)
                    spannable.setSpan(
                        StyleSpan(android.graphics.Typeface.BOLD),
                        0,
                        mention.length,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                    holder.comment.text = spannable
                    Log.d(TAG, "Fetched mentioned user name: $mentionedName")
                }
                .addOnFailureListener { e ->
                    val mention = "@${comment.mentionedUser} "
                    val fullText = "$mention${comment.text}"
                    val spannable = SpannableString(fullText)
                    spannable.setSpan(
                        StyleSpan(android.graphics.Typeface.BOLD),
                        0,
                        mention.length,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                    holder.comment.text = spannable
                    Log.e(TAG, "Failed to fetch mentioned user name", e)
                }
        } else {
            holder.comment.text = comment.text
        }

        // Like comment
        holder.likeComment.setOnClickListener {
            Log.d(TAG, "Like clicked for comment: ${comment.commentId}")
            toggleCommentLike(comment, position, holder)
        }

        // Reply to comment
        holder.reply.setOnClickListener {
            Log.d(TAG, "Reply clicked for comment: ${comment.commentId}")
            onReplyClick(comment, true)
        }
    }

    private fun toggleCommentLike(comment: Comment, position: Int, holder: CommentViewHolder) {
        val commentRef = db.collection("Comments").document(comment.commentId)

        db.runTransaction { transaction ->
            val snapshot = transaction.get(commentRef)
            val currentComment = snapshot.toObject(Comment::class.java)
                ?: throw IllegalStateException("Comment not found")

            val serverLikedBy = currentComment.likedBy.toMutableList()
            var serverLikeCount = currentComment.likeCount

            if (serverLikedBy.contains(currentUserId)) {
                serverLikedBy.remove(currentUserId)
                serverLikeCount--
                Log.d(TAG, "Unliked comment ${comment.commentId}, new likeCount: $serverLikeCount")
            } else {
                serverLikedBy.add(currentUserId)
                serverLikeCount++
                Log.d(TAG, "Liked comment ${comment.commentId}, new likeCount: $serverLikeCount")
            }

            transaction.update(commentRef, mapOf(
                "likeCount" to serverLikeCount,
                "likedBy" to serverLikedBy
            ))

            // Update local comment
            comments[position] = currentComment.copy(
                likeCount = serverLikeCount,
                likedBy = serverLikedBy
            )
        }.addOnSuccessListener {
            Log.d(TAG, "Comment like updated in Firestore: ${comment.commentId}")
            // Update UI after successful Firestore update
            holder.likeCommentCount.text = comments[position].likeCount.toString()
            holder.likeComment.setImageResource(
                if (comments[position].likedBy.contains(currentUserId)) R.drawable.filled_like_heart
                else R.drawable.heart_like
            )
            notifyItemChanged(position)
        }.addOnFailureListener { e ->
            Log.e(TAG, "Failed to update comment like in Firestore", e)
            Toast.makeText(
                holder.itemView.context,
                "Failed to update comment like",
                Toast.LENGTH_SHORT
            ).show()
            // Revert UI to original comment state on failure
            holder.likeCommentCount.text = comment.likeCount.toString()
            holder.likeComment.setImageResource(
                if (comment.likedBy.contains(currentUserId)) R.drawable.filled_like_heart
                else R.drawable.heart_like
            )
            notifyItemChanged(position)
        }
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

    override fun getItemCount(): Int = comments.size
}