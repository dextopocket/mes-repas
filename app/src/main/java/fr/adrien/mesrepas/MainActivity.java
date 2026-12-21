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
        web.loadUrl("file:///android_asset/index.html");
        setContentView(web);

        WorkManager.getInstance(this).enqueueUniquePeriodicWork("pas",
            ExistingPeriodicWorkPolicy.KEEP,
            new PeriodicWorkRequest.Builder(StepWorker.class, 15, TimeUnit.MINUTES).build());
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
