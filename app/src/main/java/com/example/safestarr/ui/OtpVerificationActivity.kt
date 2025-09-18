package com.example.safestarr.ui

import android.content.ClipboardManager
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.KeyEvent
import android.view.animation.AnimationUtils
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.example.safestarr.R
import com.example.safestarr.dataModel.User
import com.example.safestarr.databinding.ActivityOtpVerificationBinding
import com.example.safestarr.dialogs.LoadingDialog
import com.example.safestarr.utils.SharedPref
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.Timestamp
import kotlin.random.Random

class OtpVerificationActivity : AppCompatActivity() {
    private lateinit var binding: ActivityOtpVerificationBinding
    private lateinit var otpBoxes: List<android.widget.EditText>
    private lateinit var verificationCode: String
    private lateinit var email: String
    private lateinit var name: String
    private lateinit var userName: String
    private lateinit var password: String
    private lateinit var signupType: String
    private lateinit var auth: FirebaseAuth
    private lateinit var sp: SharedPref
    private lateinit var loadingDialog: LoadingDialog

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityOtpVerificationBinding.inflate(layoutInflater)
        setContentView(binding.root)

        auth = FirebaseAuth.getInstance()
        sp = SharedPref(this)
        loadingDialog = LoadingDialog(this)

        verificationCode = intent.getStringExtra("otp") ?: run {
            Toast.makeText(this, "Invalid verification code", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        email = intent.getStringExtra("email") ?: run {
            Toast.makeText(this, "Email not provided", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        name = intent.getStringExtra("name") ?: ""
        userName = intent.getStringExtra("userName") ?: ""
        password = intent.getStringExtra("password") ?: ""
        signupType = intent.getStringExtra("signupType") ?: "email"

        setupOtpBoxes()
        setupButtons()
        setupPasteFunctionality()
    }

    private fun setupOtpBoxes() {
        otpBoxes = listOf(
            binding.otpBox1,
            binding.otpBox2,
            binding.otpBox3,
            binding.otpBox4
        )

        otpBoxes.forEach { it.setBackgroundResource(R.drawable.emty_box_bg) }

        otpBoxes.forEachIndexed { index, editText ->
            editText.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}

                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    editText.setBackgroundResource(
                        if (s.isNullOrEmpty()) R.drawable.emty_box_bg
                        else R.drawable.fill_box_bg
                    )

                    if (s?.length == 1 && index < otpBoxes.size - 1) {
                        otpBoxes[index + 1].requestFocus()
                    }
                }

                override fun afterTextChanged(s: Editable?) {}
            })

            editText.setOnKeyListener { _, keyCode, event ->
                if (keyCode == KeyEvent.KEYCODE_DEL &&
                    event.action == KeyEvent.ACTION_DOWN &&
                    editText.text.isEmpty() &&
                    index > 0
                ) {
                    otpBoxes[index - 1].requestFocus()
                    otpBoxes[index - 1].text.clear()
                    true
                } else {
                    false
                }
            }
        }

        otpBoxes[0].requestFocus()
    }

    private fun setupButtons() {
        binding.btnSendCode.setOnClickListener {
            verifyOtpAndCreateAccount()
        }

        binding.back.setOnClickListener {
            finish()
        }

        binding.resend.setOnClickListener {
            resendOtp()
        }
    }

    private fun resendOtp() {
        // Generate a new 4-digit OTP
        verificationCode = Random.nextInt(1000, 10000).toString().padStart(4, '0')

        // Simulate sending OTP to email (replace with actual email service)
        sendOtpToEmail(verificationCode)

        // Clear existing OTP input
        clearOtpBoxes()

        Toast.makeText(this, "New OTP sent to $email", Toast.LENGTH_SHORT).show()
    }

    private fun sendOtpToEmail(otp: String) {
        // Placeholder for email sending logic
        // In a real app, use an email service (e.g., SendGrid, Firebase Functions, SMTP)
        Toast.makeText(this, "OTP $otp sent to $email", Toast.LENGTH_LONG).show()
    }

    private fun setupPasteFunctionality() {
        otpBoxes[0].setOnLongClickListener {
            val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
            if (clipboard.hasPrimaryClip()) {
                val clipData = clipboard.primaryClip
                if (clipData != null && clipData.itemCount > 0) {
                    val pasteData = clipData.getItemAt(0).text.toString()
                    if (pasteData.length == 4 && pasteData.matches(Regex("\\d+"))) {
                        fillOtpBoxes(pasteData)
                        return@setOnLongClickListener true
                    }
                }
            }
            false
        }
    }

    private fun verifyOtpAndCreateAccount() {
        val enteredOtp = otpBoxes.joinToString("") { it.text.toString() }

        when {
            enteredOtp.length != 4 -> {
                Toast.makeText(this, "Please enter 4-digit OTP", Toast.LENGTH_SHORT).show()
                otpBoxes[0].requestFocus()
            }
            enteredOtp == verificationCode -> {
                createUserAccount()
            }
            else -> {
                val shake = AnimationUtils.loadAnimation(this, R.anim.shake)
                binding.otpContainer.startAnimation(shake)
                Toast.makeText(this, "Invalid OTP", Toast.LENGTH_SHORT).show()
                clearOtpBoxes()
            }
        }
    }

    private fun clearOtpBoxes() {
        otpBoxes.forEach {
            it.text.clear()
            it.setBackgroundResource(R.drawable.emty_box_bg)
        }
        otpBoxes[0].requestFocus()
    }

    private fun createUserAccount() {
        loadingDialog.show()

        if (email.isEmpty() || password.isEmpty() || name.isEmpty() || userName.isEmpty()) {
            loadingDialog.dismiss()
            Toast.makeText(this, "Invalid user data", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        auth.createUserWithEmailAndPassword(email, password)
            .addOnSuccessListener {
                val user = auth.currentUser
                if (user != null) {
                    saveUserToFirestore(user.uid)
                } else {
                    loadingDialog.dismiss()
                    Toast.makeText(this, "User creation failed: No user authenticated", Toast.LENGTH_SHORT).show()
                    auth.signOut()
                }
            }
            .addOnFailureListener { exception ->
                loadingDialog.dismiss()
                val message = when (exception.message?.contains("network", ignoreCase = true)) {
                    true -> "Network error: Please check your internet connection"
                    else -> "Authentication failed: ${exception.message}"
                }
                Toast.makeText(this, message, Toast.LENGTH_LONG).show()
            }
    }

    private fun saveUserToFirestore(uid: String) {
        val currentTime = com.google.firebase.Timestamp.now()
        val userProfile = User(
            uid = uid,
            name = name,
            userName = userName,
            email = email,
            password = password, // Note: Storing passwords is not recommended; consider removing
            signupType = signupType,
            status = 1,
            created = currentTime,
            updated = currentTime
        )

        FirebaseFirestore.getInstance().collection("Users")
            .document(uid)
            .set(userProfile, SetOptions.merge())
            .addOnSuccessListener {
                sp.saveUserProfile(userProfile)
                loadingDialog.dismiss()
                Toast.makeText(this, "User created successfully", Toast.LENGTH_SHORT).show()
                navigateToCompleteProfile()
            }
            .addOnFailureListener { exception ->
                loadingDialog.dismiss()
                val message = when (exception.message?.contains("network", ignoreCase = true)) {
                    true -> "Network error: Failed to save user data. Please check your internet connection"
                    else -> "Failed to save user data: ${exception.message}"
                }
                Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                auth.signOut()
            }
    }

    private fun navigateToCompleteProfile() {
        startActivity(Intent(this, CompleteProfileActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        })
        finish()
    }

    private fun fillOtpBoxes(otp: String) {
        for (i in otp.indices) {
            otpBoxes[i].setText(otp[i].toString())
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (loadingDialog.isShowing) {
            loadingDialog.dismiss()
        }
    }
}