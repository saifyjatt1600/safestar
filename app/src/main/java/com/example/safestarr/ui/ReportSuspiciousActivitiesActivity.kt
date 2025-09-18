package com.example.safestarr.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.safestarr.adapeters.SuspiciousActivityAdapter
import com.example.safestarr.dataModel.MyUnsafeLocation
import com.example.safestarr.databinding.ActivityReportSuspiciousActivitiesBinding
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.ktx.firestore
import com.google.firebase.ktx.Firebase

class ReportSuspiciousActivitiesActivity : AppCompatActivity() {

    private lateinit var binding: ActivityReportSuspiciousActivitiesBinding
    private lateinit var adapter: SuspiciousActivityAdapter
    private val suspiciousList = mutableListOf<MyUnsafeLocation>()
    private var listenerRegistration: ListenerRegistration? = null

    private val db = Firebase.firestore
    private val unsafeLocationsRef = db.collection("unsafeLocations")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityReportSuspiciousActivitiesBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupRecyclerView()
        hideNavigationBar()
        loadSuspiciousActivitiesFromFirestore()

        binding.fabButton.setOnClickListener {
            startActivity(Intent(this, AddSuspiciousActivityActivity::class.java))
        }
        binding.back.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }
    }

    private fun setupRecyclerView() {
        adapter = SuspiciousActivityAdapter(suspiciousList) { activity ->
            val intent = Intent(this, DashboardActivity::class.java)
            intent.putExtra("suspicious_activity", activity)
            startActivity(intent)
        }

        binding.rvMyUnsafe.apply {
            layoutManager = LinearLayoutManager(this@ReportSuspiciousActivitiesActivity)
            adapter = this@ReportSuspiciousActivitiesActivity.adapter
        }
    }

    private fun loadSuspiciousActivitiesFromFirestore() {
        val currentUserId = FirebaseAuth.getInstance().currentUser?.uid ?: return

        listenerRegistration = unsafeLocationsRef
            .whereEqualTo("uid", currentUserId)
            .whereEqualTo("type", "suspiciousActivity")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Toast.makeText(this, "Error loading data", Toast.LENGTH_SHORT).show()
                    return@addSnapshotListener
                }

                suspiciousList.clear()
                snapshot?.toObjects(MyUnsafeLocation::class.java)
                    ?.let { suspiciousList.addAll(it) }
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