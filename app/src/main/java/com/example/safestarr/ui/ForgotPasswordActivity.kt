package  com.example.safestarr.ui

import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ImageSpan
import android.text.style.StyleSpan
import android.util.Patterns
import android.view.Gravity
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.example.safestarr.R
import com.example.safestarr.databinding.ActivityForgotPasswordBinding
import com.google.firebase.auth.FirebaseAuth

class ForgotPasswordActivity : AppCompatActivity() {

    private lateinit var binding: ActivityForgotPasswordBinding
    private lateinit var auth: FirebaseAuth

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        hideNavigationBar()

        binding = ActivityForgotPasswordBinding.inflate(layoutInflater)
        setContentView(binding.root)

        auth = FirebaseAuth.getInstance()

        setTextIconWithDrawable()
        btnClicks()
    }

    private fun btnClicks() {
        binding.back.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        binding.Login.setOnClickListener {
            startActivity(Intent(this, SignInActivity::class.java))
        }

        binding.btnSendCode.setOnClickListener {
            val email = binding.etEmail.text.toString().trim()

            if (email.isEmpty()) {
                Toast.makeText(this, "Please enter your email", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                Toast.makeText(this, "Please enter a valid email", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            sendPasswordResetEmail(email)
        }
    }

    private fun sendPasswordResetEmail(email: String) {
        auth.sendPasswordResetEmail(email)
            .addOnCompleteListener { task ->
                if (task.isSuccessful) {

                    Toast.makeText(this, "Password reset link sent to $email", Toast.LENGTH_SHORT).show()
                    startActivity(Intent(this, LinkSentDoneActivity::class.java))
                    finish()
                } else {

                    val errorMessage = task.exception?.message ?: "Failed to send password reset email"
                    if (errorMessage.contains("no user record", ignoreCase = true)) {
                        Toast.makeText(this, "No user found with this email", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(this, errorMessage, Toast.LENGTH_SHORT).show()
                    }
                }
            }
    }

    private fun setTextIconWithDrawable() {
        val textView = findViewById<TextView>(R.id.text2)
        val fullText = getString(R.string.NoWorry)

        val safeStarrText = "SafeStarr GPS ️"
        val safeStarrIndex = fullText.indexOf(safeStarrText)
        val toSendText = "to send you a password reset link"
        val toSendIndex = fullText.indexOf(toSendText)

        if (safeStarrIndex != -1 && toSendIndex != -1) {
            val spannable = SpannableStringBuilder()

            spannable.append(fullText.substring(0, safeStarrIndex))

            val boldSpan = StyleSpan(Typeface.BOLD)
            spannable.append(safeStarrText)
            spannable.setSpan(
                boldSpan,
                spannable.length - safeStarrText.length,
                spannable.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )

            spannable.append(fullText.substring(safeStarrIndex + safeStarrText.length, toSendIndex))

            spannable.append(" ")

            val drawable = ContextCompat.getDrawable(this, R.drawable.textimg2)?.apply {
                setBounds(0, 0, intrinsicWidth, intrinsicHeight)
            }
            drawable?.let {
                val imageSpan = ImageSpan(it, ImageSpan.ALIGN_CENTER)
                spannable.setSpan(
                    imageSpan,
                    spannable.length - 1,
                    spannable.length,
                    Spannable.SPAN_INCLUSIVE_EXCLUSIVE
                )
            }

            spannable.append(" ")

            spannable.append(fullText.substring(toSendIndex))

            textView.text = spannable
            textView.gravity = Gravity.CENTER
        }
    }
    private fun hideNavigationBar() {
        window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                )
    }
}

