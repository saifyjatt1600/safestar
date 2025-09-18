package com.example.safestarr.ui

import android.Manifest
import android.app.ProgressDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.safestarr.adapeters.EmergencyContactsAdapter
import com.example.safestarr.dataModel.User
import com.example.safestarr.databinding.ActivitySaveDetailBinding
import com.example.safestarr.dialogs.AddEmergencyContactsDialog
import com.example.safestarr.dialogs.DeleteEmergencyContactDialog
import com.example.safestarr.utils.SharedPref
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions

class SaveDetailActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySaveDetailBinding
    private lateinit var adapter: EmergencyContactsAdapter
    private lateinit var firestore: FirebaseFirestore
    private lateinit var auth: FirebaseAuth
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var sharedPref: SharedPref
    private val TAG = "SaveDetailActivity"
    private var allUserDocs: MutableList<DocumentSnapshot> = mutableListOf()
    private val LOCATION_PERMISSION_REQUEST_CODE = 1001

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivitySaveDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)

        firestore = FirebaseFirestore.getInstance()
        auth = FirebaseAuth.getInstance()
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        sharedPref = SharedPref(this)

        setupRecyclerView()
        hideNavigationBar()
        fetchEmergencyContacts()
        listenClicks()
    }

    private fun setupRecyclerView() {
        adapter = EmergencyContactsAdapter(emptyList()) { contactId ->
            deleteContact(contactId)
        }
        binding.rvContatcs.layoutManager = LinearLayoutManager(this)
        binding.rvContatcs.adapter = adapter
    }

    private fun fetchEmergencyContacts() {
        val currentUserId = auth.currentUser?.uid ?: run {
            Toast.makeText(this, "User not authenticated", Toast.LENGTH_SHORT).show()
            Log.w(TAG, "Current user ID is null, cannot fetch emergency contacts")
            return
        }

        firestore.collection("Users").document(currentUserId)
            .get()
            .addOnSuccessListener { document ->
                val contactIds = document.get("selectedEmergencyContacts") as? List<String> ?: emptyList()

                if (contactIds.isEmpty()) {
                    Toast.makeText(this, "No emergency contacts added.", Toast.LENGTH_SHORT).show()
                    return@addOnSuccessListener
                }

                firestore.collection("Users")
                    .whereIn(FieldPath.documentId(), contactIds)
                    .get()
                    .addOnSuccessListener { result ->
                        allUserDocs.clear()
                        allUserDocs.addAll(result.documents)
                        adapter.updateList(allUserDocs)
                    }
                    .addOnFailureListener { e ->
                        Toast.makeText(this, "Failed to load contacts: ${e.message}", Toast.LENGTH_SHORT).show()
                        Log.e(TAG, "Error fetching emergency contacts: $e")
                    }
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Failed to load user data: ${e.message}", Toast.LENGTH_SHORT).show()
                Log.e(TAG, "Error fetching user document: $e")
            }
    }

    private fun deleteContact(contactId: String) {
        DeleteEmergencyContactDialog(this) {
            val currentUserId = auth.currentUser?.uid ?: run {
                Toast.makeText(this, "User not authenticated", Toast.LENGTH_SHORT).show()
                Log.w(TAG, "Current user ID is null, cannot delete contact")
                return@DeleteEmergencyContactDialog
            }

            firestore.collection("Users").document(currentUserId)
                .get()
                .addOnSuccessListener { userDoc ->
                    val existingContacts = userDoc.get("selectedEmergencyContacts") as? MutableList<String> ?: mutableListOf()
                    if (existingContacts.remove(contactId)) {
                        firestore.collection("Users").document(currentUserId)
                            .update("selectedEmergencyContacts", existingContacts)
                            .addOnSuccessListener {
                                Toast.makeText(this, "Contact removed", Toast.LENGTH_SHORT).show()
                                fetchEmergencyContacts()
                            }
                            .addOnFailureListener { e ->
                                Toast.makeText(this, "Failed to delete: ${e.message}", Toast.LENGTH_SHORT).show()
                                Log.e(TAG, "Error updating emergency contacts: $e")
                            }
                    } else {
                        Toast.makeText(this, "Contact not found in list", Toast.LENGTH_SHORT).show()
                        Log.w(TAG, "Contact ID $contactId not found in emergency contacts")
                    }
                }
                .addOnFailureListener { e ->
                    Toast.makeText(this, "Failed to load user data: ${e.message}", Toast.LENGTH_SHORT).show()
                    Log.e(TAG, "Error fetching user document for delete: $e")
                }
        }.show()
    }

    private fun listenClicks() {
        binding.ivBack.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        binding.fb.setOnClickListener {
            showAddEmergencyContactDialog()
        }

        binding.txtSaveDetail.setOnClickListener {
            val currentUserId = auth.currentUser?.uid ?: run {
                Toast.makeText(this, "User not authenticated", Toast.LENGTH_SHORT).show()
                Log.w(TAG, "Current user ID is null, cannot save details")
                return@setOnClickListener
            }

            val loadingDialog = ProgressDialog(this).apply {
                setMessage("Saving Details...")
                setCancelable(false)
                show()
            }

            // Update user status to 4
            val user = sharedPref.getUserProfile()
            val updatedUser = user?.copy(status = 4) ?: User(
                uid = currentUserId,
                status = 4
            )

            firestore.collection("Users").document(currentUserId)
                .set(updatedUser, SetOptions.merge())
                .addOnSuccessListener {
                    // Update SharedPreferences
                    sharedPref.saveUserProfile(updatedUser)
                    loadingDialog.dismiss()
                    Toast.makeText(this, "Details saved successfully", Toast.LENGTH_SHORT).show()
                    startActivity(Intent(this, DashboardActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    })
                    finish()
                }
                .addOnFailureListener { e ->
                    loadingDialog.dismiss()
                    Toast.makeText(this, "Failed to save details: ${e.message}", Toast.LENGTH_SHORT).show()
                    Log.e(TAG, "Error saving user details to Firestore: $e")
                }
        }
    }

    private fun showAddEmergencyContactDialog() {
        val currentUserId = auth.currentUser?.uid ?: run {
            Toast.makeText(this, "User not authenticated", Toast.LENGTH_SHORT).show()
            Log.w(TAG, "Current user ID is null, cannot add emergency contact")
            return
        }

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
                                    Toast.makeText(this, "Contact added", Toast.LENGTH_SHORT).show()
                                    fetchEmergencyContacts()
                                }
                                .addOnFailureListener { e ->
                                    Toast.makeText(this, "Failed to save: ${e.message}", Toast.LENGTH_SHORT).show()
                                    Log.e(TAG, "Error adding emergency contact: $e")
                                }
                        }
                            .addOnFailureListener { e ->
                                loading.dismiss()
                                Toast.makeText(this, "Failed to load user data: ${e.message}", Toast.LENGTH_SHORT).show()
                                Log.e(TAG, "Error fetching current user document: $e")
                            }
                    } else {
                        loading.dismiss()
                        Toast.makeText(this, "User not found", Toast.LENGTH_SHORT).show()
                    }
                }
                .addOnFailureListener { e ->
                    loading.dismiss()
                    Toast.makeText(this, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
                    Log.e(TAG, "Error querying user by username: $e")
                }
        }.show()
    }

    private fun getCurrentLocation(callback: (Double?, Double?) -> Unit) {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
        ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                LOCATION_PERMISSION_REQUEST_CODE
            )
            callback(null, null)
            return
        }

        fusedLocationClient.lastLocation.addOnSuccessListener { location ->
            if (location != null) {
                callback(location.latitude, location.longitude)
            } else {
                Toast.makeText(this, "Unable to get current location", Toast.LENGTH_SHORT).show()
                Log.w(TAG, "Last known location is null")
                callback(null, null)
            }
        }.addOnFailureListener { e ->
            Toast.makeText(this, "Failed to get location: ${e.message}", Toast.LENGTH_SHORT).show()
            Log.e(TAG, "Error getting location: $e")
            callback(null, null)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == LOCATION_PERMISSION_REQUEST_CODE) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                getCurrentLocation { latitude, longitude ->
                    Log.d(TAG, "Location permission granted, retrying location fetch: lat=$latitude, lng=$longitude")
                }
            } else {
                Toast.makeText(this, "Location permission denied", Toast.LENGTH_SHORT).show()
                Log.w(TAG, "Location permission denied")
            }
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
                get("created") as? com.google.firebase.Timestamp
            } catch (e: Exception) {
                Log.e(TAG, "Error parsing created: $e")
                null
            }
            val updated = try {
                get("updated") as? com.google.firebase.Timestamp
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
                selectedEmergencyContacts = selectedEmergencyContacts
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error mapping document to User: $e")
            null
        }
    }

    private fun hideNavigationBar() {
        window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                )
    }
}