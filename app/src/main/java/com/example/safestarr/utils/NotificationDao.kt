package com.example.safestarr.utils

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.safestarr.dataModel.Notification
import kotlinx.coroutines.flow.Flow

@Dao
interface NotificationDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(notification: Notification)

    @Query("SELECT * FROM notification ORDER BY timestamp DESC")
    fun getAllNotifications(): Flow<List<Notification>>

    // New method to get notifications by receiver UID
    @Query("SELECT * FROM notification WHERE receiverUid = :receiverUid ORDER BY timestamp DESC")
    fun getNotificationsByReceiverUid(receiverUid: String): Flow<List<Notification>>

    @Query("UPDATE notification SET isRead = :isRead WHERE id = :id")
    suspend fun updateReadStatus(id: String, isRead: Boolean)

    @Query("SELECT * FROM notification WHERE id = :id")
    suspend fun getNotificationById(id: String): Notification?

    @Delete
    suspend fun deleteNotification(notification: Notification)

    // Additional method to get unread notifications count for a specific user
    @Query("SELECT COUNT(*) FROM notification WHERE receiverUid = :receiverUid AND isRead = 0")
    suspend fun getUnreadNotificationCount(receiverUid: String): Int

    // Method to mark all notifications as read for a specific user
    @Query("UPDATE notification SET isRead = 1 WHERE receiverUid = :receiverUid")
    suspend fun markAllAsRead(receiverUid: String)
}