package com.primetrade.official;

import android.app.Application;
import android.content.SharedPreferences;

/**
 * Preserves a minimal crash marker so the next verified business session can
 * report the runtime failure to Official. No stack, user data or tokens are saved.
 */
public final class PrimeTradeApplication extends Application {
    private static final String PREFS = "prime_trade_secure_settings";

    @Override public void onCreate() {
        super.onCreate();
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        prefs.edit()
                .putBoolean("pt_location_verified_this_launch", false)
                .apply();

        final Thread.UncaughtExceptionHandler previous =
                Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            String type = error == null ? "UnknownCrash" : error.getClass().getSimpleName();
            type = type.replaceAll("[^A-Za-z0-9_]", "");
            if (type.length() > 48) type = type.substring(0, 48);
            // commit() is intentional: the process is about to terminate.
            prefs.edit()
                    .putString("pt_pending_crash_type", type)
                    .putLong("pt_pending_crash_at", System.currentTimeMillis())
                    .commit();
            if (previous != null) {
                previous.uncaughtException(thread, error);
            } else {
                android.os.Process.killProcess(android.os.Process.myPid());
                System.exit(10);
            }
        });
    }
}
