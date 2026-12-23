package com.primetrade.official;

import android.os.Handler;
import android.os.SystemClock;
import android.view.FrameMetrics;
import android.view.Window;

/**
 * Measures Android window frame delivery while PRIME TRADE Game Zone is active.
 * It reports aggregate, non-identifying render timing only; no pixels, content,
 * touch data, location, or personal information are collected.
 */
public final class PrimeNativeFrameMetricsMonitor {
    public interface SampleListener {
        void onSample(int fps, double averageFrameMs, int frames, int droppedFrames);
    }

    private static final long SAMPLE_WINDOW_MS = 120_000L;
    private static final int MIN_SAMPLE_FRAMES = 30;

    private final Window window;
    private final Handler handler;
    private final SampleListener callback;
    private long sampleStartedAt;
    private long totalFrameDurationNs;
    private int frameCount;
    private int droppedFrameCount;
    private boolean running;

    private final Window.OnFrameMetricsAvailableListener listener;


    public PrimeNativeFrameMetricsMonitor(Window window, Handler handler, SampleListener callback) {
        if (window == null || handler == null || callback == null) {
            throw new IllegalArgumentException("Window, Handler and callback are required.");
        }
        this.window = window;
        this.handler = handler;
        this.callback = callback;
        this.listener = (source, metrics, droppedSinceLastCallback) -> {
        if (!running) return;
        long frameDuration = metrics.getMetric(FrameMetrics.TOTAL_DURATION);
        if (frameDuration > 0L) {
            totalFrameDurationNs += frameDuration;
            frameCount++;
        }
        droppedFrameCount += Math.max(0, droppedSinceLastCallback);
        long now = SystemClock.elapsedRealtime();
        long elapsed = now - sampleStartedAt;
        if (elapsed < SAMPLE_WINDOW_MS) return;

        if (frameCount >= MIN_SAMPLE_FRAMES && elapsed > 0L) {
            int fps = (int) Math.max(1L, Math.min(240L,
                    Math.round(frameCount * 1000.0d / elapsed)));
            double frameMs = totalFrameDurationNs / 1_000_000.0d / frameCount;
            callback.onSample(fps, frameMs, frameCount, droppedFrameCount);
        }
        resetWindow(now);
        };
    }

    public void start() {
        if (running) return;
        running = true;
        resetWindow(SystemClock.elapsedRealtime());
        window.addOnFrameMetricsAvailableListener(listener, handler);
    }

    public void stop() {
        if (!running) return;
        running = false;
        window.removeOnFrameMetricsAvailableListener(listener);
        resetWindow(SystemClock.elapsedRealtime());
    }

    private void resetWindow(long now) {
        sampleStartedAt = now;
        totalFrameDurationNs = 0L;
        frameCount = 0;
        droppedFrameCount = 0;
    }
}
