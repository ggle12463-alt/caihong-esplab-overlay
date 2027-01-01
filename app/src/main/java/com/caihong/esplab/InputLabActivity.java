package com.caihong.esplab;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

/** Isolated owned test surface for validating virtual-touch injection.
 *  It only logs touches delivered to its own foreground window. */
public class InputLabActivity extends Activity {
    private LabView view;
    private File logFile;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        logFile = new File(getExternalFilesDir(null), "touch_log.txt");
        try { if (logFile.exists()) logFile.delete(); } catch (Exception ignored) {}
        view = new LabView(this);
        setContentView(view);
    }

    private void append(String s) {
        try (FileOutputStream out = new FileOutputStream(logFile, true)) {
            out.write(s.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) {}
    }

    class LabView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float d;
        private volatile float tx = -1, ty = -1;
        private volatile String action = "WAITING";
        LabView(InputLabActivity c) { super(c); d = getResources().getDisplayMetrics().density; setBackgroundColor(Color.rgb(8, 14, 22)); }
        @Override public boolean onTouchEvent(MotionEvent e) {
            tx = e.getX(); ty = e.getY();
            String a = switch (e.getActionMasked()) { case MotionEvent.ACTION_DOWN -> "DOWN"; case MotionEvent.ACTION_MOVE -> "MOVE"; case MotionEvent.ACTION_UP -> "UP"; case MotionEvent.ACTION_CANCEL -> "CANCEL"; default -> "OTHER"; };
            action = a;
            append(String.format("%d %s %.1f %.1f\n", SystemClock.uptimeMillis(), a, tx, ty));
            invalidate();
            return true;
        }
        @Override protected void onDraw(Canvas c) {
            super.onDraw(c); float w = getWidth(), h = getHeight();
            p.setColor(Color.rgb(30, 48, 68)); p.setStyle(Paint.Style.FILL); c.drawRect(0, 0, w, 180 * d, p);
            p.setColor(Color.WHITE); p.setTextSize(48 * d); c.drawText("CAIHONG INPUT LAB / OWNED TEST WINDOW", 50 * d, 85 * d, p);
            p.setTextSize(30 * d); p.setColor(Color.rgb(150, 220, 255)); c.drawText("Only this Activity receives and logs injected virtual-touch events", 50 * d, 140 * d, p);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(4 * d); p.setColor(Color.rgb(70, 180, 150));
            c.drawRect(120 * d, 260 * d, w - 120 * d, h - 260 * d, p);
            p.setStyle(Paint.Style.FILL); p.setTextSize(34 * d); p.setColor(Color.rgb(210, 230, 240));
            c.drawText("Last action: " + action, 160 * d, 330 * d, p);
            if (tx >= 0) {
                c.drawText(String.format("Injected screen point: (%.1f, %.1f)", tx, ty), 160 * d, 380 * d, p);
                p.setColor(Color.rgb(58, 255, 150)); c.drawCircle(tx, ty, 34 * d, p);
                p.setColor(Color.WHITE); c.drawCircle(tx, ty, 8 * d, p);
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(3 * d); c.drawCircle(tx, ty, 58 * d, p);
            }
            p.setStyle(Paint.Style.FILL); p.setColor(Color.rgb(140, 160, 180)); p.setTextSize(28 * d);
            c.drawText("Log: " + logFile.getAbsolutePath(), 50 * d, h - 90 * d, p);
            c.drawText("No real game / no accessibility service / no instrumentation permission", 50 * d, h - 45 * d, p);
        }
    }
}
