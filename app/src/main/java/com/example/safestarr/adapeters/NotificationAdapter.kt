package com.example.safestarr.adapeters

import android.util.Log
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.safestarr.R
import com.example.safestarr.dataModel.Notification
import com.example.safestarr.databinding.ItemNotificationListBinding
import java.text.SimpleDateFormat
import java.util.*

class NotificationAdapter(
    private val onItemClick: (Notification, Int) -> Unit,
    private val onLongPress: (Notification, Int) -> Unit // Added callback for long press
) : ListAdapter<Notification, NotificationAdapter.NotificationViewHolder>(NotificationDiffCallback()) {

    private val TAG = "NotificationAdapter"

    inner class NotificationViewHolder(val binding: ItemNotificationListBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): NotificationViewHolder {
        val binding = ItemNotificationListBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return NotificationViewHolder(binding)
    }

    override fun onBindViewHolder(holder: NotificationViewHolder, position: Int) {
        val notification = getItem(position)
        with(holder.binding) {
            try {
                // Set title and message
                tvTitle.text = notification.title.takeIf { it.isNotEmpty() } ?: "No Title"
                tvMessage.text = notification.message.takeIf { it.isNotEmpty() } ?: "No Message"

                // Format and display timestamp
                val dateFormat = SimpleDateFormat("MMM dd, yyyy hh:mm a", Locale.getDefault())
                dateFormat.format(Date(notification.timestamp))

                // If you have a timestamp TextView in your layout, uncomment this:
                // tvTimestamp?.text = formattedTime

                // Set read/unread status styling
                if (!notification.isRead) {
                    // Unread notification - bold and darker colors
                    tvTitle.setTextColor(ContextCompat.getColor(root.context, R.color.black))
                    tvMessage.setTextColor(ContextCompat.getColor(root.context, R.color.black))
                    ivStatus.setImageResource(R.drawable.ic_read_notification)

                    // You can also set background color for unread notifications
                    root.setBackgroundColor(ContextCompat.getColor(root.context, android.R.color.white))
                } else {
                    // Read notification - lighter colors
                    tvTitle.setTextColor(ContextCompat.getColor(root.context, R.color.unread_notification))
                    tvMessage.setTextColor(ContextCompat.getColor(root.context, R.color.unread_notification))
                    ivStatus.setImageResource(R.drawable.ic_unread_notification)

                    // You can set a different background for read notifications
                    root.setBackgroundColor(ContextCompat.getColor(root.context, android.R.color.transparent))
                }

                // Add location indicator if location data is available
                val hasLocation = notification.latitude != null && notification.longitude != null
                Log.d(TAG, "Notification ${notification.id} has location: $hasLocation (lat: ${notification.latitude}, lng: ${notification.longitude})")

                // If you have a location icon in your layout, you can show/hide it
                // ivLocationIcon?.visibility = if (hasLocation) View.VISIBLE else View.GONE

                // Set click listener
                root.setOnClickListener {
                    Log.d(TAG, "Notification clicked: ${notification.id}, Title: ${notification.title}")
                    onItemClick(notification, position)
                }

                // Set long press listener
                root.setOnLongClickListener {
                    Log.d(TAG, "Notification long pressed: ${notification.id}, Title: ${notification.title}")
                    onLongPress(notification, position)
                    true
                }

                Log.d(TAG, "Bound notification: ${notification.id}, Title: ${notification.title}, Message: ${notification.message}, IsRead: ${notification.isRead}, HasLocation: $hasLocation")
            } catch (e: Exception) {
                Log.e(TAG, "Error binding notification at position $position: $e", e)
            }
        }
    }

    class NotificationDiffCallback : DiffUtil.ItemCallback<Notification>() {
        override fun areItemsTheSame(oldItem: Notification, newItem: Notification): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: Notification, newItem: Notification): Boolean {
            return oldItem == newItem
        }
    }
}