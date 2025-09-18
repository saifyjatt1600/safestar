/*
package com.example.safestarr.dialogs

import android.annotation.SuppressLint
import android.app.Dialog
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.media.MediaPlayer
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.ImageView
import android.widget.TextView
import com.example.safestarr.R
import com.example.safestarr.dataModel.MyUnsafeLocation
import com.example.safestarr.utils.SharedPref
import java.text.DecimalFormat
import java.util.Locale

class NotificationAlert(
    context: Context,
    private val unsafeLocation: MyUnsafeLocation,
    private val distanceKm: Float,
    private val onConfirm: () -> Unit = {}
) : Dialog(context) {

    private lateinit var sharedPref: SharedPref
    private lateinit var sharedPreferences: SharedPreferences
    private var textToSpeech: TextToSpeech? = null
    private var alertDescription: String = ""
    private var isTtsInitialized: Boolean = false
    private var mediaPlayer: MediaPlayer? = null
    private val TAG = "NotificationAlert"

    companion object {
        const val PREFS_NAME = "SoundSettings"
        const val KEY_SOUND_MODE = "sound_mode"
        const val KEY_SELECTED_TONE = "selected_tone"
    }

    @SuppressLint("MissingInflatedId")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        setContentView(R.layout.notification_alert)
        setCancelable(true)

        window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        window?.setDimAmount(0f)
        window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

        sharedPref = SharedPref(context)
        sharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        // Initialize TextToSpeech with retry logic
        initializeTextToSpeech()

        val icViolent = findViewById<ImageView>(R.id.ic_voilent)
        val txtTitle = findViewById<TextView>(R.id.txtTitle)
        val txtDescription = findViewById<TextView>(R.id.txtDescription)
        val btnDone = findViewById<View>(R.id.btnDone)
        val icCross = findViewById<ImageView>(R.id.icCross)

        btnDone?.setOnClickListener {
            try {
                onConfirm()
                dismiss()
                Log.d(TAG, "Dialog dismissed via btnDone with onConfirm")
            } catch (e: IllegalStateException) {
                Log.e(TAG, "Dialog already dismissed: $e")
            }
        }

        icCross?.setOnClickListener {
            try {
                dismiss()
                Log.d(TAG, "Dialog dismissed via icCross")
            } catch (e: IllegalStateException) {
                Log.e(TAG, "Dialog already dismissed: $e")
            }
        }

        val decimalFormat = DecimalFormat("#.#")
        val distanceText = "${decimalFormat.format(distanceKm)} km"

        // Match categories with Firestore values from AddUnsafeLocationActivity
        when (unsafeLocation.category) {
            "Overspeeding" -> {
                icViolent.setImageResource(R.drawable.ic_notification)
                txtTitle.text = "Over Speeding Alert"
                alertDescription = "You are exceeding your speed limit. It's too risky."
                txtDescription.text = alertDescription
            }
            "Car Jacking" -> {
                icViolent.setImageResource(R.drawable.ic_car_jacking)
                txtTitle.text = "Car Jacking Alert"
                alertDescription = "You're nearing an area with a high risk of car jackings, about $distanceText ahead. Stay vigilant and keep your vehicle locked. Consider changing your route for safety."
                txtDescription.text = alertDescription
            }
            "High Car Theft Area" -> {
                icViolent.setImageResource(R.drawable.ic_car_theaft)
                txtTitle.text = "High Car Theft Area Alert"
                alertDescription = "You are approaching an area with a high risk of car theft, approximately $distanceText ahead. Please ensure your vehicle is secure and avoid leaving valuables visible inside. Consider altering your route if possible to minimize the risk of theft."
                txtDescription.text = alertDescription
            }
            "High Crime Areas" -> {
                icViolent.setImageResource(R.drawable.ic_crime_areas_alert)
                txtTitle.text = "High Crime Area Alert"
                alertDescription = "You are approaching an area with a high crime rate, approximately $distanceText ahead. Please be vigilant and be careful of your surroundings. Consider altering your route if possible to avoid potential risks."
                txtDescription.text = alertDescription
            }
            "High Violent Crime" -> {
                icViolent.setImageResource(R.drawable.ic_voilent_crime)
                txtTitle.text = "High Violent Crime Area Alert"
                alertDescription = "You are approaching an area with a high rate of violent crime, approximately $distanceText ahead. Please exercise extreme caution and remain vigilant. Avoid confrontation and stay in well-lit, populated areas. Consider altering your route if possible to ensure your safety."
                txtDescription.text = alertDescription
            }
            "Historical Sundown Towns" -> {
                icViolent.setImageResource(R.drawable.ic_historical_sundown)
                txtTitle.text = "Historical Sundown Town Alert"
                alertDescription = "You are approaching a historical sundown town, approximately $distanceText ahead. Please be aware of the area's historical significance and exercise caution, especially if you belong to marginalized communities. Consider adjusting your route if needed to ensure your safety."
                txtDescription.text = alertDescription
            }
            "Kidnappings" -> {
                icViolent.setImageResource(R.drawable.ic_alert_kidnapping)
                txtTitle.text = "Kidnapping Alert"
                alertDescription = "You are approaching an area with a recently reported kidnapping, approximately $distanceText ahead. Stay cautious and avoid isolated areas."
                txtDescription.text = alertDescription
            }
            "Racially Discriminatory Area" -> {
                icViolent.setImageResource(R.drawable.ic_raically)
                txtTitle.text = "Racially Discriminatory Area Alert"
                alertDescription = "You're nearing a known racially discriminatory area, about $distanceText ahead. Exercise vigilance, especially if you belong to marginalized groups. Consider altering your route for safety."
                txtDescription.text = alertDescription
            }
            "Registered Sex Offenders" -> {
                icViolent.setImageResource(R.drawable.ic_sexual)
                txtTitle.text = "Sexual Assault Risk Alert"
                alertDescription = "You are approaching an area with a high presence of registered sex offenders, approximately $distanceText ahead. Stay cautious and avoid traveling alone if possible."
                txtDescription.text = alertDescription
            }
            else -> {
                icViolent.setImageResource(R.drawable.ic_high_crime_area_marker)
                txtTitle.text = "Unknown Unsafe Area Alert"
                alertDescription = "You are approaching an unknown unsafe area, approximately $distanceText ahead. Please stay vigilant."
                txtDescription.text = alertDescription
                Log.w(TAG, "Unknown category: ${unsafeLocation.category}")
            }
        }

        // Trigger TTS and tone if applicable
        if (sharedPref.getBoolean("voice_alerts", true)) {
            speakAlert()
        }
        playAlertTone()
    }

    private fun initializeTextToSpeech() {
        textToSpeech = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val result = textToSpeech?.setLanguage(Locale.US)
                if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                    Log.e(TAG, "TTS language not supported: Locale.US")
                    textToSpeech?.setLanguage(Locale.getDefault())
                }
                isTtsInitialized = true
                Log.d(TAG, "TextToSpeech initialized successfully")
                if (sharedPref.getBoolean("voice_alerts", true)) {
                    speakAlert()
                }
            } else {
                Log.e(TAG, "TextToSpeech initialization failed: $status")
                isTtsInitialized = false
            }
        }
    }

    private fun speakAlert() {
        if (!isTtsInitialized) {
            Log.w(TAG, "TTS not initialized yet, skipping speak")
            return
        }
        if (alertDescription.isNotEmpty()) {
            textToSpeech?.speak(alertDescription, TextToSpeech.QUEUE_FLUSH, null, null)
            Log.d(TAG, "Speaking alert: $alertDescription")
        } else {
            Log.w(TAG, "No alert description to speak")
        }
    }

    private fun playAlertTone() {
        val soundMode = sharedPreferences.getString(KEY_SOUND_MODE, "sound_on")
        if (soundMode != "sound_on" && soundMode != "alert_only") {
            Log.d(TAG, "Sound mode is $soundMode, skipping tone playback")
            return
        }

        val fileName = sharedPreferences.getString(KEY_SELECTED_TONE, "voice1.mp3")
        try {
            mediaPlayer?.release()
            mediaPlayer = null

            val resId = when (fileName) {
                "voice1.mp3" -> R.raw.candy
                "voice2.mp3" -> R.raw.happ_unbeat
                "voice3.mp3" -> R.raw.fm_freemusic_happy
                else -> {
                    Log.w(TAG, "Unknown tone file: $fileName")
                    return
                }
            }

            mediaPlayer = MediaPlayer.create(context, resId)
            mediaPlayer?.start()
            Log.d(TAG, "Playing tone: $fileName for 2 seconds")

            // Stop after 2 seconds
            window?.decorView?.postDelayed({
                try {
                    mediaPlayer?.stop()
                    mediaPlayer?.release()
                    mediaPlayer = null
                    Log.d(TAG, "Tone playback stopped")
                } catch (e: Exception) {
                    Log.e(TAG, "Error stopping tone: $e")
                }
            }, 2000)
        } catch (e: Exception) {
            Log.e(TAG, "Error playing tone: $e")
        }
    }

    override fun onStop() {
        super.onStop()
        textToSpeech?.stop()
        textToSpeech?.shutdown()
        textToSpeech = null
        isTtsInitialized = false
        Log.d(TAG, "TextToSpeech stopped and shut down")

        mediaPlayer?.stop()
        mediaPlayer?.release()
        mediaPlayer = null
        Log.d(TAG, "MediaPlayer stopped and released")
    }
}*/


package com.example.safestarr.dialogs

import android.annotation.SuppressLint
import android.app.Dialog
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.media.MediaPlayer
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.ImageView
import android.widget.TextView
import com.example.safestarr.R
import com.example.safestarr.dataModel.MyUnsafeLocation
import com.example.safestarr.utils.SharedPref
import java.text.DecimalFormat
import java.util.Locale

class NotificationAlert(
    context: Context,
    private val unsafeLocation: MyUnsafeLocation,
    private val distanceKm: Float,
    private val onConfirm: () -> Unit = {}
) : Dialog(context) {

    private lateinit var sharedPref: SharedPref
    private lateinit var sharedPreferences: SharedPreferences
    private var textToSpeech: TextToSpeech? = null
    private var alertDescription: String = ""
    private var isTtsInitialized: Boolean = false
    private var mediaPlayer: MediaPlayer? = null
    private val TAG = "NotificationAlert"

    companion object {
        const val PREFS_NAME = "SoundSettings"
        const val KEY_SOUND_MODE = "sound_mode"
        const val KEY_SELECTED_TONE = "selected_tone"
    }

    @SuppressLint("MissingInflatedId")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        setContentView(R.layout.notification_alert)
        setCancelable(true)

        window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        window?.setDimAmount(0f)
        window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

        sharedPref = SharedPref(context)
        sharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        // Initialize TextToSpeech with retry logic
        initializeTextToSpeech()

        val icViolent = findViewById<ImageView>(R.id.ic_voilent)
        val txtTitle = findViewById<TextView>(R.id.txtTitle)
        val txtDescription = findViewById<TextView>(R.id.txtDescription)
        val btnDone = findViewById<View>(R.id.btnDone)
        val icCross = findViewById<ImageView>(R.id.icCross)

        btnDone?.setOnClickListener {
            try {
                onConfirm()
                dismiss()
                Log.d(TAG, "Dialog dismissed via btnDone with onConfirm")
            } catch (e: IllegalStateException) {
                Log.e(TAG, "Dialog already dismissed: $e")
            }
        }

        icCross?.setOnClickListener {
            try {
                dismiss()
                Log.d(TAG, "Dialog dismissed via icCross")
            } catch (e: IllegalStateException) {
                Log.e(TAG, "Dialog already dismissed: $e")
            }
        }

        val decimalFormat = DecimalFormat("#.#")
        val distanceText = "${decimalFormat.format(distanceKm)} km"

        // Match categories with Firestore values from AddUnsafeLocationActivity
        when (unsafeLocation.category) {
            "Overspeeding" -> {
                icViolent.setImageResource(R.drawable.ic_notification)
                txtTitle.text = "Over Speeding Alert"
                alertDescription = "You are exceeding your speed limit. It's too risky."
                txtDescription.text = alertDescription
            }
            "Car Jacking" -> {
                icViolent.setImageResource(R.drawable.ic_car_jacking)
                txtTitle.text = "Car Jacking Alert"
                alertDescription = "You're nearing an area with a high risk of car jackings, about $distanceText ahead. Stay vigilant and keep your vehicle locked. Consider changing your route for safety."
                txtDescription.text = alertDescription
            }
            "High Car Theft Area" -> {
                icViolent.setImageResource(R.drawable.ic_car_theaft)
                txtTitle.text = "High Car Theft Area Alert"
                alertDescription = "You are approaching an area with a high risk of car theft, approximately $distanceText ahead. Please ensure your vehicle is secure and avoid leaving valuables visible inside. Consider altering your route if possible to minimize the risk of theft."
                txtDescription.text = alertDescription
            }
            "High Crime Areas" -> {
                icViolent.setImageResource(R.drawable.ic_crime_areas_alert)
                txtTitle.text = "High Crime Area Alert"
                alertDescription = "You are approaching an area with a high crime rate, approximately $distanceText ahead. Please be vigilant and be careful of your surroundings. Consider altering your route if possible to avoid potential risks."
                txtDescription.text = alertDescription
            }
            "High Violent Crime" -> {
                icViolent.setImageResource(R.drawable.ic_voilent_crime)
                txtTitle.text = "High Violent Crime Area Alert"
                alertDescription = "You are approaching an area with a high rate of violent crime, approximately $distanceText ahead. Please exercise extreme caution and remain vigilant. Avoid confrontation and stay in well-lit, populated areas. Consider altering your route if possible to ensure your safety."
                txtDescription.text = alertDescription
            }
            "Historical Sundown Towns" -> {
                icViolent.setImageResource(R.drawable.ic_historical_sundown)
                txtTitle.text = "Historical Sundown Town Alert"
                alertDescription = "You are approaching a historical sundown town, approximately $distanceText ahead. Please be aware of the area's historical significance and exercise caution, especially if you belong to marginalized communities. Consider adjusting your route if needed to ensure your safety."
                txtDescription.text = alertDescription
            }
            "Kidnappings" -> {
                icViolent.setImageResource(R.drawable.ic_alert_kidnapping)
                txtTitle.text = "Kidnapping Alert"
                alertDescription = "You are approaching an area with a recently reported kidnapping, approximately $distanceText ahead. Stay cautious and avoid isolated areas."
                txtDescription.text = alertDescription
            }
            "Racially Discriminatory Area" -> {
                icViolent.setImageResource(R.drawable.ic_raically)
                txtTitle.text = "Racially Discriminatory Area Alert"
                alertDescription = "You're nearing a known racially discriminatory area, about $distanceText ahead. Exercise vigilance, especially if you belong to marginalized groups. Consider altering your route for safety."
                txtDescription.text = alertDescription
            }
            "Registered Sex Offenders" -> {
                icViolent.setImageResource(R.drawable.ic_sexual)
                txtTitle.text = "Sexual Assault Risk Alert"
                alertDescription = "You are approaching an area with a high presence of registered sex offenders, approximately $distanceText ahead. Stay cautious and avoid traveling alone if possible."
                txtDescription.text = alertDescription
            }
            else -> {
                icViolent.setImageResource(R.drawable.ic_high_crime_area_marker)
                txtTitle.text = "Unknown Unsafe Area Alert"
                alertDescription = "You are approaching an unknown unsafe area, approximately $distanceText ahead. Please stay vigilant."
                txtDescription.text = alertDescription
                Log.w(TAG, "Unknown category: ${unsafeLocation.category}")
            }
        }

        // Trigger TTS and tone if applicable
        if (sharedPref.getBoolean("voice_alerts", true)) {
            speakAlert()
        }
        playAlertTone()
    }

    private fun initializeTextToSpeech() {
        textToSpeech = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val result = textToSpeech?.setLanguage(Locale.US)
                if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                    Log.e(TAG, "TTS language not supported: Locale.US")
                    textToSpeech?.language = Locale.getDefault()
                }
                isTtsInitialized = true
                Log.d(TAG, "TextToSpeech initialized successfully")
                if (sharedPref.getBoolean("voice_alerts", true)) {
                    speakAlert()
                }
            } else {
                Log.e(TAG, "TextToSpeech initialization failed: $status")
                isTtsInitialized = false
            }
        }
    }

    private fun speakAlert() {
        if (!isTtsInitialized) {
            Log.w(TAG, "TTS not initialized yet, skipping speak")
            return
        }
        if (alertDescription.isNotEmpty()) {
            textToSpeech?.speak(alertDescription, TextToSpeech.QUEUE_FLUSH, null, null)
            Log.d(TAG, "Speaking alert: $alertDescription")
        } else {
            Log.w(TAG, "No alert description to speak")
        }
    }

    private fun playAlertTone() {
        val soundMode = sharedPreferences.getString(KEY_SOUND_MODE, "sound_on")
        if (soundMode != "sound_on" && soundMode != "alert_only") {
            Log.d(TAG, "Sound mode is $soundMode, skipping tone playback")
            return
        }

        val fileName = sharedPreferences.getString(KEY_SELECTED_TONE, "voice1.mp3")
        try {
            mediaPlayer?.release()
            mediaPlayer = null

            val resId = when (fileName) {
                "voice1.mp3" -> R.raw.candy
                "voice2.mp3" -> R.raw.happ_unbeat
                "voice3.mp3" -> R.raw.fm_freemusic_happy
                else -> {
                    Log.w(TAG, "Unknown tone file: $fileName")
                    return
                }
            }

            mediaPlayer = MediaPlayer.create(context, resId)
            mediaPlayer?.start()
            Log.d(TAG, "Playing tone: $fileName for 2 seconds")

            // Stop after 2 seconds
            window?.decorView?.postDelayed({
                try {
                    mediaPlayer?.stop()
                    mediaPlayer?.release()
                    mediaPlayer = null
                    Log.d(TAG, "Tone playback stopped")
                } catch (e: Exception) {
                    Log.e(TAG, "Error stopping tone: $e")
                }
            }, 2000)
        } catch (e: Exception) {
            Log.e(TAG, "Error playing tone: $e")
        }
    }

    override fun onStop() {
        super.onStop()
        textToSpeech?.stop()
        textToSpeech?.shutdown()
        textToSpeech = null
        isTtsInitialized = false
        Log.d(TAG, "TextToSpeech stopped and shut down")

        mediaPlayer?.stop()
        mediaPlayer?.release()
        mediaPlayer = null
        Log.d(TAG, "MediaPlayer stopped and released")
    }
}