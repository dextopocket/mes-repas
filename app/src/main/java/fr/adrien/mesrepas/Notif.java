package fr.adrien.mesrepas;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Notifications de jeu : planifiées par l'app, envoyées par le StepWorker toutes les 15 min. */
final class Notif {
    private static final String CANAL = "aventure";

    static boolean autorise(Context c) {
        if (Build.VERSION.SDK_INT >= 33)
            return c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        return nm != null && nm.areNotificationsEnabled();
    }

    static void montrer(Context c, int id, String titre, String texte) {
        if (!autorise(c)) return;
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;
        if (Build.VERSION.SDK_INT >= 26)
            nm.createNotificationChannel(new NotificationChannel(CANAL, "Aventure", NotificationManager.IMPORTANCE_DEFAULT));
        Intent i = new Intent(c, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, 0, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, CANAL) : new Notification.Builder(c);
        b.setSmallIcon(R.drawable.ic_notif).setContentTitle(titre).setContentText(texte)
                .setStyle(new Notification.BigTextStyle().bigText(texte))
                .setColor(0xFF5EC8FF).setAutoCancel(true).setContentIntent(pi);
        nm.notify(id, b.build());
    }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("notifs", Context.MODE_PRIVATE); }

    static void planifier(Context c, String json) { prefs(c).edit().putString("plan", json).apply(); }

    static void objectif(Context c, long debut, long obj) { prefs(c).edit().putLong("debut", debut).putLong("obj", obj).apply(); }

    static synchronized void verifier(Context c) {
        SharedPreferences sp = prefs(c);
        long now = System.currentTimeMillis();
        try {
            JSONArray a = new JSONArray(sp.getString("plan", "[]"));
            JSONArray reste = new JSONArray();
            String faits = sp.getString("faits", "|");
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                String id = o.getString("id");
                if (o.getLong("at") > now) { reste.put(o); continue; }
                if (now - o.getLong("at") < 3 * 3600000L && !faits.contains("|" + id + "|")) {
                    montrer(c, id.hashCode(), o.getString("t"), o.getString("x"));
                    faits = "|" + id + faits;
                }
            }
            if (faits.length() > 4000) faits = faits.substring(0, faits.lastIndexOf('|', 4000) + 1);
            sp.edit().putString("plan", reste.toString()).putString("faits", faits).apply();
        } catch (JSONException ignored) { }
        long debut = sp.getLong("debut", 0), obj = sp.getLong("obj", 0);
        if (debut > 0 && obj > 0 && now - debut < 24 * 3600000L && MainActivity.autorise(c)) {
            long n = StepStore.depuis(c, debut);
            String k = String.valueOf(debut);
            if (n >= obj && !k.equals(sp.getString("ok", ""))) {
                montrer(c, 1001, "Objectif atteint !", "Tu as fait " + n + " pas. Ta roue de la chance t'attend dans Relife.");
                sp.edit().putString("ok", k).apply();
            } else if (n > 0 && n < obj && obj - n <= 1500 && !k.equals(sp.getString("presque", ""))) {
                montrer(c, 1002, "Plus que " + (obj - n) + " pas", "Ta quête principale est presque terminée, un dernier effort !");
                sp.edit().putString("presque", k).apply();
            }
        }
    }
}
