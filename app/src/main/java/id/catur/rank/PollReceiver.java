package id.catur.rank;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

// Tiap ~15 menit (walau aplikasi ditutup) cek kotak masuk di server dan tampilkan notifikasi untuk pesan/hadiah/balasan CS baru.
public class PollReceiver extends BroadcastReceiver {
    static volatile boolean fg = false;

    static void schedule(Context c) {
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            Intent in = new Intent(c, PollReceiver.class);
            PendingIntent pi = PendingIntent.getBroadcast(c, 78, in, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            am.setInexactRepeating(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + 15 * 60 * 1000L, AlarmManager.INTERVAL_FIFTEEN_MINUTES, pi);
        } catch (Exception e) { }
    }

    // Unduh gambar notifikasi (server: /notif.jpg) ke cache, diperbarui paling cepat tiap 24 jam.
    static void refreshImage(Context app, String base) {
        try {
            File f = new File(app.getCacheDir(), "notif.jpg");
            if (f.exists() && System.currentTimeMillis() - f.lastModified() < 86400000L) return;
            HttpURLConnection c = (HttpURLConnection) new URL(base + "/notif.jpg").openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            if (c.getResponseCode() != 200) return;
            InputStream in = c.getInputStream();
            File tmp = new File(app.getCacheDir(), "notif.tmp");
            FileOutputStream out = new FileOutputStream(tmp);
            byte[] buf = new byte[8192];
            int n, total = 0;
            while ((n = in.read(buf)) > 0 && total < 400000) { out.write(buf, 0, n); total += n; }
            out.close();
            in.close();
            if (total > 0 && total < 400000) { f.delete(); tmp.renameTo(f); } else tmp.delete();
        } catch (Exception e) { }
    }

    @Override
    public void onReceive(Context c, Intent i) {
        final PendingResult pr = goAsync();
        final Context app = c.getApplicationContext();
        new Thread(() -> {
            try { poll(app); } catch (Exception e) { }
            finally { pr.finish(); }
        }).start();
    }

    static void poll(Context app) throws Exception {
        SharedPreferences sp = app.getSharedPreferences("cfg", Context.MODE_PRIVATE);
        String base = sp.getString("pbase", ""), tok = sp.getString("ptok", "");
        if (base.isEmpty() || tok.isEmpty()) return;
        HttpURLConnection c = (HttpURLConnection) new URL(base + "/api/inbox").openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(8000);
        c.setRequestProperty("Authorization", "Bearer " + tok);
        int code = c.getResponseCode();
        refreshImage(app, base);
        if (code == 401 || code == 403) { sp.edit().remove("pbase").remove("ptok").apply(); return; }
        if (code != 200) return;
        BufferedReader br = new BufferedReader(new InputStreamReader(c.getInputStream()));
        StringBuilder sb = new StringBuilder();
        String ln;
        while ((ln = br.readLine()) != null && sb.length() < 200000) sb.append(ln);
        br.close();
        JSONObject j = new JSONObject(sb.toString());
        long last = sp.getLong("plast", 0);
        long now = j.optLong("now", System.currentTimeMillis());
        if (last == 0) { last = now; sp.edit().putLong("plast", now).putInt("pcs", j.optInt("cs", 0)).apply(); return; }
        JSONArray list = j.optJSONArray("list");
        long max = last;
        int n = 0;
        String t1 = "", m1 = "", u1 = "";
        long baru = 0;
        if (list != null) {
            for (int k = 0; k < list.length(); k++) {
                JSONObject o = list.getJSONObject(k);
                long cr = o.optLong("created", 0);
                if (!o.optBoolean("read", false) && cr > last) {
                    n++;
                    if (cr > baru) { baru = cr; t1 = o.optString("title", ""); m1 = o.optString("msg", ""); u1 = o.optString("url", ""); }
                    if (cr > max) max = cr;
                }
            }
        }
        int cs = j.optInt("cs", 0), pcs = sp.getInt("pcs", 0);
        if (!fg) {
            if (n == 1) DailyReceiver.show(app, t1.isEmpty() ? "Pesan baru" : t1, m1.isEmpty() ? "Buka Catur Rank untuk membacanya." : m1, u1);
            else if (n > 1) DailyReceiver.show(app, "Ada " + n + " pesan baru", "Buka Catur Rank untuk membacanya.", u1);
            if (cs > pcs) DailyReceiver.show(app, "Balasan CS", "Tim CS membalas pesanmu.");
        }
        sp.edit().putLong("plast", max).putInt("pcs", cs).apply();
    }
}
