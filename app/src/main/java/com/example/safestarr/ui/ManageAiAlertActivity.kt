package com.example.safestarr.ui

import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.safestarr.R
import com.example.safestarr.databinding.ActivityManageAiAlertBinding

class ManageAiAlertActivity : AppCompatActivity() {
    private lateinit var binding: ActivityManageAiAlertBinding
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding= ActivityManageAiAlertBinding.inflate(layoutInflater)
        setContentView(binding.root)

       binding.toolbar.setNavigationOnClickListener {
           onBackPressedDispatcher.onBackPressed()
       }
    }
}