package io.github.nawa316.lazyzoom;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Point;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.MediaRecorder;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Environment;
import android.os.IBinder;
import android.os.PowerManager;
import android.view.Display;
import android.view.Surface;
import android.view.WindowManager;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Merekam layar (MediaProjection) ke Movies/LazyZoom. */
public class RecordService extends Service {

    static final String ACTION_START = "io.github.nawa316.lazyzoom.REC_START";
    static final String ACTION_STOP = "io.github.nawa316.lazyzoom.REC_STOP";

    private static volatile boolean recording;

    // Hasil izin MediaProjection dioper lewat static: prosesnya sama,
    // jadi tidak perlu diparcel (sebelumnya hilang saat lewat startService).
    private static int pendingCode;
    private static Intent pendingData;
    private static boolean pendingAudio;

    private MediaRecorder recorder;
    private MediaProjection projection;
    private VirtualDisplay display;
    private PowerManager.WakeLock wakeLock;
    private String path;

    public static boolean isRecording() {
        return recording;
    }

    /** Simpan hasil izin dulu; rekaman dimulai belakangan (setelah Zoom kembali ke depan). */
    public static void stage(int resultCode, Intent data, boolean audio) {
        pendingCode = resultCode;
        pendingData = data;
        pendingAudio = audio;
        App.log("rekam: izin disimpan code=" + resultCode + " data=" + (data != null)
                + " audio=" + audio);
    }

    public static void startStaged(Context c) {
        if (pendingData == null) {
            App.log("rekam: tidak ada izin tersimpan, batal");
            return;
        }
        try {
            c.startService(new Intent(c, RecordService.class).setAction(ACTION_START));
        } catch (Throwable t) {
            App.log("gagal start RecordService: " + t);
        }
    }

    public static void stop(Context c) {
        try {
            c.startService(new Intent(c, RecordService.class).setAction(ACTION_STOP));
        } catch (Throwable t) {
            App.log("gagal stop RecordService: " + t);
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            stopRecording();
            return START_NOT_STICKY;
        }
        if (ACTION_START.equals(action)) {
            startForeground(4711, buildNotification("Menyiapkan rekaman..."));
            startRecording();
        }
        return START_NOT_STICKY;
    }

    private boolean hasAudioPermission() {
        if (Build.VERSION.SDK_INT < 23) {
            return true;
        }
        return checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void startRecording() {
        if (recording) {
            App.log("rekaman sudah berjalan, abaikan start");
            return;
        }
        int code = pendingCode;
        Intent data = pendingData;
        boolean audio = pendingAudio && hasAudioPermission();
        if (pendingAudio && !audio) {
            App.log("izin mikrofon belum ada -> rekam video saja");
        }
        App.log("REKAM siap: code=" + code + " data=" + (data != null) + " audio=" + audio);
        if (code == 0 || data == null) {
            App.log("rekam gagal: izin layar tidak ada (code=" + code + ")");
            stopRecording();
            return;
        }
        try {
            MediaProjectionManager mpm =
                    (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
            projection = mpm.getMediaProjection(code, data);
            if (projection == null) {
                App.log("rekam gagal: projection null (izin sudah dipakai?)");
                stopRecording();
                return;
            }
            projection.registerCallback(new MediaProjection.Callback() {
                @Override
                public void onStop() {
                    App.log("projection dihentikan sistem");
                    stopRecording();
                }
            }, null);

            WindowManager wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
            Display d = wm.getDefaultDisplay();
            Point size = new Point();
            d.getRealSize(size);
            int w = (size.x & ~1);
            int h = (size.y & ~1);
            int dpi = getResources().getDisplayMetrics().densityDpi;

            File dir = new File(Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_MOVIES), "LazyZoom");
            if (!dir.exists() && !dir.mkdirs()) {
                App.log("rekam gagal: tidak bisa buat folder " + dir);
                stopRecording();
                return;
            }
            String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
            path = new File(dir, "LazyZoom_" + stamp + ".mp4").getAbsolutePath();

            if (!prepare(audio, w, h, d.getRotation())) {
                App.log("rekam gagal saat prepare (audio=" + audio + ")");
                if (audio) {
                    App.log("coba ulang tanpa audio");
                    if (!prepare(false, w, h, d.getRotation())) {
                        App.log("rekam gagal total");
                        stopRecording();
                        return;
                    }
                    audio = false;
                } else {
                    stopRecording();
                    return;
                }
            }

            Surface surface = recorder.getSurface();
            display = projection.createVirtualDisplay("lazyzoom",
                    w, h, dpi,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                    surface, null, null);
            recorder.start();
            recording = true;

            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            if (pm != null) {
                @SuppressWarnings("deprecation")
                PowerManager.WakeLock wl = pm.newWakeLock(
                        PowerManager.SCREEN_DIM_WAKE_LOCK | PowerManager.ON_AFTER_RELEASE,
                        "lazyzoom:rec");
                wl.acquire();
                wakeLock = wl;
            }

            updateNotification("Merekam: " + new File(path).getName());
            App.log("REKAM mulai: " + path + " (" + w + "x" + h + ", audio=" + audio + ")");
        } catch (Throwable t) {
            App.log("REKAM error: " + t);
            stopRecording();
        }
    }

    /** Urutan setelan MediaRecorder harus benar, kalau tidak prepare() gagal. */
    private boolean prepare(boolean audio, int w, int h, int rotation) {
        try {
            if (recorder != null) {
                try {
                    recorder.reset();
                    recorder.release();
                } catch (Throwable ignored) {
                }
            }
            recorder = new MediaRecorder();
            if (audio) {
                recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            }
            recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE);
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            if (audio) {
                recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
                recorder.setAudioEncodingBitRate(96000);
                recorder.setAudioSamplingRate(44100);
                recorder.setAudioChannels(1);
            }
            recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
            recorder.setVideoSize(w, h);
            recorder.setVideoFrameRate(12);
            recorder.setVideoEncodingBitRate(2000000);
            // Jangan pakai rotation hint: buffer sudah sesuai tampilan layar.
            // Hint tambahan membuat video ikut berputar (portrait padahal landscape).
            recorder.setOrientationHint(0);
            recorder.setOutputFile(path);
            recorder.prepare();
            return true;
        } catch (Throwable t) {
            App.log("prepare error: " + t);
            return false;
        }
    }

    private void stopRecording() {
        recording = false;
        pendingCode = 0;
        pendingData = null;
        try {
            if (recorder != null) {
                recorder.stop();
            }
        } catch (Throwable t) {
            App.log("stop recorder: " + t);
        }
        try {
            if (recorder != null) {
                recorder.reset();
                recorder.release();
            }
        } catch (Throwable ignored) {
        }
        recorder = null;
        try {
            if (display != null) {
                display.release();
            }
        } catch (Throwable ignored) {
        }
        display = null;
        try {
            if (projection != null) {
                projection.stop();
            }
        } catch (Throwable ignored) {
        }
        projection = null;
        try {
            if (wakeLock != null) {
                wakeLock.release();
            }
        } catch (Throwable ignored) {
        }
        wakeLock = null;
        if (path != null) {
            App.log("REKAM selesai: " + path);
            try {
                sendBroadcast(new Intent(Intent.ACTION_MEDIA_SCANNER_SCAN_FILE,
                        android.net.Uri.fromFile(new File(path))));
            } catch (Throwable ignored) {
            }
        }
        path = null;
        if (Build.VERSION.SDK_INT >= 24) {
            stopForeground(STOP_FOREGROUND_REMOVE);
        } else {
            //noinspection deprecation
            stopForeground(true);
        }
        stopSelf();
    }

    @Override
    public void onDestroy() {
        if (recording) {
            stopRecording();
        }
        super.onDestroy();
    }

    // ------------------------------------------------------------- notifikasi

    private Notification buildNotification(String text) {
        Notification.Builder b = new Notification.Builder(this);
        return b.setSmallIcon(android.R.drawable.presence_video_online)
                .setContentTitle("LazyZoom")
                .setContentText(text)
                .setOngoing(true)
                .build();
    }

    private void updateNotification(String text) {
        try {
            NotificationManager nm =
                    (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                nm.notify(4711, buildNotification(text));
            }
        } catch (Throwable ignored) {
        }
    }
}
