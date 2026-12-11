package rs.tisina.launcher;

import android.app.Activity;
import android.content.Context;
import android.content.pm.LauncherApps;
import android.content.pm.ShortcutInfo;
import android.os.Bundle;
import android.widget.Toast;

/**
 * Prima prečice od pregledača i drugih aplikacija („Instaliraj aplikaciju“ / „Dodaj na početni ekran“).
 * Prečica se pojavljuje u listi aplikacija i, ako ima mesta, na početnom ekranu.
 */
public class PinActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        try {
            LauncherApps la = (LauncherApps) getSystemService(Context.LAUNCHER_APPS_SERVICE);
            LauncherApps.PinItemRequest r = la == null ? null : la.getPinItemRequest(getIntent());
            if (r != null && r.isValid() && r.getRequestType() == LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT) {
                ShortcutInfo si = r.getShortcutInfo();
                if (r.accept() && si != null) {
                    Apps.invalidate();
                    CharSequence l = si.getShortLabel();
                    String key = Apps.SC + si.getPackage() + "/" + si.getId();
                    boolean home = Prefs.addShortcut(this, key, "");
                    Toast.makeText(this, (l == null ? "Prečica" : "„" + l + "“") + (home ? " je dodata na početni ekran" : " je dodata u listu aplikacija"),
                            Toast.LENGTH_SHORT).show();
                }
            }
        } catch (Exception e) {
            Toast.makeText(this, "Prečica nije dodata", Toast.LENGTH_SHORT).show();
        }
        finish();
    }
}
