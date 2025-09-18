/*
package com.example.safestarr.ui

import android.os.Build
import android.os.Bundle
import android.text.Spannable
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.QueryPurchasesParams
import com.example.safestarr.R
import com.example.safestarr.databinding.ActivityManageSubscriptionBinding
import com.example.safestarr.services.BillingClientHelper
import java.text.SimpleDateFormat
import java.util.*

@RequiresApi(Build.VERSION_CODES.O)
class ManageSubscriptionActivity : AppCompatActivity() {

    private lateinit var binding: ActivityManageSubscriptionBinding
    private lateinit var billingClientHelper: BillingClientHelper
    private var isPremiumUser: Boolean = false
    private var subscriptionType: String = "N/A"
    private var subscriptionStartDate: String = "N/A"
    private var nextBillingDate: String = "N/A"
    private var trialPeriod: String = "N/A"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityManageSubscriptionBinding.inflate(layoutInflater)
        setContentView(binding.root)

        billingClientHelper = BillingClientHelper(
            context = this,
            activity = this,
            onSubscriptionCheck = { isSubscribed ->
                isPremiumUser = isSubscribed
                if (!isSubscribed) {
                    Toast.makeText(this, "No active subscription found", Toast.LENGTH_SHORT).show()
                    finish()
                } else {
                    updateSubscriptionDetails()
                }
                updateSubscriptionUI()
            },
            onPurchaseCompleted = { productId ->
                subscriptionType = when (productId) {
                    "basic_monthly" -> "Basic"
                    "pro_monthly" -> "Pro"
                    else -> "Unknown"
                }
                updateSubscriptionDetails()
                updateSubscriptionUI()
                Toast.makeText(this, "Subscription activated: $subscriptionType", Toast.LENGTH_SHORT).show()
            }
        )

        binding.cancelSubscription.setOnClickListener {
            billingClientHelper.redirectToSubscriptionManagement(this)
        }

        binding.ivBack.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        setupSubscriptionDetails()
    }

    private fun setupSubscriptionDetails() {
        updateSubscriptionUI()
        billingClientHelper.checkSubscriptionStatus()
    }

    private fun updateSubscriptionDetails() {
        if (!isPremiumUser) {
            subscriptionType = "N/A"
            subscriptionStartDate = "N/A"
            nextBillingDate = "N/A"
            trialPeriod = "N/A"
            return
        }

        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()

        billingClientHelper.billingClient.queryPurchasesAsync(params) { _, purchases ->
            val subscriptionPurchase = purchases.firstOrNull {
                it.products.any { productId -> productId in billingClientHelper.productIds }
            }

            subscriptionPurchase?.let { purchase ->
                val productId = purchase.products.firstOrNull() ?: "basic_monthly"
                subscriptionType = when (productId) {
                    "basic_monthly" -> "Basic"
                    "pro_monthly" -> "Pro"
                    else -> "Unknown"
                }

                subscriptionStartDate = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
                    .format(Date(purchase.purchaseTime))

                val calendar = Calendar.getInstance()
                calendar.timeInMillis = purchase.purchaseTime
                calendar.add(Calendar.MONTH, 1)
                nextBillingDate = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
                    .format(calendar.time)

                billingClientHelper.getTrialPeriod(productId) { trial ->
                    trialPeriod = if (trial != "None") "7-day free trial" else "None"
                    runOnUiThread {
                        updateSubscriptionUI()
                    }
                }
            }
        }
    }

    private fun updateSubscriptionUI() {
        setColoredSubscriptionText(
            textView = binding.status,
            label = "Status:",
            value = if (isPremiumUser) "Active" else "Inactive"
        )

        setColoredSubscriptionText(
            textView = binding.startDate,
            label = "Subscription Start Date:",
            value = subscriptionStartDate
        )

        setColoredSubscriptionText(
            textView = binding.nextBillingDate,
            label = "Next Billing Date:",
            value = nextBillingDate
        )

        setColoredSubscriptionText(
            textView = binding.subscriptionType,
            label = "Subscription Type:",
            value = subscriptionType
        )

        setColoredSubscriptionText(
            textView = binding.trialPeriod,
            label = "Trial Period:",
            value = trialPeriod
        )
    }

    private fun setColoredSubscriptionText(textView: TextView, label: String, value: String) {
        val fullText = "$label $value"
        val spannableString = SpannableString(fullText)

        spannableString.setSpan(
            ForegroundColorSpan(ContextCompat.getColor(this, R.color.label_color)),
            0,
            label.length,
            Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
        )

        spannableString.setSpan(
            ForegroundColorSpan(ContextCompat.getColor(this, R.color.primaryColor)),
            label.length + 1,
            fullText.length,
            Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
        )

        textView.text = spannableString
    }
}*/

