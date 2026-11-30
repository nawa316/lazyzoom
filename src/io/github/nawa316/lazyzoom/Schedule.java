package io.github.nawa316.lazyzoom;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Calendar;

/** Satu jadwal: link Zoom + jam join + jam leave + hari + opsi rekam. */
public class Schedule {

    public long id;
    public String label = "Kajian";
    public String url = App.ZOOM_URL;
    public int joinMin = 3 * 60 + 30;   // menit sejak 00:00
    public int leaveMin = 5 * 60 + 30;  // -1 = tidak keluar otomatis
    public int daysMask = 0x7F;         // bit0=Senin ... bit6=Minggu
    public boolean record = false;
    public boolean recordAudio = false;
    public boolean enabled = true;

    public Schedule() {
        id = System.currentTimeMillis();
    }

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("id", id);
            o.put("label", label);
            o.put("url", url);
            o.put("join", joinMin);
            o.put("leave", leaveMin);
            o.put("days", daysMask);
            o.put("record", record);
            o.put("audio", recordAudio);
            o.put("enabled", enabled);
        } catch (JSONException ignored) {
        }
        return o;
    }

    public static Schedule fromJson(JSONObject o) {
        Schedule s = new Schedule();
        s.id = o.optLong("id", System.currentTimeMillis());
        s.label = o.optString("label", "Kajian");
        s.url = o.optString("url", App.ZOOM_URL);
        s.joinMin = o.optInt("join", 3 * 60 + 30);
        s.leaveMin = o.optInt("leave", 5 * 60 + 30);
        s.daysMask = o.optInt("days", 0x7F);
        s.record = o.optBoolean("record", false);
        s.recordAudio = o.optBoolean("audio", false);
        s.enabled = o.optBoolean("enabled", true);
        return s;
    }

    public static String hhmm(int min) {
        if (min < 0) {
            return "-";
        }
        return String.format("%02d:%02d", min / 60, min % 60);
    }

    /** "Setiap hari", "Sen-Sab", atau daftar hari. */
    public String daysText() {
        if (daysMask == 0x7F) {
            return "setiap hari";
        }
        String[] nama = {"Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min"};
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 7; i++) {
            if ((daysMask & (1 << i)) != 0) {
                if (sb.length() > 0) {
                    sb.append(",");
                }
                sb.append(nama[i]);
            }
        }
        return sb.length() == 0 ? "tidak ada hari" : sb.toString();
    }

    /** Ringkasan untuk daftar. */
    public String summary() {
        StringBuilder sb = new StringBuilder();
        sb.append(hhmm(joinMin));
        if (leaveMin >= 0) {
            sb.append(" - ").append(hhmm(leaveMin));
        }
        sb.append(" · ").append(daysText());
        if (record) {
            sb.append(" · rekam").append(recordAudio ? "+suara" : "");
        }
        if (!enabled) {
            sb.append(" · NONAKTIF");
        }
        return sb.toString();
    }

    /** Bit hari untuk Calendar.DAY_OF_WEEK tertentu (Minggu=1). */
    static int bitForDayOfWeek(int dow) {
        return dow == Calendar.SUNDAY ? 6 : dow - 2;
    }
}
