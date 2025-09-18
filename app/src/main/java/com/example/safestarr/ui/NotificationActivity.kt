package com.example.safestarr.ui

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.safestarr.adapeters.NotificationAdapter
import com.example.safestarr.databinding.ActivityNotificationBinding
import com.example.safestarr.dialogs.DialogDeleteNotification
import com.example.safestarr.dialogs.NotificationAlert
import com.example.safestarr.services.NotificationListenerService
import com.example.safestarr.utils.NotificationDatabase
import com.example.safestarr.dataModel.MyUnsafeLocation
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.GeoPoint
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class NotificationActivity : AppCompatActivity() {
    private lateinit var binding: ActivityNotificationBinding
    private lateinit var adapter: NotificationAdapter
    private val TAG = "NotificationActivity"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        hideNavigationBar()

        binding = ActivityNotificationBinding.inflate(layoutInflater)
        setContentView(binding.root)

        Log.d(TAG, "Current user UID: ${FirebaseAuth.getInstance().currentUser?.uid}")

        startNotificationListenerService()

        setupRecyclerView()
        listenClicks()
        fetchNotifications()
        debugRoomContents()
    }

    private fun startNotificationListenerService() {
        try {
            val serviceIntent = Intent(this, NotificationListenerService::class.java)
            startService(serviceIntent)
            Log.d(TAG, "NotificationListenerService started")
        } catch (e: Exception) {
            Log.e(TAG, "Error starting NotificationListenerService: $e")
        }
    }

    private fun listenClicks() {
        binding.toolbar.setNavigationOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }
    }

    private fun setupRecyclerView() {
        try {
            adapter = NotificationAdapter(
                onItemClick = { notification, position ->
                    Log.d(TAG, "Notification clicked: ${notification.id}, title: ${notification.title}")

                    lifecycleScope.launch {
                        try {
                            NotificationDatabase.getDatabase(this@NotificationActivity)
                                .notificationDao()
                                .updateReadStatus(notification.id, true)
                            Log.d(TAG, "Marked notification as read: ${notification.id}")

                            if (notification.title == "Attention!" || notification.title == "Emergency Contact Added!") {
                                val intent = Intent(this@NotificationActivity, PersonLocationActivity::class.java).apply {
                                    putExtra("latitude", notification.latitude)
                                    putExtra("longitude", notification.longitude)
                                    putExtra("senderUid", notification.senderUid)
                                    putExtra("notificationTitle", notification.title)
                                }
                                startActivity(intent)
                            } else if (isAlertNotification(notification.title)) {
                                showAlertDialog(notification)
                            } else {
                                Log.d(TAG, "Notification ${notification.id} with title ${notification.title} does not match any special handling, skipping")
                            }
                        } catch (e: Exception) {
                            Log.e(TAG, "Error handling notification click: $e")
                            Toast.makeText(this@NotificationActivity, "Error opening notification", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                onLongPress = { notification, position ->
                    val dialog = DialogDeleteNotification(this@NotificationActivity) {
                        lifecycleScope.launch {
                            try {
                                NotificationDatabase.getDatabase(this@NotificationActivity)
                                    .notificationDao()
                                    .deleteNotification(notification)
                                Log.d(TAG, "Deleted notification: ${notification.id}")
                                Toast.makeText(this@NotificationActivity, "Notification deleted", Toast.LENGTH_SHORT).show()
                            } catch (e: Exception) {
                                Log.e(TAG, "Error deleting notification: $e")
                                Toast.makeText(this@NotificationActivity, "Error deleting notification", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                    dialog.show()
                }
            )
            binding.rvNotification.layoutManager = LinearLayoutManager(this)
            binding.rvNotification.adapter = adapter
            Log.d(TAG, "RecyclerView setup complete")
            updateEmptyState()
        } catch (e: Exception) {
            Log.e(TAG, "Error setting up RecyclerView: $e")
            Toast.makeText(this, "Error loading notifications", Toast.LENGTH_SHORT).show()
        }
    }

    private fun isAlertNotification(title: String): Boolean {
        return title in listOf(
            "Car Theft Area Alert",
            "High Crime Area Alert",
            "High Violent Crime Area Alert",
            "Sexual Assault Alert",
            "Kidnappings Alert",
            "Car Jackings Alert",
            "Historical Sundown Town Alert",
            "Racially Discriminatory Area Alert",
            "Over Speeding Alert",
            "Unknown Unsafe Area Alert"
        )
    }

    private fun showAlertDialog(notification: com.example.safestarr.dataModel.Notification) {
        try {
            val unsafeLocation = createUnsafeLocationFromNotification(notification)
            val distance = 0.1f
            val dialog = NotificationAlert(this, unsafeLocation, distance)
            dialog.show()
            Log.d(TAG, "Showed alert dialog for notification: ${notification.title}")
        } catch (e: Exception) {
            Log.e(TAG, "Error showing alert dialog: $e")
            Toast.makeText(this, "Error showing alert", Toast.LENGTH_SHORT).show()
        }
    }

    private fun createUnsafeLocationFromNotification(notification: com.example.safestarr.dataModel.Notification): MyUnsafeLocation {
        val category = when (notification.title) {
            "Car Theft Area Alert" -> "High Car Theft Area"
            "High Crime Area Alert" -> "High Crime Areas"
            "High Violent Crime Area Alert" -> "High Violent Crime"
            "Sexual Assault Alert" -> "Registered Sex Offenders"
            "Kidnappings Alert" -> "Kidnappings"
            "Car Jackings Alert" -> "Car Jacking"
            "Historical Sundown Town Alert" -> "Historical Sundown Towns"
            "Racially Discriminatory Area Alert" -> "Racially Discriminatory Area"
            "Over Speeding Alert" -> "Overspeeding"
            else -> "Unknown Unsafe Area"
        }

        return MyUnsafeLocation(
            id = notification.id,
            title = notification.title,
            address = "Alert Location",
            category = category,
            description = notification.message,
            geoPoint = if (notification.latitude != null && notification.longitude != null) {
                GeoPoint(notification.latitude, notification.longitude)
            } else {
                null
            },
            status = "active",
            uid = notification.senderUid
        )
    }

    private fun fetchNotifications() {
        try {
            val currentUserUid = FirebaseAuth.getInstance().currentUser?.uid
            if (currentUserUid == null) {
                Log.w(TAG, "No user logged in, cannot fetch notifications")
                Toast.makeText(this, "Please login to view notifications", Toast.LENGTH_SHORT).show()
                return
            }

            val dao = NotificationDatabase.getDatabase(this).notificationDao()
            lifecycleScope.launch {
                // Changed from getAllNotifications() to getNotificationsByReceiverUid()
                dao.getNotificationsByReceiverUid(currentUserUid).collectLatest { notifications ->
                    try {
                        Log.d(TAG, "Fetched ${notifications.size} notifications for user: $currentUserUid")
                        notifications.forEachIndexed { index, notification ->
                            Log.d(TAG, "Notification $index: id=${notification.id}, title=${notification.title}, message=${notification.message}, timestamp=${notification.timestamp}, latitude=${notification.latitude}, longitude=${notification.longitude}, senderUid=${notification.senderUid}, receiverUid=${notification.receiverUid}")
                        }
                        adapter.submitList(notifications)
                        updateEmptyState()
                    } catch (e: Exception) {
                        Log.e(TAG, "Error processing notifications: $e")
                        Toast.makeText(this@NotificationActivity, "Error updating notifications", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching notifications: $e")
            Toast.makeText(this, "Error fetching notifications", Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateEmptyState() {
        try {
            val isEmpty = adapter.itemCount == 0
            binding.rvNotification.visibility = if (isEmpty) View.GONE else View.VISIBLE
            binding.tvEmptyState?.visibility = if (isEmpty) View.VISIBLE else View.GONE
            Log.d(TAG, "Empty state updated, isEmpty: $isEmpty, itemCount: ${adapter.itemCount}")
        } catch (e: Exception) {
            Log.e(TAG, "Error updating empty state: $e")
        }
    }

    private fun debugRoomContents() {
        lifecycleScope.launch {
            try {
                val currentUserUid = FirebaseAuth.getInstance().currentUser?.uid
                if (currentUserUid != null) {
                    val notifications = NotificationDatabase.getDatabase(this@NotificationActivity)
                        .notificationDao()
                        .getNotificationsByReceiverUid(currentUserUid)
                        .first()
                    Log.d(TAG, "Room Database contents for user $currentUserUid (${notifications.size} notifications):")
                    notifications.forEachIndexed { index, notification ->
                        Log.d(TAG, "  $index: $notification")
                    }
                } else {
                    Log.w(TAG, "No user logged in for debug")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error querying Room: $e")
            }
        }
    }

    override fun onResume() {
        super.onResume()
        Log.d(TAG, "onResume called, refetching notifications")
        fetchNotifications()
    }

    private fun hideNavigationBar() {
        window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                )
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.d(TAG, "onDestroy called")
    }
}