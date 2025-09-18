package com.example.safestarr.dialogs

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.net.ConnectivityManager
import android.util.Log
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.Toast
import com.example.safestarr.R
import com.example.safestarr.databinding.DeleteAccountDialogBinding
import com.example.safestarr.ui.SignInActivity
import com.example.safestarr.utils.Functions
import com.example.safestarr.utils.SharedPref
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.GoogleApiAvailability
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

class DeleteAccountDialog(
    private val context: Context,
    private val onConfirm: () -> Unit
) {
    private val TAG = "DeleteAccountDialog"
    private lateinit var dialog: Dialog
    private val RC_SIGN_IN = 9002
    private lateinit var googleSignInClient: GoogleSignInClient
    private var deletionInProgress = false
    private var retryCount = 0
    private val MAX_RETRIES = 2
    private val OPERATION_TIMEOUT = 30_000L // 30 seconds

    fun show() {
        dialog = Dialog(context)
        val binding = DeleteAccountDialogBinding.inflate(LayoutInflater.from(context))
        dialog.setContentView(binding.root)
        dialog.setCancelable(true)
        dialog.window?.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
        dialog.window?.setDimAmount(0f)
        dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

        // Initialize Google Sign-In
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(context.getString(R.string.default_web_client_id))
            .requestEmail()
            .build()
        googleSignInClient = GoogleSignIn.getClient(context, gso)

        binding.icCancel.setOnClickListener {
            try {
                dialog.dismiss()
                Log.d(TAG, "Dialog dismissed via icCancel")
            } catch (e: IllegalStateException) {
                Log.e(TAG, "Dialog already dismissed: $e")
            }
        }

        binding.btnDelete.setOnClickListener {
            try {
                dialog.dismiss()
                Log.d(TAG, "Dialog dismissed via btnDelete")
                if (context is Activity) {
                    if (!isNetworkAvailable()) {
                        Toast.makeText(context, "No internet connection", Toast.LENGTH_SHORT).show()
                        return@setOnClickListener
                    }
                    Functions.loadingDialog(true, context)
                    retryCount = 0 // Reset retry count
                    determineAuthMethodAndDelete()
                } else {
                    Log.e(TAG, "Context is not an Activity")
                    Toast.makeText(context, "Cannot proceed with deletion", Toast.LENGTH_SHORT).show()
                }
            } catch (e: IllegalStateException) {
                Log.e(TAG, "Dialog already dismissed: $e")
            }
        }

        try {
            dialog.show()
            Log.d(TAG, "DeleteAccountDialog shown")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to show dialog: $e")
            Toast.makeText(context, "Failed to show dialog", Toast.LENGTH_SHORT).show()
        }
    }

    private fun isNetworkAvailable(): Boolean {
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val activeNetwork = connectivityManager.activeNetworkInfo
        return activeNetwork != null && activeNetwork.isConnected
    }

    private fun isGooglePlayServicesAvailable(): Boolean {
        val googleApiAvailability = GoogleApiAvailability.getInstance()
        val resultCode = googleApiAvailability.isGooglePlayServicesAvailable(context)
        return if (resultCode != com.google.android.gms.common.ConnectionResult.SUCCESS) {
            Log.e(TAG, "Google Play Services unavailable: $resultCode")
            if (context is Activity) {
                Functions.loadingDialog(false, context)
            }
            Toast.makeText(context, "Google Play Services is not available", Toast.LENGTH_SHORT).show()
            false
        } else {
            true
        }
    }

    private fun determineAuthMethodAndDelete() {
        if (retryCount >= MAX_RETRIES) {
            if (context is Activity) {
                Functions.loadingDialog(false, context)
            }
            Toast.makeText(context, "Too many failed attempts. Please try again later.", Toast.LENGTH_LONG).show()
            Log.e(TAG, "Max retries ($MAX_RETRIES) reached for authentication")
            deletionInProgress = false
            return
        }

        deletionInProgress = true
        val user = FirebaseAuth.getInstance().currentUser
        if (user == null) {
            if (context is Activity) {
                Functions.loadingDialog(false, context)
            }
            Toast.makeText(context, "No user is signed in", Toast.LENGTH_SHORT).show()
            Log.e(TAG, "No authenticated user for deletion")
            deletionInProgress = false
            return
        }

        val isGoogleSignIn = user.providerData.any { it.providerId == "google.com" }
        Log.d(TAG, "User signed in with Google: $isGoogleSignIn")

        if (isGoogleSignIn) {
            if (context is Activity) {
                if (!isGooglePlayServicesAvailable()) {
                    deletionInProgress = false
                    return
                }
                Log.d(TAG, "Starting Google Sign-In for re-authentication (retry $retryCount)")
                // Check last signed-in account
                val lastAccount = GoogleSignIn.getLastSignedInAccount(context)
                Log.d(TAG, "Last signed-in Google account: ${lastAccount?.email ?: "none"}")

                // Try silent sign-in first
                googleSignInClient.silentSignIn().addOnCompleteListener { task ->
                    if (task.isSuccessful) {
                        Log.d(TAG, "Silent sign-in successful")
                        val account = task.result
                        account?.idToken?.let { token ->
                            handleGoogleSignInResult(token)
                        } ?: run {
                            if (context is Activity) {
                                Functions.loadingDialog(false, context)
                            }
                            Toast.makeText(context, "Silent sign-in failed: No token", Toast.LENGTH_SHORT).show()
                            Log.e(TAG, "Silent sign-in returned no ID token")
                            proceedWithPrompt()
                        }
                    } else {
                        Log.d(TAG, "Silent sign-in failed: ${task.exception}")
                        proceedWithPrompt()
                    }
                }
            } else {
                Functions.loadingDialog(false, context as Activity)
                Toast.makeText(context, "Cannot authenticate with Google", Toast.LENGTH_SHORT).show()
                deletionInProgress = false
            }
        } else {
            promptForPassword()
        }
    }

    private fun proceedWithPrompt() {
        if (context !is Activity) {
            Functions.loadingDialog(false, context as Activity)
            Toast.makeText(context, "Cannot authenticate with Google", Toast.LENGTH_SHORT).show()
            deletionInProgress = false
            return
        }

        // Clear existing Google Sign-In session
        googleSignInClient.signOut().addOnCompleteListener {
            Log.d(TAG, "Google Sign-In session cleared")
            val signInIntent = googleSignInClient.signInIntent
            try {
                context.startActivityForResult(signInIntent, RC_SIGN_IN)
                Log.d(TAG, "Google Sign-In intent launched")
            } catch (e: Exception) {
                if (context is Activity) {
                    Functions.loadingDialog(false, context)
                }
                Toast.makeText(context, "Failed to launch Google Sign-In: ${e.message}", Toast.LENGTH_SHORT).show()
                deletionInProgress = false
                Log.e(TAG, "Failed to launch Google Sign-In intent: $e")
            }
        }

        // Fallback timeout for Google Sign-In prompt
        CoroutineScope(Dispatchers.Main).launch {
            withTimeoutOrNull(OPERATION_TIMEOUT) {
                while (deletionInProgress) {
                    delay(1000)
                }
                null
            }
            if (deletionInProgress) {
                withContext(Dispatchers.Main) {
                    if (context is Activity) {
                        Functions.loadingDialog(false, context)
                        // Attempt direct deletion as fallback
                        CoroutineScope(Dispatchers.Main).launch {
                            try {
                                deleteAccountData()
                            } catch (e: Exception) {
                                Toast.makeText(context, "Fallback deletion failed: ${e.message}", Toast.LENGTH_SHORT).show()
                                Log.e(TAG, "Fallback deletion failed: $e")
                            }
                        }
                    }
                    Toast.makeText(context, "Google Sign-In timed out. Attempting deletion.", Toast.LENGTH_SHORT).show()
                    deletionInProgress = false
                }
                Log.e(TAG, "Google Sign-In prompt timed out")
            }
        }
    }

    private fun handleGoogleSignInResult(token: String) {
        CoroutineScope(Dispatchers.Main).launch {
            try {
                val result = withTimeoutOrNull(OPERATION_TIMEOUT) {
                    Log.d(TAG, "Re-authenticating with Google credential")
                    val credential = GoogleAuthProvider.getCredential(token, null)
                    FirebaseAuth.getInstance().currentUser?.reauthenticate(credential)?.await()
                    Log.d(TAG, "Google re-authentication successful")
                    deleteAccountData()
                    true
                }
                if (result == null) {
                    withContext(Dispatchers.Main) {
                        if (context is Activity) {
                            Functions.loadingDialog(false, context)
                        }
                        Toast.makeText(context, "Internet error: Operation timed out", Toast.LENGTH_SHORT).show()
                        deletionInProgress = false
                    }
                    Log.e(TAG, "Google re-authentication timed out")
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    if (context is Activity) {
                        Functions.loadingDialog(false, context)
                    }
                    Toast.makeText(context, "Authentication failed: ${e.message}", Toast.LENGTH_SHORT).show()
                    deletionInProgress = false
                }
                Log.e(TAG, "Google re-authentication failed: $e")
            }
        }
    }

    private fun promptForPassword() {
        if (context !is Activity) {
            Toast.makeText(context, "Cannot show authentication dialog", Toast.LENGTH_SHORT).show()
            deletionInProgress = false
            return
        }

        Functions.loadingDialog(false, context as Activity)

        val builder = androidx.appcompat.app.AlertDialog.Builder(context)
        val input = android.widget.EditText(context)
        input.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        input.hint = "Enter your password"

        val container = android.widget.LinearLayout(context)
        container.orientation = android.widget.LinearLayout.VERTICAL
        container.setPadding(50, 30, 50, 10)
        container.addView(input)

        builder.setTitle("Authentication Required")
            .setMessage("Please enter your password to delete your account.")
            .setView(container)
            .setPositiveButton("Authenticate") { _, _ ->
                val password = input.text.toString()
                if (password.isEmpty()) {
                    Toast.makeText(context, "Password cannot be empty", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }

                Functions.loadingDialog(true, context as Activity)
                val user = FirebaseAuth.getInstance().currentUser
                val email = user?.email ?: ""

                CoroutineScope(Dispatchers.Main).launch {
                    try {
                        val result = withTimeoutOrNull(OPERATION_TIMEOUT) {
                            val credential = EmailAuthProvider.getCredential(email, password)
                            user?.reauthenticate(credential)?.await()
                            deleteAccountData()
                            true
                        }
                        if (result == null) {
                            withContext(Dispatchers.Main) {
                                Functions.loadingDialog(false, context as Activity)
                                Toast.makeText(context, "Internet error: Operation timed out", Toast.LENGTH_SHORT).show()
                                deletionInProgress = false
                            }
                        }
                    } catch (e: Exception) {
                        withContext(Dispatchers.Main) {
                            Functions.loadingDialog(false, context as Activity)
                            Toast.makeText(context, "Authentication failed: ${e.message}", Toast.LENGTH_SHORT).show()
                            deletionInProgress = false
                        }
                        Log.e(TAG, "Email re-authentication failed: $e")
                    }
                }
            }
            .setNegativeButton("Cancel") { _, _ ->
                deletionInProgress = false
                Functions.loadingDialog(false, context as Activity)
            }
            .show()
    }

    fun handleActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        Log.d(TAG, "handleActivityResult called with requestCode: $requestCode, resultCode: $resultCode")
        if (requestCode == RC_SIGN_IN) {
            if (resultCode != Activity.RESULT_OK || !deletionInProgress) {
                if (context is Activity) {
                    Functions.loadingDialog(false, context as Activity)
                }
                Toast.makeText(context, "Google authentication canceled", Toast.LENGTH_SHORT).show()
                deletionInProgress = false
                Log.d(TAG, "Google Sign-In canceled or deletion not in progress")
                return
            }

            try {
                Log.d(TAG, "Processing Google Sign-In result")
                val task = GoogleSignIn.getSignedInAccountFromIntent(data)
                val account = task.getResult(ApiException::class.java)
                Log.d(TAG, "Google account retrieved: ${account?.email}")

                account?.idToken?.let { token ->
                    handleGoogleSignInResult(token)
                } ?: run {
                    if (context is Activity) {
                        Functions.loadingDialog(false, context as Activity)
                    }
                    Toast.makeText(context, "Failed to get Google authentication token", Toast.LENGTH_SHORT).show()
                    deletionInProgress = false
                    Log.e(TAG, "No Google ID token received")
                }
            } catch (e: ApiException) {
                if (context is Activity) {
                    Functions.loadingDialog(false, context as Activity)
                }
                Toast.makeText(context, "Google authentication failed: ${e.statusCode}", Toast.LENGTH_SHORT).show()
                deletionInProgress = false
                Log.e(TAG, "Google Sign-In ApiException: ${e.statusCode}, ${e.message}")
            } catch (e: Exception) {
                if (context is Activity) {
                    Functions.loadingDialog(false, context as Activity)
                }
                Toast.makeText(context, "Unexpected error: ${e.message}", Toast.LENGTH_SHORT).show()
                deletionInProgress = false
                Log.e(TAG, "Unexpected error in handleActivityResult: $e")
            }
        }
    }

    private suspend fun deleteAccountData() {
        if (!isNetworkAvailable()) {
            withContext(Dispatchers.Main) {
                if (context is Activity) {
                    Functions.loadingDialog(false, context as Activity)
                }
                Toast.makeText(context, "No internet connection", Toast.LENGTH_SHORT).show()
                deletionInProgress = false
            }
            Log.e(TAG, "No internet connection in deleteAccountData")
            return
        }

        val user = FirebaseAuth.getInstance().currentUser
        if (user == null) {
            withContext(Dispatchers.Main) {
                if (context is Activity) {
                    Functions.loadingDialog(false, context as Activity)
                }
                Toast.makeText(context, "No user is signed in", Toast.LENGTH_SHORT).show()
            }
            Log.e(TAG, "No authenticated user for deletion")
            deletionInProgress = false
            return
        }

        val uid = user.uid
        val db = FirebaseFirestore.getInstance()
        val batch = db.batch()
        val sharedPrefs = SharedPref(context)

        try {
            val result = withTimeoutOrNull(OPERATION_TIMEOUT) {
                Log.d(TAG, "Starting Firestore deletion for UID: $uid")
                // Delete Users document
                val userRef = db.collection("Users").document(uid)
                batch.delete(userRef)
                Log.d(TAG, "Queued deletion of Users document: $uid")

                // Delete UnsafeLocations
                val unsafeLocations = db.collection("UnsafeLocations")
                    .whereEqualTo("uid", uid)
                    .get()
                    .await()
                for (doc in unsafeLocations.documents) {
                    batch.delete(doc.reference)
                    Log.d(TAG, "Queued deletion of UnsafeLocations document: ${doc.id}")
                }

                // Delete SuspiciousActivities
                val suspiciousActivities = db.collection("SuspiciousActivities")
                    .whereEqualTo("userId", uid)
                    .get()
                    .await()
                for (doc in suspiciousActivities.documents) {
                    batch.delete(doc.reference)
                    Log.d(TAG, "Queued deletion of SuspiciousActivities document: ${doc.id}")
                }

                // Commit batch
                batch.commit().await()
                Log.d(TAG, "Firestore data deleted for UID: $uid")

                // Delete Firebase user
                user.delete().await()
                Log.d(TAG, "Firebase user deleted for UID: $uid")
                true
            }

            if (result == null) {
                withContext(Dispatchers.Main) {
                    if (context is Activity) {
                        Functions.loadingDialog(false, context as Activity)
                    }
                    Toast.makeText(context, "Internet error: Operation timed out", Toast.LENGTH_SHORT).show()
                    deletionInProgress = false
                }
                Log.e(TAG, "Firestore deletion timed out for UID: $uid")
                return
            }

            withContext(Dispatchers.Main) {
                if (context is Activity) {
                    Functions.loadingDialog(false, context as Activity)
                }
                sharedPrefs.clear()
                FirebaseAuth.getInstance().signOut()
                GoogleSignIn.getClient(context, GoogleSignInOptions.DEFAULT_SIGN_IN).signOut()
                onConfirm()
                val intent = Intent(context, SignInActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                context.startActivity(intent)
                if (context is Activity) {
                    context.finish()
                }
                Toast.makeText(context, "Account deleted successfully", Toast.LENGTH_SHORT).show()
                deletionInProgress = false
            }
            Log.d(TAG, "Account deletion completed successfully for UID: $uid")
        } catch (e: Exception) {
            withContext(Dispatchers.Main) {
                if (context is Activity) {
                    Functions.loadingDialog(false, context as Activity)
                }
                if (e is FirebaseAuthRecentLoginRequiredException) {
                    retryCount++
                    Toast.makeText(context, "Authentication required. Please try again.", Toast.LENGTH_LONG).show()
                    Log.d(TAG, "Retrying authentication due to RecentLoginRequiredException (retry $retryCount)")
                    determineAuthMethodAndDelete()
                } else {
                    Toast.makeText(context, "Failed to delete account: ${e.message}", Toast.LENGTH_LONG).show()
                    deletionInProgress = false
                }
            }
            Log.e(TAG, "Deletion failed for UID: $uid: ${e.message}", e)
        }
    }
}