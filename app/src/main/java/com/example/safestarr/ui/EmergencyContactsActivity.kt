package com.example.safestarr.ui

import android.app.ProgressDialog
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.Button
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.example.safestarr.R
import com.example.safestarr.dataModel.Notification
import com.example.safestarr.databinding.ActivityEmergencyContactsBinding
import com.example.safestarr.dialogs.AddEmergencyContactsDialog
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import java.util.UUID

class EmergencyContactsActivity : AppCompatActivity() {

    private lateinit var btnAddContact: Button
    private lateinit var firestore: FirebaseFirestore
    private lateinit var auth: FirebaseAuth
    private lateinit var binding: ActivityEmergencyContactsBinding
    private val TAG = "EmergencyContactsActivity"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()

        binding = ActivityEmergencyContactsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        hideNavigationBar()

        btnAddContact = findViewById(R.id.btnSave)

        auth = FirebaseAuth.getInstance()
        firestore = FirebaseFirestore.getInstance()

        btnAddContact.setOnClickListener {
            showAddEmergencyContactDialog()
        }

        binding.ivBack.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }
    }

    private fun showAddEmergencyContactDialog() {
        val currentUserId = auth.currentUser?.uid ?: return

        AddEmergencyContactsDialog(this) { enteredUsername ->
            val loading = ProgressDialog(this).apply {
                setMessage("Checking user...")
                setCancelable(false)
                show()
            }

            firestore.collection("Users")
                .whereEqualTo("userName", enteredUsername)
                .get()
                .addOnSuccessListener { querySnapshot ->
                    loading.dismiss()
                    if (!querySnapshot.isEmpty) {
                        val userDoc = querySnapshot.documents[0]
                        val foundUserId = userDoc.id

                        if (foundUserId == currentUserId) {
                            Toast.makeText(this, "You cannot add yourself", Toast.LENGTH_SHORT).show()
                            return@addOnSuccessListener
                        }

                        val currentUserRef = firestore.collection("Users").document(currentUserId)

                        currentUserRef.get().addOnSuccessListener { currentUserDoc ->
                            val existingContacts = currentUserDoc.get("selectedEmergencyContacts") as? List<String> ?: emptyList()

                            if (existingContacts.contains(foundUserId)) {
                                Toast.makeText(this, "Already in your emergency contacts", Toast.LENGTH_SHORT).show()
                                return@addOnSuccessListener
                            }

                            val updatedContacts = existingContacts.toMutableList().apply {
                                add(foundUserId)
                            }

                            currentUserRef.update("selectedEmergencyContacts", updatedContacts)
                                .addOnSuccessListener {
                                    Toast.makeText(this, "Success", Toast.LENGTH_SHORT).show()
                                    Log.d("xyz", "Emergency contact added successfully")

                                    // Send notification to the newly added emergency contact
                                    sendEmergencyContactAddedNotification(currentUserId, foundUserId)

                                //    Toast.makeText(this, "Contact added", Toast.LENGTH_SHORT).show()
                                    startActivity(Intent(this, SaveDetailActivity::class.java))
                                    finish()
                                }
                                .addOnFailureListener { e ->
                                    Log.e(TAG, "Failed to add emergency contact: $e")
                                    Toast.makeText(this, "Failed to save: ${e.message}", Toast.LENGTH_SHORT).show()
                                }
                        }
                    } else {
                        Toast.makeText(this, "User not found", Toast.LENGTH_SHORT).show()
                    }
                }
                .addOnFailureListener { e ->
                    loading.dismiss()
                    Log.e(TAG, "Error searching user: $e")
                    Toast.makeText(this, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
                }
        }.show()
    }

    private fun sendEmergencyContactAddedNotification(senderUid: String, receiverUid: String) {
        Log.d(TAG, "Sending emergency contact notification from $senderUid to $receiverUid")

        firestore.collection("Users").document(senderUid).get()
            .addOnSuccessListener { senderDoc ->
                if (!senderDoc.exists()) {
                    Log.e(TAG, "Sender document does not exist for UID: $senderUid")
                    return@addOnSuccessListener
                }

                val senderName = senderDoc.getString("name")?.takeIf { it.isNotEmpty() }
                    ?: senderDoc.getString("userName")?.takeIf { it.isNotEmpty() }
                    ?: "Unknown User"

                Log.d(TAG, "Sender name: $senderName")

                // Create notification for the receiver
                val notification = Notification(
                    id = UUID.randomUUID().toString(),
                    title = "Emergency Contact Added!",
                    message = "You have been added as an emergency contact by $senderName. Please stay alert for any emergency notifications.",
                    isRead = false,
                    timestamp = System.currentTimeMillis(),
                    senderUid = senderUid,
                    latitude = null,
                    longitude = null
                )

                // Store notification in Firestore
                firestore.collection("Notifications").document(notification.id)
                    .set(
                        mapOf(
                            "id" to notification.id,
                            "title" to notification.title,
                            "message" to notification.message,
                            "isRead" to notification.isRead,
                            "timestamp" to notification.timestamp,
                            "senderUid" to notification.senderUid,
                            "receiverUid" to receiverUid,
                            "latitude" to notification.latitude,
                            "longitude" to notification.longitude
                        )
                    )
                    .addOnSuccessListener {
                        Log.d(TAG, "Emergency contact notification stored successfully for receiver: $receiverUid")
                    }
                    .addOnFailureListener { e ->
                        Log.e(TAG, "Failed to store emergency contact notification: $e")
                    }
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Failed to fetch sender data for notification: $e")
            }
    }

    private fun hideNavigationBar() {
        window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                )
    }
}