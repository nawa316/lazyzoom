package io.github.nawa316.lazyzoom;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Menerima perintah dari Termux: am broadcast ... */
public class CommandReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (action == null) {
            return;
        }

        String url = intent.getStringExtra("url");
        if (url == null) {
            url = intent.getDataString();
        }
        String text = intent.getStringExtra("text");
        long timeout = intent.getLongExtra("timeout", 20000L);

        App.log("perintah: " + action + (text != null ? " text='" + text + "'" : "")
                + (url != null ? " url=" + url : ""));

        LazyZoomService service = LazyZoomService.get();
        if (service == null) {
            App.log("BATAL: aksesibilitas belum aktif. Buka LazyZoom > aktifkan aksesibilitas.");
            return;
        }

        if ("io.github.nawa316.lazyzoom.JOIN".equals(action)) {
            service.joinSequence(url);
        } else if ("io.github.nawa316.lazyzoom.CANCEL".equals(action)) {
            service.cancel("dari Termux");
        } else if ("io.github.nawa316.lazyzoom.CLICK".equals(action)) {
            if (text == null || text.isEmpty()) {
                App.log("BATAL: extra 'text' kosong");
                return;
            }
            service.clickSequence(text, timeout);
        } else if ("io.github.nawa316.lazyzoom.WAKE".equals(action)) {
            service.wakeSequence();
        } else if ("io.github.nawa316.lazyzoom.DUMP".equals(action)) {
            service.dumpSequence();
        }
    }
}
