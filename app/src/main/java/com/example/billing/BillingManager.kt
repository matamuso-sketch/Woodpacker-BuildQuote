package com.example.billing

import android.app.Activity
import android.content.Context
import android.util.Log
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

private const val TAG = "BillingManager"
private const val PREFS_NAME = "wood_packer_billing_prefs"
private const val KEY_IS_PREMIUM = "is_premium_ads_removed"
private const val KEY_PREMIUM_UID = "premium_account_uid"

/**
 * Google Play Billing (one-time INAPP purchase ONLY — never a subscription).
 * Strictly Google Play Store payments only (no EcoCash, bank, or cash).
 * Saves verified premium entitlement locally so ads stay removed offline,
 * and re-verifies against Google Play whenever back online.
 */
class BillingManager(private val appContext: Context) : PurchasesUpdatedListener {

    companion object {
        const val PRODUCT_ID_REMOVE_ADS = "remove_ads_lifetime"
        const val DEFAULT_DISPLAY_PRICE = "$5.00"
    }

    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _isPremium = MutableStateFlow(prefs.getBoolean(KEY_IS_PREMIUM, false))
    val isPremium: StateFlow<Boolean> = _isPremium.asStateFlow()

    private val _formattedPrice = MutableStateFlow(DEFAULT_DISPLAY_PRICE)
    val formattedPrice: StateFlow<String> = _formattedPrice.asStateFlow()

    private val _isConnecting = MutableStateFlow(false)
    val isConnecting: StateFlow<Boolean> = _isConnecting.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 6)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private var productDetails: ProductDetails? = null
    private var currentAccountUid: String? = prefs.getString(KEY_PREMIUM_UID, null)

    private val billingClient: BillingClient = BillingClient.newBuilder(appContext)
        .setListener(this)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .build()
        )
        .build()

    fun setCurrentAccount(uid: String?) {
        currentAccountUid = uid
        // Entitlement is tied to the Google Play account on device; keep cached flag offline
        val cached = prefs.getBoolean(KEY_IS_PREMIUM, false)
        _isPremium.value = cached
    }

    fun startAndVerify(onReady: (() -> Unit)? = null) {
        if (billingClient.isReady) {
            queryProductDetails()
            queryExistingPurchases(silent = true)
            onReady?.invoke()
            return
        }
        if (_isConnecting.value) return
        _isConnecting.value = true
        try {
            billingClient.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    _isConnecting.value = false
                    if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                        queryProductDetails()
                        queryExistingPurchases(silent = true)
                        onReady?.invoke()
                    } else {
                        Log.w(TAG, "Billing setup returned ${result.responseCode}: ${result.debugMessage}")
                    }
                }

                override fun onBillingServiceDisconnected() {
                    _isConnecting.value = false
                    Log.w(TAG, "Billing service disconnected.")
                }
            })
        } catch (e: Exception) {
            _isConnecting.value = false
            Log.e(TAG, "Failed to start BillingClient", e)
        }
    }

    private fun queryProductDetails(onResult: ((ProductDetails?) -> Unit)? = null) {
        val productList = listOf(
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(PRODUCT_ID_REMOVE_ADS)
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
        )
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(productList)
            .build()

        billingClient.queryProductDetailsAsync(params) { result, list ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                val found = list.firstOrNull { it.productId == PRODUCT_ID_REMOVE_ADS }
                productDetails = found
                val price = found?.oneTimePurchaseOfferDetails?.formattedPrice
                if (!price.isNullOrBlank()) {
                    _formattedPrice.value = price
                }
                onResult?.invoke(found)
            } else {
                Log.w(TAG, "queryProductDetails failed: ${result.debugMessage}")
                onResult?.invoke(null)
            }
        }
    }

    fun launchRemoveAdsPurchase(activity: Activity?) {
        if (activity == null || activity.isFinishing || activity.isDestroyed) {
            _messages.tryEmit("Unable to open Google Play Billing right now.")
            return
        }
        if (_isPremium.value) {
            _messages.tryEmit("Premium is already active — ads removed for lifetime!")
            return
        }
        if (!billingClient.isReady) {
            startAndVerify {
                launchAfterReady(activity)
            }
            _messages.tryEmit("Connecting to Google Play Store…")
            return
        }
        launchAfterReady(activity)
    }

    private fun launchAfterReady(activity: Activity) {
        val existing = productDetails
        if (existing != null) {
            startBillingFlow(activity, existing)
        } else {
            queryProductDetails { fetched ->
                if (fetched != null) {
                    startBillingFlow(activity, fetched)
                } else {
                    _messages.tryEmit(
                        "Google Play test mode: product '$PRODUCT_ID_REMOVE_ADS' ($DEFAULT_DISPLAY_PRICE lifetime) is not yet published on this Play Store track."
                    )
                }
            }
        }
    }

    private fun startBillingFlow(activity: Activity, details: ProductDetails) {
        val productDetailsParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(details)
            .build()
        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productDetailsParams))
            .build()
        val result = billingClient.launchBillingFlow(activity, flowParams)
        if (result.responseCode != BillingClient.BillingResponseCode.OK) {
            _messages.tryEmit(result.debugMessage.ifBlank { "Google Play purchase could not start." })
        }
    }

    fun restorePurchases() {
        if (!billingClient.isReady) {
            startAndVerify {
                queryExistingPurchases(silent = false)
            }
            return
        }
        queryExistingPurchases(silent = false)
    }

    private fun queryExistingPurchases(silent: Boolean) {
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.INAPP)
            .build()

        billingClient.queryPurchasesAsync(params) { result, purchases ->
            if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                if (!silent) {
                    _messages.tryEmit("Could not verify purchases with Google Play right now.")
                }
                return@queryPurchasesAsync
            }

            val lifetimePurchase = purchases.firstOrNull { p ->
                p.products.contains(PRODUCT_ID_REMOVE_ADS) &&
                    p.purchaseState == Purchase.PurchaseState.PURCHASED
            }

            if (lifetimePurchase != null) {
                handleVerifiedPurchase(lifetimePurchase, showMessage = !silent)
            } else {
                // Only clear cached status if Play Store returned a valid OK response with no purchase
                // (do not clear when offline or unavailable)
                savePremiumLocally(false)
                if (!silent) {
                    _messages.tryEmit("No previous '$PRODUCT_ID_REMOVE_ADS' purchase found on this Google account.")
                }
            }
        }
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                purchases?.forEach { purchase ->
                    if (purchase.products.contains(PRODUCT_ID_REMOVE_ADS)) {
                        when (purchase.purchaseState) {
                            Purchase.PurchaseState.PURCHASED -> handleVerifiedPurchase(purchase, showMessage = true)
                            Purchase.PurchaseState.PENDING -> _messages.tryEmit("Payment pending confirmation in Google Play.")
                            else -> Unit
                        }
                    }
                }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                _messages.tryEmit("Purchase cancelled.")
            }
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
                queryExistingPurchases(silent = false)
            }
            else -> {
                _messages.tryEmit(result.debugMessage.ifBlank { "Purchase failed. Please try again." })
            }
        }
    }

    private fun handleVerifiedPurchase(purchase: Purchase, showMessage: Boolean) {
        if (!purchase.isAcknowledged) {
            val ackParams = AcknowledgePurchaseParams.newBuilder()
                .setPurchaseToken(purchase.purchaseToken)
                .build()
            billingClient.acknowledgePurchase(ackParams) { ackResult ->
                if (ackResult.responseCode == BillingClient.BillingResponseCode.OK) {
                    savePremiumLocally(true)
                    if (showMessage) _messages.tryEmit("Thank you! Premium - Ads Removed (Lifetime) activated.")
                } else {
                    Log.w(TAG, "Acknowledge failed: ${ackResult.debugMessage}")
                }
            }
        } else {
            savePremiumLocally(true)
            if (showMessage) _messages.tryEmit("Premium restored — Ads Removed (Lifetime)!")
        }
    }

    private fun savePremiumLocally(premium: Boolean) {
        prefs.edit()
            .putBoolean(KEY_IS_PREMIUM, premium)
            .apply {
                if (currentAccountUid != null) putString(KEY_PREMIUM_UID, currentAccountUid)
            }
            .apply()
        _isPremium.value = premium
    }
}
