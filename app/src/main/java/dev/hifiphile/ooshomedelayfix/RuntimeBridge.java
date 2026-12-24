package dev.hifiphile.ooshomedelayfix;

import android.content.Context;
import android.database.ContentObserver;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.util.Log;
import java.util.UUID;

/** Provider IPC stays on a worker, never in animation callbacks. */
final class RuntimeBridge {
    static final String VERSION = "0.10.5-coloros17";
    private static final LogBuffer LOG = new LogBuffer();
    private static final String SESSION = UUID.randomUUID().toString();
    private static volatile String state = "CHECKING", message = "Checking launcher compatibility…", launcher = "Unknown";
    private static Handler worker;
    private static Context context;
    private static String clear = "";
    private static boolean warned, observing, retryQueued;
    private static volatile String compatibility = "";
    static void start(Context ctx) {
        context = ctx;
        HandlerThread thread = new HandlerThread("OOSHomeStatus");
        thread.start(); worker = new Handler(thread.getLooper());
        worker.post(RuntimeBridge::connect);
    }
    private static void connect() {
        try {
            if (!observing) {
                context.getContentResolver().registerContentObserver(StatusProvider.COMMAND, false,
                        new ContentObserver(worker) { @Override public void onChange(boolean self) { sync(); } });
                observing = true;
            }
            sync();
        } catch (Throwable e) { warn(e); retry(); }
    }
    private static void retry() {
        if (retryQueued) return;
        retryQueued = true;
        // Only retries unavailable status IPC (e.g. locked-user startup). Never ends a gesture.
        worker.postDelayed(() -> { retryQueued = false; connect(); }, 5000);
    }

    static void launcher(String info) { launcher = info; }
    static void status(String text) {
        record(text);
        boolean publish = true;
        if (text.startsWith("ACTIVE:")) { state = "ACTIVE"; message = "Home gesture hooks installed"; }
        else if (text.startsWith("INACTIVE:") || text.startsWith("SKIP:")) { state = "INACTIVE"; message = text; }
        else if (text.startsWith("HOOK_ERROR")) { state = "WARNING"; message = text; }
        else if (text.startsWith("SERIES_VERSION_OK")) { compatibility = "16.6.x version match; fixed bindings."; }
        else if (text.startsWith("COS17_VERSION_OK")) { compatibility = "ColorOS 17: exact supported version match; fixed bindings."; }
        else publish = false;
        Handler w = worker;
        if (publish && w != null) w.post(RuntimeBridge::sync);
    }
    static void record(String text) { LOG.add("+" + SystemClock.elapsedRealtime() + "ms " + text); }
    private static void sync() {
        try {
            Bundle controls = context.getContentResolver().call(StatusProvider.URI, "controls", null, null);
            if (controls == null) throw new IllegalStateException("No controls response");
            String nextClear = controls.getString("clear", "");
            boolean reset = !nextClear.equals(clear);
            if (reset) { clear = nextClear; LOG.clear(); }
            HookEntry.setDebug(controls.getBoolean("debug", false), reset);
            Bundle report = new Bundle();
            report.putString("request", controls.getString("request", ""));
            report.putString("state", state); report.putString("message", message + (compatibility.isEmpty() ? "" : "\n" + compatibility));
            report.putString("version", VERSION); report.putString("launcher", launcher);
            report.putString("session", SESSION); report.putString("logs", LOG.text());
            report.putBoolean("appliedDebug", HookEntry.debugEnabled());
            context.getContentResolver().call(StatusProvider.URI, "report", null, report);
        } catch (Throwable e) { warn(e); retry(); }
    }
    private static void warn(Throwable e) {
        if (!warned) { warned = true; Log.w("OOSHomeDelayFix", "Status bridge unavailable: " + e); }
    }
}
