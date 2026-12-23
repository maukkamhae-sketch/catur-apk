package id.catur.rank;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.util.Calendar;

// Pengingat harian jam 19.00 + notifikasi dari game saat aplikasi di latar belakang.
public class DailyReceiver extends BroadcastReceiver {
    static final String CH = "catur_daily";
    static final String[][] PESAN = {
        {"Misi harian menunggu", "Selesaikan misi hari ini untuk dapat koin tambahan."},
        {"Waktunya main catur", "Satu game saja bisa menaikkan peringkatmu."},
        {"Hadiah harian belum diklaim", "Buka Catur Rank dan ambil hadiahmu sebelum hari berganti."},
        {"Mancing bareng yuk", "Masuk Room Global dan kumpulkan ikan langka hari ini."}
    };

    @Override
    public void onReceive(Context c, Intent i) {
        String a = i == null ? null : i.getAction();
        if (a == null || !a.equals(Intent.ACTION_BOOT_COMPLETED)) {
            int n = (int) ((System.currentTimeMillis() / 86400000L) % PESAN.length);
            show(c, PESAN[n][0], PESAN[n][1]);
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

    static void show(Context c, String judul, String isi) {
        try {
            channel(c);
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            Intent open = new Intent(c, MainActivity.class);
            open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent pi = PendingIntent.getActivity(c, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, CH) : new Notification.Builder(c);
            b.setSmallIcon(c.getApplicationInfo().icon).setContentTitle(judul).setContentText(isi)
                .setStyle(new Notification.BigTextStyle().bigText(isi)).setContentIntent(pi).setAutoCancel(true);
            nm.notify((int) (System.currentTimeMillis() % 100000), b.build());
        } catch (Exception e) { }
    }

    // Jadwalkan pengingat berikutnya jam 19.00. besok=true -> selalu besok (dipakai setelah notifikasi/aplikasi dibuka).
    static void schedule(Context c, boolean besok) {
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            Calendar t = Calendar.getInstance();
            t.set(Calendar.HOUR_OF_DAY, 19); t.set(Calendar.MINUTE, 0); t.set(Calendar.SECOND, 0); t.set(Calendar.MILLISECOND, 0);
            if (besok || t.getTimeInMillis() <= System.currentTimeMillis()) t.add(Calendar.DAY_OF_YEAR, 1);
            Intent in = new Intent(c, DailyReceiver.class);
            PendingIntent pi = PendingIntent.getBroadcast(c, 77, in, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            if (Build.VERSION.SDK_INT >= 23) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t.getTimeInMillis(), pi);
            else am.set(AlarmManager.RTC_WAKEUP, t.getTimeInMillis(), pi);
        } catch (Exception e) { }
    }
}
