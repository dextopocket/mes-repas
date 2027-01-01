package fr.adrien.mesrepas;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.net.Uri;
import android.content.Intent;
import android.webkit.WebSettings;
import android.webkit.WebView;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import java.util.concurrent.TimeUnit;

public class MainActivity extends Activity implements SensorEventListener {
    private WebView web;
    private SensorManager sm;
    private Sensor capteur;
    private ValueCallback<Uri[]> choix;

    static boolean autorise(Context c) {
        return Build.VERSION.SDK_INT < 29
            || c.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        sm = (SensorManager) getSystemService(SENSOR_SERVICE);
        capteur = sm == null ? null : sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER);

        web = new WebView(this);
        WebSettings ws = web.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setAllowFileAccess(true);
        web.addJavascriptInterface(new Pont(), "Android");
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (choix != null) choix.onReceiveValue(null);
                choix = cb;
                try { startActivityForResult(p.createIntent(), 42); }
                catch (Exception e) { choix = null; return false; }
                return true;
            }
        });
        web.setWebViewClient(new android.webkit.WebViewClient() {
            @Override public void onPageFinished(WebView v, String url) { verifierMaj(); }
        });
        web.loadUrl("file:///android_asset/index.html");
        setContentView(web);

        WorkManager.getInstance(this).enqueueUniquePeriodicWork("pas",
            ExistingPeriodicWorkPolicy.KEEP,
            new PeriodicWorkRequest.Builder(StepWorker.class, 15, TimeUnit.MINUTES).build());
    }

    private String majUrl = null;

    private void js(String code) { runOnUiThread(() -> web.evaluateJavascript(code, null)); }

    private void verifierMaj() {
        new Thread(() -> {
            org.json.JSONObject o = MiseAJour.chercher(this);
            if (o == null) return;
            majUrl = o.optString("url");
            js("window.onMaj&&onMaj(" + o.optLong("version") + ")");
        }).start();
    }

    @Override protected void onResume() {
        super.onResume();
        if (capteur != null && autorise(this)) sm.registerListener(this, capteur, SensorManager.SENSOR_DELAY_NORMAL);
    }

    @Override protected void onPause() {
        super.onPause();
        if (sm != null) sm.unregisterListener(this);
    }

    @Override public void onSensorChanged(SensorEvent e) { StepStore.enregistrer(this, (long) e.values[0]); }
    @Override public void onAccuracyChanged(Sensor s, int a) {}

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        if (capteur != null && autorise(this)) sm.registerListener(this, capteur, SensorManager.SENSOR_DELAY_NORMAL);
        web.postDelayed(() -> web.evaluateJavascript("window.onPas&&onPas()", null), 1500);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == 42 && choix != null) {
            choix.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(res, data));
            choix = null;
        }
    }

    @Override public void onBackPressed() {
        if (web.canGoBack()) web.goBack(); else super.onBackPressed();
    }

    /** Fonctions appelées depuis la page : window.Android */
    class Pont {
        @JavascriptInterface public boolean dispo() { return capteur != null; }
        @JavascriptInterface public boolean autorise() { return MainActivity.autorise(MainActivity.this); }
        @JavascriptInterface public void demander() {
            runOnUiThread(() -> {
                if (Build.VERSION.SDK_INT >= 29)
                    requestPermissions(new String[]{Manifest.permission.ACTIVITY_RECOGNITION}, 1);
            });
        }
        @JavascriptInterface public void vibrer(String ms) {
            try {
                android.os.Vibrator v = (android.os.Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
                if (v == null || !v.hasVibrator()) return;
                long d = Math.min(400, Long.parseLong(ms));
                if (Build.VERSION.SDK_INT >= 26) v.vibrate(android.os.VibrationEffect.createOneShot(d, android.os.VibrationEffect.DEFAULT_AMPLITUDE));
                else v.vibrate(d);
            } catch (Exception ignored) { }
        }
        @JavascriptInterface public void widget(String json) { Widget.sauver(MainActivity.this, json); }
        @JavascriptInterface public boolean notifDispo() { return true; }
        @JavascriptInterface public boolean notifAutorise() { return Notif.autorise(MainActivity.this); }
        @JavascriptInterface public void demanderNotif() {
            runOnUiThread(() -> {
                if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2);
                else startActivity(new android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, getPackageName()));
            });
        }
        @JavascriptInterface public void planifier(String json) { Notif.planifier(MainActivity.this, json); }
        @JavascriptInterface public void objectif(String debut, String obj) {
            try { Notif.objectif(MainActivity.this, Long.parseLong(debut), Long.parseLong(obj)); } catch (NumberFormatException ignored) { }
        }
        @JavascriptInterface public String version() { return String.valueOf(MiseAJour.versionActuelle(MainActivity.this)); }
        @JavascriptInterface public void installerMaj() {
            if (majUrl == null) return;
            runOnUiThread(() -> MiseAJour.installer(MainActivity.this, majUrl, e -> js("window.onMajEtat&&onMajEtat(" + e + ")")));
        }
        @JavascriptInterface public String pasEntre(String a, String b) {
            try { return String.valueOf(StepStore.entre(MainActivity.this, Long.parseLong(a), Long.parseLong(b))); }
            catch (NumberFormatException e) { return "0"; }
        }
        @JavascriptInterface public String pasDepuis(String ms) {
            try { return String.valueOf(StepStore.depuis(MainActivity.this, Long.parseLong(ms))); }
            catch (NumberFormatException e) { return "0"; }
        }
    }
}
