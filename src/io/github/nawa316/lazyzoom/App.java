package io.github.nawa316.lazyzoom;

import android.app.Application;
import android.content.Context;
import android.util.Log;

import java.io.File;
import java.io.FileWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Konteks global + logger ke file yang bisa dibaca Termux. */
public class App extends Application {

    public static final String TAG = "LazyZoom";

    /** Zoom Kajian MMI (ID 962 5945 3096). Skema `zoomus://` = yang didukung Zoom tablet ini. */
    public static final String ZOOM_URL = "zoomus://zoom.us/join?confno=96259453096&uname=Kajian%20MMI";
    /** Cadangan kalau skema gagal. */
    public static final String ZOOM_HTTPS = "https://its-ac-id.zoom.us/j/96259453096";
    public static final String ZOOM_PKG = "us.zoom.videomeetings";

    static Context ctx;

    @Override
    public void onCreate() {
        super.onCreate();
        ctx = this;
    }

    public static synchronized void log(String msg) {
        String line = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date())
                + " " + msg;
        Log.i(TAG, line);
        if (ctx == null) {
            return;
        }
        File dir = ctx.getExternalFilesDir(null);
        if (dir == null) {
            return;
        }
        File f = new File(dir, "lazyzoom.log");
        try {
            if (f.length() > 400000L) {
                File old = new File(dir, "lazyzoom.old.log");
                if (old.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    old.delete();
                }
                //noinspection ResultOfMethodCallIgnored
                f.renameTo(old);
            }
            FileWriter w = new FileWriter(f, true);
            w.write(line + "\n");
            w.close();
        } catch (Throwable ignored) {
            // logging tidak boleh mengganggu kerja utama
        }
    }

    public static String logPath() {
        if (ctx == null) {
            return "-";
        }
        File dir = ctx.getExternalFilesDir(null);
        return dir == null ? "-" : new File(dir, "lazyzoom.log").getAbsolutePath();
    }

    /** "30-11 03:30" untuk log. */
    public static String timeText(long ms) {
        return new SimpleDateFormat("dd-MM HH:mm", Locale.US).format(new Date(ms));
    }
}
