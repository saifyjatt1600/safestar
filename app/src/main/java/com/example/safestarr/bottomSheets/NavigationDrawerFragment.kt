package com.example.safestarr.bottomSheets

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.GravityCompat
import androidx.fragment.app.Fragment
import com.bumptech.glide.Glide
import com.example.safestarr.R
import com.example.safestarr.databinding.FragmentNavigationDrawerBinding
import com.example.safestarr.dialogs.LogoutDialog
import com.example.safestarr.ui.AboutUsActivity
import com.example.safestarr.ui.CommunityFeedActivity
import com.example.safestarr.ui.ContactUsActivity
import com.example.safestarr.ui.DashboardActivity
import com.example.safestarr.ui.EditProfileActivity
import com.example.safestarr.ui.MyCommunityPostActivity
import com.example.safestarr.ui.MyUnsafeLocationActivity
import com.example.safestarr.ui.ReportSuspiciousActivitiesActivity
import com.example.safestarr.ui.SaveDetailActivity
import com.example.safestarr.ui.SettingsActivity
import com.example.safestarr.ui.SubscriptionPlanActivity
import com.example.safestarr.ui.UpdateConcernsActivity
import com.example.safestarr.utils.SharedPref
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

class NavigationDrawerFragment : Fragment() {

    private var _binding: FragmentNavigationDrawerBinding? = null
    private val binding get() = _binding
    private val TAG = "NavigationDrawerFragment"

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentNavigationDrawerBinding.inflate(inflater, container, false)
        return binding!!.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        updateUserProfileUI()
        setupDrawerItems()
    }

    private fun updateUserProfileUI() {
        val user = FirebaseAuth.getInstance().currentUser
        if (user == null) {
            Log.e(TAG, "No authenticated user found")
            updateUIWithUserData(null, null, null)
            return
        }
        val uid = user.uid
        val db = FirebaseFirestore.getInstance()
        val sharedPref = SharedPref(requireContext())

        // Log Firebase Auth data
        Log.d(TAG, "Firebase Auth: uid=$uid, email=${user.email}, displayName=${user.displayName}, photoUrl=${user.photoUrl}")

        // Load cached profile from SharedPref
        val cachedUser = sharedPref.getUserProfile()
        Log.d(TAG, "Cached user: $cachedUser")
        updateUIWithUserData(cachedUser, user.email, user.photoUrl?.toString())

        // Sync with Firestore
        db.collection("Users").document(uid).get()
            .addOnSuccessListener { document ->
                if (_binding == null) {
                    Log.w(TAG, "View is destroyed, skipping UI update")
                    return@addOnSuccessListener
                }
                if (document.exists()) {
                    val userData = document.toUser()
                    Log.d(TAG, "Firestore user data: $userData")
                    if (userData != null) {
                        sharedPref.saveUserProfile(userData)
                        updateUIWithUserData(userData, user.email, user.photoUrl?.toString())
                    } else {
                        Log.w(TAG, "Failed to parse user data from Firestore: ${document.data}")
                        sharedPref.clearUserProfile()
                        updateUIWithUserData(null, user.email, user.photoUrl?.toString())
                    }
                } else {
                    val userData = com.example.safestarr.dataModel.User(
                        uid = uid,
                        name = user.displayName ?: user.email?.substringBefore("@") ?: "Unknown",
                        email = user.email ?: "No Email",
                        imageUrl = user.photoUrl?.toString(),
                        selectedEmergencyContacts = emptyList(),
                        created = Timestamp.now(),
                        updated = Timestamp.now()
                    )
                    Log.d(TAG, "Creating user document: $userData")
                    db.collection("Users").document(uid).set(userData)
                        .addOnSuccessListener {
                            Log.d(TAG, "User document created for $uid")
                            if (_binding != null) {
                                sharedPref.saveUserProfile(userData)
                                updateUIWithUserData(userData, user.email, user.photoUrl?.toString())
                            }
                        }
                        .addOnFailureListener { exception ->
                            Log.e(TAG, "Failed to create user document: ${exception.message}", exception)
                            if (_binding != null) {
                                updateUIWithUserData(null, user.email, user.photoUrl?.toString())
                            }
                        }
                }
            }
            .addOnFailureListener { exception ->
                Log.e(TAG, "Failed to fetch user document: ${exception.message}", exception)
                if (_binding != null) {
                    updateUIWithUserData(null, user.email, user.photoUrl?.toString())
                }
            }
    }

    private fun DocumentSnapshot.toUser(): com.example.safestarr.dataModel.User? {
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
                when (val createdValue = get("created")) {
                    is Timestamp -> createdValue
                    is String -> parseTimestamp(createdValue)
                    else -> null
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error parsing created: $e")
                null
            }
            val updated = try {
                when (val updatedValue = get("updated")) {
                    is Timestamp -> updatedValue
                    is String -> parseTimestamp(updatedValue)
                    else -> null
                }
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

            com.example.safestarr.dataModel.User(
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

    private fun parseTimestamp(dateStr: String?): Timestamp? {
        if (dateStr.isNullOrEmpty()) {
            Log.w(TAG, "Timestamp string is null or empty")
            return null
        }
        val dateFormats = listOf(
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US),
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US),
            SimpleDateFormat("yyyy-MM-dd", Locale.US)
        ).apply {
            forEach { it.timeZone = TimeZone.getTimeZone("UTC") }
        }
        for (format in dateFormats) {
            try {
                val date = format.parse(dateStr)
                if (date != null) {
                    return Timestamp(date)
                }
            } catch (e: Exception) {
                // Try next format
            }
        }
        Log.w(TAG, "Cannot parse timestamp string: $dateStr")
        return null
    }

    private fun updateUIWithUserData(userData: com.example.safestarr.dataModel.User?, email: String?, photoUrl: String?) {
        _binding?.let { binding ->
            val displayName = userData?.name ?: email?.substringBefore("@") ?: "Unknown"
            val displayEmail = userData?.email ?: email ?: "No Email"
            val profileImageUrl = userData?.imageUrl ?: photoUrl

            Log.d(TAG, "Updating UI: name=$displayName, email=$displayEmail, imageUrl=$profileImageUrl")

            binding.tvName.text = displayName
            binding.tvEmail.text = displayEmail
            if (!profileImageUrl.isNullOrEmpty()) {
                Glide.with(this)
                    .load(profileImageUrl)
                    .placeholder(R.drawable.ic_profile_place)
                    .error(R.drawable.ic_profile_place)
                    .circleCrop()
                    .into(binding.image)
            } else {
                binding.image.setImageResource(R.drawable.ic_profile_place)
            }
        }
    }

    private fun setupDrawerItems() {
        _binding?.let { binding ->
            binding.myUnsafelocations.setOnClickListener {
                startActivity(Intent(requireContext(), MyUnsafeLocationActivity::class.java))
                closeDrawer()
            }
            binding.reportSuspiciousActivities.setOnClickListener {
                startActivity(Intent(requireContext(), ReportSuspiciousActivitiesActivity::class.java))
                closeDrawer()
            }
            binding.dashboard.setOnClickListener {
                closeDrawer()
            }
            binding.myConcerns.setOnClickListener {
                startActivity(Intent(requireContext(), UpdateConcernsActivity::class.java))
                closeDrawer()
            }
            binding.emergencyContacts.setOnClickListener {
                startActivity(Intent(requireContext(), SaveDetailActivity::class.java))
                closeDrawer()
            }
            binding.editProfile.setOnClickListener {
                startActivity(Intent(requireContext(), EditProfileActivity::class.java))
                closeDrawer()
            }
            binding.contactUs.setOnClickListener {
                startActivity(Intent(requireContext(), ContactUsActivity::class.java))
                closeDrawer()
            }
            binding.aboutUs.setOnClickListener {
                startActivity(Intent(requireContext(), AboutUsActivity::class.java))
                closeDrawer()
            }
            binding.settings.setOnClickListener {
                startActivity(Intent(requireContext(), SettingsActivity::class.java))
                closeDrawer()
            }
            binding.communityFeed.setOnClickListener {
                startActivity(Intent(requireContext(), CommunityFeedActivity::class.java))
                closeDrawer()
            }
            binding.myCommunityPosts.setOnClickListener {
                startActivity(Intent(requireContext(), MyCommunityPostActivity::class.java))
                closeDrawer()
            }
            binding.Subsciptions.setOnClickListener {
                startActivity(Intent(requireContext(), SubscriptionPlanActivity::class.java))
                closeDrawer()
            }

            binding.logout.setOnClickListener {
                LogoutDialog(requireContext())
                closeDrawer()
            }
        }
    }

    private fun closeDrawer() {
        val activity = activity as? DashboardActivity
        if (activity != null) {
            val drawerLayout = activity.binding.drawerLayout
            drawerLayout?.closeDrawer(GravityCompat.START)
        } else {
            Log.w(TAG, "Activity is not DashboardActivity, cannot close drawer")
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}