package com.example.safestarr.ui

import android.content.Intent
import android.os.Bundle
import android.text.Spannable
import android.text.SpannableString
import android.text.SpannableStringBuilder
import android.text.method.HideReturnsTransformationMethod
import android.text.method.PasswordTransformationMethod
import android.util.Log
import android.util.Patterns
import android.view.MotionEvent
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.example.safestarr.R
import com.example.safestarr.dataModel.User
import com.example.safestarr.databinding.ActivitySignInBinding
import com.example.safestarr.dialogs.LoadingDialog
import com.example.safestarr.utils.SharedPref
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.*

class SignInActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySignInBinding
    private lateinit var googleSignInClient: GoogleSignInClient
    private val RC_SIGN_IN = 9001
    private var isPasswordVisible = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivitySignInBinding.inflate(layoutInflater)
        setContentView(binding.root)

        hideNavigationBar()
        setTextIcon()

        val auth = FirebaseAuth.getInstance()
        val sharedPrefs = SharedPref(this)
        if (auth.currentUser != null || sharedPrefs.getUserProfile()?.uid?.isNotEmpty() == true) {
            auth.signOut()
            sharedPrefs.clear()
        }

        binding.etEmail.setText("")
        binding.etPassword.setText("")

        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(getString(R.string.default_web_client_id))
            .requestEmail()
            .build()
        googleSignInClient = GoogleSignIn.getClient(this, gso)

        binding.google.setOnClickListener {
            signInWithGoogle()
        }

        binding.btnLogin.setOnClickListener {
            val email = binding.etEmail.text.toString().trim()
            val password = binding.etPassword.text.toString().trim()

            when {
                email.isEmpty() -> Toast.makeText(this, "Please enter email", Toast.LENGTH_SHORT).show()
                !Patterns.EMAIL_ADDRESS.matcher(email).matches() -> Toast.makeText(this, "Please enter valid email", Toast.LENGTH_SHORT).show()
                password.isEmpty() -> Toast.makeText(this, "Please enter password", Toast.LENGTH_SHORT).show()
                else -> signInWithEmail(email, password)
            }
        }

        binding.etPassword.setOnTouchListener { _, motionEvent ->
            if (motionEvent.action == MotionEvent.ACTION_UP) {
                val drawableEnd = binding.etPassword.compoundDrawables[2]
                if (motionEvent.rawX >= (binding.etPassword.right - drawableEnd.bounds.width())) {
                    togglePasswordVisibility()
                    return@setOnTouchListener true
                }
            }
            false
        }

        binding.Signup.setOnClickListener {
            startActivity(Intent(this, SignUpActivity::class.java))
        }

        binding.ForgotPwd.setOnClickListener {
            startActivity(Intent(this, ForgotPasswordActivity::class.java))
        }
    }

    private fun signInWithEmail(email: String, password: String) {
        val dialog = LoadingDialog(this)
        dialog.show()

        FirebaseAuth.getInstance().signInWithEmailAndPassword(email, password)
            .addOnSuccessListener {
                fetchUserData(dialog)
            }
            .addOnFailureListener { e ->
                dialog.dismiss()
                Toast.makeText(this, e.message ?: "Sign-in failed", Toast.LENGTH_SHORT).show()
                Log.e("SignInActivity", "Email sign-in failed: $e")
            }
    }

    private fun signInWithGoogle() {
        val signInIntent = googleSignInClient.signInIntent
        startActivityForResult(signInIntent, RC_SIGN_IN)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == RC_SIGN_IN) {
            val task = GoogleSignIn.getSignedInAccountFromIntent(data)
            try {
                val account = task.getResult(ApiException::class.java)
                account?.idToken?.let { firebaseAuthWithGoogle(it) }
            } catch (e: ApiException) {
                Toast.makeText(this, "Google Sign-In failed: ${e.message}", Toast.LENGTH_SHORT).show()
                Log.e("SignInActivity", "Google Sign-In failed: $e")
            }
        }
    }

    private fun firebaseAuthWithGoogle(idToken: String) {
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        val dialog = LoadingDialog(this)
        dialog.show()

        FirebaseAuth.getInstance().signInWithCredential(credential)
            .addOnSuccessListener { authResult ->
                val user = authResult.user
                if (user != null) {
                    checkIfUserExistsInFirestore(user, dialog)
                } else {
                    dialog.dismiss()
                    Toast.makeText(this, "Authentication failed", Toast.LENGTH_SHORT).show()
                    Log.e("SignInActivity", "Firebase user is null after Google sign-in")
                }
            }
            .addOnFailureListener { e ->
                dialog.dismiss()
                Toast.makeText(this, "Authentication failed: ${e.message}", Toast.LENGTH_SHORT).show()
                Log.e("SignInActivity", "Google authentication failed: $e")
            }
    }

    private fun checkIfUserExistsInFirestore(user: FirebaseUser, dialog: LoadingDialog) {
        FirebaseFirestore.getInstance().collection("Users")
            .document(user.uid)
            .get()
            .addOnSuccessListener { document ->
                if (document.exists()) {
                    val userProfile = document.toUser()
                    if (userProfile != null) {
                        SharedPref(this).saveUserProfile(userProfile)
                        navigateBasedOnProfile(userProfile, dialog)
                    } else {
                        dialog.dismiss()
                        Toast.makeText(this, "Failed to parse user data", Toast.LENGTH_SHORT).show()
                        Log.e("SignInActivity", "Failed to deserialize user document: ${document.data}")
                    }
                } else {
                    val currentTime = com.google.firebase.Timestamp.now()
                    val newUser = User(
                        uid = user.uid,
                        name = user.displayName ?: "",
                        email = user.email ?: "",
                        signupType = "Google",
                        status = 1,
                        created = currentTime,
                        updated = currentTime
                    )
                    FirebaseFirestore.getInstance().collection("Users")
                        .document(user.uid)
                        .set(newUser, SetOptions.merge())
                        .addOnSuccessListener {
                            SharedPref(this).saveUserProfile(newUser)
                            navigateBasedOnProfile(newUser, dialog)
                        }
                        .addOnFailureListener { e ->
                            dialog.dismiss()
                            Toast.makeText(this, "Failed to create user: ${e.message}", Toast.LENGTH_SHORT).show()
                            Log.e("SignInActivity", "Failed to create user in Firestore: $e")
                        }
                }
            }
            .addOnFailureListener { e ->
                dialog.dismiss()
                Toast.makeText(this, "Failed to fetch user data: ${e.message}", Toast.LENGTH_SHORT).show()
                Log.e("SignInActivity", "Error fetching user document: $e")
            }
    }

    private fun navigateBasedOnProfile(userProfile: User, dialog: LoadingDialog) {
        dialog.dismiss()
        when (userProfile.status) {
            1 -> {
                startActivity(Intent(this, CompleteProfileActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                })
                finish()
            }
            2 -> {
                startActivity(Intent(this, ConcernsActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                })
                finish()
            }
            3 -> {
                startActivity(Intent(this, SaveDetailActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                })
                finish()
            }
            4 -> {
                startActivity(Intent(this, DashboardActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                })
                finish()
            }
            else -> {
                startActivity(Intent(this, CompleteProfileActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                })
                finish()
            }
        }
    }

    private fun fetchUserData(dialog: LoadingDialog) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: run {
            dialog.dismiss()
            Toast.makeText(this, "User not authenticated", Toast.LENGTH_SHORT).show()
            Log.w("SignInActivity", "Current user ID is null, cannot fetch user data")
            return
        }

        FirebaseFirestore.getInstance().collection("Users")
            .document(uid)
            .get()
            .addOnSuccessListener { document ->
                val userProfile = document.toUser()
                dialog.dismiss()
                if (userProfile != null) {
                    SharedPref(this).saveUserProfile(userProfile)
                    navigateBasedOnProfile(userProfile, dialog)
                } else {
                    Toast.makeText(this, "Failed to parse user data", Toast.LENGTH_SHORT).show()
                    Log.e("SignInActivity", "Failed to deserialize user document: ${document.data}")
                }
            }
            .addOnFailureListener { e ->
                dialog.dismiss()
                Toast.makeText(this, e.message ?: "Failed to fetch user data", Toast.LENGTH_SHORT).show()
                Log.e("SignInActivity", "Error fetching user document: $e")
            }
    }

    private fun DocumentSnapshot.toUser(): User? {
        return try {
            Log.d("SignInActivity", "Document data: ${data?.toString()}")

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
                Log.e("SignInActivity", "Error parsing status: $e")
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
                Log.e("SignInActivity", "Error parsing created: $e")
                null
            }
            val updated = try {
                when (val updatedValue = get("updated")) {
                    is Timestamp -> updatedValue
                    is String -> parseTimestamp(updatedValue)
                    else -> null
                }
            } catch (e: Exception) {
                Log.e("SignInActivity", "Error parsing updated: $e")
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
                Log.e("SignInActivity", "Error parsing lat_lng: $e")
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
                Log.e("SignInActivity", "Error parsing selectedConcerns: $e")
                emptyList()
            }
            val selectedEmergencyContacts = try {
                when (val contacts = get("selectedEmergencyContacts")) {
                    is List<*> -> contacts.filterIsInstance<String>()
                    is String -> contacts.split(",").map { it.trim() }
                    else -> emptyList()
                }
            } catch (e: Exception) {
                Log.e("SignInActivity", "Error parsing selectedEmergencyContacts: $e")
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
            Log.e("SignInActivity", "Error mapping document to User: $e")
            null
        }
    }

    private fun parseTimestamp(dateStr: String?): Timestamp? {
        if (dateStr.isNullOrEmpty()) {
            Log.w("SignInActivity", "Timestamp string is null or empty")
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
        Log.w("SignInActivity", "Cannot parse timestamp string: $dateStr")
        return null
    }

    private fun togglePasswordVisibility() {
        isPasswordVisible = !isPasswordVisible
        binding.etPassword.transformationMethod = if (isPasswordVisible) {
            HideReturnsTransformationMethod.getInstance()
        } else {
            PasswordTransformationMethod.getInstance()
        }
        binding.etPassword.setCompoundDrawablesWithIntrinsicBounds(
            0, 0,
            if (isPasswordVisible) R.drawable.ic_toggle_off else R.drawable.ic_toggle_on, 0
        )
    }

    private fun hideNavigationBar() {
        window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                        View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                )
    }

    private fun setTextIcon() {
        val textView = binding.txtTop
        val fullText = "Sign into your SafeStarr GPS Account"
        val safeStarrIndex = fullText.indexOf("SafeStarr")

        if (safeStarrIndex != -1) {
            val spannable = SpannableStringBuilder().apply {
                append(fullText.substring(0, safeStarrIndex))
                append(fullText.substring(safeStarrIndex, safeStarrIndex + "SafeStarr".length))
                append("\n")

                val gpsIndex = fullText.indexOf("GPS")
                append(fullText.substring(safeStarrIndex + "SafeStarr".length, gpsIndex + "GPS".length))
                append(" ")

                ContextCompat.getDrawable(this@SignInActivity, R.drawable.text_img)?.let { drawable ->
                    drawable.setBounds(0, 0, drawable.intrinsicWidth, drawable.intrinsicHeight)
                    val imageSpan = android.text.style.ImageSpan(drawable, android.text.style.ImageSpan.ALIGN_CENTER)
                    val drawableSpan = SpannableString(" ").apply {
                        setSpan(imageSpan, 0, 1, Spannable.SPAN_INCLUSIVE_EXCLUSIVE)
                    }
                    append(drawableSpan)
                    append(" ")
                }

                append(fullText.substring(gpsIndex + "GPS".length))
            }

            textView.text = spannable
            textView.gravity = android.view.Gravity.CENTER
        }
    }
}