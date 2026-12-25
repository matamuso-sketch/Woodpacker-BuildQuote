package com.example.util

import android.app.Activity
import android.content.Context
import android.util.Log
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback

/**
 * Official Google AdMob TEST ad unit IDs.
 * Replace these with your production AdMob IDs before releasing to Google Play.
 */
object AdConstants {
    const val BANNER_AD_UNIT_ID = "ca-app-pub-3940256099942544/6300978111"
    const val INTERSTITIAL_AD_UNIT_ID = "ca-app-pub-3940256099942544/1033173712"
    const val INTERSTITIAL_COOLDOWN_MS = 5 * 60 * 1000L // 5 minutes max frequency
}

class AdManager(private val appContext: Context) {
    private var interstitialAd: InterstitialAd? = null
    private var isLoading = false
    private var lastShownAtMs: Long = 0L

    fun initialize() {
        try {
            MobileAds.initialize(appContext) {
                preloadInterstitial()
            }
        } catch (e: Exception) {
            Log.w("AdManager", "MobileAds init skipped: ${e.message}")
        }
    }

    fun preloadInterstitial() {
        if (interstitialAd != null || isLoading) return
        isLoading = true
        try {
            val request = AdRequest.Builder().build()
            InterstitialAd.load(
                appContext,
                AdConstants.INTERSTITIAL_AD_UNIT_ID,
                request,
                object : InterstitialAdLoadCallback() {
                    override fun onAdLoaded(ad: InterstitialAd) {
                        interstitialAd = ad
                        isLoading = false
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        interstitialAd = null
                        isLoading = false
                        Log.w("AdManager", "Interstitial load failed: ${error.message}")
                    }
                }
            )
        } catch (_: Exception) {
            isLoading = false
        }
    }

    /**
     * Shows interstitial only for free users, only when online, max once per 5 minutes.
     * Calls onDismissed right after the popup closes so we can offer "Remove Ads - $5 Lifetime".
     */
    fun maybeShowInterstitial(
        activity: Activity?,
        isOnline: Boolean,
        isPremium: Boolean,
        onDismissed: (() -> Unit)? = null
    ) {
        if (isPremium || !isOnline || activity == null || activity.isFinishing || activity.isDestroyed) return
        val now = System.currentTimeMillis()
        if (now - lastShownAtMs < AdConstants.INTERSTITIAL_COOLDOWN_MS) return
        val ad = interstitialAd ?: run {
            preloadInterstitial()
            return
        }
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                interstitialAd = null
                preloadInterstitial()
                onDismissed?.invoke()
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                interstitialAd = null
                preloadInterstitial()
            }

            override fun onAdShowedFullScreenContent() {
                lastShownAtMs = System.currentTimeMillis()
                interstitialAd = null
            }
        }
        try {
            ad.show(activity)
        } catch (_: Exception) {
            interstitialAd = null
        }
    }
}
