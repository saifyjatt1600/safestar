/*
package com.example.safestarr.ui

import android.os.Bundle
import android.util.Log
import android.util.TypedValue
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.example.safestarr.adapeters.AddConcernsAdapter
import com.example.safestarr.dataModel.Concern
import com.example.safestarr.databinding.ActivityUpdateConcernsBinding
import com.example.safestarr.dialogs.LoadingDialog
import com.example.safestarr.utils.SharedPref
import com.example.safestarr.utils.SpacingItemDecoration
import com.google.android.flexbox.FlexDirection
import com.google.android.flexbox.FlexWrap
import com.google.android.flexbox.FlexboxLayoutManager
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions

class UpdateConcernsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityUpdateConcernsBinding
    private lateinit var adapter: AddConcernsAdapter
    private lateinit var loadingDialog: LoadingDialog
    private lateinit var sharedPref: SharedPref
    private val firestore = FirebaseFirestore.getInstance()
    private var concernsList = mutableListOf<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityUpdateConcernsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        loadingDialog = LoadingDialog(this, "Loading Concerns...")
        sharedPref = SharedPref(this)

        hideNavigationBar()
        listenClicks()
        fetchConcernsFromFirestore()

        binding.ivBack.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }
    }

    private fun fetchConcernsFromFirestore() {
        loadingDialog.show()

        firestore.collection("concerns")
            .get()
            .addOnSuccessListener { documents ->
                concernsList.clear()
                for (document in documents) {
                    val concern = document.toObject(Concern::class.java)
                    if (concern.title.isNotEmpty()) {
                        concernsList.add(concern.title)
                    }
                }

                if (concernsList.isEmpty()) {
                    loadingDialog.dismiss()
                    Toast.makeText(this, "No concerns found in database", Toast.LENGTH_SHORT).show()
                } else {
                    setupAdapter()
                    loadingDialog.dismiss()
                }
            }
            .addOnFailureListener { exception ->
                loadingDialog.dismiss()
                Log.e("UpdateConcernsActivity", "Error fetching concerns: ", exception)
                Toast.makeText(this, "Failed to load concerns: ${exception.message}", Toast.LENGTH_SHORT).show()
            }
    }

    private fun setupAdapter() {
        // Get pre-selected concerns from SharedPreferences
        val user = sharedPref.getUserProfile()
        adapter = AddConcernsAdapter(concernsList, user.selectedConcerns) { selectedConcerns ->
            // Optional: Handle real-time selection changes if needed
        }

        val layoutManager = FlexboxLayoutManager(this).apply {
            flexWrap = FlexWrap.WRAP
            flexDirection = FlexDirection.ROW
        }

        binding.recyclerView.layoutManager = layoutManager
        binding.recyclerView.adapter = adapter

        val spacingPx = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, 16f, resources.displayMetrics
        ).toInt()
        binding.recyclerView.addItemDecoration(SpacingItemDecoration(spacingPx, 5f))
    }

    private fun listenClicks() {
        binding.btnSave.setOnClickListener {
            if (!::adapter.isInitialized) {
                Toast.makeText(this, "Please wait, concerns are still loading", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            loadingDialog = LoadingDialog(this, "Updating Concerns...")
            loadingDialog.show()
            val selectedConcerns = adapter.getSelectedConcerns()
            val user = sharedPref.getUserProfile()

            // Update user object
            user.selectedConcerns = selectedConcerns

            // Save to Firestore
            user?.uid?.let { uid ->
                firestore.collection("Users").document(uid)
                    .set(user, SetOptions.merge()) // Use merge to update only changed fields
                    .addOnSuccessListener {
                        // Update SharedPreferences
                        sharedPref.saveUserProfile(user)
                        loadingDialog.dismiss()
                        Toast.makeText(this, "Concerns updated successfully", Toast.LENGTH_SHORT).show()
                        finish()
                    }
                    .addOnFailureListener { e ->
                        loadingDialog.dismiss()
                        Toast.makeText(this, "Failed to update concerns: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
            } ?: run {
                loadingDialog.dismiss()
                Toast.makeText(this, "User ID not found", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun hideNavigationBar() {
        window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                )
    }
}*/



package com.example.safestarr.ui

import android.os.Bundle
import android.util.Log
import android.util.TypedValue
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.example.safestarr.adapeters.AddConcernsAdapter
import com.example.safestarr.dataModel.Concern
import com.example.safestarr.databinding.ActivityUpdateConcernsBinding
import com.example.safestarr.dialogs.LoadingDialog
import com.example.safestarr.utils.SharedPref
import com.example.safestarr.utils.SpacingItemDecoration
import com.google.android.flexbox.FlexDirection
import com.google.android.flexbox.FlexWrap
import com.google.android.flexbox.FlexboxLayoutManager
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions

class UpdateConcernsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityUpdateConcernsBinding
    private lateinit var adapter: AddConcernsAdapter
    private lateinit var loadingDialog: LoadingDialog
    private lateinit var sharedPref: SharedPref
    private val firestore = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()
    private var concernsList = mutableListOf<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityUpdateConcernsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        loadingDialog = LoadingDialog(this, "Loading Concerns...")
        sharedPref = SharedPref(this)

        hideNavigationBar()
        listenClicks()
        fetchConcernsFromFirestore()

        binding.ivBack.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }
    }

    private fun fetchConcernsFromFirestore() {
        loadingDialog.show()

        firestore.collection("concerns")
            .get()
            .addOnSuccessListener { documents ->
                concernsList.clear()
                for (document in documents) {
                    val concern = document.toObject(Concern::class.java)
                    concern.title?.let { title ->
                        if (title.isNotEmpty()) {
                            concernsList.add(title)
                        }
                    } ?: Log.w("UpdateConcernsActivity", "Concern title is null for document: ${document.id}")
                }

                if (concernsList.isEmpty()) {
                    loadingDialog.dismiss()
                    Toast.makeText(this, "No concerns found in database", Toast.LENGTH_SHORT).show()
                } else {
                    setupAdapter()
                    loadingDialog.dismiss()
                }
            }
            .addOnFailureListener { exception ->
                loadingDialog.dismiss()
                Log.e("UpdateConcernsActivity", "Error fetching concerns: $exception")
                Toast.makeText(this, "Failed to load concerns: ${exception.message}", Toast.LENGTH_SHORT).show()
            }
    }

    private fun setupAdapter() {
        // Get pre-selected concerns from SharedPreferences or use empty list if user is null
        val user = sharedPref.getUserProfile()
        val selectedConcerns = user?.selectedConcerns ?: emptyList()
        adapter = AddConcernsAdapter(concernsList, selectedConcerns) { selectedConcerns ->
            Log.d("UpdateConcernsActivity", "Selected concerns updated: $selectedConcerns")
        }

        val layoutManager = FlexboxLayoutManager(this).apply {
            flexWrap = FlexWrap.WRAP
            flexDirection = FlexDirection.ROW
        }

        binding.recyclerView.layoutManager = layoutManager
        binding.recyclerView.adapter = adapter

        val spacingPx = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, 16f, resources.displayMetrics
        ).toInt()
        binding.recyclerView.addItemDecoration(SpacingItemDecoration(spacingPx, 5f))
    }

    private fun listenClicks() {
        binding.btnSave.setOnClickListener {
            if (!::adapter.isInitialized) {
                Toast.makeText(this, "Please wait, concerns are still loading", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            loadingDialog = LoadingDialog(this, "Updating Concerns...")
            loadingDialog.show()
            val selectedConcerns = adapter.getSelectedConcerns()
            val user = sharedPref.getUserProfile()
            val userId = user?.uid ?: auth.currentUser?.uid

            if (userId.isNullOrEmpty()) {
                loadingDialog.dismiss()
                Toast.makeText(this, "User not authenticated", Toast.LENGTH_SHORT).show()
                Log.w("UpdateConcernsActivity", "User ID is null or empty, cannot update concerns")
                return@setOnClickListener
            }

            // Create or update user object
            val updatedUser = user?.copy(selectedConcerns = selectedConcerns) ?: com.example.safestarr.dataModel.User(
                uid = userId,
                selectedConcerns = selectedConcerns
            )

            // Save to Firestore
            firestore.collection("Users").document(userId)
                .set(updatedUser, SetOptions.merge())
                .addOnSuccessListener {
                    // Update SharedPreferences
                    sharedPref.saveUserProfile(updatedUser)
                    loadingDialog.dismiss()
                    Toast.makeText(this, "Concerns updated successfully", Toast.LENGTH_SHORT).show()
                    finish()
                }
                .addOnFailureListener { e ->
                    loadingDialog.dismiss()
                    Toast.makeText(this, "Failed to update concerns: ${e.message}", Toast.LENGTH_SHORT).show()
                    Log.e("UpdateConcernsActivity", "Error updating concerns to Firestore: $e")
                }
        }
    }

    private fun hideNavigationBar() {
        window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                )
    }
}