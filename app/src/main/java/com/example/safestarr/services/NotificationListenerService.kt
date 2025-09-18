package com.example.safestarr.services

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.util.Log
import com.example.safestarr.dataModel.Notification
import com.example.safestarr.utils.NotificationDatabase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.UUID

class NotificationListenerService : Service() {
    private val TAG = "NotificationListenerService"
    private val coroutineScope = CoroutineScope(Dispatchers.IO)
    private var listenerRegistration: ListenerRegistration? = null

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(TAG, "NotificationListenerService started for uid: ${FirebaseAuth.getInstance().currentUser?.uid}")
        startNotificationListener()
        return START_STICKY
    }

    private fun startNotificationListener() {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: run {
            Log.w(TAG, "No authenticated user, stopping listener")
            stopSelf()
            return
        }

        Log.d(TAG, "Setting up Firestore listener for receiverUid: $uid")
        val db = FirebaseFirestore.getInstance()

        // Remove any existing listener
        listenerRegistration?.remove()

        listenerRegistration = db.collection("Notifications")
            .whereEqualTo("receiverUid", uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.e(TAG, "Firestore listener error: $error")
                    return@addSnapshotListener
                }

                if (snapshot == null) {
                    Log.w(TAG, "Received null snapshot")
                    return@addSnapshotListener
                }

                Log.d(TAG, "Firestore snapshot received, total documents: ${snapshot.documents.size}, changes: ${snapshot.documentChanges.size}")

                snapshot.documentChanges.forEach { change ->
                    Log.d(TAG, "Document change type: ${change.type}, id: ${change.document.id}")
                    Log.d(TAG, "Document data: ${change.document.data}")

                    when (change.type) {
                        com.google.firebase.firestore.DocumentChange.Type.ADDED -> {
                            val notification = try {
                                val doc = change.document
                                Notification(
                                    id = doc.getString("id") ?: UUID.randomUUID().toString(),
                                    title = doc.getString("title") ?: "No Title",
                                    message = doc.getString("message") ?: "No Message",
                                    isRead = doc.getBoolean("isRead") == true,
                                    timestamp = doc.getLong("timestamp") ?: System.currentTimeMillis(),
                                    senderUid = doc.getString("senderUid") ?: "",
                                    latitude = doc.getDouble("latitude"),
                                    longitude = doc.getDouble("longitude")
                                )
                            } catch (e: Exception) {
                                Log.e(TAG, "Error parsing notification: $e")
                                return@forEach
                            }

                            Log.d(TAG, "Parsed notification: $notification")

                            coroutineScope.launch {
                                try {
                                    // Check if notification already exists to avoid duplicates
                                    val existingNotification = NotificationDatabase.getDatabase(this@NotificationListenerService)
                                        .notificationDao()
                                        .getNotificationById(notification.id)

                                    if (existingNotification == null) {
                                        NotificationDatabase.getDatabase(this@NotificationListenerService)
                                            .notificationDao()
                                            .insert(notification)
                                        Log.d(TAG, "Notification inserted into receiver's Room: ${notification.id}")
                                    } else {
                                        Log.d(TAG, "Notification already exists in Room: ${notification.id}")
                                    }
                                } catch (e: Exception) {
                                    Log.e(TAG, "Error inserting notification into Room: $e")
                                }
                            }
                        }
                        com.google.firebase.firestore.DocumentChange.Type.MODIFIED -> {
                            Log.d(TAG, "Notification modified: ${change.document.id}")
                        }
                        com.google.firebase.firestore.DocumentChange.Type.REMOVED -> {
                            Log.d(TAG, "Notification removed: ${change.document.id}")
                        }
                    }
                }
            }

        Log.d(TAG, "Firestore listener setup complete")
    }

    override fun onDestroy() {
        super.onDestroy()
        listenerRegistration?.remove()
        Log.d(TAG, "NotificationListenerService destroyed")
    }
}

