package com.example.safestarr.dialogs


import android.R
import android.app.Dialog
import android.content.Context
import android.os.Bundle
import android.view.WindowManager
import com.example.safestarr.databinding.AiDangerzoneAlertBinding
import com.mapbox.geojson.Point
import kotlin.math.abs
import kotlin.math.min

class AIDangerZoneAlert(
    context: Context,
    private val riskLevel: Int,
    private val areaName: String,
    private val onSafeRouteClick: () -> Unit,
    private val onContinueClick: () -> Unit
) : Dialog(context) {

    private lateinit var binding: AiDangerzoneAlertBinding

    init {
        setCancelable(false)
        setCanceledOnTouchOutside(false)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = AiDangerzoneAlertBinding.inflate(layoutInflater)
        setContentView(binding.root)


        window?.setBackgroundDrawableResource(R.color.transparent)
        window?.setLayout(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT
        )

        binding.riskLevel.text = "High ($riskLevel%)"
        binding.AreaName.text = areaName


        binding.btnSafeRoute.setOnClickListener {
            onSafeRouteClick()
            dismiss()
        }

        binding.btnContinue.setOnClickListener {
            onContinueClick()
            dismiss()
        }

        binding.btnDismiss.setOnClickListener {
            dismiss()
        }
    }

    companion object {
        fun calculateAIRiskScore(point: Point): Int {
            val latFactor = abs(point.latitude() % 10) * 10
            val lngFactor = abs(point.longitude() % 10) * 10
            return min(100, ((latFactor + lngFactor) / 2).toInt())
        }
    }
}