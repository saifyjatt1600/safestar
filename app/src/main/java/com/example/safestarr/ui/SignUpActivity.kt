package com.example.safestarr.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.text.Spannable
import android.text.SpannableString
import android.text.SpannableStringBuilder
import android.text.method.HideReturnsTransformationMethod
import android.text.method.PasswordTransformationMethod
import android.util.Patterns
import android.view.MotionEvent
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.example.safestarr.R
import com.example.safestarr.databinding.ActivitySignUpBinding
import com.example.safestarr.dialogs.LoadingDialog
import com.example.safestarr.utils.ApiClient
import com.example.safestarr.utils.SharedPref
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SignUpActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySignUpBinding
    private lateinit var sp: SharedPref
    private var isPasswordVisible = false
    private var isSendingEmail = false

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sp = SharedPref(this)
        enableEdgeToEdge()
        hideNavigationBar()

        binding = ActivitySignUpBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Clear stale data
        sp.clear()
        binding.etFullName.setText("")
        binding.etUserName.setText("")
        binding.etEmail.setText("")
        binding.etPassword.setText("")
        binding.etRepeatpwd.setText("")

        setTextIcon()

        binding.etPassword.setOnTouchListener { _, motionEvent ->
            if (motionEvent.action == MotionEvent.ACTION_UP) {
                val drawableEnd = binding.etPassword.compoundDrawables[2]
                if (drawableEnd != null && motionEvent.rawX >= (binding.etPassword.right - drawableEnd.bounds.width())) {
                    togglePasswordVisibility(true)
                    return@setOnTouchListener true
                }
            }
            false
        }

        binding.etRepeatpwd.setOnTouchListener { _, motionEvent ->
            if (motionEvent.action == MotionEvent.ACTION_UP) {
                val drawableEnd = binding.etRepeatpwd.compoundDrawables[2]
                if (drawableEnd != null && motionEvent.rawX >= (binding.etRepeatpwd.right - drawableEnd.bounds.width())) {
                    togglePasswordVisibility(false)
                    return@setOnTouchListener true
                }
            }
            false
        }

        binding.btnSignup.setOnClickListener {
            val name = binding.etFullName.text.toString().trim()
            val userName = binding.etUserName.text.toString().trim()
            val email = binding.etEmail.text.toString().trim()
            val password = binding.etPassword.text.toString().trim()
            val confirmPwd = binding.etRepeatpwd.text.toString().trim()
            val isTermsAccepted = binding.cb.isChecked

            when {
                name.isEmpty() -> Toast.makeText(this, "Please enter name", Toast.LENGTH_SHORT).show()
                userName.isEmpty() -> Toast.makeText(this, "Please enter username", Toast.LENGTH_SHORT).show()
                email.isEmpty() -> Toast.makeText(this, "Please enter email", Toast.LENGTH_SHORT).show()
                !Patterns.EMAIL_ADDRESS.matcher(email).matches() -> Toast.makeText(this, "Please enter valid email", Toast.LENGTH_SHORT).show()
                password.isEmpty() -> Toast.makeText(this, "Please enter password", Toast.LENGTH_SHORT).show()
                password.length < 8 -> Toast.makeText(this, "Password should be at least 8 characters", Toast.LENGTH_SHORT).show()
                confirmPwd.isEmpty() -> Toast.makeText(this, "Please confirm password", Toast.LENGTH_SHORT).show()
                confirmPwd != password -> Toast.makeText(this, "Password does not match", Toast.LENGTH_SHORT).show()
                !isTermsAccepted -> Toast.makeText(this, "Please accept the Terms and Conditions", Toast.LENGTH_SHORT).show()
                else -> checkUsernameAvailability(userName, email, password, name)
            }
        }

        binding.termAndCondition.setOnClickListener {
         startActivity(Intent(this, TermsAndConditionActivity::class.java))
        }

        binding.tvLogin.setOnClickListener {
            startActivity(Intent(this, SignInActivity::class.java))
        }
    }

    private fun checkUsernameAvailability(userName: String, email: String, password: String, name: String) {
        val dialog = LoadingDialog(this)
        dialog.show()

        FirebaseFirestore.getInstance().collection("Users")
            .whereEqualTo("userName", userName)
            .get()
            .addOnSuccessListener { documents ->
                if (!documents.isEmpty) {
                    dialog.dismiss()
                    Toast.makeText(this, "Username already taken. Please choose another.", Toast.LENGTH_SHORT).show()
                } else {
                    sendOtpToEmail(email, name, userName, password)
                }
            }
            .addOnFailureListener {
                dialog.dismiss()
                Toast.makeText(this, "Error checking username: ${it.message}", Toast.LENGTH_LONG).show()
            }
    }

    private fun sendOtpToEmail(email: String, name: String, userName: String, password: String) {
        if (isSendingEmail) return

        isSendingEmail = true
        val verificationCode = (1000..9999).random().toString()
        val dialog = LoadingDialog(this)
        dialog.show()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val response = ApiClient.emailApiService.sendVerificationEmail(
                    to = email,
                    subject = "Email Verification",
                    message = "Your SafeStarr verification code is: $verificationCode"
                )

                withContext(Dispatchers.Main) {
                    dialog.dismiss()
                    isSendingEmail = false

                    if (response.isSuccessful) {
                        val intent = Intent(this@SignUpActivity, OtpVerificationActivity::class.java).apply {
                            putExtra("email", email)
                            putExtra("name", name)
                            putExtra("userName", userName)
                            putExtra("password", password)
                            putExtra("otp", verificationCode)
                            putExtra("signupType", "email")
                        }
                        startActivity(intent)
                        finish()
                    } else {
                        Toast.makeText(this@SignUpActivity, "Failed to send OTP", Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    dialog.dismiss()
                    isSendingEmail = false
                    Toast.makeText(this@SignUpActivity, "Network error: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun togglePasswordVisibility(isPasswordField: Boolean) {
        isPasswordVisible = !isPasswordVisible
        val field = if (isPasswordField) binding.etPassword else binding.etRepeatpwd
        field.transformationMethod = if (isPasswordVisible) {
            HideReturnsTransformationMethod.getInstance()
        } else {
            PasswordTransformationMethod.getInstance()
        }
        field.setCompoundDrawablesWithIntrinsicBounds(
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
        val textView = binding.textTop
        val fullText = "Sign up for a SafeStarr GPS Account"
        val safeStarrIndex = fullText.indexOf("SafeStarr")

        if (safeStarrIndex != -1) {
            val spannable = SpannableStringBuilder().apply {
                append(fullText.substring(0, safeStarrIndex))
                append(fullText.substring(safeStarrIndex, safeStarrIndex + "SafeStarr".length))
                append("\n")

                val gpsIndex = fullText.indexOf("GPS")
                append(fullText.substring(safeStarrIndex + "SafeStarr".length, gpsIndex + "GPS".length))
                append(" ")

                ContextCompat.getDrawable(this@SignUpActivity, R.drawable.text_img)?.let { drawable ->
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