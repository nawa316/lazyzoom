package io.github.nawa316.lazyzoom;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Dijalankan AlarmManager saat jam join / leave tiba. */
public class AlarmReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(final Context context, Intent intent) {
        final String action = intent.getAction();
        if (action == null) {
            return;
        }
        final long sid = intent.getLongExtra(Scheduler.EXTRA_ID, -1L);
        final Schedule s = ScheduleStore.find(context, sid);
        App.log("ALARM " + action + " sid=" + sid + (s == null ? " (jadwal tidak ada)" : " '" + s.label + "'"));

        if (Scheduler.ACTION_JOIN.equals(action)) {
            final String url = s == null ? App.ZOOM_URL : s.url;
            final boolean record = s != null && s.record;
            final boolean audio = s != null && s.recordAudio;

            // Jadwalkan pertemuan berikutnya lebih dulu, supaya tetap jalan
            // walau proses ini mati setelahnya.
            if (s != null) {
                Scheduler.scheduleJoin(context, s);
            }

            LazyZoomService service = LazyZoomService.get();
            if (service == null) {
                App.log("GAGAL: aksesibilitas mati, tidak bisa join otomatis");
                return;
            }
            service.joinSequence(url, record, audio);
            return;
        }

        if (Scheduler.ACTION_LEAVE.equals(action)) {
            if (s != null) {
                Scheduler.scheduleLeave(context, s);
            }
            RecordService.stop(context);
            LazyZoomService service = LazyZoomService.get();
            if (service == null) {
                App.log("GAGAL: aksesibilitas mati, tidak bisa keluar otomatis");
                return;
            }
            service.leaveSequence();
        }
    }
}
