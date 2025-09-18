package com.example.safestarr.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.safestarr.adapeters.UnsafeLocationAdapter
import com.example.safestarr.bottomSheets.UnsafeLocationBottomSheet
import com.example.safestarr.dataModel.MyUnsafeLocation
import com.example.safestarr.databinding.ActivityMyUnsafeLocationBinding
import com.example.safestarr.utils.FireRef
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.ListenerRegistration

class MyUnsafeLocationActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMyUnsafeLocationBinding
    private lateinit var adapter: UnsafeLocationAdapter
    private val unsafeList = mutableListOf<MyUnsafeLocation>()
    private var listenerRegistration: ListenerRegistration? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityMyUnsafeLocationBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupRecyclerView()
        hideNavigationBar()
        loadUnsafeLocationsFromFirestore()

        binding.fabButton.setOnClickListener {
            startActivity(Intent(this, AddUnsafeLocationActivity::class.java))
        }
        binding.back.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }
    }

    private fun setupRecyclerView() {
        adapter = UnsafeLocationAdapter(unsafeList) { location ->

            val bottomSheet = UnsafeLocationBottomSheet.newInstance(location)
            bottomSheet.show(supportFragmentManager, UnsafeLocationBottomSheet.TAG)
        }

        binding.rvMyUnsafe.apply {
            layoutManager = LinearLayoutManager(this@MyUnsafeLocationActivity)
            adapter = this@MyUnsafeLocationActivity.adapter
        }
    }

    private fun loadUnsafeLocationsFromFirestore() {
        val currentUserId = FirebaseAuth.getInstance().currentUser?.uid ?: return

        listenerRegistration = FireRef.unsafeLocations
            .whereEqualTo("uid", currentUserId)
            .whereEqualTo("type", "unSafeLocation")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Toast.makeText(this, "Error loading data", Toast.LENGTH_SHORT).show()
                    return@addSnapshotListener
                }

                unsafeList.clear()
                snapshot?.toObjects(MyUnsafeLocation::class.java)
                    ?.let { unsafeList.addAll(it) }
                adapter.notifyDataSetChanged()
            }
    }

    override fun onDestroy() {
        super.onDestroy()
        listenerRegistration?.remove()
    }

    private fun hideNavigationBar() {
        window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                        View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                )
    }
}