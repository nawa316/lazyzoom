package io.github.nawa316.lazyzoom;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Setelah tablet reboot: pasang ulang semua alarm jadwal. */
public class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        App.log("BOOT: pasang ulang jadwal");
        try {
            Scheduler.rescheduleAll(context);
        } catch (Throwable t) {
            App.log("BOOT error: " + t);
        }
    }
}
