package fr.adrien.mesrepas;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;
import org.json.JSONObject;
import java.util.Locale;

/** Widget d'écran d'accueil : pas du jour, niveau, rang et compte à rebours du boss. */
public class Widget extends AppWidgetProvider {

    static void sauver(Context c, String json) {
        c.getSharedPreferences("widget", Context.MODE_PRIVATE).edit().putString("etat", json).apply();
        maj(c);
    }

    static void maj(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, Widget.class));
        if (ids.length == 0) return;
        RemoteViews v = vue(c);
        for (int id : ids) m.updateAppWidget(id, v);
    }

    private static String duree(long ms) {
        long min = Math.max(0, ms / 60000), h = min / 60;
        if (h >= 24) return (h / 24) + " j " + (h % 24) + " h";
        return h > 0 ? h + " h " + String.format(Locale.FRANCE, "%02d", min % 60) : min + " min";
    }

    private static String nb(long n) { return String.format(Locale.FRANCE, "%,d", n).replace('\u202f', ' ').replace('\u00a0', ' '); }

    static RemoteViews vue(Context c) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
        long now = System.currentTimeMillis();
        try {
            JSONObject o = new JSONObject(c.getSharedPreferences("widget", Context.MODE_PRIVATE).getString("etat", "{}"));
            long obj = o.optLong("obj", 8000), pas = o.optLong("pas", 0), debut = o.optLong("debut", 0);
            if (debut > 0 && now - debut < 24 * 3600000L && MainActivity.autorise(c)) pas = Math.max(pas, StepStore.depuis(c, debut));
            v.setTextViewText(R.id.w_pas, nb(pas));
            v.setTextViewText(R.id.w_obj, "/ " + nb(obj) + " pas");
            v.setProgressBar(R.id.w_barre, 1000, (int) Math.min(1000, obj > 0 ? pas * 1000 / obj : 0), false);
            v.setTextViewText(R.id.w_niv, "Niv. " + o.optInt("niv", 1) + " · Rang " + o.optString("rang", "R"));
            String etat = o.optString("be", ""), boss;
            long fin = o.optLong("bf", 0), proch = o.optLong("bp", 0);
            if (("actif".equals(etat) || "gagne".equals(etat)) && fin > now) boss = o.optString("bn", "Boss") + " · part dans " + duree(fin - now);
            else if (proch > now) boss = "Prochain boss dans " + duree(proch - now);
            else boss = "Un boss t'attend";
            v.setTextViewText(R.id.w_boss, boss);
        } catch (Exception e) {
            v.setTextViewText(R.id.w_boss, "Ouvre Relife pour commencer");
        }
        Intent i = new Intent(c, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        v.setOnClickPendingIntent(R.id.w_racine, PendingIntent.getActivity(c, 1, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        return v;
    }

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        RemoteViews v = vue(c);
        for (int id : ids) m.updateAppWidget(id, v);
    }
}
