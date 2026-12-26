package id.catur.rank;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Build;

import java.io.File;

import java.util.Calendar;

// Pengingat harian jam 19.00 + notifikasi dari game saat aplikasi di latar belakang.
public class DailyReceiver extends BroadcastReceiver {
    static final String CH = "catur_daily";
    static final String[][] PESAN = {
        {"Misi harian menunggu", "Selesaikan misi hari ini untuk dapat koin tambahan."},
        {"Waktunya main catur", "Satu game saja bisa menaikkan peringkatmu."},
        {"Hadiah harian belum diklaim", "Buka Catur Rank dan ambil hadiahmu sebelum hari berganti."},
        {"Mancing bareng yuk", "Masuk Room Global dan kumpulkan ikan langka hari ini."},
        {"Naik peringkat hari ini", "Menang satu game ranked untuk menambah bintangmu."},
        {"Teman menunggumu", "Ajak teman main 1v1 lewat Room Teman."},
        {"Ikan langka muncul", "Coba mancing di map baru, siapa tahu dapat ikan Mythic."},
        {"Asah strategimu", "Selesaikan satu puzzle catur hari ini."},
        {"Ada video baru menunggu", "Buka menu video dan lihat unggahan terbaru."},
        {"Upload videomu hari ini", "Satu video darimu bikin komunitas makin ramai."},
        {"Cek Kotak Masuk", "Sapa temanmu dan jaga streak apinya tetap menyala."},
        {"Bagikan momenmu", "Buat story hari ini, hilang otomatis setelah 24 jam."}
    };

    // Jam notifikasi: 06.00-16.00 dan 19.00-22.00 (tiap jam). Malam sampai pagi tidak ada notifikasi.
    static boolean jamBoleh(int h) { return (h >= 6 && h <= 16) || (h >= 19 && h <= 22); }

    @Override
    public void onReceive(Context c, Intent i) {
        String a = i == null ? null : i.getAction();
        if (a != null && a.equals(Intent.ACTION_BOOT_COMPLETED)) {
            PollReceiver.schedule(c);
        } else {
            Calendar now = Calendar.getInstance();
            long lopen = c.getSharedPreferences("cfg", Context.MODE_PRIVATE).getLong("lopen", 0);
            boolean baruMain = PollReceiver.fg || System.currentTimeMillis() - lopen < 3600000L;
            if (jamBoleh(now.get(Calendar.HOUR_OF_DAY)) && !baruMain) {
                int n = (int) (((System.currentTimeMillis() / 3600000L) + now.get(Calendar.DAY_OF_YEAR)) % PESAN.length);
                show(c, PESAN[n][0], PESAN[n][1]);
            }
        }
        schedule(c, true);
    }

    static void channel(Context c) {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null && nm.getNotificationChannel(CH) == null) {
                nm.createNotificationChannel(new NotificationChannel(CH, "Pengingat Catur Rank", NotificationManager.IMPORTANCE_DEFAULT));
            }
        }
    }

    static void show(Context c, String judul, String isi) { show(c, judul, isi, ""); }

    // "buka" = halaman yang dibuka saat notifikasi disentuh, misal /feed.html?chat=nama
    static void show(Context c, String judul, String isi, String buka) {
        try {
            channel(c);
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            Intent open = new Intent(c, MainActivity.class);
            open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            int nid = (int) (System.currentTimeMillis() % 100000);
            open.putExtra("buka", buka);
            PendingIntent pi = PendingIntent.getActivity(c, nid, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, CH) : new Notification.Builder(c);
            b.setSmallIcon(R.drawable.ic_notif).setColor(0xFF4F7CFF).setContentTitle(judul).setContentText(isi)
                .setStyle(new Notification.BigTextStyle().bigText(isi)).setContentIntent(pi).setAutoCancel(true);
            try {
                Bitmap bm = BitmapFactory.decodeFile(new File(c.getCacheDir(), "notif.jpg").getAbsolutePath());
                if (bm != null) b.setLargeIcon(bm);
            } catch (Exception e) { }
            nm.notify(nid, b.build());
        } catch (Exception e) { }
    }

    // Jadwalkan notifikasi berikutnya di awal jam yang diizinkan.
    static void schedule(Context c, boolean ignored) {
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            Calendar t = Calendar.getInstance();
            t.set(Calendar.MINUTE, 0); t.set(Calendar.SECOND, 0); t.set(Calendar.MILLISECOND, 0);
            t.add(Calendar.HOUR_OF_DAY, 1);
            for (int k = 0; k < 48 && !jamBoleh(t.get(Calendar.HOUR_OF_DAY)); k++) t.add(Calendar.HOUR_OF_DAY, 1);
            Intent in = new Intent(c, DailyReceiver.class);
            PendingIntent pi = PendingIntent.getBroadcast(c, 77, in, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            if (Build.VERSION.SDK_INT >= 23) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t.getTimeInMillis(), pi);
            else am.set(AlarmManager.RTC_WAKEUP, t.getTimeInMillis(), pi);
        } catch (Exception e) { }
    }
}
