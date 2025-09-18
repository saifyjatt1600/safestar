package com.example.safestarr.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.example.safestarr.dataModel.Feedback
import com.example.safestarr.databinding.ActivityContactUsBinding
import com.example.safestarr.utils.FireRef
import com.example.safestarr.utils.Functions
import com.example.safestarr.utils.SharedPref
import com.google.firebase.Timestamp

class ContactUsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityContactUsBinding
    private lateinit var sharedPref: SharedPref

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityContactUsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        sharedPref = SharedPref(this)
        hideNavigationBar()
        initViews()
    }

    private fun initViews() {
        binding.toolbar.setNavigationOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        binding.tvWeb.setOnClickListener {
            val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.appistansoft.com"))
            startActivity(browserIntent)
        }

        binding.tvGmail.setOnClickListener {
            val intent = Intent(Intent.ACTION_SEND)
            val recipients = arrayOf("appisatn7@gmail.com")
            intent.putExtra(Intent.EXTRA_EMAIL, recipients)
            intent.type = "message/rfc822"
            intent.setPackage("com.google.android.gm")
            startActivity(Intent.createChooser(intent, "Send mail"))
        }

        binding.btnSend.setOnClickListener {
            submitFeedback()
        }
    }

    private fun submitFeedback() {
        val name = binding.etName.text.toString().trim()
        val email = binding.etEmail.text.toString().trim()
        val subject = binding.etContact.text.toString().trim()
        val feedback = binding.etDescription.text.toString().trim()

        when {
            name.isEmpty() -> {
                showToast("Enter your name")
                return
            }
            subject.isEmpty() -> {
                showToast("Enter your subject")
                return
            }
            email.isEmpty() -> {
                showToast("Enter your email")
                return
            }
            !Functions.isValidEmailAddress(email) -> {
                showToast("Enter a valid email")
                return
            }
            feedback.isEmpty() -> {
                showToast("Enter feedback")
                return
            }
            else -> {
                sendFeedbackToFirebase(name, email, subject, feedback)
            }
        }
    }

    private fun sendFeedbackToFirebase(name: String, email: String, subject: String, feedback: String) {
        val user = sharedPref.getUserProfile()
        val feedbackData = Feedback(
            Id = Functions.customAutoId(),
            dateAsked = Timestamp.now(),
            email = email,
            feedback = feedback,
            name = name,
            reply = "",
            status = "unread",
            subject = subject,
            uid = user?.uid
        )

        Functions.loadingDialog(true, this)

        FireRef.feedback.document(feedbackData.Id!!).set(feedbackData)
            .addOnCompleteListener { task ->
                Functions.loadingDialog(false, this)
                if (task.isSuccessful) {
                    clearInputs()
                    Functions.hideKeyboard(this, binding.root)
                    showToast("Your feedback has been submitted successfully!")
                    startActivity(Intent(this, DashboardActivity::class.java))
                } else {
                    showToast("Something went wrong. Please try again.")
                }
            }
    }

    private fun clearInputs() {
        binding.etName.text.clear()
        binding.etEmail.text.clear()
        binding.etContact.text.clear()
        binding.etDescription.text.clear()
    }

    private fun showToast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun hideNavigationBar() {
        window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                )
    }
}