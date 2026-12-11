package rs.tisina.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Ažuriranje: proveri poslednje izdanje na GitHub-u i preuzmi SAMO njegov APK,
 * pa ga predaj sistemskom instaleru (traži potvrdu korisnika).
 */
final class Updater {
    private static final String API = "https://api.github.com/repos/vasserviserbgd/tisina-launcher/releases/latest";
    private static final String ASSET = "TisinaLauncher.apk";
    private static final Handler UI = new Handler(Looper.getMainLooper());

    private Updater() {}

    static void check(final Activity a, final String current) {
        toast(a, "Proveravam…");
        new Thread(() -> {
            try {
                JSONObject rel = new JSONObject(get(API));
                String tag = rel.optString("tag_name").replaceFirst("^v", "");
                String url = "";
                JSONArray as = rel.optJSONArray("assets");
                if (as != null) for (int n = 0; n < as.length(); n++) {
                    JSONObject o = as.optJSONObject(n);
                    if (o != null && ASSET.equals(o.optString("name"))) url = o.optString("browser_download_url");
                }
                final String fTag = tag, fUrl = url;
                UI.post(() -> {
                    if (a.isFinishing()) return;
                    if (fUrl.isEmpty()) {
                        toast(a, "Nije pronađen APK u poslednjem izdanju");
                    } else if (!newer(fTag, current)) {
                        Pickers.dialog(a).setTitle("Ažuriranje")
                                .setMessage("Imaš najnoviju verziju (" + current + ").")
                                .setPositiveButton("U redu", null).show();
                    } else {
                        Pickers.dialog(a).setTitle("Nova verzija " + fTag)
                                .setMessage("Trenutna: " + current + "\n\nPreuzeće se samo ova verzija i otvoriti instalacija.")
                                .setPositiveButton("Preuzmi i instaliraj", (d, w) -> install(a, fUrl))
                                .setNegativeButton("Kasnije", null).show();
                    }
                });
            } catch (Exception e) {
                UI.post(() -> toast(a, "Provera nije uspela — proveri internet"));
            }
        }).start();
    }

    /** "1.0.42" > "1.0.41" */
    static boolean newer(String remote, String local) {
        String[] r = remote.split("\\."), l = local.split("\\.");
        for (int n = 0; n < Math.max(r.length, l.length); n++) {
            int x = n < r.length ? num(r[n]) : 0, y = n < l.length ? num(l[n]) : 0;
            if (x != y) return x > y;
        }
        return false;
    }

    private static int num(String s) {
        try {
            return Integer.parseInt(s.replaceAll("[^0-9]", ""));
        } catch (Exception e) {
            return 0;
        }
    }

    private static void install(final Activity a, final String url) {
        if (Build.VERSION.SDK_INT >= 26 && !a.getPackageManager().canRequestPackageInstalls()) {
            Pickers.dialog(a).setTitle("Dozvola za instaliranje")
                    .setMessage("Dozvoli Tišina Launcher-u da instalira ažuriranja, pa ponovo dodirni „Ažuriranje“.")
                    .setPositiveButton("Otvori", (d, w) -> Apps.start(a, new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:" + a.getPackageName()))))
                    .setNegativeButton("Otkaži", null).show();
            return;
        }
        final AlertDialog prog = Pickers.dialog(a).setTitle("Preuzimam…").setMessage("0%").setCancelable(false).show();
        new Thread(() -> {
            PackageInstaller.Session s = null;
            try {
                PackageInstaller pi = a.getPackageManager().getPackageInstaller();
                PackageInstaller.SessionParams sp = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                sp.setAppPackageName(a.getPackageName());
                int id = pi.createSession(sp);
                s = pi.openSession(id);
                HttpURLConnection h = open(url);
                long total = h.getContentLengthLong(), done = 0;
                int lastPct = -1;
                try (InputStream in = h.getInputStream(); OutputStream out = s.openWrite("apk", 0, total > 0 ? total : -1)) {
                    byte[] buf = new byte[64 * 1024];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        out.write(buf, 0, n);
                        done += n;
                        if (total > 0) {
                            final int pct = (int) (done * 100 / total);
                            if (pct != lastPct) {
                                lastPct = pct;
                                UI.post(() -> prog.setMessage(pct + "%"));
                            }
                        }
                    }
                    s.fsync(out);
                }
                Intent cb = new Intent(a, Result.class);
                int fl = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
                PendingIntent p = PendingIntent.getBroadcast(a, 77, cb, fl);
                s.commit(p.getIntentSender());
                s.close();
                UI.post(prog::dismiss);
            } catch (Exception e) {
                if (s != null) s.abandon();
                UI.post(() -> {
                    prog.dismiss();
                    toast(a, "Preuzimanje nije uspelo");
                });
            }
        }).start();
    }

    private static HttpURLConnection open(String url) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setConnectTimeout(15000);
        h.setReadTimeout(30000);
        h.setInstanceFollowRedirects(true);
        h.setRequestProperty("User-Agent", "TisinaLauncher");
        h.setRequestProperty("Accept", "application/vnd.github+json, application/octet-stream");
        int code = h.getResponseCode();
        // GitHub preusmerava preuzimanje na drugi domen
        for (int i = 0; i < 5 && code >= 300 && code < 400; i++) {
            String loc = h.getHeaderField("Location");
            h.disconnect();
            h = (HttpURLConnection) new URL(loc).openConnection();
            h.setConnectTimeout(15000);
            h.setReadTimeout(30000);
            h.setRequestProperty("User-Agent", "TisinaLauncher");
            code = h.getResponseCode();
        }
        if (code != 200) throw new IllegalStateException("HTTP " + code);
        return h;
    }

    private static String get(String url) throws Exception {
        HttpURLConnection h = open(url);
        try (InputStream in = h.getInputStream()) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            return bo.toString("UTF-8");
        } finally {
            h.disconnect();
        }
    }

    private static void toast(Context c, String s) {
        Toast.makeText(c, s, Toast.LENGTH_SHORT).show();
    }

    /** Odgovor instalera: kad traži potvrdu korisnika, otvori sistemski prozor. */
    public static class Result extends BroadcastReceiver {
        @Override
        public void onReceive(Context c, Intent i) {
            int st = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
            if (st == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                Intent confirm = i.getParcelableExtra(Intent.EXTRA_INTENT);
                if (confirm != null) {
                    confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    try {
                        c.startActivity(confirm);
                    } catch (Exception ignored) {
                    }
                }
            } else if (st != PackageInstaller.STATUS_SUCCESS) {
                String m = i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
                Toast.makeText(c, "Instalacija nije završena" + (m == null ? "" : ": " + m), Toast.LENGTH_LONG).show();
            }
        }
    }
}
