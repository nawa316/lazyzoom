package io.github.nawa316.lazyzoom;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.TimePicker;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/** Layar utama: daftar jadwal, tambah/ubah/hapus, tes, dan status. */
public class MainActivity extends Activity {

    private static final int REQ_PERM = 91;

    private LinearLayout listBox;
    private TextView status;
    private TextView footer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buildUi();
        requestPerms();
        Scheduler.rescheduleAll(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    // ---------------------------------------------------------------- UI dasar

    private void buildUi() {
        int pad = dp(16);
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("LazyZoom");
        title.setTextSize(24f);
        root.addView(title);

        status = new TextView(this);
        status.setTextSize(14f);
        status.setPadding(0, dp(6), 0, dp(10));
        root.addView(status);

        Button acc = new Button(this);
        acc.setText("Buka pengaturan aksesibilitas");
        acc.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            }
        });
        root.addView(acc);

        final Button rot = new Button(this);
        rot.setText("Izin ubah pengaturan (kunci landscape)");
        rot.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                        Uri.parse("package:" + getPackageName())));
            }
        });
        root.addView(rot);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);

        Button test = new Button(this);
        test.setText("Tes jadwal");
        test.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                List<Schedule> list = ScheduleStore.load(MainActivity.this);
                if (list.isEmpty()) {
                    toast("Belum ada jadwal. Tambah dulu.");
                    return;
                }
                runSchedule(list.get(0));
            }
        });
        actions.addView(test, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button stop = new Button(this);
        stop.setText("Stop");
        stop.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                LazyZoomService s = LazyZoomService.get();
                if (s != null) {
                    s.cancel("tombol Stop");
                }
                RecordService.stop(MainActivity.this);
                toast("Dibatalkan. Rekaman dihentikan.");
            }
        });
        actions.addView(stop, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(actions);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setPadding(0, dp(16), 0, dp(6));
        TextView h = new TextView(this);
        h.setText("Jadwal");
        h.setTextSize(18f);
        header.addView(h, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button add = new Button(this);
        add.setText("+ Tambah");
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showEditor(null);
            }
        });
        header.addView(add);
        root.addView(header);

        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(listBox);

        footer = new TextView(this);
        footer.setTextSize(11f);
        footer.setTextColor(Color.DKGRAY);
        footer.setPadding(0, dp(16), 0, 0);
        root.addView(footer);

        scroll.addView(root);
        setContentView(scroll);
    }

    private void refresh() {
        boolean ready = LazyZoomService.isReady();
        boolean storage = hasPerm(Manifest.permission.WRITE_EXTERNAL_STORAGE);
        StringBuilder sb = new StringBuilder();
        sb.append("Aksesibilitas: ").append(ready ? "AKTIF" : "BELUM AKTIF");
        sb.append("\nIzin penyimpanan: ").append(storage ? "ada" : "belum");
        sb.append("\nIzin rotasi (WRITE_SETTINGS): ").append(canWriteSettings() ? "ada" : "belum");
        sb.append("\nRekaman 768x1024 -> landscape: ").append(canWriteSettings()
                ? "otomatis dikunci" : "butuh izin rotasi");
        sb.append("\nRekaman: ").append(RecordService.isRecording() ? "sedang merekam" : "idle");
        status.setText(sb.toString());
        status.setTextColor(ready ? Color.parseColor("#1B5E20") : Color.parseColor("#B71C1C"));

        listBox.removeAllViews();
        List<Schedule> list = ScheduleStore.load(this);
        if (list.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("Belum ada jadwal. Tekan \"+ Tambah\".");
            empty.setPadding(0, dp(8), 0, dp(8));
            listBox.addView(empty);
        }
        for (final Schedule s : list) {
            listBox.addView(scheduleRow(s));
        }

        footer.setText("Rekaman disimpan di Movies/LazyZoom\nLog: " + App.logPath());
    }

    private View scheduleRow(final Schedule s) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(10), dp(8), dp(10), dp(8));
        box.setBackgroundColor(Color.parseColor("#F2F2F2"));

        TextView t = new TextView(this);
        t.setText(s.label + "\n" + s.summary());
        t.setTextSize(14f);
        box.addView(t);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);

        Button run = new Button(this);
        run.setText("Tes");
        run.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                runSchedule(s);
            }
        });
        row.addView(run, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button edit = new Button(this);
        edit.setText("Ubah");
        edit.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showEditor(s);
            }
        });
        row.addView(edit, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button del = new Button(this);
        del.setText("Hapus");
        del.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                confirmDelete(s);
            }
        });
        row.addView(del, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        box.addView(row);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        box.setLayoutParams(lp);
        return box;
    }

    // ---------------------------------------------------------------- aksi jadwal

    private void runSchedule(Schedule s) {
        LazyZoomService service = LazyZoomService.get();
        if (service == null) {
            toast("Aksesibilitas belum aktif");
            return;
        }
        toast("Menjalankan: " + s.label);
        service.joinSequence(s.url, s.record, s.recordAudio);
    }

    private void confirmDelete(final Schedule s) {
        new AlertDialog.Builder(this)
                .setTitle("Hapus jadwal?")
                .setMessage(s.label + "\n" + s.summary())
                .setPositiveButton("Hapus", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        ScheduleStore.remove(MainActivity.this, s.id);
                        Scheduler.rescheduleAll(MainActivity.this);
                        refresh();
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    // ---------------------------------------------------------------- form

    private void showEditor(final Schedule existing) {
        final Schedule s = existing == null ? new Schedule() : existing;
        final int[] join = {s.joinMin};
        final int[] leave = {s.leaveMin};
        final boolean[] leaveOn = {s.leaveMin >= 0};
        final int[] days = {s.daysMask};

        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(20), dp(10), dp(20), dp(10));

        final EditText name = new EditText(this);
        name.setHint("Nama jadwal (mis. Kajian MMI)");
        name.setText(s.label);
        f.addView(name);

        final EditText url = new EditText(this);
        url.setHint("Link Zoom (https://… atau zoomus://…)");
        url.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        url.setText(s.url);
        f.addView(url);

        final Button bJoin = new Button(this);
        bJoin.setText("Jam join: " + Schedule.hhmm(join[0]));
        bJoin.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new TimePickerDialog(MainActivity.this, new TimePickerDialog.OnTimeSetListener() {
                    @Override
                    public void onTimeSet(TimePicker tp, int h, int m) {
                        join[0] = h * 60 + m;
                        bJoin.setText("Jam join: " + Schedule.hhmm(join[0]));
                    }
                }, join[0] / 60, join[0] % 60, true).show();
            }
        });
        f.addView(bJoin);

        final CheckBox cbLeave = new CheckBox(this);
        cbLeave.setText("Keluar otomatis");
        cbLeave.setChecked(leaveOn[0]);
        f.addView(cbLeave);

        final Button bLeave = new Button(this);
        bLeave.setText("Jam leave: " + Schedule.hhmm(leave[0] < 0 ? 5 * 60 + 30 : leave[0]));
        bLeave.setEnabled(leaveOn[0]);
        bLeave.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int base = leave[0] < 0 ? 5 * 60 + 30 : leave[0];
                new TimePickerDialog(MainActivity.this, new TimePickerDialog.OnTimeSetListener() {
                    @Override
                    public void onTimeSet(TimePicker tp, int h, int m) {
                        leave[0] = h * 60 + m;
                        bLeave.setText("Jam leave: " + Schedule.hhmm(leave[0]));
                    }
                }, base / 60, base % 60, true).show();
            }
        });
        f.addView(bLeave);

        cbLeave.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton b, boolean checked) {
                leaveOn[0] = checked;
                bLeave.setEnabled(checked);
            }
        });

        final CheckBox rec = new CheckBox(this);
        rec.setText("Rekam layar");
        rec.setChecked(s.record);
        f.addView(rec);

        final CheckBox recAudio = new CheckBox(this);
        recAudio.setText("Rekam suara (mic)");
        recAudio.setChecked(s.recordAudio);
        recAudio.setEnabled(s.record);
        f.addView(recAudio);

        rec.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton b, boolean checked) {
                recAudio.setEnabled(checked);
            }
        });

        TextView dayLabel = new TextView(this);
        dayLabel.setText("Hari:");
        dayLabel.setPadding(0, dp(8), 0, 0);
        f.addView(dayLabel);

        final String[] namaHari = {"Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min"};
        final CheckBox[] cbDays = new CheckBox[7];
        LinearLayout row1 = new LinearLayout(this);
        LinearLayout row2 = new LinearLayout(this);
        for (int i = 0; i < 7; i++) {
            CheckBox cb = new CheckBox(this);
            cb.setText(namaHari[i]);
            cb.setTextSize(12f);
            cb.setChecked((days[0] & (1 << i)) != 0);
            cb.setTag(Integer.valueOf(i));
            cb.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton b, boolean checked) {
                    int i = (Integer) b.getTag();
                    if (checked) {
                        days[0] |= (1 << i);
                    } else {
                        days[0] &= ~(1 << i);
                    }
                }
            });
            cbDays[i] = cb;
            if (i < 4) {
                row1.addView(cb, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            } else {
                row2.addView(cb, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }
        }
        f.addView(row1);
        f.addView(row2);

        final CheckBox enabled = new CheckBox(this);
        enabled.setText("Jadwal aktif");
        enabled.setChecked(s.enabled);
        f.addView(enabled);

        ScrollView wrap = new ScrollView(this);
        wrap.addView(f);

        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(existing == null ? "Tambah jadwal" : "Ubah jadwal")
                .setView(wrap)
                .setPositiveButton("Simpan", null)
                .setNegativeButton("Batal", null)
                .create();

        dialog.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override
            public void onShow(DialogInterface d) {
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(
                        new View.OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                String nm = name.getText().toString().trim();
                                String u = url.getText().toString().trim();
                                if (nm.isEmpty()) {
                                    nm = "Kajian";
                                }
                                if (u.isEmpty()) {
                                    toast("Link Zoom belum diisi");
                                    return;
                                }
                                if (days[0] == 0) {
                                    toast("Pilih minimal satu hari");
                                    return;
                                }
                                Schedule out = new Schedule();
                                out.id = s.id;
                                out.label = nm;
                                out.url = u;
                                out.joinMin = join[0];
                                out.leaveMin = leaveOn[0]
                                        ? (leave[0] < 0 ? 5 * 60 + 30 : leave[0]) : -1;
                                out.daysMask = days[0];
                                out.record = rec.isChecked();
                                out.recordAudio = rec.isChecked() && recAudio.isChecked();
                                out.enabled = enabled.isChecked();
                                ScheduleStore.upsert(MainActivity.this, out);
                                Scheduler.rescheduleAll(MainActivity.this);
                                refresh();
                                dialog.dismiss();
                                toast("Jadwal disimpan");
                            }
                        });
            }
        });
        dialog.show();
    }

    // ---------------------------------------------------------------- izin

    private void requestPerms() {
        if (Build.VERSION.SDK_INT < 23) {
            return;
        }
        List<String> need = new ArrayList<String>();
        if (!hasPerm(Manifest.permission.WRITE_EXTERNAL_STORAGE)) {
            need.add(Manifest.permission.WRITE_EXTERNAL_STORAGE);
        }
        if (!hasPerm(Manifest.permission.RECORD_AUDIO)) {
            need.add(Manifest.permission.RECORD_AUDIO);
        }
        if (!need.isEmpty()) {
            requestPermissions(need.toArray(new String[0]), REQ_PERM);
        }
    }

    private boolean canWriteSettings() {
        return Build.VERSION.SDK_INT < 23 || Settings.System.canWrite(this);
    }

    private boolean hasPerm(String p) {
        if (Build.VERSION.SDK_INT < 23) {
            return true;
        }
        return checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public void onRequestPermissionsResult(int rc, String[] perms, int[] grants) {
        super.onRequestPermissionsResult(rc, perms, grants);
        refresh();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private void toast(String m) {
        Toast.makeText(this, m, Toast.LENGTH_SHORT).show();
    }
}
