package com.example.safestarr.dataModel

data class Comment(
    val commentId: String = "",
    val postId: String = "",
    val userId: String = "",
    val userName: String = "",
    val userImageUrl: String = "",
    val text: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val likeCount: Int = 0,
    val likedBy: List<String> = emptyList(),
    val parentCommentId: String? = null, // For replies
    val mentionedUser: String? = null // For @mentions
)