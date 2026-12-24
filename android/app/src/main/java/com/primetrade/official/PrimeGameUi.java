package com.primetrade.official;

import android.content.Context;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.StateListAnimator;
import android.animation.ValueAnimator;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.content.res.ColorStateList;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Shared, offline-first visual system for PRIME TRADE Game Zone mini-games. */
final class PrimeGameUi {
    static final int NAVY = 0xFF0B1F34;
    static final int NAVY2 = 0xFF173D59;
    static final int TEAL = 0xFF16A69A;
    static final int GOLD = 0xFFFFD477;
    static final int TEXT = 0xFF122B42;
    static final int MUTED = 0xFF64798A;
    static final int WHITE = Color.WHITE;
    static final int BG = 0xFFF2F6FA;
    static final int GREEN = 0xFF23C785;
    static final int RED = 0xFFE45B66;
    static final int SKY = 0xFF55D8F3;
    static final int VIOLET = 0xFF9B8BFF;

    private PrimeGameUi() { }

    static boolean reducedMotionEnabled(Context context) {
        return context.getSharedPreferences("pt_global_preferences", Context.MODE_PRIVATE)
                .getBoolean("reduced_motion", false);
    }

    static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    static GradientDrawable gradient(Context context, int start, int end, int stroke, int radius) {
        GradientDrawable drawable = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR, new int[]{start, end});
        drawable.setCornerRadius(dp(context, radius));
        if (stroke != 0) drawable.setStroke(dp(context, 1), stroke);
        return drawable;
    }

    static GradientDrawable solid(Context context, int color, int stroke, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(context, radius));
        if (stroke != 0) drawable.setStroke(dp(context, 1), stroke);
        return drawable;
    }

    static TextView text(Context context, String value, float size, int color, boolean bold) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setIncludeFontPadding(false);
        view.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        return view;
    }

    static TextView button(Context context, String value, int background, int foreground, Runnable action) {
        TextView view = text(context, value, 11, foreground, true);
        view.setGravity(Gravity.CENTER);
        view.setMinHeight(dp(context, 43));
        view.setPadding(dp(context, 12), dp(context, 8), dp(context, 12), dp(context, 8));
        GradientDrawable buttonSurface = gradient(context, background,
                blend(background, 0xFFFFFFFF, .10f), 0x667CA7C2, 14);
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(0x66FFFFFF),
                buttonSurface, null));
        view.setElevation(dp(context, 3));
        view.setLetterSpacing(.035f);
        view.setShadowLayer(dp(context, 1.2f), 0f, dp(context, 1f), 0x44000000);
        view.setContentDescription(value);
        view.setFocusable(true);
        view.setClickable(true);
        view.setHapticFeedbackEnabled(hapticsEnabled(context));
        if (action != null) view.setOnClickListener(v -> {
            if (hapticsEnabled(context)) v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            action.run();
        });
        applyArcadeDepth(view);
        return view;
    }

    static LinearLayout panel(Context context, int start, int end, int stroke, int radius) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(context, 12), dp(context, 11), dp(context, 12), dp(context, 11));
        layout.setBackground(arcadeSurfaceDrawable(context, start, end, stroke, radius,
                stroke != 0 ? stroke : GOLD));
        layout.setElevation(dp(context, 4));
        attachArcadeMotion(layout);
        return layout;
    }

    static LinearLayout stat(Context context, String caption, TextView valueView, int accent) {
        LinearLayout tile = new LinearLayout(context);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setPadding(dp(context, 8), dp(context, 8), dp(context, 8), dp(context, 8));
        tile.setBackground(arcadeSurfaceDrawable(context, 0xFF193B59, 0xFF081D31,
                blend(accent, 0xFF183A55, .34f), 15, accent));
        tile.setElevation(dp(context, 4));
        attachArcadeMotion(tile);
        View accentLine = new View(context);
        accentLine.setBackground(gradient(context, accent, blend(accent, Color.WHITE, .30f), 0, 5));
        LinearLayout.LayoutParams accentLp = new LinearLayout.LayoutParams(dp(context, 34), dp(context, 3));
        accentLp.bottomMargin = dp(context, 5);
        tile.addView(accentLine, accentLp);
        TextView cap = text(context, caption.toUpperCase(java.util.Locale.ROOT), 8, 0xFFBBD5E5, true);
        cap.setLetterSpacing(.10f);
        tile.addView(cap);
        valueView.setTextColor(Color.WHITE);
        valueView.setTextSize(21);
        valueView.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        LinearLayout.LayoutParams valueLp = new LinearLayout.LayoutParams(-1, -2);
        valueLp.topMargin = dp(context, 5);
        valueView.setGravity(Gravity.CENTER);
        tile.addView(valueView, valueLp);
        View bottomLine = new View(context);
        bottomLine.setBackground(solid(context, blend(accent, Color.WHITE, .18f), 0, 4));
        LinearLayout.LayoutParams lineLp = new LinearLayout.LayoutParams(dp(context, 24), dp(context, 2));
        lineLp.topMargin = dp(context, 5);
        tile.addView(bottomLine, lineLp);
        return tile;
    }

    static boolean hapticsEnabled(Context context) {
        return context.getSharedPreferences("pt_global_preferences", Context.MODE_PRIVATE)
                .getBoolean("haptics_enabled", true);
    }

    static void haptic(View view, int effect) {
        if (view != null && hapticsEnabled(view.getContext())) view.performHapticFeedback(effect);
    }

    /** Smooth native 3D press / focus / hover states for every clickable control. */
    static void applyArcadeDepth(View root) {
        if (root == null) return;
        if (root.isClickable() || root.isLongClickable()) {
            if (android.os.Build.VERSION.SDK_INT >= 21) {
                Context context = root.getContext();
                float density = context.getResources().getDisplayMetrics().density;
                root.setElevation(Math.max(root.getElevation(), dp(context, 2.8f)));
                root.setCameraDistance(5600f * density);
                // Keep animated depth for HIGH+ devices. LOW / BALANCED phones retain
                // the enamel colours and static elevation without allocating per-control animators.
                boolean motionAllowed = PrimeGamePerformanceProfile.tier(context) >= PrimeGamePerformanceProfile.HIGH
                        && !reducedMotionEnabled(context)
                        && (android.os.Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled());
                if (!motionAllowed) {
                    root.setStateListAnimator(null);
                } else {
                    StateListAnimator states = new StateListAnimator();
                    DecelerateInterpolator easing = new DecelerateInterpolator(1.55f);

                    AnimatorSet pressed = new AnimatorSet();
                    pressed.playTogether(
                            ObjectAnimator.ofFloat(root, View.TRANSLATION_Z, dp(context, 6f)),
                            ObjectAnimator.ofFloat(root, View.SCALE_X, .986f),
                            ObjectAnimator.ofFloat(root, View.SCALE_Y, .986f));
                    pressed.setDuration(105L);
                    pressed.setInterpolator(easing);

                    AnimatorSet hovered = new AnimatorSet();
                    hovered.playTogether(
                            ObjectAnimator.ofFloat(root, View.TRANSLATION_Z, dp(context, 4.8f)),
                            ObjectAnimator.ofFloat(root, View.SCALE_X, 1.012f),
                            ObjectAnimator.ofFloat(root, View.SCALE_Y, 1.012f));
                    hovered.setDuration(185L);
                    hovered.setInterpolator(easing);

                    AnimatorSet focused = new AnimatorSet();
                    focused.playTogether(
                            ObjectAnimator.ofFloat(root, View.TRANSLATION_Z, dp(context, 3.8f)),
                            ObjectAnimator.ofFloat(root, View.SCALE_X, 1.006f),
                            ObjectAnimator.ofFloat(root, View.SCALE_Y, 1.006f));
                    focused.setDuration(150L);
                    focused.setInterpolator(easing);

                    AnimatorSet idle = new AnimatorSet();
                    idle.playTogether(
                            ObjectAnimator.ofFloat(root, View.TRANSLATION_Z, 0f),
                            ObjectAnimator.ofFloat(root, View.SCALE_X, 1f),
                            ObjectAnimator.ofFloat(root, View.SCALE_Y, 1f));
                    idle.setDuration(175L);
                    idle.setInterpolator(easing);

                    states.addState(new int[]{android.R.attr.state_pressed}, pressed);
                    states.addState(new int[]{android.R.attr.state_hovered}, hovered);
                    states.addState(new int[]{android.R.attr.state_focused}, focused);
                    states.addState(new int[]{}, idle);
                    root.setStateListAnimator(states);
                }
            }
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) applyArcadeDepth(group.getChildAt(i));
        }
    }

    static android.graphics.drawable.Drawable arcadeSurfaceDrawable(
            Context context, int start, int end, int stroke, int radius, int accent) {
        return new PrimeArcadeSurfaceDrawable(context, start, end, stroke, radius, accent);
    }

    static void attachArcadeMotion(View view) {
        PrimeArcadeMotionRegistry.attach(view);
    }

    static int blend(int from, int to, float amount) {
        int a = Math.max(0, Math.min(255, (int) (((from >>> 24) & 255) * (1 - amount) + ((to >>> 24) & 255) * amount)));
        int r = Math.max(0, Math.min(255, (int) (((from >>> 16) & 255) * (1 - amount) + ((to >>> 16) & 255) * amount)));
        int g = Math.max(0, Math.min(255, (int) (((from >>> 8) & 255) * (1 - amount) + ((to >>> 8) & 255) * amount)));
        int b = Math.max(0, Math.min(255, (int) ((from & 255) * (1 - amount) + (to & 255) * amount)));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
}
