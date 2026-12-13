package com.primetrade.official;

import android.app.Application;

/**
 * Resets the per-process sign-in verification gate before WorkManager can
 * perform any background business sync after Android recreates the process.
 * The gate is opened only by the trusted sign-in / biometric location flow.
 */
public final class PrimeTradeApplication extends Application {
    @Override public void onCreate() {
        super.onCreate();
        getSharedPreferences("prime_trade_secure_settings", MODE_PRIVATE)
                .edit()
                .putBoolean("pt_location_verified_this_launch", false)
                .apply();
    }
}
