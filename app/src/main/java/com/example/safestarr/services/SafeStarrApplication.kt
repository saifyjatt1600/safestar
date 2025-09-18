package com.example.safestarr

import android.app.Application
import android.content.Intent
import android.util.Log
import com.example.safestarr.services.NotificationListenerService
import com.google.firebase.auth.FirebaseAuth

class SafeStarrApplication : Application() {
    private val TAG = "SafeStarrApplication"

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "Application created")

        // Start notification listener service when app starts
        startNotificationService()
    }

    private fun startNotificationService() {
        try {
            // Check if user is authenticated before starting service
            val currentUser = FirebaseAuth.getInstance().currentUser
            if (currentUser != null) {
                val serviceIntent = Intent(this, NotificationListenerService::class.java)
                startService(serviceIntent)
                Log.d(TAG, "NotificationListenerService started from Application")
            } else {
                Log.d(TAG, "User not authenticated, service will start after login")

                // Add auth state listener to start service when user logs in
                FirebaseAuth.getInstance().addAuthStateListener { auth ->
                    if (auth.currentUser != null) {
                        val serviceIntent = Intent(this, NotificationListenerService::class.java)
                        startService(serviceIntent)
                        Log.d(TAG, "NotificationListenerService started after authentication")
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error starting NotificationListenerService: $e")
        }
    }
}