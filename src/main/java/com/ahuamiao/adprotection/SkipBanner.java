package com.ahuamiao.adprotection;

import android.accessibilityservice.AccessibilityService;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.graphics.text.LineBreaker;
import android.os.Handler;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.WindowManager;
import android.widget.TextView;

/** GKD-style bottom pill toast shown via the accessibility overlay when an ad rule triggers. */
final class SkipBanner {
    static final long DISPLAY_MS = 2_000L;
    static final long COOLDOWN_BUFFER_MS = 100L;
    static final float BOTTOM_OFFSET_RATIO = 0.12f;

    private final AccessibilityService service;
    private final Handler main;
    private Runnable activeCancel;
    private long lastShownAt = -1L;

    SkipBanner(AccessibilityService service, Handler main) {
        this.service = service;
        this.main = main;
    }

    static boolean allowShow(long lastShownAt, long now) {
        return lastShownAt < 0 || now < lastShownAt || now - lastShownAt > DISPLAY_MS + COOLDOWN_BUFFER_MS;
    }

    static int bottomOffsetPx(int screenHeightPx) {
        return Math.max(0, Math.round(screenHeightPx * BOTTOM_OFFSET_RATIO));
    }

    void show() {
        main.post(this::showOnMain);
    }

    private void showOnMain() {
        long now = SystemClock.uptimeMillis();
        if (!allowShow(lastShownAt, now)) return;
        dismiss();
        WindowManager wm = manager();
        if (wm == null) return;

        boolean dark = (service.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        var banner = new TextView(service);
        banner.setId(android.R.id.message);
        banner.setText(R.string.ad_closed_banner);
        banner.setGravity(Gravity.CENTER);
        banner.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        banner.setTextColor(dark ? Color.WHITE : Color.BLACK);
        banner.setBreakStrategy(LineBreaker.BREAK_STRATEGY_SIMPLE);
        banner.setPaddingRelative(dp(16), dp(12), dp(16), dp(12));
        banner.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        banner.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);

        var background = new GradientDrawable();
        background.setColor(dark ? 0xff303030 : 0xfffafafa);
        banner.setBackground(background);

        final float pillRadius = (dp(12) * 2f + sp(20)) / 2f;
        banner.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), pillRadius);
            }
        });
        banner.setClipToOutline(true);
        banner.setElevation(dp(2));

        var params = new WindowManager.LayoutParams();
        params.type = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY;
        params.format = PixelFormat.TRANSLUCENT;
        params.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
        params.packageName = service.getPackageName();
        params.width = WindowManager.LayoutParams.WRAP_CONTENT;
        params.height = WindowManager.LayoutParams.WRAP_CONTENT;
        params.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        params.y = bottomOffsetPx(screenHeightPx(wm));
        params.windowAnimations = android.R.style.Animation_Toast;

        try {
            wm.addView(banner, params);
        } catch (IllegalStateException | WindowManager.BadTokenException unavailable) {
            return;
        }
        lastShownAt = now;
        final Runnable[] token = new Runnable[1];
        Runnable cancel = () -> {
            if (activeCancel != token[0]) return;
            activeCancel = null;
            main.removeCallbacks(token[0]);
            try {
                wm.removeViewImmediate(banner);
            } catch (IllegalArgumentException removed) {
                // The overlay may already have been detached by Android.
            }
        };
        token[0] = cancel;
        activeCancel = cancel;
        main.postDelayed(cancel, DISPLAY_MS);
    }

    void dismiss() {
        Runnable cancel = activeCancel;
        if (cancel != null) cancel.run();
    }

    private WindowManager manager() { return service.getSystemService(WindowManager.class); }

    private int screenHeightPx(WindowManager wm) {
        try {
            return wm.getCurrentWindowMetrics().getBounds().height();
        } catch (RuntimeException fallback) {
            return service.getResources().getDisplayMetrics().heightPixels;
        }
    }

    private int dp(int value) {
        return Math.round(value * service.getResources().getDisplayMetrics().density);
    }

    private float sp(float value) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value,
                service.getResources().getDisplayMetrics());
    }
}
