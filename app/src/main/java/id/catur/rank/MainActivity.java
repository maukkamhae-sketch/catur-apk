package id.catur.rank;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.webkit.ValueCallback;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

public class MainActivity extends Activity {
    // Opsi 1 (paling stabil): kalau sudah punya domain tetap, isi di sini, misal "https://game.myditz.web.id".
    private static final String DEFAULT_URL = "";
    // Opsi 2: alamat server dibaca dari file server.txt di repo GitHub ini (repo harus Public).
    // Kalau alamat tunnel berubah, cukup edit server.txt di GitHub, tanpa build ulang APK.
    private static final String CONFIG_URL = "https://raw.githubusercontent.com/maukkamhae-sketch/catur-apk/main/server.txt";

    private WebView web;
    private SharedPreferences sp;
    private PermissionRequest pendingMic;
    private boolean asking = false;
    private ValueCallback<Uri[]> filePathCb;
    private static final int FILE_REQ = 1001;

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (req == FILE_REQ) {
            if (filePathCb != null) {
                Uri[] r = null;
                if (res == Activity.RESULT_OK && data != null && data.getData() != null) {
                    r = new Uri[]{ data.getData() };
                }
                filePathCb.onReceiveValue(r);
                filePathCb = null;
            }
            return;
        }
        super.onActivityResult(req, res, data);
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        sp = getSharedPreferences("cfg", MODE_PRIVATE);
        web = new WebView(this);
        setContentView(web);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        // Dipakai halaman game untuk cek versi APK, membuka link update, tombol coba lagi, dan notifikasi Android
        web.addJavascriptInterface(new Object() {
            @android.webkit.JavascriptInterface
            public String getVersion() {
                try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; }
                catch (Exception e) { return "0"; }
            }
            @android.webkit.JavascriptInterface
            public void openUrl(final String link) {
                if (link == null || !link.startsWith("https://")) return;
                runOnUiThread(() -> {
                    try { startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(link))); }
                    catch (Exception e) { }
                });
            }
            @android.webkit.JavascriptInterface
            public void retry() { runOnUiThread(() -> connect(true)); }
            @android.webkit.JavascriptInterface
            public void setAuth(String base, String tok) {
                SharedPreferences.Editor ed = sp.edit();
                if (base != null && base.startsWith("https://") && tok != null && tok.matches("\\w{64}")) {
                    ed.putString("pbase", base.replaceAll("/+$", "")).putString("ptok", tok);
                } else {
                    ed.remove("pbase").remove("ptok");
                }
                ed.apply();
                final String bs = base;
                if (bs != null && bs.startsWith("https://")) new Thread(() -> PollReceiver.refreshImage(getApplicationContext(), bs.replaceAll("/+$", ""))).start();
            }
            @android.webkit.JavascriptInterface
            public void notify(String judul, String isi) {
                if (judul == null || isi == null) return;
                if (judul.length() > 60) judul = judul.substring(0, 60);
                if (isi.length() > 140) isi = isi.substring(0, 140);
                DailyReceiver.show(MainActivity.this, judul, isi);
            }
        }, "CaturApp");
        web.setWebViewClient(new WebViewClient() {
            // Halaman royale dibuka/ditinggalkan: atur layar miring atau normal
            @Override
            public void doUpdateVisitedHistory(WebView v, String url, boolean reload) { aturLayar(url); }
            @Override
            public void onPageStarted(WebView v, String url, android.graphics.Bitmap ikon) { aturLayar(url); }
            @Override
            public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                if (r.isForMainFrame()) showOffline();
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView w, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (filePathCb != null) filePathCb.onReceiveValue(null);
                filePathCb = cb;
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                String[] jenis = p.getAcceptTypes();
                boolean video = jenis != null && jenis.length > 0 && jenis[0].startsWith("video");
                i.setType(video ? "video/mp4" : "image/*");
                try {
                    startActivityForResult(Intent.createChooser(i, video ? "Pilih video" : "Pilih bukti transfer"), FILE_REQ);
                } catch (Exception e) {
                    filePathCb = null;
                    return false;
                }
                return true;
            }
            @Override
            public void onPermissionRequest(final PermissionRequest request) {
                runOnUiThread(() -> {
                    if (checkSelfPermission("android.permission.RECORD_AUDIO") == PackageManager.PERMISSION_GRANTED) {
                        request.grant(request.getResources());
                    } else {
                        pendingMic = request;
                        requestPermissions(new String[]{"android.permission.RECORD_AUDIO"}, 1);
                    }
                });
            }
        });
        // Notifikasi harian: minta izin (Android 13+) dan jadwalkan pengingat berikutnya (besok jam 19.00)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 2);
        }
        DailyReceiver.channel(this);
        DailyReceiver.schedule(this, true);
        PollReceiver.schedule(this);
        connect(false);
    }

    private boolean miring = false;

    // Royale = landscape layar penuh. Halaman lain kembali seperti biasa.
    private void aturLayar(String url) {
        String path = url == null ? null : Uri.parse(url).getPath();
        boolean royale = path != null && path.startsWith("/royale");
        if (royale == miring) return;
        miring = royale;
        setRequestedOrientation(royale
            ? android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            : android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        if (Build.VERSION.SDK_INT >= 28) {
            android.view.WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.layoutInDisplayCutoutMode = royale
                ? android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                : android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT;
            getWindow().setAttributes(lp);
        }
        layarPenuh();
    }

    // Sembunyikan status bar dan tombol navigasi saat di royale
    private void layarPenuh() {
        if (miring) {
            getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN
                | android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            getWindow().getDecorView().setSystemUiVisibility(
                android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | android.view.View.SYSTEM_UI_FLAG_FULLSCREEN
                | android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        } else {
            getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN
                | android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            getWindow().getDecorView().setSystemUiVisibility(android.view.View.SYSTEM_UI_FLAG_VISIBLE);
        }
    }

    @Override
    public void onWindowFocusChanged(boolean fokus) {
        super.onWindowFocusChanged(fokus);
        if (fokus && miring) layarPenuh();
    }

    // Urutan: DEFAULT_URL -> alamat tersimpan (langsung dibuka) + cek server.txt di belakang layar -> tanya manual
    private void connect(boolean force) {
        if (!DEFAULT_URL.isEmpty()) { web.loadUrl(DEFAULT_URL + "/"); return; }
        final String saved = sp.getString("url", null);
        if (saved != null && !force) {
            // Dibuka dari notifikasi chat: langsung ke obrolannya
            String buka = getIntent().getStringExtra("buka");
            boolean chat = buka != null && buka.startsWith("/feed.html?chat=");
            web.loadUrl(saved + (chat ? buka : "/"));
        }
        fetchConfig(saved, force);
    }

    private void fetchConfig(final String saved, final boolean force) {
        new Thread(() -> {
            String got = null;
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(CONFIG_URL + "?t=" + System.currentTimeMillis()).openConnection();
                c.setConnectTimeout(6000);
                c.setReadTimeout(6000);
                BufferedReader br = new BufferedReader(new InputStreamReader(c.getInputStream()));
                String line = br.readLine();
                br.close();
                if (line != null) {
                    line = line.trim().replaceAll("/+$", "");
                    if (line.matches("https://[^\\s]{4,200}")) got = line;
                }
            } catch (Exception e) { }
            final String g = got;
            runOnUiThread(() -> {
                if (g != null) {
                    if (!g.equals(saved) || force) {
                        sp.edit().putString("url", g).apply();
                        web.loadUrl(g + "/");
                    }
                } else if (saved != null) {
                    if (force) web.loadUrl(saved + "/");
                } else {
                    ask();
                }
            });
        }).start();
    }

    private void showOffline() {
        String html = "<html><head><meta name='viewport' content='width=device-width,initial-scale=1'></head>"
            + "<body style='margin:0;background:#0f1420;color:#fff;font-family:sans-serif;display:flex;flex-direction:column;align-items:center;justify-content:center;height:100vh;text-align:center;padding:24px;box-sizing:border-box'>"
            + "<div style='font-size:56px'>&#128268;</div>"
            + "<h2 style='margin:10px 0 6px'>Server belum terjangkau</h2>"
            + "<p style='opacity:.8;margin:0 0 20px'>Periksa internetmu, atau server sedang dimatikan. Coba lagi sebentar lagi.</p>"
            + "<button onclick='CaturApp.retry()' style='font:inherit;font-weight:700;border:0;border-radius:14px;padding:13px 26px;background:#4f7cff;color:#fff'>Coba lagi</button>"
            + "</body></html>";
        web.loadDataWithBaseURL(null, html, "text/html", "utf-8", null);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        if (code == 1 && pendingMic != null) {
            if (res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED) {
                pendingMic.grant(pendingMic.getResources());
            } else {
                pendingMic.deny();
            }
            pendingMic = null;
        }
    }

    // Cadangan untuk pengembang: dipakai hanya kalau tidak ada DEFAULT_URL dan server.txt tidak terbaca
    private void ask() {
        if (asking) return;
        asking = true;
        final EditText e = new EditText(this);
        e.setHint("https://game.contoh.web.id");
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        new AlertDialog.Builder(this)
            .setTitle("Alamat server catur")
            .setView(e)
            .setCancelable(false)
            .setPositiveButton("Simpan", (d, w) -> {
                asking = false;
                String v = e.getText().toString().trim().replaceAll("/+$", "");
                if (v.isEmpty()) { ask(); return; }
                if (!v.startsWith("https://") && !v.startsWith("http://")) v = "https://" + v;
                sp.edit().putString("url", v).apply();
                web.loadUrl(v + "/");
            }).show();
    }

    @Override
    protected void onResume() { super.onResume(); PollReceiver.fg = true; }

    @Override
    protected void onPause() { super.onPause(); PollReceiver.fg = false; sp.edit().putLong("lopen", System.currentTimeMillis()).apply(); }

    private long tekanKembali = 0;

    // Di Royale atau di halaman awal: harus tekan kembali 2x (dalam 2 detik) baru keluar
    @Override
    public void onBackPressed() {
        if (!miring && web.canGoBack()) { web.goBack(); return; }
        long kini = android.os.SystemClock.elapsedRealtime();
        if (kini - tekanKembali > 2000) {
            tekanKembali = kini;
            android.widget.Toast.makeText(this, miring ? "Tekan sekali lagi untuk keluar dari Royale" : "Tekan sekali lagi untuk keluar", android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        tekanKembali = 0;
        if (web.canGoBack()) web.goBack(); else super.onBackPressed();
    }
}
