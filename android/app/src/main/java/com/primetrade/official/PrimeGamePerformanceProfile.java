package com.primetrade.official;

import android.app.ActivityManager;
import android.content.Context;

/** Device-aware rendering budget for PRIME TRADE Game Zone. */
final class PrimeGamePerformanceProfile {
    static final int LOW = 0;
    static final int BALANCED = 1;
    static final int HIGH = 2;
    static final int ULTRA = 3;
    static final int MAX = 4;

    private static final long MIB = 1024L * 1024L;
    private static final long GIB = 1024L * MIB;
    private static volatile int cachedTier = -1;
    private static volatile int adaptiveCap = -1;
    private static long frameWindowStartMs;
    private static int frameWindowCount;
    private static int consecutiveSlowWindows;
    private static int consecutiveHealthyWindows;

    private PrimeGamePerformanceProfile() { }

    static int tier(Context context) {
        int manual = selectedTier(context);
        if (manual >= LOW && manual <= MAX) return manual;
        int base = deviceTier(context);
        int cap = adaptiveCap;
        return cap >= LOW ? Math.min(base, cap) : base;
    }

    private static int deviceTier(Context context) {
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
                // Fall back to a conservative high profile when device memory cannot be read.
            }
            cachedTier = tierFor(totalRam, lowRamDevice, maxHeap);
            return cachedTier;
        }
    }

    /**
     * Feed display-frame callbacks only while Auto is selected. A two-and-a-half
     * second rolling window with hysteresis prevents a single dropped frame from
     * changing the graphics preset. This is a UI frame-pacing estimate, not a GPU
     * benchmark; it never changes game rules, physics or touch-input scheduling.
     */
    static boolean observeAnimationFrame(Context context, long frameTimeMs) {
        if (context == null || selectedTier(context) != AUTO) {
            synchronized (PrimeGamePerformanceProfile.class) {
                resetAdaptiveState();
            }
            return false;
        }
        int base = deviceTier(context);
        synchronized (PrimeGamePerformanceProfile.class) {
            if (frameWindowStartMs <= 0L) {
                frameWindowStartMs = frameTimeMs;
                frameWindowCount = 1;
                return false;
            }
            frameWindowCount++;
            long elapsed = frameTimeMs - frameWindowStartMs;
            if (elapsed < 2500L) return false;
            int fps = elapsed <= 0L ? 0
                    : Math.max(1, Math.min(240, Math.round(frameWindowCount * 1000f / elapsed)));
            if (fps < 34) {
                consecutiveSlowWindows++;
                consecutiveHealthyWindows = 0;
            } else if (fps >= 45) {
                consecutiveHealthyWindows++;
                consecutiveSlowWindows = 0;
            } else {
                consecutiveSlowWindows = 0;
                consecutiveHealthyWindows = 0;
            }
            int current = adaptiveCap >= LOW ? Math.min(base, adaptiveCap) : base;
            int next = adaptiveCapFor(base, current, fps,
                    consecutiveSlowWindows, consecutiveHealthyWindows);
            frameWindowStartMs = frameTimeMs;
            frameWindowCount = 0;
            if (next == current) return false;
            adaptiveCap = next;
            consecutiveSlowWindows = 0;
            consecutiveHealthyWindows = 0;
            return true;
        }
    }

    /** Pure, hysteresis-based Auto tier adjustment for deterministic unit tests. */
    static int adaptiveCapFor(int deviceTier, int currentCap, int measuredFps,
            int slowWindows, int healthyWindows) {
        int base = Math.max(LOW, Math.min(MAX, deviceTier));
        int cap = currentCap < LOW ? base : Math.min(base, Math.max(LOW, currentCap));
        if ((measuredFps < 22 && slowWindows >= 2)
                || (measuredFps < 34 && slowWindows >= 3)) {
            return Math.max(LOW, cap - 1);
        }
        if (measuredFps >= 45 && healthyWindows >= 4) {
            return Math.min(base, cap + 1);
        }
        return cap;
    }

    private static void resetAdaptiveState() {
        adaptiveCap = -1;
        frameWindowStartMs = 0L;
        frameWindowCount = 0;
        consecutiveSlowWindows = 0;
        consecutiveHealthyWindows = 0;
    }

    /** Pure classifier so thresholds can be unit-tested without a physical device. */
    static int tierFor(long totalRamBytes, boolean lowRamDevice, long maxHeapBytes) {
        if (lowRamDevice || (totalRamBytes > 0L && totalRamBytes <= 2L * GIB)
                || maxHeapBytes <= 128L * MIB) {
            return LOW;
        }
        if ((totalRamBytes > 0L && totalRamBytes <= 4L * GIB)
                || maxHeapBytes <= 256L * MIB) {
            return BALANCED;
        }
        // Only advertise Ultra / Max when BOTH physical RAM and the app heap can sustain it.
        if (totalRamBytes >= 12L * GIB && maxHeapBytes >= 768L * MIB) {
            return MAX;
        }
        if (totalRamBytes >= 8L * GIB && maxHeapBytes >= 512L * MIB) {
            return ULTRA;
        }
        if ((totalRamBytes >= 6L * GIB && maxHeapBytes >= 384L * MIB)
                || (totalRamBytes > 0L && totalRamBytes <= 6L * GIB)
                || maxHeapBytes <= 384L * MIB) {
            return HIGH;
        }
        // Unknown device memory never gets the maximum profile by assumption.
        return HIGH;
    }

    static String labelForTier(int deviceTier) {
        switch (deviceTier) {
            case LOW: return "LOW POWER";
            case BALANCED: return "BALANCED";
            case HIGH: return "HIGH";
            case ULTRA: return "ULTRA";
            case MAX: return "MAX";
            default: return "HIGH";
        }
    }

    private static final String PREFERENCES = "pt_workspace_settings";
    private static final String PROFILE_KEY = "game_graphics_profile";
    static final int AUTO = -1;

    static int selectedTier(Context context) {
        try {
            return context.getApplicationContext()
                    .getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
                    .getInt(PROFILE_KEY, AUTO);
        } catch (RuntimeException ignored) {
            return AUTO;
        }
    }

    static String selectedLabel(Context context) {
        int selected = selectedTier(context);
        if (selected < LOW || selected > MAX) {
            return "AUTO · DEVICE OPTIMIZED (" + labelForTier(tier(context)) + ")";
        }
        return labelForTier(selected);
    }

    static void cycleSelectedTier(Context context) {
        final int[] profiles = {AUTO, LOW, BALANCED, HIGH, ULTRA, MAX};
        int current = selectedTier(context), index = 0;
        for (int i = 0; i < profiles.length; i++) {
            if (profiles[i] == current) { index = i; break; }
        }
        int next = profiles[(index + 1) % profiles.length];
        context.getApplicationContext()
                .getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
                .edit().putInt(PROFILE_KEY, next).apply();
        synchronized (PrimeGamePerformanceProfile.class) {
            cachedTier = -1;
            resetAdaptiveState();
        }
        PrimeArcadeCanvas.configure(context);
    }

    static String label(Context context) {
        return labelForTier(tier(context));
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
        switch (deviceTier) {
            case LOW: return 66L;       // ~15 FPS ambient effects
            case BALANCED: return 40L;  // ~25 FPS
            case HIGH: return 33L;      // ~30 FPS
            case ULTRA: return 24L;     // ~40 FPS
            case MAX: return 16L;       // up to 60 FPS
            default: return 33L;
        }
    }

    static float maximumTiltDegreesForTier(int deviceTier) {
        switch (deviceTier) {
            case LOW: return 3.5f;
            case BALANCED: return 5.5f;
            case HIGH: return 8.0f;
            case ULTRA: return 10.0f;
            case MAX: return 12.0f;
            default: return 8.0f;
        }
    }

    static float maximumParallaxDpForTier(int deviceTier) {
        switch (deviceTier) {
            case LOW: return 2.5f;
            case BALANCED: return 4.0f;
            case HIGH: return 5.0f;
            case ULTRA: return 6.0f;
            case MAX: return 7.0f;
            default: return 5.0f;
        }
    }

    /** Keep direct game input responsive on every supported device. */
    static long animationFrameIntervalMs(Context context) {
        return 16L;
    }

    static long moveAnimationDurationMs(Context context, long highQualityDurationMs) {
        return highQualityDurationMs;
    }
}
