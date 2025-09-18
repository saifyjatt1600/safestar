package com.example.safestarr.dataModel

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "notification")
data class Notification(
    @PrimaryKey
    val id: String,
    val title: String,
    val message: String,
    val isRead: Boolean,
    val timestamp: Long,
    val senderUid: String,
    val receiverUid: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null
)