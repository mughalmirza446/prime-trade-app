package com.primetrade.official;

import android.app.Activity;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.util.Log;

import androidx.annotation.NonNull;

import com.google.android.libraries.ads.mobile.sdk.MobileAds;
import com.google.android.libraries.ads.mobile.sdk.initialization.InitializationConfig;
import com.google.android.libraries.ads.mobile.sdk.common.AdRequest;
import com.google.android.libraries.ads.mobile.sdk.common.RequestConfiguration;
import com.google.android.libraries.ads.mobile.sdk.common.FullScreenContentError;
import com.google.android.libraries.ads.mobile.sdk.common.PreloadConfiguration;
import com.google.android.libraries.ads.mobile.sdk.interstitial.InterstitialAd;
import com.google.android.libraries.ads.mobile.sdk.interstitial.InterstitialAdEventCallback;
import com.google.android.libraries.ads.mobile.sdk.interstitial.InterstitialAdPreloader;
import com.google.android.libraries.ads.mobile.sdk.rewarded.RewardedAd;
import com.google.android.libraries.ads.mobile.sdk.rewarded.RewardedAdEventCallback;
import com.google.android.libraries.ads.mobile.sdk.rewarded.RewardedAdPreloader;
import com.google.android.ump.ConsentInformation;
import com.google.android.ump.ConsentRequestParameters;
import com.google.android.ump.UserMessagingPlatform;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Privacy-gated, network-aware, single-interstitial-per-run Snake ads.
 * Debug builds use Google's official test App ID and test inventory.
 * Release ads remain disabled until both real AdMob IDs are supplied as Gradle properties.
 */
public final class PrimeTradeAds {
    private static final String TAG = "PrimeTradeAds";
    private static final Object LOCK = new Object();
    private static volatile ConsentInformation consentInformation;
    private static volatile boolean consentRequestStarted;
    private static volatile boolean consentFormShowing;
    private static volatile boolean gameSectionActive;
    private static volatile boolean sdkInitialising;
    private static volatile boolean sdkReady;
    private static volatile boolean preloadStarted;
    private static volatile boolean fullScreenAdShowing;
    private static volatile boolean instrumentationAdsDisabled;

    private PrimeTradeAds() { }

    /** Test-only escape hatch. Release builds cannot activate this switch. */
    static void setInstrumentationAdsDisabled(Activity activity, boolean disabled) {
        instrumentationAdsDisabled = disabled && activity != null
                && (activity.getApplicationInfo().flags
                & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0;
    }

    /** Explicit UI gate: ads are permitted only while the Game Zone is the active screen. */
    static void setGameSectionActive(boolean active) {
        gameSectionActive = active;
    }

    static boolean isGameSectionActive() {
        return gameSectionActive;
    }

    /** UMP consent and SDK preparation start only after the user opens Game Zone. */
    public static void refreshConsentAndPrepare(Activity activity) {
        if (activity == null || activity.isFinishing() || instrumentationAdsDisabled
                || !isGameSectionActive() || !BuildConfig.PT_ADS_ENABLED || BuildConfig.PT_ADS_APP_ID.isEmpty() ||
                BuildConfig.PT_SNAKE_AD_UNIT_ID.isEmpty() || !hasValidatedInternet(activity)) {
            return;
        }

        final ConsentInformation info;
        synchronized (LOCK) {
            if (consentInformation == null) {
                consentInformation = UserMessagingPlatform.getConsentInformation(activity);
            }
            info = consentInformation;
            if (consentRequestStarted) {
                if (info.canRequestAds()) initialiseIfAllowed(activity, info);
                else showConsentFormIfRequired(activity, info);
                return;
            }
            consentRequestStarted = true;
        }

        ConsentRequestParameters params = new ConsentRequestParameters.Builder().build();
        info.requestConsentInfoUpdate(
                activity,
                params,
                () -> showConsentFormIfRequired(activity, info),
                requestError -> {
                    Log.w(TAG, "Consent information refresh failed: " + requestError.getMessage());
                    // UMP may still permit requests based on a previous valid consent decision.
                    if (isGameSectionActive()) initialiseIfAllowed(activity, info);
                });
    }

    private static void showConsentFormIfRequired(Activity activity, ConsentInformation info) {
        if (activity == null || activity.isFinishing() || !isGameSectionActive()) return;
        synchronized (LOCK) {
            if (consentFormShowing) return;
            consentFormShowing = true;
        }
        UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity, formError -> {
            synchronized (LOCK) { consentFormShowing = false; }
            if (formError != null) {
                Log.w(TAG, "Consent form was not completed: " + formError.getMessage());
            }
            initialiseIfAllowed(activity, info);
        });
    }

    private static void initialiseIfAllowed(Activity activity, ConsentInformation info) {
        if (instrumentationAdsDisabled || !isGameSectionActive() || !BuildConfig.PT_ADS_ENABLED || !info.canRequestAds() ||
                !hasValidatedInternet(activity)) return;
        synchronized (LOCK) {
            if (sdkReady || sdkInitialising) {
                startPreloadingIfReady();
                return;
            }
            sdkInitialising = true;
        }

        Context appContext = activity.getApplicationContext();
        new Thread(() -> {
            try {
                RequestConfiguration requestConfiguration = new RequestConfiguration.Builder()
                        .setMaxAdContentRating(RequestConfiguration.MaxAdContentRating.MAX_AD_CONTENT_RATING_G)
                        .setCoarseLocationCollectionEnabled(false)
                        .build();
                InitializationConfig initializationConfig = new InitializationConfig.Builder(BuildConfig.PT_ADS_APP_ID)
                        .setRequestConfiguration(requestConfiguration)
                        .build();
                MobileAds.initialize(
                        appContext,
                        initializationConfig,
                        status -> {
                            synchronized (LOCK) {
                                sdkInitialising = false;
                                sdkReady = true;
                            }
                            startPreloadingIfReady();
                        });
            } catch (Throwable error) {
                synchronized (LOCK) { sdkInitialising = false; }
                Log.w(TAG, "Ads SDK initialisation failed; game continues without ads.", error);
            }
        }, "PrimeTrade-Ads-Init").start();
    }

    private static void startPreloadingIfReady() {
        if (instrumentationAdsDisabled || !isGameSectionActive() || !BuildConfig.PT_ADS_ENABLED || !sdkReady) return;
        ConsentInformation info = consentInformation;
        if (info == null || !info.canRequestAds()) return;
        synchronized (LOCK) {
            if (preloadStarted) return;
            preloadStarted = true;
        }
        try {
            AdRequest request = new AdRequest.Builder(BuildConfig.PT_SNAKE_AD_UNIT_ID).build();
            InterstitialAdPreloader.start(
                    BuildConfig.PT_SNAKE_AD_UNIT_ID,
                    new PreloadConfiguration(request));
            if (!BuildConfig.PT_REWARDED_AD_UNIT_ID.isEmpty()) {
                AdRequest rewardedRequest = new AdRequest.Builder(BuildConfig.PT_REWARDED_AD_UNIT_ID).build();
                RewardedAdPreloader.start(
                        BuildConfig.PT_REWARDED_AD_UNIT_ID,
                        new PreloadConfiguration(rewardedRequest));
            }
        } catch (Throwable error) {
            Log.w(TAG, "Interstitial preloading is unavailable; game continues normally.", error);
        }
    }

    /**
     * Show only when a consented, validated internet connection and a preloaded ad are available.
     * Returns true only when the SDK accepted the ad display call; otherwise returns false and
     * the caller should continue the game immediately.
     */
    /** Shared game-only interstitial placement with a five-minute cooldown.
     * Ads are offered at natural level/match transitions; unavailable inventory never blocks play.
     */
    public static boolean showGameInterstitial(Activity activity, Runnable onClosed) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()
                || instrumentationAdsDisabled || !isGameSectionActive()) return false;
        android.content.SharedPreferences pacing = activity.getSharedPreferences(
                "prime_game_ad_pacing", Context.MODE_PRIVATE);
        long now = System.currentTimeMillis();
        long last = pacing.getLong("last_game_interstitial", 0L);
        if (last > 0L && now - last < 5L * 60L * 1000L) return false;
        boolean accepted = showSnakeInterstitial(activity, onClosed);
        if (accepted) pacing.edit().putLong("last_game_interstitial", now).apply();
        return accepted;
    }

    public static boolean showSnakeInterstitial(Activity activity, Runnable onClosed) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed() ||
                instrumentationAdsDisabled || !isGameSectionActive() || !BuildConfig.PT_ADS_ENABLED || !sdkReady ||
                !hasValidatedInternet(activity)) return false;

        ConsentInformation info = consentInformation;
        if (info == null || !info.canRequestAds()) return false;

        final InterstitialAd ad;
        try {
            ad = InterstitialAdPreloader.pollAd(BuildConfig.PT_SNAKE_AD_UNIT_ID);
        } catch (Throwable error) {
            Log.w(TAG, "No playable interstitial is available.", error);
            return false;
        }
        if (ad == null) return false;

        AtomicBoolean completed = new AtomicBoolean(false);
        Runnable finish = () -> {
            if (completed.compareAndSet(false, true)) {
                fullScreenAdShowing = false;
                if (onClosed != null) activity.runOnUiThread(onClosed);
            }
        };
        ad.setAdEventCallback(new InterstitialAdEventCallback() {
            @Override public void onAdDismissedFullScreenContent() {
                finish.run();
            }

            @Override public void onAdFailedToShowFullScreenContent(
                    @NonNull FullScreenContentError error) {
                Log.w(TAG, "Interstitial failed to show: " + error.getMessage());
                finish.run();
            }
        });

        try {
            fullScreenAdShowing = true;
            ad.show(activity);
            return true;
        } catch (Throwable error) {
            fullScreenAdShowing = false;
            Log.w(TAG, "Interstitial could not be displayed; resuming the game.", error);
            finish.run();
            return true;
        }
    }


    /** Shows an optional rewarded video only inside Game Zone. The reward is granted only
     * from Google's earned-reward callback; closing/skipping the video gives nothing. */
    public static boolean showRewardedGameAd(Activity activity, Runnable onRewardEarned) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()
                || instrumentationAdsDisabled || !isGameSectionActive() || !BuildConfig.PT_ADS_ENABLED
                || BuildConfig.PT_REWARDED_AD_UNIT_ID.isEmpty() || !sdkReady
                || fullScreenAdShowing || !hasValidatedInternet(activity)) return false;
        ConsentInformation info = consentInformation;
        if (info == null || !info.canRequestAds()) return false;
        final RewardedAd ad;
        try {
            ad = RewardedAdPreloader.pollAd(BuildConfig.PT_REWARDED_AD_UNIT_ID);
        } catch (Throwable error) {
            Log.w(TAG, "No rewarded video is ready.", error);
            return false;
        }
        if (ad == null) return false;
        AtomicBoolean rewardDelivered = new AtomicBoolean(false);
        ad.setAdEventCallback(new RewardedAdEventCallback() {
            @Override public void onAdShowedFullScreenContent() {
                fullScreenAdShowing = true;
            }
            @Override public void onAdDismissedFullScreenContent() {
                fullScreenAdShowing = false;
            }
            @Override public void onAdFailedToShowFullScreenContent(
                    @NonNull FullScreenContentError error) {
                fullScreenAdShowing = false;
                Log.w(TAG, "Rewarded video failed to show: " + error.getMessage());
            }
        });
        try {
            fullScreenAdShowing = true;
            ad.show(activity, rewardItem -> {
                if (rewardDelivered.compareAndSet(false, true) && onRewardEarned != null) {
                    activity.runOnUiThread(onRewardEarned);
                }
            });
            return true;
        } catch (Throwable error) {
            fullScreenAdShowing = false;
            Log.w(TAG, "Rewarded video could not be displayed.", error);
            return false;
        }
    }

    /** True only while a game interstitial or rewarded video is visibly covering the host activity. */
    static boolean isFullScreenAdShowing() {
        return fullScreenAdShowing;
    }

    /** True when UMP says the user must have a persistent privacy-options entry point. */
    public static boolean isPrivacyOptionsRequired() {
        if (!isGameSectionActive()) return false;
        ConsentInformation info = consentInformation;
        return info != null &&
                info.getPrivacyOptionsRequirementStatus() ==
                        ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED;
    }

    /** Shows Google's privacy options form when UMP requires/allows it. */
    public static void showPrivacyOptions(Activity activity) {
        if (!isGameSectionActive()) return;
        ConsentInformation info = consentInformation;
        if (activity == null || info == null || !isPrivacyOptionsRequired()) {
            if (activity != null) {
                android.widget.Toast.makeText(activity,
                        "No additional ad privacy choices are required for this account/region right now.",
                        android.widget.Toast.LENGTH_LONG).show();
            }
            return;
        }
        UserMessagingPlatform.showPrivacyOptionsForm(activity, formError -> {
            if (formError != null) {
                Log.w(TAG, "Privacy options form returned an error: " + formError.getMessage());
            } else {
                initialiseIfAllowed(activity, info);
            }
        });
    }

    private static boolean hasValidatedInternet(Context context) {
        try {
            ConnectivityManager manager =
                    (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (manager == null) return false;
            Network network = manager.getActiveNetwork();
            if (network == null) return false;
            NetworkCapabilities capabilities = manager.getNetworkCapabilities(network);
            return capabilities != null &&
                    capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        } catch (SecurityException error) {
            return false;
        }
    }
}
