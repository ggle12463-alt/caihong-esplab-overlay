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
    private ControlView controls;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!Settings.canDrawOverlays(this)) {
            Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()));
            startActivity(i); finish(); return;
        }
        wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        ControlState controlState = new ControlState(getExternalFilesDir(null));
        overlay = new FeedView(this, controlState);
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
        controls = new ControlView(this, controlState);
        float density = getResources().getDisplayMetrics().density;
        WindowManager.LayoutParams cp = new WindowManager.LayoutParams(
                (int) (248f * density), (int) (58f * density),
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                PixelFormat.TRANSLUCENT);
        cp.gravity = Gravity.TOP | Gravity.END;
        cp.x = (int) (24f * density);
        cp.y = (int) (27f * density);
        cp.setTitle("Caihong ESP Lab - switches");
        wm.addView(controls, cp);
        moveTaskToBack(true);
    }

    @Override protected void onDestroy() {
        if (overlay != null) {
            overlay.stop();
            try { wm.removeView(overlay); } catch (Exception ignored) {}
            overlay = null;
        }
        if (controls != null) {
            try { wm.removeView(controls); } catch (Exception ignored) {}
            controls = null;
        }
        super.onDestroy();
    }

    /** Two independent switches persisted for the native telemetry process. */
    static class ControlState {
        final File file;
        volatile boolean esp = true;
        volatile boolean aim = true;
        ControlState(File dir) {
            file = new File(dir, "ui.conf");
            try {
                if (file.exists()) {
                    for (String line : new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8).split("\\R")) {
                        if (line.trim().equals("esp=0")) esp = false;
                        if (line.trim().equals("esp=1")) esp = true;
                        if (line.trim().equals("aim=0")) aim = false;
                        if (line.trim().equals("aim=1")) aim = true;
                    }
                }
            } catch (Exception ignored) {}
            save();
        }
        void save() {
            try { Files.write(file.toPath(), ("esp=" + (esp ? 1 : 0) + "\naim=" + (aim ? 1 : 0) + "\n").getBytes(StandardCharsets.UTF_8)); } catch (Exception ignored) {}
        }
    }

    /** Small touchable floating switch bar; the full-screen drawing layer stays touch-through. */
    static class ControlView extends View {
        private final ControlState state;
        private final float density;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int downIndex = -1;
        ControlView(Context c, ControlState state) {
            super(c);
            this.state = state;
            density = c.getResources().getDisplayMetrics().density;
            setBackgroundColor(Color.TRANSPARENT);
        }
        private int indexAt(float x) {
            float pad = 5f * density, gap = 8f * density;
            float half = (getWidth() - pad * 2f - gap) / 2f;
            return x < pad + half ? 0 : 1;
        }
        private void drawSwitch(Canvas c, RectF r, String label, boolean on, int onColor) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(on ? onColor : Color.rgb(86, 94, 104));
            c.drawRoundRect(r, 11f * density, 11f * density, p);
            p.setColor(on ? Color.rgb(8, 16, 18) : Color.rgb(235, 238, 242));
            p.setTextSize(18f * density);
            p.setTextAlign(Paint.Align.CENTER);
            Paint.FontMetrics fm = p.getFontMetrics();
            c.drawText(label, r.centerX(), r.centerY() - (fm.ascent + fm.descent) / 2f, p);
            p.setTextAlign(Paint.Align.LEFT);
        }
        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            float pad = 5f * density, gap = 8f * density, w = getWidth(), h = getHeight();
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.argb(235, 10, 16, 25));
            c.drawRoundRect(new RectF(0, 0, w, h), 15f * density, 15f * density, p);
            float half = (w - pad * 2f - gap) / 2f;
            RectF left = new RectF(pad, pad, pad + half, h - pad);
            RectF right = new RectF(pad + half + gap, pad, w - pad, h - pad);
            drawSwitch(c, left, "ESP " + (state.esp ? "ON" : "OFF"), state.esp, Color.rgb(58, 255, 150));
            drawSwitch(c, right, "AIM " + (state.aim ? "ON" : "OFF"), state.aim, Color.rgb(255, 78, 92));
        }
        @Override public boolean onTouchEvent(android.view.MotionEvent e) {
            if (e.getAction() == android.view.MotionEvent.ACTION_DOWN) {
                downIndex = indexAt(e.getX());
                return true;
            }
            if (e.getAction() == android.view.MotionEvent.ACTION_UP) {
                int up = indexAt(e.getX());
                if (up == downIndex) {
                    if (up == 0) state.esp = !state.esp; else state.aim = !state.aim;
                    state.save();
                    invalidate();
                    performClick();
                }
                downIndex = -1;
                return true;
            }
            if (e.getAction() == android.view.MotionEvent.ACTION_CANCEL) downIndex = -1;
            return true;
        }
        @Override public boolean performClick() { super.performClick(); return true; }
    }

    /** Renders enemy boxes from the atomic feed; red marks the auto-aim target. */
    static class FeedView extends View {
        static class Box { long id; float dist, sx, sy; int bw, bh, hp; boolean aimTarget; }
        private static final Pattern RE = Pattern.compile("^\\s*ESP id=(\\d+) depth=([0-9.]+) dist=([0-9.]+) screen=\\((-?[0-9]+),(-?[0-9]+)\\) box=\\(([0-9]+)x([0-9]+)\\) hp=(-?[0-9]+).*");
        private final Handler handler = new Handler(Looper.getMainLooper());
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float density;
        private final File feed;
        private final ControlState controls;
        private volatile List<Box> boxes = new ArrayList<>();
        private volatile String state = "WAITING FOR READ-ONLY FEED";
        private volatile int frame = -1;
        private volatile long lastFresh = 0;
        private final Runnable tick = new Runnable() {
            @Override public void run() { loadFeed(); invalidate(); handler.postDelayed(this, 33); }
        };
        FeedView(Context c, ControlState state) {
            super(c); density = c.getResources().getDisplayMetrics().density;
            this.controls = state;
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
                        b.aimTarget = line.contains(" aim=1");
                        parsed.add(b);
                    }
                }
                if (latestTick >= 0) {
                    frame = latestTick; boxes = parsed; lastFresh = SystemClock.uptimeMillis();
                    state = parsed.isEmpty() ? "NO ENEMY TARGETS IN VIEW" : "ESP LIVE / RED = AIM TARGET";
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
                if (!controls.esp) continue;
                if (b.sx < 0 || b.sx >= w || b.sy < 0 || b.sy >= h) continue;
                visibleCount++;
                float shownH = Math.max(b.bh, 8f * density);
                float shownW = Math.max(b.bw, 4f * density);
                RectF box = new RectF(b.sx - shownW / 2f, b.sy - shownH / 2f, b.sx + shownW / 2f, b.sy + shownH / 2f);
                int accent = b.aimTarget ? Color.rgb(255, 58, 78) : Color.rgb(58, 255, 150);
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth((b.aimTarget ? 3.1f : 2.4f) * density); p.setColor(accent);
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
                String label = (b.aimTarget ? "AIM TARGET  " : "") + String.format("%.1fm", b.dist) + (b.hp >= 0 ? "   HP " + b.hp : "");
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
                p.setStyle(Paint.Style.FILL); p.setColor(b.aimTarget ? Color.argb(225, 112, 14, 28) : Color.argb(185, 8, 16, 20));
                c.drawRoundRect(labelRect, 4 * density, 4 * density, p);
                text(c, label, box.centerX() - tw / 2f, labelRect.top + 19f * density, 18f, Color.WHITE);
            }
            float pad = 22f * density;
            p.setStyle(Paint.Style.FILL); p.setColor(Color.argb(180, 8, 12, 20));
            c.drawRoundRect(new RectF(pad, pad, w - pad, pad + 96f * density), 14f * density, 14f * density, p);
            String shownState = controls.esp ? state : ("ESP OFF  /  AIM " + (controls.aim ? "ON" : "OFF"));
            text(c, "CAIHONG ESP LAB  /  " + shownState, pad * 2, pad + 30f * density, 23f, !controls.esp ? Color.rgb(255, 130, 130) : (boxes.isEmpty() ? Color.rgb(255, 205, 100) : Color.rgb(58, 255, 150)));
            text(c, "ENEMY ESP  |  AIM (FIRE ONLY): " + (controls.aim ? "ON - RED FRAME = LOCK TARGET" : "OFF"), pad * 2, pad + 54f * density, 16f, Color.rgb(215, 225, 235));
            text(c, "Frame " + frame + "  |  visible=" + visibleCount + "/" + boxes.size() + "  |  feed=" + feed.getAbsolutePath(), pad * 2, pad + 78f * density, 15f, Color.rgb(160, 180, 200));
        }

        private Paint pBack() { p.setColor(Color.argb(180, 8, 16, 20)); return p; }
    }
}
