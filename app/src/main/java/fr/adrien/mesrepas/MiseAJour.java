package fr.adrien.mesrepas;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import androidx.core.content.FileProvider;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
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

    static void installer(Activity a, String url, Rappel r) {
        if (Build.VERSION.SDK_INT >= 26 && !a.getPackageManager().canRequestPackageInstalls()) {
            r.etat("{\"etat\":\"autorisation\"}");
            a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:" + a.getPackageName())));
            return;
        }
        new Thread(() -> {
            try {
                File f = new File(a.getCacheDir(), "MesRepas.apk");
                HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                c.setInstanceFollowRedirects(true);
                c.setConnectTimeout(10000);
                int code = c.getResponseCode();
                for (int i = 0; i < 5 && code / 100 == 3; i++) { // redirection vers un autre serveur
                    c = (HttpURLConnection) new URL(c.getHeaderField("Location")).openConnection();
                    code = c.getResponseCode();
                }
                long total = c.getContentLengthLong(), lu = 0;
                int dernier = -1;
                try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(f)) {
                    byte[] buf = new byte[32768];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        out.write(buf, 0, n);
                        lu += n;
                        int pc = total > 0 ? (int) (lu * 100 / total) : -1;
                        if (pc != dernier && pc % 5 == 0) { dernier = pc; r.etat("{\"etat\":\"telechargement\",\"pc\":" + pc + "}"); }
                    }
                }
                Uri u = FileProvider.getUriForFile(a, "fr.adrien.mesrepas.fichiers", f);
                Intent i = new Intent(Intent.ACTION_VIEW);
                i.setDataAndType(u, "application/vnd.android.package-archive");
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                r.etat("{\"etat\":\"installation\"}");
                a.startActivity(i);
            } catch (Exception e) {
                r.etat("{\"etat\":\"erreur\"}");
            }
        }).start();
    }
}
