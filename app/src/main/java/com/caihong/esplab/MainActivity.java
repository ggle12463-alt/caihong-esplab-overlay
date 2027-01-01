package com.caihong.esplab;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;

/** Owned-device synthetic ESP overlay renderer. It reads no game memory and injects no input. */
public class MainActivity extends Activity {
    private WindowManager wm;
    private EspView overlay;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!Settings.canDrawOverlays(this)) {
            Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()));
            startActivity(i);
            finish();
            return;
        }
        wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        overlay = new EspView(this);
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                        | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.setTitle("Caihong synthetic ESP lab");
        if (Build.VERSION.SDK_INT >= 30) lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        wm.addView(overlay, lp);
        overlay.start();
        moveTaskToBack(true);
    }

    @Override protected void onDestroy() {
        if (overlay != null) {
            overlay.stop();
            try { wm.removeView(overlay); } catch (Exception ignored) {}
            overlay = null;
        }
        super.onDestroy();
    }

    /** Offline animated renderer. Coordinates are synthetic, not read from any process. */
    static class EspView extends View {
        private final Handler handler = new Handler(Looper.getMainLooper());
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Runnable tick = new Runnable() {
            @Override public void run() { invalidate(); handler.postDelayed(this, 16); }
        };
        private final float density;
        EspView(Context c) { super(c); density = c.getResources().getDisplayMetrics().density; setBackgroundColor(Color.TRANSPARENT); }
        void start() { handler.removeCallbacks(tick); handler.post(tick); }
        void stop() { handler.removeCallbacks(tick); }

        private void text(Canvas c, String s, float x, float y, float px, int color) {
            p.setStyle(Paint.Style.FILL); p.setTextSize(px * density); p.setColor(color);
            c.drawText(s, x, y, p);
        }

        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            final float w = getWidth(), h = getHeight();
            if (w < 10 || h < 10) return;
            final float t = (SystemClock.uptimeMillis() % 100000L) / 1000.0f;
            // Synthetic scene mirrors the live ESP math prototype output, scaled for visibility.
            final int[] ids = {4100, 4098, 4097};
            final int[] hps = {60, 80, 100};
            final float[] baseX = {0.23f, 0.75f, 0.48f};
            final float[] baseY = {0.58f, 0.67f, 0.53f};
            final float[] dist = {278.6f, 312.1f, 357.3f};
            final float[] size = {118f, 94f, 78f};
            for (int i = 0; i < ids.length; i++) {
                float bob = (float) Math.sin(t * (0.65f + i * 0.13f) + i * 1.7f);
                float bx = (baseX[i] + 0.035f * bob) * w;
                float by = (baseY[i] + 0.018f * (float) Math.cos(t * 0.9f + i)) * h;
                float bh = size[i] * density;
                float bw = bh * 0.46f;
                RectF box = new RectF(bx - bw / 2f, by - bh / 2f, bx + bw / 2f, by + bh / 2f);
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2.2f * density); p.setColor(Color.rgb(58, 255, 150)); c.drawRoundRect(box, 4 * density, 4 * density, p);
                // Corner accents
                p.setStrokeWidth(4f * density); float arm = Math.min(bw, bh) * 0.23f;
                c.drawLine(box.left, box.top, box.left + arm, box.top, p); c.drawLine(box.left, box.top, box.left, box.top + arm, p);
                c.drawLine(box.right, box.top, box.right - arm, box.top, p); c.drawLine(box.right, box.top, box.right, box.top + arm, p);
                c.drawLine(box.left, box.bottom, box.left + arm, box.bottom, p); c.drawLine(box.left, box.bottom, box.left, box.bottom - arm, p);
                c.drawLine(box.right, box.bottom, box.right - arm, box.bottom, p); c.drawLine(box.right, box.bottom, box.right, box.bottom - arm, p);
                // Health bar
                float barW = bw * 1.15f, barH = 6f * density, barY = box.top - 11f * density;
                p.setStyle(Paint.Style.FILL); p.setColor(Color.argb(190, 20, 20, 25));
                c.drawRoundRect(new RectF(bx - barW / 2f, barY, bx + barW / 2f, barY + barH), 2 * density, 2 * density, p);
                p.setColor(Color.rgb(255, 80, 95));
                c.drawRoundRect(new RectF(bx - barW / 2f, barY, bx - barW / 2f + barW * hps[i] / 100f, barY + barH), 2 * density, 2 * density, p);
                String label = "DEMO  #" + ids[i] + "   " + String.format("%.1fm", dist[i]) + "   HP " + hps[i];
                p.setStyle(Paint.Style.FILL); p.setTextSize(19f * density);
                float tw = p.measureText(label, 0, label.length());
                text(c, label, bx - tw / 2f, barY - 7f * density, 19f, Color.WHITE);
            }
            // Honest lab banner: this build is an animated renderer only.
            float pad = 22f * density;
            p.setStyle(Paint.Style.FILL); p.setColor(Color.argb(170, 8, 12, 20));
            c.drawRoundRect(new RectF(pad, pad, w - pad, pad + 70f * density), 14f * density, 14f * density, p);
            text(c, "CAIHONG ESP LAB  /  SYNTHETIC OVERLAY DEMO", pad * 2, pad + 30f * density, 24f, Color.rgb(58, 255, 150));
            text(c, "Animated renderer only  |  no game memory read  |  no input injection", pad * 2, pad + 56f * density, 17f, Color.rgb(215, 225, 235));
        }
    }
}
