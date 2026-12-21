package fr.adrien.mesrepas;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Build;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Scanner;

/** Cherche une nouvelle version dans les Releases GitHub, la télécharge et lance l'installation. */
final class MiseAJour {
    private static final String API = "https://api.github.com/repos/dextopocket/mes-repas/releases/latest";

    interface Rappel { void etat(String json); }

    static long versionActuelle(Activity a) {
        try {
            PackageInfo p = a.getPackageManager().getPackageInfo(a.getPackageName(), 0);
            return Build.VERSION.SDK_INT >= 28 ? p.getLongVersionCode() : p.versionCode;
        } catch (Exception e) { return 0; }
    }

    /** Renvoie {"version":n,"url":"..."} si une version plus récente existe, sinon null. */
    static JSONObject chercher(Activity a) {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(API).openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            c.setRequestProperty("Accept", "application/vnd.github+json");
            if (c.getResponseCode() != 200) return null;
            String txt;
            try (InputStream in = c.getInputStream(); Scanner sc = new Scanner(in, "UTF-8")) {
                txt = sc.useDelimiter("\\A").hasNext() ? sc.next() : "";
            }
            JSONObject r = new JSONObject(txt);
            long v = Long.parseLong(r.getString("tag_name").replaceAll("[^0-9]", ""));
            if (v <= versionActuelle(a)) return null;
            JSONArray as = r.getJSONArray("assets");
            for (int i = 0; i < as.length(); i++) {
                JSONObject x = as.getJSONObject(i);
                if (x.getString("name").endsWith(".apk")) {
                    JSONObject o = new JSONObject();
                    o.put("version", v);
                    o.put("url", x.getString("browser_download_url"));
                    return o;
                }
            }
        } catch (Exception ignored) {}
        return null;
    }

    /** Ouvre le téléchargement de la nouvelle version dans le navigateur : Android gère l'installation. */
    static void installer(Activity a, String url, Rappel r) {
        try {
            a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            r.etat("{\"etat\":\"navigateur\"}");
        } catch (Exception e) {
            r.etat("{\"etat\":\"erreur\"}");
        }
    }
}
