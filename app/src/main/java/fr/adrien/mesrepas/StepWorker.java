package fr.adrien.mesrepas;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Relève le compteur de pas toutes les 15 minutes, même app fermée. */
public class StepWorker extends Worker {
    public StepWorker(@NonNull Context c, @NonNull WorkerParameters p) { super(c, p); }

    @NonNull @Override
    public Result doWork() {
        Context c = getApplicationContext();
        try { releve(c); } finally { Notif.verifier(c); try { Widget.maj(c); } catch (Exception ignored) { } }
        return Result.success();
    }

    private void releve(Context c) {
        if (!MainActivity.autorise(c)) return;
        SensorManager sm = (SensorManager) c.getSystemService(Context.SENSOR_SERVICE);
        Sensor s = sm == null ? null : sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER);
        if (s == null) return;
        CountDownLatch latch = new CountDownLatch(1);
        SensorEventListener l = new SensorEventListener() {
            @Override public void onSensorChanged(SensorEvent e) {
                StepStore.enregistrer(c, (long) e.values[0]);
                latch.countDown();
            }
            @Override public void onAccuracyChanged(Sensor sensor, int a) {}
        };
        sm.registerListener(l, s, SensorManager.SENSOR_DELAY_NORMAL);
        try { latch.await(8, TimeUnit.SECONDS); } catch (InterruptedException ignored) {}
        sm.unregisterListener(l);
    }
}
