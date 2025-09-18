package com.example.safestarr.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.animation.AnimationUtils
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.example.safestarr.R
import com.example.safestarr.dataModel.User
import com.example.safestarr.databinding.ActivitySplashScreenBinding
import com.example.safestarr.utils.SharedPref
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore

class SplashScreenActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySplashScreenBinding
    private lateinit var sharedPref: SharedPref
    private val NOTIFICATION_PERMISSION_CODE = 100
    private val SPLASH_DELAY = 3000L
    private val DATABASE_TIMEOUT = 10000L

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        hideNavigationBar()

        binding = ActivitySplashScreenBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Initialize SharedPref
        sharedPref = SharedPref(this)

        // Animation
        val rotate = AnimationUtils.loadAnimation(this, R.anim.rotate_animation)
        binding.loading.startAnimation(rotate)

        // App version
        binding.tvVersion.text = "Version: ${getAppVersion()}"

        if (isInternetAvailable()) {
            Log.d("SplashScreen", "Internet available, checking notification permission")
            checkNotificationPermission()
        } else {
            Log.d("SplashScreen", "No internet connection")
            checkSharedPreferencesOrNavigateToLogin()
        }
    }

    private fun checkSharedPreferencesOrNavigateToLogin() {
        val user = sharedPref.getUserProfile()
        if (user != null && user.status != null && user.uid.isNotEmpty()) {
            Log.d("SplashScreen", "Found cached user data. UID: ${user.uid}, Status: ${user.status}")
            navigateBasedOnStatus(user.status!!)
        } else {
            Log.d("SplashScreen", "No cached user data. Showing no internet message.")
            showNoInternetAndNavigateToLogin()
        }
    }

    private fun checkNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),
                    NOTIFICATION_PERMISSION_CODE
                )
            } else {
                Log.d("SplashScreen", "Notification permission already granted")
                proceedWithUserCheck()
            }
        } else {
            Log.d("SplashScreen", "Below Android 13, permission not required")
            proceedWithUserCheck()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == NOTIFICATION_PERMISSION_CODE) {
            Log.d("SplashScreen", "Notification permission result received")
            proceedWithUserCheck()
        }
    }

    private fun proceedWithUserCheck() {
        Handler(Looper.getMainLooper()).postDelayed({
            val user = FirebaseAuth.getInstance().currentUser
            Log.d("SplashScreen", "proceedWithUserCheck called. User: $user")

            if (user != null) {
                Log.d("SplashScreen", "User is logged in. UID: ${user.uid}")
                // Check SharedPref first
                val cachedUser = sharedPref.getUserProfile()
                if (cachedUser != null && cachedUser.status != null && cachedUser.uid == user.uid) {
                    Log.d("SplashScreen", "Using cached user status: ${cachedUser.status}")
                    navigateBasedOnStatus(cachedUser.status!!)
                } else {
                    checkUserStatusFromFirestore(user.uid)
                }
            } else {
                Log.d("SplashScreen", "User is null. Redirecting to login.")
                navigateToLogin()
            }
        }, SPLASH_DELAY)
    }

    private fun showNoInternetAndNavigateToLogin() {
        Handler(Looper.getMainLooper()).postDelayed({
            Toast.makeText(this, "No internet connection. Please check your network and try again.", Toast.LENGTH_LONG).show()
            Log.d("SplashScreen", "No internet connection. Redirecting to login.")
            navigateToLogin()
        }, SPLASH_DELAY)
    }

    private fun checkUserStatusFromFirestore(uid: String) {
        Log.d("SplashScreen", "Checking user status for UID: $uid")

        val firestore = FirebaseFirestore.getInstance()
        val userRef = firestore.collection("Users").document(uid)
        Log.d("SplashScreen", "Firestore user path: ${userRef.path}")

        val timeoutHandler = Handler(Looper.getMainLooper())
        val timeoutRunnable = Runnable {
            Log.e("SplashScreen", "Firestore timeout after ${DATABASE_TIMEOUT}ms. Falling back to SharedPref or login.")
            val cachedUser = sharedPref.getUserProfile()
            if (cachedUser != null && cachedUser.status != null && cachedUser.uid == uid) {
                Log.d("SplashScreen", "Firestore timeout, using cached user status: ${cachedUser.status}")
                navigateBasedOnStatus(cachedUser.status!!)
            } else {
                showDatabaseErrorAndNavigateToLogin()
            }
        }

        timeoutHandler.postDelayed(timeoutRunnable, DATABASE_TIMEOUT)

        userRef.get()
            .addOnSuccessListener { document ->
                timeoutHandler.removeCallbacks(timeoutRunnable)
                Log.d("SplashScreen", "Firestore response received. Document exists: ${document.exists()}")

                if (document.exists()) {
                    val user = document.toUser()
                    if (user != null && user.status != null) {
                        Log.d("SplashScreen", "Fetched user from Firestore: UID=${user.uid}, Status=${user.status}")
                        // Save to SharedPref
                        sharedPref.saveUserProfile(user)
                        navigateBasedOnStatus(user.status!!)
                    } else {
                        Log.d("SplashScreen", "User data invalid or status missing. Redirecting to login.")
                        navigateToLogin()
                    }
                } else {
                    Log.d("SplashScreen", "User data not found in Firestore. Redirecting to login.")
                    navigateToLogin()
                }
            }
            .addOnFailureListener { e ->
                timeoutHandler.removeCallbacks(timeoutRunnable)
                Log.e("SplashScreen", "Firestore error: ${e.message}")
                // Fall back to SharedPref
                val cachedUser = sharedPref.getUserProfile()
                if (cachedUser != null && cachedUser.status != null && cachedUser.uid == uid) {
                    Log.d("SplashScreen", "Firestore error, using cached user status: ${cachedUser.status}")
                    navigateBasedOnStatus(cachedUser.status!!)
                } else {
                    showDatabaseErrorAndNavigateToLogin()
                }
            }
    }

    private fun DocumentSnapshot.toUser(): User? {
        return try {
            Log.d("SplashScreen", "Document data: ${data?.toString()}")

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
                Log.e("SplashScreen", "Error parsing status: $e")
                0
            }
            val userName = getString("userName") ?: ""
            val created = try {
                getTimestamp("created")
            } catch (e: Exception) {
                Log.e("SplashScreen", "Error parsing created: $e")
                null
            }
            val updated = try {
                getTimestamp("updated")
            } catch (e: Exception) {
                Log.e("SplashScreen", "Error parsing updated: $e")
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
                Log.e("SplashScreen", "Error parsing lat_lng: $e")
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
                Log.e("SplashScreen", "Error parsing selectedConcerns: $e")
                emptyList()
            }
            val selectedEmergencyContacts = try {
                when (val contacts = get("selectedEmergencyContacts")) {
                    is List<*> -> contacts.filterIsInstance<String>()
                    is String -> contacts.split(",").map { it.trim() }
                    else -> emptyList()
                }
            } catch (e: Exception) {
                Log.e("SplashScreen", "Error parsing selectedEmergencyContacts: $e")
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
            Log.e("SplashScreen", "Error mapping document to User: $e")
            null
        }
    }

    private fun showDatabaseErrorAndNavigateToLogin() {
        Toast.makeText(this, "Unable to connect to server. Please try again later.", Toast.LENGTH_LONG).show()
        Log.d("SplashScreen", "Database error. Redirecting to login.")
        navigateToLogin()
    }

    private fun navigateBasedOnStatus(status: Int) {
        Log.d("SplashScreen", "Navigating based on status: $status")

        val intent = when (status) {
            1 -> Intent(this, CompleteProfileActivity::class.java)
            2 -> Intent(this, ConcernsActivity::class.java)
            3 -> Intent(this, SaveDetailActivity::class.java)
            4 -> Intent(this, DashboardActivity::class.java)
            else -> {
                Log.d("SplashScreen", "Unknown status: $status. Redirecting to login.")
                Intent(this, SignInActivity::class.java)
            }
        }

        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        finish()
    }

    private fun navigateToLogin() {
        Log.d("SplashScreen", "Navigating to login activity")
        startActivity(Intent(this, SignInActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        })
        finish()
    }

    private fun isInternetAvailable(): Boolean {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } else {
            @Suppress("DEPRECATION")
            val netInfo = cm.activeNetworkInfo
            netInfo?.isConnected == true
        }
    }

    private fun hideNavigationBar() {
        window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY)
    }

    private fun getAppVersion(): String {
        return try {
            val info = packageManager.getPackageInfo(packageName, 0)
            info.versionName ?: "N/A"
        } catch (e: PackageManager.NameNotFoundException) {
            "N/A"
        }
    }
}