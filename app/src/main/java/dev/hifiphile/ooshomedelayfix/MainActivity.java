package dev.hifiphile.ooshomedelayfix;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.database.ContentObserver;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Live hook status and module-only diagnostics. No root shell or logcat permission. */
public final class MainActivity extends Activity {
    private static final int INK = Color.rgb(23, 34, 51), MUTED = Color.rgb(89, 104, 122);
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private TextView title, detail, debugNote, logView;
    private Switch debugSwitch;
    private String request = "", logs = "", installed = "Launcher version unavailable";
    private Bundle snapshot = new Bundle();
    private boolean waiting, rendering, resumed;
    private final Runnable refreshWhileVisible = new Runnable() {
        @Override public void run() {
            if (!resumed) return;
            request(null, false);
            main.postDelayed(this, 10000);
        }
    };
    private final ContentObserver reports = new ContentObserver(main) {
        @Override public void onChange(boolean self) { if (resumed) readSnapshot(); }
    };

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.rgb(241, 245, 249));
        scroll.setFillViewport(true);
        LinearLayout body = column();
        body.setPadding(dp(20), dp(20), dp(20), dp(28));
        scroll.addView(body);
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        text(body, "OOS Home Delay Fix", 27, INK, true);
        text(body, "v0.10.6  ·  Status & diagnostics", 14, MUTED, false);
        text(body, "Android 16: 16.6.x · Android 17: 17.3.12 / 17.5.4 / 17.6.3", 14, MUTED, false);
        try {
            PackageInfo p = getPackageManager().getPackageInfo("com.android.launcher", 0);
            installed = "Launcher " + p.versionName + " (" + p.getLongVersionCode() + ")";
        } catch (Exception ignored) { }

        LinearLayout status = card(body);
        text(status, "LAUNCHER CONNECTION", 12, MUTED, true);
        title = text(status, "Checking connection…", 25, INK, true);
        detail = text(status, "Waiting for a fresh response from System Launcher.", 15, MUTED, false);
        button(status, "Refresh status & log", () -> request(null, false));
        text(status, installed + "\nAndroid " + Build.VERSION.RELEASE + " · SDK " + Build.VERSION.SDK_INT, 13, MUTED, false);

        LinearLayout debug = card(body);
        debugSwitch = new Switch(this);
        debugSwitch.setText("Debug logging");
        debugSwitch.setTextSize(18); debugSwitch.setTextColor(INK);
        debugSwitch.setPadding(0, dp(8), 0, dp(12)); debugSwitch.setEnabled(false);
        debug.addView(debugSwitch, new LinearLayout.LayoutParams(-1, -2));
        debugSwitch.setOnCheckedChangeListener((v, checked) -> { if (!rendering) request(checked, false); });
        debugNote = text(debug, "Loading saved preference…", 14, MUTED, false);
        text(debug, "Records module timing events for up to 40 home gestures per capture. Clear the log or toggle off/on to start another capture. Errors remain available when debug is off.", 14, MUTED, false);
        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL); debug.addView(buttons);
        smallButton(buttons, "Copy log", this::copyLog);
        smallButton(buttons, "Share", this::shareLog);
        smallButton(buttons, "Clear", () -> request(null, true));
        logView = text(debug, "No report received yet.", 12, MUTED, false);
        logView.setTypeface(Typeface.MONOSPACE); logView.setTextIsSelectable(true);
        logView.setMaxHeight(dp(260)); logView.setVerticalScrollBarEnabled(true);
        logView.setMovementMethod(new android.text.method.ScrollingMovementMethod());

        LinearLayout help = card(body);
        text(help, "SETUP", 12, MUTED, true);
        text(help, "Enable this module in LSPosed and select System Launcher (com.android.launcher) only. Reboot after installing an update. Keep your preferred third-party launcher as the default home app.", 14, MUTED, false);
        text(help, "Debug changes apply without reboot when the launcher is connected. If status stays disconnected, check LSPosed scope and reboot. Disable the module and reboot to undo the fix.", 14, MUTED, false);
        setContentView(scroll);
        android.view.WindowInsetsController bars = getWindow().getInsetsController();
        if (bars != null) {
            int light = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            bars.setSystemBarsAppearance(light, light);
        }
    }
    @Override protected void onResume() {
        super.onResume(); resumed = true;
        getContentResolver().registerContentObserver(StatusProvider.REPORT, false, reports);
        request(null, false);
        main.postDelayed(refreshWhileVisible, 10000);
    }
    @Override protected void onPause() {
        resumed = false; getContentResolver().unregisterContentObserver(reports);
        main.removeCallbacksAndMessages(null); super.onPause();
    }
    @Override protected void onDestroy() { io.shutdownNow(); super.onDestroy(); }

    private void request(Boolean debug, boolean clear) {
        final String token = UUID.randomUUID().toString();
        request = token; waiting = true; render();
        Bundle controls = new Bundle(); controls.putString("request", token);
        if (debug != null) controls.putBoolean("debug", debug);
        if (clear) controls.putString("clear", UUID.randomUUID().toString());
        io.execute(() -> {
            try {
                getContentResolver().call(StatusProvider.URI, "control", null, controls);
                Bundle b = getContentResolver().call(StatusProvider.URI, "snapshot", null, null);
                accept(token, b);
            } catch (Exception e) { failed(token, e); }
        });
        main.postDelayed(() -> { if (resumed && request.equals(token)) { waiting = false; render(); } }, 4000);
    }
    private void readSnapshot() {
        final String token = request;
        io.execute(() -> {
            try { accept(token, getContentResolver().call(StatusProvider.URI, "snapshot", null, null)); }
            catch (Exception e) { failed(token, e); }
        });
    }
    private void accept(String token, Bundle b) {
        main.post(() -> {
            if (!resumed || !request.equals(token) || b == null) return;
            snapshot = b;
            rendering = true; debugSwitch.setChecked(b.getBoolean("desiredDebug"));
            debugSwitch.setEnabled(true); rendering = false;
            render();
        });
    }
    private void failed(String token, Exception e) {
        main.post(() -> {
            if (!resumed || !request.equals(token)) return;
            waiting = false; title.setText("Status unavailable"); detail.setText("Could not read module controls: " + e.getMessage());
        });
    }
    private void render() {
        if (title == null) return;
        String response = snapshot.getString("request", "");
        boolean fresh = !request.isEmpty() && request.equals(response);
        String version = snapshot.getString("version", "");
        String label = StatusState.title(request, response, version, snapshot.getString("state", ""), waiting);
        title.setText(label);
        title.setTextColor("Active".equals(label) ? Color.rgb(0, 116, 80) : INK);
        if (!fresh) detail.setText(waiting ? "Waiting for a fresh response from System Launcher…"
                : "No fresh response. Enable the module for System Launcher in LSPosed, then reboot. Any log below is from an earlier report.");
        else if (!RuntimeBridge.VERSION.equals(version)) detail.setText("Launcher is running module " + version + ". Reboot to load this update.");
        else detail.setText(snapshot.getString("message", "") + "\nConfirmed by launcher process " + snapshot.getInt("pid")
                + " · " + snapshot.getString("launcher", ""));
        boolean desired = snapshot.getBoolean("desiredDebug");
        boolean applied = snapshot.getBoolean("appliedDebug");
        debugNote.setText(fresh && RuntimeBridge.VERSION.equals(version) && desired == applied
                ? (applied ? "On · applied in launcher. Refresh after reproducing the delay." : "Off · applied in launcher.")
                : "Saved setting: " + (desired ? "On" : "Off") + " · waiting for launcher confirmation.");
        logs = snapshot.getString("logs", "");
        logView.setText(logs.isEmpty() ? "No captured events. Enable debug, reproduce the delay, then refresh." : logs);
    }
    private String reportText() {
        return "OOS Home Delay Fix " + RuntimeBridge.VERSION + "\n" + title.getText() + "\n" + detail.getText()
                + "\n" + installed + "\nDebug: " + debugNote.getText() + "\n\n" + logs;
    }
    private void copyLog() {
        ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("OOS Home Delay Fix", reportText()));
        Toast.makeText(this, "Diagnostic report copied", Toast.LENGTH_SHORT).show();
    }
    private void shareLog() {
        Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain");
        i.putExtra(Intent.EXTRA_SUBJECT, "OOS Home Delay Fix diagnostics");
        i.putExtra(Intent.EXTRA_TEXT, reportText()); startActivity(Intent.createChooser(i, "Share diagnostics"));
    }
    private LinearLayout column() { LinearLayout b = new LinearLayout(this); b.setOrientation(LinearLayout.VERTICAL); return b; }
    private LinearLayout card(LinearLayout parent) {
        LinearLayout b = column(); b.setPadding(dp(18), dp(16), dp(18), dp(12));
        GradientDrawable bg = new GradientDrawable(); bg.setColor(Color.WHITE); bg.setCornerRadius(dp(18)); b.setBackground(bg);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.topMargin = dp(16); parent.addView(b, p); return b;
    }
    private TextView text(LinearLayout parent, String text, int size, int color, boolean bold) {
        TextView v = new TextView(this); v.setText(text); v.setTextSize(size); v.setTextColor(color);
        if (bold) v.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        v.setPadding(0, 0, 0, dp(10)); v.setLineSpacing(dp(2), 1f); parent.addView(v); return v;
    }
    private void button(LinearLayout parent, String label, Runnable action) {
        Button b = new Button(this); b.setText(label); b.setAllCaps(false); b.setOnClickListener(v -> action.run()); parent.addView(b);
    }
    private void smallButton(LinearLayout parent, String label, Runnable action) {
        Button b = new Button(this); b.setText(label); b.setAllCaps(false); b.setTextSize(13);
        b.setMinWidth(0); b.setMinimumWidth(0); b.setPadding(dp(5), 0, dp(5), 0);
        b.setOnClickListener(v -> action.run()); parent.addView(b, new LinearLayout.LayoutParams(0, -2, 1));
    }
    private int dp(int n) { return (int) (n * getResources().getDisplayMetrics().density + 0.5f); }
}
