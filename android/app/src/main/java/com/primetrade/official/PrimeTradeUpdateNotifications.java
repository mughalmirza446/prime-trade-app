package com.primetrade.official;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

public final class PrimeTradeUpdateNotifications {
    private static final String CHANNEL_ID = "prime_trade_app_updates";
    private static final int NOTIFICATION_ID = 73122;
    private static final String PREFS = "pt_app_update_state";

    private PrimeTradeUpdateNotifications() { }

    public static void ensureChannel(Context context) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager manager =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID, "PRIME TRADE app updates", NotificationManager.IMPORTANCE_DEFAULT);
        channel.setDescription("Official signed PRIME TRADE Android version and security update notices.");
        channel.enableVibration(true);
        manager.createNotificationChannel(channel);
    }

    public static boolean show(Context context, AppUpdateManager.UpdateInfo info) {
        if (context == null || info == null || !info.available || info.versionCode <= 0L) return false;
        if (Build.VERSION.SDK_INT >= 33
                && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) return false;

        android.content.SharedPreferences prefs =
                context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        long lastNotified = prefs.getLong("last_notified_version_code", 0L);
        if (lastNotified >= info.versionCode) return false;

        ensureChannel(context);
        NotificationManager manager =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return false;

        Intent open = new Intent(context, MainActivity.class);
        open.setAction("com.primetrade.official.OPEN_REQUIRED_UPDATE");
        open.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        open.putExtra("pt_open_update", true);
        PendingIntent pending = PendingIntent.getActivity(
                context, 73122, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        String title = info.mandatory
                ? "PRIME TRADE update required"
                : "New PRIME TRADE update available";
        String message = info.mandatory
                ? "Version " + info.versionName + " is required before you can continue using PRIME TRADE."
                : "PRIME TRADE version " + info.versionName + " is ready. Open the app and update.";
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(context, CHANNEL_ID)
                : new Notification.Builder(context);
        Notification notification = builder
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(new Notification.BigTextStyle().bigText(message))
                .setContentIntent(pending)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_STATUS)
                .setPriority(Notification.PRIORITY_DEFAULT)
                .build();
        manager.notify(NOTIFICATION_ID, notification);
        prefs.edit().putLong("last_notified_version_code", info.versionCode).apply();
        return true;
    }
}
