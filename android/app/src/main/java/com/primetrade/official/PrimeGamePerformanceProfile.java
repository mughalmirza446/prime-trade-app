package com.primetrade.official;

import android.app.ActivityManager;
import android.content.Context;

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
        return tier(context) != LOW;
    }

    static long ambientFrameIntervalMs(Context context) {
        return tier(context) == HIGH ? 33L : 50L;
    }

    /** Limit redraw work on entry-level phones while preserving responsive piece motion. */
    static long animationFrameIntervalMs(Context context) {
        int profile = tier(context);
        if (profile == LOW) return 34L;       // about 29–30 redraws per second
        if (profile == BALANCED) return 25L;  // about 40 redraws per second
        return 16L;                           // near 60 redraws per second
    }

    static long moveAnimationDurationMs(Context context, long highQualityDurationMs) {
        int profile = tier(context);
        if (profile == LOW) return Math.max(200L, Math.min(240L, highQualityDurationMs));
        if (profile == BALANCED) return Math.max(260L, Math.min(310L, highQualityDurationMs));
        return highQualityDurationMs;
    }
}
