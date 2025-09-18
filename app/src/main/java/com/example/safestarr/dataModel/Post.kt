package com.example.safestarr.dataModel

import com.google.firebase.Timestamp
import java.io.Serializable

data class Post(
    val postId: String = "",
    val userId: String = "",
    val name: String = "",
    val userName: String = "",
    val userImageUrl: String? = null,
    val description: String = "",
    val imageUrl: String? = null,
    val location: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val timestamp: Timestamp? = null, // Nullable to prevent crashes
    val likeCount: Int = 0,
    val disLikeCount: Int = 0,
    val commentCount: Int = 0,
    val likedBy: List<String> = emptyList(),
    val disLikedBy: List<String> = emptyList(),
    val comments: List<String?> = emptyList() // Changed to List<String?> for nullable comments
) : Serializable