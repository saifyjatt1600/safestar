package com.example.safestarr.dataModel

data class NotificationRequest (
    val fcm_token: String,
    val title: String,
    val body: String,
    val data: Map<String, String>
)