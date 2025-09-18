package com.example.safestarr.ui

import android.content.Intent
import android.os.Bundle
import android.text.Spannable
import android.text.SpannableString
import android.text.SpannableStringBuilder
import android.text.style.DynamicDrawableSpan.ALIGN_CENTER
import android.text.style.ImageSpan
import android.view.Gravity
import android.view.View
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.example.safestarr.R
import com.example.safestarr.databinding.ActivityLinkSentDoneBinding

class LinkSentDoneActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLinkSentDoneBinding
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        hideNavigationBar()
        binding= ActivityLinkSentDoneBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setTextIconWithDrawable()

        binding.btnDone.setOnClickListener {
            startActivity(Intent(this, SignInActivity::class.java))
        }

    }

    private fun setTextIconWithDrawable() {
        val textView = findViewById<TextView>(R.id.textView)
        val fullText = getString(R.string.PasswordRequestDone)

        val safeStarrIndex = fullText.indexOf("SafeStarr GPS ️")
        val hasEmailedIndex = fullText.indexOf("has emailed")

        if (safeStarrIndex != -1 && hasEmailedIndex != -1) {
            val spannable = SpannableStringBuilder()


            spannable.append(fullText.substring(0, safeStarrIndex + "SafeStarr GPS ️".length))
            spannable.append(" ")


            val drawable = ContextCompat.getDrawable(this, R.drawable.textimg2)
            drawable?.setBounds(0, 0, drawable.intrinsicWidth, drawable.intrinsicHeight)
            if (drawable != null) {
                val imageSpan = ImageSpan(drawable, ALIGN_CENTER)
                val drawableSpan = SpannableString(" ")
                drawableSpan.setSpan(imageSpan, 0, 1, Spannable.SPAN_INCLUSIVE_EXCLUSIVE)
                spannable.append(drawableSpan)
            }

            spannable.append(" ")


            spannable.append(fullText.substring(hasEmailedIndex))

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