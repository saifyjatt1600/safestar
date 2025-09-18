package com.example.safestarr.ui

import android.os.Bundle
import android.text.method.HideReturnsTransformationMethod
import android.text.method.PasswordTransformationMethod
import android.view.View
import android.widget.EditText
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.example.safestarr.R
import com.example.safestarr.databinding.ActivityChangePasswordBinding
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore

class ChangePasswordActivity : AppCompatActivity() {

    private lateinit var binding: ActivityChangePasswordBinding
    private lateinit var auth: FirebaseAuth
    private var isOldPasswordVisible = false
    private var isNewPasswordVisible = false
    private var isConfirmPasswordVisible = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityChangePasswordBinding.inflate(layoutInflater)
        setContentView(binding.root)
        hideNavigationBar()

        auth = FirebaseAuth.getInstance()

        setupPasswordVisibilityToggle()
        listenClicks()
    }

    private fun listenClicks() {
        binding.toolbar.setNavigationOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        binding.btnCreate.setOnClickListener {
            changePassword()
        }
    }

    private fun setupPasswordVisibilityToggle() {
        binding.etPassword.setOnClickListener {
            togglePasswordVisibility(binding.etPassword, isPasswordField = 1)
        }
        binding.etNewPassword.setOnClickListener {
            togglePasswordVisibility(binding.etNewPassword, isPasswordField = 2)
        }
        binding.etConfPassword.setOnClickListener {
            togglePasswordVisibility(binding.etConfPassword, isPasswordField = 3)
        }

        // Initialize drawables
        binding.etPassword.setCompoundDrawablesWithIntrinsicBounds(0, 0, R.drawable.ic_toggle_on, 0)
        binding.etNewPassword.setCompoundDrawablesWithIntrinsicBounds(0, 0, R.drawable.ic_toggle_on, 0)
        binding.etConfPassword.setCompoundDrawablesWithIntrinsicBounds(0, 0, R.drawable.ic_toggle_on, 0)
    }

    private fun togglePasswordVisibility(field: EditText, isPasswordField: Int) {
        when (isPasswordField) {
            1 -> {
                isOldPasswordVisible = !isOldPasswordVisible
                field.transformationMethod = if (isOldPasswordVisible) {
                    HideReturnsTransformationMethod.getInstance()
                } else {
                    PasswordTransformationMethod.getInstance()
                }
                field.setCompoundDrawablesWithIntrinsicBounds(
                    0, 0,
                    if (isOldPasswordVisible) R.drawable.ic_toggle_off else R.drawable.ic_toggle_on, 0
                )
            }
            2 -> {
                isNewPasswordVisible = !isNewPasswordVisible
                field.transformationMethod = if (isNewPasswordVisible) {
                    HideReturnsTransformationMethod.getInstance()
                } else {
                    PasswordTransformationMethod.getInstance()
                }
                field.setCompoundDrawablesWithIntrinsicBounds(
                    0, 0,
                    if (isNewPasswordVisible) R.drawable.ic_toggle_off else R.drawable.ic_toggle_on, 0
                )
            }
            3 -> {
                isConfirmPasswordVisible = !isConfirmPasswordVisible
                field.transformationMethod = if (isConfirmPasswordVisible) {
                    HideReturnsTransformationMethod.getInstance()
                } else {
                    PasswordTransformationMethod.getInstance()
                }
                field.setCompoundDrawablesWithIntrinsicBounds(
                    0, 0,
                    if (isConfirmPasswordVisible) R.drawable.ic_toggle_off else R.drawable.ic_toggle_on, 0
                )
            }
        }
        field.setSelection(field.text.length) // Move cursor to end
    }

    private fun changePassword() {
        val oldPassword = binding.etPassword.text.toString().trim()
        val newPassword = binding.etNewPassword.text.toString().trim()
        val confirmPassword = binding.etConfPassword.text.toString().trim()

        // Input validation
        if (oldPassword.isEmpty()) {
            binding.etPassword.error = "Enter your old password"
            binding.etPassword.requestFocus()
            return
        }

        if (newPassword.isEmpty()) {
            binding.etNewPassword.error = "Enter a new password"
            binding.etNewPassword.requestFocus()
            return
        }

        if (newPassword.length < 8) {
            binding.etNewPassword.error = "Password must be at least 8 characters"
            binding.etNewPassword.requestFocus()
            return
        }

        if (confirmPassword.isEmpty()) {
            binding.etConfPassword.error = "Confirm your new password"
            binding.etConfPassword.requestFocus()
            return
        }

        if (newPassword != confirmPassword) {
            binding.etConfPassword.error = "Passwords do not match"
            binding.etConfPassword.requestFocus()
            return
        }

        val user: FirebaseUser? = auth.currentUser
        if (user == null || user.email == null) {
            Toast.makeText(this, "User not logged in", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        binding.btnCreate.isEnabled = false

        val credential = EmailAuthProvider.getCredential(user.email!!, oldPassword)
        user.reauthenticate(credential).addOnSuccessListener {

            user.updatePassword(newPassword).addOnSuccessListener {

                updatePasswordInFirestore(user.uid, newPassword)
            }.addOnFailureListener { e ->
                Toast.makeText(this, "Failed to change password: ${e.message}", Toast.LENGTH_SHORT).show()
                binding.btnCreate.isEnabled = true
            }
        }.addOnFailureListener { e ->
            binding.etPassword.error = "Incorrect old password"
            binding.etPassword.requestFocus()
            Toast.makeText(this, "Authentication failed: ${e.message}", Toast.LENGTH_SHORT).show()
            binding.btnCreate.isEnabled = true
        }
    }

    private fun updatePasswordInFirestore(uid: String, newPassword: String) {
        val firestore = FirebaseFirestore.getInstance()
        firestore.collection("Users")
            .document(uid)
            .update("password", newPassword)
            .addOnSuccessListener {
                Toast.makeText(this, "Password changed successfully", Toast.LENGTH_SHORT).show()
                finish()
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Failed to update password in database: ${e.message}", Toast.LENGTH_SHORT).show()
                binding.btnCreate.isEnabled = true
            }
    }

    private fun hideNavigationBar() {
        window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                )
    }
}