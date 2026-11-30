package io.github.nawa316.lazyzoom;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.Path;
import android.graphics.Point;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.PowerManager;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Service aksesibilitas: menyalakan layar, membuka Zoom, dan (kalau perlu)
 * menekan tombol Join / audio. Dipicu lewat broadcast dari Termux.
 *
 * Anti-loop:
 *  - kalau sudah di dalam rapat, JOIN langsung dibatalkan (tidak buka ulang)
 *  - JOIN baru membatalkan JOIN lama yang masih mengantre
 *  - JOIN diabaikan kalau baru dijalankan < 90 detik lalu
 *  - kalau sudah pernah masuk rapat di satu sesi, tidak akan menekan Join lagi
 */
public class LazyZoomService extends AccessibilityService {

    private static final String VIEW_LEAVE = "us.zoom.videomeetings:id/btnLeave";
    private static final String[] JOIN_TEXTS =
            {"Join", "Join Meeting", "Gabung", "Bergabung"};
    private static final String[] AUDIO_TEXTS = {
            "Call via Device Audio",
            "Join with Computer Audio",
            "Join Audio",
            "Call over Internet",
            "Call using Internet Audio",
            "Gabung Audio",
            "Gunakan audio perangkat",
            "Joinkan audio"
    };
    private static final long DEBOUNCE_MS = 90000L;

    private static LazyZoomService instance;

    private HandlerThread worker;
    private Handler handler;

    private final AtomicInteger token = new AtomicInteger();
    private volatile long lastJoinStart;

    static LazyZoomService get() {
        return instance;
    }

    static boolean isReady() {
        return instance != null;
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        worker = new HandlerThread("lazyzoom-worker");
        worker.start();
        handler = new Handler(worker.getLooper());
        App.log("aksesibilitas AKTIF");
    }

    @Override
    public void onDestroy() {
        App.log("aksesibilitas dimatikan");
        instance = null;
        if (worker != null) {
            worker.quitSafely();
        }
        super.onDestroy();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // tidak dipakai: kita hanya bertindak saat diminta
    }

    @Override
    public void onInterrupt() {
    }

    // ---------------------------------------------------------------- perintah

    /** Batalkan semua perintah yang mengantre / sedang berjalan. */
    void cancel(String alasan) {
        token.incrementAndGet();
        lastJoinStart = 0L;
        App.log("DIBATALKAN (" + alasan + "): antrean dikosongkan");
    }

    void joinSequence(final String url) {
        joinSequence(url, false, false);
    }

    void joinSequence(final String url, final boolean rekam, final boolean rekamAudio) {
        final String target = (url == null || url.isEmpty()) ? App.ZOOM_URL : url;

        long now = System.currentTimeMillis();
        if (now - lastJoinStart < DEBOUNCE_MS) {
            App.log("JOIN diabaikan: baru dijalankan " + ((now - lastJoinStart) / 1000)
                    + " detik lalu");
            return;
        }
        lastJoinStart = now;

        // JOIN baru membatalkan JOIN lama yang masih mengantre.
        final int my = token.incrementAndGet();

        submit(new Runnable() {
            @Override
            public void run() {
                try {
                    if (!valid(my)) {
                        return;
                    }
                    if (inMeeting()) {
                        App.log("JOIN dilewati: sudah berada di dalam rapat");
                        return;
                    }

                    App.log("JOIN mulai");
                    if (!wakeAndUnlock(my)) {
                        return;
                    }
                    lockLandscape();
                    if (!sleepChecked(my, 1200)) {
                        return;
                    }
                    if (!openZoom(my, target)) {
                        App.log("JOIN gagal: Zoom tidak bisa dibuka");
                        return;
                    }
                    if (!sleepChecked(my, 9000)) {
                        return;
                    }
                    dumpTree("layar-awal");

                    boolean pernahMasuk = inMeeting();
                    if (pernahMasuk) {
                        App.log("langsung masuk rapat (tanpa tekan Join)");
                    } else {
                        boolean joined = clickAny(JOIN_TEXTS, 15000, my);
                        App.log("tekan Join = " + joined);
                        if (!sleepChecked(my, 4000)) {
                            return;
                        }
                        pernahMasuk = inMeeting();
                    }

                    if (!pernahMasuk && valid(my)) {
                        dumpTree("belum-masuk");
                        boolean retry = clickAny(JOIN_TEXTS, 8000, my);
                        App.log("coba Join sekali lagi = " + retry);
                        if (!sleepChecked(my, 4000)) {
                            return;
                        }
                        pernahMasuk = inMeeting();
                    }

                    // Setelah pernah masuk, jangan pernah menekan Join lagi
                    // (supaya tidak join ulang kalau kamu keluar).
                    if (pernahMasuk) {
                        App.log("TERVERIFIKASI: berada di dalam rapat");
                        clickAny(AUDIO_TEXTS, 4000, my);
                        if (rekam) {
                            startProjection(rekamAudio);
                        }
                    } else {
                        App.log("PERINGATAN: belum terdeteksi di dalam rapat");
                    }

                    dumpTree("layar-akhir");
                    App.log("JOIN selesai");
                } catch (Throwable t) {
                    App.log("JOIN error: " + t);
                }
            }
        });
    }

    void clickSequence(final String text, final long timeoutMs) {
        final int my = token.incrementAndGet();
        submit(new Runnable() {
            @Override
            public void run() {
                App.log("CLICK mulai: '" + text + "'");
                boolean ok = clickAny(new String[]{text}, timeoutMs, my);
                App.log("CLICK hasil = " + ok);
            }
        });
    }

    void dumpSequence() {
        submit(new Runnable() {
            @Override
            public void run() {
                dumpTree("dump");
                App.log("inMeeting=" + inMeeting());
            }
        });
    }

    void wakeSequence() {
        final int my = token.incrementAndGet();
        submit(new Runnable() {
            @Override
            public void run() {
                wakeAndUnlock(my);
                App.log("WAKE selesai");
            }
        });
    }

    private boolean valid(int my) {
        return token.get() == my;
    }

    private void submit(Runnable r) {
        if (handler == null) {
            App.log("GAGAL: worker tidak siap (service belum tersambung)");
            return;
        }
        handler.post(r);
    }

    // ---------------------------------------------------------------- leave & rekam

    /** Keluar dari rapat: nyalakan layar, buka Zoom, tekan Keluar lalu konfirmasi. */
    void leaveSequence() {
        final int my = token.incrementAndGet();
        submit(new Runnable() {
            @Override
            public void run() {
                try {
                    App.log("LEAVE mulai");
                    wakeAndUnlock(my);
                    if (!inMeeting()) {
                        App.log("LEAVE: Zoom tidak di depan, mencoba membuka app Zoom");
                        launchZoomApp();
                        if (!sleepChecked(my, 3500)) {
                            return;
                        }
                    }
                    if (!inMeeting()) {
                        App.log("LEAVE: tidak berada di rapat (dilewati)");
                        return;
                    }
                    dumpTree("sebelum-leave");
                    boolean keluar = false;
                    for (int i = 0; i < 4 && valid(my); i++) {
                        keluar = clickById(VIEW_LEAVE, my);
                        if (keluar) {
                            break;
                        }
                        App.log("toolbar Zoom tersembunyi, ketuk layar (coba " + (i + 1) + ")");
                        tapScreenCenter();
                        if (!sleepChecked(my, 900)) {
                            return;
                        }
                    }
                    if (!keluar) {
                        keluar = clickAny(new String[]{"Keluar", "Leave"}, 3000, my);
                    }
                    App.log("tombol Keluar ditekan = " + keluar);
                    if (!sleepChecked(my, 1500)) {
                        return;
                    }
                    dumpTree("dialog-leave");
                    boolean ok = clickAny(new String[]{
                            "Keluar Rapat", "Leave Meeting", "Keluar dari Rapat",
                            "Keluar", "Leave"
                    }, 8000, my);
                    App.log("konfirmasi leave = " + ok);
                    sleepChecked(my, 2500);
                    boolean masih = inMeeting();
                    App.log("LEAVE selesai, inMeeting=" + masih);
                    unlockRotation();
                    if (masih) {
                        dumpTree("masih-di-rapat");
                    }
                } catch (Throwable t) {
                    App.log("LEAVE error: " + t);
                }
            }
        });
    }

    /** Tekan tombol berdasarkan teks (dipakai untuk dialog izin rekam layar). */
    void clickTexts(final String[] texts, final long timeout) {
        final int my = token.incrementAndGet();
        submit(new Runnable() {
            @Override
            public void run() {
                boolean ok = clickAny(texts, timeout, my);
                App.log("clickTexts hasil = " + ok);
            }
        });
    }

    private boolean clickById(String id, int my) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null || !valid(my)) {
            return false;
        }
        try {
            List<AccessibilityNodeInfo> ns = root.findAccessibilityNodeInfosByViewId(id);
            if (ns != null) {
                for (AccessibilityNodeInfo n : ns) {
                    if (onScreen(n)) {
                        return click(n);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /** Node harus benar-benar terlihat di layar (bukan jendela tersembunyi). */
    private boolean onScreen(AccessibilityNodeInfo n) {
        Rect r = new Rect();
        n.getBoundsInScreen(r);
        if (r.width() <= 0 || r.height() <= 0) {
            return false;
        }
        DisplayMetrics dm = getResources().getDisplayMetrics();
        return r.right > 0 && r.bottom > 0
                && r.left < dm.widthPixels && r.top < dm.heightPixels;
    }

    private void startProjection(boolean audio) {
        try {
            Intent i = new Intent(this, ProjectionActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            i.putExtra("audio", audio);
            startActivity(i);
            App.log("mulai rekam layar (audio=" + audio + ")");
        } catch (Throwable t) {
            App.log("gagal buka ProjectionActivity: " + t);
        }
    }

    // ---------------------------------------------------------------- buka Zoom

    /** Kunci orientasi ke landscape (butuh izin "Ubah pengaturan sistem"). */
    private void lockLandscape() {
        if (Build.VERSION.SDK_INT < 23) {
            return;
        }
        try {
            if (!Settings.System.canWrite(this)) {
                App.log("rotasi: izin 'Ubah pengaturan sistem' belum ada");
                return;
            }
            WindowManager wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
            Display d = wm.getDefaultDisplay();
            Point p = new Point();
            d.getRealSize(p);
            int rot = d.getRotation() / 90;
            int target = (p.x > p.y) ? rot : (rot + 1) % 4;
            Settings.System.putInt(getContentResolver(),
                    Settings.System.ACCELEROMETER_ROTATION, 0);
            Settings.System.putInt(getContentResolver(),
                    Settings.System.USER_ROTATION, target);
            App.log("rotasi dikunci landscape (user_rotation=" + target + ")");
        } catch (Throwable t) {
            App.log("rotasi error: " + t);
        }
    }

    private void unlockRotation() {
        if (Build.VERSION.SDK_INT < 23) {
            return;
        }
        try {
            if (Settings.System.canWrite(this)) {
                Settings.System.putInt(getContentResolver(),
                        Settings.System.ACCELEROMETER_ROTATION, 1);
                App.log("rotasi otomatis diaktifkan lagi");
            }
        } catch (Throwable ignored) {
        }
    }

    private void tapScreenCenter() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        tap(dm.widthPixels / 2, (int) (dm.heightPixels * 0.35f));
    }

    private void sleepQuiet(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ignored) {
        }
    }

    /** Bawa Zoom ke depan lagi (setelah dialog izin rekam selesai). */
    void bringZoomToFront(final long delayMs) {
        submit(new Runnable() {
            @Override
            public void run() {
                sleepQuiet(delayMs);
                launchZoomApp();
            }
        });
    }

    /** Mulai rekaman setelah Zoom kembali ke depan (jangan merekam app LazyZoom). */
    void startStagedRecording(final long delayMs) {
        submit(new Runnable() {
            @Override
            public void run() {
                sleepQuiet(delayMs);
                RecordService.startStaged(LazyZoomService.this);
            }
        });
    }

    private void launchZoomApp() {
        try {
            Intent li = getPackageManager().getLaunchIntentForPackage(App.ZOOM_PKG);
            if (li != null) {
                li.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(li);
                App.log("buka app Zoom (bukan deep link)");
            }
        } catch (Throwable t) {
            App.log("gagal buka app Zoom: " + t);
        }
    }

    private boolean openZoom(int my, String url) {
        if (inMeeting()) {
            App.log("sudah di rapat, tidak membuka ulang");
            return true;
        }
        String[] candidates = {url, App.ZOOM_URL, App.ZOOM_HTTPS};
        for (String u : candidates) {
            if (u == null || u.isEmpty() || !valid(my)) {
                continue;
            }
            try {
                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(u));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                startActivity(i);
                App.log("buka: " + u);
                return true;
            } catch (ActivityNotFoundException e) {
                App.log("tidak ada app untuk: " + u);
            } catch (Throwable t) {
                App.log("gagal buka " + u + ": " + t);
            }
        }
        try {
            Intent li = getPackageManager().getLaunchIntentForPackage(App.ZOOM_PKG);
            if (li != null) {
                li.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(li);
                App.log("buka app Zoom saja (tanpa meeting id)");
                return true;
            }
        } catch (Throwable t) {
            App.log("gagal buka app Zoom: " + t);
        }
        return false;
    }

    /** True kalau Zoom sedang di depan dan tombol "Keluar" ada. */
    private boolean inMeeting() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) {
            return false;
        }
        CharSequence pkg = root.getPackageName();
        if (pkg == null || !App.ZOOM_PKG.contentEquals(pkg)) {
            return false;
        }
        try {
            List<AccessibilityNodeInfo> leaves = root.findAccessibilityNodeInfosByViewId(VIEW_LEAVE);
            if (leaves != null && !leaves.isEmpty()) {
                return true;
            }
        } catch (Throwable ignored) {
        }
        return findBest(root, "Keluar") != null;
    }

    // ---------------------------------------------------------------- aksi

    private boolean sleepChecked(int my, long ms) {
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end) {
            if (!valid(my)) {
                App.log("urutan dihentikan (dibatalkan)");
                return false;
            }
            try {
                Thread.sleep(Math.min(400L, Math.max(1L, end - System.currentTimeMillis())));
            } catch (InterruptedException ignored) {
            }
        }
        return valid(my);
    }

    private boolean wakeAndUnlock(int my) {
        wakeScreen();
        if (!sleepChecked(my, 1500)) {
            return false;
        }
        swipeUnlock();
        return sleepChecked(my, 1200);
    }

    private void wakeScreen() {
        try {
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            if (pm == null) {
                return;
            }
            @SuppressWarnings("deprecation")
            PowerManager.WakeLock wl = pm.newWakeLock(
                    PowerManager.SCREEN_BRIGHT_WAKE_LOCK
                            | PowerManager.ACQUIRE_CAUSES_WAKEUP
                            | PowerManager.ON_AFTER_RELEASE,
                    "lazyzoom:wake");
            wl.acquire(60000L);
            App.log("layar dibangunkan (wake lock)");
        } catch (Throwable t) {
            App.log("wake error: " + t);
        }
    }

    private void swipeUnlock() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        float w = dm.widthPixels;
        float h = dm.heightPixels;
        Path p = new Path();
        p.moveTo(w / 2f, h * 0.86f);
        p.lineTo(w / 2f, h * 0.22f);
        boolean ok = tapPath(p, 200);
        App.log("geser unlock dikirim = " + ok);
    }

    private boolean tap(int x, int y) {
        Path p = new Path();
        p.moveTo(x, y);
        return tapPath(p, 60);
    }

    private boolean tapPath(Path p, long durationMs) {
        if (Build.VERSION.SDK_INT < 24) {
            return false;
        }
        try {
            GestureDescription.StrokeDescription stroke =
                    new GestureDescription.StrokeDescription(p, 0, durationMs);
            GestureDescription gd = new GestureDescription.Builder().addStroke(stroke).build();
            return dispatchGesture(gd, null, null);
        } catch (Throwable t) {
            App.log("gesture error: " + t);
            return false;
        }
    }

    // ---------------------------------------------------------------- pencarian node

    private boolean clickAny(String[] targets, long timeoutMs, int my) {
        long end = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < end && valid(my)) {
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root != null) {
                for (String target : targets) {
                    AccessibilityNodeInfo node = findBest(root, target);
                    if (node != null) {
                        App.log("ketemu '" + label(node) + "' untuk target '" + target
                                + "' clickable=" + node.isClickable() + " bounds=" + bounds(node));
                        if (click(node)) {
                            return true;
                        }
                    }
                }
            }
            try {
                Thread.sleep(900L);
            } catch (InterruptedException ignored) {
            }
        }
        if (valid(my)) {
            App.log("timeout, target tidak ketemu: " + join(targets));
        }
        return false;
    }

    private AccessibilityNodeInfo findBest(AccessibilityNodeInfo root, String target) {
        List<AccessibilityNodeInfo> all = new ArrayList<AccessibilityNodeInfo>();
        collect(root, all, 0);

        String t = target.toLowerCase(Locale.US).trim();
        AccessibilityNodeInfo best = null;
        int bestScore = 0;
        for (AccessibilityNodeInfo n : all) {
            if (!onScreen(n)) {
                continue;
            }
            String txt = label(n);
            if (txt == null || txt.isEmpty()) {
                continue;
            }
            String lower = txt.toLowerCase(Locale.US).trim();
            int score = 0;
            if (lower.equals(t)) {
                score = 3;
            } else if (lower.startsWith(t)) {
                score = 2;
            } else if (lower.contains(t)) {
                score = 1;
            }
            if (score == 0) {
                continue;
            }
            if (hasClickable(n)) {
                score += 2;
            }
            if (score > bestScore) {
                bestScore = score;
                best = n;
            }
        }
        return best;
    }

    private void collect(AccessibilityNodeInfo n, List<AccessibilityNodeInfo> out, int depth) {
        if (n == null || depth > 40 || out.size() > 500) {
            return;
        }
        out.add(n);
        for (int i = 0; i < n.getChildCount(); i++) {
            collect(n.getChild(i), out, depth + 1);
        }
    }

    private boolean hasClickable(AccessibilityNodeInfo n) {
        AccessibilityNodeInfo c = n;
        int guard = 0;
        while (c != null && guard++ < 15) {
            if (c.isClickable()) {
                return true;
            }
            c = c.getParent();
        }
        return false;
    }

    private boolean click(AccessibilityNodeInfo n) {
        AccessibilityNodeInfo c = n;
        int guard = 0;
        while (c != null && guard++ < 15) {
            if (c.isClickable() && c.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                App.log("ACTION_CLICK berhasil");
                return true;
            }
            c = c.getParent();
        }
        Rect r = new Rect();
        n.getBoundsInScreen(r);
        if (r.width() > 4 && r.height() > 4) {
            boolean ok = tap(r.centerX(), r.centerY());
            App.log("tap(" + r.centerX() + "," + r.centerY() + ") = " + ok);
            return ok;
        }
        return false;
    }

    // ---------------------------------------------------------------- dump untuk debug

    void dumpTree(String tag) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) {
            App.log("DUMP[" + tag + "] root=null (layar mati / bukan app biasa)");
            return;
        }
        List<AccessibilityNodeInfo> all = new ArrayList<AccessibilityNodeInfo>();
        collect(root, all, 0);
        App.log("DUMP[" + tag + "] pkg=" + root.getPackageName() + " " + all.size() + " node");
        for (AccessibilityNodeInfo n : all) {
            App.log("  " + n.getClassName()
                    + " text='" + str(n.getText()) + "'"
                    + " desc='" + str(n.getContentDescription()) + "'"
                    + " id='" + n.getViewIdResourceName() + "'"
                    + " click=" + n.isClickable()
                    + " bounds=" + bounds(n));
        }
    }

    private static String str(CharSequence cs) {
        return cs == null ? "" : cs.toString().replace('\n', ' ');
    }

    private static String label(AccessibilityNodeInfo n) {
        if (n == null) {
            return null;
        }
        String t = n.getText() == null ? "" : n.getText().toString();
        if (t.isEmpty() && n.getContentDescription() != null) {
            t = n.getContentDescription().toString();
        }
        return t;
    }

    private static String bounds(AccessibilityNodeInfo n) {
        Rect r = new Rect();
        n.getBoundsInScreen(r);
        return "[" + r.left + "," + r.top + "][" + r.right + "," + r.bottom + "]";
    }

    private static String join(String[] a) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < a.length; i++) {
            if (i > 0) {
                sb.append(" | ");
            }
            sb.append(a[i]);
        }
        return sb.toString();
    }
}
