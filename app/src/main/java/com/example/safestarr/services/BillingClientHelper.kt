/*
package com.example.safestarr.services

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.Toast
import androidx.core.net.toUri
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams

class BillingClientHelper(
    private val context: Context,
    private val activity: Activity,
    private val onSubscriptionCheck: (Boolean) -> Unit,
    private val onPurchaseCompleted: (String) -> Unit
) {
    internal lateinit var billingClient: BillingClient
    internal val productIds = listOf("basic_monthly", "pro_monthly")
    private val TAG = "BillingClientHelper"

    init {
        Log.d(TAG, "Initializing BillingClientHelper")
        setupBillingClient()
    }

    private fun setupBillingClient() {
        Log.d(TAG, "Setting up BillingClient...")
        billingClient = BillingClient.newBuilder(context)
            .enablePendingPurchases()
            .setListener { billingResult, purchases ->
                Log.d(TAG, "Purchase listener triggered: $billingResult")
                if (billingResult.responseCode == BillingClient.BillingResponseCode.OK && purchases != null) {
                    for (purchase in purchases) {
                        Log.d(TAG, "Processing purchase: ${purchase.products}")
                        if (purchase.products.any { it in productIds }) {
                            handlePurchase(purchase)
                        }
                    }
                } else if (billingResult.responseCode == BillingClient.BillingResponseCode.USER_CANCELED) {
                    Log.d(TAG, "User canceled the purchase")
                    Toast.makeText(context, "Purchase canceled", Toast.LENGTH_SHORT).show()
                }
            }
            .build()

        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                Log.d(TAG, "Billing setup finished with result: $result")
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    checkSubscriptionStatus()
                } else {
                    Log.e(TAG, "Failed to connect to billing: ${result.debugMessage}")
                    onSubscriptionCheck(false)
                }
            }

            override fun onBillingServiceDisconnected() {
                Log.w(TAG, "Billing service disconnected, retrying...")
                setupBillingClient()
            }
        })
    }

    fun checkSubscriptionStatus() {
        Log.d(TAG, "Checking subscription status...")
        if (!billingClient.isReady) {
            Log.w(TAG, "BillingClient not ready, reconnecting...")
            setupBillingClient()
            return
        }

        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()

        billingClient.queryPurchasesAsync(params) { billingResult, purchases ->
            Log.d(TAG, "Query purchases response: $billingResult")
            val isSubscribed = purchases.any {
                it.products.any { productId -> productId in productIds } && (it.isAutoRenewing || !it.isAcknowledged)
            }
            Log.d(TAG, "Is user subscribed? $isSubscribed")
            onSubscriptionCheck(isSubscribed)
        }
    }

    fun launchSubscription(subscriptionType: String = "basic") {
        Log.d(TAG, "Launching subscription flow for: $subscriptionType...")
        val productId = if (subscriptionType == "pro") "pro_monthly" else "basic_monthly"
        val productList = listOf(
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(productId)
                .setProductType(BillingClient.ProductType.SUBS)
                .build()
        )

        val queryProductDetailsParams = QueryProductDetailsParams.newBuilder()
            .setProductList(productList)
            .build()

        billingClient.queryProductDetailsAsync(queryProductDetailsParams) { billingResult, productDetailsList ->
            Log.d(TAG, "Product details response: $billingResult")
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK && productDetailsList.isNotEmpty()) {
                val productDetails = productDetailsList[0]
                // Prioritize offer with free trial if available
                val offerToken = productDetails.subscriptionOfferDetails?.firstOrNull { it.pricingPhases.pricingPhaseList.any { phase -> phase.priceAmountMicros == 0L } }?.offerToken
                    ?: productDetails.subscriptionOfferDetails?.firstOrNull()?.offerToken

                if (offerToken != null) {
                    Log.d(TAG, "Launching billing flow with offer token: $offerToken")
                    val billingFlowParams = BillingFlowParams.newBuilder()
                        .setProductDetailsParamsList(
                            listOf(
                                BillingFlowParams.ProductDetailsParams.newBuilder()
                                    .setProductDetails(productDetails)
                                    .setOfferToken(offerToken)
                                    .build()
                            )
                        )
                        .build()

                    val response = billingClient.launchBillingFlow(activity, billingFlowParams)
                    Log.d(TAG, "Billing flow launched, response code: ${response.responseCode}")
                } else {
                    Log.e(TAG, "No valid offer token found for $productId!")
                    Toast.makeText(context, "No valid offer available", Toast.LENGTH_SHORT).show()
                }
            } else {
                Log.e(TAG, "Subscription not available or error: ${billingResult.debugMessage}")
                Toast.makeText(context, "Subscription not available", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun redirectToSubscriptionManagement(context: Context) {
        Log.d(TAG, "Redirecting to subscription management")
        try {
            val packageName = context.packageName
            val subscriptionUrl = "https://play.google.com/store/account/subscriptions?package=$packageName"

            val intent = Intent(Intent.ACTION_VIEW, subscriptionUrl.toUri())
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
            } else {
                Toast.makeText(context, "No application can handle this request.", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to open subscription management", e)
            Toast.makeText(context, "Failed to open subscription management", Toast.LENGTH_SHORT).show()
        }
    }

    private fun handlePurchase(purchase: Purchase) {
        Log.d(TAG, "Handling purchase: $purchase")
        if (purchase.purchaseState == Purchase.PurchaseState.PURCHASED && !purchase.isAcknowledged) {
            val acknowledgePurchaseParams = AcknowledgePurchaseParams.newBuilder()
                .setPurchaseToken(purchase.purchaseToken)
                .build()

            billingClient.acknowledgePurchase(acknowledgePurchaseParams) { result ->
                Log.d(TAG, "Purchase acknowledgment result: $result")
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    val productId = purchase.products.firstOrNull() ?: "unknown"
                    onPurchaseCompleted(productId)
                }
            }
        } else if (purchase.purchaseState == Purchase.PurchaseState.PURCHASED) {
            Log.d(TAG, "Purchase already acknowledged")
            val productId = purchase.products.firstOrNull() ?: "unknown"
            onPurchaseCompleted(productId)
        }
    }

    fun getTrialPeriod(productId: String, callback: (String) -> Unit) {
        val productList = listOf(
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(productId)
                .setProductType(BillingClient.ProductType.SUBS)
                .build()
        )

        val queryProductDetailsParams = QueryProductDetailsParams.newBuilder()
            .setProductList(productList)
            .build()

        billingClient.queryProductDetailsAsync(queryProductDetailsParams) { _, result ->
            val trialPeriod = result.firstOrNull()
                ?.subscriptionOfferDetails
                ?.firstOrNull { it.pricingPhases.pricingPhaseList.any { phase -> phase.priceAmountMicros == 0L } }
                ?.pricingPhases?.pricingPhaseList?.firstOrNull { it.priceAmountMicros == 0L }
                ?.billingPeriod
                ?: "None"
            callback(trialPeriod)
        }
    }
}*/
