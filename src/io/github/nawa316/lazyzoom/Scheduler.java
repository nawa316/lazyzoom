package io.github.nawa316.lazyzoom;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.util.Calendar;
import java.util.List;

/** Penjadwal berbasis AlarmManager (exact), tetap jalan walau app ditutup. */
public class Scheduler {

    public static final String ACTION_JOIN = "io.github.nawa316.lazyzoom.ALARM_JOIN";
    public static final String ACTION_LEAVE = "io.github.nawa316.lazyzoom.ALARM_LEAVE";
    public static final String EXTRA_ID = "sid";
    public static final String EXTRA_RECORD = "record";
    public static final String EXTRA_RECORD_AUDIO = "record_audio";

    private static final int REQ_JOIN = 1;
    private static final int REQ_LEAVE = 2;

    public static void rescheduleAll(Context c) {
        cancelAll(c);
        for (Schedule s : ScheduleStore.load(c)) {
            if (!s.enabled) {
                continue;
            }
            scheduleJoin(c, s);
            scheduleLeave(c, s);
        }
    }

    public static void cancelAll(Context c) {
        for (Schedule s : ScheduleStore.load(c)) {
            cancel(c, s, REQ_JOIN, ACTION_JOIN);
            cancel(c, s, REQ_LEAVE, ACTION_LEAVE);
        }
    }

    private static void cancel(Context c, Schedule s, int type, String action) {
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            if (am != null) {
                am.cancel(pending(c, s, type, action));
            }
        } catch (Throwable ignored) {
        }
    }

    public static long scheduleJoin(Context c, Schedule s) {
        long at = nextTime(s.joinMin, s.daysMask);
        if (at > 0) {
            set(c, s, REQ_JOIN, at, ACTION_JOIN, s.record, s.recordAudio);
        } else {
            App.log("jadwal '" + s.label + "': tidak ada hari yang cocok untuk join");
        }
        return at;
    }

    public static long scheduleLeave(Context c, Schedule s) {
        if (s.leaveMin < 0) {
            return -1;
        }
        long at = nextTime(s.leaveMin, s.daysMask);
        if (at > 0) {
            set(c, s, REQ_LEAVE, at, ACTION_LEAVE, false, false);
        }
        return at;
    }

    private static void set(Context c, Schedule s, int type, long at, String action,
                            boolean record, boolean recordAudio) {
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            if (am == null) {
                return;
            }
            PendingIntent pi = pending(c, s, type, action);
            Intent i = new Intent(c, AlarmReceiver.class).setAction(action)
                    .putExtra(EXTRA_ID, s.id)
                    .putExtra(EXTRA_RECORD, record)
                    .putExtra(EXTRA_RECORD_AUDIO, recordAudio);
            // PendingIntent baru berisi extras (request code sama -> menimpa yang lama).
            pi = PendingIntent.getBroadcast(c, reqCode(s, type), i,
                    PendingIntent.FLAG_UPDATE_CURRENT);
            if (Build.VERSION.SDK_INT >= 23) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            } else {
                am.setExact(AlarmManager.RTC_WAKEUP, at, pi);
            }
            App.log("jadwal '" + s.label + "' " + (type == REQ_JOIN ? "join" : "leave")
                    + " -> " + App.timeText(at));
        } catch (Throwable t) {
            App.log("gagal set alarm: " + t);
        }
    }

    private static PendingIntent pending(Context c, Schedule s, int type, String action) {
        Intent i = new Intent(c, AlarmReceiver.class).setAction(action)
                .putExtra(EXTRA_ID, s.id);
        return PendingIntent.getBroadcast(c, reqCode(s, type), i,
                PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private static int reqCode(Schedule s, int type) {
        return (int) ((s.id % 100000L) * 4L + type);
    }

    /** Waktu berikutnya untuk jam tertentu pada hari yang dipilih. */
    public static long nextTime(int minOfDay, int daysMask) {
        Calendar now = Calendar.getInstance();
        for (int i = 0; i < 9; i++) {
            Calendar c = (Calendar) now.clone();
            c.add(Calendar.DAY_OF_YEAR, i);
            c.set(Calendar.HOUR_OF_DAY, minOfDay / 60);
            c.set(Calendar.MINUTE, minOfDay % 60);
            c.set(Calendar.SECOND, 0);
            c.set(Calendar.MILLISECOND, 0);
            if (c.getTimeInMillis() <= now.getTimeInMillis() + 2000L) {
                continue;
            }
            int bit = Schedule.bitForDayOfWeek(c.get(Calendar.DAY_OF_WEEK));
            if ((daysMask & (1 << bit)) != 0) {
                return c.getTimeInMillis();
            }
        }
        return -1;
    }
}
