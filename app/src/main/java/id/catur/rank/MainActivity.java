package id.catur.rank;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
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

public class MainActivity extends Activity {
    // Isi dengan alamat tetap kalau sudah punya domain, misal "https://game.myditz.web.id".
    // Kosong = aplikasi menanyakan alamat server saat pertama dibuka.
    private static final String DEFAULT_URL = "";

    private WebView web;
    private SharedPreferences sp;
    private PermissionRequest pendingMic;
    private boolean asking = false;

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
        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                if (r.isForMainFrame() && DEFAULT_URL.isEmpty()) ask();
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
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
        String u = DEFAULT_URL.isEmpty() ? sp.getString("url", null) : DEFAULT_URL;
        if (u == null) ask(); else web.loadUrl(u + "/");
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        if (pendingMic != null) {
            if (res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED) {
                pendingMic.grant(pendingMic.getResources());
            } else {
                pendingMic.deny();
            }
            pendingMic = null;
        }
    }

    private void ask() {
        if (asking) return;
        asking = true;
        final EditText e = new EditText(this);
        e.setHint("https://game.contoh.web.id");
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        String old = sp.getString("url", null);
        if (old != null) e.setText(old);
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
    public void onBackPressed() {
        if (web.canGoBack()) web.goBack(); else super.onBackPressed();
    }
}
