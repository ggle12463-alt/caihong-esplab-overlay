package com.caihong.esplab;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;
import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** Owned-device root authorization/bootstrap screen for read-only diagnostics only. */
public class RootBridgeActivity extends Activity {
    private TextView status;
    private final StringBuilder log = new StringBuilder();

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        status = new TextView(this);
        status.setTextSize(22);
        status.setPadding(48, 48, 48, 48);
        status.setText("Requesting root for read-only diagnostics...");
        setContentView(status);
        new Thread(() -> runRoot()).start();
    }

    private void append(String s) {
        runOnUiThread(() -> { log.append(s).append('\n'); status.setText(log.toString()); });
    }

    private void runRoot() {
        try {
            Process p = new ProcessBuilder("su", "-c", "id; uname -a; echo ROOT_OK").redirectErrorStream(true).start();
            InputStream in = p.getInputStream();
            byte[] buf = new byte[4096]; int n; String out = "";
            while ((n = in.read(buf)) > 0) out += new String(buf, 0, n, StandardCharsets.UTF_8);
            int rc = p.waitFor();
            append("rc=" + rc + "\n" + out);
            try {
                File f = new File(getExternalFilesDir(null), "root_status.txt");
                Files.write(f.toPath(), ("rc=" + rc + "\n" + out).getBytes(StandardCharsets.UTF_8));
            } catch (Exception ignored) {}
        } catch (Exception e) { append("ERR " + e); }
    }
}
