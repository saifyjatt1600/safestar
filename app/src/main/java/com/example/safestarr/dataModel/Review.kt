package com.example.safestarr.dataModel

import com.google.firebase.Timestamp

data class Review(
    val averageRating: Double = 0.0,
    val cleanliness: Double = 0.0,
    val feedback: String = "",
    val id: String = "",
    val lighting: Double = 0.0,
    val locationId: String = "",
    val locationType: String = "",
    val overallSafety: Double = 0.0,
    val suspiciousActivities: Double = 0.0,
    val timestamp: Timestamp = Timestamp.now(),
    val userId: String = ""
)