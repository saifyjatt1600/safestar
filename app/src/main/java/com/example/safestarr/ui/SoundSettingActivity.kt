package com.example.safestarr.ui

import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.safestarr.adapeters.VoiceAdapter
import com.example.safestarr.adapeters.VoiceItem
import com.example.safestarr.databinding.ActivitySoundSettingBinding
import androidx.core.content.edit

class SoundSettingActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySoundSettingBinding
    private lateinit var voiceAdapter: VoiceAdapter
    private lateinit var sharedPreferences: SharedPreferences

    companion object {
        const val PREFS_NAME = "SoundSettings"
        const val KEY_SOUND_MODE = "sound_mode"
        const val KEY_SELECTED_TONE = "selected_tone"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivitySoundSettingBinding.inflate(layoutInflater)
        setContentView(binding.root)

        sharedPreferences = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)

        setupAdapter()
        listenClicks()
        initView()
        restoreSoundSettings()
    }

    private fun initView() {
        binding.icSoundOn.setOnClickListener {
            showCheck(binding.checkSoundOn)
            saveSoundMode("sound_on")
        }

        binding.icAlert.setOnClickListener {
            showCheck(binding.checkAlert)
            saveSoundMode("alert_only")
        }

        binding.icSoundoff.setOnClickListener {
            showCheck(binding.checkSoundOff)
            saveSoundMode("sound_off")
        }
    }

    private fun showCheck(selected: ImageView) {

        binding.checkSoundOn.visibility = View.GONE
        binding.checkAlert.visibility = View.GONE
        binding.checkSoundOff.visibility = View.GONE

        val params = selected.layoutParams as ViewGroup.MarginLayoutParams
        val scale = selected.context.resources.displayMetrics.density
        params.topMargin = (4 * scale).toInt()
        params.marginStart = (15 * scale).toInt()
        selected.layoutParams = params

        selected.visibility = View.VISIBLE
    }

    private fun saveSoundMode(mode: String) {
        sharedPreferences.edit().putString(KEY_SOUND_MODE, mode).apply()
    }

    private fun restoreSoundSettings() {
        val soundMode = sharedPreferences.getString(KEY_SOUND_MODE, "sound_on")
        when (soundMode) {
            "sound_on" -> showCheck(binding.checkSoundOn)
            "alert_only" -> showCheck(binding.checkAlert)
            "sound_off" -> showCheck(binding.checkSoundOff)
        }
    }

    private fun listenClicks() {
        binding.toolbar.setNavigationOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }
    }

    private fun setupAdapter() {
        val voiceList = listOf(
            VoiceItem("Tone 1", "voice1.mp3", "Short alert sound"),
            VoiceItem("Tone 2", "voice2.mp3", "Loud notification tone"),
            VoiceItem("Tone 3", "voice3.mp3")
        )

        voiceAdapter = VoiceAdapter(voiceList) { voiceItem ->
            sharedPreferences.edit { putString(KEY_SELECTED_TONE, voiceItem.fileName) }
            Toast.makeText(this, "Selected: ${voiceItem.name}", Toast.LENGTH_SHORT).show()
        }

        binding.rvVoice.apply {
            layoutManager = LinearLayoutManager(this@SoundSettingActivity)
            adapter = voiceAdapter
        }
    }
}