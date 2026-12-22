package com.primetrade.official;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Periodic background check shared by business and Game Zone-only Android profiles. */
public final class AppUpdateCheckWorker extends Worker {
    public AppUpdateCheckWorker(@NonNull Context context, @NonNull WorkerParameters parameters) {
        super(context, parameters);
    }

    @NonNull @Override public Result doWork() {
        CountDownLatch complete = new CountDownLatch(1);
        AtomicReference<AppUpdateManager.UpdateInfo> info = new AtomicReference<>();
        AtomicReference<String> error = new AtomicReference<>();
        AppUpdateManager.check(getApplicationContext(), true, (result, failure) -> {
            info.set(result);
            error.set(failure);
            complete.countDown();
        });
        try {
            if (!complete.await(28, TimeUnit.SECONDS)) return Result.retry();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return Result.retry();
        }
        AppUpdateManager.UpdateInfo update = info.get();
        if (error.get() != null || update == null) {
            // Ask WorkManager to retry transient GitHub/network failures instead of
            // silently waiting for the next periodic window.
            return Result.retry();
        }
        if (update.available) {
            // A denied notification permission is not a network failure. Keep the
            // periodic check alive so the next run can notify after permission is enabled.
            PrimeTradeUpdateNotifications.show(getApplicationContext(), update);
        }
        return Result.success();
    }
}
