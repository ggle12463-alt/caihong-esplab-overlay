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
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Owned-device ESP renderer. Reads the local read-only telemetry feed only; never accesses or injects into the game. */
public class MainActivity extends Activity {
    private WindowManager wm;
    private FeedView overlay;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!Settings.canDrawOverlays(this)) {
            Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()));
            startActivity(i); finish(); return;
        }
        wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        overlay = new FeedView(this);
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                        | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.setTitle("Caihong ESP Lab - live read-only overlay");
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

    /** Renders only complete real-player rows from the atomically replaced read-only feed. */
    static class FeedView extends View {
        static class Box { long id; float dist, sx, sy; int bw, bh, hp; }
        private static final Pattern RE = Pattern.compile("^\\s*ESP id=(\\d+) depth=([0-9.]+) dist=([0-9.]+) screen=\\((-?[0-9]+),(-?[0-9]+)\\) box=\\(([0-9]+)x([0-9]+)\\) hp=(-?[0-9]+).*");
        private final Handler handler = new Handler(Looper.getMainLooper());
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float density;
        private final File feed;
        private volatile List<Box> boxes = new ArrayList<>();
        private volatile String state = "WAITING FOR READ-ONLY FEED";
        private volatile int frame = -1;
        private volatile long lastFresh = 0;
        private final Runnable tick = new Runnable() {
            @Override public void run() { loadFeed(); invalidate(); handler.postDelayed(this, 33); }
        };
        FeedView(Context c) {
            super(c); density = c.getResources().getDisplayMetrics().density;
            feed = new File(c.getExternalFilesDir(null), "feed.txt");
            setBackgroundColor(Color.TRANSPARENT);
        }
        void start() { handler.removeCallbacks(tick); handler.post(tick); }
        void stop() { handler.removeCallbacks(tick); }

        private void loadFeed() {
            try {
                if (!feed.exists()) { state = "NO FEED FILE"; boxes = new ArrayList<>(); return; }
                if (feed.length() > 131072) return; // ignore implausible input
                String all = new String(Files.readAllBytes(feed.toPath()), StandardCharsets.UTF_8);
                String[] lines = all.split("\\R");
                int latestTick = -1; List<Box> parsed = new ArrayList<>();
                for (String line : lines) {
                    if (line.startsWith("LIVE tick=")) {
                        int end = line.indexOf(' ', 10); try { latestTick = Integer.parseInt(line.substring(10, end < 0 ? line.length() : end)); } catch (Exception ignored) {}
                        parsed.clear(); continue;
                    }
                    Matcher m = RE.matcher(line);
                    if (m.find()) {
                        Box b = new Box();
                        b.id = Long.parseLong(m.group(1)); b.dist = Float.parseFloat(m.group(3));
                        b.sx = Float.parseFloat(m.group(4)); b.sy = Float.parseFloat(m.group(5));
                        b.bw = Integer.parseInt(m.group(6)); b.bh = Integer.parseInt(m.group(7)); b.hp = Integer.parseInt(m.group(8));
                        parsed.add(b);
                    }
                }
                if (latestTick >= 0) {
                    frame = latestTick; boxes = parsed; lastFresh = SystemClock.uptimeMillis();
                    state = parsed.isEmpty() ? "FEED LIVE / NO TARGETS IN VIEW" : "LIVE READ-ONLY MEMORY FEED";
                } else if (SystemClock.uptimeMillis() - lastFresh > 1500) state = "WAITING FOR LIVE DATA";
                else if (lastFresh == 0) state = "WAITING FOR LIVE DATA";
            } catch (Exception e) { state = "FEED WAIT " + e.getClass().getSimpleName() + ": " + e.getMessage(); }
        }

        private void text(Canvas c, String s, float x, float y, float px, int color) {
            p.setStyle(Paint.Style.FILL); p.setTextSize(px * density); p.setColor(color); c.drawText(s, x, y, p);
        }

        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            final float w = getWidth(), h = getHeight();
            if (w < 10 || h < 10) return;
            int visibleCount = 0;
            List<RectF> placedLabels = new ArrayList<>();
            for (Box b : boxes) {
                if (b.sx < 0 || b.sx >= w || b.sy < 0 || b.sy >= h) continue;
                visibleCount++;
                float shownH = Math.max(b.bh, 8f * density);
                float shownW = Math.max(b.bw, 4f * density);
                RectF box = new RectF(b.sx - shownW / 2f, b.sy - shownH / 2f, b.sx + shownW / 2f, b.sy + shownH / 2f);
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2.4f * density); p.setColor(Color.rgb(58, 255, 150));
                c.drawRoundRect(box, 4 * density, 4 * density, p);
                p.setStrokeWidth(4.5f * density); float arm = Math.min(shownW, shownH) * 0.23f;
                c.drawLine(box.left, box.top, box.left + arm, box.top, p); c.drawLine(box.left, box.top, box.left, box.top + arm, p);
                c.drawLine(box.right, box.top, box.right - arm, box.top, p); c.drawLine(box.right, box.top, box.right, box.top + arm, p);
                c.drawLine(box.left, box.bottom, box.left + arm, box.bottom, p); c.drawLine(box.left, box.bottom, box.left, box.bottom - arm, p);
                c.drawLine(box.right, box.bottom, box.right - arm, box.bottom, p); c.drawLine(box.right, box.bottom, box.right, box.bottom - arm, p);
                float barY = box.top - 8f * density;
                if (b.hp >= 0) {
                    float barW = shownW * 1.15f, barH = 6f * density;
                    p.setStyle(Paint.Style.FILL); p.setColor(Color.argb(200, 20, 20, 25));
                    c.drawRoundRect(new RectF(box.centerX() - barW / 2f, barY, box.centerX() + barW / 2f, barY + barH), 2 * density, 2 * density, p);
                    float frac = Math.max(0f, Math.min(1f, b.hp / 100f)); p.setColor(Color.rgb(255, 80, 95));
                    c.drawRoundRect(new RectF(box.centerX() - barW / 2f, barY, box.centerX() - barW / 2f + barW * frac, barY + barH), 2 * density, 2 * density, p);
                }
                String label = String.format("%.1fm", b.dist) + (b.hp >= 0 ? "   HP " + b.hp : "");
                p.setStyle(Paint.Style.FILL); p.setTextSize(18f * density);
                float tw = p.measureText(label);
                // readable dark backing; stack overlapping labels upward to avoid collisions
                float labelH = 28f * density;
                float top = barY - labelH - 3f * density;
                RectF labelRect = new RectF(box.centerX() - tw / 2f - 6 * density, top,
                        box.centerX() + tw / 2f + 6 * density, top + labelH);
                int guard = 0;
                while (guard++ < 8) {
                    boolean clash = false;
                    for (RectF other : placedLabels) if (RectF.intersects(labelRect, other)) { clash = true; break; }
                    if (!clash) break;
                    labelRect.offset(0, -labelH - 2f * density);
                }
                placedLabels.add(new RectF(labelRect));
                p.setStyle(Paint.Style.FILL); p.setColor(Color.argb(185, 8, 16, 20));
                c.drawRoundRect(labelRect, 4 * density, 4 * density, p);
                text(c, label, box.centerX() - tw / 2f, labelRect.top + 19f * density, 18f, Color.WHITE);
            }
            float pad = 22f * density;
            p.setStyle(Paint.Style.FILL); p.setColor(Color.argb(180, 8, 12, 20));
            c.drawRoundRect(new RectF(pad, pad, w - pad, pad + 96f * density), 14f * density, 14f * density, p);
            text(c, "CAIHONG ESP LAB  /  " + state, pad * 2, pad + 30f * density, 23f, boxes.isEmpty() ? Color.rgb(255, 205, 100) : Color.rgb(58, 255, 150));
            text(c, "LIVE READ-ONLY MEMORY FEED  |  no game writes / no input injection", pad * 2, pad + 54f * density, 16f, Color.rgb(215, 225, 235));
            text(c, "Frame " + frame + "  |  visible=" + visibleCount + "/" + boxes.size() + "  |  feed=" + feed.getAbsolutePath(), pad * 2, pad + 78f * density, 15f, Color.rgb(160, 180, 200));
        }

        private Paint pBack() { p.setColor(Color.argb(180, 8, 16, 20)); return p; }
    }
}
