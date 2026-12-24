package dev.hifiphile.ooshomedelayfix;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import android.os.Process;
import android.os.SystemClock;

/** Small app/launcher bridge. All call operations enforce Binder caller identity. */
public final class StatusProvider extends ContentProvider {
    static final String AUTHORITY = "dev.hifiphile.ooshomedelayfix.status";
    static final Uri URI = Uri.parse("content://" + AUTHORITY);
    static final Uri COMMAND = Uri.withAppendedPath(URI, "command");
    static final Uri REPORT = Uri.withAppendedPath(URI, "report");
    private SharedPreferences prefs;
    private Bundle lastReport = new Bundle();
    @Override public boolean onCreate() {
        prefs = getContext().getSharedPreferences("controls", 0);
        return true;
    }
    @Override public synchronized Bundle call(String method, String arg, Bundle extras) {
        boolean self = Binder.getCallingUid() == Process.myUid();
        boolean launcher = false;
        String[] packages = getContext().getPackageManager().getPackagesForUid(Binder.getCallingUid());
        if (packages != null) for (String p : packages) if ("com.android.launcher".equals(p)) launcher = true;
        if (!self && !launcher) throw new SecurityException("Caller is not the module or launcher UID");
        if ("control".equals(method)) {
            if (!self) throw new SecurityException("Only module UI can change controls");
            SharedPreferences.Editor edit = prefs.edit();
            if (extras != null) {
                if (extras.containsKey("debug")) edit.putBoolean("debug", extras.getBoolean("debug"));
                if (extras.containsKey("clear")) edit.putString("clear", extras.getString("clear", ""));
                edit.putString("request", extras.getString("request", ""));
            }
            if (!edit.commit()) throw new IllegalStateException("Could not save controls");
            getContext().getContentResolver().notifyChange(COMMAND, null);
            return controls();
        }
        if ("controls".equals(method)) return controls();
        if ("report".equals(method)) {
            if (!launcher) throw new SecurityException("Only launcher can report hook status");
            Bundle clean = new Bundle();
            for (String key : new String[]{"request", "state", "message", "version", "launcher", "session", "logs"}) {
                String value = extras == null ? "" : extras.getString(key, "");
                if (value == null) value = "";
                clean.putString(key, value.substring(0, Math.min(value.length(), key.equals("logs") ? 60000 : 1500)));
            }
            clean.putBoolean("appliedDebug", extras != null && extras.getBoolean("appliedDebug"));
            clean.putInt("pid", Binder.getCallingPid());
            clean.putLong("received", SystemClock.elapsedRealtime());
            lastReport = clean;
            getContext().getContentResolver().notifyChange(REPORT, null);
            return Bundle.EMPTY;
        }
        if ("snapshot".equals(method)) {
            if (!self) throw new SecurityException("Only module UI can read reports");
            Bundle b = new Bundle(lastReport);
            b.putBoolean("desiredDebug", prefs.getBoolean("debug", false));
            return b;
        }
        throw new IllegalArgumentException("Unknown operation");
    }
    private Bundle controls() {
        Bundle b = new Bundle();
        b.putBoolean("debug", prefs.getBoolean("debug", false));
        b.putString("clear", prefs.getString("clear", ""));
        b.putString("request", prefs.getString("request", ""));
        return b;
    }
    // No generic table, file, or write access is exposed by this provider.
    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { throw new UnsupportedOperationException(); }
    @Override public String getType(Uri u) { return null; }
    @Override public Uri insert(Uri u, ContentValues v) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri u, String s, String[] a) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { throw new UnsupportedOperationException(); }
}
