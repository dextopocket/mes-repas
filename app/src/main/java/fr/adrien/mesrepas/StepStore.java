package fr.adrien.mesrepas;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;

/** Garde des relevés (heure, compteur) du capteur de pas pour calculer les pas sur une période. */
final class StepStore {
    private static final String PREFS = "pas";
    private static final long GARDER_MS = 15L * 24 * 3600 * 1000;
    private static final long ECART_MS = 10L * 60 * 1000;

    static synchronized void enregistrer(Context c, long compteur) {
        long now = System.currentTimeMillis();
        List<long[]> l = lire(c);
        if (l.size() >= 2 && now - l.get(l.size() - 1)[0] < ECART_MS) {
            // relevé trop proche du précédent : on met à jour le plus récent
            l.set(l.size() - 1, new long[]{now, compteur});
        } else {
            l.add(new long[]{now, compteur});
        }
        while (!l.isEmpty() && now - l.get(0)[0] > GARDER_MS) l.remove(0);
        ecrire(c, l);
    }

    /** Pas faits depuis l'instant donné (ms). */
    static synchronized long depuis(Context c, long debut) {
        List<long[]> l = lire(c);
        double total = 0;
        for (int i = 1; i < l.size(); i++) {
            long[] a = l.get(i - 1), b = l.get(i);
            if (b[0] <= debut) continue;
            long d = b[1] >= a[1] ? b[1] - a[1] : b[1]; // compteur remis à zéro au redémarrage
            if (a[0] < debut) d = Math.round(d * (double) (b[0] - debut) / Math.max(1, b[0] - a[0]));
            total += d;
        }
        return Math.round(total);
    }

    /** Pas faits entre deux instants (ms). */
    static synchronized long entre(Context c, long debut, long fin) {
        return Math.max(0, depuis(c, debut) - depuis(c, fin));
    }

    private static List<long[]> lire(Context c) {
        SharedPreferences p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String s = p.getString("releves", "");
        List<long[]> l = new ArrayList<>();
        if (s.isEmpty()) return l;
        for (String x : s.split(";")) {
            String[] t = x.split(",");
            if (t.length == 2) {
                try { l.add(new long[]{Long.parseLong(t[0]), Long.parseLong(t[1])}); } catch (NumberFormatException ignored) {}
            }
        }
        return l;
    }

    private static void ecrire(Context c, List<long[]> l) {
        StringBuilder sb = new StringBuilder();
        for (long[] x : l) { if (sb.length() > 0) sb.append(';'); sb.append(x[0]).append(',').append(x[1]); }
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("releves", sb.toString()).apply();
    }
}
