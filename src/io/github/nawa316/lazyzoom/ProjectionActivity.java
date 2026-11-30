package io.github.nawa316.lazyzoom;

import android.app.Activity;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.os.Bundle;

/** Aktivitas transparan: minta izin rekam layar, lalu serahkan ke RecordService. */
public class ProjectionActivity extends Activity {

    private static final int REQ = 71;
    private boolean audio;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        audio = getIntent().getBooleanExtra("audio", false);
        try {
            MediaProjectionManager mpm = (MediaProjectionManager)
                    getSystemService(MEDIA_PROJECTION_SERVICE);
            startActivityForResult(mpm.createScreenCaptureIntent(), REQ);
            App.log("izin rekam layar diminta (audio=" + audio + ")");

            // Tekan "Mulai sekarang"/"Start now" otomatis lewat aksesibilitas.
            LazyZoomService s = LazyZoomService.get();
            if (s != null) {
                s.clickTexts(new String[]{
                        "Start now", "Mulai sekarang", "Mulai merekam", "Start",
                        "Allow", "Izinkan", "OK"
                }, 15000);
            }
        } catch (Throwable t) {
            App.log("gagal minta izin rekam: " + t);
            finish();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode != REQ) {
            super.onActivityResult(requestCode, resultCode, data);
            return;
        }
        if (resultCode == RESULT_OK && data != null) {
            App.log("izin rekam layar disetujui");
            RecordService.stage(resultCode, data, audio);
            LazyZoomService s = LazyZoomService.get();
            finish();
            if (s != null) {
                // Kembalikan Zoom ke depan dulu, baru mulai merekam.
                s.bringZoomToFront(300);
                s.startStagedRecording(2500);
            } else {
                RecordService.startStaged(getApplicationContext());
            }
            return;
        }
        App.log("izin rekam layar DITOLAK, rekaman batal");
        finish();
    }
}
