package com.example.safestarr.dataModel

import com.google.firebase.Timestamp

data class Feedback(
    val Id: String? = null,
    val dateAsked: Timestamp? = null,
    val email: String? = null,
    val feedback: String? = null,
    val name: String? = null,
    val reply: String? = null,
    val status: String? = "unread",
    val subject: String? = null,
    val uid: String? = null
)