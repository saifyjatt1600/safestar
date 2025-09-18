/*
package com.example.safestarr.dialogs

import android.Manifest
import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.util.Log
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.app.ActivityCompat
import com.example.safestarr.services.ApiService
import com.example.safestarr.dataModel.Notification
import com.example.safestarr.dataModel.NotificationRequest
import com.example.safestarr.dataModel.User
import com.example.safestarr.databinding.NotificationAlertBinding
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.security.Timestamp
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

class EmergencyAlert(
    private val ctx: Context,
    private val notification: Notification,
    private val onConfirm: () -> Unit
) {
    private val TAG = "EmergencyAlert"
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private val LOCATION_PERMISSION_REQUEST_CODE = 1002

    fun show() {
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(ctx)

        val dialog = Dialog(ctx)
        val binding = NotificationAlertBinding.inflate(LayoutInflater.from(ctx))
        dialog.setContentView(binding.root)
        dialog.setCancelable(false)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.setLayout(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )

        binding.txtTitle.text = notification.title.takeIf { it.isNotEmpty() } ?: "No Title"
        binding.txtDescription.text = notification.message.takeIf { it.isNotEmpty() } ?: "No Message"

        binding.icCross.setOnClickListener {
            dialog.dismiss()
        }

        binding.btnDone.setOnClickListener {
            try {
                val user = FirebaseAuth.getInstance().currentUser
                val uid = user?.uid ?: run {
                    Toast.makeText(ctx, "User not authenticated", Toast.LENGTH_SHORT).show()
                    dialog.dismiss()
                    return@setOnClickListener
                }
                val db = FirebaseFirestore.getInstance()

                db.collection("Users").document(uid).get()
                    .addOnSuccessListener { document ->
                        if (!document.exists()) {
                            Log.e(TAG, "User document does not exist for UID: $uid")
                            Toast.makeText(ctx, "User document not found", Toast.LENGTH_SHORT).show()
                            dialog.dismiss()
                            return@addOnSuccessListener
                        }

                        val userData = document.toUser()
                        if (userData == null) {
                            Log.e(TAG, "Failed to deserialize user data for UID: $uid")
                            Toast.makeText(ctx, "User data not found", Toast.LENGTH_SHORT).show()
                            dialog.dismiss()
                            return@addOnSuccessListener
                        }

                        Log.d(TAG, "Current user data: ${userData.name}")

                        val senderName = userData.name?.takeIf { it.isNotEmpty() } ?: "Unknown User"
                        val emergencyContacts = userData.selectedEmergencyContacts

                        Log.d(TAG, "Emergency contacts: $emergencyContacts")
                        if (emergencyContacts.isEmpty()) {
                            Log.w(TAG, "No emergency contacts found for UID: $uid")
                            Toast.makeText(ctx, "No Emergency Contact added yet", Toast.LENGTH_SHORT).show()
                            dialog.dismiss()
                            return@addOnSuccessListener
                        }

                        // Fetch current location
                        getCurrentLocation { latitude, longitude ->
                            var validContactFound = false
                            val pendingQueries = AtomicInteger(emergencyContacts.size)

                            emergencyContacts.forEach { contactUid ->
                                val newNotification = Notification(
                                    id = UUID.randomUUID().toString(),
                                    title = "Attention!",
                                    message = "$senderName has notified you about their current situation. Please check their current location and assist them as needed. Thank you.",
                                    isRead = false,
                                    timestamp = System.currentTimeMillis(),
                                    senderUid = uid,
                                    receiverUid = contactUid,
                                    latitude = latitude,
                                    longitude = longitude
                                )

                                // Fetch emergency contact's data to get their FCM token
                                db.collection("Users").document(contactUid).get()
                                    .addOnSuccessListener { contactDoc ->
                                        if (!contactDoc.exists()) {
                                            Log.w(TAG, "Contact document does not exist for UID: $contactUid")
                                        } else {
                                            Log.d(TAG, "Contact document data for $contactUid: ${contactDoc.data}")
                                            val contactData = contactDoc.toUser()
                                            if (contactData != null) {
                                                validContactFound = true

                                                // Store notification in Firestore for receiver
                                                db.collection("Notifications").document(newNotification.id)
                                                    .set(
                                                        mapOf(
                                                            "id" to newNotification.id,
                                                            "title" to newNotification.title,
                                                            "message" to newNotification.message,
                                                            "isRead" to newNotification.isRead,
                                                            "timestamp" to newNotification.timestamp,
                                                            "senderUid" to newNotification.senderUid,
                                                            "receiverUid" to newNotification.receiverUid,
                                                            "latitude" to newNotification.latitude,
                                                            "longitude" to newNotification.longitude
                                                        )
                                                    )
                                                    .addOnSuccessListener {
                                                        Log.d(TAG, "Notification stored in Firestore for receiver $contactUid: ${newNotification.id}")

                                                        // Send push notification using EMERGENCY CONTACT'S FCM token
                                                        val emergencyContactFcmToken = contactData.fcmToken
                                                        Log.d(TAG, "Emergency contact ($contactUid) FCM token: $emergencyContactFcmToken")

                                                        if (!emergencyContactFcmToken.isNullOrEmpty()) {
                                                            val retrofit = Retrofit.Builder()
                                                                .baseUrl("https://appistaan.com/cardioSpot/api/safestarr/")
                                                                .addConverterFactory(GsonConverterFactory.create())
                                                                .build()

                                                            val api = retrofit.create(ApiService::class.java)

                                                            CoroutineScope(Dispatchers.IO).launch {
                                                                try {
                                                                    val response = api.sendNotification(
                                                                        NotificationRequest(
                                                                            fcm_token = emergencyContactFcmToken,
                                                                            title = newNotification.title,
                                                                            body = newNotification.message,
                                                                            data = mapOf(
                                                                                "id" to newNotification.id,
                                                                                "title" to newNotification.title,
                                                                                "message" to newNotification.message,
                                                                                "timestamp" to newNotification.timestamp.toString(),
                                                                                "senderUid" to newNotification.senderUid,
                                                                                "receiverUid" to newNotification.receiverUid,
                                                                                "latitude" to newNotification.latitude.toString(),
                                                                                "longitude" to newNotification.longitude.toString()
                                                                            )
                                                                        )
                                                                    )
                                                                    if (response.isSuccessful) {
                                                                        Log.d(TAG, "Push notification sent successfully to emergency contact $contactUid")
                                                                    } else {
                                                                        Log.e(TAG, "Failed to send push notification to emergency contact $contactUid: ${response.code()}")
                                                                    }
                                                                } catch (e: Exception) {
                                                                    Log.e(TAG, "Exception sending push notification to emergency contact $contactUid: $e")
                                                                }
                                                            }
                                                        } else {
                                                            Log.w(TAG, "No FCM token available for emergency contact: $contactUid")
                                                        }
                                                    }
                                                    .addOnFailureListener { e ->
                                                        Log.e(TAG, "Failed to store notification in Firestore for $contactUid: $e")
                                                    }
                                            } else {
                                                Log.w(TAG, "No valid user data for emergency contact: $contactUid")
                                            }
                                        }
                                    }
                                    .addOnFailureListener { e ->
                                        Log.e(TAG, "Failed to fetch emergency contact data for $contactUid: $e")
                                    }
                                    .addOnCompleteListener {
                                        if (pendingQueries.decrementAndGet() == 0) {
                                            if (!validContactFound) {
                                                Log.w(TAG, "No valid emergency contacts found")
                                                Toast.makeText(ctx, "No valid emergency contacts found", Toast.LENGTH_SHORT).show()
                                            } else {
                                                Toast.makeText(ctx, "Emergency alert sent to all contacts", Toast.LENGTH_SHORT).show()
                                            }
                                            onConfirm()
                                            dialog.dismiss()
                                        }
                                    }
                            }
                        }
                    }
                    .addOnFailureListener { e ->
                        Log.e(TAG, "Failed to fetch user data: $e")
                        Toast.makeText(ctx, "Error fetching user data", Toast.LENGTH_SHORT).show()
                        dialog.dismiss()
                    }
            } catch (e: Exception) {
                Log.e(TAG, "Error in onConfirm: $e")
                Toast.makeText(ctx, "An error occurred", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            }
        }

        try {
            dialog.show()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to show dialog: $e")
        }
    }

    private fun getCurrentLocation(callback: (Double?, Double?) -> Unit) {
        if (ActivityCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
            ActivityCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            if (ctx is Activity) {
                ActivityCompat.requestPermissions(ctx, arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), LOCATION_PERMISSION_REQUEST_CODE)
            }
            callback(null, null)
            return
        }

        fusedLocationClient.lastLocation.addOnSuccessListener { location ->
            if (location != null) {
                callback(location.latitude, location.longitude)
            } else {
                Toast.makeText(ctx, "Unable to get current location", Toast.LENGTH_SHORT).show()
                callback(null, null)
            }
        }.addOnFailureListener {
            Toast.makeText(ctx, "Failed to get location: ${it.message}", Toast.LENGTH_SHORT).show()
            callback(null, null)
        }
    }

    private fun DocumentSnapshot.toUser(): User? {
        return try {
            Log.d(TAG, "Document data: ${data?.toString()}")

            val uid = getString("uid") ?: ""
            val email = getString("email") ?: ""
            val name = getString("name") ?: ""
            val password = getString("password") ?: ""
            val signupType = getString("signupType") ?: ""
            val status = try {
                when (val statusValue = get("status")) {
                    is Long -> statusValue.toInt()
                    is Int -> statusValue
                    is String -> statusValue.toIntOrNull() ?: 0
                    else -> 0
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error parsing status: $e")
                0
            }
            val userName = getString("userName") ?: ""
            val created = try {
                getTimestamp("created")
            } catch (e: Exception) {
                Log.e(TAG, "Error parsing created: $e")
                null
            }
            val updated = try {
                getTimestamp("updated")
            } catch (e: Exception) {
                Log.e(TAG, "Error parsing updated: $e")
                null
            }
            val about = getString("about") ?: ""
            val address = getString("address") ?: ""
            val fcmToken = getString("fcmToken") ?: ""
            val gender = getString("gender") ?: ""
            val imageUrl = getString("imageUrl") ?: ""
            val lat_lng = try {
                getGeoPoint("lat_lng")
            } catch (e: Exception) {
                Log.e(TAG, "Error parsing lat_lng: $e")
                null
            }
            val phoneCode = getString("phoneCode") ?: ""
            val phoneNo = getString("phoneNo") ?: ""
            val selectedConcerns = try {
                when (val concerns = get("selectedConcerns")) {
                    is List<*> -> concerns.filterIsInstance<String>()
                    is String -> concerns.split(",").map { it.trim() }
                    else -> emptyList()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error parsing selectedConcerns: $e")
                emptyList()
            }
            val selectedEmergencyContacts = try {
                when (val contacts = get("selectedEmergencyContacts")) {
                    is List<*> -> contacts.filterIsInstance<String>()
                    is String -> contacts.split(",").map { it.trim() }
                    else -> emptyList()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error parsing selectedEmergencyContacts: $e")
                emptyList()
            }
            val homeLocation = try {
                get("homeLocation") as? Map<String, Any>
            } catch (e: Exception) {
                Log.e(TAG, "Error parsing homeLocation: $e")
                null
            }
            val workLocation = try {
                get("workLocation") as? Map<String, Any>
            } catch (e: Exception) {
                Log.e(TAG, "Error parsing workLocation: $e")
                null
            }

            User(
                uid = uid,
                email = email,
                name = name,
                password = password,
                signupType = signupType,
                status = status,
                userName = userName,
                created = created,
                updated = updated,
                about = about,
                address = address,
                fcmToken = fcmToken,
                gender = gender,
                imageUrl = imageUrl,
                lat_lng = lat_lng,
                phoneCode = phoneCode,
                phoneNo = phoneNo,
                selectedConcerns = selectedConcerns,
                selectedEmergencyContacts = selectedEmergencyContacts,
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error mapping document to User: $e")
            null
        }
    }
}*/




package com.example.safestarr.dialogs

import android.Manifest
import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.util.Log
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.app.ActivityCompat
import com.example.safestarr.dataModel.Notification
import com.example.safestarr.dataModel.User
import com.example.safestarr.databinding.NotificationAlertBinding
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore

class EmergencyAlert(
    private val ctx: Context,
    private val notification: Notification,
    private val onConfirm: () -> Unit
) {
    private val TAG = "EmergencyAlert"
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private val LOCATION_PERMISSION_REQUEST_CODE = 1002

    fun show() {
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(ctx)

        val dialog = Dialog(ctx)
        val binding = NotificationAlertBinding.inflate(LayoutInflater.from(ctx))
        dialog.setContentView(binding.root)
        dialog.setCancelable(false)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.setLayout(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )

        binding.txtTitle.text = notification.title.takeIf { it.isNotEmpty() } ?: "No Title"
        binding.txtDescription.text = notification.message.takeIf { it.isNotEmpty() } ?: "No Message"

        binding.icCross.setOnClickListener {
            dialog.dismiss()
        }

        binding.btnDone.setOnClickListener {
            try {
                val user = FirebaseAuth.getInstance().currentUser
                val uid = user?.uid ?: run {
                    Toast.makeText(ctx, "User not authenticated", Toast.LENGTH_SHORT).show()
                    dialog.dismiss()
                    return@setOnClickListener
                }
                val db = FirebaseFirestore.getInstance()

                db.collection("Users").document(uid).get()
                    .addOnSuccessListener { document ->
                        if (!document.exists()) {
                            Log.e(TAG, "User document does not exist for UID: $uid")
                            Toast.makeText(ctx, "User document not found", Toast.LENGTH_SHORT).show()
                            dialog.dismiss()
                            return@addOnSuccessListener
                        }

                        val userData = document.toUser()
                        if (userData == null) {
                            Log.e(TAG, "Failed to deserialize user data for UID: $uid")
                            Toast.makeText(ctx, "User data not found", Toast.LENGTH_SHORT).show()
                            dialog.dismiss()
                            return@addOnSuccessListener
                        }

                        Log.d(TAG, "Current user data: ${userData.name}")

                        val emergencyContacts = userData.selectedEmergencyContacts
                        Log.d(TAG, "Emergency contacts: $emergencyContacts")
                        if (emergencyContacts.isEmpty()) {
                            Log.w(TAG, "No emergency contacts found for UID: $uid")
                            Toast.makeText(ctx, "No Emergency Contact added yet", Toast.LENGTH_SHORT).show()
                            dialog.dismiss()
                            return@addOnSuccessListener
                        }
                        onConfirm()
                        dialog.dismiss()
                    }
                    .addOnFailureListener { e ->
                        Log.e(TAG, "Failed to fetch user data: $e")
                        Toast.makeText(ctx, "Error fetching user data", Toast.LENGTH_SHORT).show()
                        dialog.dismiss()
                    }
            } catch (e: Exception) {
                Log.e(TAG, "Error in onConfirm: $e")
                Toast.makeText(ctx, "An error occurred", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            }
        }

        try {
            dialog.show()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to show dialog: $e")
        }
    }

    private fun getCurrentLocation(callback: (Double?, Double?) -> Unit) {
        if (ActivityCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
            ActivityCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            if (ctx is Activity) {
                ActivityCompat.requestPermissions(ctx, arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), LOCATION_PERMISSION_REQUEST_CODE)
            }
            callback(null, null)
            return
        }

        fusedLocationClient.lastLocation.addOnSuccessListener { location ->
            if (location != null) {
                callback(location.latitude, location.longitude)
            } else {
                Toast.makeText(ctx, "Unable to get current location", Toast.LENGTH_SHORT).show()
                callback(null, null)
            }
        }.addOnFailureListener {
            Toast.makeText(ctx, "Failed to get location: ${it.message}", Toast.LENGTH_SHORT).show()
            callback(null, null)
        }
    }

    private fun DocumentSnapshot.toUser(): User? {
        return try {
            Log.d(TAG, "Document data: ${data?.toString()}")

            val uid = getString("uid") ?: ""
            val email = getString("email") ?: ""
            val name = getString("name") ?: ""
            val password = getString("password") ?: ""
            val signupType = getString("signupType") ?: ""
            val status = try {
                when (val statusValue = get("status")) {
                    is Long -> statusValue.toInt()
                    is Int -> statusValue
                    is String -> statusValue.toIntOrNull() ?: 0
                    else -> 0
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error parsing status: $e")
                0
            }
            val userName = getString("userName") ?: ""
            val created = try {
                getTimestamp("created")
            } catch (e: Exception) {
                Log.e(TAG, "Error parsing created: $e")
                null
            }
            val updated = try {
                getTimestamp("updated")
            } catch (e: Exception) {
                Log.e(TAG, "Error parsing updated: $e")
                null
            }
            val about = getString("about") ?: ""
            val address = getString("address") ?: ""
            val fcmToken = getString("fcmToken") ?: ""
            val gender = getString("gender") ?: ""
            val imageUrl = getString("imageUrl") ?: ""
            val lat_lng = try {
                getGeoPoint("lat_lng")
            } catch (e: Exception) {
                Log.e(TAG, "Error parsing lat_lng: $e")
                null
            }
            val phoneCode = getString("phoneCode") ?: ""
            val phoneNo = getString("phoneNo") ?: ""
            val selectedConcerns = try {
                when (val concerns = get("selectedConcerns")) {
                    is List<*> -> concerns.filterIsInstance<String>()
                    is String -> concerns.split(",").map { it.trim() }
                    else -> emptyList()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error parsing selectedConcerns: $e")
                emptyList()
            }
            val selectedEmergencyContacts = try {
                when (val contacts = get("selectedEmergencyContacts")) {
                    is List<*> -> contacts.filterIsInstance<String>()
                    is String -> contacts.split(",").map { it.trim() }
                    else -> emptyList()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error parsing selectedEmergencyContacts: $e")
                emptyList()
            }
            val homeLocation = try {
                get("homeLocation") as? Map<String, Any>
            } catch (e: Exception) {
                Log.e(TAG, "Error parsing homeLocation: $e")
                null
            }
            val workLocation = try {
                get("workLocation") as? Map<String, Any>
            } catch (e: Exception) {
                Log.e(TAG, "Error parsing workLocation: $e")
                null
            }

            User(
                uid = uid,
                email = email,
                name = name,
                password = password,
                signupType = signupType,
                status = status,
                userName = userName,
                created = created,
                updated = updated,
                about = about,
                address = address,
                fcmToken = fcmToken,
                gender = gender,
                imageUrl = imageUrl,
                lat_lng = lat_lng,
                phoneCode = phoneCode,
                phoneNo = phoneNo,
                selectedConcerns = selectedConcerns,
                selectedEmergencyContacts = selectedEmergencyContacts,
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error mapping document to User: $e")
            null
        }
    }
}