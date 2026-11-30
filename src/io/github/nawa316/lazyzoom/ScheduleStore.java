package io.github.nawa316.lazyzoom;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Simpan/baca daftar jadwal di SharedPreferences (JSON). */
public class ScheduleStore {

    private static final String PREFS = "lazyzoom_schedules";
    private static final String KEY = "schedules";

    public static List<Schedule> load(Context c) {
        List<Schedule> out = new ArrayList<Schedule>();
        SharedPreferences p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String raw = p.getString(KEY, "");
        if (raw == null || raw.isEmpty()) {
            return out;
        }
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                out.add(Schedule.fromJson(arr.getJSONObject(i)));
            }
        } catch (Throwable t) {
            App.log("gagal baca jadwal: " + t);
        }
        return out;
    }

    public static void save(Context c, List<Schedule> list) {
        JSONArray arr = new JSONArray();
        for (Schedule s : list) {
            arr.put(s.toJson());
        }
        SharedPreferences p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        p.edit().putString(KEY, arr.toString()).apply();
    }

    public static Schedule find(Context c, long id) {
        for (Schedule s : load(c)) {
            if (s.id == id) {
                return s;
            }
        }
        return null;
    }

    public static void upsert(Context c, Schedule s) {
        List<Schedule> list = load(c);
        boolean found = false;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id == s.id) {
                list.set(i, s);
                found = true;
                break;
            }
        }
        if (!found) {
            list.add(s);
        }
        save(c, list);
    }

    public static void remove(Context c, long id) {
        List<Schedule> list = load(c);
        for (int i = list.size() - 1; i >= 0; i--) {
            if (list.get(i).id == id) {
                list.remove(i);
            }
        }
        save(c, list);
    }

}
