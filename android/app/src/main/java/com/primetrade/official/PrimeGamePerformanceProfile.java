package com.primetrade.official;

import android.app.ActivityManager;
import android.content.Context;
import android.hardware.display.DisplayManager;
import android.view.Display;

/** Device-aware rendering budget for PRIME TRADE Game Zone. */
final class PrimeGamePerformanceProfile {
    static final int LOW = 0;
    static final int BALANCED = 1;
    static final int HIGH = 2;

    private static final long MIB = 1024L * 1024L;
    private static final long GIB = 1024L * MIB;
    private static volatile int cachedTier = -1;

    private PrimeGamePerformanceProfile() { }

    static int tier(Context context) {
        int current = cachedTier;
        if (current >= LOW) return current;
        synchronized (PrimeGamePerformanceProfile.class) {
            if (cachedTier >= LOW) return cachedTier;
            long totalRam = 0L;
            long maxHeap = Runtime.getRuntime().maxMemory();
            boolean lowRamDevice = false;
            try {
                ActivityManager manager = (ActivityManager)
                        context.getApplicationContext().getSystemService(Context.ACTIVITY_SERVICE);
                if (manager != null) {
                    lowRamDevice = manager.isLowRamDevice();
                    ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
                    manager.getMemoryInfo(info);
                    totalRam = info.totalMem;
                }
            } catch (RuntimeException ignored) {
                // Fall back to the app heap size when device information is unavailable.
            }
            cachedTier = tierFor(totalRam, lowRamDevice, maxHeap);
            return cachedTier;
        }
    }

    /** Pure classifier so RAM thresholds can be unit-tested without a physical device. */
    static int tierFor(long totalRamBytes, boolean lowRamDevice, long maxHeapBytes) {
        if (lowRamDevice || (totalRamBytes > 0L && totalRamBytes <= 2L * GIB)
                || maxHeapBytes <= 128L * MIB) {
            return LOW;
        }
        if ((totalRamBytes > 0L && totalRamBytes <= 4L * GIB)
                || maxHeapBytes <= 256L * MIB) {
            return BALANCED;
        }
        return HIGH;
    }

    static boolean isLowRam(Context context) {
        return tier(context) == LOW;
    }

    static boolean allowsAmbient(Context context) {
        // Same visible ambient treatment on every device; optimize the renderer, not the artwork.
        return true;
    }

    static long ambientFrameIntervalMs(Context context) {
        return ambientFrameIntervalMsForTier(tier(context));
    }

    static long ambientFrameIntervalMsForTier(int deviceTier) {
        // Premium ambience runs at 60 fps; balanced and entry devices use lighter budgets.
        return deviceTier == LOW ? 66L : deviceTier == BALANCED ? 33L : 16L;
    }

    /** Uses the real panel refresh rate without forcing a higher refresh mode or draining battery. */
    static long animationFrameIntervalMs(Context context) {
        if (context == null) return 16L;
        return animationFrameIntervalMsForTier(tier(context), displayRefreshRateHz(context));
    }

    /** Pure frame-budget selector for deterministic tests. */
    static long animationFrameIntervalMsForTier(int deviceTier, float refreshRateHz) {
        if (deviceTier == LOW) return 33L;
        if (deviceTier == BALANCED || deviceTier != HIGH) return 16L;
        float safeRefreshRate = Float.isFinite(refreshRateHz) && refreshRateHz >= 30f
                ? Math.min(120f, refreshRateHz) : 60f;
        if (safeRefreshRate >= 110f) return 8L;
        if (safeRefreshRate >= 75f) return 11L;
        return 16L;
    }

    private static float displayRefreshRateHz(Context context) {
        if (context == null) return 60f;
        try {
            Context appContext = context.getApplicationContext();
            Context lookupContext = appContext != null ? appContext : context;
            DisplayManager manager = (DisplayManager)
                    lookupContext.getSystemService(Context.DISPLAY_SERVICE);
            Display display = manager == null ? null : manager.getDisplay(Display.DEFAULT_DISPLAY);
            if (display == null) return 60f;
            float rate = display.getRefreshRate();
            if (!Float.isFinite(rate) || rate < 30f) return 60f;
            return Math.min(120f, rate);
        } catch (RuntimeException ignored) {
            return 60f;
        }
    }

    static long moveAnimationDurationMs(Context context, long highQualityDurationMs) {
        return highQualityDurationMs;
    }
}
